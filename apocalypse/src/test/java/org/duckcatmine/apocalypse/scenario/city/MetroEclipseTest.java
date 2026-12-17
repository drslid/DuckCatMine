package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MetroEclipseTest {
    @Test void bothLanesCrossTheThresholdAtTheFirstUndergroundLintel() {
        int entrances = 0;
        for (var stop : MetroNetwork.STOPS) {
            var f = Metro.frame(null, stop);
            if (!Metro.streetAccess(stop)) {
                // République M2 uses M1's entrance, not a second staircase over its own hall.
                assertFalse(Metro.eclipseShelter(f.worldX(-6, 4), 61, f.worldZ(-6, 4)));
                assertFalse(Metro.outdoorEntrance(f.worldX(-10, 4), 65, f.worldZ(-10, 4)));
                continue;
            }
            entrances++;
            for (int v = 4; v <= 5; v++) {
                for (int u = -12; u <= -5; u++) {
                    int x = f.worldX(u, v), z = f.worldZ(u, v);
                    assertTrue(Metro.outdoorEntrance(x, Terrain.CITY_Y + 1, z), stop::accessLabel);
                    assertFalse(Metro.eclipseShelter(x, Terrain.CITY_Y + 1, z));
                }
                for (int i = 0; i < Terrain.CITY_Y - Metro.FLOOR; i++) {
                    int x = f.worldX(-10 + i, v), z = f.worldZ(-10 + i, v);
                    // Walking along a stair can put the feet in the stair block or in the air above.
                    for (int half = 0; half <= 1; half++) {
                        int feet = Terrain.CITY_Y - i + half;
                        assertEquals(i < 4, Metro.outdoorEntrance(x, feet, z), stop::accessLabel);
                        assertEquals(i >= 4, Metro.eclipseShelter(x, feet, z), stop::accessLabel);
                    }
                }
            }
            for (int v : new int[]{3, 6})
                assertFalse(Metro.eclipseShelter(f.worldX(-6, v), 61, f.worldZ(-6, v)), stop::accessLabel);
        }
        assertEquals(StreetAtlas.ENTRIES.size(), entrances);
    }

    @Test void stairsToTheIslandAndServiceGalleriesHaveNoHalfStepGaps() {
        for (var stop : MetroNetwork.STOPS) {
            var f = Metro.frame(null, stop);
            for (int v : new int[]{-4, 0, 6}) {
                for (int i = 0; i < Metro.FLOOR - Metro.UNDERPASS; i++) {
                    int x = f.worldX(-6 - i, v), z = f.worldZ(-6 - i, v);
                    assertTrue(Metro.eclipseShelter(x, Metro.FLOOR - i, z), stop::accessLabel);
                    assertTrue(Metro.eclipseShelter(x, Metro.FLOOR - i + 1, z), stop::accessLabel);
                    assertFalse(Metro.inTunnel(x, Metro.FLOOR - i, z), stop::accessLabel);
                }
            }
            for (int v = -5; v <= 6; v++) {
                int x = f.worldX(-12, v), z = f.worldZ(-12, v);
                assertTrue(Metro.eclipseShelter(x, Metro.UNDERPASS + 1, z));
                assertFalse(Metro.eclipseShelter(x, Metro.UNDERPASS, z));
            }
        }
        for (int z = Metro.LINK_Z; z < Metro.LANDING_Z; z++) {
            int y = CityLayout.SUBLEVEL_Y - (z - Metro.LINK_Z);
            assertTrue(Metro.eclipseShelter(Metro.LINK, y, z));
            assertTrue(Metro.eclipseShelter(Metro.LINK, y + 1, z));
            assertFalse(Metro.inTunnel(Metro.LINK, y, z));
        }
        var city = CityLayout.of(4242, true);
        for (var link : SewerTransfers.LINKS) for (int z = link.bottom(); z <= link.z(); z++) {
            int y = link.floor(z);
            if (link.tread(z)) assertTrue(city.inSewer(link.x(), y, z));
            assertTrue(city.inSewer(link.x(), y + 1, z));
        }
    }

    @Test void trainsStayShelteredThroughBendsAndConnectionsWithoutShelteringTheStreetAbove() {
        for (var route : MetroNetwork.ROUTES) for (var rail : route.tracks()) {
            assertTrue(Metro.eclipseShelter(rail.x(), Metro.FLOOR, rail.z()));
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                assertTrue(Metro.eclipseShelter(rail.x() + dx, Metro.FLOOR, rail.z() + dz));
                assertTrue(Metro.eclipseShelter(rail.x() + dx, Metro.FLOOR + 1, rail.z() + dz));
            }
            assertFalse(Metro.eclipseShelter(rail.x(), Terrain.CITY_Y + 1, rail.z()));
        }
        for (int z = Metro.Z; z <= Metro.TRANSFER_Z; z++)
            assertTrue(Metro.eclipseShelter(3, Metro.FLOOR + 1, z));
        assertFalse(Metro.eclipseShelter(6, Metro.FLOOR + 1, Metro.Z + 12));
    }
}
