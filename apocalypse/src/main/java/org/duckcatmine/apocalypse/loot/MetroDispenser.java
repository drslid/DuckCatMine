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
import org.bukkit.Location;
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
import org.duckcatmine.apocalypse.economy.FixtureService.Shop;
import org.duckcatmine.apocalypse.economy.Trade;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroFurniture;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/** Each buyer sees a preview. The actual shared lots and refill clock stay in SearchService. */
public final class MetroDispenser implements Listener {
    public static final int PRICE = 8;

    private record Offer(int slot, ItemStack item, long rolledAt, int price) {}
    private record Stock(List<Offer> offers, long refillInMs) {}

    private static final class Menu implements InventoryHolder {
        final Block machine;
        final UUID buyer;
        final String run;
        final Map<Integer, Offer> offers = new HashMap<>();
        final MetroMarket market;
        final Inventory inventory;
        boolean confirming;

        Menu(Block machine, UUID buyer, String run, MetroMarket market) {
            this.market = market;
            inventory = Bukkit.createInventory(this, 27,
                    Component.text("Métro · " + market.title() + " · " + market.priceLabel(), NamedTextColor.DARK_AQUA));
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

    private static boolean generated(DuckCatApocalypse plugin, Block block) {
        return block != null && block.getLocation().isChunkLoaded() && block.getType() == Material.DISPENSER
                && plugin.search().identify(block) == PlaceType.SUBLEVEL
                && plugin.placed().get(block) == null && !plugin.placed().unreadable(block);
    }

    private boolean station(Block block) {
        return block.getY() == Metro.FLOOR + 1 && generated(plugin, block) && MetroFurniture.dispenserAt(block) != null;
    }

    private static boolean canSell(DuckCatApocalypse plugin, Block machine) {
        return generated(plugin, machine) && machine.getState(false) instanceof Dispenser tile
                && !tile.isLocked() && tile.getLootTable() == null;
    }

    /** GPS preview only. Never load a station or start a refill clock on behalf of a passer-by. */
    public static List<Shop> shops(DuckCatApocalypse plugin, Location origin, double radius) {
        var world = origin.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.settings().economy().enabled()) return List.of();
        List<Shop> result = new ArrayList<>();
        for (var outlet : MetroFurniture.supplies()) {
            int x = outlet.x(), z = outlet.z();
            double dx = x + .5 - origin.getX(), dz = z + .5 - origin.getZ();
            if (dx * dx + dz * dz > radius * radius || !world.isChunkLoaded(x >> 4, z >> 4)
                    || plugin.fixtures().powerOffAt(x, z)) continue;
            Block machine = world.getBlockAt(x, Metro.FLOOR + 1, z);
            if (!canSell(plugin, machine)) continue;
            var market = outlet.market();
            var prices = preview(plugin, (Dispenser) machine.getState(false), market);
            if (!prices.isEmpty()) result.add(new Shop(machine.getLocation().add(.5, .5, .5),
                    "Métro · " + market.title(), market.color(), prices));
        }
        return result;
    }

    private static Map<String, Integer> preview(DuckCatApocalypse plugin, Dispenser tile, MetroMarket market) {
        var prices = new HashMap<String, Integer>();
        Long rolled = tile.getPersistentDataContainer().get(plugin.keys().searchRolled, PersistentDataType.LONG);
        if (rolled == null || plugin.clock().now() - rolled >= plugin.settings().search().refillMs()) {
            for (var product : market.products()) prices.put(product.item(), product.price());
        } else {
            for (ItemStack item : tile.getInventory().getContents()) {
                if (item == null || item.getAmount() != 1) continue;
                String id = plugin.items().idOf(item);
                int price = market.price(id);
                if (price > 0) prices.put(id, price);
            }
        }
        return Map.copyOf(prices);
    }

