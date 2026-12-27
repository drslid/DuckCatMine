package org.duckcatmine.apocalypse.vehicles;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Terrain;

/** Flat tidal water only. A bridge may cross the course, but its piles must stop a launch. */
final class BoatPassage {
    private BoatPassage() {}

    static final int DECK = Terrain.WATER_Y + 1;
    record Mooring(int x, int z, float yaw, VehicleModel model) {}

    // Beside the Brisants quay, then the southern banks of the river, from west to east.
    static final List<Mooring> BERTHS = List.of(
            new Mooring(-2056, -44, 180, VehicleModel.SPEEDBOAT),
            new Mooring(-2024, -44, 180, VehicleModel.RIVER_PATROL),
            new Mooring(-1752, -1400, -90, VehicleModel.RIVER_PATROL),
            new Mooring(-1000, -1656, -90, VehicleModel.RIVER_PATROL),
            new Mooring(-248, -1736, -90, VehicleModel.RIVER_PATROL),
            new Mooring(504, -1400, -90, VehicleModel.RIVER_PATROL),
            new Mooring(1256, -1448, -90, VehicleModel.RIVER_PATROL),
            new Mooring(2008, -1770, -90, VehicleModel.RIVER_PATROL),
            new Mooring(2760, -1640, -90, VehicleModel.RIVER_PATROL),
            new Mooring(3512, -1544, -90, VehicleModel.RIVER_PATROL),
            new Mooring(4264, -1928, -90, VehicleModel.RIVER_PATROL));

    static Mooring berth(int cx, int cz) {
        for (Mooring m : BERTHS) if ((m.x >> 4) == cx && (m.z >> 4) == cz) return m;
        return null;
    }

    /** Check the finished buffers, without generating or loading a live chunk. */
    static void verifyMoorings(CityLayout city, World world) {
        for (Mooring m : BERTHS) {
            var data = org.bukkit.Bukkit.createChunkData(world);
            city.generate(data, m.x >> 4, m.z >> 4);
            if (!VehicleHull.clear(m.model, m.x+.5,m.z+.5,m.yaw, (x,z) -> {
                if (data.getType(x&15, DECK-1, z&15) != Material.WATER) return false;
                if (m.model == VehicleModel.SPEEDBOAT && data.getType(x&15, DECK-2, z&15) != Material.WATER)
                    return false;
                for (int dy=0; dy<3; dy++) if (!data.getType(x&15, DECK+dy, z&15).isAir()) return false;
                return true;
            })) throw new IllegalStateException("Mouillage encombré " + m);
        }
    }

    static boolean clear(World world, VehicleModel model, double x, int deck, double z, float yaw) {
        return VehicleHull.clear(model, x, z, yaw, (bx, bz) -> {
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)
                    || !world.getWorldBorder().isInside(new Location(world, bx+.5, deck, bz+.5))) return false;
            if (world.getBlockAt(bx, deck-1, bz).getType() != Material.WATER) return false;
            if (model == VehicleModel.SPEEDBOAT && world.getBlockAt(bx, deck-2, bz).getType() != Material.WATER)
                return false;
            // Keep enough room for the passenger as well as the actual model.
            for (int dy=0; dy<3; dy++) {
                var block = world.getBlockAt(bx, deck+dy, bz);
                if (block.isLiquid() || !block.isPassable()) return false;
            }
            return true;
        });
    }
}
