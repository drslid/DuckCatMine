package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Point;
import org.junit.jupiter.api.Test;

class ResaleSitesTest {
    @Test void bothStreetPlansHaveOneCounterPerBankAndPerStationInStableOrder() {
        for (boolean modern : new boolean[]{false, true}) {
            var city = CityLayout.of(4242, modern);
            var sites = ResaleSites.forCity(city);
            assertEquals(sites, ResaleSites.forCity(city));
            long banks = city.venues().values().stream().filter(place -> place == PlaceType.BANK).count();
            assertTrue(banks > 0);
            assertEquals(banks, sites.stream().filter(s -> !s.metro()).count());
            assertEquals(MetroNetwork.STOPS.size(), sites.stream().filter(ResaleSites.Site::metro).count());
            assertEquals(StreetAtlas.ENTRIES.size(), sites.stream().filter(ResaleSites.Site::metro)
                    .map(s -> new Point(s.entryX(), s.entryZ())).distinct().count());
            var keys = new HashSet<Pos>();
            for (var site : sites) assertTrue(keys.add(new Pos(site.x(), site.y(), site.z())));
        }
    }

    @Test void tellerFacesTheLobbyAndKeepsTheStockFreeInEveryRotation() {
        for (var front : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            var plot = new CityLayout.Placement(CityLayout.Kind.SHOP, -17, -34, 13, 16, front, 77, 64);
            var site = ResaleSites.bank(plot);
            var frame = new Frame(null, plot.minX(), plot.minZ(), plot.width(), plot.depth(), front);
            assertEquals(front, site.facing());
            assertEquals(frame.worldX(6, 0), site.entryX());
            assertEquals(frame.worldZ(6, 0), site.entryZ());
            assertEquals(frame.worldX(1, 3), site.x() + front.getModX());
            assertEquals(frame.worldZ(1, 3), site.z() + front.getModZ());
            var point = site.at(null);
            assertEquals(site.x() + .5 + .5 * front.getModX(), point.getX());
            assertEquals(site.z() + .5 + .5 * front.getModZ(), point.getZ());
            for (var stock : PublicBuildings.stock(PlaceType.BANK, 13, 16)) {
                assertNotEquals(new Point(site.x(), site.z()),
                        new Point(frame.worldX(stock.u(), stock.v()), frame.worldZ(stock.u(), stock.v())));
            }
        }
    }

    @Test void stationCountersAndStandingRoomAvoidTracksSeatsOutletsAndTheTransfer() {
        for (var stop : MetroNetwork.STOPS) {
            var site = ResaleSites.station(stop);
            assertEquals(stop.entryX(), site.entryX());
            assertEquals(stop.entryZ(), site.entryZ());
            assertEquals(stop.vertical() ? BlockFace.WEST : BlockFace.SOUTH, site.facing());
            for (int d = 0; d <= 2; d++) {
                int x = site.x() + d * site.facing().getModX(), z = site.z() + d * site.facing().getModZ();
                assertNull(MetroNetwork.track(x, z));
                assertFalse(MetroFurniture.seatAt(stop, x, z));
                assertNull(MetroFurniture.marketAt(x, z));
                assertFalse(x >= 1 && x <= 5 && z >= Metro.Z + 8 && z <= Metro.TRANSFER_Z - 8);
            }
        }
    }

    @Test void missingChunksDamagedSupportsAndObstructedApproachesDisableTheCounter() {
        var site = ResaleSites.station(MetroNetwork.M1.getFirst());
        var blocks = new HashMap<Pos, Material>();
        int x = site.x(), y = site.y(), z = site.z();
        blocks.put(new Pos(x, y, z), Material.WHITE_CONCRETE);
        blocks.put(new Pos(x, y + 1, z), Material.WHITE_CONCRETE);
        blocks.put(new Pos(x, y + 2, z), Material.ORANGE_CONCRETE);
        for (int d = 1; d <= 2; d++) {
            blocks.put(new Pos(x, y - 1, z + d), Material.POLISHED_ANDESITE);
            for (int h = 0; h <= (d == 1 ? 2 : 1); h++) blocks.put(new Pos(x, y + h, z + d), Material.AIR);
        }
        ResaleSites.Blocks read = (bx, by, bz) -> blocks.get(new Pos(bx, by, bz));
        assertTrue(site.intact(read));
        for (var key : List.copyOf(blocks.keySet())) {
            var saved = blocks.remove(key);
            assertFalse(site.intact(read), key::toString);
            blocks.put(key, Material.CHEST);
            assertFalse(site.intact(read), key::toString);
            blocks.put(key, saved);
        }
    }
}
