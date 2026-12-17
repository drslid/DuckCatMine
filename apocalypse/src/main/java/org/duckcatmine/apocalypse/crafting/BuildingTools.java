package org.duckcatmine.apocalypse.crafting;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;

/** A private building survey and an off-hand belt. Block placement itself stays entirely native. */
public final class BuildingTools implements Listener {
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(255, 190, 48), 1.1f);
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Corner> starts = new HashMap<>();

    public BuildingTools(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private boolean eligible(Player player) {
        return plugin.sessions().canAssist(player) && player.getGameMode() == GameMode.SURVIVAL
                && player.hasPermission("duckcat.apocalypse.play");
    }

    record Corner(int x, int y, int z, String run, int epoch, long until) {
        boolean valid(String life, int generation, long now) {
            return run.equals(life) && epoch == generation && now < until;
        }
    }

    /** Inclusive lengths. A single-width wall has no second face to count. */
    record Survey(int width, int depth, int height) {
        static Survey between(Corner first, int x, int y, int z) {
            return new Survey(Math.abs(x - first.x()) + 1, Math.abs(z - first.z()) + 1, Math.abs(y - first.y()) + 1);
        }

        boolean inRange() { return width <= 64 && depth <= 64 && height <= 64; }
        int floor() { return width * depth; }
        int walls() { return (floor() - Math.max(0, width - 2) * Math.max(0, depth - 2)) * height; }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void measure(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || !plugin.items().is(event.getItem(), ItemRegistry.TAPE_MEASURE)) return;
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (block == null || !eligible(player)) return;
        event.setCancelled(true);
        UUID id = player.getUniqueId();
        if (player.isSneaking()) {
            starts.remove(id);
            Text.info(player, "Mesure effacée.");
            return;
        }
        int x = block.getX(), y = block.getY(), z = block.getZ();
        String run = plugin.sessions().runOf(player);
        int epoch = plugin.scenario().epoch();
        long now = plugin.clock().now();
        Corner first = starts.get(id);
        if (first == null || !first.valid(run, epoch, now)) {
            starts.put(id, new Corner(x, y, z, run, epoch, now + 120_000));
            player.spawnParticle(Particle.DUST, x + .5, y + 1.05, z + .5, 6, .2, .08, .2, 0, GOLD);
            Text.info(player, "Premier coin marqué. Vise le coin opposé dans les deux minutes.");
            return;
        }
        Survey box = Survey.between(first, x, y, z);
        if (!box.inRange()) {
            Text.warn(player, "Limite de 64 blocs par axe. Rapproche le second coin.");
            return;
        }
        starts.remove(id);
        Text.good(player, "Chantier · " + box.width() + " × " + box.depth() + " au sol · hauteur " + box.height()
                + " · sol " + box.floor() + " blocs · murs sans ouvertures " + box.walls() + " blocs.");
        outline(player, Math.min(first.x(), x), Math.min(first.y(), y), Math.min(first.z(), z), box);
    }

    /** At most 12 edges × 11 private particles. No world reads or tickets between the two corners. */
    private static void outline(Player player, int x, int y, int z, Survey box) {
        for (int i = 0; i <= 10; i++) {
            double t = i / 10.0;
            for (int a = 0; a <= 1; a++) for (int b = 0; b <= 1; b++) {
                mark(player, x + t * box.width(), y + a * box.height(), z + b * box.depth());
                mark(player, x + a * box.width(), y + t * box.height(), z + b * box.depth());
                mark(player, x + a * box.width(), y + b * box.height(), z + t * box.depth());
            }
        }
    }

    private static void mark(Player player, double x, double y, double z) {
        player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, GOLD);
    }

    @EventHandler public void quit(PlayerQuitEvent event) { starts.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void death(PlayerDeathEvent event) { starts.remove(event.getEntity().getUniqueId()); }
    @EventHandler public void leave(PlayerChangedWorldEvent event) { starts.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!event.canBuild() || event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!plugin.items().is(player.getInventory().getItemInOffHand(), ItemRegistry.TOOL_BELT) || !eligible(player)) return;
        ItemStack placed = event.getItemInHand();
        Material type = placed.getType();
        if (placed.getAmount() != 1 || !ordinary(placed, type)) return;
        UUID id = player.getUniqueId();
        String run = plugin.sessions().runOf(player);
        int epoch = plugin.scenario().epoch();
        int slot = player.getInventory().getHeldItemSlot();
        // Wait for Paper to commit the placement and decrement the stack. Never place a second block.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player current = Bukkit.getPlayer(id);
            if (!eligible(current) || epoch != plugin.scenario().epoch() || !run.equals(plugin.sessions().runOf(current))) return;
            var inventory = current.getInventory();
            if (inventory.getHeldItemSlot() != slot || !inventory.getItemInMainHand().isEmpty()
                    || !plugin.items().is(inventory.getItemInOffHand(), ItemRegistry.TOOL_BELT)) return;
            ItemStack[] contents = inventory.getStorageContents();
            if (!refill(contents, slot, type)) return;
            inventory.setStorageContents(contents);
            current.sendActionBar(Component.text("Ceinture · " + contents[slot].getAmount() + " en main", NamedTextColor.GOLD));
        }, 1L);
    }

    private static boolean ordinary(ItemStack item, Material type) {
        return item != null && item.getType() == type && type.isBlock() && !type.isAir()
                && type.getMaxStackSize() > 1 && item.isSimilar(ItemStack.of(type));
    }

    private static boolean refill(ItemStack[] storage, int slot, Material type) {
        if (storage[slot] != null && !storage[slot].isEmpty()) return false;
        for (int i = 9; i < storage.length; i++) {
            if (!ordinary(storage[i], type)) continue;
            storage[slot] = storage[i];
            storage[i] = null;
            return true;
        }
        return false;
    }

    /** Exercise real Paper metadata and the belt transfer without touching a player. */
    public static String selfTest(ItemRegistry items) {
        for (String id : new String[]{ItemRegistry.BUILD_HAMMER, ItemRegistry.TAPE_MEASURE, ItemRegistry.TOOL_BELT}) {
            var tool = ItemStack.deserializeBytes(items.create(id, 1).serializeAsBytes());
            if (tool.getMaxStackSize() != 1 || !items.is(tool, id) || tool.getType() != Material.PAPER)
                throw new IllegalStateException("Outil de chantier invalide " + id);
        }
        Material type = Material.OAK_PLANKS;
        var storage = new ItemStack[36];
        storage[1] = ItemStack.of(type, 6);
        storage[9] = ItemStack.of(type, 8);
        storage[9].editMeta(meta -> meta.customName(Component.text("Réserve")));
        storage[10] = items.create(ItemRegistry.BARRICADE, 2);
        if (refill(storage, 0, type) || refill(storage, 0, Material.DARK_OAK_FENCE))
            throw new IllegalStateException("La ceinture a utilisé une pile réservée");
        storage[11] = ItemStack.of(type, 14);
        storage[12] = ItemStack.of(type, 2);
        if (!refill(storage, 0, type) || storage[11] != null || storage[0].getAmount() != 14
                || refill(storage, 0, type) || storage[12].getAmount() != 2)
            throw new IllegalStateException("Transfert incorrect de la ceinture");
        return "Trois outils relus, une pile déplacée, objets nommés, barricades et barre rapide préservés";
    }
}
