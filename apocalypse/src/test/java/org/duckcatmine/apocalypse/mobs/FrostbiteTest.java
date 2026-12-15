package org.duckcatmine.apocalypse.mobs;

import org.junit.jupiter.api.Test;

import static org.duckcatmine.apocalypse.mobs.SpawnDirector.Encounter.*;
import static org.duckcatmine.apocalypse.mobs.SpawnDirector.frostbiteCandidate;
import static org.junit.jupiter.api.Assertions.*;

class FrostbiteTest {
    @Test void onlyOrdinaryOutdoorWalkersDuringColdAreEligible() {
        assertTrue(frostbiteCandidate(ORDINARY, true, "walker", true));
        assertFalse(frostbiteCandidate(ORDINARY, true, "walker", false));
        assertFalse(frostbiteCandidate(ORDINARY, false, "walker", true));
        assertFalse(frostbiteCandidate(ORDINARY, true, "runner", true));
        assertFalse(frostbiteCandidate(HORDE, true, "walker", true));
        assertFalse(frostbiteCandidate(REINFORCEMENT, true, "walker", true));
    }
}
