package org.duckcatmine.apocalypse.economy;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.junit.jupiter.api.Test;

class StreetPlacementTest {
    @Test void densePavementsRespectBothStreetPlansAndNegativeChunks() {
        for (boolean modern : new boolean[]{true, false}) {
            long seed = 4242;
            var city = CityLayout.of(seed, modern);
            int[] quadrants = new int[4];
            var directions = new HashSet<Integer>();
            for (int cx = -20; cx < 20; cx++) for (int cz = -20; cz < 20; cz++) {
                var site = StreetPlacement.find(city, seed, cx, cz, candidate -> true);
                if (site == null) continue;
                assertEquals(site, StreetPlacement.find(city, seed, cx, cz, candidate -> true));
                int x = site.x(), z = site.z(), dx = site.dx(), dz = site.dz();
                assertEquals(cx, x >> 4);
                assertEquals(cz, z >> 4);
                assertTrue(city.isStreet(x, z) && !city.roadway(x, z) && !city.footpath(x, z));
                assertTrue(city.isStreet(x + dx, z + dz) && !city.roadway(x + dx, z + dz));
                assertTrue(city.roadway(x + 2 * dx, z + 2 * dz));
                assertFalse(Metro.entrance(x, z));
                directions.add(2 * dx + dz);
                quadrants[(cx < 0 ? 2 : 0) + (cz < 0 ? 1 : 0)]++;
            }
            assertEquals(4, directions.size());
            for (int count : quadrants) assertTrue(count >= 30, "Only " + count + " opportunities in a quadrant");
        }
    }

    @Test void aBlockedColumnCanBeBypassedAndAnEntirelyProtectedChunkIsSkipped() {
        var city = CityLayout.of(4242, true);
        for (int cx = -10; cx <= 10; cx++) {
            var first = StreetPlacement.find(city, 4242, cx, 1, site -> true);
            if (first == null) continue;
            var fallback = StreetPlacement.find(city, 4242, cx, 1, site -> !site.equals(first));
            if (fallback == null) continue;
            assertNotEquals(first, fallback);
            assertNull(StreetPlacement.find(city, 4242, cx, 1, site -> false));
            return;
        }
        fail("No alternative sites along the main avenue");
    }

    @Test void metroEntrancesCrosswalksAndCountryRoadsStayClear() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(-74, modern);
            for (var stop : MetroNetwork.STOPS) {
                for (int i = -3; i <= 21; i++) {
                    int x = stop.entryX() + (stop.vertical() ? -1 : i);
                    int z = stop.entryZ() + (stop.vertical() ? i : 1);
                    assertNull(StreetPlacement.pavement(city, x, z));
                }
            }
            assertNull(StreetPlacement.pavement(city, 30, 29));
            assertNull(StreetPlacement.find(city, -74, 40, 1, site -> fail("Outside city")));
        }
    }
}
