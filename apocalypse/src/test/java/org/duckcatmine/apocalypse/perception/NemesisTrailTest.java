package org.duckcatmine.apocalypse.perception;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NemesisTrailTest {
    private final UUID world = UUID.randomUUID();
    private final NemesisTrail trail = new NemesisTrail();

    @Test void followsSuccessiveDistrictsWithoutKnowingWhereTheDriverIsNow() {
        trail.add(world, 1, 0, 60_000, 120, 64, 0, 48);
        trail.add(world, 1, 1_000, 60_000, 168, 64, 0, 24);
        trail.add(world, 1, 2_000, 60_000, 216, 64, 0, 28);
        assertEquals(120, trail.newest(world, 1, 3_000, 0, 64, 0).x());
        assertEquals(168, trail.newest(world, 1, 25_000, 120, 64, 0).x());
        assertEquals(216, trail.newest(world, 1, 40_000, 168, 64, 0).x());
        assertNull(trail.newest(world, 1, 62_000, 216, 64, 0));
    }

    @Test void checksDistanceInAllAxesAndCapsEvenTheLoudestEvents() {
        trail.add(world, 1, 20, 1000, -128, 64, 0, 160);
        assertNotNull(trail.newest(world, 1, 20, 0, 64, 0));
        assertNull(trail.newest(world, 1, 20, 0, 65, 0));
        assertNull(trail.newest(world, 1, 20, 1, 64, 0));
    }

    @Test void invalidSilentExpiredAndCrossWorldSignalsAreNeverReplayed() {
        for (double radius : new double[] {Double.NaN, Double.POSITIVE_INFINITY, 0, -1})
            trail.add(world, 1, 100, 500, 0, 64, 0, radius);
        trail.add(world, 1, 100, 0, 0, 64, 0, 48);
        assertNull(trail.newest(world, 1, 100, 0, 64, 0));
        trail.add(world, 1, 100, 500, 0, 64, 0, 48);
        assertNull(trail.newest(world, 1, 99, 0, 64, 0));
        assertNull(trail.newest(world, 1, 600, 0, 64, 0));
        assertNull(trail.newest(UUID.randomUUID(), 1, 105, 0, 64, 0));
        assertNull(trail.newest(world, 2, 105, 0, 64, 0));
        trail.add(world, 2, 105, 500, 1000, 64, 0, 48);
        assertNull(trail.newest(world, 1, 106, 0, 64, 0));
    }

    @Test void repeatedBellsKeepOnePlaceInTheBoundedHistory() {
        trail.add(world, 1, 0, 60_000, 0, 64, 0, 48);
        for (int i = 1; i <= 500; i++) trail.add(world, 1, i, 60_000, 400, 64, 0, 28);
        assertNotNull(trail.newest(world, 1, 500, 0, 64, 0));
        for (int i = 1; i <= 126; i++) trail.add(world, 1, 500 + i, 60_000, 400 + i * 2, 64, 0, 28);
        assertNotNull(trail.newest(world, 1, 700, 0, 64, 0));
        trail.add(world, 1, 700, 60_000, 800, 64, 0, 28);
        assertNull(trail.newest(world, 1, 700, 0, 64, 0));
    }
}
