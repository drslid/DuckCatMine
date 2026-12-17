package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class ApartmentCellarUpgradeTest {
    private static final Placement TOWER = new Placement(Kind.APARTMENT, -19, -4, 15, 15, BlockFace.EAST, 91, Terrain.CITY_Y);

    @Test
    void deferWhenOnlyTheBuildingIsLoadedAndANearbyBeaconMightBeMissing() {
        // The tower spans chunks X[-2,-1], Z[-1,0]. Claims may extend in from all four sides.
        assertFalse(HomeRepairs.loaded(TOWER, (x, z) -> x >= -2 && x <= -1 && z >= -1 && z <= 0));
        for (int missingX = -2; missingX <= 0; missingX++) {
            for (int missingZ = -1; missingZ <= 1; missingZ++) {
                int mx = missingX, mz = missingZ;
                assertFalse(HomeRepairs.loaded(TOWER, (x, z) -> x != mx || z != mz));
            }
        }
        assertTrue(HomeRepairs.loaded(TOWER, (x, z) -> x >= -3 && x <= 0 && z >= -2 && z <= 1));
    }

    @Test
    void neverInstallFurnitureOnWallsTheStreetOrTheFloorOverTheSewers() {
        for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            var p = new Placement(Kind.APARTMENT, -19, -4, 15, 15, face, 91, Terrain.CITY_Y);
            var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), face);
            int y = p.floorY();
            for (int edge : List.of(0, 14)) {
                assertFalse(ApartmentCellarUpgrade.interior(p, new Pos(f.worldX(edge, 5), y - 2, f.worldZ(edge, 5))));
                assertFalse(ApartmentCellarUpgrade.interior(p, new Pos(f.worldX(4, edge), y - 3, f.worldZ(4, edge))));
            }
            int x = f.worldX(2, 13), z = f.worldZ(2, 13);
            assertFalse(ApartmentCellarUpgrade.interior(p, new Pos(x, y - 4, z)));
            assertTrue(ApartmentCellarUpgrade.interior(p, new Pos(x, y - 3, z)));
            assertTrue(ApartmentCellarUpgrade.interior(p, new Pos(x, y - 1, z)));
            assertFalse(ApartmentCellarUpgrade.interior(p, new Pos(x, y, z)));
        }
    }
}
