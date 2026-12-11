package de.zeus.power.util;

import de.zeus.power.config.LogFilter;
import de.zeus.power.entity.ChargingSchedule;
import de.zeus.power.entity.MarketPrice;
import de.zeus.power.repository.ChargingScheduleRepository;
import de.zeus.power.service.BatteryCapacityService;
import de.zeus.power.service.BatteryManagementService;
import de.zeus.power.service.ChargingManagementService;
import de.zeus.power.service.SeasonalTargetStateOfChargeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Copyright 2025 Guido Zeuner - https://tiny-tool.de
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * ...
 *
 * Collection of charging-related helper functions: schedule validation, dynamic thresholds,
 * RSOC projections, and wait/defer heuristics used by the management service.
 */
@Component
public class ChargingUtils {
    private static final DateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
    private static final int MINIMUM_CHARGING_PERIODS = 2;

    @Value("${battery.inverter.max.watts:4600}")
    private int chargingPointInWatt;

    @Value("${battery.grid.import.limit.watts:4600}")
    private int gridChargeWatts = 4600;

    @Value("${battery.charging.efficiency:0.9}")
    private double chargingEfficiency = 0.9;

    public double deliverableWh(long start, long end) {
        return Math.max(0L, end - start) / 3_600_000.0 * Math.max(0, Math.min(gridChargeWatts, chargingPointInWatt))
                * Math.max(0.01, Math.min(1.0, chargingEfficiency));
    }

    @Value("${battery.nightChargingIdle:false}")
    private volatile boolean nightChargingIdle;

    @Value("${battery.handback.debounce.ms:60000}")
    private long handBackDebounceMs;

    // Decision parameters for the "wait" heuristic ---
    /** Minimum absolute price advantage (ct/kWh) required before waiting is considered. */
    @Value("${scheduling.wait.min.savings.ct:1.0}")
    private double waitMinSavingsCt;

    /** Minimum relative price advantage (e.g. 0.05 = 5%). */
    @Value("${scheduling.wait.min.savings.pct:0.05}")
    private double waitMinSavingsPct;

    /** Maximum delay in minutes we accept while waiting for a cheaper window. */
    @Value("${scheduling.wait.max.delay.minutes:120}")
    private int waitMaxDelayMinutes;

    /** RSOC safety floor (%) we should not undershoot while waiting. */
    @Value("${battery.rsoc.min.floor:15}")
    private int rsocMinFloor;

    @Value("${scheduling.reserve.buffer.pct:5}")
    private int reserveBuffer = 5;

    /** Fallback hourly RSOC drop (%) when history is missing or not meaningful. */
    @Value("${battery.rsoc.drop.default.per.hour:3.0}")
    private double defaultRsocDropPerHour;

    @Value("${scheduling.wait.max.defer.hours:6}")
    private int dayDeferHours;
    @Value("${scheduling.wait.min.price.diff.cents:0.5}")
    private double daySavingsCt;
    @Value("${scheduling.wait.relative.drop.pct:5}")
    private double dayDropPct;

    private final AtomicLong lastHandBackTs = new AtomicLong(0L);

    @Autowired
    private BatteryManagementService batteryManagementService;
    @Autowired
    private SeasonalTargetStateOfChargeService seasonalTargetStateOfChargeService;
    @Autowired
    private BatteryCapacityService batteryCapacityService;

    @jakarta.annotation.PostConstruct
    void restoreNightConfiguration() {
        nightChargingIdle = batteryManagementService.isNightChargingIdle();
    }

    // ---- validation & calculations (existing) ----

    public boolean isValidSchedule(ChargingSchedule schedule, long currentTime, Set<ChargingSchedule> validatedSchedules, List<MarketPrice> marketPrices) {
        if (isScheduleExpired(schedule, currentTime)) return false;
        if (isScheduleOverlapping(schedule, validatedSchedules)) return false;

        return true;
    }

    public double calculateRequiredCapacity(int currentRsoc) {
        int targetRsoc = currentTargetStateOfCharge();
        double totalCapacityWh = batteryCapacityService.resolveTotalCapacityWh();
        double currentCapacity = currentRsoc * totalCapacityWh / 100.0;
        double targetCapacity = targetRsoc * totalCapacityWh / 100.0;
        return targetCapacity - currentCapacity; // Wh
    }

