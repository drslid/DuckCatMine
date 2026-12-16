package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;

/** Separate the wet ditch from a two-wide dry path. Every segment is sealed at both ends. */
public final class Sewers {
    private Sewers() {}

    private static boolean east(InteriorSite site) {
        return site.maxX() - site.minX() > site.maxZ() - site.minZ();
    }

    private static boolean drain(InteriorSite site) {
        return site != null && site.kind().equals("gallery")
                && Math.max(site.maxX() - site.minX(), site.maxZ() - site.minZ()) >= 5;
    }

    static boolean channel(InteriorSite site, int x, int z) {
        if (!drain(site)) return false;
        return east(site) ? z == site.minZ() && x > site.minX() && x < site.maxX()
                : x == site.minX() && z > site.minZ() && z < site.maxZ();
    }

    /** A pre-sewer chunk must not contaminate a survivor's own cistern on the same level. */
    public static boolean contaminated(Block block) {
        if (block.getY() != CityLayout.SUBLEVEL_Y || block.getType() != Material.WATER) return false;
        int x = block.getX(), y = block.getY(), z = block.getZ();
        var city = CityLayout.of(block.getWorld());
        return (channel(city.interiorAt(x, y + 1, z), x, z) || city.sewers().water(x, z))
                && block.getRelative(0, -1, 0).getType() == Material.MOSSY_STONE_BRICKS
                && block.getRelative(0, 4, 0).getType() == Material.DEEPSLATE_BRICKS;
    }

    static void render(Canvas out, InteriorSite site) {
        if (!drain(site)) return;
        int y = site.floorY();
        boolean east = east(site);
        int dx = east ? 1 : 0, dz = east ? 0 : 1;
        int x = site.minX() + dx, z = site.minZ() + dz;
        int endX = site.maxX() - dx - 2 * dz, endZ = site.maxZ() - dz - 2 * dx;
        out.fill(x, y - 1, z, endX, y - 1, endZ, B.of(Material.MOSSY_STONE_BRICKS));
        out.fill(x, y, z, endX, y, endZ, B.WATER);
        // Keep the centre strip free for pathfinding, bridges and ambushes.
        out.fill(x + 2 * dz, y, z + 2 * dx, site.maxX() - dx, y, site.maxZ() - dz,
                B.of(Material.WAXED_WEATHERED_COPPER_GRATE));
        out.set(x - dx, y, z - dz, B.of(Material.WAXED_CUT_COPPER));
        out.set(endX + dx, y, endZ + dz, B.of(Material.WAXED_CUT_COPPER));
    }

    /** Check the finished assembly. Water must not escape through a turn or a stair opening. */
    static int verify(BlueprintCanvas plan, InteriorSite site) {
        int count = 0, y = site.floorY();
        if (!drain(site)) return count;
        for (int x = site.minX(); x <= site.maxX(); x++) for (int z = site.minZ(); z <= site.maxZ(); z++) {
            if (!channel(site, x, z)) continue;
            var at = new Pos(x, y, z);
            if (!B.WATER.equals(plan.blocks.get(at))
                    || plan.blocks.get(new Pos(x, y - 1, z)).getMaterial() != Material.MOSSY_STONE_BRICKS
                    || plan.blocks.get(new Pos(x, y + 4, z)).getMaterial() != Material.DEEPSLATE_BRICKS)
                throw new IllegalStateException("Canal contaminé incomplet " + at);
            for (var side : new Pos[]{new Pos(x + 1, y, z), new Pos(x - 1, y, z),
                    new Pos(x, y, z + 1), new Pos(x, y, z - 1)}) {
                if (!channel(site, side.x(), side.z()) && !plan.blocks.getOrDefault(side, B.AIR).getMaterial().isOccluding())
                    throw new IllegalStateException("Canal ouvert " + side);
            }
            int gx = east(site) ? x : x + 2, gz = east(site) ? z + 2 : z;
            if (plan.blocks.get(new Pos(gx, y, gz)).getMaterial() != Material.WAXED_WEATHERED_COPPER_GRATE
                    || !plan.blocks.get(new Pos(gx, y + 1, gz)).getMaterial().isAir()
                    || !plan.blocks.get(new Pos(gx, y + 2, gz)).getMaterial().isAir())
                throw new IllegalStateException("Passerelle d’égout obstruée " + at);
            count++;
        }
        return count;
    }
}
