package org.duckcatmine.apocalypse.core;

import org.bukkit.Location;
import org.bukkit.entity.Mob;
import org.bukkit.util.BoundingBox;

/** Short displacements around moving displays, without crossing masonry or loading neighbouring chunks. */
public final class MobClearance {
    private MobClearance() {}

    public static boolean clear(Mob mob, Location at, boolean stepUp) {
        var world = mob.getWorld();
        if (at.getWorld() != world || mob.getLocation().distanceSquared(at) > 6.25
                || !world.getWorldBorder().isInside(at)) return false;
        double r = mob.getWidth() * .5;
        var start = mob.getBoundingBox();
        var target = new BoundingBox(at.getX() - r, at.getY(), at.getZ() - r,
                at.getX() + r, at.getY() + mob.getHeight(), at.getZ() + r);
        var swept = target.union(start);
        for (int x = (int) Math.floor(swept.getMinX()) >> 4; x <= (int) Math.floor(swept.getMaxX()) >> 4; x++)
            for (int z = (int) Math.floor(swept.getMinZ()) >> 4; z <= (int) Math.floor(swept.getMaxZ()) >> 4; z++)
                if (!world.isChunkLoaded(x, z)) return false;
        // A straight diagonal from a recessed rail would cut through the platform's vertical face.
        if (stepUp && at.getY() > start.getMinY()) {
            double rise = at.getY() - start.getMinY();
            if (rise > 1.01 || mob.wouldCollideUsing(start.expand(0, 0, 0, 0, rise, 0))) return false;
            swept.expand(0, -rise, 0, 0, 0, 0);
        }
        return !mob.wouldCollideUsing(swept);
    }
}
