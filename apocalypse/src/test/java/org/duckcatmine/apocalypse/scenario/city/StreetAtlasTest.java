package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StreetAtlasTest {
    @Test void incomingPlatesFollowExistingRoadsInBothCities() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(4242, modern);
            var names = new HashSet<String>();
            var faces = new HashSet<Float>();
            for (int x = -600; x <= 600; x += 48) for (int z = -600; z <= 600; z += 48) {
                for (var post : StreetAtlas.nearby(city, x, z, 17)) {
                    assertTrue(StreetDetails.lampSocket(city, post.x(), post.z()));
                    assertTrue(city.roadway(post.east() ? post.x() : x, post.east() ? z : post.z()));
                    assertTrue(StreetAtlas.nearby(city, post.x() + .5, post.z() + .5, 0).contains(post));
                    if (post.east()) assertEquals(post.x() < x ? 90 : -90, post.yaw());
                    else assertEquals(post.z() < z ? 180 : 0, post.yaw());
                    names.add(post.street());
                    faces.add(post.yaw());
                }
            }
            assertTrue(names.containsAll(Set.of("Bd des Halles", "Bd des Archives", "Av. du Campus", "Av. des Verriers")));
            assertTrue(names.size() >= 45);
            assertEquals(4, faces.size());
            assertTrue(StreetAtlas.nearby(city, -777, 0, 36).isEmpty());
        }
    }

    @Test void bearingsReferToTheSurfaceEntranceIncludingVerticalStations() {
        assertEquals(59, StreetAtlas.ENTRIES.size());
        for (var entry : StreetAtlas.ENTRIES) {
            double x = entry.entryX() + .5, z = entry.entryZ() + .5;
            assertSame(entry, StreetAtlas.closest(x, z));
            assertEquals("ici", StreetAtlas.bearing(entry, x, z));
            assertEquals("10 m N", StreetAtlas.bearing(entry, x, z + 10));
            assertEquals("8 m O", StreetAtlas.bearing(entry, x + 8, z));
            assertEquals("14 m SE", StreetAtlas.bearing(entry, x - 10, z - 10));
            var board = StreetAtlas.timetable(entry, 0);
            int directions = entry.sharedEntry() ? 4 : entry.line().equals("M1") && Math.abs(entry.x()) == 480 ? 1 : 2;
            assertEquals(directions, board.size(), entry.name());
            assertFalse(board.stream().anyMatch(row -> row.next().equals(entry.name())));
        }
    }

    @Test void countdownUsesThePlatformClockAndChangesAtDoorClosing() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            if (leg.terminus()) continue;
            var entry = leg.platform().stop();
            long opens = leg.start() + MetroTimetable.SLIDE - table.runs.getFirst().phase();
            for (int age : new int[]{-21, -1, 0, 199, 200}) {
                int seconds = StreetAtlas.timetable(entry, opens + age).stream()
                        .filter(r -> r.line().equals(entry.line()) && r.next().equals(leg.next().name()))
                        .findFirst().orElseThrow().seconds();
                if (age == 200) assertTrue(seconds > 0);
                else assertEquals(Math.max(0, Math.ceilDiv(-age, 20)), seconds);
            }
        }
    }
}
