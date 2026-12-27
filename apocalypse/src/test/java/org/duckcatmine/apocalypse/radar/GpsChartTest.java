package org.duckcatmine.apocalypse.radar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.economy.FixtureService.Shop;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.duckcatmine.apocalypse.radar.Gps.Icon;
import org.duckcatmine.apocalypse.radar.Gps.Pin;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.SublevelEntry;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.junit.jupiter.api.Test;

class GpsChartTest {
    @Test void districtShopCommandsSelectTheMatchingMapIcon() {
        Map.of("chasse", "hunting", "bibliothèque", "library", "serre", "greenhouse",
                "usine", "factory", "pillards", "raider_camp", "bunker", "bunker").forEach((alias, kind) -> {
            String command = RadarService.action(alias);
            assertTrue(RadarService.COMMANDS.contains(command));
            assertEquals(Icon.valueOf(command.toUpperCase(java.util.Locale.ROOT)), Icon.landmark(kind));
        });
    }

    @Test void clothingShopsUseTheirOwnGpsButtonAndMarker() {
        assertTrue(RadarService.COMMANDS.contains("habits"));
        for (var name : List.of("habits", "VÊTEMENTS", "vetements", "friperie"))
            assertEquals("habits", RadarService.action(name));
        var shop = new Pin(Icon.HABITS, "Fil de Nuit", -8, 6);
        assertSame(shop, Gps.nearest(List.of(new Pin(Icon.MARCHE, "Vivres", 0, 1),
                new Pin(Icon.HABITS, "La Friperie", 0, 14), shop), Icon.HABITS));
    }

    @Test void resaleGuidesToStreetEntrancesThenToTheCabinetOnThePlatform() {
        assertTrue(RadarService.COMMANDS.contains("revente"));
        for (String action : List.of("vente", "VENDRE", "receleur"))
            assertEquals("revente", RadarService.action(action));
        var site = new org.duckcatmine.apocalypse.scenario.city.ResaleSites.Site(2, 45, -128,
                org.bukkit.block.BlockFace.SOUTH, true, "M1", -10, -116);
        var street = Gps.resalePin(site, new Location(null, -10.5, 65, -115.5));
        var platform = Gps.resalePin(site, new Location(null, 2.5, 45, -125));
        assertEquals(Icon.REVENTE, street.icon());
        assertEquals(1, street.metres());
        assertEquals(2, platform.metres());
        assertTrue(platform.name().contains("Receleur"));
    }

    @Test void sewerGuidanceSkipsUnavailableShaftsWithoutLookingBeyondTheNearestUsableOne() {
        assertTrue(RadarService.COMMANDS.contains("egout"));
        for (String alias : List.of("egout", "Égout", "égouts", "EGOUTS"))
            assertEquals("egout", RadarService.action(alias));
        assertEquals("metro", RadarService.action("METRO"));
        var here = new Location(null, -16.5, 65, -32.5);
        var absent = new SublevelEntry("sewer", -17, -33);
        var far = new SublevelEntry("sewer", -55, -34);
        var near = new SublevelEntry("sewer", -20, -29);
        var entries = List.of(far, absent, near, new SublevelEntry("sewer", 31, 52));
        assertNull(Gps.sewerPin(here, entries, e -> false));
        var checked = new ArrayList<SublevelEntry>();
        Pin pin = Gps.sewerPin(here, entries, e -> {
            checked.add(e);
            return e != absent;
        });
        assertEquals(List.of(far, absent, near), checked);
        assertEquals(Icon.EGOUT, pin.icon());
        assertEquals(5, pin.metres());
        assertEquals(-3, pin.dx());
        assertEquals(4, pin.dz());
        assertEquals(pin, Gps.sewerPin(here.clone().subtract(0, 9, 0), entries, e -> e == near));
    }

