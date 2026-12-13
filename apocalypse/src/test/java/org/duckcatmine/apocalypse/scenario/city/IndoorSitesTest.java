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
            assertNotEquals("hospital",site.kind());
        }
        assertTrue(inside>100);assertTrue(infested>0&&infested<inside);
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
        assertEquals(Set.of("basement", "gallery"), kinds);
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
