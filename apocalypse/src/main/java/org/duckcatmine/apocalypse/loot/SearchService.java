package org.duckcatmine.apocalypse.loot;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.Lootable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.combat.Ammo;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.LootRules.Reserve;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.ApartmentCellarUpgrade;
import org.duckcatmine.apocalypse.scenario.city.AtticUpgrade;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroFurniture;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.duckcatmine.apocalypse.scenario.city.SewerCaches;

/**
 * Searchable containers of the generated city (spec §10): loot shared by the world, rolled once at the first opening
 * and kept through reconnections and chunk reloads. Refresh open lots in place and closed ones on access.
 * Never advance the clock on a chunk load, or replace a player's storage.
 */
public final class SearchService implements Listener {
    public static final int SCENT_RADIUS = 32;
    private final DuckCatApocalypse plugin;
    private final Random random = new Random();

    public SearchService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private static boolean candidate(Block block) {
        return switch (block.getType()) {
            case CHEST, BARREL, DISPENSER, DROPPER -> true;
            default -> false;
        };
    }

    /** Place type of a searchable container, identifying a generated one from the city plan when not marked yet. */
    public PlaceType identify(Block block) {
        if (!candidate(block) || !plugin.scenario().isScenarioWorld(block.getWorld())) return null;
        if (!(block.getState(false) instanceof TileState tile)) return null;
        PersistentDataContainer data = tile.getPersistentDataContainer();
        if (data.has(plugin.keys().playerPlaced) || plugin.supplyDrops().isDelivery(tile)
                || tile instanceof Chest chest && plugin.treasures().isCache(chest)) return null;
        String stored = data.get(plugin.keys().searchPlace, PersistentDataType.STRING);
        if (stored != null) return PlaceType.byId(stored);
        if (!(block.getWorld().getGenerator() instanceof GroundZeroGenerator)) return null;
        var city = CityLayout.of(block.getWorld());
        PlaceType planned = city.placeAt(block.getX(), block.getY(), block.getZ());
        // A private chest can occupy an unconverted roof. Coordinates alone never grant a roll.
        if (planned != null && !AtticUpgrade.searchable(city, tile)) return null;
        // V8 barrels can coincide with private storage in an older basement skipped by the upgrade.
        if (planned != null && planned != PlaceType.CELLAR
                && city.apartmentLevel(block.getX(), block.getY(), block.getZ()).orElse(0) == -1
                && !ApartmentCellarUpgrade.installed(block)) return null;
        // An older city can have storage at the same coordinates without a generated sublevel.
        if (planned == PlaceType.SUBLEVEL && !CityLayout.sublevelShell(
                block.getRelative(0, -1, 0).getType(), block.getRelative(0, 3, 0).getType())) return null;
        return planned;
    }

    private boolean mayTrack(Player owner, Location at) {
        return plugin.scenario().isEnabled() && plugin.clock().running() && owner != null && owner.isOnline()
                && !owner.isDead() && plugin.sessions().isSurvivor(owner) && !plugin.sessions().isTransitioning(owner)
                && at != null && owner.getWorld().equals(at.getWorld());
    }

    /** One scan on command, in at most 5 × 5 already loaded chunks. No rolls, restocks or chunk tickets. */
    public Location nearestUnsearched(Player owner, Location origin) {
        return mayTrack(owner, origin) ? scan(owner, origin) : null;
    }

    private Location scan(Player owner, Location origin) {
        World world = origin.getWorld();
        int x = origin.getBlockX(), z = origin.getBlockZ();
        List<Location> spots = new ArrayList<>();
        for (int cx = (x - SCENT_RADIUS) >> 4; cx <= (x + SCENT_RADIUS) >> 4; cx++) {
            for (int cz = (z - SCENT_RADIUS) >> 4; cz <= (z + SCENT_RADIUS) >> 4; cz++) {
                if (!world.isChunkLoaded(cx, cz)) continue;
                for (BlockState tile : world.getChunkAt(cx, cz).getTileEntities(SearchService::candidate, false))
                    spots.add(tile.getLocation().add(.5, .5, .5));
            }
        }
        return closest(origin, spots, target -> available(owner, target));
    }

