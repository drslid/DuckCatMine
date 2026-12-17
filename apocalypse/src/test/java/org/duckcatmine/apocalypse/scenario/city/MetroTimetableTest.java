package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class MetroTimetableTest {
    @Test
    void trainEntranceAndStairSignsAgreeOnDestinationsAndTransfers() {
        var plain = PlainTextComponentSerializer.plainText();
        for (var stop : MetroNetwork.STOPS) {
            var links = new HashSet<String>();
            for (var transfer : MetroNetwork.TRANSFERS) {
                if (transfer.from().equals(stop)) links.add(transfer.to().line());
                if (transfer.to().equals(stop)) links.add(transfer.from().line());
            }
            if (stop.sharedEntry()) links.add(stop.line().equals("M1") ? "M2" : "M1");
            var sign = CityPopulator.stairsTransfer(stop);
            assertEquals(links.isEmpty(), sign.isEmpty(), stop.name());
            assertTrue(sign.length() <= 15);
            var forecast = StreetGuide.forecast(stop, 0);
            var text = plain.serialize(forecast);
            for (String line : links) {
                assertTrue(sign.contains(line), stop.name());
                assertTrue(text.contains(line), stop.name());
                assertTrue(MetroService.transfer(stop).contains(line), stop.name());
            }
            var color = TextColor.color(MetroNetwork.color(stop.line()));
            for (var leg : MetroTimetable.platforms(stop)) {
                if (leg.terminus()) continue;
                var heading = stop.line() + " → " + leg.next().name();
                assertTrue(text.contains(heading), text);
                assertTrue(forecast.children().stream().anyMatch(row -> plain.serialize(row).equals(heading)
                        && color.equals(row.color())));
                var announcement = MetroService.nextStop(leg, 7);
                assertEquals(color, announcement.color());
                assertEquals(heading + " · 7 s" + MetroService.transfer(leg.next()), plain.serialize(announcement));
            }
        }
    }

    @Test
    void bothPlatformsServeEachStationAndRunsHaveRoomForTwoCars() {
        for (var stop : MetroNetwork.STOPS) {
            var platforms = MetroTimetable.platforms(stop);
            assertEquals(2, platforms.size(), stop.name());
            assertEquals(-platforms.getFirst().platform().dx(), platforms.getLast().platform().dx());
            assertEquals(-platforms.getFirst().platform().dz(), platforms.getLast().platform().dz());
            assertEquals(-platforms.getFirst().signSide(), platforms.getLast().signSide());
            var frame = Metro.frame(null, stop);
            for (var leg : platforms) {
                assertEquals(1, Math.abs(leg.signSide()));
                assertEquals(frame.worldX(0, 2 * leg.signSide()), leg.platform().x());
                assertEquals(frame.worldZ(0, 2 * leg.signSide()), leg.platform().z());
            }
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
    void serviceIndexRetainsBothDirectionsAtTheVisibilityLimitAndSkipsDistantCircuits() {
        int reach = MetroTimetable.VIEW;
        for (var table : MetroTimetable.LINES) {
            for (var rail : table.route.tracks()) {
                for (int d : new int[]{-reach, 0, reach}) {
                    assertTrue(MetroTimetable.nearby(rail.x() + d, rail.z()).contains(table));
                    assertTrue(MetroTimetable.nearby(rail.x(), rail.z() + d).contains(table));
                }
            }
        }
        for (var stop : MetroNetwork.STOPS) {
            var tables = MetroTimetable.nearby(stop.x(), stop.z());
            assertTrue(tables.size() < MetroTimetable.LINES.size());
            assertEquals(tables.size(), new HashSet<>(tables).size());
            assertEquals(2, tables.stream().flatMap(t -> t.legs.stream())
                    .filter(leg -> leg.platform().stop().equals(stop)).count(), stop.name());
        }
        assertTrue(MetroTimetable.nearby(-2000, 2000).isEmpty());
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
