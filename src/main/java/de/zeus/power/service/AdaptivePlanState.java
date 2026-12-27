package de.zeus.power.service;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdaptivePlanState {
    public record Window(long startTimestamp, long endTimestamp) {}
    public record Snapshot(boolean active, int plannedSoc, int preferredSoc, int maximumSoc, int minimumSoc,
                           double projectedCostCt, long horizonEnd, Long nextWindowStart, long validUntil, List<Window> windows) {}
    private record Published(Snapshot snapshot, List<AdaptiveChargingPlanner.PriceSlot> windows) {}

    private volatile Published published;

    public void publish(AdaptiveChargingPlanner.Plan plan, long validUntil) {
        var snapshot = new Snapshot(true, plan.projectedSoc(), plan.preferredSoc(),
                plan.maximumSoc(), plan.minimumSoc(), plan.projectedCostCt(), plan.horizonEnd(),
                null, validUntil, List.of());
        published = new Published(snapshot, List.copyOf(plan.windows()));
    }

    public void clear() {
        published = null;
    }

    public Snapshot current() {
        Published value = published;
        long now = System.currentTimeMillis();
        if (value == null || value.snapshot().validUntil() <= now) return null;
        var windows = value.windows().stream().filter(w -> w.end() > now && w.end() > w.start())
                .sorted(java.util.Comparator.comparingLong(AdaptiveChargingPlanner.PriceSlot::start))
                .map(w -> new Window(w.start(), w.end())).toList();
        Long next = windows.isEmpty() ? null : windows.getFirst().startTimestamp();
        Snapshot s = value.snapshot();
        return new Snapshot(s.active(), s.plannedSoc(), s.preferredSoc(), s.maximumSoc(),
                s.minimumSoc(), s.projectedCostCt(), s.horizonEnd(), next, s.validUntil(), windows);
    }

    public boolean active() {
        return current() != null;
    }
}