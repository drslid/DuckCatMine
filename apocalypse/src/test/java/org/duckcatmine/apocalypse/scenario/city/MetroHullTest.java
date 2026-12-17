package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Location;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Pose;
import org.junit.jupiter.api.Test;

class MetroHullTest {
    private static Location at(Pose pose, double across, double along, double y) {
        var local = new MetroCabin(across, along);
        return new Location(null, local.worldX(pose), y, local.worldZ(pose), 12, 14);
    }

    @Test void bothCarsStopInfectedFromEveryApproachEvenThroughAnOpenDoor() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            for (int car : new int[]{-2, 2}) {
                var pose = table.carPose(leg.departure() + car);
                var hull = MetroHull.of(pose, .60, 1.95);
                for (int side : new int[]{-1, 1}) {
                    var from = at(pose, 2 * side, 0, 45);
                    var to = at(pose, .5 * side, 0, 45);
                    assertTrue(hull.hits(from, to));
                    assertTrue(hull.hits(from, at(pose, -3 * side, 0, 45)));
                    assertTrue(hull.hits(at(pose, 0, 4 * side, 44), at(pose, 0, -4 * side, 44)));
                    assertFalse(hull.hits(from, at(pose, 2 * side, 6, 45)));
                    assertTrue(hull.contains(to));
                    assertFalse(hull.contains(from));
                    // A player's existing boarding rule remains independent of the infected envelope.
                    assertTrue(MetroCabin.local(pose, from.getX(), from.getZ())
                            .through(MetroCabin.local(pose, to.getX(), to.getZ()), side));
                }
            }
        }
    }

    @Test void railBedCrawlersJumpsAndSeparateFloorsRespectTheFullVerticalSweep() {
        var pose = new Pose(null, -16.5, 23.5, -1, 0);
        var hull = MetroHull.of(pose, .60, .88);
        assertTrue(hull.contains(at(pose, 0, 0, 44)));
        assertTrue(hull.hits(at(pose, 0, 0, 48), at(pose, 0, 0, 44)));
        assertFalse(hull.hits(at(pose, 0, -4, 41), at(pose, 0, 4, 41)));
        assertFalse(hull.hits(at(pose, 0, -4, 47), at(pose, 0, 4, 47)));
        assertFalse(hull.hits(at(pose, 0, 0, 48), at(pose, 6, 0, 45)));
        assertFalse(hull.contains(at(pose, 0, 0, MetroCar.TOP)));
        assertFalse(hull.contains(at(pose, 0, 0, hull.bottom())));
        var safe = hull.beside(at(pose, 0, 0, 44), -1);
        assertEquals(45, safe.getY());
        assertEquals(12, safe.getYaw());
        assertFalse(hull.contains(safe));
    }

    @Test void diagonalCornersAllowForWideMobsAndKeepBothEscapeSidesOutside() {
        int bends = 0;
        for (var table : MetroTimetable.LINES) for (int i = 0; i < table.route.tracks().size(); i++) {
            var pose = table.carPose(i);
            if (Math.abs(pose.dx() * pose.dz()) < .01) continue;
            bends++;
            for (double width : new double[]{.3, .6, 1.2}) {
                var hull = MetroHull.of(pose, width, 2.9);
                double margin = width * .5 * (Math.abs(pose.dx()) + Math.abs(pose.dz()));
                assertEquals(MetroCar.HALF_WIDTH + margin, hull.side(), 1e-8);
                for (int side : new int[]{-1, 1}) {
                    Location mob = at(pose, side * (hull.side() - .02), side * .25, 45);
                    assertTrue(hull.contains(mob));
                    assertFalse(hull.contains(hull.beside(mob, side)));
                    assertFalse(hull.contains(hull.beyond(mob)));
                    assertTrue(hull.hits(at(pose, 3 * side, 2, 45), at(pose, -3 * side, -2, 45)));
                }
            }
        }
        assertTrue(bends > 0);
    }
}
