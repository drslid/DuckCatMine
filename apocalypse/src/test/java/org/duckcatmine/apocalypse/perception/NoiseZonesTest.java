package org.duckcatmine.apocalypse.perception;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class NoiseZonesTest {
    private final UUID world = UUID.randomUUID();
    private final NoiseZones zones = new NoiseZones();

    @Test void groupsNearbyEventsWithoutMixingKindsOrLevelsAndExpiresFromLastSound() {
        zones.add(world, 1, 0, -4, 64, 0, 8, false);
        var first = zones.snapshot(world, 1, 0).getFirst();
        zones.add(world, 1, 500, -1, 64, 0, 12, false);
        zones.add(world, 1, 500, -4, 64, 0, 48, true);
        zones.add(world, 1, 500, -4, 58, 0, 8, false);
        var current = zones.snapshot(world, 1, 501);
        assertEquals(3, current.size());
        var merged = current.getLast();
        assertEquals(first.id(), merged.id());
        assertEquals(1, first.count());
        assertEquals(2, merged.count());
        assertEquals("noise", merged.kind());
        assertEquals(12, merged.radius());
        assertEquals(11_999, merged.remainingMs());
        assertEquals("shot", current.get(1).kind());
        assertEquals(58, current.getFirst().y());
        assertEquals(1, zones.snapshot(world, 1, 12_499).getLast().remainingMs());
        assertTrue(zones.snapshot(world, 1, 12_500).isEmpty());
    }

    @Test void staleBurstsNeverMergeAndInvalidRadiiAreIgnored() {
        for (double radius : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY})
            zones.add(world, 1, 0, 0, 64, 0, radius, false);
        assertTrue(zones.snapshot(world, 1, 0).isEmpty());
        zones.add(world, 1, 100, 0, 64, 0, 6, false);
        String old = zones.snapshot(world, 1, 100).getFirst().id();
        zones.add(world, 1, 12_100, 0, 64, 0, 6, false);
        var fresh = zones.snapshot(world, 1, 12_100);
        assertEquals(1, fresh.size());
        assertNotEquals(old, fresh.getFirst().id());
        assertEquals(1, fresh.getFirst().count());
    }

    @Test void keepsTheMostRecentlyUpdatedSixtyFourAreas() {
        for (int i = 0; i < 64; i++) zones.add(world, 1, i, 10 * i, 64, 0, 8, false);
        zones.add(world, 1, 64, 0, 64, 0, 8, false);
        zones.add(world, 1, 65, 640, 64, 0, 8, false);
        var current = zones.snapshot(world, 1, 66);
        assertEquals(64, current.size());
        assertEquals(640, current.getFirst().x());
        assertEquals(2, current.get(1).count());
        assertTrue(current.stream().noneMatch(zone -> zone.x() == 10));
    }

    @Test void isolatesTheWorldAndEachGeneration() {
        UUID other = UUID.randomUUID();
        zones.add(world, 1, 0, 5, 65, 5, 24, true);
        assertTrue(zones.snapshot(other, 1, 0).isEmpty());
        assertTrue(zones.snapshot(world, 2, 0).isEmpty());
        zones.add(world, 2, 1, 5, 65, 5, 24, true);
        assertEquals(1, zones.snapshot(world, 2, 1).getFirst().count());
        assertTrue(zones.snapshot(world, 1, 1).isEmpty());
        zones.add(other, 2, 2, 5, 65, 5, 24, true);
        assertEquals(1, zones.snapshot(other, 2, 2).getFirst().count());
        assertTrue(zones.snapshot(world, 2, 2).isEmpty());
    }
}
