package org.duckcatmine.apocalypse.loot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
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
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.economy.Trade;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroFurniture;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/** Each buyer sees a preview. The actual shared lots and refill clock stay in SearchService. */
public final class MetroDispenser implements Listener {
    public static final int PRICE = 8;

    private record Offer(int slot, ItemStack item, long rolledAt) {}
    private record Stock(List<Offer> offers, long refillInMs) {}

    private static final class Menu implements InventoryHolder {
        final Block machine;
        final UUID buyer;
        final String run;
        final Map<Integer, Offer> offers = new HashMap<>();
        final Inventory inventory = Bukkit.createInventory(this, 27,
                Component.text("Métro · " + PRICE + " $ le lot", NamedTextColor.DARK_AQUA));
        boolean confirming;

        Menu(Block machine, UUID buyer, String run) {
            this.machine = machine;
            this.buyer = buyer;
            this.run = run;
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final DuckCatApocalypse plugin;
    private final Trade trade;

    public MetroDispenser(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        this.trade = plugin.fixtures().trade();
    }

    private boolean generated(Block block) {
        return block != null && block.getLocation().isChunkLoaded() && block.getType() == Material.DISPENSER
                && plugin.search().identify(block) == PlaceType.SUBLEVEL
                && plugin.placed().get(block) == null && !plugin.placed().unreadable(block);
    }

    private boolean station(Block block) {
        return block.getY() == Metro.FLOOR + 1 && generated(block) && MetroFurniture.dispenserAt(block) != null;
    }

    private boolean canSell(Block machine) {
        return generated(machine) && machine.getState(false) instanceof Dispenser tile
                && !tile.isLocked() && tile.getLootTable() == null;
    }

    private Stock stock(Block machine) {
        if (!canSell(machine)) return null;
        plugin.search().roll(machine);
        // Roll writes a tile snapshot. Only the new live inventory may be used for offers.
        if (!(machine.getState(false) instanceof Dispenser current)) return null;
        Long rolled = current.getPersistentDataContainer().get(plugin.keys().searchRolled, PersistentDataType.LONG);
        if (rolled == null) return null;
        Inventory stock = current.getInventory();
        List<Offer> offers = new ArrayList<>();
        for (int slot = 0; slot < stock.getSize(); slot++) {
            ItemStack stack = stock.getItem(slot);
            if (stack == null || stack.isEmpty()) continue;
            if (ApocalypseConfig.RARE_ITEMS.contains("apocalypse:" + plugin.items().idOf(stack)))
                offers.add(new Offer(slot, stack.clone(), rolled));
        }
        if (offers.isEmpty() && !stock.isEmpty()) return null;
        return new Stock(offers, Math.max(0, plugin.settings().search().refillMs() - (plugin.clock().now() - rolled)));
    }

    /** One slot is one lot, regardless of stack size. A refill invalidates even an identical replacement. */
    private Trade.Result buy(Block machine, Inventory buyer, Offer offer) {
        if (!canSell(machine) || plugin.search().roll(machine)
                || !(machine.getState(false) instanceof Dispenser current)) return Trade.Result.SOLD_OUT;
        Long rolled = current.getPersistentDataContainer().get(plugin.keys().searchRolled, PersistentDataType.LONG);
        if (rolled == null || rolled != offer.rolledAt()) return Trade.Result.SOLD_OUT;
        Inventory stock = current.getInventory();
        return trade.buy(buyer, offer.item().clone(), PRICE,
                () -> offer.item().equals(stock.getItem(offer.slot())) ? 1 : 0,
                left -> stock.setItem(offer.slot(), null));
    }

    private boolean canUse(Player player, Block machine) {
        if (!plugin.sessions().canAssist(player) || player.getGameMode() == GameMode.SPECTATOR
                || player.getWorld() != machine.getWorld() || !station(machine)
                || player.getLocation().distanceSquared(machine.getLocation().add(.5, .5, .5)) > 36) return false;
        if (!plugin.teams().mayAlterClaim(player, machine)) {
            Text.warn(player, "Distributeur dans une base protégée.");
            return false;
        }
        if (!plugin.settings().economy().enabled() || plugin.fixtures().powerOffAt(machine.getX(), machine.getZ())) {
            Text.warn(player, "Distributeur hors service · aucun débit.");
            return false;
        }
        return true;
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
        if (event.getHand() != EquipmentSlot.HAND || !canUse(player, machine)) return;
        Stock stock = stock(machine);
        if (stock == null) {
            Text.warn(player, "Distributeur hors service.");
        } else if (stock.offers().isEmpty()) {
            Text.info(player, "Distributeur vide · " + refill(stock.refillInMs()));
        } else {
            Menu menu = new Menu(machine, player.getUniqueId(), plugin.sessions().runOf(player));
            render(menu, stock, trade.balance(player.getInventory()));
            player.openInventory(menu.inventory);
        }
    }

    private void render(Menu menu, Stock stock, int balance) {
        int size = stock.offers().size();
        for (int i = 0; i < size; i++) {
            Offer offer = stock.offers().get(i);
            // Spread up to nine offers across the middle row.
            int slot = 9 + (2 * i + 1) * 9 / (2 * size);
            menu.offers.put(slot, offer);
            ItemStack icon = offer.item().clone();
            icon.editMeta(meta -> {
                meta.getPersistentDataContainer().remove(plugin.keys().item);
                var lore = new ArrayList<Component>();
                lore.add(Component.text("Clic gauche · Acheter ce lot pour " + PRICE + " $", NamedTextColor.GOLD));
                if (meta.hasLore()) lore.addAll(meta.lore());
                meta.lore(lore);
            });
            menu.inventory.setItem(slot, icon);
        }
        ItemStack wallet = ItemStack.of(Material.PAPER);
        wallet.editMeta(meta -> meta.displayName(Component.text(
                "Tes billets · " + balance + " $", NamedTextColor.GREEN)));
        menu.inventory.setItem(22, wallet);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        event.setCancelled(true);
        if (menu.confirming || event.getClick() != ClickType.LEFT || !event.getCursor().isEmpty()
                || !event.getWhoClicked().getUniqueId().equals(menu.buyer)) return;
        Offer offer = menu.offers.get(event.getRawSlot());
        if (offer == null) return;
        // Wait for Bukkit to discard the click. No second packet can buy a different lot from this view.
        menu.confirming = true;
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(menu.buyer);
            if (player == null || player.getOpenInventory().getTopInventory().getHolder(false) != menu) return;
            if (!menu.run.equals(plugin.sessions().runOf(player)) || !canUse(player, menu.machine)) {
                player.closeInventory();
                return;
            }
            Trade.Result result = buy(menu.machine, player.getInventory(), offer);
            player.closeInventory();
            var at = menu.machine.getLocation().add(.5, .5, .5);
            if (result != Trade.Result.OK) player.playSound(at, Sound.BLOCK_DISPENSER_FAIL, .5f, .8f);
            switch (result) {
                case OK -> {
                    String name = plugin.items().label(plugin.items().idOf(offer.item()));
                    Text.good(player, "Achat · " + offer.item().getAmount() + " × " + name + " · " + PRICE + " $ payés.");
                    player.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, .45f, 1.65f);
                    player.playSound(at, Sound.BLOCK_DISPENSER_DISPENSE, .7f, 1.1f);
                }
                case BROKE -> Text.warn(player, "Solde insuffisant · il faut " + PRICE + " $ pour ce lot.");
                case FULL -> Text.warn(player, "Inventaire plein · aucun débit.");
                case SOLD_OUT -> Text.info(player, "Ce lot n’est plus disponible. Consulte le nouveau stock · aucun débit.");
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
    }

    /** Paper probe, only on the marked temporary dispenser created by SelfTest. */
    public String selfTest(Block machine) {
        var table = plugin.settings().place(PlaceType.SUBLEVEL.id());
        Stock first = stock(machine);
        if (first == null || first.offers().size() < table.rollsMin() || first.offers().size() > table.rollsMax())
            throw new IllegalStateException("Stock initial incorrect");
        Inventory bag = Bukkit.createInventory(null, 9);
        Inventory other = Bukkit.createInventory(null, 9);
        trade.pay(other, PRICE - 1);
        trade.pay(bag, PRICE + 1);
        for (int i = 1; i < bag.getSize(); i++) bag.setItem(i, ItemStack.of(Material.STONE, 64));
        Menu preview = new Menu(machine, UUID.randomUUID(), "test");
        render(preview, first, trade.balance(bag));
        if (preview.offers.size() != first.offers().size() || preview.inventory.getItem(22) == null)
            throw new IllegalStateException("Menu incomplet");
        for (int slot : preview.offers.keySet()) {
            ItemStack icon = preview.inventory.getItem(slot);
            if (icon == null || plugin.items().idOf(icon) != null)
                throw new IllegalStateException("Aperçu absent ou utilisable comme objet réel");
        }
        Offer selected = first.offers().getLast();
        if (buy(machine, bag, selected) != Trade.Result.FULL || trade.balance(bag) != PRICE + 1
                || buy(machine, other, selected) != Trade.Result.BROKE || trade.balance(other) != PRICE - 1
                || !stock(machine).offers().equals(first.offers())) throw new IllegalStateException("Débit ou retrait sans vente");
        trade.pay(other, 1);
        for (Offer lot : first.offers().reversed()) {
            bag.clear();
            trade.pay(bag, PRICE);
            if (buy(machine, bag, lot) != Trade.Result.OK || trade.balance(bag) != 0 || !lot.item().equals(bag.getItem(0))
                    || buy(machine, other, lot) != Trade.Result.SOLD_OUT || trade.balance(other) != PRICE)
                throw new IllegalStateException("Vente concurrente ou lot rare incorrect");
        }
        Stock empty = stock(machine);
        if (empty == null || !empty.offers().isEmpty() || empty.refillInMs() <= 0)
            throw new IllegalStateException("Stock épuisé non respecté");
        plugin.search().age(machine, plugin.settings().search().refillMs() + 1);
        if (buy(machine, other, selected) != Trade.Result.SOLD_OUT || trade.balance(other) != PRICE)
            throw new IllegalStateException("Ancienne offre débitée après réassort");
        if (buy(machine, other, stock(machine).offers().getFirst()) != Trade.Result.OK || trade.balance(other) != 0)
            throw new IllegalStateException("Achat impossible après réassort");
        return first.offers().size() + " lots à " + PRICE + " $, sac plein, solde, concurrence et réassort vérifiés";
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