    public int calculateRequiredPeriods(double requiredCapacity, int totalPeriods) {
        double hourlyEnergy = deliverableWh(0, 3_600_000L);
        if (hourlyEnergy <= 0) return 0;
        int requiredPeriods = (int) Math.ceil(Math.max(0, requiredCapacity) / hourlyEnergy);
        return Math.min(requiredPeriods, Math.max(0, totalPeriods));
    }

    public List<ChargingSchedule> getFutureChargingSchedules(List<ChargingSchedule> schedules, long currentTime) {
        return schedules.stream()
                .filter(schedule -> schedule.getEndTimestamp() > currentTime)
                .sorted(Comparator.comparingLong(ChargingSchedule::getStartTimestamp))
                .collect(Collectors.toList());
    }

    public void handleAutomaticModeTransition(long currentTimeMillis) {
        if (batteryManagementService.isManualIdleActive() || batteryManagementService.isNightIdleActive()) return;

        boolean isNight = isNight(currentTimeMillis);
        int currentRsoc = batteryManagementService.getRelativeStateOfCharge();

        int targetRsoc = currentTargetStateOfCharge();
        if (currentRsoc >= targetRsoc) {
            // Hold ticks enforce the zero-watt night pause; do not briefly hand back between them.
            if (isNight && nightChargingIdle) return;
            long last = lastHandBackTs.get();
            long now = System.currentTimeMillis();
            if (now - last < handBackDebounceMs) return;

            if (batteryManagementService.resetToAutomaticMode()) lastHandBackTs.set(now);
        }
    }

    public boolean isNightChargingIdle() { return nightChargingIdle; }

    public void setNightChargingIdle(boolean nightChargingIdle) {
        this.nightChargingIdle = nightChargingIdle;
        LogFilter.logInfo(ChargingManagementService.class, "Night charging idle mode set to: {}", nightChargingIdle);
    }

    public static boolean isNight(long currentTimeMillis) {
        int nightStartHour = NightConfig.getNightStartHour();
        int nightEndHour = NightConfig.getNightEndHour();
        validateNightHours(nightStartHour, nightEndHour);

        ZonedDateTime currentTime = Instant.ofEpochMilli(currentTimeMillis).atZone(ZoneId.systemDefault());
        ZonedDateTime nightStart = currentTime.withHour(nightStartHour).withMinute(0).withSecond(0).withNano(0);
        ZonedDateTime nightEnd = currentTime.withHour(nightEndHour).withMinute(0).withSecond(0).withNano(0);

        if (nightStartHour > nightEndHour) {
            if (currentTime.getHour() < nightEndHour) {
                nightStart = nightStart.minusDays(1);
            } else {
                nightEnd = nightEnd.plusDays(1);
            }
        } else if (nightStartHour == nightEndHour) {
            return true;
        }

        return !currentTime.isBefore(nightStart) && currentTime.isBefore(nightEnd);
    }

    public void createAndLogChargingSchedule(MarketPrice period, ChargingScheduleRepository repository, java.text.DateFormat dateFormat) {
        ChargingSchedule schedule = convertToChargingSchedule(period);
        repository.save(schedule);
        LogFilter.logInfo(ChargingUtils.class, "Added new charging period: {} - {} ({} cents/kWh).",
                dateFormat.format(new Date(period.getStartTimestamp())),
                dateFormat.format(new Date(period.getEndTimestamp())),
                String.format("%.2f", period.getPriceInCentPerKWh()));
    }

    public double calculatePriceRange(List<MarketPrice> periods) {
        if (periods == null || periods.isEmpty()) return 0.0;
        double[] prices = periods.stream().mapToDouble(MarketPrice::getPriceInCentPerKWh).sorted().toArray();
        return prices[prices.length - 1] - prices[0];
    }

    public ChargingSchedule convertToChargingSchedule(MarketPrice price) {
        ChargingSchedule schedule = new ChargingSchedule();
        schedule.setStartTimestamp(price.getStartTimestamp());
        schedule.setEndTimestamp(price.getEndTimestamp());
        schedule.setPrice(price.getPriceInCentPerKWh());
        return schedule;
    }

