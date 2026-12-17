package org.duckcatmine.apocalypse.economy;

import java.util.SplittableRandom;
import java.util.function.Predicate;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.data.type.Slab;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.Terrain;

/** One opportunity per urban chunk. Roads without a parking bay can also receive a vending machine. */
final class StreetPlacement {
    static final int Y = Terrain.CITY_Y + 1;
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    private StreetPlacement() {}

    record Site(int x, int z, int dx, int dz) {}

    static boolean urban(int cx, int cz) {
        int edge = CityLayout.CITY_EDGE >> 4;
        return cx >= -edge - 1 && cx <= edge && cz >= -edge - 1 && cz <= edge;
    }

    /** Beacon claims extend 12 blocks, but are only indexed while their owning chunk is loaded. */
    static boolean ready(World world, int cx, int cz) {
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int z = cz - 1; z <= cz + 1; z++)
                if (!world.isChunkLoaded(x, z)) return false;
        return true;
    }

    static Site find(CityLayout city, long seed, int cx, int cz, Predicate<Site> available) {
        if (!urban(cx, cz)) return null;
        int x0 = cx << 4, z0 = cz << 4;
        int chance = switch (city.sectorAt(x0 + 8, z0 + 8)) {
            case DOWNTOWN, MEDICAL -> 48;
            case INDUSTRIAL -> 39;
            case RESIDENTIAL -> 30;
            case OUTSKIRTS -> 20;
            default -> 0;
        };
        var rng = new SplittableRandom(seed + 341873128712L * cx + 132897987541L * cz);
        if (rng.nextInt(100) >= chance) return null;
        // An odd stride visits each column at most once. Leave the two-column margin for the approach.
        int start = rng.nextInt(256), stride = rng.nextInt(128) * 2 + 1;
        for (int i = 0; i < 256; i++) {
            int column = (start + i * stride) & 255;
            int u = column & 15, v = column >> 4;
            if (u < 2 || u > 13 || v < 2 || v > 13) continue;
            Site site = pavement(city, x0 + u, z0 + v);
            if (site != null && available.test(site)) return site;
        }
        return null;
    }

    /** Ground plan only. The inner row faces the kerb, then the roadway, including on curved streets. */
    static Site pavement(CityLayout city, int x, int z) {
        if (!city.isStreet(x, z) || city.roadway(x, z)) return null;
        int half = CityLayout.CELL / 2;
        int rx = Math.abs(Math.floorMod(x, CityLayout.CELL) - half);
        int rz = Math.abs(Math.floorMod(z, CityLayout.CELL) - half);
        if (Math.max(rx, rz) < 10 || !city.openGround(x, z)) return null;
        for (int i = 0; i < 4; i++) {
            if (city.roadway(x + DX[i], z + DZ[i]) || Metro.entrance(x + DX[i], z + DZ[i])) return null;
        }
        if (Metro.entrance(x, z)) return null;
        for (int i = 0; i < 4; i++) {
            int dx = DX[i], dz = DZ[i];
            if (city.isStreet(x + dx, z + dz) && city.roadway(x + 2 * dx, z + 2 * dz))
                return new Site(x, z, dx, dz);
        }
        return null;
    }

    /** Leave the full kerb beside the machine walkable and the approaches to doors and hatches open. */
    static boolean clear(DuckCatApocalypse plugin, World world, Site site) {
        int x = site.x(), z = site.z(), dx = site.dx(), dz = site.dz();
        if (plugin.renovator().protectedArea(world, x, z)) return false;
        var at = world.getBlockAt(x, Y, z).getLocation();
        if (!world.getWorldBorder().isInside(at) || !plugin.placed().claimsAt(at).isEmpty()) return false;
        for (int h = -1; h <= 2; h++) {
            var block = world.getBlockAt(x, Y + h, z);
            if (h >= 0 && !block.isEmpty() || plugin.placed().get(block) != null || plugin.placed().unreadable(block)
                    || plugin.siege().hasDamage(block)) return false;
        }
        for (int side = -1; side <= 1; side++) {
            int ax = x + side * dz, az = z + side * dx;
            if (CityLayout.sewerCover(world.getType(ax, Y - 1, az))
                    || !world.getType(ax, Y, az).isAir() || !world.getType(ax, Y + 1, az).isAir()) return false;
            var curb = world.getBlockAt(ax + dx, Y, az + dz);
            var support = world.getType(ax + dx, Y - 1, az + dz);
            if (!support.isSolid() || CityLayout.sewerCover(support)
                    || !(curb.isEmpty() || curb.getBlockData() instanceof Slab slab && slab.getType() == Slab.Type.BOTTOM)
                    || !world.getType(ax + dx, Y + 1, az + dz).isAir()
                    || !world.getType(ax + dx, Y + 2, az + dz).isAir()) return false;
            for (int step = 1; step <= 12; step++) {
                var kind = world.getType(ax - dx * step, Y, az - dz * step);
                if (Tag.DOORS.isTagged(kind) || Tag.FENCE_GATES.isTagged(kind)) return false;
            }
        }
        return world.getNearbyEntities(new BoundingBox(x, Y, z, x + 1, Y + 2, z + 1)).isEmpty();
    }
}
