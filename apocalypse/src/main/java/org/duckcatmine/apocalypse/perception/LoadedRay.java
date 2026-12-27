package org.duckcatmine.apocalypse.perception;

import org.bukkit.Location;
import org.bukkit.World;

/** Gate short visual and acoustic rays before Paper can load chunks along them. */
public final class LoadedRay {
    private LoadedRay() {}

    public static boolean between(Location from, Location to) {
        World world = from.getWorld();
        if (world == null || world != to.getWorld()) return false;
        // Loaded endpoints do not imply loaded terrain between them. Cover rounding at chunk edges.
        int x0 = (int) Math.floor(Math.min(from.getX(), to.getX()) - .00001) >> 4;
        int x1 = (int) Math.floor(Math.max(from.getX(), to.getX()) + .00001) >> 4;
        int z0 = (int) Math.floor(Math.min(from.getZ(), to.getZ()) - .00001) >> 4;
        int z1 = (int) Math.floor(Math.max(from.getZ(), to.getZ()) + .00001) >> 4;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
            if (!world.isChunkLoaded(x, z)) return false;
        return true;
    }
}