    private Stock stock(Block machine, MetroMarket market) {
        if (!canSell(plugin, machine)) return null;
        plugin.search().roll(machine, market);
        // Roll writes a tile snapshot. Only the new live inventory may be used for offers.
        if (!(machine.getState(false) instanceof Dispenser current)) return null;
        Long rolled = current.getPersistentDataContainer().get(plugin.keys().searchRolled, PersistentDataType.LONG);
        if (rolled == null) return null;
        Inventory stock = current.getInventory();
        List<Offer> offers = new ArrayList<>();
        for (int slot = 0; slot < stock.getSize(); slot++) {
            ItemStack stack = stock.getItem(slot);
            if (stack == null || stack.isEmpty()) continue;
            int price = market.price(plugin.items().idOf(stack));
            if (price > 0 && (market == MetroMarket.RARE || stack.getAmount() == 1))
                offers.add(new Offer(slot, stack.clone(), rolled, price));
        }
        if (offers.isEmpty() && !stock.isEmpty()) return null;
        return new Stock(offers, Math.max(0, plugin.settings().search().refillMs() - (plugin.clock().now() - rolled)));
    }

    /** One slot is one lot, regardless of stack size. A refill invalidates even an identical replacement. */
    private Trade.Result buy(Block machine, MetroMarket market, Inventory buyer, Offer offer) {
        if (!canSell(plugin, machine) || market.price(plugin.items().idOf(offer.item())) != offer.price()
                || plugin.search().roll(machine, market)
                || !(machine.getState(false) instanceof Dispenser current)) return Trade.Result.SOLD_OUT;
        Long rolled = current.getPersistentDataContainer().get(plugin.keys().searchRolled, PersistentDataType.LONG);
        if (rolled == null || rolled != offer.rolledAt()) return Trade.Result.SOLD_OUT;
        Inventory stock = current.getInventory();
        return trade.buy(buyer, offer.item().clone(), offer.price(),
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
        if (!generated(plugin, machine)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !canUse(player, machine)) return;
        MetroMarket market = MetroFurniture.marketAt(machine.getX(), machine.getZ());
        if (market == null) return;
        Stock stock = stock(machine, market);
        if (stock == null) {
            Text.warn(player, "Distributeur hors service.");
        } else if (stock.offers().isEmpty()) {
            Text.info(player, "Distributeur vide · " + refill(stock.refillInMs()));
        } else {
            Menu menu = new Menu(machine, player.getUniqueId(), plugin.sessions().runOf(player), market);
            render(menu, stock, trade.balance(player.getInventory()));
            player.openInventory(menu.inventory);
        }
    }

    private void render(Menu menu, Stock stock, int balance) {
        // Supplies share one button per product. Rare lots keep their individual quantities and variants.
        List<Offer> choices = new ArrayList<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Offer lot : stock.offers()) {
            if (menu.market == MetroMarket.RARE || counts.merge(plugin.items().idOf(lot.item()), 1, Integer::sum) == 1)
                choices.add(lot);
        }
        int size = choices.size();
        for (int i = 0; i < size; i++) {
            Offer offer = choices.get(i);
            // Spread up to nine offers across the middle row.
            int slot = 9 + (2 * i + 1) * 9 / (2 * size);
            menu.offers.put(slot, offer);
            ItemStack icon = offer.item().clone();
            icon.editMeta(meta -> {
                meta.getPersistentDataContainer().remove(plugin.keys().item);
                var lore = new ArrayList<Component>();
                lore.add(Component.text("Clic gauche · Acheter pour " + offer.price() + " $",
                        balance >= offer.price() ? NamedTextColor.GOLD : NamedTextColor.RED));
                if (menu.market != MetroMarket.RARE)
                    lore.add(Component.text("En stock · " + counts.get(plugin.items().idOf(offer.item())), NamedTextColor.AQUA));
                if (meta.hasLore()) lore.addAll(meta.lore());
                meta.lore(lore);
            });
            menu.inventory.setItem(slot, icon);
        }
        ItemStack wallet = ItemStack.of(Material.GOLD_NUGGET);
        wallet.editMeta(meta -> meta.displayName(Component.text(
                "Tes pièces · " + balance + " $", NamedTextColor.GREEN)));
        menu.inventory.setItem(22, wallet);
        ItemStack timer = ItemStack.of(Material.CLOCK);
        timer.editMeta(meta -> meta.displayName(Component.text(refill(stock.refillInMs()), NamedTextColor.YELLOW)));
        menu.inventory.setItem(26, timer);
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
            if (!menu.run.equals(plugin.sessions().runOf(player)) || !canUse(player, menu.machine)
                    || menu.market != MetroFurniture.marketAt(menu.machine.getX(), menu.machine.getZ())) {
                player.closeInventory();
                return;
            }
            Trade.Result result = buy(menu.machine, menu.market, player.getInventory(), offer);
            player.closeInventory();
            var at = menu.machine.getLocation().add(.5, .5, .5);
            if (result != Trade.Result.OK) player.playSound(at, Sound.BLOCK_DISPENSER_FAIL, .5f, .8f);
            switch (result) {
                case OK -> {
                    String name = plugin.items().label(plugin.items().idOf(offer.item()));
                    Text.good(player, "Achat · " + offer.item().getAmount() + " × " + name + " · " + offer.price() + " $ payés.");
                    player.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, .45f, 1.65f);
                    player.playSound(at, Sound.BLOCK_DISPENSER_DISPENSE, .7f, 1.1f);
                }
                case BROKE -> Text.warn(player, "Solde insuffisant · il faut " + offer.price() + " $ pour cet achat.");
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
        Stock first = stock(machine, MetroMarket.RARE);
        if (first == null || first.offers().size() < table.rollsMin() || first.offers().size() > table.rollsMax())
            throw new IllegalStateException("Stock initial incorrect");
        Inventory bag = Bukkit.createInventory(null, 9);
        Inventory other = Bukkit.createInventory(null, 9);
        trade.pay(other, PRICE - 1);
        trade.pay(bag, PRICE + 1);
        for (int i = 1; i < bag.getSize(); i++) bag.setItem(i, ItemStack.of(Material.STONE, 64));
        Menu preview = new Menu(machine, UUID.randomUUID(), "test", MetroMarket.RARE);
        render(preview, first, trade.balance(bag));
        if (preview.offers.size() != first.offers().size() || preview.inventory.getItem(22) == null)
            throw new IllegalStateException("Menu incomplet");
        for (int slot : preview.offers.keySet()) {
            ItemStack icon = preview.inventory.getItem(slot);
            if (icon == null || plugin.items().idOf(icon) != null)
                throw new IllegalStateException("Aperçu absent ou utilisable comme objet réel");
        }
        Offer selected = first.offers().getLast();
        if (buy(machine, MetroMarket.RARE, bag, selected) != Trade.Result.FULL || trade.balance(bag) != PRICE + 1
                || buy(machine, MetroMarket.RARE, other, selected) != Trade.Result.BROKE || trade.balance(other) != PRICE - 1
                || !stock(machine, MetroMarket.RARE).offers().equals(first.offers())) throw new IllegalStateException("Débit ou retrait sans vente");
        trade.pay(other, 1);
        for (Offer lot : first.offers().reversed()) {
            bag.clear();
            trade.pay(bag, PRICE);
            if (buy(machine, MetroMarket.RARE, bag, lot) != Trade.Result.OK || trade.balance(bag) != 0 || !lot.item().equals(bag.getItem(0))
                    || buy(machine, MetroMarket.RARE, other, lot) != Trade.Result.SOLD_OUT || trade.balance(other) != PRICE)
                throw new IllegalStateException("Vente concurrente ou lot rare incorrect");
        }
        Stock empty = stock(machine, MetroMarket.RARE);
        if (empty == null || !empty.offers().isEmpty() || empty.refillInMs() <= 0)
            throw new IllegalStateException("Stock épuisé non respecté");
        plugin.search().age(machine, plugin.settings().search().refillMs() + 1);
        if (buy(machine, MetroMarket.RARE, other, selected) != Trade.Result.SOLD_OUT || trade.balance(other) != PRICE)
            throw new IllegalStateException("Ancienne offre débitée après réassort");
        if (buy(machine, MetroMarket.RARE, other, stock(machine, MetroMarket.RARE).offers().getFirst()) != Trade.Result.OK || trade.balance(other) != 0)
            throw new IllegalStateException("Achat impossible après réassort");
        for (var market : MetroMarket.values()) if (market != MetroMarket.RARE) verifySupplies(machine, market);
        return first.offers().size() + " lots à " + PRICE + " $, sac plein, solde, concurrence et réassort vérifiés"
                + " · eau, rations, dépannage et GPS vérifiés";
    }