    public Optional<MarketPrice> findCheaperFuturePeriod(MarketPrice currentPeriod, List<MarketPrice> allPeriods) {
        return allPeriods.stream()
                .filter(price -> price.getStartTimestamp() > currentPeriod.getEndTimestamp())
                .filter(price -> price.getPriceInCentPerKWh() < currentPeriod.getPriceInCentPerKWh())
                .findFirst();
    }

    public int calculateDynamicDaytimeThreshold() {
        List<Map.Entry<Long, Integer>> history = batteryManagementService.getRsocHistory();
        int targetRsoc = currentTargetStateOfCharge();
        int fallback = targetRsoc - 20;
        if (history.size() < 2) return fallback;

        Map.Entry<Long, Integer> oldest = history.get(0);
        Map.Entry<Long, Integer> latest = history.get(history.size() - 1);
        long diffMin = (latest.getKey() - oldest.getKey()) / 60000;
        if (diffMin <= 0) return fallback;

        double dropPerHour = (oldest.getValue() - latest.getValue()) / (diffMin / 60.0);
        int threshold = (int) Math.max(targetRsoc - (dropPerHour * 2), targetRsoc - 30);
        return Math.min(threshold, targetRsoc);
    }

    public boolean adjustForCheaperFutureSchedule(ChargingSchedule currentSchedule, List<ChargingSchedule> schedulesToEvaluate,
                                                  ChargingScheduleRepository repository) {
        if (currentSchedule == null || schedulesToEvaluate == null || schedulesToEvaluate.isEmpty()) return false;

        double dynamicTolerance = clampTolerance(calculateDynamicTolerance(schedulesToEvaluate,
                batteryManagementService.getRelativeStateOfCharge()));
        double priceTolerance = currentSchedule.getPrice() * dynamicTolerance;

        Optional<ChargingSchedule> cheaperFuture = schedulesToEvaluate.stream()
                .filter(s -> s.getStartTimestamp() > currentSchedule.getStartTimestamp())
                .filter(s -> s.getPrice() + priceTolerance < currentSchedule.getPrice())
                .min(Comparator.comparingDouble(ChargingSchedule::getPrice));

        if (cheaperFuture.isPresent() && !repository.existsByStartEndAndPrice(
                cheaperFuture.get().getStartTimestamp(), cheaperFuture.get().getEndTimestamp(), cheaperFuture.get().getPrice())) {
            ChargingSchedule newSchedule = copySchedule(cheaperFuture.get());
            repository.save(newSchedule);
            return true;
        }
        return false;
    }

    public Set<ChargingSchedule> collectAndOptimizeSchedules(List<MarketPrice> periods) {
        if (periods == null || periods.isEmpty()) return Collections.emptySet();
        Set<ChargingSchedule> schedules = new HashSet<>();
        for (MarketPrice p : periods) {
            if (p.getStartTimestamp() < p.getEndTimestamp()) schedules.add(convertToChargingSchedule(p));
        }
        return schedules;
    }

    public void removeExcessChargingPeriods(List<ChargingSchedule> existingSchedules, int periodsToRemove,
                                            ChargingScheduleRepository repository, Map<Long, ScheduledFuture<?>> scheduledTasks) {
        int removeCount = Math.min(periodsToRemove, existingSchedules.size());
        LogFilter.logInfo(ChargingUtils.class, "Removing {} excess charging period(s). Existing={}", removeCount, existingSchedules.size());
        for (int i = 0; i < removeCount; i++) {
            ChargingSchedule s = existingSchedules.get(existingSchedules.size() - 1 - i);
            cancelTask(s.getId(), scheduledTasks);
            cancelTask(s.getEndTimestamp(), scheduledTasks);
            repository.delete(s);
            LogFilter.logInfo(ChargingUtils.class, "Removed excess schedule: {} - {} ({} ct/kWh).",
                    DATE_FORMAT.format(new Date(s.getStartTimestamp())),
                    DATE_FORMAT.format(new Date(s.getEndTimestamp())),
                    String.format(Locale.ROOT, "%.2f", s.getPrice()));
        }
    }

    public void cancelTask(long scheduleId, Map<Long, ScheduledFuture<?>> scheduledTasks) {
        ScheduledFuture<?> task = scheduledTasks.remove(scheduleId);
        if (task != null) task.cancel(true);
    }

