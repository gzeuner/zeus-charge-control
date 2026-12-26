package de.zeus.power.service;

import de.zeus.power.config.LogFilter;
import de.zeus.power.entity.ChargingSchedule;
import de.zeus.power.model.ApiResponse;
import de.zeus.power.model.BatteryStatusSample;
import de.zeus.power.model.BatteryStatusResponse;
import de.zeus.power.repository.ChargingScheduleRepository;
import de.zeus.power.util.ChargingUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;
import java.nio.file.*;
import java.io.IOException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

import static de.zeus.power.util.NightConfig.getNightEndHour;
import static de.zeus.power.util.NightConfig.getNightStartHour;

/**
 * Copyright 2025 Guido Zeuner - https://tiny-tool.de
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * ...
 *
 * Encapsulates all interactions with the battery/EMS: ownership, setpoints, RSOC cache/history,
 * and grid-optimized target computation. Serves both planned and manual charging flows.
 */
@Service
public class BatteryManagementService {
    // === Owner/Hold mechanism to prevent unintended hand-back to EM ===
    private enum ControlOwner { EM, SCHEDULE, MANUAL, NIGHT }

    @Value("${battery.manual.hold.ms:900000}") // 15 min
    private long manualHoldMs;

    @Value("${battery.manual.idle.hold.ms:900000}") // 15 min (Manual-Idle)
    private long manualIdleHoldMs;


    @Value("${battery.schedule.hold.ms:600000}") // 10 min
    private long scheduleHoldMs;

    /** Default/forced charge power (used for manual/FE start). */
    @Value("${battery.inverter.max.watts:4600}")
    private int defaultChargeWatt;

    /** Grid import limit (added to PV surplus in grid-optimized formula). */
    @Value("${battery.grid.import.limit.watts:4600}")
    private int gridImportLimitWatt;

    /** Explicit inverter max power as upper bound (falls back to defaultChargeWatt if unset/non-positive). */
    @Value("${battery.inverter.max.watts:0}")
    private int inverterMaxWattConfigured;

    /** Minimal setpoint to "pause" while keeping EMS control (1 W proven valid). */
    @Value("${battery.night.pause.watts:1}")
    private int nightPauseWatts;

    private volatile ControlOwner controlOwner = ControlOwner.EM;
    private final java.util.concurrent.atomic.AtomicLong ownerValidUntil = new java.util.concurrent.atomic.AtomicLong(0L);

    private void acquireOwner(ControlOwner owner, long durationMs) {
        controlOwner = owner;
        long until = System.currentTimeMillis() + Math.max(0, durationMs);
        ownerValidUntil.set(until);
        LogFilter.logInfo(BatteryManagementService.class, "Owner acquired: {} until {}", owner, Instant.ofEpochMilli(until));
    }

    // Keep ownership until a fixed point in time (e.g., end of night)
    private void acquireOwnerUntil(ControlOwner owner, long untilEpochMs) {
        controlOwner = owner;
        ownerValidUntil.set(Math.max(System.currentTimeMillis(), untilEpochMs));
        LogFilter.logInfo(BatteryManagementService.class, "Owner acquired: {} until {}", owner, Instant.ofEpochMilli(ownerValidUntil.get()));
    }

    public boolean isOwnerProtected() {
        long now = System.currentTimeMillis();
        boolean prot = controlOwner != ControlOwner.EM && now < ownerValidUntil.get();
        if (prot) {
            LogFilter.logDebug(BatteryManagementService.class, "Owner protection active: {} until {}", controlOwner, Instant.ofEpochMilli(ownerValidUntil.get()));
        }
        return prot;
    }

    public String getOwnerInfo() {
        return controlOwner + " until " + Instant.ofEpochMilli(ownerValidUntil.get());
    }

    private void releaseOwnerToEm(String reason) {
        controlOwner = ControlOwner.EM;
        ownerValidUntil.set(0L);
        LogFilter.logInfo(BatteryManagementService.class, "Owner released to EM. Reason={}", reason);
    }

    // Retries/defaults
    private static final int RETRY_DELAY_MS = 15_000;
    private static final int MAX_RETRIES = 4;
    private static final int DEFAULT_RSOC = 15;

