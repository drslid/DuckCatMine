package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class SewerTapsTest {
    @Test void bothOutletsMatchTheRotatedBypassOnBothStreetPlans() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(4242, modern);
            var variants = new HashSet<String>();
            for (var run : city.sewers().bypasses()) {
                var frame = new Frame(null, run.wx(-7, 3), run.wz(-7, 3), 15, 7,
                        run.east() ? BlockFace.NORTH : BlockFace.WEST);
                var facing = frame.front().getOppositeFace();
                boolean moss = (run.seed() & 8) != 0;
                variants.add(facing.name() + moss);
                for (int u : new int[]{5, 9}) {
                    int x = frame.worldX(u, 3), z = frame.worldZ(u, 3);
                    assertEquals(moss, SewerTaps.matches(city, x, z, Material.MOSSY_COBBLESTONE, facing));
                    assertEquals(!moss, SewerTaps.matches(city, x, z, Material.CAULDRON, facing));
                    assertEquals(!moss, SewerTaps.matches(city, x, z, Material.WATER_CAULDRON, facing));
                    Material base = moss ? Material.MOSSY_COBBLESTONE : Material.CAULDRON;
                    assertFalse(SewerTaps.matches(city, x, z, base, frame.front()));
                    assertFalse(SewerTaps.matches(city, x, z, Material.LAVA_CAULDRON, facing));
                    assertFalse(SewerTaps.matches(city, frame.worldX(u, 4), frame.worldZ(u, 4), base, facing));
                    assertTrue(city.inSewer(frame.worldX(u, 4), CityLayout.SUBLEVEL_Y + 1, frame.worldZ(u, 4)));
                }
            }
            assertEquals(4, variants.size());
        }
    }

    @Test void otherHooksAndHandBuiltBasinsAreNotSewerTaps() {
        var city = CityLayout.of(-912, true);
        for (var run : city.sewers().runs()) {
            if (city.sewers().bypasses().contains(run)) continue;
            var facing = run.east() ? BlockFace.SOUTH : BlockFace.EAST;
            assertFalse(SewerTaps.matches(city, run.wx(2, 6), run.wz(2, 6), Material.CAULDRON, facing));
        }
    }
}