    @Test void undergroundWaterAccessAndLineMarkersStayDistinctFromFloorsAndRails() {
        assertEquals(GpsTerrain.EXIT, GpsTerrain.undergroundMarker(Material.YELLOW_TERRACOTTA));
        assertEquals(GpsTerrain.LADDER, GpsTerrain.undergroundMarker(Material.LADDER));
        assertEquals(GpsTerrain.M1, GpsTerrain.undergroundMarker(Material.ORANGE_CONCRETE));
        assertEquals(GpsTerrain.M2, GpsTerrain.undergroundMarker(Material.CYAN_CONCRETE));
        assertEquals(GpsTerrain.M3, GpsTerrain.undergroundMarker(Material.LIME_CONCRETE));
        assertEquals(GpsTerrain.M4, GpsTerrain.undergroundMarker(Material.PURPLE_CONCRETE));
        assertEquals(GpsTerrain.M5, GpsTerrain.undergroundMarker(Material.PINK_CONCRETE));
        assertEquals(GpsTerrain.WATER, GpsTerrain.undergroundMarker(Material.WATER));
        assertEquals(GpsTerrain.GRATE, GpsTerrain.undergroundMarker(Material.WAXED_WEATHERED_COPPER_GRATE));
        assertEquals(GpsTerrain.RAIL, GpsTerrain.undergroundMarker(Material.RAIL));
        assertEquals(0, GpsTerrain.undergroundMarker(Material.AIR));
        assertEquals(12, java.util.stream.IntStream.of(GpsTerrain.LADDER, GpsTerrain.EXIT, GpsTerrain.WATER, GpsTerrain.GRATE,
                GpsTerrain.M1, GpsTerrain.M2, GpsTerrain.M3, GpsTerrain.M4, GpsTerrain.M5,
                GpsTerrain.RAIL, GpsTerrain.WALL, GpsTerrain.FLOOR).distinct().count());
    }

    @Test void aSingleBlockBandIsVisibleBetweenSamplesOnTheDialAndTheWideMap() {
        for (int size : new int[]{57, 128}) for (int mark : new int[]{GpsTerrain.WATER, GpsTerrain.LADDER,
                GpsTerrain.EXIT, GpsTerrain.M1, GpsTerrain.M2, GpsTerrain.M3, GpsTerrain.M4, GpsTerrain.M5}) {
            var chart = new GpsChart(size, 2, 180);
            chart.draw(new Gps(null, List.of()), .25, .25, (x, z) -> x == -9 ? mark
                    : z == 8 ? GpsTerrain.UNKNOWN : z == 10 ? GpsTerrain.WALL : GpsTerrain.FLOOR);
            int mid = size / 2;
            assertEquals(mark, chart.pixels[mid][mid - 4]);
            assertEquals(GpsTerrain.UNKNOWN, chart.pixels[mid + 4][mid - 4]);
            assertEquals(GpsTerrain.WALL, chart.pixels[mid + 5][mid - 4]);
        }
    }

    @Test void metroSharesTheStreetEntranceButGuidesToEachPlatformBelowGround() {
        var street = new ArrayList<Pin>();
        Gps.metroPins(street, -9.5, -115.5, false, true, null);
        assertEquals(59, street.size());
        assertEquals(new Pin(Icon.METRO, "M1 / M2 · République", 0, 0, GpsTerrain.M1), Gps.nearest(street, Icon.METRO));
        var platforms = new ArrayList<Pin>();
        Gps.metroPins(platforms, .5, -95.5, true, true, null);
        assertEquals(60, platforms.size());
        assertEquals(new Pin(Icon.METRO, "M2 · République", 0, 0, GpsTerrain.M2), Gps.nearest(platforms, Icon.METRO));
        assertTrue(platforms.contains(new Pin(Icon.METRO, "M1 · République", 0, -24, GpsTerrain.M1)));
        for (var station : MetroNetwork.STOPS) {
            int color = MetroNetwork.color(station.line());
            assertTrue(platforms.contains(new Pin(Icon.METRO, station.line() + " · " + station.name(),
                    station.x(), station.z() + 96, color)));
            if (!station.sharedEntry()) assertTrue(street.contains(new Pin(Icon.METRO, station.accessLabel(),
                    station.entryX() + 10, station.entryZ() + 116, color)));
        }
    }

