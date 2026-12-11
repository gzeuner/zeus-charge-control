package de.zeus.power.util;

import de.zeus.power.entity.ChargingSchedule;
import de.zeus.power.service.BatteryCapacityService;
import de.zeus.power.service.BatteryManagementService;
import de.zeus.power.service.SeasonalTargetStateOfChargeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests the wait-for-cheaper-window heuristic to ensure it selects valid cheaper slots
 * and respects RSOC floor constraints.
 * Author: Guido Zeuner
 */
class ChargingUtilsTest {

    private ChargingUtils utils;
    private BatteryManagementService bms;
    private BatteryCapacityService batteryCapacityService;
    private SeasonalTargetStateOfChargeService seasonalTargetStateOfChargeService;

    @BeforeEach
    void setUp() {
        bms = mock(BatteryManagementService.class);
        batteryCapacityService = mock(BatteryCapacityService.class);
        seasonalTargetStateOfChargeService = mock(SeasonalTargetStateOfChargeService.class);
        utils = new ChargingUtils();
        inject(utils, "batteryManagementService", bms);
        inject(utils, "batteryCapacityService", batteryCapacityService);
        inject(utils, "seasonalTargetStateOfChargeService", seasonalTargetStateOfChargeService);
        inject(utils, "chargingPointInWatt", 4600);
        inject(utils, "waitMinSavingsCt", 1.0);
        inject(utils, "waitMinSavingsPct", 0.05);
        inject(utils, "waitMaxDelayMinutes", 120);
        inject(utils, "rsocMinFloor", 15);
        inject(utils, "defaultRsocDropPerHour", 3.0);
        when(batteryCapacityService.resolveTotalCapacityWh()).thenReturn(10_000);
        when(seasonalTargetStateOfChargeService.getCurrentTargetStateOfCharge()).thenReturn(90);
    }

    @Test
    void calculatesHourlyPeriodsFromWattHoursAndChargingPower() {
        assertEquals(8000, utils.calculateRequiredCapacity(10));
        assertEquals(2, utils.calculateRequiredPeriods(8000, 24));
        assertEquals(1, utils.calculateRequiredPeriods(4140, 24));
        assertEquals(2, utils.calculateRequiredPeriods(4600, 24));
        assertEquals(0, utils.calculateRequiredPeriods(0, 24));
        assertEquals(1, utils.calculateRequiredPeriods(8000, 1));
        assertEquals(2, utils.calculateDynamicMaxChargingPeriods(8, 1.0, 0));
    }

    @Test
    void retainsEqualPriceWindowsAndDoesNotRejectExpensiveSchedules() {
        long now = System.currentTimeMillis();
        ChargingSchedule first = schedule(now + 60_000, now + 3_659_000, 40.0);
        ChargingSchedule second = schedule(now + 3_660_000, now + 7_259_000, 40.0);
        assertEquals(2, utils.validateSchedulesForCheaperOptions(java.util.Set.of(first, second)).size());
        assertTrue(utils.isValidSchedule(first, now, java.util.Set.of(), List.of()));
    }

    @Test
    void shouldWaitForCheaperWindow_whenCheaperSoonAndRsocSafe() {
        long now = System.currentTimeMillis();
        ChargingSchedule current = schedule(now + 10_000, now + 3_610_000, 13.0);
        ChargingSchedule cheaperSoon = schedule(now + 30_000, now + 3_630_000, 6.0);
        List<ChargingSchedule> future = List.of(cheaperSoon, current);

        when(bms.getRelativeStateOfCharge()).thenReturn(50);
        when(bms.getRsocHistory()).thenReturn(history(now, 50, 49)); // mild drop

        Optional<ChargingSchedule> decision = utils.shouldWaitForCheaperWindow(current, future, bms);

        assertTrue(decision.isPresent(), "Cheaper near-term window should be chosen");
        assertEquals(cheaperSoon.getStartTimestamp(), decision.get().getStartTimestamp());
    }

    @Test
    void shouldNotWait_whenRsocWouldDropBelowFloor() {
        long now = System.currentTimeMillis();
        ChargingSchedule current = schedule(now + 10_000, now + 3_610_000, 13.0);
        ChargingSchedule cheaperLate = schedule(now + 90 * 60_000, now + 93 * 60_000, 6.0); // 90 min later
        List<ChargingSchedule> future = List.of(cheaperLate, current);

        when(bms.getRelativeStateOfCharge()).thenReturn(20);
        // Fast drop history -> projection below floor
        when(bms.getRsocHistory()).thenReturn(history(now - 3_600_000, 40, 20));

        Optional<ChargingSchedule> decision = utils.shouldWaitForCheaperWindow(current, future, bms);

        assertTrue(decision.isEmpty(), "Should not wait if RSOC projection violates safety floor");
    }