    public void cleanUpExpiredSchedules(ChargingScheduleRepository repository, Map<Long, ScheduledFuture<?>> scheduledTasks) {
        long now = System.currentTimeMillis();

        List<ChargingSchedule> all = repository.findAll();
        all.stream().filter(s -> s.getEndTimestamp() < now).forEach(repository::delete);

        List<ChargingSchedule> future = all.stream().filter(s -> s.getStartTimestamp() > now).collect(Collectors.toList());
        future.parallelStream().forEach(s -> {
            if (adjustForCheaperFutureSchedule(s, future, repository)) cancelTask(s.getId(), scheduledTasks);
        });

        List<ChargingSchedule> optimizedFuture = optimizeRemainingSchedules(future);
        optimizedFuture.parallelStream().forEach(repository::save);
    }

    public int calculateDynamicMaxChargingPeriods(int totalPeriods, double priceRange, int currentRsoc) {
        double requiredCapacity = calculateRequiredCapacity(currentRsoc);
        if (requiredCapacity <= 0) return 0;

        int basePeriods = (int) Math.ceil(requiredCapacity / chargingPointInWatt);
        basePeriods += priceRange < 0.5 ? 2 : (priceRange > 3.0 ? -1 : 0);
        basePeriods = totalPeriods <= 5 ? Math.min(basePeriods + 1, totalPeriods)
                : totalPeriods > 10 ? Math.max(basePeriods - 1, MINIMUM_CHARGING_PERIODS) : basePeriods;

        return Math.max(MINIMUM_CHARGING_PERIODS, Math.min(basePeriods, totalPeriods));
    }

    public Set<ChargingSchedule> validateSchedulesForCheaperOptions(Set<ChargingSchedule> schedules) {
        if (schedules == null || schedules.isEmpty()) return Collections.emptySet();

        // Keep distinct time windows, including windows with equal prices.
        // Overlapping windows are checked when the schedules are saved.
        return schedules.stream()
                .collect(Collectors.toMap(
                        s -> s.getStartTimestamp() + "-" + s.getEndTimestamp(),
                        s -> s,
                        (first, second) -> first.getPrice() <= second.getPrice() ? first : second))
                .values().stream().collect(Collectors.toSet());
    }

    public boolean isTaskUpToDate(ScheduledFuture<?> task, ChargingSchedule schedule) {
        long actualEndTime = System.currentTimeMillis() + task.getDelay(TimeUnit.MILLISECONDS);
        return Math.abs(schedule.getEndTimestamp() - actualEndTime) <= 1000;
    }

    public List<MarketPrice> filterFuturePeriods(List<MarketPrice> periods) {
        long now = System.currentTimeMillis();
        return periods.stream().filter(p -> p.getStartTimestamp() > now).collect(Collectors.toList());
    }

    public double calculateDynamicTolerance(List<ChargingSchedule> allSchedules, double rsoc) {
        double avg = allSchedules.stream().mapToDouble(ChargingSchedule::getPrice).average().orElse(0.0);
        double std = Math.sqrt(allSchedules.stream().mapToDouble(s -> Math.pow(s.getPrice() - avg, 2)).average().orElse(0.0));
        int futureCount = (int) allSchedules.stream().filter(s -> s.getStartTimestamp() > System.currentTimeMillis()).count();
        return calculateBaseTolerance(avg, rsoc) + calculateVolatilityFactor(std, avg, futureCount);
    }

    public List<ChargingSchedule> optimizeRemainingSchedules(List<ChargingSchedule> schedules) {
        double min = schedules.stream().mapToDouble(ChargingSchedule::getPrice).min().orElse(Double.MAX_VALUE);
        double range = schedules.stream().mapToDouble(ChargingSchedule::getPrice).max().orElse(min) - min;
        return schedules.stream()
                .sorted(Comparator.comparingDouble(ChargingSchedule::getPrice))
                .filter(s -> range == 0 || ((s.getPrice() - min) / range) < 0.3)
                .collect(Collectors.toList());
    }

