package org.duckcatmine.apocalypse.economy;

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
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.ClothingSites;
import org.duckcatmine.apocalypse.scenario.city.ClothingSites.Site;

/** Free search containers and the paid workbench never share an inventory. */
public final class ClothingService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Trade trade;
    private final Map<Site, TextDisplay> signs = new HashMap<>();
    private CityLayout layout;
    private List<Site> sites = List.of();

    public ClothingService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        trade = plugin.fixtures().trade();
    }

    /** The GPS points to the free shop entrance even during a power cut. */
    public List<Site> sites(CityLayout city) {
        if (city != layout) {
            layout = city;
            sites = ClothingSites.forCity(city);
        }
        return sites;
    }

    private boolean enabled(World world) {
        return plugin.scenario().isScenarioWorld(world) && plugin.scenario().generatedCity()
                && plugin.scenario().isEnabled() && plugin.clock().running() && plugin.settings().economy().enabled();
    }

    private boolean original(World world, Site site) {
        if (!site.intact(world)) return false;
        Block loom = world.getBlockAt(site.x(), site.y(), site.z());
        return plugin.placed().get(loom) == null && !plugin.placed().unreadable(loom) && !plugin.siege().hasDamage(loom);
    }

    /** One small, non-persistent label over each nearby loom. No collision, ticket or block change. */
    public void tick() {
        var world = plugin.scenario().world();
        if (!enabled(world)) {
            stop();
            return;
        }
        var players = world.getPlayers().stream().filter(plugin.sessions()::canAssist).map(Player::getLocation).toList();
        var nearby = new java.util.HashSet<Site>();
        if (!players.isEmpty()) for (Site site : sites(CityLayout.of(world))) {
            var at = new Location(world, site.x() + .5, site.y() + 1.25, site.z() + .5);
            if (players.stream().anyMatch(p -> p.distanceSquared(at) <= 16 * 16) && original(world, site))
                nearby.add(site);
        }
        signs.entrySet().removeIf(entry -> {
            var sign = entry.getValue();
            if (sign.isValid() && sign.getWorld() == world && nearby.contains(entry.getKey())) return false;
            sign.remove();
            return true;
        });
        for (var site : nearby) {
            var sign = signs.computeIfAbsent(site, s -> world.spawn(
                    new Location(world, s.x() + .5, s.y() + 1.25, s.z() + .5), TextDisplay.class, display -> {
                        display.setBillboard(Display.Billboard.CENTER);
                        display.setPersistent(false);
                        display.setInvulnerable(true);
                        display.setViewRange(.20f);
                    }));
            boolean off = plugin.fixtures().powerOffAt(site.x(), site.z());
            var label = Component.text("✂ Atelier · " + (off ? "Hors tension" : "Clic droit"), NamedTextColor.LIGHT_PURPLE)
                    .append(Component.text("\nCoffres et tonneaux gratuits", NamedTextColor.WHITE));
            if (!label.equals(sign.text())) sign.text(label);
        }
    }

    public void stop() {
        signs.values().forEach(TextDisplay::remove);
        signs.clear();
        layout = null;
        sites = List.of();
    }

    private boolean canUse(Player player, Site site) {
        World world = player.getWorld();
        var top = new Location(world, site.x() + .5, site.y() + 1.01, site.z() + .5);
        return enabled(world) && plugin.sessions().canAssist(player) && player.getGameMode() == GameMode.SURVIVAL
                && player.getLocation().distanceSquared(top) <= 25 && sites(CityLayout.of(world)).contains(site)
                && original(world, site) && !plugin.fixtures().powerOffAt(site.x(), site.z())
                && plugin.teams().mayAlterClaim(player, world.getBlockAt(site.x(), site.y(), site.z()))
                && player.hasLineOfSight(top);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || block.getType() != Material.LOOM
                || !enabled(block.getWorld())) return;
        for (Site site : sites(CityLayout.of(block.getWorld()))) {
            if (site.x() != block.getX() || site.y() != block.getY() || site.z() != block.getZ()) continue;
            if (!original(block.getWorld(), site)) return;
            event.setCancelled(true);
            if (event.getHand() != EquipmentSlot.HAND) return;
            Player player = event.getPlayer();
            if (!canUse(player, site)) {
                Text.warn(player, "Atelier indisponible. Approche-toi et vérifie le courant et l’accès au bâtiment.");
                return;
            }
            var menu = new ClothingMenu(site, player.getUniqueId(), player.getWorld().getUID(), plugin.scenario().epoch(),
                    plugin.sessions().runOf(player), plugin.items(), plugin.threat().rank(), trade.balance(player.getInventory()));
            player.openInventory(menu.getInventory());
            player.playSound(player.getLocation(), Sound.UI_LOOM_SELECT_PATTERN, .55f, .9f);
            return;
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ClothingMenu) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ClothingMenu menu)) return;
        boolean denied = event.isCancelled();
        event.setCancelled(true);
        if (denied || !(event.getWhoClicked() instanceof Player player) || event.getClick() != ClickType.LEFT
                || !menu.owner.equals(player.getUniqueId()) || player.getOpenInventory().getTopInventory() != top
                || event.getClickedInventory() != top || !event.getCursor().isEmpty()) return;
        if (menu.epoch != plugin.scenario().epoch() || !menu.world.equals(player.getWorld().getUID())
                || !menu.run.equals(plugin.sessions().runOf(player)) || !canUse(player, menu.site)) {
            menu.takeChoice();
            Text.warn(player, "Achat annulé. Retourne au métier à tisser pour vérifier l’accès et le courant.");
            return;
        }
        var inv = player.getInventory();
        int slot = event.getRawSlot();
        if (slot != ClothingMenu.CONFIRM) {
            menu.select(slot, plugin.items(), trade.balance(inv));
            return;
        }
        ClothingRack choice = menu.takeChoice();
        if (choice == null) return;
        Trade.Result result = ClothingRack.catalogue(plugin.threat().rank()).contains(choice)
                ? trade.buy(inv, choice.tailor(plugin.items()), choice.price()) : Trade.Result.SOLD_OUT;
        String message = switch (result) {
            case OK -> plugin.items().label(choice.id()) + " · −" + choice.price() + " $";
            case BROKE -> "Pièces insuffisantes";
            case FULL -> "Libère une case dans ton sac";
            case SOLD_OUT -> "Nouveau palier de bottes. Rouvre l’atelier";
        };
        menu.reset(trade.balance(inv), message);
        if (result == Trade.Result.OK) {
            Text.good(player, message + " · Équipe la pièce pour activer ses bonus.");
            player.playSound(player.getLocation(), Sound.UI_LOOM_TAKE_RESULT, .7f, 1f);
        } else {
            Text.warn(player, message + ". Aucune pièce débitée.");
        }
    }

    /** Exercise real Paper item components and money, exclusively in temporary inventories. */
    public String selfTest(CityLayout city) {
        String shops = ClothingSites.verify(city);
        var items = plugin.items();
        var menu = new ClothingMenu(ClothingSites.forCity(city).getFirst(), UUID.randomUUID(), UUID.randomUUID(),
                1, "test", items, 1, 64);
        var inventory = Bukkit.createInventory(null, 9);
        for (var offer : ClothingRack.catalogue(1)) {
            var icon = menu.getInventory().getItem(offer.slot());
            if (icon == null || items.isScenarioItem(icon)) throw new IllegalStateException("Aperçu de vente incorrect");
            menu.select(offer.slot(), items, offer.price() - 1);
            if (menu.takeChoice() != null) throw new IllegalStateException("Offre sans provision");
            menu.select(offer.slot(), items, 64);
            menu.select(ClothingMenu.CANCEL, items, 64);
            if (menu.takeChoice() != null) throw new IllegalStateException("Offre non annulée");
            menu.select(offer.slot(), items, 64);
            if (!offer.equals(menu.takeChoice()) || menu.takeChoice() != null)
                throw new IllegalStateException("Achat répété");
            var piece = ItemStack.deserializeBytes(offer.tailor(items).serializeAsBytes());
            if (!items.is(piece, offer.id()) || piece.getEnchantmentLevel(Enchantment.UNBREAKING) != 3
                    || piece.getEnchantmentLevel(Enchantment.PROTECTION) != 3
                    || piece.getType() == Material.LEATHER_BOOTS && piece.getEnchantmentLevel(Enchantment.FEATHER_FALLING) != 4
                    || ResalePrices.quote(plugin.settings(), items, piece).payout(1) >= offer.price())
                throw new IllegalStateException("Pièce ou prix incorrect " + offer.id());
            inventory.clear();
            inventory.setItem(0, items.create(Trade.CASH, 1));
            if (trade.buy(inventory, piece.clone(), offer.price()) != Trade.Result.BROKE || trade.balance(inventory) != 1)
                throw new IllegalStateException("Commande sans provision");
            inventory.setItem(0, items.create(Trade.CASH, 64));
            for (int i = 1; i < inventory.getSize(); i++) inventory.setItem(i, ItemStack.of(Material.DIRT, 64));
            if (trade.buy(inventory, piece.clone(), offer.price()) != Trade.Result.FULL || trade.balance(inventory) != 64)
                throw new IllegalStateException("Débit malgré le sac plein");
            inventory.clear(1);
            if (trade.buy(inventory, piece.clone(), offer.price()) != Trade.Result.OK
                    || !piece.equals(inventory.getItem(1)) || trade.balance(inventory) != 64 - offer.price())
                throw new IllegalStateException("Livraison incomplète");
        }
        return shops + " · 10 pièces, enchantements, commandes et soldes vérifiés";
    }
}
