package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.junit.jupiter.api.Test;

class DoorHandleTest {
    @Test void onlyTrainedWalkersAndHumanPursuersCanTurnHandles() {
        var uniforms = Set.of(Appearance.GUARD, Appearance.ENGINEER, Appearance.SECURITY);
        for (var look : Appearance.values()) {
            assertEquals(uniforms.contains(look), DoorHandle.capable("walker", look), look.id());
            if (uniforms.contains(look)) assertTrue(DoorHandle.capable("pursuer", look));
        }
        assertTrue(DoorHandle.capable("pursuer", Appearance.CITIZEN_TALL));
        assertFalse(DoorHandle.capable("pursuer", Appearance.CHILD));
        assertFalse(DoorHandle.capable("pursuer", Appearance.ABOMINATION));
    }

    @Test void aUniformCannotTurnAnAnimalOrABossIntoADoorOpener() {
        for (String id : Set.of("infected_wolf", "infected_black_wolf", "infected_livestock",
                "runner", "crawler", "breaker", "nemesis", "unknown"))
            for (var look : Appearance.values()) assertFalse(DoorHandle.capable(id, look), id);
    }
}
