package org.duckcatmine.apocalypse.survival;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.TileState;
import org.bukkit.inventory.InventoryHolder;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Shared placement rules for airdrops and map caches. Never replace a block or attach to another chest. */
final class FieldChest {
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST);

    private FieldChest() {}

    static boolean available(DuckCatApocalypse plugin, Location at) {
        var world = at.getWorld();
        if (!plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(world)
                || plugin.renovator().protectedArea(world, at.getBlockX(), at.getBlockZ())
                || !plugin.placed().claimsAt(at).isEmpty()) return false;
        Block block = at.getBlock();
        if (!block.getType().isAir() || !block.getRelative(BlockFace.UP).getType().isAir()
                || block.getRelative(BlockFace.DOWN).getState(false) instanceof TileState) return false;
        for (BlockFace face : SIDES) {
            int x = block.getX() + face.getModX(), z = block.getZ() + face.getModZ();
            if (!world.isChunkLoaded(x >> 4, z >> 4) || block.getRelative(face).getType() == Material.CHEST) return false;
        }
        return true;
    }

    /** A player can add a second chest after delivery. Only the marked half belongs to the event. */
    static List<Chest> halves(InventoryHolder holder) {
        if (holder instanceof Chest chest) return List.of(chest);
        if (holder instanceof DoubleChest pair && pair.getLeftSide() instanceof Chest left && pair.getRightSide() instanceof Chest right)
            return List.of(left, right);
        return List.of();
    }
}
