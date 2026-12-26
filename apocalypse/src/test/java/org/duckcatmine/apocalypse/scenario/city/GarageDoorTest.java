package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class GarageDoorTest {
    @Test void cannotReachTheButtonFromTheStreetOrTheFloorAbove() {
        for (BlockFace face : List.of(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST))
            for (int setback : new int[]{1, 4}) for (boolean mirror : new boolean[]{true, false}) {
                var p = new CityLayout.Placement(CityLayout.Kind.HOUSE_LARGE, -17, -33, 15, 14, face, 42, 64);
                var door = new GarageDoor(p, new StructureLibrary.Garage(mirror, setback));
                Frame f = door.frame();
                int u = mirror ? 3 : 11;
                for (int v = setback - 1; v <= setback + 2; v++) {
                    var feet = new Location(null, f.worldX(u, v) + .5, 65, f.worldZ(u, v) + .5);
                    assertEquals(v > setback, door.inside(feet));
                    assertFalse(door.inside(feet.add(0, 5, 0)));
                }
            }
    }
}
