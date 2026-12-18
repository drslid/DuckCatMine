package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import java.util.HashSet;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Point;
import org.junit.jupiter.api.Test;

class SewerGridTest {
    private static final int Y = CityLayout.SUBLEVEL_Y;

    @Test void uninterruptedRoutesFromOldGalleriesToEveryCoverLockerAndMetroStair() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(4242, modern);
            var grid = city.sewers();
            var reached = new HashSet<Point>();
            var queue = new ArrayDeque<Point>();
            queue.add(new Point(-144, 0)); // Existing service gallery, beside the residential stair.
            while (!queue.isEmpty()) {
                var p = queue.removeFirst();
                if (!reached.add(p)) continue;
                for (int d : new int[]{-1, 1}) {
                    if (city.inSewer(p.x() + d, Y + 1, p.z())) queue.add(new Point(p.x() + d, p.z()));
                    if (city.inSewer(p.x(), Y + 1, p.z() + d)) queue.add(new Point(p.x(), p.z() + d));
                }
            }
            assertTrue(grid.shafts().size() > 250);
            assertFalse(grid.bypasses().isEmpty());
            for (var run : grid.bypasses()) {
                assertTrue(reached.contains(new Point(run.wx(0, 7), run.wz(0, 7))));
                assertFalse(city.inSewer(run.wx(0, 4), Y + 1, run.wz(0, 4)));
            }
            assertEquals(grid.shafts().size(), new HashSet<>(city.sewerEntries()).size());
            for (var entry : city.sewerEntries()) {
                assertTrue(reached.contains(new Point(entry.x(), entry.z())));
                assertFalse(city.inSewer(entry.x(), Terrain.CITY_Y + 1, entry.z()));
                assertFalse(city.roadway(entry.x(), entry.z()));
            }
            for (var run : grid.runs()) {
                assertTrue(reached.contains(new Point(run.x(), run.z())));
                for (int a = run.start(); a <= run.end(); a++) {
                    if (!run.wet(a)) continue;
                    for (int side = -2; side <= -1; side++) {
                        int x = run.wx(a, side), z = run.wz(a, side);
                        assertTrue(reached.contains(new Point(x, z)));
                        assertTrue(IndoorSpawns.inTunnel(city, x, Y, z));
                        assertTrue(grid.water(x, z));
                    }
                    assertFalse(run.exit(a));
                    assertFalse(run.crossing() && Math.abs(a) <= 4);
                }
            }
            assertFalse(grid.lockers().isEmpty());
            assertEquals(182, grid.hubs().size());
            var chunks = new HashSet<Point>();
            for (var hub : grid.hubs()) {
                var locker = hub.cache();
                assertTrue(chunks.add(new Point(locker.x() >> 4, locker.z() >> 4)));
                assertEquals(8, hub.x() & 15);
                assertEquals(8, hub.z() & 15);
                assertEquals(hub.x() + 2, locker.x());
                assertEquals(hub.z() + 2, locker.z());
                assertEquals(Y + 1, locker.y());
                assertTrue(reached.contains(new Point(locker.x(), locker.z() - 1)));
                assertFalse(grid.water(locker.x(), locker.z() - 1));
                assertEquals(hub.style() == 0, grid.lockers().contains(locker));
                assertEquals(hub.style() == 0 ? PlaceType.SUBLEVEL : null,
                        city.placeAt(locker.x(), locker.y(), locker.z()));
            }
            for (var link : SewerTransfers.LINKS) {
                for (int z = link.z(); z <= SewerGrid.junction(link); z++) {
                    assertTrue(reached.contains(new Point(link.x(), z)));
                    assertTrue(IndoorSpawns.inTunnel(city, link.x(), Y + 1, z));
                    assertFalse(grid.water(link.x(), z));
                }
                for (int z = link.bottom(); z < link.z(); z++)
                    assertTrue(IndoorSpawns.inTunnel(city, link.x(), link.floor(z) + 1, z));
            }
        }
    }

    @Test void encountersStayOnDryBanksAndClearOfLaddersAndMetroConnections() {
        for (long seed : new long[]{4242, -15}) {
            var city = CityLayout.of(seed, true);
            var grid = city.sewers();
            var rooms = grid.sites().stream().filter(site -> site.kind().equals("sewer")).toList();
            assertTrue(rooms.size() > 90);
            for (var room : rooms) {
                assertTrue(room.key().startsWith("sewer_"));
                for (int x = room.minX(); x <= room.maxX(); x++) for (int z = room.minZ(); z <= room.maxZ(); z++) {
                    assertEquals(room, city.interiorAt(x, Y + 1, z));
                    assertTrue(city.inSewer(x, Y + 1, z));
                    assertFalse(grid.water(x, z));
                    assertFalse(SewerTransfers.footprint(x, z));
                }
                for (var s : grid.shafts()) assertFalse(room.contains(s.axisX(), s.axisZ()));
            }
        }
    }

    @Test void dryBridgesBreakUpTheChannelsAndLeaveRoomForCrossings() {
        var grid = CityLayout.fresh(-131).sewers();
        assertEquals(grid.entries(), CityLayout.fresh(-131).sewers().entries());
        assertNotEquals(grid.entries(), CityLayout.fresh(131).sewers().entries());
        for (var run : grid.runs()) {
            assertFalse(run.wet(run.start()));
            assertFalse(run.wet(run.end()));
            for (int i = run.start(); i <= run.end(); i++) {
                for (int side = -3; side <= 2; side++)
                    assertEquals(run.wet(i) && (side == -2 || side == -1),
                            grid.water(run.wx(i, side), run.wz(i, side)));
            }
        }
    }

    @Test void eachWetTileIsVisitedOnceEvenAtNegativeChunkSeams() {
        for (boolean modern : new boolean[]{false, true}) {
            var grid = CityLayout.of(-74, modern).sewers();
            var visited = new HashSet<Point>();
            for (var section : grid.sections()) for (var r : grid.channels(section.x(), section.z())) {
                int start = r.chunkStart(section.x(), section.z());
                for (int a = start; a < start + 16; a++) if (r.wet(a)) {
                    int x = r.wx(a, -2), z = r.wz(a, -2);
                    assertEquals(section, new SewerGrid.Section(x >> 4, z >> 4));
                    assertTrue(visited.add(new Point(x, z)));
                }
            }
            for (var r : grid.runs()) for (int a = r.start(); a <= r.end(); a++)
                assertEquals(r.wet(a), visited.remove(new Point(r.wx(a, -2), r.wz(a, -2))));
            assertTrue(visited.isEmpty());
        }
    }
}
