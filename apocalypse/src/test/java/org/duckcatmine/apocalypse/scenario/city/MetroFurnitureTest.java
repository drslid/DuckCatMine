package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetroFurnitureTest {
    @Test void onlyOriginalRareLotNoticesNeedThePriceOnBothLines() {
        for (var stop : MetroNetwork.STOPS) {
            var old = new ArrayList<Component>(List.of(Component.text(stop.line() + " • SECOURS"),
                    Component.text("BUTIN RARE"), Component.text("Clic droit"), Component.text("↓ Retirer ↓")));
            assertTrue(MetroFurniture.legacyLabel(stop, old));
            var label = MetroFurniture.label(stop, MetroMarket.RARE);
            assertArrayEquals(new String[]{stop.line() + " • SECOURS", "BUTIN RARE", "Clic droit", "8 $ / lot"}, label);
            old.set(3, Component.text(label[3]));
            assertFalse(MetroFurniture.legacyLabel(stop, old));
            old.set(3, Component.text("↓ Retirer ↓"));
            old.set(1, Component.text("BUTIN RARE", NamedTextColor.GOLD));
            assertFalse(MetroFurniture.legacyLabel(stop, old));
            old.set(1, Component.text("Dépôt privé"));
            assertFalse(MetroFurniture.legacyLabel(stop, old));
        }
    }

    @Test void nineSeatsPerStationFaceClearAislesOutsideBothTracks() {
        var seats = new HashSet<MetroNetwork.Point>();
        for (var stop : MetroNetwork.STOPS) {
            var frame = Metro.frame(null, stop);
            for (var bench : MetroFurniture.BENCHES) {
                for (int u = bench.centre() - 2; u <= bench.centre() + 2; u++) {
                    int x = frame.worldX(u, bench.v()), z = frame.worldZ(u, bench.v());
                    boolean seat = MetroFurniture.seatAt(stop, x, z);
                    assertEquals(Math.abs(u - bench.centre()) < 2, seat, "armrests must not be seats");
                    if (seat) assertTrue(seats.add(new MetroNetwork.Point(x, z)));
                    for (int row = 1; row <= bench.depth(); row++)
                        assertNull(MetroNetwork.track(frame.worldX(u, bench.row(row)), frame.worldZ(u, bench.row(row))));
                }
            }
        }
        assertEquals(9 * MetroNetwork.STOPS.size(), seats.size());
    }

    @Test void gareDuSudReplacesTheEnclosedTicketOfficeWithThreeAccessibleSeats() {
        var stop = MetroNetwork.M2.stream().filter(s -> s.name().equals("Gare du Sud")).findFirst().orElseThrow();
        for (int x = 44; x <= 46; x++) {
            var bench = MetroFurniture.benchAt(stop, x, 257);
            assertNotNull(bench);
            assertEquals(3, bench.depth());
            for (int z = 258; z <= 260; z++) assertFalse(MetroFurniture.seatAt(stop, x, z));
        }
    }

    @Test void rareOutletsPreserveM1LocationsAndRotateWithM2() {
        var city = CityLayout.of(482131L);
        var outlets = new HashSet<MetroNetwork.Point>();
        for (var stop : MetroNetwork.STOPS) {
            int x = stop.x() + (stop.vertical() ? 6 : 10);
            int z = stop.z() + (stop.vertical() ? 10 : -6);
            assertTrue(outlets.add(new MetroNetwork.Point(x, z)));
            assertTrue(Metro.cache(x, z));
            assertEquals(MetroMarket.RARE, MetroFurniture.marketAt(x, z));
            assertFalse(Metro.cache(x, z + 1));
            assertEquals(PlaceType.SUBLEVEL, city.placeAt(x, Metro.FLOOR + 1, z));
            assertFalse(MetroFurniture.seatAt(stop, x, z));
        }
        assertEquals(MetroNetwork.STOPS.size(), outlets.size());
    }

    @Test void allThreeKiosksFaceTheStreetLandingAndNeverReplaceRareLootOrSewerAccess() {
        var city = CityLayout.of(482131L,true,true,4);
        var outlets = new HashSet<MetroFurniture.Outlet>();
        var products = List.of(MetroMarket.WATER, MetroMarket.FOOD, MetroMarket.AID);
        for (var stop : MetroNetwork.ALL_STOPS) {
            for (int i = 0; i < products.size(); i++) {
                var market = products.get(i);
                int x = stop.x() + (stop.vertical() ? -5 - i : 14);
                int z = stop.z() + (stop.vertical() ? 14 : 5 + i);
                assertTrue(outlets.add(new MetroFurniture.Outlet(market, x, z)));
                assertEquals(market, MetroFurniture.marketAt(x, z));
                assertFalse(Metro.cache(x, z));
                assertFalse(MetroFurniture.seatAt(stop, x, z));
                assertFalse(SewerTransfers.footprint(x, z));
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                    assertNull(MetroNetwork.track(x + dx, z + dz), "train clearance on bends");
                assertEquals(PlaceType.SUBLEVEL, city.placeAt(x, Metro.FLOOR + 1, z));
                assertNull(MetroFurniture.marketAt(x - (stop.vertical() ? 0 : 1), z - (stop.vertical() ? 1 : 0)));
                var text = MetroFurniture.label(stop, market);
                assertEquals(market.title().toUpperCase(java.util.Locale.ROOT), text[1]);
                assertEquals(market.priceLabel(), text[3]);
            }
        }
        assertEquals(3 * MetroNetwork.ALL_STOPS.size(), outlets.size());
        assertEquals(3 * MetroNetwork.ALL_STOPS.size(), MetroFurniture.supplies().size());
        assertEquals(outlets, new HashSet<>(MetroFurniture.supplies()));
    }
}
