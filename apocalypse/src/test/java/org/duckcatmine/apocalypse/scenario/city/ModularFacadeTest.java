package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class ModularFacadeTest {
    @Test
    void bothHouseVariantsUseInsetWindowsAndFiveBlockCeilings() {
        for (var front : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (var kind : List.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE)) {
                var p = new Placement(kind, -32, 7, 15, 14, front, 81, 64);
                var face = BuildingPower.envelope(p);
                assertTrue(face.column(3, 2));
                assertTrue(face.column(1, 4));
                assertTrue(face.column(13, 8));
                assertTrue(face.column(4, 12));
                assertFalse(face.column(7, 2));
                assertFalse(face.course(5));
                assertTrue(face.course(7));
                assertEquals(Set.of(69, 74), BuildingPower.ceilings(p, 0).stream().map(Pos::y).collect(Collectors.toSet()));
                assertEquals(10, BuildingPower.ceilings(p, 2).size());
            }
        }
    }

    @Test
    void legacyCourtyardsAndPumpsKeepTheirOriginalFrontages() {
        var police = new Placement(Kind.POLICE, -8, 24, 21, 17, BlockFace.WEST, 0, 64);
        var gas = new Placement(Kind.GAS_STATION, 6, -7, 35, 35, BlockFace.SOUTH, 0, 64);
        var store = new Placement(Kind.SUPERMARKET, -6, 9, 31, 25, BlockFace.EAST, 0, 64);
        assertEquals(3, CityRenovator.facadeOf(police, 3).front());
        assertEquals(0, CityRenovator.facadeOf(police).front());
        assertEquals(23, CityRenovator.facadeOf(gas, 3).front());
        assertEquals(21, CityRenovator.facadeOf(gas).front());
        assertEquals(0, CityRenovator.facadeOf(store, 3).front());
        assertEquals(6, CityRenovator.facadeOf(store).front());
        var fire = new Placement(Kind.FIRE_STATION, 9, 6, 29, 25, BlockFace.NORTH, 3, 64);
        assertEquals(Set.of(71, 76), BuildingPower.ceilings(fire, 0).stream().map(Pos::y).collect(Collectors.toSet()));
        assertFalse(CityRenovator.facadeOf(fire).course(7));
        assertTrue(CityRenovator.facadeOf(fire).course(10));
    }

    @Test
    void renovationOnlyComparesIdenticalParcels() {
        var layout = CityLayout.fresh(4242);
        assertTrue(layout.unchangedPlot(layout.cell(-3, 2).placements().getFirst()));
        assertFalse(layout.unchangedPlot(layout.cell(-4, -1).placements().getFirst()));
        boolean found = false;
        for (int i = -10; i <= 10; i++) for (int j = -10; j <= 10; j++) {
            for (var p : layout.cell(i, j).placements()) {
                if (p.width() != 15 || p.depth() != 14 || (p.kind() != Kind.HOUSE_SMALL && p.kind() != Kind.HOUSE_LARGE))
                    continue;
                assertFalse(layout.unchangedPlot(p));
                found = true;
            }
        }
        assertTrue(found);
    }
}
