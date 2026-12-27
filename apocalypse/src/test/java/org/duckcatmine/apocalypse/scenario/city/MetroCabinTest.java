package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class MetroCabinTest {
    @Test void bothCarsOpenAwayFromTheIslandOnBothTracksOfEveryStation() {
        var platforms = new HashSet<MetroNetwork.Track>();
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var rail = leg.platform();
            platforms.add(rail);
            int side = MetroCabin.boardingSide(rail, (x, z) -> true);
            assertEquals(1, Math.abs(side));
            for (int offset : new int[]{-2, 2}) {
                var pose = table.carPose(leg.departure() + offset);
                var island = MetroCabin.local(pose, rail.stop().x() + .5, rail.stop().z() + .5);
                assertEquals(-2, island.x() * side, 1e-8);
                var exit = new MetroCabin(1.55 * side, 0);
                var stop = rail.stop();
                double across = stop.vertical() ? exit.worldX(pose) - stop.x() - .5 : exit.worldZ(pose) - stop.z() - .5;
                assertEquals(3.55, Math.abs(across), 1e-8);
                var platform = new MetroCabin(1.35 * side, 0);
                var step = new MetroCabin(1.15 * side, 0);
                assertTrue(platform.hits(step));
                assertTrue(platform.through(step, side));
                assertTrue(step.through(platform, side));
                assertFalse(platform.through(step, -side));
                assertFalse(platform.through(step, 0));
                assertTrue(step.clear(side));
                assertFalse(step.clear(-side));
                assertFalse(step.clear(0));
            }
        }
        assertEquals(2 * MetroNetwork.ALL_STOPS.size(), platforms.size());
    }

    @Test void anObstructionAtEitherCarSelectsTheSameSafeSideForTheWholeTrain() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var rail = leg.platform();
            var stop = rail.stop();
            int outer = MetroCabin.platformSide(rail);
            for (int offset : new int[]{-3, -2, -1, 1, 2, 3}) {
                int wallX = 2 * rail.x() - stop.x() + offset * rail.dx();
                int wallZ = 2 * rail.z() - stop.z() + offset * rail.dz();
                assertEquals(-outer, MetroCabin.boardingSide(rail, (x, z) -> x != wallX || z != wallZ));
            }
            assertEquals(0, MetroCabin.boardingSide(rail, (x, z) -> false));
        }
    }

    @Test void collisionCoversWindowsEndsAndStepsThatSkipOverTheWholeCar() {
        var outside = new MetroCabin(1.4, 1.14);
        var window = new MetroCabin(1.1, 1.14);
        assertTrue(outside.hits(window));
        assertFalse(outside.through(window, 1));
        assertTrue(new MetroCabin(0, -2.3).hits(new MetroCabin(0, -1.9)));
        assertTrue(new MetroCabin(0, 2.3).hits(new MetroCabin(0, 1.9)));
        assertTrue(new MetroCabin(-3, 0).hits(new MetroCabin(3, 0)));
        assertFalse(new MetroCabin(-3, 0).through(new MetroCabin(3, 0), 1));
        assertFalse(new MetroCabin(1.3, -2.1).hits(new MetroCabin(1.3, 2.1)));
        assertFalse(new MetroCabin(-2, -2.1).hits(new MetroCabin(2, -2.1)));
        assertFalse(new MetroCabin(1.3, 0).through(new MetroCabin(.1, 1.1), 1));
    }

    @Test void closingDoorsSeparateTheTwoSidesOfTheThreshold() {
        for (int side : new int[]{-1, 1}) {
            var inside = new MetroCabin(side * .75, .2);
            var outside = new MetroCabin(side * .97, .2);
            assertTrue(inside.clear(side));
            assertTrue(outside.clear(side));
            assertTrue(outside.onPlatform(side));
            assertFalse(inside.onPlatform(side));
            assertTrue(inside.inside().clear(0));
            assertFalse(outside.clear(0));
            assertTrue(inside.inside().x() * side > 0);
        }
    }

    @Test void subStepCrossingsStillRequireAnOpenDoorOnThePlatformSide() {
        for (int side : new int[]{-1, 1}) for (double offset : new double[]{-.06, .06}) {
            double x = side * (MetroCabin.SIDE + offset);
            var step = new MetroCabin(x, .12);
            assertTrue(step.atThreshold(side));
            assertFalse(step.atThreshold(0));
            assertFalse(step.atThreshold(-side));
            assertFalse(new MetroCabin(x, .75).atThreshold(side));
            assertFalse(step.onMovingDeck());
        }
    }

    @Test void leavesExposeTwoBlocksWithoutSlidingPastTheCarEnds() {
        for (int end : new int[]{-1, 1}) {
            var closed = new Transformation(new Vector3f(.84f, 1, end < 0 ? -1 : 0), new Quaternionf(),
                    new Vector3f(.32f, .95f, 1), new Quaternionf());
            for (int i = 0; i <= 10; i++) {
                var leaf = MetroCar.slideLeaf(closed, end, i / 10f);
                float start = leaf.getTranslation().z, finish = start + leaf.getScale().z;
                assertEquals(i / 10f, end < 0 ? -finish : start, 1e-6);
                assertTrue(start >= -MetroCar.INNER_Z && finish <= MetroCar.INNER_Z && start < finish);
            }
            assertEquals(closed, MetroCar.slideLeaf(closed, end, 0));
        }
    }

    @Test void fullWidthAndDiagonalApproachesAreNativeOnBothSides() {
        for (int side : new int[]{-1, 1}) for (double z : new double[]{-.7, -.55, .45, .68, .7}) {
            var platform = new MetroCabin(side * 1.32, z);
            var cabin = new MetroCabin(side * .42, z);
            assertTrue(platform.approaching(cabin, side));
            assertTrue(platform.through(cabin, side));
            assertTrue(cabin.through(platform, side));
            assertTrue(platform.through(new MetroCabin(side * .42, -z), side));
            assertFalse(platform.approaching(cabin, -side));
            assertFalse(platform.approaching(cabin, 0));
        }
    }

    @Test void aClippedShoulderKeepsItsStrideWithoutAdmittingWindowsOrKnockback() {
        for (int side : new int[]{-1, 1}) for (int direction : new int[]{-1, 1}) {
            double lip = direction < 0 ? MetroCabin.SIDE : .5;
            double start = side * (lip - direction * .02);
            double end = side * (lip + direction * .12);
            for (double z : new double[]{-.98, -.8, .75, .88}) {
                var from = new MetroCabin(start, z);
                var to = new MetroCabin(end, z);
                assertFalse(from.betweenJambs(to, side));
                var guided = from.guide(to, side);
                assertNotNull(guided);
                assertEquals(to.x(), guided.x());
                assertTrue(guided.clear(side));
                assertTrue(Math.abs(guided.z() - z) < .35);
                assertNull(from.guide(to, 0));
                assertNull(from.guide(to, -side));
                assertNull(from.guide(new MetroCabin(start, z - .12), side));
                assertNull(from.guide(new MetroCabin(start + side * direction * .8, z), side));
            }
            assertNull(new MetroCabin(start, 1.14).guide(new MetroCabin(end, 1.14), side));
        }
    }

    @Test void aSmallShoulderContactCanWaitForTheBatchedMoveWithoutBoarding() {
        for (int side : new int[]{-1, 1}) {
            var partial = new MetroCabin(side * (MetroCabin.SIDE - .032), .88);
            assertTrue(partial.nearEntrance(side));
            assertFalse(partial.atThreshold(side));
            assertFalse(partial.nearEntrance(-side));
            assertFalse(partial.nearEntrance(0));
            var next = new MetroCabin(partial.x() - side * .032, .88);
            assertTrue(next.smallStepFrom(partial));
            assertFalse(next.nearEntrance(side));
            assertTrue(partial.approaching(next, side));
            assertTrue(partial.guide(next, side).clear(side));
        }
    }

    @Test void motionSmoothsSingleTickJitterAndRecoversAfterAnInterruption() {
        long frame = -1;
        int next = 80;
        for (int now : new int[]{80, 80, 82, 84, 84, 85}) {
            frame = MetroTimetable.frame(frame, now);
            assertEquals(next++, frame);
        }
        assertEquals(100, MetroTimetable.frame(frame, 100));
        assertEquals(1, MetroTimetable.frame(frame, 1));
    }

    @Test void walkingMovesInTheLookDirectionAndStopsAtTheGlassThroughBends() {
        for (var table : MetroTimetable.LINES) {
            var seat = new MetroCabin(.2, -.8);
            var last = table.carPose(table.state(-1).position() + 2);
            for (int tick = 0; tick < table.period; tick++) {
                var pose = table.carPose(table.state(tick).position() + 2);
                var at = MetroCabin.local(pose, seat.worldX(pose), seat.worldZ(pose));
                assertEquals(seat.x(), at.x(), 1e-8);
                assertEquals(seat.z(), at.z(), 1e-8);
                assertTrue(Math.hypot(seat.worldX(pose) - seat.worldX(last), seat.worldZ(pose) - seat.worldZ(last)) < .55);
                var ahead = seat.walk(pose, .09, 0);
                assertEquals(seat.worldX(pose) + .09, ahead.worldX(pose), 1e-8);
                assertEquals(seat.worldZ(pose), ahead.worldZ(pose), 1e-8);
                assertTrue(seat.walk(pose, -8, 12).clear(0));
                last = pose;
            }
        }
    }
}
