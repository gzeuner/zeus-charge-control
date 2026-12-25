package de.zeus.power.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Chooses grid-charge windows over a continuous price horizon. The seasonal target is a soft
 * terminal preference; the reserve and the configured seasonal grid-charge ceiling stay hard.
 */
@Component
public class AdaptiveChargingPlanner {
    public record PriceSlot(long start, long end, double marketCtPerKwh, double totalCtPerKwh) {}
    public record Request(long now, int rsoc, int preferredSoc, int maximumSoc, int minimumSoc, double capacityWh,
                          double householdW, double chargeW, double efficiency, List<PriceSlot> prices) {}
    public record Plan(List<PriceSlot> windows, int projectedSoc, double projectedCostCt,
                       int preferredSoc, int maximumSoc, int minimumSoc, long horizonEnd) {}

    private static final int SOC_STEPS_PER_PERCENT = 10;

    @Value("${scheduling.adaptive.horizon.hours:12}")
    private int horizonHours = 12;
    @Value("${scheduling.adaptive.shortfall.ct-per-kwh:40}")
    private double shortfallCtPerKwh = 40;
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
                || input.householdW() < 0) return Optional.empty();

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
            double demandWh = input.householdW() * hours;
            for (int soc = 0; soc <= input.maximumSoc() * SOC_STEPS_PER_PERCENT; soc++) {
                for (int wasOn = 0; wasOn <= 1; wasOn++) {
                    if (!Double.isFinite(cost[i][soc][wasOn])) continue;
                    for (int on = 0; on <= 1; on++) {
                        double availableWh = soc * input.capacityWh() / (100.0 * SOC_STEPS_PER_PERCENT) - demandWh;
                        double headroomWh = input.maximumSoc() * input.capacityWh() / 100.0 - availableWh;
                        double gridWh = on == 1
                                ? Math.max(0, Math.min(input.chargeW() * hours, headroomWh / input.efficiency()))
                                : 0;
                        if (on == 1 && gridWh < 1) continue;
                        double endingWh = Math.min(input.maximumSoc() * input.capacityWh() / 100.0,
                                availableWh + gridWh * input.efficiency());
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
                double score = cost[count][soc][on] + Math.max(0, shortfallCtPerKwh)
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
}