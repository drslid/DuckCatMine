package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class MetroTimetableTest {
    @Test
    void bothPlatformsServeEachStationAndRunsHaveRoomForTwoCars() {
        for (var stop : MetroNetwork.STOPS) {
            var platforms = MetroTimetable.LINES.stream().flatMap(line -> line.legs.stream())
                    .filter(leg -> leg.platform().stop().equals(stop)).toList();
            assertEquals(2, platforms.size(), stop.name());
            assertEquals(-platforms.getFirst().platform().dx(), platforms.getLast().platform().dx());
            assertEquals(-platforms.getFirst().platform().dz(), platforms.getLast().platform().dz());
        }
        for (var table : MetroTimetable.LINES) {
            for (int tick = 0; tick < table.period; tick++) {
                var occupied = new HashSet<MetroNetwork.Track>();
                for (var run : table.runs) {
                    var current = run.at(tick);
                    int centre = (int) Math.round(current.position());
                    for (int i = -4; i <= 4; i++) assertTrue(occupied.add(table.route.at(centre + i)), "Rames trop proches");
                }
            }
        }
    }

    @Test
    void doorsStayFullyOpenForTenSecondsOnlyWhileStopped() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            assertFalse(table.state(leg.start() - 1).stopped());
            int open = 0;
            double previous = 0;
            for (int tick = 0; tick <= MetroTimetable.STOP; tick++) {
                var state = table.state(leg.start() + tick);
                assertEquals(leg.departure(), state.position());
                assertEquals(tick < MetroTimetable.STOP, state.stopped());
                assertTrue(Math.abs(state.door() - previous) <= .101);
                if (state.open()) {
                    assertEquals(1, state.door());
                    assertTrue(state.stopped());
                    assertTrue(state.seconds() >= 1 && state.seconds() <= 10);
                    open++;
                }
                previous = state.door();
            }
            assertEquals(200, open);
            assertEquals(0, previous);
        }
    }

    @Test
    void trainAudioCoversBothDirectionsWithoutDuplicatingTransitions() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            int starts = 0, brakes = 0, lastClip = -1;
            var previous = table.state(leg.start() - 1);
            for (int tick = leg.start(); tick <= leg.end(); tick++) {
                var state = table.state(tick);
                assertNull(MetroService.trainSound(null, state));
                assertNull(MetroService.trainSound(state, state));
                String sound = MetroService.trainSound(previous, state);
                previous = state;
                if (tick == leg.start() || tick == leg.end()) assertEquals("idle", sound);
                if (sound == null) continue;
                if (lastClip >= 0) assertTrue(tick - lastClip >= 11 && tick - lastClip <= 13);
                lastClip = tick;
                assertEquals(state.stopped(), sound.equals("idle"));
                switch (sound) {
                    case "start" -> {
                        assertEquals(MetroTimetable.STOP, state.age());
                        assertEquals(0, state.door());
                        starts++;
                    }
                    case "stop" -> {
                        assertTrue(leg.end() - tick >= 11 && leg.end() - tick <= 13);
                        brakes++;
                    }
                    case "idle", "drive" -> { }
                    default -> fail(sound);
                }
            }
            assertEquals(1, starts);
            assertEquals(1, brakes);
        }
    }

    @Test
    void nextTrainArrivesWithoutCallingItEvenWhenNoOneIsRiding() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            for (long tick = 0; tick < table.period; tick += 13) {
                int wait = table.waitTicks(leg, tick);
                assertTrue(wait >= 0 && wait <= 1200);
                boolean served = false;
                for (var run : table.runs) {
                    var current = run.at(tick);
                    assertEquals(current, run.at(tick + 100L * table.period));
                    if (current.leg() == leg && current.open()) assertEquals(0, wait);
                    var arrival = run.at(tick + wait);
                    if (arrival.leg() == leg && arrival.open()) served = true;
                }
                assertTrue(served);
            }
        }
    }

    @Test
    void everyLegCruisesFasterBetweenOneSecondRamps() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            int departure = leg.start() + MetroTimetable.STOP;
            int cruise = departure + 20;
            int braking = leg.end() - 20;
            double speed = table.state(cruise + 1).position() - table.state(cruise).position();
            // Trips are rounded to whole ticks, including short turnarounds at M1 termini.
            assertEquals(.36, speed, .004);
            assertTrue(2 * speed < MetroTimetable.RIDER_DRIFT && MetroTimetable.RIDER_DRIFT < 3 * speed);
            assertEquals(10 * speed, table.state(cruise).position() - leg.departure(), 1e-8);
            assertEquals(10 * speed, leg.departure() + leg.distance() - table.state(braking).position(), 1e-8);
            assertEquals(leg.next(), table.state(leg.end()).leg().platform().stop());
        }
    }

    @Test
    void carriagesFollowEveryBendWithoutJumpingAtTheCircuitSeam() {
        for (var table : MetroTimetable.LINES) for (int offset : new int[]{-2, 2}) {
            var previous = table.pose(table.state(-1).position() + offset);
            for (int tick = 0; tick < table.period; tick++) {
                var state = table.state(tick);
                var pose = table.pose(state.position() + offset);
                assertEquals(1, Math.hypot(pose.dx(), pose.dz()), 1e-8);
                assertTrue(Math.hypot(pose.x() - previous.x(), pose.z() - previous.z()) <= .36 + 1e-8);
                if (!state.stopped()) assertEquals(0, state.door());
                previous = pose;
            }
        }
    }
}