    private void verifySupplies(Block machine, MetroMarket market) {
        plugin.search().reset(machine);
        var fresh = (Dispenser) machine.getState(false);
        var expected = preview(plugin, fresh, market);
        if (expected.size() != market.products().size() || !fresh.getInventory().isEmpty())
            throw new IllegalStateException("Le GPS a modifié le stock " + market);
        Stock full = stock(machine, market);
        if (full.offers().size() != market.products().stream().mapToInt(MetroMarket.Product::capacity).sum())
            throw new IllegalStateException("Quantités initiales incorrectes " + market);
        var menu = new Menu(machine, UUID.randomUUID(), "test", market);
        render(menu, full, 20);
        if (menu.offers.size() != expected.size() || menu.inventory.getItem(26) == null)
            throw new IllegalStateException("Sélection ou horloge incorrecte " + market);
        Inventory bag = Bukkit.createInventory(null, 9);
        for (Offer lot : full.offers()) {
            bag.clear();
            int price = expected.get(plugin.items().idOf(lot.item()));
            trade.pay(bag, price - 1);
            if (buy(machine, market, bag, lot) != Trade.Result.BROKE || trade.balance(bag) != price - 1)
                throw new IllegalStateException("Solde insuffisant débité " + market);
            trade.pay(bag, 1);
            var wrong = new Offer(lot.slot(), lot.item(), lot.rolledAt(), 1);
            if (buy(machine, market, bag, wrong) != Trade.Result.SOLD_OUT || trade.balance(bag) != price
                    || buy(machine, market, bag, lot) != Trade.Result.OK || trade.balance(bag) != 0
                    || !lot.item().equals(bag.getItem(0)) || buy(machine, market, bag, lot) != Trade.Result.SOLD_OUT)
                throw new IllegalStateException("Vente, prix ou quantité incorrecte " + market);
        }
        if (!preview(plugin, (Dispenser) machine.getState(false), market).isEmpty())
            throw new IllegalStateException("Machine vide indiquée par le GPS " + market);
        plugin.search().age(machine, plugin.settings().search().refillMs() + 1);
        var due = (Dispenser) machine.getState(false);
        var expired = full.offers().getFirst();
        trade.pay(bag, expired.price());
        if (!preview(plugin, due, market).equals(expected) || !due.getInventory().isEmpty()
                || buy(machine, market, bag, expired) != Trade.Result.SOLD_OUT || trade.balance(bag) != expired.price()
                || stock(machine, market).offers().size() != full.offers().size())
            throw new IllegalStateException("Offre périmée ou réassort incorrect " + market);
        Inventory remaining = ((Dispenser) machine.getState(false)).getInventory();
        ItemStack edited = remaining.getItem(1).clone();
        edited.editMeta(meta -> meta.displayName(Component.text("Objet personnalisé")));
        remaining.setItem(1, edited);
        remaining.clear(0);
        plugin.search().age(machine, plugin.settings().search().refillMs() + 1);
        if (stock(machine, market).offers().size() != full.offers().size()
                || !edited.equals(((Dispenser) machine.getState(false)).getInventory().getItem(1)))
            throw new IllegalStateException("Réassort partiel incorrect ou objet modifié perdu " + market);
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
