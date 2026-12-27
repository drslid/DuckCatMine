package org.duckcatmine.apocalypse.economy;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.economy.ResaleMenu.Quote;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.duckcatmine.apocalypse.radar.RadarService;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.ResaleSites;
import org.duckcatmine.apocalypse.scenario.city.ResaleSites.Site;

/** The Receleur buys only at actual bank counters and platform cabinets in the current city. */
public final class ResaleService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Trade trade;
    private final ResaleDisplays displays = new ResaleDisplays();
    private CityLayout layout;
    private List<Site> sites = List.of();

    public ResaleService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        trade = plugin.fixtures().trade();
    }

    private boolean enabled(World world) {
        return world != null && plugin.scenario().isScenarioWorld(world) && plugin.scenario().generatedCity()
                && plugin.scenario().isEnabled() && plugin.settings().economy().enabled() && plugin.clock().running();
    }

    private List<Site> sites(World world) {
        CityLayout city = CityLayout.of(world);
        if (city != layout) {
            sites = ResaleSites.forCity(city);
            layout = city;
        }
        return sites;
    }

    private boolean available(World world, Site site) {
        if (!site.intact(world) || plugin.fixtures().powerOffAt(site.x(), site.z())) return false;
        Block block = world.getBlockAt(site.x(), site.y(), site.z());
        for (int h = 0; h <= 1; h++) {
            Block part = block.getRelative(0, h, 0);
            if (plugin.placed().get(part) != null || plugin.placed().unreadable(part) || plugin.siege().hasDamage(part))
                return false;
        }
        return true;
    }

    private boolean permitted(Player player, Site site) {
        World world = player.getWorld();
        return available(world, site)
                && plugin.teams().mayAlterClaim(player, world.getBlockAt(site.x(), site.y(), site.z()));
    }

    /** Once per second. No world edits, chunk tickets or stock polling. */
    public void tick() {
        World world = plugin.scenario().world();
        if (!enabled(world)) {
            stop();
            return;
        }
        var players = world.getPlayers().stream().filter(plugin.sessions()::canAssist).toList();
        if (players.isEmpty()) {
            displays.stop();
            return;
        }
        List<Site> nearby = new ArrayList<>();
        for (Site site : sites(world)) {
            for (var player : players) {
                if (Math.abs(player.getY() - site.y()) > 10 || player.getLocation().distanceSquared(site.at(world)) > 32 * 32)
                    continue;
                if (permitted(player, site)) {
                    nearby.add(site);
                    break;
                }
            }
        }
        displays.tick(world, nearby);
    }

    public void stop() {
        displays.stop();
        layout = null;
        sites = List.of();
    }

    /** On the street, route to an entrance. In a station, guide directly to the correct platform. */
    public Site nearest(Player player) {
        World world = player.getWorld();
        if (!enabled(world) || !plugin.sessions().canAssist(player)) return null;
        Location at = player.getLocation();
        boolean metro = RadarService.metroLevel(at);
        Site nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Site site : sites(world)) {
            if (metro && !site.metro()) continue;
            double dx = (metro ? site.x() : site.entryX()) + .5 - at.getX();
            double dz = (metro ? site.z() : site.entryZ()) + .5 - at.getZ();
            double distance = dx * dx + dz * dz;
            if (distance >= best || plugin.fixtures().powerOffAt(site.x(), site.z())) continue;
            // Distant destinations are plans only. Revalidate as soon as the chunk comes into view.
            if (world.isChunkLoaded(site.x() >> 4, site.z() >> 4) && !permitted(player, site)) continue;
            nearest = site;
            best = distance;
        }
        return nearest;
    }

    private Site siteAt(Block block) {
        if (block == null || !enabled(block.getWorld())) return null;
        for (var site : sites(block.getWorld())) {
            if (block.getX() == site.x() && block.getZ() == site.z()
                    && (block.getY() == site.y() || block.getY() == site.y() + 1)
                    && site.intact(block.getWorld())) return site;
        }
        return null;
    }

    public boolean isCounter(Block block) { return siteAt(block) != null; }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Site site = siteAt(event.getClickedBlock());
        if (site == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) open(event.getPlayer(), site);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntity(PlayerInteractEntityEvent event) {
        Site site = displays.hit(event.getRightClicked());
        if (site == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) open(event.getPlayer(), site);
    }

    private boolean canUse(Player player, Site site) {
        World world = player.getWorld();
        if (!enabled(world) || !plugin.sessions().canAssist(player) || player.getGameMode() != GameMode.SURVIVAL
                || !sites(world).contains(site) || !permitted(player, site)) return false;
        Location face = site.at(world);
        var normal = site.facing().getDirection();
        var delta = player.getLocation().toVector().subtract(face.toVector());
        return delta.lengthSquared() <= 25 && delta.dot(normal) >= 0
                && player.hasLineOfSight(face.add(0, .75, 0).add(normal.multiply(.2)));
    }

    private void open(Player player, Site site) {
        if (!canUse(player, site)) {
            Text.warn(player, "Guichet inaccessible. Vérifie le courant et place-toi face à la borne.");
            return;
        }
        var menu = new ResaleMenu(site, player.getUniqueId(), player.getWorld().getUID(), plugin.scenario().epoch(),
                plugin.sessions().runOf(player), trade.balance(player.getInventory()));
        player.openInventory(menu.getInventory());
        player.playSound(player.getLocation(), Sound.BLOCK_BARREL_OPEN, .45f, .8f);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ResaleMenu) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ResaleMenu menu)) return;
        boolean denied = event.isCancelled();
        event.setCancelled(true);
        if (denied || !(event.getWhoClicked() instanceof Player player) || !menu.owner.equals(player.getUniqueId())
                || player.getOpenInventory().getTopInventory() != top || !event.getCursor().isEmpty()
                || event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;
        if (!menu.world.equals(player.getWorld().getUID()) || menu.epoch != plugin.scenario().epoch()
                || !menu.run.equals(plugin.sessions().runOf(player)) || !canUse(player, menu.site)) {
            menu.takeQuote();
            Text.warn(player, "Vente annulée. Reviens au guichet pour une nouvelle offre.");
            return;
        }
        int balance = trade.balance(player.getInventory());
        if (event.getClickedInventory() == event.getView().getBottomInventory()) {
            select(player, menu, event.getSlot(), event.getClick() == ClickType.RIGHT, balance);
            return;
        }
        if (event.getClickedInventory() != top || event.getClick() != ClickType.LEFT) return;
        int button = event.getRawSlot();
        Quote q = menu.takeQuote();
        if (q == null) return;
        if (button == ResaleMenu.CANCEL) {
            menu.reset(balance, "Offre annulée · Tu gardes tes objets");
        } else if (button == ResaleMenu.CONFIRM) {
            confirm(player, menu, q);
        } else {
            menu.show(q.adjust(button), balance);
        }
    }

    private void select(Player player, ResaleMenu menu, int slot, boolean all, int balance) {
        if (slot < 0 || slot >= player.getInventory().getStorageContents().length) return;
        ItemStack stack = player.getInventory().getItem(slot);
        if (stack == null || stack.isEmpty()) {
            menu.reset(balance, "Choisis un objet dans ton sac");
            return;
        }
        var rate = ResalePrices.quote(plugin.settings(), plugin.items(), stack);
        var contents = stack.getData(DataComponentTypes.CONTAINER);
        var bundle = stack.getData(DataComponentTypes.BUNDLE_CONTENTS);
        if (contents != null && contents.contents().stream().anyMatch(i -> !i.isEmpty())
                || bundle != null && !bundle.contents().isEmpty()) {
            menu.reset(balance, "Vide ce contenant avant de le vendre");
        } else if (rate == null) {
            menu.reset(balance, "Cet objet ne peut pas être revendu");
        } else if (stack.getAmount() < rate.lot()) {
            menu.reset(balance, "Réunis " + rate.lot() + " exemplaires dans une case pour " + rate.price() + " $");
        } else {
            int amount = all ? rate.saleAmount(stack.getAmount()) : rate.lot();
            boolean manual = Skill.fromManual(plugin.items().idOf(stack)) != null;
            menu.show(new Quote(slot, stack.clone(), rate, amount, plugin.clock().now() + 60_000, manual), balance);
        }
    }

    private void confirm(Player player, ResaleMenu menu, Quote q) {
        var inventory = player.getInventory();
        ItemStack actual = inventory.getItem(q.slot());
        Trade.Result result = Trade.Result.SOLD_OUT;
        if (plugin.clock().now() < q.expires() && q.expected().equals(actual)
                && q.rate().equals(ResalePrices.quote(plugin.settings(), plugin.items(), actual)))
            result = trade.resell(inventory, q.slot(), q.expected(), q.amount(), q.payout());
        int balance = trade.balance(inventory);
        if (result == Trade.Result.OK) {
            if (q.manual()) plugin.progress().apply(player);
            String message = "Vente de " + q.amount() + " · +" + q.payout() + " $ · Solde " + balance + " $";
            menu.reset(balance, message);
            Text.good(player, message);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, .65f, .85f);
        } else {
            String message = result == Trade.Result.FULL ? "Libère de la place pour les pièces ou vends moins d’objets."
                    : "Offre périmée ou objet modifié. Sélectionne à nouveau l’objet.";
            menu.reset(balance, message);
            Text.warn(player, message + " Aucun objet vendu.");
        }
    }

    /** Paper checks with isolated inventories. Never take a stack from a real survivor. */
    public String selfTest(CityLayout city) {
        var inv = Bukkit.createInventory(null, 9);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, ItemStack.of(Material.DIRT, 64));
        var legacy = plugin.items().create(Trade.CASH,62);
        legacy.editMeta(meta -> meta.displayName(net.kyori.adventure.text.Component.text("Billet")));
        inv.setItem(0, ItemStack.deserializeBytes(legacy.serializeAsBytes()));
        if (trade.pay(inv, 2) != 0 || trade.balance(inv) != 64 || !trade.charge(inv, 1)
                || trade.balance(inv) != 63 || !legacy.isSimilar(inv.getItem(0)))
            throw new IllegalStateException("Solde ou apparence de l’ancienne monnaie perdu");

        inv.setItem(1, ItemStack.of(Material.BREAD, 3));
        ItemStack bread = inv.getItem(1).clone();
        if (ResalePrices.quote(plugin.settings(), plugin.items(), bread).payout(3) != 3
                || trade.resell(inv, 1, bread, 2, 2) != Trade.Result.FULL
                || trade.balance(inv) != 63 || !bread.equals(inv.getItem(1)))
            throw new IllegalStateException("Rachat partiel sans place");
        if (trade.resell(inv, 1, bread, 1, 1) != Trade.Result.OK || trade.balance(inv) != 64
                || inv.getItem(1).getAmount() != 2 || trade.resell(inv, 1, bread, 1, 1) != Trade.Result.SOLD_OUT)
            throw new IllegalStateException("Devis déjà utilisé");
        if (trade.resell(inv, 1, inv.getItem(1).clone(), 2, 2) != Trade.Result.OK || trade.balance(inv) != 66)
            throw new IllegalStateException("Case libérée inutilisée");
        inv.setItem(2, plugin.items().create("manual_vitality", 1));
        var prior = inv.getItem(2).clone();
        inv.setItem(2, plugin.items().create("manual_vitality", 1));
        if (trade.resell(inv, 2, prior, 1, 6) != Trade.Result.SOLD_OUT || trade.balance(inv) != 66
                || trade.resell(inv, 0, inv.getItem(0), 1, 2) != Trade.Result.SOLD_OUT)
            throw new IllegalStateException("Exemplaire remplacé ou pièce reprise");
        // A block of gold needs three bill stacks. No partial payment when only two fit.
        var gold = ItemStack.of(Material.GOLD_BLOCK);
        inv.setItem(3, gold.clone());
        int credit = ResalePrices.quote(plugin.settings(), plugin.items(), gold).payout(1);
        if (credit != 162 || trade.resell(inv, 3, gold, 1, credit) != Trade.Result.FULL
                || !gold.equals(inv.getItem(3)) || trade.balance(inv) != 66)
            throw new IllegalStateException("Rachat incomplet du bloc d’or");
        inv.clear(4);
        if (trade.resell(inv, 3, gold, 1, credit) != Trade.Result.OK || trade.balance(inv) != 66 + credit
                || trade.resell(inv, 3, gold, 1, credit) != Trade.Result.SOLD_OUT)
            throw new IllegalStateException("Paiement du bloc d’or incorrect");
        for (String id : List.of(ItemRegistry.LASER_TURRET, ItemRegistry.LASER_TURRET_GOLD)) {
            var cannon = plugin.items().create(id, 1);
            var price = ResalePrices.quote(plugin.settings(), plugin.items(), cannon);
            if (!price.equals(ResalePrices.scenario(plugin.settings(), id, 1)))
                throw new IllegalStateException("Canon repris au prix de son socle");
        }
        return ResaleSites.verify(city) + " · or, socles laser, solde, sac plein et devis périmés vérifiés";
    }
}