    @Test void currentHouseholdLoadPreventsWaitingAfterAFlatHistory() {
        long now = System.currentTimeMillis();
        var status = new de.zeus.power.model.BatteryStatusResponse();
        status.setConsumptionW(4000);
        when(bms.getCurrentBatteryStatus()).thenReturn(status);
        when(bms.getRelativeStateOfCharge()).thenReturn(50);
        when(bms.getRsocHistory()).thenReturn(List.of(Map.entry(now - 600_000, 50), Map.entry(now, 50)));
        var current = schedule(now, now + 3_600_000, 40);
        var later = schedule(now + 3_600_000, now + 10_800_000, 10);
        assertTrue(utils.shouldWaitForCheaperWindow(current, List.of(later), bms).isEmpty());
        assertTrue(utils.projectRsocAt(now + 3_600_000, 50, bms) <= 10);
    }

    @Test void recentFastDischargeIsNotHiddenByEarlierCharging() {
        long now = System.currentTimeMillis();
        var history = List.of(Map.entry(now - 3_600_000, 30), Map.entry(now - 600_000, 50), Map.entry(now, 40));
        assertTrue(utils.estimateRsocAt(now + 30 * 60_000, 40, history) <= 11);
    }

    @Test void energyLostBetweenCheapWindowsCanMakeWaitingInfeasible() {
        long now = System.currentTimeMillis();
        when(bms.getRelativeStateOfCharge()).thenReturn(30);
        var current = schedule(now, now + 3_600_000, 40);
        var first = schedule(now + 600_000, now + 4_200_000, 10);
        var muchLater = schedule(now + 10 * 3_600_000, now + 11 * 3_600_000, 10);
        // Raw energy in the two windows is sufficient; the intervening household demand makes it insufficient.
        assertTrue(utils.shouldWaitForCheaperWindow(current, List.of(first, muchLater), bms).isEmpty());
    }

    @Test void quarterHourCapacityIncludesChargingLossesAndOverlapsAreNotDoubleCounted() {
        long now = System.currentTimeMillis();
        assertEquals(1035, utils.deliverableWh(now, now + 900_000), 0.1);
        when(bms.getRelativeStateOfCharge()).thenReturn(50);
        var current = schedule(now, now + 3_600_000, 40);
        var shortWindow = schedule(now + 60_000, now + 960_000, 10);
        assertTrue(utils.shouldWaitForCheaperWindow(current, List.of(shortWindow, shortWindow), bms).isEmpty());
    }

    @Test void targetReachedAtNightHandsBackWhenQuietHoursAreDisabled() {
        when(bms.getRelativeStateOfCharge()).thenReturn(90);
        long night = java.time.ZonedDateTime.now().withHour(NightConfig.getNightStartHour()).toInstant().toEpochMilli();
        utils.handleAutomaticModeTransition(night);
        org.mockito.Mockito.verify(bms).resetToAutomaticMode();
    }

    @Test void quietHoursDoNotTemporarilyHandBackBeforeTheHoldTickPauses() {
        when(bms.getRelativeStateOfCharge()).thenReturn(90);
        inject(utils, "nightChargingIdle", true);
        long night = java.time.ZonedDateTime.now().withHour(NightConfig.getNightStartHour()).toInstant().toEpochMilli();
        utils.handleAutomaticModeTransition(night);
        org.mockito.Mockito.verify(bms, org.mockito.Mockito.never()).resetToAutomaticMode();
    }

    @Test void solarDeferralRequiresEnoughGridChargingTimeAfterTheDelay() {
        long now = System.currentTimeMillis();
        when(bms.getRelativeStateOfCharge()).thenReturn(55);
        var window = schedule(now, now + 3_600_000, 30);
        assertTrue(utils.canDeferChargingUntil(now + 60_000, List.of(window), bms));
        assertFalse(utils.canDeferChargingUntil(now + 30 * 60_000, List.of(window), bms));
        assertFalse(utils.canDeferChargingUntil(now + 3_600_000, List.of(window), bms));
    }

    private ChargingSchedule schedule(long start, long end, double price) {
        ChargingSchedule s = new ChargingSchedule();
        s.setStartTimestamp(start);
        s.setEndTimestamp(end);
        s.setPrice(price);
        return s;
    }

    private List<Map.Entry<Long, Integer>> history(long base, int startRsoc, int endRsoc) {
        List<Map.Entry<Long, Integer>> h = new ArrayList<>();
        h.add(Map.entry(base, startRsoc));
        h.add(Map.entry(base + 3_000, endRsoc));
        return h;
    }

    private static void inject(Object target, String fieldName, Object value) {
        try {
            var field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
