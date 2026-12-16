package org.duckcatmine.apocalypse.loot;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.Dispenser;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.economy.Trade;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroFurniture;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/** One free lot per click. SearchService owns the physical stock, refill clock and redstone guard. */
public final class MetroDispenser implements Listener {
    public enum Status { OK, FULL, EMPTY, BLOCKED }
    public record Delivery(Status status, ItemStack item, int remaining, long refillInMs) {}
    private static final Delivery BLOCKED = new Delivery(Status.BLOCKED, null, 0, 0);

    private final DuckCatApocalypse plugin;

    public MetroDispenser(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private boolean generated(Block block) {
        return block != null && block.getLocation().isChunkLoaded() && block.getType() == Material.DISPENSER
                && plugin.search().identify(block) == PlaceType.SUBLEVEL
                && plugin.placed().get(block) == null && !plugin.placed().unreadable(block);
    }

    private boolean station(Block block) {
        return block.getY() == Metro.FLOOR + 1 && generated(block) && MetroFurniture.dispenserAt(block) != null;
    }

    /** Main thread only, also used by the Paper test with a disposable inventory. */
    public Delivery dispense(Block machine, Inventory destination) {
        if (!generated(machine) || !(machine.getState(false) instanceof Dispenser tile)
                || tile.isLocked() || tile.getLootTable() != null) return BLOCKED;
        plugin.search().roll(machine);
        // A roll updates the tile through a snapshot. Read the resulting live inventory and timestamp together.
        if (!(machine.getState(false) instanceof Dispenser current)) return BLOCKED;
        Long rolled = current.getPersistentDataContainer().get(plugin.keys().searchRolled, PersistentDataType.LONG);
        if (rolled == null) return BLOCKED;
        long wait = Math.max(0, plugin.settings().search().refillMs() - (plugin.clock().now() - rolled));
        Inventory stock = current.getInventory();
        int first = -1, count = 0;
        for (int slot = 0; slot < stock.getSize(); slot++) {
            ItemStack stack = stock.getItem(slot);
            if (stack == null || stack.isEmpty()) continue;
            if (!ApocalypseConfig.RARE_ITEMS.contains("apocalypse:" + plugin.items().idOf(stack))) continue;
            if (first < 0) first = slot;
            count++;
        }
        if (first < 0) return stock.isEmpty() ? new Delivery(Status.EMPTY, null, 0, wait) : BLOCKED;
        ItemStack item = stock.getItem(first).clone();
        if (!Trade.fits(destination, item)) return new Delivery(Status.FULL, null, count, wait);
        // No view, task or second copy of the lot survives the interaction.
        ItemStack rejected = destination.addItem(item.clone()).get(0);
        stock.setItem(first, rejected);
        if (rejected != null) return new Delivery(Status.FULL, null, count, wait);
        return new Delivery(Status.OK, item, count - 1, wait);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        Block target = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || target == null
                || !plugin.scenario().isScenarioWorld(target.getWorld())) return;
        Block machine = MetroFurniture.dispenserAt(target);
        if (!generated(machine)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || player.getGameMode() == GameMode.SPECTATOR
                || !plugin.sessions().canAssist(player) || !player.getWorld().equals(machine.getWorld())) return;
        if (!plugin.teams().mayAlterClaim(player, machine)) {
            Text.warn(player, "Distributeur dans une base protégée.");
            return;
        }
        Delivery result = dispense(machine, player.getInventory());
        var at = machine.getLocation().add(.5, .5, .5);
        if (result.status() != Status.OK) player.playSound(at, Sound.BLOCK_DISPENSER_FAIL, .5f, .8f);
        switch (result.status()) {
            case OK -> {
                ItemStack item = result.item();
                String name = plugin.items().label(plugin.items().idOf(item));
                String stock = switch (result.remaining()) {
                    case 0 -> refill(result.refillInMs());
                    case 1 -> "1 lot restant";
                    default -> result.remaining() + " lots restants";
                };
                Text.good(player, "Reçu · " + item.getAmount() + " × " + name + " · " + stock);
                player.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, .45f, 1.65f);
                player.playSound(at, Sound.BLOCK_DISPENSER_DISPENSE, .7f, 1.1f);
            }
            case FULL -> Text.warn(player, "Inventaire plein. Libère une place pour retirer le lot.");
            case EMPTY -> Text.info(player, "Distributeur vide · " + refill(result.refillInMs()));
            case BLOCKED -> Text.warn(player, "Distributeur hors service.");
        }
    }

    private static String refill(long ms) {
        long seconds = Math.ceilDiv(ms, 1_000L);
        return "Réassort dans " + (seconds >= 60 ? seconds / 60 + " min " : "") + seconds % 60 + " s";
    }

    private boolean machineInventory(Inventory inventory) {
        return inventory.getType() == InventoryType.DISPENSER
                && inventory.getHolder(false) instanceof BlockInventoryHolder holder && station(holder.getBlock());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (machineInventory(event.getInventory())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransfer(InventoryMoveItemEvent event) {
        if (machineInventory(event.getSource()) || machineInventory(event.getDestination())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (station(event.getBlock())) event.setCancelled(true);
    }
}