    /** Try nearer candidates first. Identifying an unmarked container may replay a whole building plan. */
    static Location closest(Location origin, List<Location> spots, Predicate<Location> eligible) {
        var from = origin.toVector();
        return spots.stream()
                .filter(p -> p.toVector().distanceSquared(from) <= SCENT_RADIUS * SCENT_RADIUS)
                .sorted(Comparator.comparingDouble((Location p) -> p.toVector().distanceSquared(from))
                        .thenComparingDouble(Location::getX).thenComparingDouble(Location::getY).thenComparingDouble(Location::getZ))
                .filter(eligible).findFirst().orElse(null);
    }

    /** Recheck this block alone while following a trail. Another survivor may already have searched it. */
    public boolean stillUnsearched(Player owner, Location target) {
        return mayTrack(owner, target) && available(owner, target);
    }

    private boolean available(Player owner, Location target) {
        World world = target.getWorld();
        if (!world.isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4) || !world.getWorldBorder().isInside(target)) return false;
        Block block = target.getBlock();
        if (!candidate(block) || !(block.getState(false) instanceof Container tile) || tile.isLocked()) return false;
        var data = tile.getPersistentDataContainer();
        if (data.has(plugin.keys().playerPlaced) || (data.has(plugin.keys().searchRolled) && !due(data, plugin.clock().now()))
                || plugin.supplyDrops().isDelivery(tile) || block.getType() == Material.DISPENSER && MetroFurniture.dispenserAt(block) != null
                || plugin.placed().get(block) != null || !plugin.teams().mayAlterClaim(owner, block)) return false;
        // A vanilla loot table can populate on inventory access. Never inspect such inventories.
        if (tile instanceof Lootable loot && loot.getLootTable() != null) return false;
        if (tile instanceof Chest chest) {
            if (chest.isBlocked()) return false;
            if (plugin.treasures().isCache(chest))
                return plugin.treasures().canTrack(owner, chest) && !chest.getBlockInventory().isEmpty();
        }
        return localInventory(tile).isEmpty() && identify(block) != null;
    }

    /** Paper fixture. No owner means no claim or quest permissions. */
    public String scentTest(Location base) {
        World world = base.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.getServer().getOnlinePlayers().isEmpty())
            throw new IllegalStateException("Test de pistage réservé à une ville vide");
        Location origin = base.getBlock().getLocation().add(.5, .5, .5);
        List<Block> blocks = new ArrayList<>();
        try {
            for (int i = 1; i <= 4; i++) {
                Block block = origin.getBlock().getRelative(i, 0, 0);
                if (!block.getType().isAir()) throw new IllegalStateException("Site de pistage occupé");
                blocks.add(block);
                block.setType(i == 3 ? Material.CHEST : Material.BARREL, false);
                mark(block, PlaceType.HOUSE, null);
            }
            Container personal = (Container) blocks.getFirst().getState();
            personal.getPersistentDataContainer().set(plugin.keys().playerPlaced, PersistentDataType.BOOLEAN, true);
            personal.update(false, false);
            Container storage = (Container) blocks.get(1).getState(false);
            localInventory(storage).setItem(0, ItemStack.of(Material.DIAMOND));
            Block near = blocks.get(2), far = blocks.get(3);
            Location nearest = scan(null, origin);
            if (nearest == null || !near.equals(nearest.getBlock()) || !available(null, nearest)
                    || !localInventory((Container) near.getState(false)).isEmpty())
                throw new IllegalStateException("Piste incorrecte ou butin tiré pendant la recherche");
            if (!roll(near) || available(null, nearest)) throw new IllegalStateException("Piste maintenue après fouille");
            localInventory((Container) near.getState(false)).clear();
            if (available(null, nearest)) throw new IllegalStateException("Piste avant réassort");
            Location second = scan(null, origin);
            if (second == null || !far.equals(second.getBlock())) throw new IllegalStateException("Deuxième piste incorrecte");
            far.setType(Material.AIR, false);
            if (available(null, second) || scan(null, origin) != null)
                throw new IllegalStateException("Piste maintenue après destruction");
            age(near, plugin.settings().search().refillMs());
            if (!available(null, nearest) || !localInventory((Container) near.getState(false)).isEmpty()
                    || !roll(near) || roll(near))
                throw new IllegalStateException("Réassort en secteur occupé ou pistage incorrect");
            for (var material : List.of(Material.DISPENSER, Material.DROPPER)) {
                far.setType(material, false);
                mark(far, PlaceType.KITCHEN, null);
                if (identify(far) != PlaceType.KITCHEN || !roll(far) || roll(far))
                    throw new IllegalStateException("Fouille incorrecte · " + material);
                localInventory((Container) far.getState(false)).clear();
                far.setType(Material.AIR, false);
            }
            return "Coffre puis tonneau, stockage privé ignoré, casse détectée, distributeur et dropper fouillés une seule fois";
        } finally {
            for (Block block : blocks) {
                if (block.getState(false) instanceof Container tile) localInventory(tile).clear();
                block.setType(Material.AIR, false);
            }
        }
    }

    /** Work on physical halves: a player-placed extension must never inherit its neighbour's loot. */
    private static List<Block> blocks(Inventory inventory) {
        List<Block> blocks = new ArrayList<>(2);
        InventoryHolder holder = inventory.getHolder(false);
        if (holder instanceof DoubleChest chest) {
            if (chest.getLeftSide(false) instanceof BlockInventoryHolder left) blocks.add(left.getBlock());
            if (chest.getRightSide(false) instanceof BlockInventoryHolder right) blocks.add(right.getBlock());
        } else if (holder instanceof BlockInventoryHolder block) blocks.add(block.getBlock());
        return blocks;
    }

    public static Inventory localInventory(Container container) {
        return container instanceof Chest chest ? chest.getBlockInventory() : container.getInventory();
    }

    /** Populate each generated half once. Used for normal and double-chest inventory opens. */
    public boolean rollInventory(Inventory inventory) {
        boolean rolled = false;
        for (Block block : blocks(inventory)) rolled |= roll(block);
        return rolled;
    }

    /** Writes the marker through a snapshot; call before filling the live inventory (the update restores the snapshot's items). */
    private void mark(Block block, PlaceType place, Long rolledAt) {
        BlockState snapshot = block.getState();
        if (!(snapshot instanceof TileState tile)) return;
        PersistentDataContainer data = tile.getPersistentDataContainer();
        data.set(plugin.keys().searchPlace, PersistentDataType.STRING, place.id());
        if (rolledAt != null) data.set(new org.bukkit.NamespacedKey(plugin, "stock_v2"), PersistentDataType.BOOLEAN, true);
        if (rolledAt == null) data.remove(plugin.keys().searchRolled);
        else data.set(plugin.keys().searchRolled, PersistentDataType.LONG, rolledAt);
        if (tile instanceof Container container && container.customName() == null) {
            String label = switch (place) {
                case SHOP, SUPERMARKET, MARKET -> "Rayon · " + place.label();
                default -> place.label();
            };
            if (data.has(Keys.ATTIC, PersistentDataType.BYTE)) label = switch (place) {
                case STOCKPILE -> "Grenier · Provisions";
                case HARDWARE -> "Grenier · Outillage";
                case SURVIVOR -> "Grenier · Poste de guet";
                default -> "Grenier · Récupération";
            };
            container.customName(Component.text(label));
        }
        tile.update(true, false);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Component title = null;
        for (Block block : blocks(event.getInventory())) {
            boolean named = block.getState(false) instanceof TileState tile && tile.getPersistentDataContainer().has(plugin.keys().searchPlace);
            if (roll(block) && !named && block.getState(false) instanceof Container container) title = container.customName();
        }
        // Keep the native view. Reopening it next tick could expose the loot after a profile change.
        if (title != null && event.titleOverride() == null) event.titleOverride(title);
    }

    private boolean due(PersistentDataContainer data, long now) {
        Long rolled = data.get(plugin.keys().searchRolled, PersistentDataType.LONG);
        return rolled != null && now - rolled >= plugin.settings().search().refillMs();
    }

    /** A player can keep a chest open across the deadline. Only inspect survivors' current views, never scan the city. */
    public void refreshOpen() {
        var world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) return;
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().canAssist(player)) continue;
            Inventory top = player.getOpenInventory().getTopInventory();
            for (Block block : blocks(top)) {
                if (block.getWorld() == world && block.getLocation().isChunkLoaded() && candidate(block)
                        && block.getState(false) instanceof Container tile && due(tile.getPersistentDataContainer(), plugin.clock().now()))
                    roll(block);
            }
        }
    }

    /** The shared lot is generated at most once per active interval. */
    public boolean roll(Block block) {
        MetroMarket market = block.getY() == Metro.FLOOR + 1 && block.getType() == Material.DISPENSER
                ? MetroFurniture.marketAt(block.getX(), block.getZ()) : null;
        return roll(block, market);
    }

    boolean roll(Block block, MetroMarket market) {
        PlaceType place = identify(block);
        if (place == null || !(block.getState(false) instanceof Container tile)) return false;
        if (place != PlaceType.SUBLEVEL || block.getType() != Material.DISPENSER) market = null;
        Inventory inventory = localInventory(tile);
        PersistentDataContainer data = tile.getPersistentDataContainer();
        if (data.has(plugin.keys().searchRolled)) {
            long now = plugin.clock().now();
            if (data.has(new org.bukkit.NamespacedKey(plugin, "stock_v2"))) {
                if (!due(data, now)) return false;
                return restock(block, place, tile, inventory, now, market);
            }
            mark(block, place, now);
            persist(block, fill(block, inventory, place, 3, null, market));
            return true;
        }
        mark(block, place, plugin.clock().now());
        persist(block, fill(block, inventory, place, -1, null, market));
        if (place == PlaceType.SURVIVOR) plugin.alarms().breach(block.getLocation().add(.5, .5, .5));
        return true;
    }

    /** The loot of one container, drawn but not yet placed: slot to stack. */
    private record Lot(java.util.Map<Integer, ItemStack> stacks, java.util.function.Function<ItemStack, String> name) {
        String key() {
            return stacks.values().stream().map(stack -> name.apply(stack) + "#" + stack.getAmount()).sorted().collect(java.util.stream.Collectors.joining(","));
        }

        String signature() {
            // Paper can reorder NBT on reload. Save the original items for value comparison, leaving
            // room for the slot and ID of each stack below the NBT string limit of 65,535 bytes.
            int budget = Math.min(MAX_SNAPSHOT, 60_000 / Math.max(1, stacks.size()));
            return stacks.entrySet().stream().map(e -> {
                var stack = e.getValue();
                String id = name.apply(stack);
                String signature = "item:" + Base64.getEncoder().encodeToString(stack.serializeAsBytes());
                if (signature.length() > budget) signature = fingerprint(stack);
                return e.getKey() + "|" + id + "|" + stack.getAmount() + "|" + signature;
            }).collect(java.util.stream.Collectors.joining(";"));
        }
    }

    private static final int MAX_SNAPSHOT = 16_384;

    /** Legacy lots and oversized custom items require an exact hash match to protect player deposits. */
    private static String fingerprint(ItemStack stack) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(stack.serializeAsBytes()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String nameOf(ItemStack stack) {
        String id = plugin.items().idOf(stack);
        return id != null ? id : stack.getType().getKey().toString();
    }

    /** Paper may reorder NBT components across restarts. Compare the decoded lot, including unique item IDs. */
    private boolean matches(ItemStack current, String signature, MetroMarket market) {
        if (signature.startsWith("item:")) {
            if (signature.length() > MAX_SNAPSHOT) return false;
            try {
                return current.equals(ItemStack.deserializeBytes(Base64.getDecoder().decode(signature.substring(5))));
            } catch (RuntimeException invalid) {
                return false;
            }
        }
        if (market == null) return fingerprint(current).equals(signature);
        // Only the original sealed rare cabinets predate snapshots. Players cannot deposit into these
        // machines. Require the exact signed slot, item ID and quantity checked by restock, plus the allowlist.
        return market == MetroMarket.RARE && signature.matches("[0-9a-f]{64}")
                && market.price(plugin.items().idOf(current)) > 0;
    }

    private void persist(Block block, Lot lot) {
        if (!(block.getState() instanceof TileState tile)) return;
        tile.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(plugin, "stock_sig"), PersistentDataType.STRING, lot.signature());
        tile.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(plugin, "stock_key"), PersistentDataType.STRING, lot.key());
        tile.update(true, false);
    }

    /**
     * Restock: stacks of the previous lot that nobody touched are replaced by a new, different lot (when the table
     * allows it); anything a player deposited or moved keeps its slot, and new loot only takes free slots. A chest the
     * players emptied and turned into storage (nothing of the lot left, their own items inside) is left alone.
     */
    private boolean restock(Block block, PlaceType place, Container tile, Inventory inventory, long now, MetroMarket market) {
        PersistentDataContainer data = tile.getPersistentDataContainer();
        String signature = data.get(new org.bukkit.NamespacedKey(plugin, "stock_sig"), PersistentDataType.STRING);
        String previous = data.get(new org.bukkit.NamespacedKey(plugin, "stock_key"), PersistentDataType.STRING);
        java.util.Set<Integer> untouched = new java.util.HashSet<>();
        if (signature != null && !signature.isEmpty()) {
            for (String part : signature.split(";")) {
                String[] fields = part.split("\\|");
                if (fields.length != 3 && fields.length != 4) continue;
                try {
                    int slot = Integer.parseInt(fields[0]);
                    ItemStack current = inventory.getItem(slot);
                    if (current != null && nameOf(current).equals(fields[1]) && current.getAmount() == Integer.parseInt(fields[2])
                            && (fields.length == 3 || matches(current, fields[3], market))) untouched.add(slot);
                } catch (NumberFormatException | IndexOutOfBoundsException ignored) {
                    // A damaged record keeps the stack: nothing is lost.
                }
            }
        }
        int foreign = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack current = inventory.getItem(slot);
            if (current != null && !current.isEmpty() && !untouched.contains(slot)) foreign++;
        }
        boolean legacy = signature == null || signature.isEmpty();
        if (foreign > 0 && (legacy || untouched.isEmpty())) return false;
        mark(block, place, now);
        for (int slot : untouched) inventory.setItem(slot, null);
        persist(block, fill(block, inventory, place, -1, previous, market));
        return true;
    }

    /** SelfTest supplies an empty test chest away from the residential plots. */
    public String verifyWeaponRestock(Container test) {
        for (String id : List.of(ItemRegistry.PISTOL, ItemRegistry.SHOTGUN, ItemRegistry.SMG)) {
            localInventory(test).clear();
            verifyGunRestock(test, id);
        }
        return "Trois armes à feu chargées, réassort unique et dépôts personnels conservés";
    }

    private void verifyGunRestock(Container test, String id) {
        Block block = test.getBlock();
        Inventory inventory = localInventory(test);
        long interval = plugin.settings().search().refillMs();
        var weapon = plugin.items().loot("apocalypse:" + id, 1);
        int rounds = plugin.firearms().loaded(weapon);
        if (rounds < Ammo.FOUND_MIN || rounds > Ammo.FOUND_MAX)
            throw new IllegalStateException("Chargeur incorrect pour " + id);
        var deposit = plugin.items().create(id, 1);
        mark(block, PlaceType.BEDROOM, plugin.clock().now());
        inventory.setItem(0, weapon);
        var outfit = plugin.items().create(ItemRegistry.OUTFIT_SCOUT, 1);
        inventory.setItem(1, outfit);
        persist(block, new Lot(java.util.Map.of(0, weapon, 1, outfit), this::nameOf));
        inventory.setItem(0, deposit);
        age(block, interval);
        if (!roll(block) || roll(block) || !deposit.equals(inventory.getItem(0)))
            throw new IllegalStateException("Dépôt confondu avec l'arme d'origine " + id);
        inventory.clear();
        inventory.setItem(0, weapon);
        persist(block, new Lot(java.util.Map.of(0, weapon), this::nameOf));
        age(block, interval);
        if (!roll(block) || roll(block) || inventory.containsAtLeast(weapon, 1))
            throw new IllegalStateException("Réassort incorrect pour " + id);
    }

    /** Makes the container due again by moving its last roll back in time (administration and self-test). */
    public void age(Block block, long ms) {
        if (!(block.getState() instanceof TileState tile) || !tile.getPersistentDataContainer().has(plugin.keys().searchRolled)) return;
        tile.getPersistentDataContainer().set(plugin.keys().searchRolled, PersistentDataType.LONG, plugin.clock().now() - ms);
        tile.update(true, false);
    }

    /** Empties a searchable container and makes it due again (administration and self-test). */
    public void reset(Block block) {
        PlaceType place = identify(block);
        if (place == null || !(block.getState(false) instanceof Container container)) return;
        localInventory(container).clear();
        mark(block, place, null);
    }

    private Lot fill(Block block, Inventory inventory, PlaceType place, int fixedRolls, String previous, MetroMarket market) {
        if (market != null && market != MetroMarket.RARE) {
            // One sealed unit per slot so purchases never change the fingerprint of remaining stock.
            var placed = new java.util.LinkedHashMap<Integer, ItemStack>();
            int slot = 0;
            for (var product : market.products()) for (int i = 0; i < product.capacity(); i++, slot++) {
                var existing = inventory.getItem(slot);
                if (existing != null && !existing.isEmpty()) continue;
                var item = plugin.items().create(product.item(), 1);
                inventory.setItem(slot, item);
                placed.put(slot, item);
            }
            return new Lot(placed, this::nameOf);
        }
        final String find;
        final Reserve reserve;
        if (fixedRolls < 0 && block.getWorld().getGenerator() instanceof GroundZeroGenerator) {
            if (place == PlaceType.SUBLEVEL && block.getType() == Material.BARREL && SewerCaches.stock(plugin, block)) {
                // Decide the bonus once even if the new stock matches the previous lot.
                boolean bonus = random.nextDouble() < plugin.settings().loot().bonusRollChance();
                return stock(inventory, previous, free -> plugin.loot().sewerLoot(free, bonus));
            }
            var city = CityLayout.of(block.getWorld());
            var level = city.apartmentLevel(block.getX(), block.getY(), block.getZ());
            boolean chest = block.getType() == Material.CHEST;
            if (city.residentialCellar(block.getX(), block.getY(), block.getZ(), place, block.getType())
                    && (chest || level.orElse(0) != -1 || ApartmentCellarUpgrade.installed(block)))
                reserve = Reserve.CELLAR;
            else if (level.orElse(-1) >= 0 && (chest || block.getType() == Material.BARREL))
                reserve = Reserve.apartment(place, city.apartmentStyle(block.getX(), block.getY(), block.getZ()));
            else reserve = Reserve.NONE;
            if (level.isPresent())
                find = ApartmentLoot.roomFind(place, level.getAsInt(), plugin.settings().loot().bonusRollChance(), chest, random);
            else if (chest && city.houseChest(block.getX(), block.getY(), block.getZ(), place))
                find = LootRules.houseFind(random, false);
            else find = null;
        } else {
            reserve = Reserve.NONE;
            find = null;
        }
        return stock(inventory, previous, free -> {
            var lot = plugin.loot().containerLoot(place, fixedRolls, free, find, reserve);
            return fixedRolls < 0 && market == null && place != PlaceType.SUBLEVEL ? pad(inventory, place, free, lot, reserve) : lot;
        });
    }

    private List<ItemStack> pad(Inventory inventory, PlaceType place, int free, List<ItemStack> lot, Reserve reserve) {
        int target = CommonStock.target(inventory.getSize(), free);
        if (lot.size() >= target) return lot;
        var result = new ArrayList<>(lot);
        if (plugin.scenario().generatedCity() && LootRules.cityMap(place, reserve, target - result.size(), random))
            result.add(plugin.items().create(ItemRegistry.CITY_MAP, 1));
        while (result.size() < target) result.add(new ItemStack(CommonStock.draw(place, random)));
        return result;
    }

    private Lot stock(Inventory inventory, String previous, IntFunction<List<ItemStack>> contents) {
        Lot lot = draw(inventory, contents);
        for (int attempt = 0; attempt < 4 && previous != null && lot.key().equals(previous) && !lot.stacks().isEmpty(); attempt++)
            lot = draw(inventory, contents);
        for (var entry : lot.stacks().entrySet()) inventory.setItem(entry.getKey(), entry.getValue());
        return lot;
    }

    private Lot draw(Inventory inventory, IntFunction<List<ItemStack>> contents) {
        java.util.Map<Integer, ItemStack> placed = new java.util.LinkedHashMap<>();
        List<Integer> free = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack current = inventory.getItem(slot);
            if (current == null || current.isEmpty()) free.add(slot);
        }
        for (ItemStack stack : contents.apply(free.size()))
            placed.put(free.remove(random.nextInt(free.size())), stack);
        return new Lot(placed, this::nameOf);
    }

    /** Double-click on an item of a container: it goes straight into the player's inventory (the first click picked it up). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDoubleClick(InventoryClickEvent event) {
        if (event.getClick() != ClickType.DOUBLE_CLICK || !(event.getWhoClicked() instanceof Player player)
                || !plugin.scenario().isScenarioWorld(player.getWorld())) return;
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof BlockInventoryHolder holder) || event.getClickedInventory() != top) return;
        event.setCancelled(true);
        var id = player.getUniqueId();
        String run = plugin.sessions().runOf(player);
        Location at = holder.getBlock().getLocation().add(.5, .5, .5);
        ItemStack expected = player.getItemOnCursor().clone();
        if (run == null || expected.isEmpty() || !mayTrack(player, at)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Player current = plugin.getServer().getPlayer(id);
            if (!mayTrack(current, at) || !run.equals(plugin.sessions().runOf(current)) || !at.isChunkLoaded()
                    || current.getLocation().distanceSquared(at) > 64 || current.getOpenInventory().getTopInventory() != top
                    || !current.getItemOnCursor().equals(expected)) return;
            var left = current.getInventory().addItem(expected);
            current.setItemOnCursor(left.isEmpty() ? null : left.values().iterator().next());
        });
    }

    /** Imported dispensers are storage props. Player-built redstone remains functional. */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        if ((block.getType() == Material.DISPENSER || block.getType() == Material.DROPPER)
                && identify(block) != null) event.setCancelled(true);
    }

    /** Native breaking releases the inventory exactly once, including unopened generated loot. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (event.isDropItems()) roll(event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> identify(block) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> identify(block) != null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!candidate(block) && block.getType() != Material.TRAPPED_CHEST) return;
        if (!plugin.scenario().isScenarioWorld(block.getWorld())) return;
        if (!(block.getState() instanceof TileState tile)) return;
        tile.getPersistentDataContainer().set(plugin.keys().playerPlaced, PersistentDataType.BOOLEAN, true);
        tile.update(true, false);
    }
}
