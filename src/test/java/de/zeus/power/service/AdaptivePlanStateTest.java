package de.zeus.power.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AdaptivePlanStateTest {
    @Test
    void publishesOnlyValidUpcomingWindowsInOrder() {
        long now = System.currentTimeMillis();
        var state = new AdaptivePlanState();
        var slots = List.of(
                new AdaptiveChargingPlanner.PriceSlot(now + 60000, now + 120000, 10, 10),
                new AdaptiveChargingPlanner.PriceSlot(now - 60000, now + 30000, 10, 10),
                new AdaptiveChargingPlanner.PriceSlot(now - 120000, now - 90000, 10, 10),
                new AdaptiveChargingPlanner.PriceSlot(now + 50000, now + 40000, 10, 10));
        var plan = new AdaptiveChargingPlanner.Plan(slots, 76, 80, 80, 90, 25, now + 120000);
        state.publish(plan, now + 60000);
        var snapshot = state.current();
        assertNotNull(snapshot);
        assertEquals(List.of(new AdaptivePlanState.Window(now - 60000, now + 30000),
                new AdaptivePlanState.Window(now + 60000, now + 120000)), snapshot.windows());
        assertEquals(now - 60000, snapshot.nextWindowStart());
        state.clear();
        assertNull(state.current());
        state.publish(plan, now - 1);
        assertNull(state.current());
    }
}
