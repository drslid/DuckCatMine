package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.Terrain;
import org.junit.jupiter.api.Test;

class MetroBreachTest {
    @Test void onlyAnEchoInsideTheMetroCanStartDescent() {
        assertTrue(MetroBreach.underground(4, 45, -125));
        assertTrue(MetroBreach.landing(4, -125));
        for (int y : new int[]{39, 43, 49, 50, 55, 56, 64, 65})
            assertFalse(MetroBreach.underground(4, y, -125));
        assertFalse(MetroBreach.underground(1000, Metro.FLOOR + 1, 1000));
    }

    @Test void landingsAvoidBothRailsAndTheirEdgesOnAllLines() {
        var lines = new HashSet<String>();
        for (var stop : MetroNetwork.STOPS) {
            for (int side : new int[]{-5, 5}) {
                int x = stop.vertical() ? stop.x() - side : stop.x();
                int z = stop.vertical() ? stop.z() : stop.z() + side;
                if (MetroBreach.landing(x, z)) lines.add(stop.line());
            }
        }
        assertEquals(5, lines.size());
        for (var route : MetroNetwork.ROUTES) for (var rail : route.tracks()) {
            assertFalse(MetroBreach.landing(rail.x(), rail.z()));
            assertFalse(MetroBreach.landing(rail.x() + rail.dz(), rail.z() - rail.dx()));
            assertFalse(MetroBreach.landing(rail.x() - rail.dz(), rail.z() + rail.dx()));
        }
    }

    @Test void onlyKnownLayersOfAStreetAboveATunnelAreBreakable() {
        assertTrue(MetroBreach.layer(64, Material.SMOOTH_STONE));
        assertTrue(MetroBreach.layer(61, Material.DIRT));
        assertTrue(MetroBreach.layer(60, Material.STONE));
        assertTrue(MetroBreach.layer(50, Material.STONE_BRICKS));
        assertTrue(MetroBreach.layer(49, Material.DEEPSLATE_BRICKS));
        assertFalse(MetroBreach.layer(55, Material.DEEPSLATE_BRICKS));
        assertFalse(MetroBreach.layer(49, Material.STONE));
        assertFalse(MetroBreach.layer(64, Material.STONE));
        for (int y = Metro.FLOOR; y <= Terrain.CITY_Y + 1; y++) {
            for (var type : new Material[]{Material.BARREL, Material.RAIL, Material.WATER,
                    Material.CHEST, Material.WAXED_WEATHERED_CUT_COPPER, Material.LADDER, Material.SEA_LANTERN})
                assertFalse(MetroBreach.layer(y, type));
        }
    }
}
