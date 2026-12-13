package org.duckcatmine.apocalypse.perception;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CamouflageTest {
    @Test void uninterruptedPostureRequiresFiveSecondsThenLastsOneMinute() {
        var state = new Camouflage("life", 4, 540);
        assertEquals(5, state.hint(540));
        assertEquals(0, state.hint(700));
        assertEquals(4, state.hint(1540));
        assertFalse(state.ready(5539));
        assertEquals(0, state.remaining(5539));
        assertTrue(state.ready(5540));
        assertTrue(state.activate(5540));
        assertEquals(60_000, state.remaining(5540));
        assertFalse(state.ready(5750));
        assertFalse(state.activate(6150));
        assertEquals(1, state.remaining(65539));
        assertEquals(0, state.remaining(65540));
        assertFalse(state.ready(70000));
    }

    @Test void aVeilCanReplacePreparationButNeverExtendsExistingCover() {
        var state = new Camouflage("run", 2, 0);
        assertTrue(state.activate(1000));
        assertTrue(state.matches("run", 2));
        assertFalse(state.matches("run", 3));
        assertFalse(state.matches("other", 2));
        assertFalse(state.matches(null, 2));
        assertFalse(state.activate(60_000));
        assertEquals(1000, state.remaining(60_000));
        assertEquals(0, state.remaining(61_000));
    }

    @Test void onlyWalkersAndCrawlersLoseSightBeyondThreeBlocks() {
        for (String kind : new String[]{"walker", "crawler"}) {
            assertFalse(Camouflage.hidesFrom(kind, 0));
            assertFalse(Camouflage.hidesFrom(kind, 9));
            assertTrue(Camouflage.hidesFrom(kind, 9.001));
        }
        for (String kind : new String[]{null, "runner", "spitter", "stalker", "nemesis", "breaker", "howler"})
            assertFalse(Camouflage.hidesFrom(kind, 100));
    }

    @Test void aSilentStepInRainStillCountsButTurningAndRidingDoNot() {
        assertTrue(Footsteps.onFoot(.02, 0, false));
        assertEquals(Footsteps.Sound.NONE, Footsteps.sound(.02 * .02, true, true, false, false));
        assertFalse(Footsteps.onFoot(0, 0, false));
        assertFalse(Footsteps.onFoot(0, -2, true));
    }
}
