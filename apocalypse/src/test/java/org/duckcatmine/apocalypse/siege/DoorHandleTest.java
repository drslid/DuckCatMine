package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.junit.jupiter.api.Test;

class DoorHandleTest {
    @Test void allAdultHumanOutfitsCanUseHandlesRegardlessOfTheirJob() {
        for (String id : Set.of("walker", "pursuer", "runner", "howler")) {
            for (var look : Set.of(Appearance.CITIZEN, Appearance.CITIZEN_TALL, Appearance.CITIZEN_SHORT,
                    Appearance.ELDER, Appearance.NURSE, Appearance.PARAMEDIC, Appearance.WORKER, Appearance.SECURITY,
                    Appearance.FARMER, Appearance.VILLAGER, Appearance.DRIFTER, Appearance.RUNNER, Appearance.HOWLER,
                    Appearance.GUARD, Appearance.ENGINEER, Appearance.SCIENTIST, Appearance.EXPLORER))
                assertTrue(DoorHandle.capable(id, look), id + "/" + look);
        }
    }

    @Test void childrenAndMonstrousAppearancesDoNotGainTheGestureFromTheirArchetype() {
        for (String id : Set.of("walker", "pursuer", "runner", "howler")) {
            for (var look : Set.of(Appearance.CHILD, Appearance.ABOMINATION, Appearance.HEAVY_WORKER,
                    Appearance.HEAVY_SECURITY, Appearance.NEMESIS, Appearance.RESONANT, Appearance.SMILER))
                assertFalse(DoorHandle.capable(id, look), id + "/" + look);
        }
    }

    @Test void sharingAHumanDisguiseDoesNotGiveHandsToAnimalsOrMutants() {
        for (String id : Set.of("infected_wolf", "infected_black_wolf", "infected_livestock", "spitter",
                "jumper", "crawler", "stalker", "bloated", "breaker", "abomination", "nemesis", "resonant",
                "smiler", "unknown"))
            for (var look : Appearance.values()) assertFalse(DoorHandle.capable(id, look), id + "/" + look);
    }
}
