package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MetroNetworkTest {
    @Test void negativeChunkAtTheCityEdgeDoesNotWrapIntoAnEntrance() {
        for (int c : new int[]{Integer.MIN_VALUE, -603, -600, -593, 593, 600, 603, Integer.MAX_VALUE}) {
            assertFalse(Metro.entrance(c, -600));
            assertFalse(Metro.entrance(-600, c));
        }
    }

    @Test void allSurfaceBlocksHaveAnEntranceWithinTwoHundredBlocks() {
        var entries = StreetAtlas.ENTRIES;
        assertEquals(59, entries.size());
        for (int x = -CityLayout.CITY_EDGE; x <= CityLayout.CITY_EDGE; x++) {
            for (int z = -CityLayout.CITY_EDGE; z <= CityLayout.CITY_EDGE; z++) {
                int i = 0;
                for (; i < entries.size(); i++) {
                    var s = entries.get(i);
                    int dx = x - s.entryX(), dz = z - s.entryZ();
                    if (dx * dx + dz * dz <= 200 * 200) break;
                }
                if (i == entries.size()) fail("Zone non desservie " + x + ", " + z);
            }
        }
    }

    @Test void orderedStopsMatchBothDirectionsOfEachLoopAndHaveUniqueTracks() {
        var rails = new HashSet<MetroNetwork.Point>();
        for (var route : MetroNetwork.ROUTES) {
            for (int i = 0; i < route.tracks().size(); i++) {
                var t = route.at(i);
                assertEquals(route.line(), t.line());
                assertTrue(rails.add(new MetroNetwork.Point(t.x(), t.z())));
                assertSame(t, MetroNetwork.track(t.x(), t.z()));
                assertEquals(t.x() + t.dx(), route.at(i + 1).x());
                assertEquals(t.z() + t.dz(), route.at(i + 1).z());
            }
        }
        var bands = new HashSet<org.bukkit.Material>();
        for (var stops : List.of(MetroNetwork.M1, MetroNetwork.M2, MetroNetwork.M3, MetroNetwork.M4, MetroNetwork.M5)) {
            var line = stops.getFirst().line();
            assertTrue(bands.add(MetroNetwork.concrete(line)));
            assertTrue(MetroNetwork.isStripe(MetroNetwork.concrete(line)));
            if (line.equals("M1")) continue;
            var routes = MetroNetwork.ROUTES.stream().filter(r -> r.line().equals(line)).toList();
            assertEquals(2, routes.size());
            for (var route : routes) {
                var calls = route.tracks().stream().map(MetroNetwork.Track::stop).filter(java.util.Objects::nonNull).toList();
                assertEquals(stops.size(), calls.size());
                int start = stops.indexOf(calls.getFirst());
                for (int i = 0; i < calls.size(); i++)
                    assertEquals(stops.get(Math.floorMod(start + i * route.direction(), stops.size())), calls.get(i));
            }
        }
    }

    @Test void directPassagesConnectAllLinesAndStayShelteredBelowTheRails() {
        var reached = new HashSet<>(Set.of("M1", "M2")); // shared entrance at République
        assertEquals(12, MetroNetwork.TRANSFERS.size());
        for (var transfer : MetroNetwork.TRANSFERS) {
            var path = new MetroTransfers.Passage(transfer.from(), transfer.to());
            assertNotEquals(path.from().line(), path.to().line());
            assertTrue(MetroTransfers.connections(path.from()).contains(path.to().line()));
            assertTrue(MetroTransfers.connections(path.to()).contains(path.from().line()));
            for (int step = path.start(); step <= path.end(); step++) for (int side = -1; side <= 1; side++) {
                int x = path.x(step, side), z = path.z(step, side);
                assertTrue(Metro.eclipseShelter(x, Metro.UNDERPASS + 1, z));
                assertFalse(Metro.inTunnel(x, Metro.UNDERPASS, z));
            }
        }
        for (int pass = 0; pass < 3; pass++) for (var link : MetroNetwork.TRANSFERS) {
            if (reached.contains(link.from().line())) reached.add(link.to().line());
            if (reached.contains(link.to().line())) reached.add(link.from().line());
        }
        assertEquals(Set.of("M1", "M2", "M3", "M4", "M5"), reached);
    }
}
