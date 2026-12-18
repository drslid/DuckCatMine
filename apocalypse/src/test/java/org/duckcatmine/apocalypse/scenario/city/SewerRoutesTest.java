package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class SewerRoutesTest {
    @Test void allPumpRoomsAndShaftLandingsHaveADistantApproachOnBothPlans() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(4242, modern);
            for (var hub : city.sewers().hubs()) verify(city, hub.x(), hub.z());
            for (var s : city.sewers().shafts()) verify(city, s.axisX(), s.axisZ());
        }
    }

    private static void verify(CityLayout city, int x, int z) {
        var lanes = SewerRoutes.lanes(city, x, SUBLEVEL_Y + 1, z, 110, 190);
        assertFalse(lanes.isEmpty(), () -> "No route to " + x + " " + z);
        for (var lane : lanes) {
            assertEquals(1, Math.abs(lane.dx()) + Math.abs(lane.dz()));
            assertTrue(Math.hypot(lane.endX() - x, lane.endZ() - z) >= 16
                    || Math.max(Math.abs(x), Math.abs(z)) >= SewerGrid.EDGE - 20);
            for (int step = 0; step <= 4; step += 2) {
                int sx = lane.x(step), sz = lane.z(step);
                double distance = Math.hypot(x - sx, z - sz);
                assertTrue(distance >= 110 && distance < 190);
                assertTrue(city.inSewer(sx, SUBLEVEL_Y + 1, sz));
                assertFalse(city.sewers().water(sx, sz));
                assertNull(city.interiorAt(sx, SUBLEVEL_Y + 1, sz));
                assertFalse(SewerTransfers.footprint(sx, sz));
            }
        }
    }

    @Test void aPatrolCrossesTheJunctionAndCannotBeRetargetedByASilentSidestep() {
        var city = CityLayout.fresh(-42);
        var routes = SewerRoutes.lanes(city, -72, SUBLEVEL_Y + 1, 72, 110, 190);
        var directions = new HashSet<String>();
        for (var r : routes) {
            directions.add(r.dx() + "," + r.dz());
            assertTrue((r.endX() + 72) * r.dx() + (r.endZ() - 72) * r.dz() > 0);
            for (int n = 0; n < 300; n++) {
                assertTrue(city.inSewer(r.x(n), SUBLEVEL_Y + 1, r.z(n)));
                if (r.x(n) == r.endX() && r.z(n) == r.endZ()) break;
                assertTrue(n < 299);
            }
        }
        assertEquals(4, directions.size());
        for (int y : new int[]{Terrain.CITY_Y + 1, SUBLEVEL_Y + 4, Metro.FLOOR + 1})
            assertTrue(SewerRoutes.lanes(city, -72, y, 72, 110, 190).isEmpty());
        assertTrue(SewerRoutes.lanes(city, 1600, SUBLEVEL_Y + 1, 1700, 110, 190).isEmpty());
        assertTrue(SewerRoutes.lanes(city, -72, SUBLEVEL_Y + 1, 72, 110, 110).isEmpty());
    }
}
