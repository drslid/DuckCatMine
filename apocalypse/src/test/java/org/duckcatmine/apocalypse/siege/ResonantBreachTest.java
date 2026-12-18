package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.duckcatmine.apocalypse.siege.ResonantBreach.miningMs;

import org.junit.jupiter.api.Test;

class ResonantBreachTest {
    @Test void copperMiningUsesBlockSpecificSpeedAndRoundsUpToWholeTicks() {
        assertEquals(450, miningMs(1.5f, 5, true));   // stone bricks
        assertEquals(550, miningMs(1.8f, 5, true));   // fractional tick
        assertEquals(600, miningMs(2, 5, true));
        assertEquals(3000, miningMs(2, 1, true));     // wood
        assertEquals(3000, miningMs(3, 5, false));    // higher tool tier required
        assertEquals(50, miningMs(0, 1, true));
    }

    @Test void unbreakableAndInvalidBlocksNeverStartMining() {
        assertEquals(0, miningMs(-1, 5, true));
        assertEquals(0, miningMs(1, 0, true));
        assertEquals(0, miningMs(Float.NaN, 5, true));
        assertEquals(0, miningMs(1, Float.POSITIVE_INFINITY, true));
    }
}
