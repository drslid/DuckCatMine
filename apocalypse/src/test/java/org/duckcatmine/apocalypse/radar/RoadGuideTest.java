package org.duckcatmine.apocalypse.radar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.duckcatmine.apocalypse.radar.Gps.Icon;
import org.duckcatmine.apocalypse.radar.Gps.Pin;
import org.duckcatmine.apocalypse.radar.RoadGuide.Point;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.junit.jupiter.api.Test;

class RoadGuideTest {
    @Test void regionalRoutesReachEveryExpressStopFromDowntown() {
        var city = CityLayout.of(4242, true, true, 3);
        for (var stop : city.stations()) {
            var route = RoadGuide.plan(city, -168, -360, stop.x(), stop.z());
            assertFalse(route.isEmpty(), stop.name());
            assertTrue(route.getLast().distance(stop.x() + .5, stop.z() + .5) <= 96, stop.name());
            for (var p : route) assertTrue(city.roadway(p.x(), p.z()), stop.name());
        }
    }

    @Test void westOfThePortTheGpsCrossesOnARealDeck() {
        var city = CityLayout.of(4242,true,true,true);
        var route = RoadGuide.plan(city,-2510,24,-1718,24);
        assertFalse(route.isEmpty());
        for (Point point:route) {
            assertTrue(city.roadway(point.x(),point.z()));
            assertTrue(city.groundY(point.x(),point.z())>=64);
        }
        assertTrue(RoadGuide.plan(CityLayout.of(4242,true,true,1),-2510,24,-1718,24).isEmpty());
    }
    @Test void bothPlansReachLandmarksAndStreetEntrancesWithoutCuttingCorners() {
        for (boolean modern : List.of(false, true)) {
            var city = CityLayout.of(4242, modern);
            for (var place : city.destinations()) check(city, place.x(), place.z());
            for (var stop : MetroNetwork.STOPS) check(city, stop.entryX(), stop.entryZ());
        }
    }

    private static void check(CityLayout city, int x, int z) {
        var path = RoadGuide.plan(city, -168, -360, x, z);
        assertFalse(path.isEmpty(), () -> "Destination " + x + " " + z + ", modern " + city.modernStreets());
        assertTrue(path.getFirst().distance(-167.5, -359.5) <= 3);
        assertTrue(path.getLast().distance(x + .5, z + .5) <= CityLayout.CELL);
        Point previous = path.getFirst();
        for (var point : path) {
            int dx = point.x() - previous.x(), dz = point.z() - previous.z();
            if (point != previous) assertEquals(3, Math.max(Math.abs(dx), Math.abs(dz)));
            for (int k = 0; k <= 3; k++) {
                int px = previous.x() + k * dx / 3, pz = previous.z() + k * dz / 3;
                assertTrue(city.roadway(px, pz));
                if (dx != 0 && dz != 0 && k < 3) {
                    assertTrue(city.roadway(px + dx / 3, pz));
                    assertTrue(city.roadway(px, pz + dz / 3));
                }
            }
            previous = point;
        }
    }

    @Test void sameSeedNeverSharesTheOldGridWithAChangedPlan() {
        var old = CityLayout.of(-74);
        var modern = CityLayout.of(-74, true);
        var oldRoad = RoadGuide.plan(old, -216, -216, -216, -120);
        var curved = RoadGuide.plan(modern, -216, -216, -216, -120);
        assertFalse(curved.isEmpty());
        assertTrue(oldRoad.contains(new Point(-216, -168)));
        assertFalse(curved.contains(new Point(-216, -168)));
        assertEquals(oldRoad, RoadGuide.plan(old, -216, -216, -216, -120));
        assertTrue(RoadGuide.plan(old, -1000, -1000, 0, 0).isEmpty());
        assertTrue(RoadGuide.plan(old, 24, 24, Integer.MIN_VALUE, 24).isEmpty());
    }

    @Test void onePendingJobPerRunAndNoStaleDirectionAfterATurnOrDestinationChange() {
        var city = CityLayout.of(4242, true);
        var guide = new RoadGuide();
        var jobs = new ArrayList<Runnable>();
        var north = new Pin(Icon.POLICE, "Police", 0, -384);
        assertNull(guide.follow(city, 24.5, 24.5, north, 0, ignored -> false));
        assertNull(guide.follow(city, 24.5, 24.5, north, 0, jobs::add));
        assertNull(guide.follow(city, 24.5, 24.5, north, 1100, jobs::add));
        assertEquals(1, jobs.size());
        jobs.removeFirst().run();
        var leg = guide.follow(city, 24.5, 24.5, north, 1200, jobs::add);
        assertNotNull(leg);
        assertEquals(384, leg.metres());
        assertTrue(leg.dz() < 0);
        for (int step = 1; step <= 12; step++) {
            var moving = new Pin(Icon.POLICE, "Police", 0, -384 + step);
            assertEquals(384 - step, guide.follow(city, 24.5, 24.5 - step, moving, 1300, jobs::add).metres());
        }
        var closer = guide.follow(city, 24.5, -23.5, new Pin(Icon.POLICE, "Police", 0, -336), 1500, jobs::add);
        assertTrue(closer.first() > leg.first());
        assertEquals(336, closer.metres());
        assertTrue(jobs.isEmpty());
        assertNull(guide.follow(city, 84.5, 24.5, new Pin(Icon.POLICE, "Police", -60, -384), 1600, jobs::add));
        assertEquals(1, jobs.size());
        jobs.removeFirst().run();
        assertNull(guide.follow(city, 84.5, 24.5, new Pin(Icon.EAU, "Eau", 80, 0), 1650, jobs::add));
        assertNull(guide.follow(city, 84.5, 24.5, new Pin(Icon.EAU, "Eau", 16, 0), 3000, jobs::add));
        assertTrue(jobs.isEmpty());
    }

    @Test void plotTheUpcomingStreetBelowContactsOnlyOnVisibleTerrainAtEveryZoom() {
        var target = new Pin(Icon.METRO, "Station", 0, -200);
        var seen = new Pin(Icon.INFECTE, "runner", 12, 0);
        var direct = new Gps(33, List.of(new Gps.Contact("Alex", 3)), List.of(target, seen), target, 180);
        var points = List.of(new Point(0, 0), new Point(9, 0), new Point(18, 0), new Point(21, 0), new Point(24, 0));
        var gps = direct.following(new RoadGuide.Leg(points, 0, 9, 0, 260));
        assertSame(target, gps.target());
        assertSame(direct.players(), gps.players());
        assertEquals(direct.bed(), gps.bed());
        assertEquals(0, direct.direction(180));
        assertEquals(16, gps.direction(180));
        assertEquals(260, gps.metres());
        for (int size : new int[]{57, 128}) for (double units : new double[]{.5, 1, 2}) {
            var chart = new GpsChart(size, units, 180);
            chart.draw(gps, .5, .5, (x, z) -> x >= 21 ? GpsTerrain.UNKNOWN : GpsTerrain.STREET);
            int c = size / 2;
            assertEquals(Icon.INFECTE.color, chart.pixels[c][c + (int) (12 / units)]);
            assertEquals(Gps.GUIDE, chart.pixels[c][c + (int) ((units == 2 ? 18 : 6) / units)]);
            if (c * units > 24) assertEquals(GpsTerrain.UNKNOWN, chart.pixels[c][c + (int) (24 / units)]);
            assertNotEquals(Gps.GUIDE, chart.pixels[c - 6][c]);
        }
    }
}
