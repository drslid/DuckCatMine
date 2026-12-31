package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class InteriorsTest {
    @Test void migrationUsesTheExactPreexistingTabletopAtItsWorldCoordinates() {
        // V14 fixtures straddling a negative chunk boundary. Adjacent props are not interchangeable.
        assertEquals(Material.POTTED_OXEYE_DAISY, LivingRooms.tabletop(Material.NOTE_BLOCK, 42, -16, -33));
        assertEquals(Material.POTTED_AZALEA_BUSH, LivingRooms.tabletop(Material.NOTE_BLOCK, 42, -16, -32));
        assertEquals(Material.LANTERN, LivingRooms.tabletop(Material.NOTE_BLOCK, 42, -16, -31));
        assertEquals(Material.WHITE_CANDLE, LivingRooms.tabletop(Material.LOOM, 42, -16, -32));
        assertEquals(Material.FLOWER_POT, LivingRooms.tabletop(Material.LOOM, 42, -16, -31));
        assertEquals(Material.POTTED_FERN, LivingRooms.tabletop(Material.SMOOTH_QUARTZ, 42, -16, -31));
        assertNull(LivingRooms.tabletop(Material.SMOOTH_QUARTZ, 42, -16, -32));
        assertNull(LivingRooms.tabletop(Material.CHEST, 42, -16, -31));
    }

    @Test void noPlanRepeatsInTheTallestTowerRegardlessOfTheVisitOrder() {
        for (long seed = -1024; seed <= 1024; seed++) {
            var seen = new HashSet<Integer>();
            for (int level = 7; level >= 0; level--) {
                assertTrue(seen.add(Interiors.flat(seed, level, true)));
                assertTrue(seen.add(Interiors.flat(seed, level, false)));
            }
            assertEquals(16, seen.size());
            for (int level = 0; level < 8; level++) {
                assertTrue(seen.remove(Interiors.flat(seed, level, false)));
                assertTrue(seen.remove(Interiors.flat(seed, level, true)));
            }
        }
    }

    @Test void everyFacadeCanContainEveryInterior() {
        for (var family : Pavilions.FAMILIES) for (String id : family) {
            Set<Integer> plans = new HashSet<>();
            for (long seed = -2048; seed < 2048; seed++) {
                if (Pavilions.model(seed, 13).equals(id)) plans.add(Interiors.house(seed));
            }
            assertEquals(20, plans.size(), id);
        }
        for (var style : ApartmentStyles.Style.values()) {
            Set<Integer> plans = new HashSet<>();
            for (long seed = -2048; seed < 2048; seed++) {
                if (ApartmentStyles.style(seed) == style) plans.add(Interiors.flat(seed, 0, false));
            }
            assertEquals(20, plans.size(), style.name());
        }
    }

    @Test void allFortyInteriorsReachStreetLevelAcrossCitiesOnBothStreetPlans() {
        for (boolean modern : new boolean[]{true, false}) {
            var houses = new HashSet<Integer>();
            var rows = new HashSet<Integer>();
            var flats = new HashSet<Integer>();
            int n = CityLayout.CITY_CELLS;
            for (long seed : new long[]{4242, -932, 31415}) {
                var layout = CityLayout.of(seed, modern);
                for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++)
                    for (var p : layout.cell(i, j).placements()) {
                        if (HomeRepairs.porch(p)) houses.add(Interiors.house(p.seed()));
                        if (RowAttics.supports(p)) rows.add(Interiors.house(p.seed()));
                        if (ApartmentStyles.supports(p)) {
                            flats.add(Interiors.flat(p.seed(), 0, false));
                            flats.add(Interiors.flat(p.seed(), 0, true));
                        }
                    }
            }
            assertEquals(20, houses.size());
            assertEquals(20, rows.size());
            assertEquals(20, flats.size());
        }
    }
}
