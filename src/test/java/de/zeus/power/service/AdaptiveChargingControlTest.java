package de.zeus.power.service;

import de.zeus.power.entity.ChargingSchedule;
import de.zeus.power.entity.MarketPrice;
import de.zeus.power.model.BatteryStatusResponse;
import de.zeus.power.model.PriceBreakdown;
import de.zeus.power.repository.ChargingScheduleRepository;
import de.zeus.power.repository.MarketPriceRepository;
import de.zeus.power.util.ChargingUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdaptiveChargingControlTest {
    private final ChargingManagementService manager = new ChargingManagementService();
    private final ChargingScheduleRepository schedules = mock(ChargingScheduleRepository.class);
    private final MarketPriceRepository prices = mock(MarketPriceRepository.class);
    private final BatteryManagementService battery = mock(BatteryManagementService.class);
    private final BatteryCapacityService capacity = mock(BatteryCapacityService.class);
    private final ChargingUtils utils = mock(ChargingUtils.class);
    private final SeasonalTargetStateOfChargeService seasonal = mock(SeasonalTargetStateOfChargeService.class);
    private final WeatherForecastService weather = mock(WeatherForecastService.class);
    private final AdaptiveChargingPlanner planner = mock(AdaptiveChargingPlanner.class);
    private final AdaptivePlanState state = new AdaptivePlanState();
    private final PriceDisplayService tariff = mock(PriceDisplayService.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final List<ChargingSchedule> stored = new ArrayList<>();

    @BeforeEach
    void configure() {
        set("chargingScheduleRepository", schedules);
        set("marketPriceRepository", prices);
        set("batteryManagementService", battery);
        set("capacityService", capacity);
        set("chargingUtils", utils);
        set("seasonalTargetStateOfChargeService", seasonal);
        set("weatherForecastService", weather);
        set("adaptiveChargingPlanner", planner);
        set("adaptivePlanState", state);
        set("adaptivePriceDisplayService", tariff);
        set("taskScheduler", scheduler);
        set("adaptiveEnabled", true);
        set("reserve", 20);
        set("reserveBuffer", 5);
        set("adaptiveEfficiency", 0.9);
        set("adaptiveMinimumLoadW", 300.0);

        var status = new BatteryStatusResponse();
        status.setRsoc(50);
        status.setConsumptionW(450);
        when(battery.getCurrentBatteryStatus()).thenReturn(status);
        when(seasonal.getCurrentTargetStateOfCharge()).thenReturn(90);
        when(battery.getDefaultChargingPointWatts()).thenReturn(4000);
        when(capacity.resolveTotalCapacityWh()).thenReturn(10_000);
        when(schedules.findAll()).thenAnswer(call -> new ArrayList<>(stored));
        when(schedules.save(any(ChargingSchedule.class))).thenAnswer(call -> {
            ChargingSchedule value = call.getArgument(0);
            value.setId((long) stored.size() + 1);
            stored.add(value);
            return value;
        });
        doAnswer(call -> { stored.remove(call.getArgument(0)); return null; })
                .when(schedules).delete(any(ChargingSchedule.class));
        when(schedules.existsByStartEndAndPrice(anyLong(), anyLong(), anyDouble()))
                .thenAnswer(call -> stored.stream().anyMatch(s ->
                        s.getStartTimestamp().equals(call.getArgument(0))
                                && s.getEndTimestamp().equals(call.getArgument(1))
                                && s.getPrice().equals(call.getArgument(2))));
        when(utils.validateSchedulesForCheaperOptions(anySet()))
                .thenAnswer(call -> call.getArgument(0));
        when(utils.isValidSchedule(any(), anyLong(), anySet(), anyList())).thenReturn(true);
        when(scheduler.schedule(any(Runnable.class), any(Date.class)))
                .thenReturn(mock(ScheduledFuture.class));
        when(scheduler.scheduleAtFixedRate(any(Runnable.class), anyLong()))
                .thenReturn(mock(ScheduledFuture.class));
        var breakdown = new PriceBreakdown();
        breakdown.setTotalBruttoCt(BigDecimal.valueOf(40));
        when(tariff.calculate(any(BigDecimal.class))).thenReturn(breakdown);
    }

    @Test
    void chosenWindowIsPersistedAndGivenToExistingExecutionScheduler() {
        long start = System.currentTimeMillis() + 120_000L;
        set("previewPvKwp", 8.0);
        when(weather.isEnabled()).thenReturn(true);
        when(weather.previewGridTarget(anyLong(), anyInt(), anyInt(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(80));
        when(weather.expectedPvWatts(anyLong(), anyDouble())).thenReturn(Optional.of(180.0));
        var slot = new AdaptiveChargingPlanner.PriceSlot(start, start + 3_600_000L, 20, 40);
        var plan = new AdaptiveChargingPlanner.Plan(List.of(slot), 75, 120, 80, 90, 25, slot.end());
        when(planner.plan(any())).thenReturn(Optional.of(plan));
        when(prices.findAll()).thenReturn(List.of(price(slot)));

        boolean used = Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(manager,
                "tryAdaptivePlan", prices.findAll(), 90));

        assertTrue(used);
        assertTrue(state.active());
        assertEquals(1, stored.size());
        assertEquals(start, stored.getFirst().getStartTimestamp());
        assertEquals(slot.end(), stored.getFirst().getEndTimestamp());
        verify(scheduler, atLeastOnce()).schedule(any(Runnable.class), any(Date.class));

        var request = ArgumentCaptor.forClass(AdaptiveChargingPlanner.Request.class);
        verify(planner).plan(request.capture());
        assertEquals(25, request.getValue().minimumSoc());
        assertEquals(80, request.getValue().preferredSoc());
        assertEquals(90, request.getValue().maximumSoc());
        assertEquals(450, request.getValue().householdW());
        assertEquals(40, request.getValue().prices().getFirst().totalCtPerKwh());
        assertEquals(180, request.getValue().expectedSolarW());

        ReflectionTestUtils.invokeMethod(manager, "tryAdaptivePlan", prices.findAll(), 90);
        assertEquals(1, stored.size(), "replanning must not duplicate an unchanged window");
        var callbacks = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler, atLeastOnce()).schedule(callbacks.capture(), any(Date.class));
        stored.getFirst().setStartTimestamp(System.currentTimeMillis() - 1);
        when(battery.isManualIdleActive()).thenReturn(true);
        callbacks.getAllValues().getFirst().run();
        verify(battery, never()).scheduleHoldTick();
        when(battery.isManualIdleActive()).thenReturn(false);
        when(battery.scheduleHoldTick()).thenReturn(true);
        callbacks.getAllValues().getFirst().run();
        verify(battery).scheduleHoldTick();
    }

    @Test
    void missingForecastKeepsLegacyFallbackAvailableWithoutChangingSchedules() {
        set("previewPvKwp", 8.0);
        when(weather.isEnabled()).thenReturn(true);
        when(weather.previewGridTarget(anyLong(), anyInt(), anyInt(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(Optional.empty());
        var slot = new AdaptiveChargingPlanner.PriceSlot(System.currentTimeMillis() + 120_000L,
                System.currentTimeMillis() + 3_720_000L, 20, 40);
        when(prices.findAll()).thenReturn(List.of(price(slot)));

        boolean used = Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(manager,
                "tryAdaptivePlan", prices.findAll(), 90));

        assertFalse(used);
        assertFalse(state.active());
        verifyNoInteractions(planner);
        verify(schedules, never()).save(any());
    }

    @Test
    void failedPersistenceCannotActivateAdaptiveControl() {
        long start = System.currentTimeMillis() + 120_000L;
        var slot = new AdaptiveChargingPlanner.PriceSlot(start, start + 3_600_000L, 20, 40);
        when(planner.plan(any())).thenReturn(Optional.of(new AdaptiveChargingPlanner.Plan(
                List.of(slot), 70, 100, 90, 90, 25, slot.end())));
        when(prices.findAll()).thenReturn(List.of(price(slot)));
        when(schedules.save(any(ChargingSchedule.class))).thenThrow(new IllegalStateException("database unavailable"));

        boolean used = Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(manager,
                "tryAdaptivePlan", prices.findAll(), 90));

        assertFalse(used);
        assertFalse(state.active());
        assertTrue(stored.isEmpty());
    }
    @Test
    void winterWithoutForecastTreatsSolarAsUnavailable() {
        when(weather.isEnabled()).thenReturn(false);
        when(seasonal.getCurrentSeasonMode())
                .thenReturn(SeasonalTargetStateOfChargeService.SeasonMode.WINTER);
        long start = System.currentTimeMillis() + 120_000L;
        var slot = new AdaptiveChargingPlanner.PriceSlot(start, start + 3_600_000L, 20, 40);
        when(planner.plan(any())).thenReturn(Optional.of(new AdaptiveChargingPlanner.Plan(
                List.of(slot), 80, 100, 90, 90, 25, slot.end())));
        when(prices.findAll()).thenReturn(List.of(price(slot)));

        boolean used = Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(manager,
                "tryAdaptivePlan", prices.findAll(), 90));

        assertTrue(used);
        var request = ArgumentCaptor.forClass(AdaptiveChargingPlanner.Request.class);
        verify(planner).plan(request.capture());
        assertEquals(0, request.getValue().expectedSolarW());
        assertTrue(request.getValue().solar().isEmpty());
        assertEquals(90, request.getValue().preferredSoc());
    }

    @Test
    void summerWithoutForecastLeavesSolarUnknown() {
        when(weather.isEnabled()).thenReturn(false);
        when(seasonal.getCurrentSeasonMode())
                .thenReturn(SeasonalTargetStateOfChargeService.SeasonMode.SUMMER);
        long start = System.currentTimeMillis() + 120_000L;
        var slot = new AdaptiveChargingPlanner.PriceSlot(start, start + 3_600_000L, 20, 40);
        when(planner.plan(any())).thenReturn(Optional.of(new AdaptiveChargingPlanner.Plan(
                List.of(slot), 70, 100, 90, 90, 25, slot.end())));
        when(prices.findAll()).thenReturn(List.of(price(slot)));

        ReflectionTestUtils.invokeMethod(manager, "tryAdaptivePlan", prices.findAll(), 90);

        var request = ArgumentCaptor.forClass(AdaptiveChargingPlanner.Request.class);
        verify(planner).plan(request.capture());
        assertEquals(-1, request.getValue().expectedSolarW());
        assertTrue(request.getValue().solar().isEmpty());
        assertEquals(90, request.getValue().preferredSoc());
    }

    @Test
    void forecastPassesEachSolarHourIntoThePlanner() {
        set("previewPvKwp", 8.0);
        when(weather.isEnabled()).thenReturn(true);
        when(weather.previewGridTarget(anyLong(), anyInt(), anyInt(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(80));
        long start = System.currentTimeMillis();
        var dark = new WeatherForecastService.PvSlice(start, start + 3_600_000L, 0);
        var sunny = new WeatherForecastService.PvSlice(start + 3_600_000L, start + 7_200_000L, 1_800);
        when(weather.expectedPvIntervals(anyLong(), anyDouble())).thenReturn(Optional.of(List.of(dark, sunny)));
        long slotStart = start + 120_000L;
        var slot = new AdaptiveChargingPlanner.PriceSlot(slotStart, slotStart + 3_600_000L, 20, 40);
        when(planner.plan(any())).thenReturn(Optional.of(new AdaptiveChargingPlanner.Plan(
                List.of(slot), 80, 100, 80, 90, 25, slot.end())));
        when(prices.findAll()).thenReturn(List.of(price(slot)));

        boolean used = Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(manager,
                "tryAdaptivePlan", prices.findAll(), 90));

        assertTrue(used);
        var request = ArgumentCaptor.forClass(AdaptiveChargingPlanner.Request.class);
        verify(planner).plan(request.capture());
        assertEquals(2, request.getValue().solar().size());
        assertEquals(0, request.getValue().solar().get(0).watts());
        assertEquals(1_800, request.getValue().solar().get(1).watts());
        assertEquals(900, request.getValue().expectedSolarW());
    }

    @Test
    void displayedNextWindowSkipsWindowsThatHaveEnded() {
        long now = System.currentTimeMillis();
        var ended = new AdaptiveChargingPlanner.PriceSlot(now - 7_200_000L,
                now - 3_600_000L, 10, 20);
        var future = new AdaptiveChargingPlanner.PriceSlot(now + 3_600_000L,
                now + 7_200_000L, 10, 20);
        state.publish(new AdaptiveChargingPlanner.Plan(List.of(ended, future),
                70, 100, 70, 90, 25, future.end()), now + 3_600_000L);

        assertEquals(future.start(), state.current().nextWindowStart());
    }
    private static MarketPrice price(AdaptiveChargingPlanner.PriceSlot slot) {
        MarketPrice value = new MarketPrice();
        value.setStartTimestamp(slot.start());
        value.setEndTimestamp(slot.end());
        value.setMarketPrice(slot.marketCtPerKwh());
        return value;
    }

    private void set(String name, Object value) {
        ReflectionTestUtils.setField(manager, name, value);
    }
}