package org.duckcatmine.apocalypse.scenario.city;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IndoorSitesTest {
    @Test void interiorsAreGeneratedBuildingsAwayFromStreetAndOnlySomeAreInfested(){
        CityLayout layout=CityLayout.of(482131);int inside=0,infested=0;
        for(int x=-260;x<=260;x+=3)for(int z=-260;z<=260;z+=3){
            var site=layout.interiorAt(x,z);if(site==null)continue;inside++;
            assertFalse(layout.openGround(x,z));assertTrue(site.contains(x,z));assertFalse(site.contains(site.minX(),site.minZ()));
            assertEquals(site.infested(482131),site.infested(482131));
            if(site.infested(482131))infested++;
            assertFalse(site.underground());
        }
        assertTrue(inside>100);assertTrue(infested>0&&infested<inside);
        assertEquals("fire_station", layout.interiorAt(-4 * CityLayout.CELL, -CityLayout.CELL).kind());
        int x = 3 * CityLayout.CELL, z = -3 * CityLayout.CELL;
        var lobby = layout.interiorAt(x, Terrain.CITY_Y + 1, z);
        var morgue = layout.interiorAt(x, CityLayout.SUBLEVEL_Y + 1, z);
        assertEquals("hospital", lobby.kind());
        assertEquals("basement", morgue.kind());
        assertNotEquals(lobby.key(), morgue.key());
    }

    @Test void previousSurfaceMarkersDoNotClearBasementsOrNeighbouringTunnels() {
        CityLayout layout = CityLayout.of(482131);
        int x = -96, z = -144, y = CityLayout.SUBLEVEL_Y;
        var street = layout.interiorAt(x, z);
        var basement = layout.interiorAt(x, y + 1, z);
        assertNotNull(street);
        assertNotNull(basement);
        assertEquals(street, layout.interiorAt(x, street.floorY() + 1, z));
        assertEquals(street.minX() + "_" + street.minZ(), street.key());
        assertEquals("basement", basement.kind());
        assertNotEquals(street.key(), basement.key());
        assertFalse(basement.atLevel(street.floorY() + 1));
        assertNull(layout.interiorAt(x, y, z));
        assertNull(layout.interiorAt(x, y + 4, z));
        var keys = new HashSet<String>();
        for (var site : layout.undergroundSites()) {
            assertTrue(site.underground());
            assertTrue(site.infested(482131));
            assertTrue(keys.add(site.key()));
            assertEquals(site, layout.interiorAt(site.minX(), y + 1, site.minZ()));
            assertEquals(site, layout.interiorAt(site.maxX(), y + 2, site.maxZ()));
        }
    }

    @Test void narrowGalleriesAndRoomsRespectTheHorizontalRingAndTheSectorMix() {
        CityLayout layout = CityLayout.of(482131);
        Random rng = new Random(83);
        var kinds = new HashSet<String>();
        var mix = Map.of("walker", 50d, "spitter", 3d, "stalker", 2d, "crawler", 5d);
        for (int i = 0; i < 128; i++) {
            var ambush = IndoorSpawns.ambush(layout, 0, 0, 110, 190, rng);
            assertNotNull(ambush);
            var site = ambush.site();
            kinds.add(site.kind());
            double distance = Math.hypot(ambush.x() + .5, ambush.z() + .5);
            assertTrue(distance >= 110 && distance < 190);
            assertEquals(site, layout.interiorAt(ambush.x(), site.floorY() + 1, ambush.z()));
            assertEquals(Map.of("stalker", 2d, "crawler", 5d), IndoorSpawns.mix(site, mix));
            assertTrue(IndoorSpawns.mix(site, Map.of("walker", 1d)).isEmpty());
        }
        assertEquals(Set.of("basement", "gallery", "sewer"), kinds);
        assertNull(IndoorSpawns.ambush(layout, 1400, 1400, 110, 190, rng));
        assertEquals(mix, IndoorSpawns.mix(layout.interiorAt(-96, -144), mix));
    }

    @Test void metroAmbushesPreferBlindBaysAheadAndLeaveTheBoardingAreaClear() {
        var layout = CityLayout.of(482131);
        Random random = new Random(76);
        var keys = new HashSet<String>();
        for (var site : layout.undergroundSites()) keys.add(site.key());
        for (var site : Metro.RECESSES) {
            assertTrue(keys.add(site.key()));
            assertTrue(site.underground());
            assertFalse(site.atLevel(CityLayout.SUBLEVEL_Y + 1));
            assertEquals(Map.of("crawler", 1d), IndoorSpawns.mix(site, Map.of("crawler", 1d, "walker", 1d)));
        }
        for (int d : new int[]{-1, 1}) for (int i = 0; i < 50; i++) {
            var a = IndoorSpawns.metroAmbush(.5, Metro.Z + .5, 110, 190, d, random);
            assertNotNull(a);
            double distance = Math.hypot(a.x(), a.z() - Metro.Z);
            assertTrue(distance >= 110 && distance < 190 && a.x() * d > 0);
            assertEquals(a.site(), layout.interiorAt(a.x(), Metro.FLOOR + 1, a.z()));
            assertTrue(Math.abs(a.z() - Metro.Z) >= 5);
            assertTrue(Math.abs(a.x() - Metro.nearest(a.x()).x()) > 16);
        }
        assertNotNull(IndoorSpawns.metroAmbush(480, Metro.Z, 110, 190, 1, random));
        assertNull(IndoorSpawns.metroAmbush(1200, Metro.Z, 110, 190, 0, random));
    }

    @Test void oldGroundAndUnfinishedShaftsCannotHostAmbushes() {
        assertFalse(CityLayout.sublevelShell(Material.STONE, Material.STONE));
        assertFalse(CityLayout.sublevelShell(Material.DEEPSLATE_TILES, Material.AIR));
        assertFalse(CityLayout.sublevelShell(Material.GRAVEL, Material.SEA_LANTERN));
        assertTrue(CityLayout.sublevelShell(Material.POLISHED_DEEPSLATE, Material.SEA_LANTERN));
        assertTrue(CityLayout.sublevelShell(Material.DEEPSLATE_TILES, Material.DEEPSLATE_BRICKS));
    }

    @Test void sewerChannelsKeepDryTwoWideWalkwaysAndSolidEndsOnBothAxes() {
        CityLayout layout = CityLayout.of(482131);
        int east = 0, south = 0;
        for (var site : layout.undergroundSites()) {
            int width = site.maxX() - site.minX() + 1, depth = site.maxZ() - site.minZ() + 1;
            int wet = 0;
            for (int x = site.minX(); x <= site.maxX(); x++) for (int z = site.minZ(); z <= site.maxZ(); z++) {
                if (!Sewers.channel(site, x, z)) continue;
                wet++;
                if (width > depth) {
                    east++;
                    assertEquals(site.minZ(), z);
                    assertTrue(x > site.minX() && x < site.maxX());
                } else {
                    south++;
                    assertEquals(site.minX(), x);
                    assertTrue(z > site.minZ() && z < site.maxZ());
                }
                assertTrue(IndoorSpawns.inTunnel(layout, x, site.floorY(), z));
            }
            int length = Math.max(width, depth);
            assertEquals(site.kind().equals("gallery") && length >= 6 ? length - 2 : 0, wet);
            assertFalse(Sewers.channel(site, (site.minX() + site.maxX()) >> 1, (site.minZ() + site.maxZ()) >> 1));
        }
        assertTrue(east > 100 && south > 100);
    }

    @Test void financialDistrictCellarOpensOntoTheDryGrateAcrossSeeds() {
        for (long seed : new long[]{0, -1937, 482131, Long.MAX_VALUE}) {
            var city = CityLayout.fresh(seed);
            var apartment = city.cell(-3, 0).placements().get(1);
            assertEquals(CityLayout.Kind.APARTMENT, apartment.kind());
            assertEquals(org.bukkit.block.BlockFace.NORTH, apartment.front());
            assertEquals(5, city.sublevelEntries().size());
            int exit = apartment.minX() - 1;
            for (int lane = 7; lane <= 8; lane++) {
                int z = apartment.minZ() + lane;
                var sewer = city.interiorAt(exit, CityLayout.SUBLEVEL_Y + 1, z);
                assertEquals("gallery", sewer.kind());
                assertEquals(exit, sewer.maxX());
                assertFalse(Sewers.channel(sewer, exit, z));
                assertTrue(Sewers.channel(sewer, exit - 2, z));
            }
        }
    }

    @Test void allThreeAmbushSpeciesRespectLocalWeightsAndTheBeamCoversRailsWithoutSpawningOnThem() {
        CityLayout layout = CityLayout.of(482131);
        var sector = Map.of("smiler", 1d, "stalker", 3d, "crawler", 5d, "runner", 9d);
        var allowed = Map.of("smiler", 1d, "stalker", 3d, "crawler", 5d);
        for (var site : Metro.RECESSES) assertEquals(allowed, IndoorSpawns.mix(site, sector));
        for (var site : layout.undergroundSites()) assertEquals(allowed, IndoorSpawns.mix(site, sector));
        assertEquals(Map.of("stalker", 3d, "crawler", 5d, "runner", 9d), IndoorSpawns.mix(layout.interiorAt(-96, -144), sector));
        for (int x = -Metro.END; x <= Metro.END; x++) for (int d : new int[]{-1, 1}) {
            int z = Metro.track(d);
            assertTrue(IndoorSpawns.inTunnel(layout, x, Metro.FLOOR + 1, z));
            assertFalse(IndoorSpawns.inTunnel(layout, x, Terrain.CITY_Y + 1, z));
            assertNull(Metro.recess(x, z));
        }
        for (int z = Metro.LINK_Z; z < Metro.Z - 4; z++) {
            int floor = Math.max(Metro.FLOOR, CityLayout.SUBLEVEL_Y - (z - Metro.LINK_Z));
            assertTrue(IndoorSpawns.inTunnel(layout, Metro.LINK, floor + 1, z));
            assertFalse(IndoorSpawns.inTunnel(layout, Metro.LINK, floor - 1, z));
        }
    }

    @Test void strandedCarriagesRetainTheOriginalRareCacheAfterRotationOnTheNorthPlatform() {
        int cars = 0;
        for (var station : Metro.STATIONS) {
            if (!station.derailed()) continue;
            cars++;
            var frame = new Frame(null, station.x() + 5, Metro.Z - 7, 7, 4, org.bukkit.block.BlockFace.SOUTH);
            int x = frame.worldX(1, 2), z = frame.worldZ(1, 2);
            assertTrue(Metro.cache(x, z));
            assertEquals(PlaceType.SUBLEVEL, CityLayout.of(482131).placeAt(x, Metro.FLOOR + 1, z));
            assertEquals(Metro.Z - 4, frame.worldZ(3, 0));
            assertTrue(Metro.inTunnel(frame.worldX(3, 0), Metro.FLOOR + 1, frame.worldZ(3, 0)));
        }
        assertEquals(3, cars);
    }

    @Test void oldConfigurationInheritsRareSuppliesWithoutChangingSurfaceLoot() throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/config.yml")),
                StandardCharsets.UTF_8)) {
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(reader);
            var old = new YamlConfiguration();
            old.loadFromString(defaults.saveToString());
            old.set("places.sublevel", null);
            old.set("places.shop.rolls-min", 1);
            old.setDefaults(defaults);
            var config = ApocalypseConfig.parse(old);
            var reserve = config.place(PlaceType.SUBLEVEL.id());
            assertEquals(1, config.place("shop").rollsMin());
            assertEquals(2, reserve.rollsMin());
            assertEquals(3, reserve.rollsMax());
            assertFalse(reserve.loot().isEmpty());
            assertTrue(reserve.loot().entries().stream().allMatch(e -> ApocalypseConfig.RARE_ITEMS.contains(e.item())));
        }
    }
}
