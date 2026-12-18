package org.duckcatmine.apocalypse.scenario.city;

import static org.bukkit.persistence.PersistentDataType.BYTE;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;
import static org.duckcatmine.apocalypse.scenario.city.SewerGrid.WATER_EDGE;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.SewerGrid.Run;

/** Convert the old outer bank once, from the sewer visit tick. Never rebuild a filled-in channel. */
final class SewerChannels {
    private SewerChannels() {}

    static void visit(DuckCatApocalypse plugin, World world, SewerGrid grid, int cx, int cz) {
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            var runs = grid.channels(x, z);
            if (runs.isEmpty() || !world.isChunkLoaded(x, z)) continue;
            var data = world.getChunkAt(x, z).getPersistentDataContainer();
            if (data.has(Keys.SEWER_CHANNEL) || !claimsLoaded(world, x, z)) continue;
            boolean complete = true;
            for (var r : runs) {
                int first = r.chunkStart(x, z);
                for (int a = Math.max(first, r.start()); a <= Math.min(first + 15, r.end()); a++)
                    if (r.wet(a) && !upgrade(plugin, world, r, a)) complete = false;
            }
            if (complete) data.set(Keys.SEWER_CHANNEL, BYTE, (byte) 1);
        }
    }

    private static boolean claimsLoaded(World world, int cx, int cz) {
        int n = (PlacedBlocks.CLAIM_RADIUS + 15) / 16;
        for (int x = cx - n; x <= cx + n; x++) for (int z = cz - n; z <= cz + n; z++)
            if (!world.isChunkLoaded(x, z)) return false;
        return true;
    }

    /** Skip changes permanently, except when a survivor is standing on the tile. */
    private static boolean upgrade(DuckCatApocalypse plugin, World world, Run r, int a) {
        int x = r.wx(a, WATER_EDGE), z = r.wz(a, WATER_EDGE);
        var tile = world.getBlockAt(x, SUBLEVEL_Y, z);
        if (tile.getType() != Material.DEEPSLATE_TILES) return true;
        var bed = tile.getRelative(0, -1, 0);
        var source = world.getBlockAt(r.wx(a, -1), SUBLEVEL_Y, r.wz(a, -1));
        if (bed.getType() != Material.STONE || source.getType() != Material.WATER
                || !(source.getBlockData() instanceof Levelled water) || water.getLevel() != 0
                || source.getRelative(0, -1, 0).getType() != Material.MOSSY_STONE_BRICKS
                || tile.getRelative(0, 4, 0).getType() != Material.DEEPSLATE_BRICKS
                || !tile.getRelative(0, 1, 0).isEmpty() || !tile.getRelative(0, 2, 0).isEmpty()
                || world.getBlockAt(r.wx(a, -3), SUBLEVEL_Y, r.wz(a, -3)).getType() != Material.DEEPSLATE_BRICKS
                || world.getBlockAt(r.wx(a, 0), SUBLEVEL_Y, r.wz(a, 0)).getType() != Material.POLISHED_DEEPSLATE
                || !sealed(world, r, a - 1) || !sealed(world, r, a + 1)
                || !world.getWorldBorder().isInside(tile.getLocation())
                || plugin.renovator().protectedArea(world, x, z)
                || !plugin.placed().claimsAt(tile.getLocation()).isEmpty()
                || !HomeRepairs.untouched(plugin, bed) || !HomeRepairs.untouched(plugin, tile)
                || !HomeRepairs.untouched(plugin, source)) return true;
        var space = new BoundingBox(x, SUBLEVEL_Y, z, x + 1, SUBLEVEL_Y + 2, z + 1);
        for (var player : world.getPlayers()) if (player.getBoundingBox().overlaps(space)) return false;
        bed.setType(Material.MOSSY_STONE_BRICKS, false);
        tile.setType(Material.WATER, false);
        return true;
    }

    private static boolean sealed(World world, Run r, int a) {
        Block side = world.getBlockAt(r.wx(a, WATER_EDGE), SUBLEVEL_Y, r.wz(a, WATER_EDGE));
        return side.getType().isOccluding() || side.getType() == Material.WATER
                && side.getRelative(0, -1, 0).getType() == Material.MOSSY_STONE_BRICKS;
    }
}
