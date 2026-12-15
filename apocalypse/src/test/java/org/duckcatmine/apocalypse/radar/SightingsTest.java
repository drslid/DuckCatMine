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

    @Test void noDetectionUntilSeenThenLastObservationFreezesWithoutExtendingItsLifetime() {
        Location mob = new Location(null, -9.5, 65, 17.25);
        memory.begin(0);
        assertTrue(memory.snapshot(0).isEmpty());
        memory.begin(250);
        memory.see(walker, "walker", mob);
        var visible = memory.snapshot(250);
        assertEquals(List.of(new Sightings.Contact("walker", -9.5, 65, 17.25, true)), visible);

        mob.add(8, 2, -3);
        memory.begin(500); // Walker behind a wall. Do not send its current location to either display.
        var stale = List.of(new Sightings.Contact("walker", -9.5, 65, 17.25, false));
        assertEquals(stale, memory.snapshot(500));
        memory.begin(5000);
        assertEquals(stale, memory.snapshot(5249));
        assertTrue(memory.snapshot(5250).isEmpty());
        assertTrue(visible.getFirst().visible());
    }

    @Test void reacquisitionUpdatesOnlyThatInfectedForThatObserver() {
        var other = new Sightings.Memory(world, 7, "run");
        Location at = new Location(null, 2, 1, 0);
        memory.begin(0);
        memory.see(walker, "walker", at);
        memory.see(UUID.randomUUID(), "runner", at);
        memory.begin(250);
        memory.begin(500);
        memory.see(walker, "walker", at.add(1, 0, 0));
        var refreshed = new Sightings.Contact("walker", 3, 1, 0, true);
        assertEquals(2, memory.snapshot(500).size());
        assertTrue(memory.snapshot(500).contains(refreshed));
        assertTrue(memory.snapshot(500).contains(new Sightings.Contact("runner", 2, 1, 0, false)));
        assertTrue(other.snapshot(500).isEmpty());
        memory.begin(5000);
        assertEquals(List.of(new Sightings.Contact("walker", 3, 1, 0, false)), memory.snapshot(5000));
        memory.begin(5500);
        assertTrue(memory.snapshot(5500).isEmpty());
    }

    @Test void neverReuseSightingsAcrossWorldsRebuildsOrLives() {
        assertTrue(memory.matches(world, 7, "run"));
        assertFalse(memory.matches(UUID.randomUUID(), 7, "run"));
        assertFalse(memory.matches(world, 8, "run"));
        assertFalse(memory.matches(world, 7, "new"));
        assertFalse(memory.matches(world, 7, null));
    }

    @Test void denseHordesRotateTheScanAndEvictTheLeastRecentlySeenContact() {
        assertEquals(0, memory.nextOffset(Sightings.CAPACITY));
        assertEquals(0, memory.nextOffset(Sightings.CAPACITY * 2));
        assertNotEquals(0, memory.nextOffset(Sightings.CAPACITY * 2));
        memory.begin(0);
        memory.see(walker, "walker", new Location(null, 0, 0, 0));
        for (int i = 1; i < Sightings.CAPACITY; i++)
            memory.see(UUID.randomUUID(), "runner", new Location(null, i, 0, 0));
        memory.begin(250);
        memory.see(walker, "walker", new Location(null, 0, 1, 0));
        memory.see(UUID.randomUUID(), "runner", new Location(null, 40, 0, 0));
        var contacts = memory.snapshot(250);
        assertEquals(Sightings.CAPACITY, contacts.size());
        assertFalse(contacts.stream().anyMatch(c -> c.x() == 1));
        assertEquals(2, contacts.stream().filter(Sightings.Contact::visible).count());
    }
}
