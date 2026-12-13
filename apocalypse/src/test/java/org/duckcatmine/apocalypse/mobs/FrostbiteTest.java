package org.duckcatmine.apocalypse.mobs;

import org.duckcatmine.apocalypse.scenario.city.Sector;
import org.junit.jupiter.api.Test;

import static org.duckcatmine.apocalypse.mobs.SpawnDirector.Encounter.*;
import static org.duckcatmine.apocalypse.mobs.SpawnDirector.frostbiteCandidate;
import static org.junit.jupiter.api.Assertions.*;

class FrostbiteTest {
    @Test void onlyOrdinaryOutdoorWalkersDuringColdAreEligible() {
        assertTrue(frostbiteCandidate(ORDINARY, true, Sector.DOWNTOWN, "walker", true));
        assertFalse(frostbiteCandidate(ORDINARY, true, Sector.DOWNTOWN, "walker", false));
        assertFalse(frostbiteCandidate(ORDINARY, false, Sector.DOWNTOWN, "walker", true));
        assertFalse(frostbiteCandidate(ORDINARY, true, Sector.DOWNTOWN, "runner", true));
        assertFalse(frostbiteCandidate(HORDE, true, Sector.DOWNTOWN, "walker", true));
        assertFalse(frostbiteCandidate(REINFORCEMENT, true, Sector.DOWNTOWN, "walker", true));
    }

    @Test void refugeAndStartingDistrictRemainClearEvenDuringCold() {
        assertFalse(frostbiteCandidate(ORDINARY, true, Sector.REFUGE, "walker", true));
        assertFalse(frostbiteCandidate(ORDINARY, true, Sector.STARTER, "walker", true));
    }
}
