package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StreetPlanTest {
    @Test void lampPostsLeaveTheDoorstepFreeOnBothStreetPlans() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(482131L, modern);
            // These three sockets used to be one block in front of south-facing oak doors.
            for (int[] pos : new int[][]{{-397, -125}, {179, 19}, {323, 259}}) {
                int x = pos[0], z = pos[1];
                assertTrue(StreetDetails.lampSocket(city, x, z));
                assertTrue(StreetDetails.doorstep(city, x, z));
                assertFalse(StreetDetails.doorstep(city, x + 1, z));
                assertFalse(StreetDetails.lampSocket(city, x, z - 1));
            }
            int clear = 0;
            for (int x = -565; x < 565; x += 24) {
                if (StreetDetails.lampSocket(city, x, 19) && !StreetDetails.doorstep(city, x, 19)) clear++;
            }
            assertTrue(clear > 10, "Other lamps along the same pavement must remain");
        }
    }

    @Test void oldAndNewPlansDoNotContaminateEachOtherOrLoseLandmarks() {
        var old = CityLayout.of(4242);
        var city = CityLayout.of(4242, true);
        assertSame(old, CityLayout.of(4242, false));
        assertNotSame(old, city);
        assertEquals(old.landmarks(), city.landmarks());
        assertEquals(old.sublevelEntries(), city.sublevelEntries());
        assertEquals(old.undergroundSites(), city.undergroundSites());
        for (var station : Metro.STATIONS) {
            for (int x = station.x() - 13; x <= station.x() + 11; x++) {
                for (int z = Metro.Z + 4; z <= Metro.Z + 5; z++) {
                    assertTrue(city.isStreet(x, z));
                    assertFalse(city.streets().at(x, z).drive());
                }
            }
        }
        assertFalse(old.isStreet(-133, -224));
        assertTrue(city.isStreet(-133, -224));
        assertTrue(old.isStreet(-216, -168));
        assertFalse(city.isStreet(-216, -168));
        assertEquals(StreetPlan.Surface.CENTRE, city.streets().at(-216, -168));
        assertTrue(city.streets().at(-209, -168).drive());
    }

    @Test void everyRemainingPlotIsIntactAndAllFourQuadrantsHaveRealDetours() {
        for (long seed : new long[]{4242, -74, 0, 1999}) {
            var city = CityLayout.of(seed, true);
            int houses = 0;
            for (int i = -12; i <= 12; i++) for (int j = -12; j <= 12; j++) {
                for (var plot : city.cell(i, j).placements()) {
                    assertFalse(city.streets().intersects(plot), plot::toString);
                    if (plot.kind() == CityLayout.Kind.HOUSE_SMALL || plot.kind() == CityLayout.Kind.HOUSE_LARGE) houses++;
                }
            }
            assertTrue(houses > 300);
            for (int signX : new int[]{-1, 1}) for (int signZ : new int[]{-1, 1}) {
                int cuts = 0, closed = 0, pedestrian = 0;
                for (int i = 1; i < 510; i++) for (int j = 1; j < 510; j++) {
                    int x = i * signX, z = j * signZ;
                    int distance = Math.min(CityLayout.roadDistance(x), CityLayout.roadDistance(z));
                    if (distance > 10 && city.streets().at(x, z).drive()) cuts++;
                    if (distance == 0 && !city.isStreet(x, z)) closed++;
                    if (city.footpath(x, z)) {
                        assertFalse(city.isStreet(x, z));
                        pedestrian++;
                    }
                }
                assertTrue(cuts > 1200 && closed > 1500 && pedestrian > 500, cuts + "/" + closed + "/" + pedestrian);
            }
        }
    }

    @Test void drivingNetworkIsOneComponentAcrossChunkBoundaries() {
        int edge = CityLayout.CITY_EDGE + CityLayout.ROAD_HALF;
        int stride = edge * 2 + 3;
        boolean[] road = new boolean[stride * stride];
        int[] queue = new int[road.length];
        int[] steps = {1, -1, stride, -stride};
        for (long seed : new long[]{4242, -74, 0, 1999}) {
            var plan = CityLayout.of(seed, true).streets();
            int total = 0, first = 0;
            for (int x = -edge; x <= edge; x++) for (int z = -edge; z <= edge; z++) {
                if (!plan.at(x, z).drive()) continue;
                first = (z + edge + 1) * stride + x + edge + 1;
                road[first] = true;
                total++;
            }
            queue[0] = first;
            road[first] = false;
            int visited = 1;
            for (int i = 0; i < visited; i++) for (int step : steps) {
                int next = queue[i] + step;
                if (!road[next]) continue;
                road[next] = false;
                queue[visited++] = next;
            }
            if (total != visited) for (int i = 0; i < road.length; i++) if (road[i])
                fail("seed=" + seed + " disconnected=" + (total-visited) + " at " + (i%stride-edge-1) + "," + (i/stride-edge-1));
            assertTrue(visited > 100_000);
        }
    }

    @Test void parkingLeavesAPassingLaneAndAvoidsIntersectionsAndIslands() {
        var plan = CityLayout.of(4242, true).streets();
        assertTrue(StreetFinish.bayFits(plan, 0, 26, true, 1));
        assertTrue(StreetFinish.bayFits(plan, 21, 0, false, -1));
        assertFalse(StreetFinish.bayFits(plan, 0, 24, true, 1));
        assertFalse(StreetFinish.bayFits(plan, 24, 26, true, 1));
        assertFalse(StreetFinish.bayFits(plan, -216, -168, false, 1));
    }

    @Test void layoutDoesNotDependOnVisitOrderButLocalRoadsVaryBySeed() {
        var first = CityLayout.of(4242, true).streets();
        var copy = new StreetPlan(4242);
        var other = CityLayout.of(-74, true).streets();
        int changed = 0;
        for (int x = 600; x >= -600; x -= 7) for (int z = -600; z <= 600; z += 5) {
            assertEquals(first.at(x, z), copy.at(x, z));
            if (first.at(x, z).drive() != other.at(x, z).drive()) changed++;
        }
        assertTrue(changed > 800);
    }
}
