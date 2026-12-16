package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetroFurnitureTest {
    @Test void sixSeatsPerStationFaceClearAislesOutsideBothTracks() {
        var seats = new HashSet<MetroNetwork.Point>();
        for (var stop : MetroNetwork.STOPS) {
            var frame = Metro.frame(null, stop);
            for (var bench : MetroFurniture.BENCHES) {
                for (int u = bench.centre() - 2; u <= bench.centre() + 2; u++) {
                    int x = frame.worldX(u, bench.v()), z = frame.worldZ(u, bench.v());
                    boolean seat = MetroFurniture.seatAt(stop, x, z);
                    assertEquals(Math.abs(u - bench.centre()) < 2, seat, "armrests must not be seats");
                    if (seat) assertTrue(seats.add(new MetroNetwork.Point(x, z)));
                    assertNull(MetroNetwork.track(frame.worldX(u, bench.aisle()), frame.worldZ(u, bench.aisle())));
                }
            }
        }
        assertEquals(90, seats.size());
    }

    @Test void rareOutletsPreserveM1LocationsAndRotateWithM2() {
        var city = CityLayout.of(482131L);
        var outlets = new HashSet<MetroNetwork.Point>();
        for (var stop : MetroNetwork.STOPS) {
            int x = stop.x() + (stop.vertical() ? 6 : 10);
            int z = stop.z() + (stop.vertical() ? 10 : -6);
            assertTrue(outlets.add(new MetroNetwork.Point(x, z)));
            assertTrue(Metro.cache(x, z));
            assertFalse(Metro.cache(x, z + 1));
            assertEquals(PlaceType.SUBLEVEL, city.placeAt(x, Metro.FLOOR + 1, z));
            assertFalse(MetroFurniture.seatAt(stop, x, z));
        }
        assertEquals(15, outlets.size());
    }
}