    @Test void guidingByLineKeepsItsOwnPlatformsAndTheSharedEntranceEvenOutOfSight() {
        assertEquals(List.of("M1", "M2", "M3", "M4", "M5"), RadarService.METRO_LINES);
        for (String line : RadarService.METRO_LINES) for (boolean underground : List.of(false, true)) {
            var pins = new ArrayList<Pin>();
            Gps.metroPins(pins, -9.5, -115.5, underground, true, line);
            assertEquals(MetroNetwork.STOPS.stream().filter(s -> s.line().equals(line)).count(), pins.size());
            assertTrue(pins.stream().allMatch(pin -> pin.color() == MetroNetwork.color(line)));
            if (!underground && (line.equals("M1") || line.equals("M2")))
                assertEquals(0, Gps.nearest(pins, Icon.METRO).metres());
        }
        var visible = new ArrayList<Pin>();
        Gps.metroPins(visible, -9.5, -115.5, false, false, "M5");
        assertTrue(visible.stream().allMatch(pin -> Math.max(Math.abs(pin.dx()), Math.abs(pin.dz())) <= 133));
        assertEquals("M1 / M2 · République", Gps.nearest(visible, Icon.METRO).name());
    }

    @Test void shortcutsRemainContinuousAcrossDifferentSurfacesWithoutTurningPotholesIntoPaths() {
        for (Material surface : List.of(Material.GRAVEL, Material.DIRT_PATH, Material.COARSE_DIRT,
                Material.MUD_BRICKS, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE, Material.POLISHED_ANDESITE)) {
            assertEquals(GpsTerrain.FOOTPATH, GpsTerrain.paving(surface, true));
            assertNotEquals(GpsTerrain.FOOTPATH, GpsTerrain.paving(surface, false));
        }
        assertEquals(GpsTerrain.STREET, GpsTerrain.paving(Material.GRAVEL, false));
        assertEquals(GpsTerrain.CURB, GpsTerrain.paving(Material.POLISHED_ANDESITE, false));
        for (Material ground : List.of(Material.GRASS_BLOCK, Material.MOSS_BLOCK, Material.ROOTED_DIRT))
            assertEquals(GpsTerrain.GREEN, GpsTerrain.paving(ground, false));
        for (Material marking : List.of(Material.WHITE_CONCRETE, Material.YELLOW_CONCRETE)) {
            int painted = GpsTerrain.paving(marking, false);
            assertNotEquals(GpsTerrain.STREET, painted);
            assertEquals(painted, GpsTerrain.paving(marking, true));
        }
    }

    @Test void worldToScreenAndTerrainAgreeAtNegativeCoordinatesAndAtEachHeading() {
        for (int yaw : new int[]{0, 90, 180, -90, 45, -135}) {
            GpsChart chart = new GpsChart(57, 2, yaw);
            chart.draw(new Gps(null, List.of()), -100.5, -33.5, (x, z) -> x * 1000 + z);
            for (int v = 13; v <= 43; v++) for (int u = 13; u <= 43; u++) {
                int value = chart.pixels[v][u];
                int x = Math.round(value / 1000f), z = value - x * 1000;
                assertEquals(u, chart.column(x + 101, z + 34));
                assertEquals(v, chart.row(x + 101, z + 34));
            }
        }
        GpsChart west = new GpsChart(57, 2, 90);
        assertEquals(18, west.row(-20, 0));
        assertEquals(38, west.column(0, -20));
    }

    @Test void handheldKeepsNorthAtTheTopAndScalesPositionsAndSymbolsTogether() {
        for (double units : List.of(.5, 1., 2.)) {
            var chart = new GpsChart(128, units, 180);
            Pin seen = new Pin(Icon.INFECTE, "runner", -18, -20);
            Pin hospital = new Pin(Icon.SOINS, "Hôpital", 16, 0);
            chart.draw(new Gps(null, List.of(), List.of(seen, hospital), hospital, 90), 0, 0, (x, z) -> 0x112211);
            assertEquals(Icon.INFECTE.color, chart.pixels[64 - (int) (20 / units)][64 - (int) (18 / units)]);
            assertEquals(Icon.SOINS.color, chart.pixels[64][64 + (int) (16 / units)]);
            assertEquals(0x112211, chart.pixels[30][53]);
        }
    }

