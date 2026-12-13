package org.duckcatmine.apocalypse.combat;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Location;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.junit.jupiter.api.Test;

class ThrowableServiceTest {
    @Test void onlyThreeRegisteredItemsFollowTheTacticalPath() {
        for (String id : new String[]{ItemRegistry.SONIC_DECOY, ItemRegistry.SMOKE_FLARE, ItemRegistry.SNARE})
            assertTrue(ThrowableService.tactical(id));
        for (String other : new String[]{null, "unknown", ItemRegistry.DECOY, ItemRegistry.TIMER,
                ItemRegistry.ALARM_CLOCK, ItemRegistry.PIPE_BOMB, ItemRegistry.MOLOTOV})
            assertFalse(ThrowableService.tactical(other));
    }

    @Test void twelveFixedBeatsAtTheOriginalImpact() {
        Location point = new Location(null, 10, 63, -14);
        var decoy = new ThrowableService.Decoy(point, 831);
        point.add(4, 2, 1);
        assertEquals(10, decoy.at.getX());
        assertEquals(12_831, decoy.until);
        for (int i = 0; i < 12; i++) {
            long now = 831 + 1000L * i;
            assertTrue(decoy.pulse(now));
            assertFalse(decoy.pulse(now));
            assertFalse(decoy.pulse(now + 999));
        }
        assertFalse(decoy.pulse(decoy.until));
    }

    @Test void lagDoesNotCauseReplayOrExtendTheWindow() {
        var decoy = new ThrowableService.Decoy(new Location(null, 0, 0, 0), 0);
        assertTrue(decoy.pulse(0));
        assertTrue(decoy.pulse(4_080));
        assertFalse(decoy.pulse(4_100));
        assertTrue(decoy.pulse(5_000));
        assertFalse(decoy.pulse(12_001));
    }

    @Test void snareFollowsTheDoorwayAndStopsAtWallsAndFloorChanges() {
        Location p = new Location(null, -20.5, 6.18, 30.5);
        var across = SnareField.line(p, true, true, false);
        var along = SnareField.line(p, false, false, true);
        var west = new BoundingBox(-21.8, 6, 30.2, -21.2, 7.8, 30.8);
        var east = new BoundingBox(-19.8, 6, 30.2, -19.2, 7.8, 30.8);
        var south = new BoundingBox(-20.8, 6, 31.2, -20.2, 7.8, 31.8);
        assertTrue(across.overlaps(west));
        assertFalse(across.overlaps(east));
        assertFalse(across.overlaps(south));
        assertTrue(along.overlaps(south));
        assertFalse(along.overlaps(west));
        assertFalse(across.overlaps(west.clone().shift(0, 3, 0)));
        assertFalse(across.overlaps(west.clone().shift(0, -3, 0)));
    }
}
