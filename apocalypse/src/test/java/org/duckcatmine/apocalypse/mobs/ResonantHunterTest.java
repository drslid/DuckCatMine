package org.duckcatmine.apocalypse.mobs;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResonantHunterTest {
    @Test void noSignalIsStillSilenceAndDistantSoundsAreBounded() {
        for (double value : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY})
            assertEquals(0, ResonantHunter.reach(value));
        assertEquals(64, ResonantHunter.reach(8));
        assertEquals(160, ResonantHunter.reach(65));
    }

    @Test void chargeTracksTheConfiguredWolfAndNotThePatrolSpeed() {
        assertEquals(.66, ResonantHunter.speed(.44), 1e-10);
        assertEquals(.57, ResonantHunter.speed(.38), 1e-10);
    }

    @Test void impactRequiresTheSameFloorAndACompactHorizontalRadius() {
        assertTrue(ResonantHunter.arrived(new Vector(.9, 1, .9)));
        assertFalse(ResonantHunter.arrived(new Vector(1.1, 0, 1.1)));
        assertFalse(ResonantHunter.arrived(new Vector(0, -2, 0)));
    }

    @Test void livingHuntersNeverSpendTheNextArrivalOrBypassItsTimer() {
        long next = ResonantService.deadline(1_000);
        for (int count : new int[]{0, 1, 2, 20}) {
            assertFalse(ResonantService.ready(next - 1, next, count, 0));
            assertTrue(ResonantService.ready(next, next, count, 0));
            assertFalse(ResonantService.ready(next, ResonantService.deadline(next), count + 1, 0));
        }
        assertFalse(ResonantService.ready(next, next, 3, 3));
        assertTrue(ResonantService.ready(next, next, 2, 3));
    }

    @Test void cooldownIsTenMinutesOfScenarioTime() {
        long now = 12345678901L;
        assertEquals(now + 600_000, ResonantService.deadline(now));
    }

    @Test void quietStepsStopStrictlyBeforeTenBlocks() {
        double reach = ResonantHunter.stepReach(0);
        assertTrue(reach >= 9.999 && reach < 10);
        assertEquals(64, ResonantHunter.stepReach(8));
        assertEquals(0, ResonantHunter.reach(0));
    }
}
