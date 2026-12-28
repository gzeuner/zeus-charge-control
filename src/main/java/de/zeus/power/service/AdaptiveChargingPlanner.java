package de.zeus.power.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Chooses grid-charge windows over a continuous price horizon. The seasonal target is a terminal
 * preference; the reserve and the configured seasonal grid-charge ceiling stay hard. When expected
 * solar cannot cover the gap and the household load, missing energy is worth more, so moderately
 * expensive hours are bought. Among those hours the cheapest sufficient set is still chosen.
 * A negative {@code expectedSolarW} means solar is unknown and the flat shortfall price applies.
 * Hourly {@link SolarInterval}s credit PV on that hour only, so a later sunny hour cannot hide
 * the drain of a dark hour. Surplus PV is counted up to the seasonal ceiling.
 */
@Component
public class AdaptiveChargingPlanner {
    public record PriceSlot(long start, long end, double marketCtPerKwh, double totalCtPerKwh) {}
    /** Expected PV power over {@code [start, end)}. Watts already include the yield factor. */
    public record SolarInterval(long start, long end, double watts) {}
    public record Request(long now, int rsoc, int preferredSoc, int maximumSoc, int minimumSoc, double capacityWh,
                          double householdW, double chargeW, double efficiency, List<PriceSlot> prices,
                          double expectedSolarW, List<SolarInterval> solar) {
        public Request {
            solar = solar == null ? List.of() : List.copyOf(solar);
        }
    }
    public record Plan(List<PriceSlot> windows, int projectedSoc, double projectedCostCt,
                       int preferredSoc, int maximumSoc, int minimumSoc, long horizonEnd) {}

    private static final int SOC_STEPS_PER_PERCENT = 10;

    @Value("${scheduling.adaptive.horizon.hours:12}")
    private int horizonHours = 12;
    @Value("${scheduling.adaptive.shortfall.ct-per-kwh:40}")
    private double shortfallCtPerKwh = 40;
    /** Extra weight on uncovered energy. 1.5 turns a fully uncovered gap into 2.5× the flat price. */
    @Value("${scheduling.adaptive.scarce-solar.boost:1.5}")
    private double scarceSolarBoost = 1.5;
    @Value("${scheduling.adaptive.start.cost.ct:0.5}")
    private double startCostCt = 0.5;

