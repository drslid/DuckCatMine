package org.duckcatmine.apocalypse.survival;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.LootTable;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.city.Sector;

/**
 * Treasure maps: three fragments found while searching form a map of a cache hidden in the countryside. Holding the
 * map shows direction and distance; the cache holds a laser turret (silver, rarely gold) and strong loot.
 */
public final class TreasureService implements Listener {
    public static final int FRAGMENTS = 3;
    public static final double GOLD_CHANCE = 0.15;
    /** Cash that every treasure cache always holds. */
    public static final int TREASURE_CASH = 60;

    /** A family of fragments, its map and the cache it leads to: treasure (gold) or arsenal (blue, weapons and ammunition). */
    private record Family(String fragment, String map, String name, Color mark, NamedTextColor color) {
    }

    private static final List<Family> FAMILIES = List.of(
            new Family(ItemRegistry.TREASURE_FRAGMENT, ItemRegistry.TREASURE_MAP, "Cache au trésor", Color.RED, NamedTextColor.GOLD),
            new Family(ItemRegistry.ARSENAL_FRAGMENT, ItemRegistry.ARSENAL_MAP, "Cache d'arsenal", Color.AQUA, NamedTextColor.AQUA));
    private static final List<String> RARE_GEAR = List.of("apocalypse:jetpack", "minecraft:diamond_chestplate", "minecraft:diamond_helmet");
    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final NamespacedKey mapId, mapX, mapZ, cacheId, cacheOpened;
    private final java.util.Map<String, Site> placed = new java.util.HashMap<>();

    record Site(int x, int y, int z) {
        String encode() { return x + "," + y + "," + z; }

        static Site decode(String text) {
            String[] parts = text.split(",", -1);
            if (parts.length != 3) throw new IllegalArgumentException("Coordonnées de cache illisibles");
            return new Site(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }

        /** Unmarked caches from before alpha.22 need both the recorded location and the original name. */
        boolean matches(String wanted, String marker, Site recorded, boolean originalName) {
            if (wanted == null || wanted.isBlank()) return false;
            return marker == null ? originalName && equals(recorded) : wanted.equals(marker);
        }
    }

    public TreasureService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        mapId = new NamespacedKey(plugin, "treasure_id");
        mapX = new NamespacedKey(plugin, "treasure_x");
        mapZ = new NamespacedKey(plugin, "treasure_z");
        cacheId = new NamespacedKey(plugin, "cache_id");
        cacheOpened = new NamespacedKey(plugin, "cache_opened");
    }

    private Family familyOfFragment(ItemStack item) {
        for (Family family : FAMILIES) if (plugin.items().is(item, family.fragment())) return family;
        return null;
    }

    private Family familyOfMap(ItemStack item) {
        for (Family family : FAMILIES) if (plugin.items().is(item, family.map())) return family;
        return null;
    }

    public boolean isCache(Chest chest) {
        if (chest.getPersistentDataContainer().has(cacheId)) return true;
        Component title = chest.customName();
        return title != null && FAMILIES.stream().anyMatch(f -> Component.text(f.name(), f.color()).equals(title));
    }

    /** Shared identity check for the hand-held map and the dog's trail. No cache creation or database lookup. */
    private String matchingMap(ItemStack map, Chest chest) {
        Family family = familyOfMap(map);
        if (family == null) return null;
        var data = map.getPersistentDataContainer();
        Integer x = data.get(mapX, PersistentDataType.INTEGER), z = data.get(mapZ, PersistentDataType.INTEGER);
        if (x == null || z == null || chest.getX() != x || chest.getZ() != z) return null;
        String wanted = data.get(mapId, PersistentDataType.STRING);
        String marked = chest.getPersistentDataContainer().get(cacheId, PersistentDataType.STRING);
        Site actual = new Site(chest.getX(), chest.getY(), chest.getZ());
        return actual.matches(wanted, marked, placed.get(wanted), Component.text(family.name(), family.color()).equals(chest.customName()))
                ? wanted : null;
    }

