package org.duckcatmine.apocalypse.scenario.city;

import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.TripwireHook;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** The paired outlets behind each bypass window also work where the basin has silted up. */
public final class SewerTaps {
    private SewerTaps() {}

    public static Block basin(DuckCatApocalypse plugin, Block clicked) {
        var world = clicked.getWorld();
        int x = clicked.getX(), y = clicked.getY(), z = clicked.getZ();
        if ((y != SUBLEVEL_Y + 1 && y != SUBLEVEL_Y + 2) || !plugin.scenario().generatedCity()
                || !plugin.scenario().isScenarioWorld(world) || !world.isChunkLoaded(x >> 4, z >> 4)) return null;
        Block base = world.getBlockAt(x, SUBLEVEL_Y + 1, z);
        Block hook = base.getRelative(BlockFace.UP);
        if (!(hook.getBlockData() instanceof TripwireHook tap) || tap.isPowered() || tap.isAttached()
                || !matches(CityLayout.of(world), x, z, base.getType(), tap.getFacing())
                || base.getRelative(BlockFace.DOWN).getType() != Material.DEEPSLATE_TILES
                || !HomeRepairs.untouched(plugin, base) || !HomeRepairs.untouched(plugin, hook)) return null;
        return base;
    }

    /** SewerWorks.bypass rotates the two hooks at (5,3) and (9,3) into the same pair of offsets. */
    static boolean matches(CityLayout city, int x, int z, Material base, BlockFace facing) {
        for (var run : city.sewers().bypasses()) {
            int along = run.east() ? x - run.x() : z - run.z();
            int side = run.east() ? z - run.z() : x - run.x();
            if (Math.abs(along) != 2 || side != 6) continue;
            if (facing != (run.east() ? BlockFace.SOUTH : BlockFace.EAST)) return false;
            return (run.seed() & 8) != 0 ? base == Material.MOSSY_COBBLESTONE
                    : base == Material.CAULDRON || base == Material.WATER_CAULDRON;
        }
        return false;
    }
}