    public Optional<Plan> plan(Request input) {
        if (input == null || input.prices() == null || input.prices().size() < 2
                || !Double.isFinite(input.capacityWh()) || input.capacityWh() <= 0
                || !Double.isFinite(input.chargeW()) || input.chargeW() <= 0
                || !Double.isFinite(input.efficiency())
                || input.efficiency() <= 0 || input.efficiency() > 1
                || input.rsoc() < 0 || input.rsoc() > 100
                || input.minimumSoc() < 0 || input.minimumSoc() >= input.maximumSoc()
                || input.preferredSoc() < input.minimumSoc() || input.preferredSoc() > input.maximumSoc()
                || input.maximumSoc() > 100 || !Double.isFinite(input.householdW())
                || input.householdW() < 0 || !Double.isFinite(input.expectedSolarW())) return Optional.empty();

        long horizon = input.now() + Math.max(1, Math.min(36, horizonHours)) * 3_600_000L;
        var ordered = input.prices().stream().filter(p -> p.end() > input.now())
                .sorted(Comparator.comparingLong(PriceSlot::start)).toList();
        var slots = new ArrayList<PriceSlot>();
        long coveredUntil = input.now();
        for (var price : ordered) {
            if (!Double.isFinite(price.totalCtPerKwh()) || !Double.isFinite(price.marketCtPerKwh())) {
                return Optional.empty();
            }
            long start = Math.max(coveredUntil, price.start());
            long end = Math.min(horizon, price.end());
            if (start > coveredUntil + 60_000L) break;
            if (end <= start) continue;
            slots.add(new PriceSlot(start, end, price.marketCtPerKwh(), price.totalCtPerKwh()));
            coveredUntil = end;
            if (coveredUntil >= horizon) break;
        }
        if (slots.size() < 2 || slots.getFirst().start() > input.now() + 60_000L
                || coveredUntil - input.now() < 2 * 3_600_000L) return Optional.empty();
        double terminalShortfallCt = terminalShortfallCtPerKwh(input, coveredUntil);

        int count = slots.size();
        double[][][] cost = new double[count + 1][100 * SOC_STEPS_PER_PERCENT + 1][2];
        int[][][] previousSoc = new int[count + 1][100 * SOC_STEPS_PER_PERCENT + 1][2];
        int[][][] previousOn = new int[count + 1][100 * SOC_STEPS_PER_PERCENT + 1][2];
        for (int i = 0; i <= count; i++) {
            for (int soc = 0; soc <= 100 * SOC_STEPS_PER_PERCENT; soc++) Arrays.fill(cost[i][soc], Double.POSITIVE_INFINITY);
        }
        cost[0][Math.min(input.rsoc(), input.maximumSoc()) * SOC_STEPS_PER_PERCENT][0] = 0;

        for (int i = 0; i < count; i++) {
            var slot = slots.get(i);
            double hours = (slot.end() - slot.start()) / 3_600_000.0;
            double pvWh = photovoltaicWh(input, slot.start(), slot.end());
            for (int soc = 0; soc <= input.maximumSoc() * SOC_STEPS_PER_PERCENT; soc++) {
                for (int wasOn = 0; wasOn <= 1; wasOn++) {
                    if (!Double.isFinite(cost[i][soc][wasOn])) continue;
                    for (int on = 0; on <= 1; on++) {
                        double socWh = soc * input.capacityWh() / (100.0 * SOC_STEPS_PER_PERCENT);
                        double maxWh = input.maximumSoc() * input.capacityWh() / 100.0;
                        double naturalWh = socWh + pvWh - input.householdW() * hours;
                        double gridWh = on == 1
                                ? Math.max(0, Math.min(input.chargeW() * hours,
                                (maxWh - naturalWh) / input.efficiency()))
                                : 0;
                        if (on == 1 && gridWh < 1) continue;
                        double endingWh = Math.min(maxWh, naturalWh + gridWh * input.efficiency());
                        if (endingWh < input.minimumSoc() * input.capacityWh() / 100.0) continue;
                        int endingSoc = (int) Math.floor(100.0 * SOC_STEPS_PER_PERCENT * endingWh
                                / input.capacityWh() + 1e-9);
                        endingSoc = Math.max(input.minimumSoc() * SOC_STEPS_PER_PERCENT,
                                Math.min(input.maximumSoc() * SOC_STEPS_PER_PERCENT, endingSoc));
                        double nextCost = cost[i][soc][wasOn]
                                + gridWh / 1000.0 * slot.totalCtPerKwh()
                                + (on == 1 && wasOn == 0 ? Math.max(0, startCostCt) : 0);
                        if (nextCost < cost[i + 1][endingSoc][on]) {
                            cost[i + 1][endingSoc][on] = nextCost;
                            previousSoc[i + 1][endingSoc][on] = soc;
                            previousOn[i + 1][endingSoc][on] = wasOn;
                        }
                    }
                }
            }
        }

        double best = Double.POSITIVE_INFINITY;
        int bestSoc = -1, bestOn = 0;
        for (int soc = input.minimumSoc() * SOC_STEPS_PER_PERCENT;
             soc <= input.maximumSoc() * SOC_STEPS_PER_PERCENT; soc++) {
            for (int on = 0; on <= 1; on++) {
                double score = cost[count][soc][on] + terminalShortfallCt
                        * (input.preferredSoc() * SOC_STEPS_PER_PERCENT - soc) * input.capacityWh()
                        / (100_000.0 * SOC_STEPS_PER_PERCENT);
                if (score < best) {
                    best = score;
                    bestSoc = soc;
                    bestOn = on;
                }
            }
        }
        if (bestSoc < 0 || !Double.isFinite(best)) return Optional.empty();

        var selected = new ArrayList<PriceSlot>();
        int soc = bestSoc, on = bestOn;
        for (int i = count; i > 0; i--) {
            if (on == 1) selected.add(slots.get(i - 1));
            int priorSoc = previousSoc[i][soc][on];
            int priorOn = previousOn[i][soc][on];
            soc = priorSoc;
            on = priorOn;
        }
        java.util.Collections.reverse(selected);
        return Optional.of(new Plan(List.copyOf(selected),
                (int) Math.round(bestSoc / (double) SOC_STEPS_PER_PERCENT),
                cost[count][bestSoc][bestOn], input.preferredSoc(), input.maximumSoc(),
                input.minimumSoc(), coveredUntil));
    }

    /**
     * Flat shortfall price when solar is unknown. When solar is known, energy the forecast cannot
     * cover is worth {@code 1 + boost × uncovered fraction}. Price spikes above that value are
     * still refused, and cheaper hours remain preferable inside the dynamic program.
     * Hourly intervals supply the solar energy when they are present. A single average is used
     * only for this terminal value and is never spread across the hours.
     */
    private double terminalShortfallCtPerKwh(Request input, long horizonEnd) {
        double base = Math.max(0, shortfallCtPerKwh);
        if (input.expectedSolarW() < 0) return base;
        double hours = Math.max(1.0, (horizonEnd - input.now()) / 3_600_000.0);
        double loadWh = Math.max(0, input.householdW()) * hours;
        double gapWh = Math.max(0, input.preferredSoc() - input.rsoc()) * input.capacityWh() / 100.0;
        double needWh = loadWh + gapWh;
        if (needWh <= 1) return base;
        double solarWh = input.solar().isEmpty()
                ? Math.max(0, input.expectedSolarW()) * hours
                : photovoltaicWh(input, input.now(), horizonEnd);
        double uncovered = Math.min(1.0, Math.max(0, needWh - solarWh) / needWh);
        return base * (1 + Math.max(0, scarceSolarBoost) * uncovered);
    }

    /** PV watt-hours overlapping {@code [start, end)}. Unknown solar and an empty series contribute nothing. */
    private double photovoltaicWh(Request input, long start, long end) {
        if (input.expectedSolarW() < 0 || input.solar().isEmpty() || end <= start) return 0;
        double wattHours = 0;
        for (SolarInterval slice : input.solar()) {
            if (slice == null || !Double.isFinite(slice.watts()) || slice.watts() <= 0 || slice.end() <= slice.start()) {
                continue;
            }
            long from = Math.max(start, slice.start());
            long to = Math.min(end, slice.end());
            if (to > from) wattHours += slice.watts() * (to - from) / 3_600_000.0;
        }
        return wattHours;
    }
}