    // Deps
    private final BatteryCommandService commandService;
    private final ChargingScheduleRepository chargingScheduleRepository;
    private final boolean batteryNotConfigured;

    // Config
    @Autowired
    private SeasonalTargetStateOfChargeService seasonalTargetStateOfChargeService;

    @Value("${battery.status.cache.duration.seconds:10}")
    private int cacheDurationInSeconds;

    @Value("${battery.history.max.entries:24}")
    private int maxHistorySize;

    @Value("${battery.nightChargingIdle:false}")
    private volatile boolean nightChargingIdle;

    // State
    private volatile boolean manualIdleActive = false;
    private BatteryStatusResponse cachedBatteryStatus;
    private java.time.Instant cacheTimestamp;
    private volatile boolean forcedChargingActive = false;
    private volatile boolean isReducedChargingActive = false;
    private volatile boolean nightIdleActive = false;
    private volatile boolean nightHandbackPending = false;

    @Value("${battery.night.state.path:./data/night-idle.state}")
    private String nightStatePath = "./data/night-idle.state";

    @PostConstruct
    void restoreNightState() {
        Path path = Path.of(nightStatePath);
        if (!Files.exists(path)) return;
        try {
            String state = Files.readString(path).trim();
            if (!List.of("ENABLED", "DISABLED", "PENDING", "ENABLED_PENDING").contains(state))
                throw new IllegalStateException("Invalid night idle state: " + state);
            nightChargingIdle = state.equals("ENABLED") || state.equals("ENABLED_PENDING");
            nightHandbackPending = state.equals("PENDING") || state.equals("ENABLED_PENDING");
        } catch (IOException e) { throw new IllegalStateException("Cannot read night idle state", e); }
    }

