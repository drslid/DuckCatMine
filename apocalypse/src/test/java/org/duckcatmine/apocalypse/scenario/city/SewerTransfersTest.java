package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class SewerTransfersTest {
    @Test void stairsReachAllLinesAwayFromRunningRailsAndStreetFlights() {
        var connected = new HashSet<String>();
        for (var link : SewerTransfers.LINKS) {
            var stop = link.stop();
            assertTrue(connected.add(stop.name()));
            assertFalse(stop.vertical());
            assertEquals(stop.z() + 22, link.z());
            assertEquals(stop.x() + 9, link.x());
            int y = Metro.FLOOR, rises = 0;
            for (int z = link.bottom(); z <= link.z(); z++) {
                int next = link.floor(z);
                assertEquals(y + (link.tread(z) ? 1 : 0), next);
                if (link.tread(z)) rises++;
                y = next;
                for (int x = link.x() - 2; x <= link.x() + 2; x++) {
                    assertTrue(SewerTransfers.footprint(x, z));
                    assertFalse(Metro.entrance(x, z));
                    assertNull(MetroNetwork.track(x, z));
                    assertNull(Metro.recess(x, z));
                    assertFalse(SewerTransfers.contains(x, y - 1, z));
                    assertEquals(link.tread(z) && Math.abs(x - link.x()) <= 1, SewerTransfers.contains(x, y, z));
                    assertEquals(Math.abs(x - link.x()) <= 1, SewerTransfers.contains(x, y + 1, z));
                    assertFalse(SewerTransfers.contains(x, y + 4, z));
                }
            }
            assertEquals(CityLayout.SUBLEVEL_Y, y);
            assertEquals(CityLayout.SUBLEVEL_Y - Metro.FLOOR, rises);
        }
        assertTrue(connected.containsAll(Set.of("Les Docks", "Briqueterie", "Fonderie", "Terminus Est", "Atelier",
                "Archives", "Marché Sud", "Gare du Sud", "Verrerie")));
        assertEquals(Set.of("M1", "M2", "M3", "M4", "M5"), SewerTransfers.LINKS.stream()
                .map(link -> link.stop().line()).collect(java.util.stream.Collectors.toSet()));
    }

    @Test void signsAtBothLandingsFaceArrivingPedestrians() {
        var signs = SewerTransfers.signs();
        assertEquals(SewerTransfers.LINKS.size() * 2, signs.size());
        for (var link : SewerTransfers.LINKS) {
            assertTrue(signs.stream().anyMatch(s -> s.x() == link.x() && s.z() == link.bottom()
                    && s.y() == Metro.FLOOR + 3 && s.face() == BlockFace.NORTH && s.lines()[0].contains("ÉGOUTS")));
            assertTrue(signs.stream().anyMatch(s -> s.x() == link.x() && s.z() == link.z()
                    && s.y() == CityLayout.SUBLEVEL_Y + 3 && s.face() == BlockFace.SOUTH
                    && s.lines()[1].equals(link.stop().line()) && s.lines()[2].equals(link.stop().name())));
        }
    }
}
