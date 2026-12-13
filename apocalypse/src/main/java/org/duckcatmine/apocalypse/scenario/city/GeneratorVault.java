package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.block.Block;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;

/** One native barrel. No mirror inventory or transfer on unload, disconnect, death or power loss. */
public final class GeneratorVault implements Listener {
    private final BuildingGenerators generators;

    public GeneratorVault(BuildingGenerators generators) { this.generators = generators; }

    private Block core(Inventory inventory) {
        if (!(inventory.getHolder(false) instanceof BlockInventoryHolder holder)) return null;
        Block block = holder.getBlock();
        return block.getLocation().isChunkLoaded() && generators.isGenerator(block) ? block : null;
    }

    private boolean denied(Inventory inventory, HumanEntity who) {
        Block block = core(inventory);
        return block != null && (!(who instanceof Player player) || !generators.mayOpen(player, block));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (denied(event.getInventory(), event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (denied(event.getView().getTopInventory(), event.getWhoClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (denied(event.getView().getTopInventory(), event.getWhoClicked())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransfer(InventoryMoveItemEvent event) {
        if (core(event.getSource()) != null || core(event.getDestination()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (generators.isGenerator(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        if (generators.isGenerator(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlast(EntityExplodeEvent event) { event.blockList().removeIf(generators::isGenerator); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlast(BlockExplodeEvent event) { event.blockList().removeIf(generators::isGenerator); }
}
