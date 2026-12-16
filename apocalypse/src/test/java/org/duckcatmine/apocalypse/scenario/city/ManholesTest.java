package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.junit.jupiter.api.Test;

class ManholesTest {
    @Test void accessOnBothStreetPlansStaysOffLanesEntrancesAndLights() {
        for (boolean modern : new boolean[]{true, false})
            for (long seed : new long[]{4242, -74}) checkPlan(CityLayout.of(seed, modern));
    }

    private static void checkPlan(CityLayout city) {
        var used = new HashSet<Pos>();
        int[] quadrants = new int[4], directions = new int[4];
        int step = CityLayout.CELL, edge = CityLayout.CITY_EDGE;
        for (int line = -edge + step; line < edge; line += step) {
            for (int mid = -edge + step / 2; mid < edge; mid += step) {
                for (boolean east : new boolean[]{true, false}) {
                    int mx = east ? mid : line, mz = east ? line : mid;
                    var shaft = Manholes.along(city, mx, mz, east);
                    assertEquals(shaft, Manholes.along(city, mx, mz, east));
                    if (shaft == null) continue;
                    assertEquals(east, shaft.east());
                    int offset = Math.abs((east ? shaft.axisX() : shaft.axisZ()) - mid);
                    assertTrue(offset >= 7 && offset <= 14, shaft::toString);
                    assertEquals(line, east ? shaft.axisZ() : shaft.axisX());
                    assertTrue(shaft.depth() == 4 || shaft.depth() == 5);
                    assertEquals(line + shaft.side() * shaft.depth(), east ? shaft.z() : shaft.x());
                    checkLanding(city, used, shaft);
                    quadrants[(shaft.x() < 0 ? 2 : 0) + (shaft.z() < 0 ? 1 : 0)]++;
                    directions[(east ? 2 : 0) + (shaft.side() > 0 ? 1 : 0)]++;
                }
            }
        }
        for (int n : quadrants) assertTrue(n > 225, "Sparse district " + n);
        for (int n : directions) assertTrue(n > 100, "Missing orientation " + n);
    }

    private static void checkLanding(CityLayout city, Set<Pos> used, Manholes.Shaft shaft) {
        for (int i = -1; i <= 1; i++) {
            int x = shaft.x() + (shaft.east() ? i : 0), z = shaft.z() + (shaft.east() ? 0 : i);
            assertTrue(used.add(new Pos(x, Terrain.CITY_Y, z)), shaft::toString);
            assertFalse(city.roadway(x, z), shaft::toString);
            assertFalse(StreetDetails.lampSocket(city, x, z), shaft::toString);
            assertFalse(StreetDetails.doorstep(city, x, z), shaft::toString);
            for (var p : city.placementsAt(x, z))
                assertTrue(x < p.minX() || x > p.maxX() || z < p.minZ() || z > p.maxZ(), p::toString);
            for (int d = 3; d <= shaft.depth(); d++)
                assertFalse(Metro.entrance(shaft.east() ? x : shaft.axisX() + shaft.side() * d,
                        shaft.east() ? shaft.axisZ() + shaft.side() * d : z), shaft::toString);
        }
    }

    @Test void noAccessOutsideTheCity() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(4242, modern);
            assertNull(Manholes.along(city, 0, -648, true));
            assertNull(Manholes.along(city, 648, 0, false));
        }
    }
}