    /**
     * ======= Decide whether waiting is better than starting now =======
     * Criteria:
     * 1) Sufficient savings: candidate is cheaper than the current window (absolute or percentage threshold).
     * 2) RSOC risk acceptable: projected RSOC by the candidate >= rsocMinFloor.
     * 3) Enough time: accumulated windows from the candidate onward deliver enough energy to reach target SoC.
     */
    public Optional<ChargingSchedule> shouldWaitForCheaperWindow(ChargingSchedule currentWindow,
                                                                 List<ChargingSchedule> futureWindows,
                                                                 BatteryManagementService bms) {
        long now = System.currentTimeMillis();
        boolean day = !isNight(now);
        long latestStart = now + Math.max(0, waitMaxDelayMinutes) * 60_000L;
        long dayEnd = now + Math.max(0, dayDeferHours) * 3_600_000L;

        // Candidates: within acceptable delay and cheaper than the current window
        List<ChargingSchedule> candidates = futureWindows.stream()
                .filter(s -> s.getStartTimestamp() > now)
                .filter(s -> (s.getStartTimestamp() <= latestStart
                        && isSignificantlyCheaper(currentWindow.getPrice(), s.getPrice()))
                        || (day && !isNight(s.getStartTimestamp()) && s.getStartTimestamp() <= dayEnd
                        && cheaper(currentWindow.getPrice(), s.getPrice(), daySavingsCt, dayDropPct / 100)))
                .sorted(Comparator.comparingDouble(ChargingSchedule::getPrice)
                        .thenComparingLong(ChargingSchedule::getStartTimestamp))
                .toList();

        if (candidates.isEmpty()) return Optional.empty();

        int currentRsoc = bms.getRelativeStateOfCharge();

        for (ChargingSchedule cand : candidates) {
            // (2) RSOC projection until the candidate start time
            int projectedRsocAtStart = projectRsocAt(cand.getStartTimestamp(), currentRsoc, bms);
            if (projectedRsocAtStart <= rsocMinFloor + Math.max(0, reserveBuffer)) {
                LogFilter.logDebug(ChargingUtils.class,
                        "Wait-check: reject {} ({}): RSOC projection {}% < floor {}%.",
                        DATE_FORMAT.format(new Date(cand.getStartTimestamp())), cand.getPrice(),
                        projectedRsocAtStart, rsocMinFloor);
                continue;
            }

            // (3) Check if time/power from the candidate window can reach target SoC
            double deficitWh = Math.max(0.0, (currentTargetStateOfCharge() - projectedRsocAtStart)
                    * (batteryCapacityService.resolveTotalCapacityWh() / 100.0));
            double deliverableWh = computeDeliverableEnergyFrom(cand, futureWindows);
            boolean timeSufficient = deliverableWh >= deficitWh && canReachTargetFrom(cand, futureWindows, projectedRsocAtStart, bms);

            if (!timeSufficient) {
                LogFilter.logDebug(ChargingUtils.class,
                        "Wait-check: reject {} ({} ct/kWh): deliverableWh {} < deficitWh {}.",
                        DATE_FORMAT.format(new Date(cand.getStartTimestamp())), cand.getPrice(),
                        Math.round(deliverableWh), Math.round(deficitWh));
                continue;
            }

            // All criteria met -> choose to wait
            LogFilter.logInfo(ChargingUtils.class,
                    "Wait-check: choose to WAIT for {} (price {} < {}); RSOC@start={}%, deliverableWh~{}.",
                    DATE_FORMAT.format(new Date(cand.getStartTimestamp())),
                    String.format(Locale.ROOT, "%.2f", cand.getPrice()),
                    String.format(Locale.ROOT, "%.2f", currentWindow.getPrice()),
                    projectedRsocAtStart,
                    Math.round(deliverableWh));
            return Optional.of(cand);
        }

        return Optional.empty();
    }

    // --- Helper functions for shouldWaitForCheaperWindow ---

    private boolean isSignificantlyCheaper(double currentPriceCt, double candidatePriceCt) {
        return cheaper(currentPriceCt, candidatePriceCt, waitMinSavingsCt, waitMinSavingsPct);
    }

    private boolean cheaper(double currentPriceCt, double candidatePriceCt, double absolute, double relative) {
        double absDelta = currentPriceCt - candidatePriceCt;
        double pctDelta = currentPriceCt == 0 ? 0 : absDelta / Math.abs(currentPriceCt);
        return absDelta > 0 && (absDelta >= absolute || pctDelta >= relative);
    }

