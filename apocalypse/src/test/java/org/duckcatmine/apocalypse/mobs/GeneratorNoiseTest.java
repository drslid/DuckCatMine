package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GeneratorNoiseTest {
    @Test void rumbleStartsImmediatelyButDoesNotEmitEveryTick() {
        var clock = new GeneratorNoise.Cycle(831);
        assertTrue(clock.pulse(831));
        assertFalse(clock.pulse(831));
        assertFalse(clock.pulse(4_830));
        assertTrue(clock.pulse(4_831));
        assertFalse(clock.pulse(4_832));
    }

    @Test void groupsHaveAFullGracePeriodAndNeverCatchUpAfterAPause() {
        var clock = new GeneratorNoise.Cycle(1_000);
        assertFalse(clock.visit(1_000));
        assertFalse(clock.visit(75_999));
        assertTrue(clock.visit(76_000));
        assertFalse(clock.visit(76_000));
        assertTrue(clock.visit(500_000));
        assertFalse(clock.visit(500_001));
        assertFalse(clock.visit(574_999));
        assertTrue(clock.visit(575_000));
    }

    @Test void nearbyGeneratorsHaveIndependentSchedules() {
        var a = new GeneratorNoise.Cycle(0);
        var b = new GeneratorNoise.Cycle(1_000);
        assertTrue(a.visit(75_000));
        assertFalse(b.visit(75_000));
        assertTrue(b.visit(76_000));
        assertFalse(a.visit(76_000));
    }
}
