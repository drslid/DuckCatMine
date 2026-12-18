package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.ClothingSites.Site;
import org.junit.jupiter.api.Test;

class ClothingSitesTest {
    @Test void onlyCurrentClothingShopsGetOneCounterOnEachStreetAndVenuePlan() {
        for (boolean modern : new boolean[]{false, true}) for (boolean expanded : new boolean[]{false, true}) {
            var city = CityLayout.of(4242, modern, expanded);
            var sites = ClothingSites.forCity(city);
            assertFalse(sites.isEmpty());
            assertEquals(sites, ClothingSites.forCity(city));
            var locations = new HashSet<Pos>();
            for (var site : sites) assertTrue(locations.add(new Pos(site.x(), site.y(), site.z())));
            city.venues().forEach((plot, type) ->
                    assertEquals(type == PlaceType.CLOTHING, sites.contains(ClothingSites.loom(plot))));
        }
    }

    @Test void counterAndStreetApproachRotateTogetherAcrossNegativeChunks() {
        var expected = Map.of(
                BlockFace.NORTH, new Site(-16, 65, -33, "Fil de Nuit", -11, -35),
                BlockFace.EAST, new Site(-3, 65, -33, "Fil de Nuit", -1, -28),
                BlockFace.SOUTH, new Site(-6, 65, -20, "Fil de Nuit", -11, -18),
                BlockFace.WEST, new Site(-16, 65, -23, "Fil de Nuit", -18, -28));
        expected.forEach((face, site) -> {
            var plot = new CityLayout.Placement(CityLayout.Kind.SHOP, -17, -34, 13, 16, face, 77, 64);
            assertEquals(site, ClothingSites.loom(plot));
        });
    }

    @Test void missingLoomChangedFloorOrCoveredCounterDisableSales() {
        var site = new Site(1, 65, 1, "La Friperie", 6, -1);
        var column = new HashMap<>(Map.of(64, Material.SPRUCE_PLANKS, 65, Material.LOOM, 66, Material.AIR));
        assertTrue(site.intact(column::get));
        for (int h : List.of(64, 65, 66)) {
            var original = column.remove(h);
            assertFalse(site.intact(column::get));
            column.put(h, Material.CHEST);
            assertFalse(site.intact(column::get));
            column.put(h, original);
        }
    }
}
