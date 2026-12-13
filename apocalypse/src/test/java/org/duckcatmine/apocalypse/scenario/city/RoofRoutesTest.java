package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class RoofRoutesTest {
    @Test void towersAndSkybridgesUseTheSameHeightAsTheClaimAndDamageModels() {
        CityLayout city = CityLayout.of(482131);
        Set<Integer> tiers = new HashSet<>();
        int camps = 0, bridges = 0;
        for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) {
            var occupants = city.cell(i, j).placements();
            for (var a : occupants) {
                if (a.kind() != Kind.APARTMENT) continue;
                tiers.add(Homes.storeys(a.seed()));
                if (RoofRoutes.camp(a.seed())) camps++;
                assertEquals(a.floorY() + CityRenovator.facadeOf(a).height() + 1, RoofRoutes.roof(a));
                for (var b : occupants) {
                    if (!RoofRoutes.connected(a, b)) continue;
                    assertTrue(RoofRoutes.connected(b, a));
                    assertEquals(RoofRoutes.roof(a), RoofRoutes.roof(b));
                    assertTrue(a.maxX() + 5 == b.minX() || b.maxX() + 5 == a.minX()
                            || a.maxZ() + 5 == b.minZ() || b.maxZ() + 5 == a.minZ());
                    bridges++;
                }
            }
        }
        assertTrue(tiers.stream().anyMatch(n -> n > 5));
        assertTrue(tiers.stream().allMatch(n -> n >= 3 && n <= 8));
        assertTrue(camps > 0 && bridges > 0);
    }

    @Test void crossingsRequireTwoLevelRoofsOnTheSameRowOrColumn() {
        var a = plot(Kind.APARTMENT, -17, -17, 64);
        assertTrue(RoofRoutes.connected(a, plot(Kind.APARTMENT, 2, -17, 64)));
        assertTrue(RoofRoutes.connected(a, plot(Kind.APARTMENT, -17, 2, 64)));
        assertFalse(RoofRoutes.connected(a, plot(Kind.RUIN, 2, -17, 64)));
        assertFalse(RoofRoutes.connected(a, plot(Kind.APARTMENT, 2, -17, 65)));
        assertFalse(RoofRoutes.connected(a, plot(Kind.APARTMENT, 2, 2, 64)));
        assertFalse(RoofRoutes.connected(a, plot(Kind.APARTMENT, 31, -17, 64)));
    }

    private static Placement plot(Kind kind, int x, int z, int y) {
        return new Placement(kind, x, z, 15, 15, BlockFace.NORTH, 81, y);
    }
}