    private void persistNightState(String state) {
        Path path = Path.of(nightStatePath).toAbsolutePath();
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(tmp, state);
            try { Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { throw new IllegalStateException("Cannot save night idle state", e); }
    }

    public boolean isNightHandbackPending() { return nightHandbackPending; }
    private int lastSetpointW;
    private Integer acknowledgedSetpointW;
    private boolean automaticHandbackPending;
    private boolean automaticConfirmed;
    private boolean startupReconciliationRequired = true;
    private volatile long controlGeneration;

    public long getControlGeneration() { return controlGeneration; }
    public boolean isOperatingModeControlEnabled() { return commandService.isOperatingModeEnabled(); }
    public synchronized boolean isAutomaticHandbackPending() { return automaticHandbackPending; }
    private final Queue<Map.Entry<Long, Integer>> rsocHistory = new ConcurrentLinkedQueue<>();
    private final Queue<BatteryStatusSample> batteryStatusHistory = new ConcurrentLinkedQueue<>();

    public BatteryManagementService(BatteryCommandService commandService,
                                    ChargingScheduleRepository chargingScheduleRepository) {
        this.commandService = commandService;
        this.chargingScheduleRepository = chargingScheduleRepository;
        this.batteryNotConfigured = commandService.isBatteryNotConfigured();
    }

    // ------------ helpers

    public int getDefaultChargingPointWatts() {
        return Math.max(0, defaultChargeWatt);
    }

    private int getInverterMaxWatt() {
        int configured = inverterMaxWattConfigured > 0 ? inverterMaxWattConfigured : defaultChargeWatt;
        return Math.max(0, configured);
    }

    /** @deprecated Use setChargeWatts(...) or setDischargeWatts(...) */
    @Deprecated
    public boolean setDynamicChargingPoint(int watts) { return setChargeWatts(watts); }

    public synchronized boolean setChargeWatts(int watts) {
        if (nightHandbackPending && !retryNightHandback()) return false;
        if (isBatteryNotConfigured() || watts < 0) return false;
        if (!prepareManualControl()) return false;
        int clamped = Math.min(Math.max(0, watts), getInverterMaxWatt());
        if (commandService.isOperatingModeEnabled() && Objects.equals(acknowledgedSetpointW, clamped)) return true;
        var resp = commandService.setChargePoint(clamped);
        if (resp != null && resp.success()) {
            this.lastSetpointW = clamped;
            this.acknowledgedSetpointW = clamped;
            this.startupReconciliationRequired = false;
            this.isReducedChargingActive = false;
            return true;
        }
        recoverAfterFailedSetpoint();
        return false;
    }

    public synchronized boolean setDischargeWatts(int watts) {
        if (nightHandbackPending && !retryNightHandback()) return false;
        if (isBatteryNotConfigured() || watts < 0) return false;
        if (!prepareManualControl()) return false;
        int clamped = Math.min(Math.max(0, watts), getInverterMaxWatt());
        if (commandService.isOperatingModeEnabled() && Objects.equals(acknowledgedSetpointW, -clamped)) return true;
        var resp = commandService.setDischargePoint(clamped);
        if (resp != null && resp.success()) {
            this.lastSetpointW = -clamped;
            this.acknowledgedSetpointW = -clamped;
            this.startupReconciliationRequired = false;
            this.isReducedChargingActive = false;
            return true;
        }
        recoverAfterFailedSetpoint();
        return false;
    }

    /** Compatibility entry point: persistent 0 W in Manual, tiny refresh only in legacy operation. */
    public boolean pauseWithTinySetpoint() {
        return setChargeWatts(commandService.isOperatingModeEnabled() ? 0 : Math.max(1, nightPauseWatts));
    }

    private boolean prepareManualControl() {
        if (automaticHandbackPending && !resetToAutomaticMode(true)) return false;
        automaticConfirmed = false;
        ApiResponse<?> response = activateManualOperatingMode();
        if (response.success()) return true;
        recoverAfterFailedSetpoint();
        return false;
    }

    private void recoverAfterFailedSetpoint() {
        acknowledgedSetpointW = null;
        if (!commandService.isOperatingModeEnabled()) return;
        // A failed attempt to start charging must preserve a preceding explicit pause if possible.
        if (manualIdleActive) {
            var zero = commandService.setChargePoint(0);
            var status = commandService.getStatus();
            if (zero != null && zero.success() && status != null && status.success() && status.data() != null
                    && "1".equals(status.data().getOperatingMode())) {
                acknowledgedSetpointW = 0;
                lastSetpointW = 0;
                startupReconciliationRequired = false;
                return;
            }
        }
        resetToAutomaticMode(true);
    }

    /** Reconcile persistent device mode after a restart and retry failed handbacks. */
    public synchronized boolean reconcileControl() {
        if (isBatteryNotConfigured()) return false;
        if (commandService.isOperatingModeEnabled() && (startupReconciliationRequired || automaticHandbackPending)
                && !resetToAutomaticMode(true)) return false;
        return retryNightHandback();
    }

    /** Begin a manual idle hold so user action has priority for a while. */
    public void startManualIdleHold() {
        acquireOwner(ControlOwner.MANUAL, manualIdleHoldMs > 0 ? manualIdleHoldMs : manualHoldMs);
    }

    // ------------ RSOC history/cache

    public void updateRsocHistory(long currentTime, int currentRsoc) {
        if (currentRsoc < 0 || currentRsoc > 100) return;
        rsocHistory.add(new AbstractMap.SimpleEntry<>(currentTime, currentRsoc));
        while (rsocHistory.size() > maxHistorySize) rsocHistory.poll();
    }

    public void updateBatteryStatusHistory(long currentTime, BatteryStatusResponse status) {
        if (status == null) return;
        int currentRsoc = status.getRsoc();
        if (currentRsoc < 0 || currentRsoc > 100) return;

        Integer remainingCapacityWh = status.getRemainingCapacityWh() >= 0 ? status.getRemainingCapacityWh() : null;
        batteryStatusHistory.add(new BatteryStatusSample(
                currentTime,
                currentRsoc,
                remainingCapacityWh,
                status.getPacTotalW(),
                status.isBatteryCharging(),
                status.isBatteryDischarging()
        ));
        while (batteryStatusHistory.size() > maxHistorySize) batteryStatusHistory.poll();
    }

    public synchronized List<Map.Entry<Long, Integer>> getRsocHistory() {
        if (rsocHistory.size() < 2) return Collections.emptyList();
        List<Map.Entry<Long, Integer>> history = new ArrayList<>(rsocHistory);
        long lastTs = 0;
        for (Map.Entry<Long, Integer> e : history) {
            if (e == null || e.getKey() == null || e.getValue() == null || e.getKey() < lastTs) {
                rsocHistory.clear();
                return Collections.emptyList();
            }
            lastTs = e.getKey();
        }
        return history;
    }

    public synchronized List<BatteryStatusSample> getBatteryStatusHistory() {
        if (batteryStatusHistory.size() < 2) return Collections.emptyList();
        List<BatteryStatusSample> history = new ArrayList<>(batteryStatusHistory);
        long lastTs = 0;
        for (BatteryStatusSample sample : history) {
            if (sample == null || sample.timestamp() < lastTs) {
                batteryStatusHistory.clear();
                return Collections.emptyList();
            }
            lastTs = sample.timestamp();
        }
        return history;
    }

    // ------------ main ops

    public synchronized boolean initCharging(boolean forceCharging) {
        // Publish control state only after the battery acknowledges the new setpoint.
        invalidateBatteryCache();

        if (!checkPreconditions()) return false;

        long now = System.currentTimeMillis();
        Optional<ChargingSchedule> activeSchedule = findActiveSchedule(now);
        if (activeSchedule.isEmpty() && !forceCharging) {
            LogFilter.logInfo(BatteryManagementService.class, "No active charging schedule. Skip.");
            return false;
        }

        int rsoc = getRelativeStateOfCharge();
        int targetRsoc = currentTargetStateOfCharge();
        if (rsoc >= targetRsoc) {
            LogFilter.logInfo(BatteryManagementService.class, "Skip start: RSOC {}% >= target {}%.", rsoc, targetRsoc);
            return false;
        }

        int targetWatts = forceCharging ? getDefaultChargingPointWatts()
                : computeGridOptimizedChargeTarget();
        if (!setChargeWatts(targetWatts)) {
            LogFilter.logError(BatteryManagementService.class, "Failed to set setpoint to {} W.", targetWatts);
            return false;
        }

        setManualIdleActive(false);
        nightIdleActive = false;
        this.forcedChargingActive = forceCharging;
        // Acquire owner for hold (blocks /reset-automatic unless force=true)
        acquireOwner(forceCharging ? ControlOwner.MANUAL : ControlOwner.SCHEDULE,
                forceCharging ? manualHoldMs : scheduleHoldMs);

        isReducedChargingActive = false;
        LogFilter.logInfo(BatteryManagementService.class, "Charging initiated at {} W ({}).", targetWatts, forceCharging ? "Forced" : "Planned");
        return true;
    }

    /** Clear the external command before switching back to Automatic (2). */
    public synchronized boolean resetToAutomaticMode() {
        if (isBatteryNotConfigured()) return false;
        if (commandService.isOperatingModeEnabled() && automaticConfirmed) {
            var status = commandService.getStatus();
            if (status != null && status.success() && status.data() != null && "2".equals(status.data().getOperatingMode())) {
                automaticHandbackPending = false;
                return true;
            }
        }
        automaticConfirmed = false;
        if (commandService.isOperatingModeEnabled()) automaticHandbackPending = true;
        invalidateBatteryCache();
        ApiResponse<?> resp = commandService.setNeutralSetPoint();
        if (resp == null || !resp.success()) {
            LogFilter.logWarn(BatteryManagementService.class, "Failed to return control to EM (0W).");
            return false;
        }
        acknowledgedSetpointW = null;
        lastSetpointW = 0;
        if (commandService.isOperatingModeEnabled() && !switchOperatingMode("2").success()) return false;
        resetForcedCharging();
        manualIdleActive = false;
        nightIdleActive = false;
        isReducedChargingActive = false;
        lastSetpointW = 0;
        automaticHandbackPending = false;
        automaticConfirmed = true;
        startupReconciliationRequired = false;
        controlGeneration++;
        releaseOwnerToEm("resetToAutomaticMode");
        LogFilter.logInfo(BatteryManagementService.class, "Returned control to EMS (setpoint=0W).");
        return true;
    }

    /** Wrapper with owner protection (force=true overrides active hold) */
    public synchronized boolean resetToAutomaticMode(boolean force) {
        if (!force && isOwnerProtected()) {
            LogFilter.logInfo(BatteryManagementService.class,
                    "Skip return to EM due to owner protection ({}). Use force=true to override.", getOwnerInfo());
            return false;
        }
        return resetToAutomaticMode();
    }

    /** Normal cycle completion respects the independent night discharge protection. */
    public synchronized boolean returnToConfiguredControl(boolean force) {
        if (!force && isOwnerProtected()) return false;
        if (nightChargingIdle && ChargingUtils.isNight(System.currentTimeMillis())) {
            if (!setChargeWatts(computeNightChargeTarget())) return false;
            forcedChargingActive = false;
            manualIdleActive = false;
            nightIdleActive = true;
            controlGeneration++;
            acquireOwnerUntil(ControlOwner.NIGHT, getNightEndMillis(System.currentTimeMillis()));
            return true;
        }
        return resetToAutomaticMode(force);
    }

    // ------------ status & cache

    public int getRelativeStateOfCharge() {
        if (isBatteryNotConfigured()) return 0;
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                ApiResponse<BatteryStatusResponse> response = getBatteryStatusResponse();
                BatteryStatusResponse status = response != null ? response.data() : null;
                if (status != null) return status.getRsoc();
                logStatusFailure(attempt, response);
            } catch (Exception e) {
                LogFilter.logWarn(BatteryManagementService.class,
                        "Status read failed (attempt {}/{}). Cause: {}. Retrying...",
                        attempt, MAX_RETRIES, e.getMessage());
            }
            sleepWithRetry();
        }
        LogFilter.logError(BatteryManagementService.class, "Failed to retrieve RSOC after {} attempts. Using default {}%.", MAX_RETRIES, DEFAULT_RSOC);
        return DEFAULT_RSOC;
    }

    /** Mode 1 keeps a setpoint until it changes, without a remote command timer. */
    public synchronized ApiResponse<?> activateManualOperatingMode() {
        if (commandService.isOperatingModeEnabled()) return switchOperatingMode("1");
        return new ApiResponse<>(true, org.springframework.http.HttpStatus.OK,
                "Manual mode switch skipped (setpoint control active).", null);
    }

    public synchronized ApiResponse<?> activateAutomaticOperatingMode() {
        boolean ok = resetToAutomaticMode(true);
        return new ApiResponse<>(ok, ok ? org.springframework.http.HttpStatus.OK : org.springframework.http.HttpStatus.BAD_GATEWAY,
                ok ? "Returned control to Energy Manager" : "Automatic handback pending", null);
    }

    private ApiResponse<?> switchOperatingMode(String desired) {
        ApiResponse<BatteryStatusResponse> before = commandService.getStatus();
        if (before == null || !before.success() || before.data() == null)
            return modeFailure("Cannot read operating mode");
        if (desired.equals(before.data().getOperatingMode())) return before;

        // Never let an old, possibly nonzero command become permanent when entering Manual.
        acknowledgedSetpointW = null;
        if ("1".equals(desired)) {
            ApiResponse<?> neutral = commandService.setNeutralSetPoint();
            if (neutral == null || !neutral.success()) return modeFailure("Cannot clear previous setpoint");
        }
        ApiResponse<?> write = commandService.setConfiguration("EM_OperatingMode", desired);
        invalidateBatteryCache();
        if (write == null || !write.success()) return write != null ? write : modeFailure("Operating mode write failed");
        ApiResponse<BatteryStatusResponse> after = commandService.getStatus();
        if (after == null || !after.success() || after.data() == null || !desired.equals(after.data().getOperatingMode()))
            return modeFailure("Operating mode was not confirmed by the battery; retry required");
        LogFilter.logInfo(getClass(), "Battery operating mode confirmed: {}", desired);
        return after;
    }

    private ApiResponse<?> modeFailure(String message) {
        LogFilter.logWarn(getClass(), "{}", message);
        return new ApiResponse<>(false, org.springframework.http.HttpStatus.BAD_GATEWAY, message, null);
    }

    @jakarta.annotation.PreDestroy
    void handBackOnShutdown() {
        if (commandService.isOperatingModeEnabled() && !isBatteryNotConfigured()) resetToAutomaticMode(true);
    }

    public BatteryStatusResponse getCurrentBatteryStatus() {
        if (isBatteryNotConfigured()) return null;
        if (isCacheValid()) return cachedBatteryStatus;

        ApiResponse<BatteryStatusResponse> response = getBatteryStatusResponse();
        return response != null ? response.data() : null;
    }

    private ApiResponse<BatteryStatusResponse> getBatteryStatusResponse() {
        if (isBatteryNotConfigured()) return null;
        if (isCacheValid()) {
            return new ApiResponse<>(true, org.springframework.http.HttpStatus.OK, "cached", cachedBatteryStatus);
        }
        ApiResponse<BatteryStatusResponse> response = commandService.getStatus();
        if (response != null && response.data() != null) {
            cachedBatteryStatus = response.data();
            cacheTimestamp = java.time.Instant.now();
        }
        return response;
    }

    private void logStatusFailure(int attempt, ApiResponse<BatteryStatusResponse> response) {
        if (response == null) {
            LogFilter.logWarn(BatteryManagementService.class,
                    "Status read failed (attempt {}/{}). Cause: no response. Retrying...",
                    attempt, MAX_RETRIES);
            return;
        }
        String status = response.statusCode() != null ? response.statusCode().toString() : "unknown";
        String message = response.message() != null ? response.message() : "n/a";
        LogFilter.logWarn(BatteryManagementService.class,
                "Status read failed (attempt {}/{}). Status: {}. Message: {}. Retrying...",
                attempt, MAX_RETRIES, status, message);
    }

    public boolean isBatteryNotConfigured() { return batteryNotConfigured; }
    public void invalidateBatteryCache() { cachedBatteryStatus = null; cacheTimestamp = null; }
    public boolean isManualIdleActive() { return manualIdleActive; }
    public void setManualIdleActive(boolean active) { this.manualIdleActive = active; }
    public boolean isForcedChargingActive() { return forcedChargingActive; }
    public void setForcedChargingActive(boolean v) { this.forcedChargingActive = v; }
    public int getLastSetpointW() { return lastSetpointW; }
    public void setLastSetpointW(int watts) { this.lastSetpointW = watts; }
    public boolean isNightChargingIdle() { return nightChargingIdle; }
    public synchronized void setNightChargingIdle(boolean enabled) {
        if (enabled && nightHandbackPending && !retryNightHandback())
            throw new IllegalStateException("Night handback is still pending");
        if (enabled) persistNightState("ENABLED");
        this.nightChargingIdle = enabled;
    }
    public boolean isNightIdleActive() { return nightIdleActive; }
    public void setNightIdleActive(boolean active) { this.nightIdleActive = active; }
    public boolean isScheduleOwnerActive() {
        return controlOwner == ControlOwner.SCHEDULE && System.currentTimeMillis() < ownerValidUntil.get();
    }

    public synchronized void releaseScheduledOwner() {
        if (controlOwner == ControlOwner.SCHEDULE) releaseOwnerToEm("scheduled window ended");
    }

    public synchronized boolean activateNightIdleHold() {
        if (!nightChargingIdle || nightHandbackPending || manualIdleActive || forcedChargingActive || isScheduleOwnerActive()
                || !ChargingUtils.isNight(System.currentTimeMillis())) return false;
        nightIdleActive = true;
        return startNightIdleHold();
    }

    public synchronized boolean disableNightIdleAndHandBack() {
        boolean otherOwner = manualIdleActive || forcedChargingActive || isScheduleOwnerActive();
        persistNightState(otherOwner ? "DISABLED" : "PENDING");
        nightChargingIdle = false;
        nightIdleActive = false;
        nightHandbackPending = !otherOwner;
        return retryNightHandback();
    }

    public synchronized boolean endNightIdleAndHandBack() {
        if (!nightIdleActive) return true;
        boolean otherOwner = manualIdleActive || forcedChargingActive || isScheduleOwnerActive();
        if (otherOwner) { nightIdleActive = false; return true; }
        persistNightState(nightChargingIdle ? "ENABLED_PENDING" : "PENDING");
        nightIdleActive = false;
        nightHandbackPending = true;
        return retryNightHandback();
    }

    public synchronized boolean retryNightHandback() {
        if (!nightHandbackPending) return true;
        if (resetToAutomaticMode(true)) { persistNightState(nightChargingIdle ? "ENABLED" : "DISABLED"); nightHandbackPending = false; return true; }
        return false;
    }

    public synchronized boolean startNightIdleHold() {
        if (!nightChargingIdle || !nightIdleActive || nightHandbackPending || manualIdleActive
                || forcedChargingActive || isScheduleOwnerActive() || !ChargingUtils.isNight(System.currentTimeMillis())) return false;
        if (!setChargeWatts(computeNightChargeTarget())) return false;
        long nightEnd = getNightEndMillis(System.currentTimeMillis());
        acquireOwnerUntil(ControlOwner.NIGHT, nightEnd);
        return true;
    }

    /** Block discharge without suppressing available PV charging or importing deliberately. */
    private int computeNightChargeTarget() {
        var status = getCurrentBatteryStatus();
        int surplus = status == null ? 0 : (int) Math.min(Integer.MAX_VALUE,
                Math.max(0L, (long) status.getProductionW() - Math.max(0, status.getConsumptionW())));
        return Math.min(getInverterMaxWatt(), commandService.isOperatingModeEnabled()
                ? surplus : Math.max(Math.max(1, nightPauseWatts), surplus));
    }

    private boolean isCacheValid() {
        return cachedBatteryStatus != null && cacheTimestamp != null &&
                ChronoUnit.SECONDS.between(cacheTimestamp, java.time.Instant.now()) <= cacheDurationInSeconds;
    }

    private void sleepWithRetry() {
        try { Thread.sleep(RETRY_DELAY_MS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private boolean checkPreconditions() {
        boolean configured = !isBatteryNotConfigured();
        if (!configured) LogFilter.logInfo(BatteryManagementService.class, "Battery not configured. Skipping charging.");
        return configured;
    }

    private Optional<ChargingSchedule> findActiveSchedule(long currentTime) {
        return chargingScheduleRepository.findAll().stream()
                .filter(s -> currentTime >= s.getStartTimestamp() && currentTime < s.getEndTimestamp())
                .findFirst();
    }

    private void resetForcedCharging() { setForcedChargingActive(false); }

    // ------------ grid-optimized target

    /**
     * Pset = min(InverterMax, GridCap + max(0, Production - Consumption))
     */
    public int computeGridOptimizedChargeTarget() {
        try {
            BatteryStatusResponse s = getCurrentBatteryStatus();
            if (s == null) return Math.max(0, gridImportLimitWatt); // conservative fallback
            int production = Math.max(0, s.getProductionW());
            int consumption = Math.max(0, s.getConsumptionW());
            int pvSurplus = Math.max(0, production - consumption);
            int base = Math.max(0, gridImportLimitWatt) + pvSurplus;
            int target = Math.min(getInverterMaxWatt(), base);
            return Math.max(0, target);
        } catch (Exception ex) {
            return defaultChargeWatt;
        }
    }

    // ------------ HOLD ticks used by scheduler/UI

    /** FE/manual hold tick. Returns true to keep holding; false to end hold. */
    public boolean manualHoldTick() { return applyHoldTick(false); }

    /** Planned-window hold tick. Returns true to keep holding; false to end hold. */
    public boolean scheduleHoldTick() { return applyHoldTick(true); }

    /** Reserve bridge: use its own stop level without changing the seasonal charge ceiling. */
    public boolean demandHoldTick(int stopRsoc) { return applyHoldTick(true, stopRsoc); }

    public synchronized boolean scheduleHoldTick(long expectedGeneration) {
        return expectedGeneration == controlGeneration && !manualIdleActive && applyHoldTick(true);
    }

    private synchronized boolean applyHoldTick(boolean scheduledWindow) {
        return applyHoldTick(scheduledWindow, currentTargetStateOfCharge());
    }

    private synchronized boolean applyHoldTick(boolean scheduledWindow, int stopRsoc) {
        if (isBatteryNotConfigured()) return false;
        if (automaticHandbackPending) { resetToAutomaticMode(true); return false; }
        // A planned callback must not reassert control after an explicit user handback.
        if (!scheduledWindow && !forcedChargingActive) return false;

        long now = System.currentTimeMillis();
        int rsoc = getRelativeStateOfCharge();

        // Manual idle hold: prioritize by setting ~1W and extending the lease
        if (manualIdleActive) {
            boolean okTiny = pauseWithTinySetpoint();
            if (!okTiny) {
                LogFilter.logWarn(BatteryManagementService.class,
                        "Manual Idle Hold active but failed to set tiny setpoint. Releasing to EM.");
                return false;
            }
            acquireOwner(ControlOwner.MANUAL, manualIdleHoldMs > 0 ? manualIdleHoldMs : manualHoldMs);
            LogFilter.logDebug(BatteryManagementService.class,
                    "Manual Idle Hold active -> keep {}W, lease extended to {}.",
                    lastSetpointW, Instant.ofEpochMilli(ownerValidUntil.get()));
            return true;
        }

        // RSOC cap
        int targetRsoc = Math.min(currentTargetStateOfCharge(), Math.max(0, stopRsoc));
        if (rsoc >= targetRsoc) {
            returnToConfiguredControl(true);
            return false;
        }

        // Only keep owner/hold below target RSOC when we actually need to charge (targetW > 0)
        int targetW = scheduledWindow ? computeGridOptimizedChargeTarget() : getDefaultChargingPointWatts();

        if (targetW <= 0) {
            // No active charging need: do not take or keep control.
            LogFilter.logDebug(BatteryManagementService.class,
                    "Computed targetW <= 0 ({}W). Not acquiring owner; letting EM control.", targetW);
            return false; // end hold for this window
        }

        boolean ok = setChargeWatts(targetW);
        if (!ok) return false;
        nightIdleActive = false;

        // Only hold ownership while we are charging
        acquireOwner(scheduledWindow ? ControlOwner.SCHEDULE : ControlOwner.MANUAL,
                scheduledWindow ? scheduleHoldMs : manualHoldMs);

        LogFilter.logInfo(BatteryManagementService.class,
                "Charging active at {}W (owner {}).", targetW, scheduledWindow ? "SCHEDULE" : "MANUAL");
        return true;
    }

    public long getNightEndMillis(long referenceEpochMs) {
        int nightStartHour = getNightStartHour();
        int nightEndHour   = getNightEndHour();
        validateNightHours(nightStartHour, nightEndHour);

        java.time.ZonedDateTime ref =
                java.time.Instant.ofEpochMilli(referenceEpochMs).atZone(java.time.ZoneId.systemDefault());
        java.time.ZonedDateTime todayEnd =
                ref.withHour(nightEndHour).withMinute(0).withSecond(0).withNano(0);

        if (nightStartHour == nightEndHour) {
            return !ref.isAfter(todayEnd)
                    ? todayEnd.toInstant().toEpochMilli()
                    : todayEnd.plusDays(1).toInstant().toEpochMilli();
        }

        if (nightStartHour < nightEndHour) {
            return ref.isBefore(todayEnd)
                    ? todayEnd.toInstant().toEpochMilli()
                    : todayEnd.plusDays(1).toInstant().toEpochMilli();
        } else {
            return (ref.getHour() >= nightStartHour)
                    ? todayEnd.plusDays(1).toInstant().toEpochMilli()
                    : todayEnd.toInstant().toEpochMilli();
        }
    }

    private static void validateNightHours(int start, int end) {
        if (start < 0 || start > 23 || end < 0 || end > 23) {
            throw new IllegalArgumentException("Invalid night hours: " + start + " to " + end);
        }
    }

    private int currentTargetStateOfCharge() {
        return seasonalTargetStateOfChargeService.getCurrentTargetStateOfCharge();
    }

}