    /** The owner may hold a bone while the matching map remains in their pack. */
    public boolean canTrack(Player owner, Chest chest) {
        if (owner == null || chest.getPersistentDataContainer().has(cacheOpened)) return false;
        for (ItemStack map : owner.getInventory().getContents()) {
            if (map != null && !map.isEmpty() && matchingMap(map, chest) != null) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAssemble(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player player = event.getPlayer();
        Family family = familyOfFragment(event.getItem());
        if (family == null || !plugin.sessions().isSurvivor(player)) return;
        event.setCancelled(true);
        int have = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) if (plugin.items().is(item, family.fragment())) have += item.getAmount();
        if (have < FRAGMENTS) {
            Text.info(player, "Fragments de " + (family.map().equals(ItemRegistry.ARSENAL_MAP) ? "plan d'arsenal" : "carte au trésor") + " : " + have + " / " + FRAGMENTS
                    + ". Il en faut trois de la même famille pour reconstituer la carte.");
            return;
        }
        World world = player.getWorld();
        int[] spot = destination(world);
        if (spot == null) { Text.warn(player, "Les fragments ne correspondent à rien… réessaie plus tard."); return; }
        int left = FRAGMENTS;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (left == 0 || !plugin.items().is(item, family.fragment())) continue;
            int used = Math.min(left, item.getAmount());
            item.setAmount(item.getAmount() - used);
            left -= used;
        }
        ItemStack map = plugin.items().create(family.map(), 1);
        String id = UUID.randomUUID().toString();
        map.editPersistentDataContainer(data -> {
            data.set(mapId, PersistentDataType.STRING, id);
            data.set(mapX, PersistentDataType.INTEGER, spot[0]);
            data.set(mapZ, PersistentDataType.INTEGER, spot[1]);
        });
        player.getInventory().addItem(map).values().forEach(rest -> world.dropItemNaturally(player.getLocation(), rest));
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.8f);
        Text.good(player, family.map().equals(ItemRegistry.ARSENAL_MAP) ? "Plan d'arsenal reconstitué ! Tiens-le en main : la cache est pleine d'armes et de munitions."
                : "Carte au trésor reconstituée ! Tiens-la en main pour suivre la piste.");
        plugin.events().add("treasure", player.getName() + " a reconstitué " + (family.map().equals(ItemRegistry.ARSENAL_MAP) ? "un plan d'arsenal" : "une carte au trésor"));
    }

    /** A countryside place 300 to 1000 blocks from the centre of the map, inside the border. */
    private int[] destination(World world) {
        var center = world.getWorldBorder().getCenter();
        for (int attempt = 0; attempt < 40; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = 300 + random.nextDouble() * 700;
            int x = (int) (center.getBlockX() + Math.cos(angle) * distance), z = (int) (center.getBlockZ() + Math.sin(angle) * distance);
            Location at = new Location(world, x, 64, z);
            if (!world.getWorldBorder().isInside(at) || plugin.director().sectorAt(at) != Sector.COUNTRYSIDE
                    || plugin.renovator().protectedArea(world, x, z)) continue;
            return new int[] {x, z};
        }
        return null;
    }

    /** Every second: guidance for map holders, and the cache appears once its chunk is loaded near the holder. */
    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled()) return;
        for (Player player : world.getPlayers()) {
            ItemStack map = player.getInventory().getItemInMainHand();
            Family family = familyOfMap(map);
            if (family == null || !plugin.sessions().isSurvivor(player)) continue;
            var data = map.getPersistentDataContainer();
            Integer x = data.get(mapX, PersistentDataType.INTEGER), z = data.get(mapZ, PersistentDataType.INTEGER);
            String id = data.get(mapId, PersistentDataType.STRING);
            if (x == null || z == null || id == null || id.isBlank()) continue;
            if (Math.hypot(x + 0.5 - player.getX(), z + 0.5 - player.getZ()) < 48 && world.isChunkLoaded(x >> 4, z >> 4)) {
                Site site;
                try {
                    site = placed.get(id);
                    if (site == null) site = place(world, x, z, id, family);
                } catch (org.duckcatmine.apocalypse.persistence.PersistenceException | IllegalArgumentException e) {
                    player.sendActionBar(Component.text("Carte indisponible. Réessaie dans un instant.", NamedTextColor.RED));
                    continue;
                }
                if (site == null) {
                    int[] next = destination(world);
                    if (next != null) {
                        retarget(map, next[0], next[1]);
                        Text.warn(player, "Secteur occupé. La carte indique une nouvelle piste.");
                    } else player.sendActionBar(Component.text("Aucun terrain libre pour la cache.", NamedTextColor.GOLD));
                    continue;
                }
                if (site.x() != x || site.z() != z) retarget(map, site.x(), site.z());
                x = site.x();
                z = site.z();
                if (world.isChunkLoaded(x >> 4, z >> 4) && world.getBlockAt(x, site.y(), z).getType() == Material.CHEST)
                    mark(player, site, family.mark());
            }
            double dx = x + 0.5 - player.getX(), dz = z + 0.5 - player.getZ(), distance = Math.hypot(dx, dz);
            player.sendActionBar(Component.text(distance < 6 ? "La cache est ici !" : (family.map().equals(ItemRegistry.ARSENAL_MAP) ? "Plan d'arsenal · " : "Carte au trésor · ")
                    + Math.round(distance) + " m " + SupplyDropService.direction(dx, dz), family.color()));
        }
    }

    private void retarget(ItemStack map, int x, int z) {
        map.editPersistentDataContainer(data -> {
            data.set(mapX, PersistentDataType.INTEGER, x);
            data.set(mapZ, PersistentDataType.INTEGER, z);
        });
    }

    private static void mark(Player player, Site site, Color color) {
        var dust = new Particle.DustOptions(color, 1.4f);
        for (int i = -3; i <= 3; i++) {
            double offset = i / 3.0;
            for (int side : new int[]{-1, 1})
                player.spawnParticle(Particle.DUST, site.x() + 0.5 + offset, site.y() + 1.2,
                        site.z() + 0.5 + offset * side, 1, 0, 0, 0, 0, dust);
        }
    }

    /** Look nearby on already loaded outdoor terrain if the original location became occupied. */
    private Block freeSite(World world, int x, int z) {
        for (int radius = 0; radius <= 16; radius++) {
            int steps = radius == 0 ? 1 : 8;
            for (int i = 0; i < steps; i++) {
                double angle = i * Math.PI / 4;
                int sx = x + (int) Math.round(Math.cos(angle) * radius);
                int sz = z + (int) Math.round(Math.sin(angle) * radius);
                Location spot = plugin.director().outdoorSpot(world, sx, sz);
                if (spot != null && FieldChest.available(plugin, spot)) return spot.getBlock();
            }
        }
        return null;
    }

    private Site place(World world, int x, int z, String id, Family family) {
        String key = "treasure:" + id;
        String stored = plugin.database().call(c -> Store.meta(c, key));
        if (stored != null) {
            Site previous = Site.decode(stored);
            placed.put(id, previous);
            return previous;
        }
        Block chestBlock = freeSite(world, x, z);
        if (chestBlock == null) return null;
        Site site = new Site(chestBlock.getX(), chestBlock.getY(), chestBlock.getZ());
        plugin.database().call(c -> { Store.putMeta(c, key, site.encode()); return null; });
        placed.put(id, site);
        chestBlock.setType(Material.CHEST);
        if (chestBlock.getState() instanceof Chest chest) {
            chest.customName(Component.text(family.name(), family.color()));
            chest.getPersistentDataContainer().set(cacheId, PersistentDataType.STRING, id);
            chest.update(false, false);
            if (family.map().equals(ItemRegistry.ARSENAL_MAP)) fillArsenal(((Chest) chestBlock.getState()).getBlockInventory());
            else fill(((Chest) chestBlock.getState()).getBlockInventory());
        }
        world.playSound(chestBlock.getLocation(), Sound.BLOCK_CHEST_LOCKED, 1f, 0.6f);
        return site;
    }

    /** Treasure: a laser turret, a guaranteed purse, one more rare piece of gear and strong loot, never any food. */
    private void fill(Inventory inventory) {
        List<Integer> free = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) free.add(slot);
        inventory.setItem(free.remove(random.nextInt(free.size())),
                plugin.items().create(random.nextDouble() < GOLD_CHANCE ? ItemRegistry.LASER_TURRET_GOLD : ItemRegistry.LASER_TURRET, 1));
        for (int left = TREASURE_CASH; left > 0; left -= 64)
            inventory.setItem(free.remove(random.nextInt(free.size())), plugin.items().create(ItemRegistry.CASH, Math.min(64, left)));
        ItemStack gear = plugin.items().resolve(RARE_GEAR.get(random.nextInt(RARE_GEAR.size())), 1);
        if (gear != null) inventory.setItem(free.remove(random.nextInt(free.size())), gear);
        drawLoot(inventory, free, plugin.settings().place("cache"));
    }

    /** Arsenal: weapons and ammunition, at least one gun and two boxes of cartridges. */
    private void fillArsenal(Inventory inventory) {
        List<Integer> free = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) free.add(slot);
        String[] guns = {ItemRegistry.PISTOL, ItemRegistry.SHOTGUN, ItemRegistry.SMG};
        inventory.setItem(free.remove(random.nextInt(free.size())), plugin.items().create(guns[random.nextInt(guns.length)], 1));
        for (int n = 0; n < 2; n++) inventory.setItem(free.remove(random.nextInt(free.size())), plugin.items().create(ItemRegistry.AMMO, 48));
        drawLoot(inventory, free, plugin.settings().place("armory"));
    }

    private void drawLoot(Inventory inventory, List<Integer> free, org.duckcatmine.apocalypse.config.ApocalypseConfig.Place place) {
        if (place == null) return;
        int rolls = place.rollsMin() + random.nextInt(place.rollsMax() - place.rollsMin() + 1);
        for (int n = 0; n < rolls && !free.isEmpty(); n++) {
            ItemStack stack = null;
            for (int attempt = 0; attempt < 12 && (stack == null || isFood(stack)); attempt++) {
                LootTable.Entry entry = place.loot().pick(random.nextDouble());
                stack = plugin.items().loot(entry.item(), entry.amount());
            }
            if (stack != null && !isFood(stack)) inventory.setItem(free.remove(random.nextInt(free.size())), stack);
        }
    }

    /** Food and drink, golden apples included, stay out of exceptional caches. */
    private boolean isFood(ItemStack stack) {
        String id = plugin.items().idOf(stack);
        return stack.getType().isEdible() || ItemRegistry.RATION.equals(id) || ItemRegistry.WATER.equals(id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !plugin.sessions().isSurvivor(player)) return;
        ItemStack map = player.getInventory().getItemInMainHand();
        String wanted = null;
        for (Chest chest : FieldChest.halves(event.getInventory().getHolder(false))) {
            if (!plugin.scenario().isScenarioWorld(chest.getWorld()) || !isCache(chest)) continue;
            // Opening without a map still ends the trail. Only opening with the right map completes it.
            if (!chest.getPersistentDataContainer().has(cacheOpened) && chest.getBlock().getState(false) instanceof Chest live) {
                live.getPersistentDataContainer().set(cacheOpened, PersistentDataType.BOOLEAN, true);
                live.update(false, false);
            }
            if (wanted == null) wanted = matchingMap(map, chest);
        }
        if (wanted == null) return;
        placed.remove(wanted);
        player.getInventory().setItemInMainHand(null);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
        Text.good(player, "Cache trouvée ! La carte est accomplie.");
        plugin.events().add("treasure", player.getName() + " a trouvé une cache au trésor");
    }
}
