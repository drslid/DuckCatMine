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
        assertEquals(1.1, ResonantHunter.speed(.44), 1e-10);
        assertEquals(.95, ResonantHunter.speed(.38), 1e-10);
    }

    @Test void impactRequiresTheSameFloorAndACompactHorizontalRadius() {
        assertTrue(ResonantHunter.arrived(new Vector(.9, 1, .9)));
        assertFalse(ResonantHunter.arrived(new Vector(1.1, 0, 1.1)));
        assertFalse(ResonantHunter.arrived(new Vector(0, -2, 0)));
    }

    @Test void cooldownIsTwentyMinutesOfScenarioTime() {
        long now = 12345678901L;
        assertEquals(now + 1_200_000, ResonantService.deadline(now));
    }
}
