package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class RowAtticsTest {
    @Test void onlyProceduralTerracesReceiveAnAttic() {
        for (var kind : Kind.values()) {
            var p = new Placement(kind, -1, 0, 12, 15, BlockFace.NORTH, 3, 64);
            assertEquals(kind == Kind.HOUSE_SMALL || kind == Kind.HOUSE_LARGE, RowAttics.supports(p));
        }
        for (var kind : List.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE)) {
            assertNull(RowAttics.stash(new Placement(kind, 4, 8, 15, 14, BlockFace.EAST, 3, 64)));
            assertNull(RowAttics.stash(new Placement(kind, 4, 8, 9, 10, BlockFace.EAST, 3, 64)));
        }
    }

    @Test void theSameAddressKeepsItsRoofFinishAndSuppliesAcrossChunks() {
        var designs = new HashSet<RowAttics.Design>();
        for (int seed = -512; seed < 512; seed++) {
            var design = RowAttics.design(seed);
            assertEquals(design, RowAttics.design(seed));
            designs.add(design);
        }
        assertEquals(27, designs.size());
        var audited = List.of(RowAttics.design(-7), RowAttics.design(3), RowAttics.design(-4));
        assertEquals(3, audited.stream().map(RowAttics.Design::roof).distinct().count());
        assertEquals(3, audited.stream().map(RowAttics.Design::finish).distinct().count());
        assertEquals(Set.of(PlaceType.CELLAR, PlaceType.HARDWARE, PlaceType.STOCKPILE),
                Set.copyOf(audited.stream().map(RowAttics.Design::stash).toList()));
    }

    @Test void barrelStaysInFrontOfTheFlightAcrossNegativeChunkBoundaries() {
        for (var kind : List.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE)) {
            int y = kind == Kind.HOUSE_SMALL ? 69 : 73;
            for (int w : new int[]{12, 13}) for (int d : new int[]{15, 16}) {
                for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                    var p = new Placement(kind, -17, -34, w, d, face, 42, 64);
                    Pos expected = switch (face) {
                        case NORTH -> new Pos(-15, y, -29);
                        case EAST -> new Pos(-17 + d - 6, y, -32);
                        case SOUTH -> new Pos(-17 + w - 3, y, -34 + d - 6);
                        case WEST -> new Pos(-12, y, -34 + w - 3);
                        default -> throw new AssertionError(face);
                    };
                    assertEquals(expected, RowAttics.stash(p));
                }
            }
        }
    }
}
