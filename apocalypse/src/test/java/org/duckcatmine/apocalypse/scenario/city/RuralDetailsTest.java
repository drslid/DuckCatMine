package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class RuralDetailsTest {
    @Test
    void nativePaletteOnDeepFreezeAndSupportedFallbackOnWildernessBound() {
        boolean deepFreeze = Material.getMaterial("ICE_CRYSTAL") != null;
        assertEquals(deepFreeze ? "PACKED_ICE_BRICKS" : "PACKED_ICE", RuralDetails.BRICKS.name());
        assertEquals(deepFreeze ? "CALCITE_PILLAR" : "QUARTZ_PILLAR", RuralDetails.PILLAR.name());
        assertEquals(deepFreeze ? "POLISHED_CALCITE" : "CALCITE", RuralDetails.TILE.name());
        assertEquals(deepFreeze ? "ICE_CRYSTAL" : "AMETHYST_CLUSTER", RuralDetails.CRYSTAL.name());
    }

    @Test
    void chamberOccupiesTheSameRearRoomAcrossSeedsAndChunkBoundaries() {
        for (long seed : new long[]{0L, 9988L, Long.MIN_VALUE}) {
            CityLayout layout = CityLayout.fresh(seed);
            var lab = layout.placementsAt(CityLayout.LAB_X, CityLayout.LAB_Z).stream()
                    .filter(p -> p.kind() == CityLayout.Kind.LAB).findFirst().orElseThrow();
            Frame frame = new Frame(new BlueprintCanvas(), lab.minX(), lab.minZ(), lab.width(), lab.depth(), lab.front());
            int u = RuralDetails.ROOM_U, v = RuralDetails.ROOM_V;
            assertEquals(CityLayout.LAB_X, frame.worldX(u + 3, v));
            assertEquals(CityLayout.LAB_Z + 1, frame.worldZ(u + 3, v));
            for (int x = u; x < u + 8; x++) {
                for (int z = v; z < v + 9; z++) {
                    int wx = frame.worldX(x, z), wz = frame.worldZ(x, z);
                    assertTrue(lab.contains(wx, wz));
                    assertEquals(Sector.LAB, layout.sectorAt(wx, wz));
                }
            }
        }
    }
}
