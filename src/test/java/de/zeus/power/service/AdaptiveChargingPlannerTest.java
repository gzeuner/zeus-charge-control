package de.zeus.power.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AdaptiveChargingPlannerTest {
    private static final long NOW = Instant.parse("2026-12-25T10:00:00Z").toEpochMilli();
    private static final long HOUR = 3_600_000L;
    private final AdaptiveChargingPlanner planner = new AdaptiveChargingPlanner();

    private AdaptiveChargingPlanner.PriceSlot slot(long start, long end, double totalCt) {
        return new AdaptiveChargingPlanner.PriceSlot(start, end, totalCt, totalCt);
    }

    private AdaptiveChargingPlanner.Request request(int rsoc, int preferred, int floor,
                                                     double loadW, List<AdaptiveChargingPlanner.PriceSlot> prices) {
        return request(rsoc, preferred, floor, loadW, prices, -1);
    }

    private AdaptiveChargingPlanner.Request request(int rsoc, int preferred, int floor,
                                                     double loadW, List<AdaptiveChargingPlanner.PriceSlot> prices,
                                                     double expectedSolarW) {
        return request(rsoc, preferred, floor, loadW, prices, expectedSolarW, List.of());
    }

    private AdaptiveChargingPlanner.Request request(int rsoc, int preferred, int floor,
                                                     double loadW, List<AdaptiveChargingPlanner.PriceSlot> prices,
                                                     double expectedSolarW,
                                                     List<AdaptiveChargingPlanner.SolarInterval> solar) {
        return new AdaptiveChargingPlanner.Request(NOW, rsoc, preferred, 70, floor,
                10_000, loadW, 4600, 0.9, prices, expectedSolarW, solar);
    }

    @Test
    void waitsForCheapEnergyWhenReserveAndChargeTimePermit() {
        var expensive = slot(NOW, NOW + HOUR, 30);
        var cheap = slot(NOW + HOUR, NOW + 2 * HOUR, 10);
        var plan = planner.plan(request(60, 70, 25, 500, List.of(expensive, cheap))).orElseThrow();

        assertThat(plan.windows()).containsExactly(cheap);
        assertThat(plan.projectedSoc()).isGreaterThanOrEqualTo(70);
    }

    @Test
    void chargesEarlyWhenWaitingWouldCrossTheReserve() {
        var first = slot(NOW, NOW + HOUR, 30);
        var second = slot(NOW + HOUR, NOW + 2 * HOUR, 10);
        var plan = planner.plan(request(26, 70, 25, 1000, List.of(first, second))).orElseThrow();

        assertThat(plan.windows()).contains(first);
    }

    @Test
    void chargesInAnEarlierDearerSlotWhenTheCheapSlotCannotSupplyEnough() {
        var early = slot(NOW, NOW + HOUR, 20);
        var shortCheap = slot(NOW + HOUR, NOW + HOUR + 900_000, 10);
        var lateDear = slot(NOW + HOUR + 900_000, NOW + 2 * HOUR + 900_000, 100);
        var plan = planner.plan(request(40, 70, 20, 0,
                List.of(early, shortCheap, lateDear))).orElseThrow();

        assertThat(plan.windows()).contains(early);
    }

    @Test
    void treatsTheSeasonalTargetAsPreferenceAndHonorsTheCeiling() {
        var first = slot(NOW, NOW + HOUR, 100);
        var second = slot(NOW + HOUR, NOW + 2 * HOUR, 100);
        var plan = planner.plan(request(60, 70, 20, 0, List.of(first, second))).orElseThrow();

        assertThat(plan.windows()).isEmpty();
        assertThat(plan.projectedSoc()).isEqualTo(60);
        assertThat(planner.plan(request(60, 50, 20, 0, List.of(first, second))))
                .isPresent();
    }

    @Test
    void scarceSolarBuysModeratelyExpensiveEnergyThatFairWeatherSkips() {
        var first = slot(NOW, NOW + HOUR, 60);
        var second = slot(NOW + HOUR, NOW + 2 * HOUR, 60);
        var winter = planner.plan(request(50, 70, 20, 0, List.of(first, second), 0)).orElseThrow();

        assertThat(winter.windows()).isNotEmpty();
        assertThat(winter.projectedSoc()).isGreaterThanOrEqualTo(68);

        var fair = planner.plan(request(50, 70, 20, 0, List.of(first, second))).orElseThrow();
        assertThat(fair.windows()).isEmpty();
        assertThat(fair.projectedSoc()).isEqualTo(50);
    }

    @Test
    void scarceSolarStillPrefersTheCheaperHourWhenReserveAllowsWaiting() {
        var dear = slot(NOW, NOW + HOUR, 70);
        var cheap = slot(NOW + HOUR, NOW + 2 * HOUR, 20);
        var plan = planner.plan(request(55, 70, 20, 400, List.of(dear, cheap), 0)).orElseThrow();

        assertThat(plan.windows()).containsExactly(cheap);
        assertThat(plan.projectedSoc()).isGreaterThanOrEqualTo(68);
    }

    @Test
    void forecastSolarThatCoversTheGapDoesNotBuyDearGridEnergy() {
        var first = slot(NOW, NOW + HOUR, 60);
        var second = slot(NOW + HOUR, NOW + 2 * HOUR, 60);
        var plan = planner.plan(request(50, 70, 20, 0, List.of(first, second), 2_000)).orElseThrow();

        assertThat(plan.windows()).isEmpty();
        assertThat(plan.projectedSoc()).isEqualTo(50);
    }

    @Test
    void scarceSolarStillRefusesAPriceSpikeAboveTheRaisedNeed() {
        var first = slot(NOW, NOW + HOUR, 150);
        var second = slot(NOW + HOUR, NOW + 2 * HOUR, 150);
        var plan = planner.plan(request(50, 70, 20, 0, List.of(first, second), 0)).orElseThrow();

        assertThat(plan.windows()).isEmpty();
        assertThat(plan.projectedSoc()).isEqualTo(50);
    }

    @Test
    void hourlySolarChargesTheDarkHourEvenWhenLaterSunCoversTheHorizon() {
        var dark = slot(NOW, NOW + HOUR, 80);
        var sunny = slot(NOW + HOUR, NOW + 2 * HOUR, 10);
        var solar = List.of(
                new AdaptiveChargingPlanner.SolarInterval(NOW, NOW + HOUR, 0),
                new AdaptiveChargingPlanner.SolarInterval(NOW + HOUR, NOW + 2 * HOUR, 5_000));
        var plan = planner.plan(request(30, 70, 25, 2_000, List.of(dark, sunny), 2_500, solar)).orElseThrow();

        assertThat(plan.windows()).containsExactly(dark);
    }

    @Test
    void hourlySurplusReachesTheGuidelineWithoutBuyingDearGridEnergy() {
        var first = slot(NOW, NOW + HOUR, 60);
        var second = slot(NOW + HOUR, NOW + 2 * HOUR, 60);
        var solar = List.of(
                new AdaptiveChargingPlanner.SolarInterval(NOW, NOW + HOUR, 2_000),
                new AdaptiveChargingPlanner.SolarInterval(NOW + HOUR, NOW + 2 * HOUR, 2_000));
        var plan = planner.plan(request(50, 70, 20, 0, List.of(first, second), 2_000, solar)).orElseThrow();

        assertThat(plan.windows()).isEmpty();
        assertThat(plan.projectedSoc()).isGreaterThanOrEqualTo(68);
    }

    @Test
    void rejectsIncompletePriceCoverageSoTheExistingPlannerCanTakeOver() {
        var first = slot(NOW, NOW + HOUR, 20);
        var gap = slot(NOW + HOUR + 600_000, NOW + 2 * HOUR + 600_000, 10);

        assertThat(planner.plan(request(40, 70, 20, 0, List.of(first, gap)))).isEmpty();
    }
}