    /**
     * RSOC projection to a target time based on history.
     * If history is missing/short, defaultRsocDropPerHour is used.
     */
    public int estimateRsocAt(long targetEpochMs, int currentRsoc, List<Map.Entry<Long, Integer>> history) {
        if (targetEpochMs <= System.currentTimeMillis()) return currentRsoc;

        double dropPerHour = deriveDropPerHour(history);
        double hours = (targetEpochMs - System.currentTimeMillis()) / 3600_000.0;
        int projected = (int) Math.round(currentRsoc - dropPerHour * hours);
        return Math.max(0, Math.min(100, projected));
    }

    /** Include current net household load so a formerly flat or charging history cannot hide demand. */
    public int projectRsocAt(long targetEpochMs, int currentRsoc, BatteryManagementService bms) {
        double drop = projectedDropPerHour(bms);
        double hours = Math.max(0L, targetEpochMs - System.currentTimeMillis()) / 3_600_000.0;
        return (int) Math.max(0, Math.min(100, Math.floor(currentRsoc - drop * hours)));
    }

    private double projectedDropPerHour(BatteryManagementService bms) {
        double drop = deriveDropPerHour(bms.getRsocHistory());
        var status = bms.getCurrentBatteryStatus();
        double capacity = batteryCapacityService.resolveTotalCapacityWh();
        if (status != null && capacity > 0) {
            double netLoad = Math.max(0.0, (double) status.getConsumptionW() - status.getProductionW());
            drop = Math.max(drop, netLoad * 100.0 / capacity);
        }
        return drop;
    }

    /** A solar delay must leave both the reserve and sufficient planned grid-charge time intact. */
    public boolean canDeferChargingUntil(long until, List<ChargingSchedule> windows, BatteryManagementService bms) {
        int projected = projectRsocAt(until, bms.getRelativeStateOfCharge(), bms);
        if (projected <= rsocMinFloor + Math.max(0, reserveBuffer)) return false;
        var remaining = windows.stream().filter(s -> s.getEndTimestamp() > until)
                .map(s -> {
                    var clipped = copySchedule(s);
                    clipped.setStartTimestamp(Math.max(until, s.getStartTimestamp()));
                    return clipped;
                }).sorted(Comparator.comparingLong(ChargingSchedule::getStartTimestamp)).toList();
        if (remaining.isEmpty()) return false;
        int atStart = projectRsocAt(remaining.getFirst().getStartTimestamp(), bms.getRelativeStateOfCharge(), bms);
        return atStart > rsocMinFloor + Math.max(0, reserveBuffer)
                && canReachTargetFrom(remaining.getFirst(), remaining, atStart, bms);
    }

    private boolean canReachTargetFrom(ChargingSchedule start, List<ChargingSchedule> windows, int rsoc,
                                       BatteryManagementService bms) {
        double capacity = batteryCapacityService.resolveTotalCapacityWh();
        double energy = rsoc * capacity / 100.0;
        double target = currentTargetStateOfCharge() * capacity / 100.0;
        double floor = (rsocMinFloor + Math.max(0, reserveBuffer)) * capacity / 100.0;
        double loadWatts = projectedDropPerHour(bms) * capacity / 100.0;
        long coveredUntil = start.getStartTimestamp();
        long horizon = coveredUntil + 12L * 3_600_000L;
        for (var window : windows.stream().filter(s -> s.getStartTimestamp() >= start.getStartTimestamp()
                && s.getStartTimestamp() < horizon).sorted(Comparator.comparingLong(ChargingSchedule::getStartTimestamp)).toList()) {
            long windowStart = Math.max(coveredUntil, window.getStartTimestamp());
            energy -= Math.max(0L, windowStart - coveredUntil) / 3_600_000.0 * loadWatts;
            if (energy <= floor) return false;
            long windowEnd = Math.min(horizon, window.getEndTimestamp());
            energy = Math.min(capacity, energy + deliverableWh(windowStart, windowEnd));
            if (energy >= target) return true;
            coveredUntil = Math.max(coveredUntil, windowEnd);
        }
        return false;
    }

