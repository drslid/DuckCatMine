package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ContaminatedRainTest {
    @Test
    void firstHitAfterFifteenSecondsThenEveryFiveSeconds() {
        var exposure = new ContaminatedRain.Exposure(0);
        for (long now = 1000; now < 15000; now += 1000) assertFalse(exposure.sample(now, false));
        assertTrue(exposure.sample(15000, false));
        assertEquals(100, exposure.percent());
        assertFalse(exposure.sample(15000, false));
        assertFalse(exposure.sample(19999, false));
        assertTrue(exposure.sample(20000, false));
    }

    @Test
    void shelterImmediatelyPreventsHarmAndDriesTwiceAsFast() {
        var exposure = new ContaminatedRain.Exposure(0);
        for (long now = 5000; now <= 15000; now += 5000) exposure.sample(now, false);
        assertFalse(exposure.sample(20000, true));
        assertEquals(33, exposure.percent());
        assertFalse(exposure.sample(22500, true));
        assertEquals(0, exposure.percent());
        assertFalse(exposure.sample(23500, false));
        assertEquals(6, exposure.percent());
    }

    @Test
    void longServerStallCannotCauseInstantDamage() {
        var exposure = new ContaminatedRain.Exposure(0);
        assertFalse(exposure.sample(30000, false));
        assertEquals(33, exposure.percent());
    }
}
