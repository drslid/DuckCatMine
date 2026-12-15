package org.duckcatmine.apocalypse.radar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

class SightingsTest {
    private final UUID world = UUID.randomUUID(), walker = UUID.randomUUID();
    private final Sightings.Memory memory = new Sightings.Memory(world, 7, "run");

    @Test void eclipseSimulatesTheClientsBlindnessUntilAHandLightIsHeld() {
        var daylight = new Sightings.Vision(false, false, false, false, 0);
        assertEquals(48, daylight.range(true));
        assertEquals(8, daylight.range(false));
        assertEquals(48, new Sightings.Vision(false, false, false, true, 0).range(false));
        var eclipse = new Sightings.Vision(false, false, true, true, 0);
        assertEquals(5, eclipse.range(true));
        var torch = new Sightings.Vision(false, false, true, false, 14);
        assertEquals(12, torch.range(false));
        assertEquals(16, torch.range(true));
        assertEquals(16, new Sightings.Vision(false, true, false, true, 0).range(false));
        assertEquals(5, new Sightings.Vision(true, false, false, true, 14).range(true));
    }

    @Test void losingSightClearsTheVeryNextFrameEvenWithNoOtherCandidates() {
        Location mob = new Location(null, -9.5, 65, 17.25);
        memory.begin();
        assertTrue(memory.snapshot().isEmpty());
        memory.see(walker, "walker", mob);
        var visible = memory.snapshot();
        mob.add(8, 2, -3);
        memory.begin(); // Behind a wall or out of the viewer’s field of view.
        assertTrue(memory.snapshot().isEmpty());
        assertEquals(List.of(new Sightings.Contact("walker", -9.5, 65, 17.25)), visible);
    }

    @Test void reacquisitionUpdatesOnlyThatInfectedForThatObserver() {
        var other = new Sightings.Memory(world, 7, "run");
        Location at = new Location(null, 2, 1, 0);
        memory.begin();
        memory.see(walker, "walker", at);
        memory.see(UUID.randomUUID(), "runner", at);
        assertEquals(2, memory.snapshot().size());
        memory.begin();
        memory.see(walker, "walker", at.add(1, 0, 0));
        assertEquals(List.of(new Sightings.Contact("walker", 3, 1, 0)), memory.snapshot());
        assertTrue(other.snapshot().isEmpty());
    }

    @Test void neverReuseSightingsAcrossWorldsRebuildsOrLives() {
        assertTrue(memory.matches(world, 7, "run"));
        assertFalse(memory.matches(UUID.randomUUID(), 7, "run"));
        assertFalse(memory.matches(world, 8, "run"));
        assertFalse(memory.matches(world, 7, "new"));
        assertFalse(memory.matches(world, 7, null));
    }

    @Test void denseHordesRotateWithoutCarryingSkippedContactsIntoTheNextFrame() {
        assertEquals(0, memory.nextOffset(Sightings.CAPACITY));
        assertEquals(0, memory.nextOffset(Sightings.CAPACITY * 2));
        memory.begin();
        memory.see(walker, "walker", new Location(null, 0, 0, 0));
        for (int i = 1; i <= Sightings.CAPACITY; i++)
            memory.see(UUID.randomUUID(), "runner", new Location(null, i, 0, 0));
        assertEquals(Sightings.CAPACITY, memory.snapshot().size());
        assertEquals(0, memory.snapshot().getFirst().x());
        memory.begin();
        assertNotEquals(0, memory.nextOffset(Sightings.CAPACITY * 2));
        memory.see(walker, "walker", new Location(null, 0, 1, 0));
        memory.see(UUID.randomUUID(), "runner", new Location(null, 40, 0, 0));
        assertEquals(List.of(new Sightings.Contact("walker", 0, 1, 0),
                new Sightings.Contact("runner", 40, 0, 0)), memory.snapshot());
    }
}