    private double deriveDropPerHour(List<Map.Entry<Long, Integer>> history) {
        if (history == null || history.size() < 2) return defaultRsocDropPerHour;

        Map.Entry<Long, Integer> first = history.get(0);
        Map.Entry<Long, Integer> last  = history.get(history.size() - 1);
        long dtMs = Math.max(1L, last.getKey() - first.getKey());
        double dh = dtMs / 3600_000.0;
        if (dh <= 0.05) return defaultRsocDropPerHour; // ~3min

        double drop = Math.max(0.0, first.getValue() - last.getValue());
        // Smoothing: clamp to reasonable bounds
        double perHour = Math.max(0.0, Math.min(20.0, drop / dh));
        // Blend with default a bit to dampen outliers
        double recentRate = 0;
        for (int i = history.size() - 2; i >= 0; i--) {
            var sample = history.get(i);
            long elapsed = last.getKey() - sample.getKey();
            if (elapsed < 180_000) continue;
            recentRate = Math.max(0, sample.getValue() - last.getValue()) / (elapsed / 3_600_000.0);
            break;
        }
        return Math.max(Math.max(0, defaultRsocDropPerHour), Math.max(recentRate, 0.7 * perHour + 0.3 * defaultRsocDropPerHour));
    }

    private double computeDeliverableEnergyFrom(ChargingSchedule startWindow, List<ChargingSchedule> allWindows) {
        // Sum windows from startWindow onward (inclusive) that lie within ~12h after start
        long horizonEnd = startWindow.getStartTimestamp() + 12L * 3600_000L;
        long startTs = startWindow.getStartTimestamp();

        List<ChargingSchedule> seq = allWindows.stream()
                .filter(s -> s.getStartTimestamp() >= startTs && s.getStartTimestamp() <= horizonEnd)
                .sorted(Comparator.comparingLong(ChargingSchedule::getStartTimestamp))
                .collect(Collectors.toList());

        double wh = 0;
        long coveredUntil = startTs;
        for (ChargingSchedule s : seq) {
            long end = Math.min(horizonEnd, s.getEndTimestamp());
            wh += deliverableWh(Math.max(coveredUntil, s.getStartTimestamp()), end);
            coveredUntil = Math.max(coveredUntil, end);
        }
        return wh;
    }

    // ---- helpers (existing) ----

    private static void validateNightHours(int start, int end) {
        if (start < 0 || start > 23 || end < 0 || end > 23) {
            throw new IllegalArgumentException("Invalid night hours: " + start + " to " + end);
        }
    }

    private boolean isScheduleExpired(ChargingSchedule schedule, long currentTime) {
        return schedule.getEndTimestamp() < currentTime;
    }

    private boolean isScheduleOverlapping(ChargingSchedule schedule, Set<ChargingSchedule> validatedSchedules) {
        return validatedSchedules.stream().anyMatch(v ->
                schedule.getStartTimestamp() < v.getEndTimestamp() && schedule.getEndTimestamp() > v.getStartTimestamp());
    }

    private double calculateVolatilityFactor(double stdDev, double avgPrice, int futureCount) {
        double maxFactor = 0.03, minFactor = 0.01;
        double volatilityAdjustment = avgPrice == 0.0 ? 0.0 : (stdDev / avgPrice);
        double scheduleAdjustment = futureCount > 10 ? 0.005 : 0.0;
        return Math.min(maxFactor, Math.max(minFactor, minFactor + (volatilityAdjustment * 0.02) + scheduleAdjustment));
    }

    private double calculateBaseTolerance(double avgPrice, double rsoc) {
        if (avgPrice <= 10.0) return 0.07;
        if (avgPrice >= 30.0) return 0.03;
        if (rsoc < 20.0) return 0.02;
        if (rsoc > 80.0) return 0.06;
        return 0.05;
    }

    private double clampTolerance(double tolerance) {
        return tolerance < 0.0 || tolerance > 1.0 ? 0.05 : tolerance;
    }

    private ChargingSchedule copySchedule(ChargingSchedule source) {
        ChargingSchedule copy = new ChargingSchedule();
        copy.setStartTimestamp(source.getStartTimestamp());
        copy.setEndTimestamp(source.getEndTimestamp());
        copy.setPrice(source.getPrice());
        return copy;
    }

    private int currentTargetStateOfCharge() {
        return seasonalTargetStateOfChargeService.getCurrentTargetStateOfCharge();
    }
}