    @Test void eachDisplayPaintsNineBrightPixelsAboveLandmarksWithAContrastingEdge() {
        for (int size : new int[]{57, 128}) {
            int mid = size / 2;
            var chart = new GpsChart(size, 2, 180);
            var station = new Pin(Icon.METRO, "Station", 0, -18);
            var gps = new Gps(null, List.of(), List.of(station, new Pin(Icon.INFECTE, "walker", 0, -18)), station, 180);
            chart.draw(gps, 0, 0, (x, z) -> 0xEEEEEE);
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++)
                assertEquals(Icon.INFECTE.color, chart.pixels[mid - 9 + dy][mid + dx]);
            assertEquals(0x09161E, chart.pixels[mid - 9][mid - 2]);
            assertEquals(0x09161E, chart.pixels[mid - 7][mid + 1]);
        }
    }

    @Test void overlappingVisibleContactsStayRedEvenOnTopOfPlayerAndLandmark() {
        var chart = new GpsChart(128, 1, 180);
        var pins = List.of(new Pin(Icon.METRO, "Station", 2, 0),
                new Pin(Icon.INFECTE, "runner", 0, 0), new Pin(Icon.INFECTE, "walker", 2, 0));
        chart.draw(new Gps(null, List.of(), pins, null, 0), 0, 0, (x, z) -> 1);
        assertEquals(Icon.INFECTE.color, chart.pixels[64][64]);
        assertEquals(Icon.INFECTE.color, chart.pixels[64][66]);
        chart.draw(new Gps(null, List.of()), 0, 0, (x, z) -> 1);
        for (var row : chart.pixels) for (int pixel : row) assertNotEquals(Icon.INFECTE.color, pixel);
    }

    @Test void handheldOffscreenArrowsFollowTheEdgeAndAvoidTheTextStrips() {
        for (int step = 0; step < 64; step++) {
            double a = step * Math.PI / 32;
            var ally = new Pin(Icon.ALLIE, "Alex", 200 * Math.sin(a), -200 * Math.cos(a));
            var chart = new GpsChart(128, 1, 180);
            chart.draw(new Gps(null, List.of(), List.of(ally), null, 180), 0, 0, (x, z) -> 1);
            int count = 0;
            for (int v = 0; v < 128; v++) for (int u = 0; u < 128; u++) if (chart.pixels[v][u] == Gps.BLUE) {
                assertTrue(v >= 11 && v < 117);
                assertTrue(Math.abs(u - 64) >= 52 || Math.abs(v - 64) >= 41);
                count++;
            }
            assertTrue(count > 0);
        }
    }

    @Test void targetsUseTheNearestMatchingSignalAndNeverAnInfectedContact() {
        var near = new Pin(Icon.METRO, "Halles", -3, 4);
        var pins = List.of(new Pin(Icon.INFECTE, "runner", 0, 1), new Pin(Icon.METRO, "Docks", 80, 0), near);
        assertSame(near, Gps.nearest(pins, Icon.METRO));
        assertEquals(5, near.metres());
        assertNull(Gps.nearest(pins, Icon.SAC));
        assertFalse(RadarService.COMMANDS.contains("infecte"));
        assertFalse(RadarService.COMMANDS.contains("trace"));
        assertTrue(RadarService.COMMANDS.containsAll(List.of("route", "direct", "bruit", "services")));
        for (String action : RadarService.COMMANDS) if (!List.of("carte", "stop", "zoom", "route", "direct", "bruit", "services").contains(action))
            assertNotNull(Icon.valueOf(action.toUpperCase(java.util.Locale.ROOT)));
    }

    @Test void floorFollowsTheViewerOnlyInTheGeneratedCity() {
        for (var link : MetroNetwork.TRANSFERS) {
            double x = (link.from().x() + link.to().x()) / 2.0 - (link.from().vertical() ? 0 : 12);
            double z = (link.from().z() + link.to().z()) / 2.0 - (link.from().vertical() ? 12 : 0);
            var feet = new Location(null, x, 40, z);
            assertEquals(GpsTerrain.Level.PASSAGE, GpsTerrain.Level.at(feet, true));
            assertEquals(GpsTerrain.Level.SURFACE, GpsTerrain.Level.at(feet, false));
            assertTrue(RadarService.metroLevel(feet));
            assertEquals(GpsTerrain.Level.METRO, GpsTerrain.Level.at(feet.add(0, 5, 0), true));
        }
        assertEquals(GpsTerrain.Level.METRO, GpsTerrain.Level.at(new Location(null, -96, 45, -120), true));
        assertEquals(GpsTerrain.Level.TUNNELS, GpsTerrain.Level.at(new Location(null, 0, 56, 0), true));
        assertEquals(GpsTerrain.Level.SURFACE, GpsTerrain.Level.at(new Location(null, 0, 65, 0), true));
        assertEquals(GpsTerrain.Level.SURFACE, GpsTerrain.Level.at(new Location(null, 670, 56, 0), true));
        assertEquals(GpsTerrain.Level.SURFACE, GpsTerrain.Level.at(new Location(null, 0, 56, 0), false));
    }

    @Test void waterGuidanceIsOptInAndDisappearsWhenTheMachineIsUnavailableOrOutOfRange() {
        assertTrue(RadarService.COMMANDS.contains("eau"));
        var here = new Location(null, -12.5, 65, -44.5);
        var machine = here.clone().add(128, 0, 0);
        String price = "4 $ · Eau";
        assertNull(Gps.shopPin(null, here, machine, price));
        assertNull(Gps.shopPin(Icon.VIVRES, here, machine, price));
        assertNull(Gps.shopPin(Icon.EAU, here, null, price));
        Pin pin = Gps.shopPin(Icon.EAU, here, machine, price);
        assertEquals(128, pin.metres());
        assertEquals(Icon.EAU, pin.icon());
        assertEquals(price, pin.name());
        assertNull(Gps.shopPin(Icon.EAU, here.clone().add(-.1, 0, 0), machine, price));
        Pin closer = Gps.shopPin(Icon.EAU, here.clone().add(108, 0, 0), machine, price);
        for (int size : new int[]{57, 128}) {
            var chart = new GpsChart(size, 1, 180);
            chart.draw(new Gps(null, List.of(), List.of(closer), closer, 180), 0, 0, (x, z) -> 0);
            assertEquals(Icon.EAU.color, chart.pixels[size / 2][size / 2 + 20]);
        }
    }

    @Test void marketComparesEachProductAndBreaksPriceTiesByDistance() {
        assertTrue(RadarService.COMMANDS.contains("marche"));
        assertEquals("marche", RadarService.action("MARCHÉ"));
        var empty = new Shop(new Location(null, 1, 65, 1), "Rouge", Material.RED_CONCRETE, Map.of(ItemRegistry.RATION, 5));
        var close = new Shop(new Location(null, -12, 65, 1), "Rouge", Material.RED_CONCRETE, Map.of(ItemRegistry.WATER, 4));
        var low = new Shop(new Location(null, -19, 65, 1), "Rouge", Material.RED_CONCRETE, Map.of(ItemRegistry.WATER, 2));
        var far = new Shop(new Location(null, -60, 65, 1), "Rouge", Material.RED_CONCRETE, Map.of(ItemRegistry.WATER, 2));
        var list = List.of(empty, close, low, far);
        var rows = RadarService.compare(list);
        assertEquals(2, rows.size());
        var water = rows.stream().filter(r -> r.best().product().equals(ItemRegistry.WATER)).findFirst().orElseThrow();
        assertEquals(4, water.nearest().price());
        assertSame(close, water.nearest().shop());
        assertSame(low, water.best().shop());
        assertEquals(water.nearest(), RadarService.nearestWater(list));
        assertNull(RadarService.nearestWater(List.of(empty)));
    }

    @Test void shopGuidanceNeverPointsThroughTheCeilingAfterChangingLevels() {
        var street = new Location(null, -96, 65, -120);
        var gallery = new Location(null, -96, 56, -120);
        var platform = new Location(null, -96, 45, -120);
        var underpass = new Location(null, -108, 40, -120);
        var outlet = platform.clone().add(3, 0, 4);
        assertTrue(RadarService.metroLevel(underpass));
        assertTrue(RadarService.metroLevel(platform));
        assertFalse(RadarService.metroLevel(gallery));
        assertFalse(RadarService.metroLevel(street));
        for (var goal : List.of(Icon.EAU, Icon.MARCHE)) {
            assertNull(Gps.shopPin(goal, street, outlet, "Métro"));
            assertNull(Gps.shopPin(goal, platform, street, "Rue"));
            assertNotNull(Gps.shopPin(goal, gallery, street, "Rue"));
            assertEquals(5, Gps.shopPin(goal, platform, outlet, "Métro").metres());
            assertNotNull(Gps.shopPin(goal, underpass, outlet, "Métro"));
        }
    }

    @Test void metroPricesLinkToProductsOnTheirOwnPlatform() {
        var water = new Shop(new Location(null, 3, 45, -115), "Eau", MetroMarket.WATER.color(), Map.of(ItemRegistry.WATER, 4));
        var food = new Shop(new Location(null, 5, 45, -115), "Rations", MetroMarket.FOOD.color(), Map.of(ItemRegistry.RATION, 7));
        var aid = new Shop(new Location(null, 7, 45, -115), "Dépannage", MetroMarket.AID.color(),
                Map.of(ItemRegistry.BANDAGE, 7, ItemRegistry.SMOKE_FLARE, 10, ItemRegistry.STIMULANT, 12));
        var shops = List.of(aid, food, water);
        var offers = RadarService.compare(shops);
        assertEquals(5, offers.size());
        assertEquals(RadarService.nearestWater(shops), offers.getFirst().best());
        assertSame(food, offers.get(1).best().shop());
        for (var row : offers) {
            var selection = row.nearest();
            var machine = selection.shop();
            var upstairs = new Shop(machine.at().clone().add(0, 20, 0), "Rue", Material.RED_CONCRETE, machine.prices());
            assertEquals(selection, RadarService.find(shops, selection.key()));
            assertNull(RadarService.find(List.of(upstairs), selection.key()));
        }
    }

    @Test void selectedOfferTracksOnlyThatProductOnThatMachine() {
        var origin = new Location(null, 0, 65, 0);
        var place = new Location(null, -47, 65, 8);
        var shop = new Shop(place, "Violet", Material.PURPLE_CONCRETE, Map.of("manual_strength", 30));
        var selected = RadarService.compare(List.of(shop)).getFirst().best();
        assertEquals(selected, RadarService.find(List.of(shop), selected.key()));
        assertNull(RadarService.find(List.of(), selected.key()));
        var other = new Shop(origin, shop.name(), shop.color(), shop.prices());
        var sold = new Shop(place, shop.name(), shop.color(), Map.of("manual_melee", 30));
        assertNull(RadarService.find(List.of(other, sold), selected.key()));
        var updated = new Shop(place, shop.name(), shop.color(), Map.of("manual_strength", 42));
        assertEquals(42, RadarService.find(List.of(updated), selected.key()).price());
        assertNull(RadarService.find(List.of(shop), "marche@impossible"));
        assertNull(Gps.shopPin(Icon.MARCHE, origin, origin.clone().add(129, 0, 0), shop.name()));
        var pin = Gps.shopPin(Icon.MARCHE, origin, place, shop.name());
        assertEquals(48, pin.metres());
        assertEquals(Icon.MARCHE, pin.icon());
    }
}
