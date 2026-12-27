package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Axis;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

class MetroBarrierTest {
    private static Axis crossing(Location from, Location to) {
        return MetroBarrier.hit(from, to, (x, z) -> MetroNetwork.track(x, z) != null);
    }

    private static Location at(MetroNetwork.Track rail, double u, double v, double y) {
        return new Location(null, rail.x() + .5 + u * rail.dx() + v * rail.dz(), y,
                rail.z() + .5 + u * rail.dz() - v * rail.dx());
    }

    @Test void infectedCannotCrossGlassOrDoorwaysEvenWithoutACar() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var rail = leg.platform();
            for (double width : new double[]{.3, .6, .9}) for (int sign : new int[]{-1, 1}) {
                double edge = MetroBarrier.infectedEdge(width);
                assertTrue(edge >= 1 + width / 2);
                for (int u : new int[]{-8, -2, 2, 8}) {
                    var from = at(rail, u, sign * (edge + .02), 45);
                    var into = at(rail, u, sign * (edge - .02), 45);
                    assertNotNull(MetroBarrier.hit(from, into, edge, (x, z) -> true));
                    assertNull(MetroBarrier.hit(into, from, edge, (x, z) -> true));
                    assertNotNull(MetroBarrier.hit(from, at(rail, u + 2, -sign * 1.6, 48), edge, (x, z) -> true));
                    assertNull(MetroBarrier.hit(from, at(rail, u + 1, sign * 1.6, 45), edge, (x, z) -> true));
                    assertNull(MetroBarrier.hit(from, into, edge, (x, z) -> false));
                }
                assertNull(MetroBarrier.hit(at(rail, 0, -4, 40), at(rail, 0, 4, 40), edge, (x, z) -> true));
            }
        }
    }

    @Test void noCrossingEitherWayEvenAtBendsAndBeyondTheLastM1Rails() {
        for (var route : MetroNetwork.ROUTES) for (var rail : route.tracks()) {
            for (int side : new int[]{-1, 1})
                assertNotNull(crossing(at(rail, 0, side * 1.5, 45), at(rail, 0, -side * 1.5, 45)), rail::toString);
        }
        for (int sign : new int[]{-1, 1}) {
            double x = sign * (Metro.END + 4) + .5;
            assertEquals(Axis.X, crossing(new Location(null, x, 45, Metro.Z - 2),
                    new Location(null, x, 45, Metro.Z + 3)));
        }
    }

    @Test void platformsAndUnderpassesStayWalkableWithOrWithoutTrains() {
        int platforms = 0;
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var rail = leg.platform();
            var axis = rail.dx() == 0 ? Axis.Z : Axis.X;
            platforms++;
            for (double side : new double[]{-1.21, 1.21}) {
                assertNull(crossing(at(rail, -6, side, 45), at(rail, 6, side, 45)));
                assertNull(crossing(at(rail, 0, side, 45), at(rail, 0, side, 46.25)));
                for (int door : new int[]{-2, 2}) {
                    var start = at(rail, door, side, 45);
                    assertEquals(axis, crossing(start, at(rail, door, 0, 44)));
                    assertEquals(axis, crossing(start, at(rail, door + .3, side * .9, 45.4)));
                    assertEquals(axis, crossing(at(rail, door, side, 47.5), at(rail, door + 1, -side, 46)));
                    assertNull(MetroBarrier.hit(start, at(rail, door, 0, 45), (x, z) -> false));
                }
            }
            assertNull(crossing(at(rail, -12, -6, 40), at(rail, -12, 6, 41.25)));
            assertNull(crossing(at(rail, 0, -6, 50), at(rail, 0, 6, 51)));
            assertNotNull(crossing(at(rail, -4, -7, 45), at(rail, 4, 7, 45)));
        }
        assertEquals(2 * MetroNetwork.ALL_STOPS.size(), platforms);
    }

    @Test void suburbanTracksRequireTheirOwnLoadedRailBeyondTheM1Turnarounds() {
        for (int sign : new int[]{-1, 1}) {
            var rail = MetroNetwork.ROUTES.stream().flatMap(route -> route.tracks().stream())
                    .filter(t -> t.dx() != 0 && sign * t.x() > Metro.END + 8).findFirst().orElseThrow();
            var a = at(rail, 0, 1.5, 45);
            var b = at(rail, 0, -1.5, 45);
            assertEquals(Axis.X, MetroBarrier.hit(a, b, (x, z) -> x == rail.x() && z == rail.z()));
            assertNull(MetroBarrier.hit(a, b, (x, z) -> Math.abs(x) == Metro.END));
        }
    }

    @Test void allowAnEmbeddedPedestrianToRetreatButNotCrossThroughTheCentre() {
        var rail = MetroNetwork.track(0, Metro.track(1));
        for (int sign : new int[]{-1, 1}) {
            var start = at(rail, 0, sign * 1.16, 45);
            assertNull(crossing(start, at(rail, .2, sign * 1.4, 45)));
            assertNotNull(crossing(start, at(rail, 0, -sign * 1.4, 45)));
            assertNotNull(crossing(start, at(rail, 0, sign * 1.1, 45)));
        }
    }
}
