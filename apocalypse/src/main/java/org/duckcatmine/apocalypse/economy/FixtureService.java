package org.duckcatmine.apocalypse.economy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.core.PendingWork;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Sector;
import org.duckcatmine.apocalypse.vehicles.VehicleService;

/**
 * Street machines of Ground Zero: vending machines (rations, water), fuel pumps (cars and jerrycans) and the district
 * generators that bring them back after an outage. Each is a solid block column plus an invisible hitbox and a floating
 * label, placed once per chunk. Prices come from the configuration and are always shown before anything is paid.
 */
public final class FixtureService implements Listener {
    public enum Kind { VENDING, PUMP, GENERATOR }

    static final int REVISION = 1;
    private static final long POWER_CHECK_TICKS = 20;
    private static final java.util.Set<Material> SIDEWALK = java.util.Set.of(Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS,
            Material.MOSSY_STONE_BRICKS, Material.SMOOTH_STONE);

    record Fixture(UUID id, World world, Kind kind, int x, int y, int z) {
        Location at() {
            return new Location(world, x + 0.5, y, z + 0.5);
        }
    }

    private static final class Menu implements InventoryHolder {
        final Kind kind;
        final UUID fixture;
        UUID car;
        int canSlot = -1;
        int price;
        boolean confirming;
        int litres;
        Inventory inventory;

        Menu(Kind kind, UUID fixture) {
            this.kind = kind;
            this.fixture = fixture;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final DuckCatApocalypse plugin;
    private final Trade trade;
    private final PowerGrid power = new PowerGrid();
    private final NamespacedKey kindKey, stockKey, nextKey, labelKey, revKey;
    private final Map<UUID, Fixture> loaded = new HashMap<>();
    private final Map<Long, UUID> byBlock = new HashMap<>();
    private final LinkedHashSet<Long> pending = new LinkedHashSet<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final Map<UUID, UUID> served = new HashMap<>();
    private long ticks;
    private long nextOutage;

    public FixtureService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        this.trade = new Trade(plugin.items());
        kindKey = new NamespacedKey(plugin, "fixture");
        stockKey = new NamespacedKey(plugin, "fixture_stock");
        nextKey = new NamespacedKey(plugin, "fixture_next");
        labelKey = new NamespacedKey(plugin, "fixture_label");
        revKey = new NamespacedKey(plugin, "fixture_rev");
    }

    public Trade trade() {
        return trade;
    }

    public PowerGrid power() {
        return power;
    }

    private ApocalypseConfig.Economy eco() {
        return plugin.settings().economy();
    }

    public void start() {
        World world = plugin.scenario().world();
        nextOutage = System.currentTimeMillis() + eco().outageIntervalMinutes() * 30_000L;
        if (world == null) return;
        for (Entity entity : world.getEntities()) register(entity);
        for (Chunk chunk : world.getLoadedChunks()) consider(chunk);
    }

    public void stop() {
        loaded.clear();
        byBlock.clear();
        World world = plugin.scenario().world();
        if (world != null) for (Player player : world.getPlayers()) {
            if (darkened.containsKey(player.getUniqueId())) streetLights(player, new StreetLighting(0, false, false));
        }
        darkened.clear();
    }

    public int loadedCount(Kind kind) {
        return (int) loaded.values().stream().filter(f -> f.kind() == kind).count();
    }

    public int pendingCount() {
        return pending.size();
    }

    // ------------------------------------------------------------------ placement

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private boolean scenarioWorld(World world) {
        return plugin.scenario().isScenarioWorld(world) && world.getGenerator() instanceof GroundZeroGenerator;
    }

    private void consider(Chunk chunk) {
        if (!scenarioWorld(chunk.getWorld())) return;
        Integer rev = chunk.getPersistentDataContainer().get(revKey, PersistentDataType.INTEGER);
        if (rev == null || rev < REVISION) pending.add(key(chunk.getX(), chunk.getZ()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        consider(event.getChunk());
    }

    private boolean process(long chunkKey) {
        World world = plugin.scenario().world();
        if (world == null || !eco().enabled()) return false;
        int cx = (int) (chunkKey >> 32), cz = (int) (long) chunkKey;
        if (!world.isChunkLoaded(cx, cz)) return false;
        Chunk chunk = world.getChunkAt(cx, cz);
        Integer rev = chunk.getPersistentDataContainer().get(revKey, PersistentDataType.INTEGER);
        if (rev != null && rev >= REVISION) return false;
        try {
            CityLayout layout = CityLayout.of(world);
            for (int[] pump : layout.pumps(cx, cz)) placePump(world, pump[0], pump[1], pump[2]);
            for (CityLayout.VehicleSpot spot : layout.vehicles(cx, cz)) placeStreet(world, layout, spot);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Appareils du tronçon " + cx + "," + cz + " incomplets", e);
        }
        chunk.getPersistentDataContainer().set(revKey, PersistentDataType.INTEGER, REVISION);
        return true;
    }

    private void placePump(World world, int x, int y, int z) {
        if (world.getBlockAt(x, y, z).getType() != Material.IRON_BLOCK || world.getBlockAt(x, y + 1, z).getType() != Material.ANDESITE_WALL) return;
        if (near(world, x, y, z, 0.8)) return;
        spawn(world, Kind.PUMP, x, y, z, 2.0);
    }

    private void placeStreet(World world, CityLayout layout, CityLayout.VehicleSpot spot) {
        long h = spot.seed() * 0x9E3779B97F4A7C15L;
        Sector sector = layout.sectorAt((int) spot.centerX(), (int) spot.centerZ());
        int every = switch (sector) {
            case DOWNTOWN, MEDICAL -> 4;
            case INDUSTRIAL -> 5;
            case RESIDENTIAL, OUTSKIRTS -> 7;
            default -> 0;
        };
        boolean machine = every > 0 && Math.floorMod(h >>> 8, (long) every) == 0;
        boolean generator = !machine && every > 0 && Math.floorMod(h >>> 24, 11L) == 0;
        if (!machine && !generator) return;
        int[] at = sidewalk(world, layout, spot);
        if (at == null || near(world, at[0], at[1], at[2], 2.5)) return;
        spawn(world, machine ? Kind.VENDING : Kind.GENERATOR, at[0], at[1], at[2], machine ? 2.0 : 1.5);
    }

    /** The inner row of the pavement beside a parking spot: free air above a pavement block, two high. */
    private int[] sidewalk(World world, CityLayout layout, CityLayout.VehicleSpot spot) {
        boolean alongX = spot.alongX();
        double lineCoord = alongX ? spot.centerZ() : spot.centerX();
        int line = (int) (Math.round((lineCoord - CityLayout.CELL / 2.0) / CityLayout.CELL) * CityLayout.CELL + CityLayout.CELL / 2);
        int minAcross = alongX ? spot.minZ() : spot.minX();
        // A curved local street may place a bay one block nearer the former centre line.
        int outward = minAcross + (layout.modernStreets() ? 0 : 1) < line ? -1 : 1;
        int across = (outward < 0 ? minAcross : minAcross + 1) + outward * 2;
        int along = (int) Math.floor(alongX ? spot.centerX() : spot.centerZ());
        for (int shift : new int[] {0, 1, -1}) {
            int x = alongX ? along + shift : across, z = alongX ? across : along + shift, y = spot.y();
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            if (SIDEWALK.contains(world.getBlockAt(x, y - 1, z).getType()) && world.getBlockAt(x, y, z).isEmpty()
                    && world.getBlockAt(x, y + 1, z).isEmpty() && world.getBlockAt(x, y + 2, z).isEmpty()) return new int[] {x, y, z};
        }
        return null;
    }

    private boolean near(World world, int x, int y, int z, double radius) {
        for (Fixture f : loaded.values())
            if (f.world().equals(world) && Math.abs(f.x() - x) <= radius && Math.abs(f.z() - z) <= radius && Math.abs(f.y() - y) <= 3) return true;
        return false;
    }

    /** Spawns a machine: blocks (except pumps, which are gas station blocks), hitbox and label. */
    public Interaction spawn(World world, Kind kind, int x, int y, int z, double height) {
        switch (kind) {
            case VENDING -> {
                world.getBlockAt(x, y, z).setType(Material.RED_CONCRETE, false);
                world.getBlockAt(x, y + 1, z).setType(Material.SEA_LANTERN, false);
            }
            case GENERATOR -> {
                world.getBlockAt(x, y, z).setType(Material.ORANGE_CONCRETE, false);
                world.getBlockAt(x, y + 1, z).setType(Material.LIGHTNING_ROD, false);
            }
            default -> {
            }
        }
        Interaction hit = world.spawn(new Location(world, x + 0.5, y, z + 0.5), Interaction.class, e -> {
            e.setInteractionWidth(1.15f);
            e.setInteractionHeight((float) height);
            e.setResponsive(true);
            e.getPersistentDataContainer().set(kindKey, PersistentDataType.STRING, kind.name());
        });
        if (kind == Kind.VENDING) resetStock(hit, System.currentTimeMillis());
        register(hit);
        refresh(loaded.get(hit.getUniqueId()));
        return hit;
    }

    // ------------------------------------------------------------------ registry and labels

    private Kind kindOf(Entity entity) {
        String name = entity.getPersistentDataContainer().get(kindKey, PersistentDataType.STRING);
        if (name == null) return null;
        try {
            return Kind.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void register(Entity entity) {
        if (!(entity instanceof Interaction) || !entity.isValid()) return;
        Kind kind = kindOf(entity);
        if (kind == null) return;
        Location at = entity.getLocation();
        Fixture fixture = new Fixture(entity.getUniqueId(), entity.getWorld(), kind, at.getBlockX(), at.getBlockY(), at.getBlockZ());
        loaded.put(fixture.id(), fixture);
        byBlock.put(pack(fixture.x(), fixture.y(), fixture.z()), fixture.id());
        byBlock.put(pack(fixture.x(), fixture.y() + 1, fixture.z()), fixture.id());
        refresh(fixture);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (!scenarioWorld(event.getWorld())) return;
        for (Entity entity : event.getEntities()) register(entity);
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            Fixture fixture = loaded.remove(entity.getUniqueId());
            if (fixture == null) continue;
            byBlock.remove(pack(fixture.x(), fixture.y(), fixture.z()));
            byBlock.remove(pack(fixture.x(), fixture.y() + 1, fixture.z()));
        }
    }

    private boolean off(Fixture fixture) {
        return eco().outages() && power.isOff(fixture.x(), fixture.z(), System.currentTimeMillis());
    }

    private Component label(Fixture fixture, boolean off) {
        ApocalypseConfig.Economy eco = eco();
        Component dark = Component.text("HORS TENSION", NamedTextColor.RED);
        return switch (fixture.kind()) {
            case VENDING -> Component.text("Distributeur", NamedTextColor.AQUA).appendNewline().append(off ? dark
                    : Component.text("Ration " + eco.rationPrice() + " $ · Eau " + eco.waterPrice() + " $", NamedTextColor.WHITE));
            case PUMP -> Component.text("Pompe à essence", NamedTextColor.GOLD).appendNewline().append(off ? dark
                    : Component.text(eco.fuelPrice() + " $ le litre", NamedTextColor.WHITE).appendNewline()
                            .append(Component.text("Clic droit avec un jerrican", NamedTextColor.YELLOW)));
            case GENERATOR -> Component.text("Groupe électrogène", NamedTextColor.YELLOW).appendNewline().append(off
                    ? Component.text("ARRÊTÉ · " + eco.generatorLitres() + " L pour relancer", NamedTextColor.RED)
                    : Component.text("En marche", NamedTextColor.GREEN));
        };
    }

    /** Updates the label (creating it when missing) and the lit state of the blocks. */
    private void refresh(Fixture fixture) {
        if (fixture == null || !fixture.world().isChunkLoaded(fixture.x() >> 4, fixture.z() >> 4)) return;
        Entity hit = Bukkit.getEntity(fixture.id());
        if (hit == null) return;
        boolean off = off(fixture);
        String stored = hit.getPersistentDataContainer().get(labelKey, PersistentDataType.STRING);
        Entity found = stored == null ? null : Bukkit.getEntity(UUID.fromString(stored));
        TextDisplay display;
        if (found instanceof TextDisplay existing) display = existing;
        else {
            double height = fixture.kind() == Kind.GENERATOR ? 1.5 : 2.0;
            display = fixture.world().spawn(new Location(fixture.world(), fixture.x() + 0.5, fixture.y() + height + 0.35, fixture.z() + 0.5), TextDisplay.class, d -> {
                d.setBillboard(Display.Billboard.CENTER);
                d.setViewRange(0.3f);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setBackgroundColor(Color.fromARGB(120, 0, 0, 0));
                d.setShadowed(false);
                d.setLineWidth(180);
            });
            hit.getPersistentDataContainer().set(labelKey, PersistentDataType.STRING, display.getUniqueId().toString());
        }
        display.text(label(fixture, off));
        Block top = fixture.world().getBlockAt(fixture.x(), fixture.y() + 1, fixture.z());
        if (fixture.kind() == Kind.VENDING && (top.getType() == Material.SEA_LANTERN || top.getType() == Material.GRAY_CONCRETE))
            top.setType(off ? Material.GRAY_CONCRETE : Material.SEA_LANTERN, false);
        if (fixture.kind() == Kind.GENERATOR) {
            Block base = fixture.world().getBlockAt(fixture.x(), fixture.y(), fixture.z());
            if (base.getType() == Material.ORANGE_CONCRETE || base.getType() == Material.GRAY_CONCRETE)
                base.setType(off ? Material.GRAY_CONCRETE : Material.ORANGE_CONCRETE, false);
        }
    }

    private void refreshAll() {
        for (Fixture fixture : List.copyOf(loaded.values())) refresh(fixture);
    }

    /** A machine is only real while its blocks stand; a broken one is cleaned away. */
    private boolean intact(Fixture fixture, Interaction hit) {
        Material base = fixture.world().getBlockAt(fixture.x(), fixture.y(), fixture.z()).getType();
        boolean ok = switch (fixture.kind()) {
            case VENDING -> base == Material.RED_CONCRETE;
            case PUMP -> base == Material.IRON_BLOCK && fixture.world().getBlockAt(fixture.x(), fixture.y() + 1, fixture.z()).getType() == Material.ANDESITE_WALL;
            case GENERATOR -> base == Material.ORANGE_CONCRETE || base == Material.GRAY_CONCRETE;
        };
        if (ok) return true;
        String stored = hit.getPersistentDataContainer().get(labelKey, PersistentDataType.STRING);
        Entity label = stored == null ? null : Bukkit.getEntity(UUID.fromString(stored));
        if (label != null) label.remove();
        hit.remove();
        loaded.remove(fixture.id());
        byBlock.remove(pack(fixture.x(), fixture.y(), fixture.z()));
        byBlock.remove(pack(fixture.x(), fixture.y() + 1, fixture.z()));
        return false;
    }

    // ------------------------------------------------------------------ stock

    private static final String[] PRODUCTS = {ItemRegistry.RATION, ItemRegistry.WATER};

    private Map<String, Integer> stockOf(Entity hit) {
        Map<String, Integer> stock = new HashMap<>();
        String raw = hit.getPersistentDataContainer().get(stockKey, PersistentDataType.STRING);
        if (raw != null) for (String part : raw.split(";")) {
            String[] pair = part.split("=");
            if (pair.length == 2) {
                try {
                    stock.put(pair[0], Integer.parseInt(pair[1]));
                } catch (NumberFormatException ignored) {
                    // A damaged entry counts as empty.
                }
            }
        }
        return stock;
    }

    private void saveStock(Entity hit, Map<String, Integer> stock) {
        StringBuilder out = new StringBuilder();
        for (String product : PRODUCTS) out.append(out.isEmpty() ? "" : ";").append(product).append('=').append(stock.getOrDefault(product, 0));
        hit.getPersistentDataContainer().set(stockKey, PersistentDataType.STRING, out.toString());
    }

    private void resetStock(Entity hit, long now) {
        Map<String, Integer> stock = new HashMap<>();
        for (String product : PRODUCTS) stock.put(product, eco().vendingStock());
        saveStock(hit, stock);
        hit.getPersistentDataContainer().set(nextKey, PersistentDataType.LONG, now + eco().restockMinutes() * 60_000L);
    }

    /** The hourly resupply: a machine whose delay has passed is full again the next time anyone looks. */
    private Map<String, Integer> freshStock(Entity hit) {
        long now = System.currentTimeMillis();
        Long next = hit.getPersistentDataContainer().get(nextKey, PersistentDataType.LONG);
        if (next == null || now >= next) resetStock(hit, now);
        return stockOf(hit);
    }

    /** Read only already registered machines. A due delivery is available, but only opening the menu renews it. */
    public Location nearestWater(Location origin, double radius) {
        World world = origin.getWorld();
        if (!eco().enabled() || !plugin.scenario().isEnabled() || !scenarioWorld(world)) return null;
        double best = radius * radius;
        Fixture nearest = null;
        long now = System.currentTimeMillis();
        for (Fixture f : loaded.values()) {
            if (f.kind() != Kind.VENDING || f.world() != world) continue;
            double dx = f.x() + .5 - origin.getX(), dz = f.z() + .5 - origin.getZ();
            double distance = dx * dx + dz * dz;
            if (distance > best || off(f) || !world.isChunkLoaded(f.x() >> 4, f.z() >> 4)) continue;
            if (!(Bukkit.getEntity(f.id()) instanceof Interaction hit) || !hit.isValid()
                    || world.getType(f.x(), f.y(), f.z()) != Material.RED_CONCRETE) continue;
            Long next = hit.getPersistentDataContainer().get(nextKey, PersistentDataType.LONG);
            if (next != null && now < next && stockOf(hit).getOrDefault(ItemRegistry.WATER, 0) <= 0) continue;
            nearest = f;
            best = distance;
        }
        return nearest == null ? null : nearest.at();
    }

    private int price(String product) {
        return ItemRegistry.RATION.equals(product) ? eco().rationPrice() : eco().waterPrice();
    }

    // ------------------------------------------------------------------ interaction

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction hit) || kindOf(hit) == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) use(event.getPlayer(), hit);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlock(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND || block == null) return;
        UUID id = fixtureAt(block);
        if (id == null || !(Bukkit.getEntity(id) instanceof Interaction hit)) return;
        event.setCancelled(true);
        use(event.getPlayer(), hit);
    }

    // The block index is local to Ground Zero. The same coordinates in the classic world must remain untouched.
    private UUID fixtureAt(Block block) {
        return plugin.scenario().isScenarioWorld(block.getWorld()) ? byBlock.get(pack(block.getX(), block.getY(), block.getZ())) : null;
    }

    private boolean canUse(Player player) {
        return eco().enabled() && plugin.scenario().isEnabled() && plugin.sessions().isSurvivor(player)
                && !player.isDead() && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player);
    }

    private void use(Player player, Interaction hit) {
        Fixture fixture = loaded.get(hit.getUniqueId());
        if (fixture == null || !canUse(player) || !fixture.world().equals(player.getWorld())) return;
        long now = System.currentTimeMillis();
        Long last = lastClick.put(player.getUniqueId(), now);
        if (last != null && now - last < 300) return;
        if (!intact(fixture, hit)) {
            Text.warn(player, "Cet appareil est détruit.");
            return;
        }
        if (fixture.kind() == Kind.GENERATOR) {
            generator(player, fixture);
            return;
        }
        if (off(fixture)) {
            Text.warn(player, (fixture.kind() == Kind.PUMP ? "Pompe" : "Distributeur") + " hors tension : panne de courant dans le quartier. Cherche le groupe électrogène.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
            return;
        }
        if (fixture.kind() == Kind.VENDING) openVending(player, hit);
        else openPump(player, hit, null);
    }

    private void generator(Player player, Fixture fixture) {
        if (!off(fixture)) {
            Text.info(player, "Le groupe électrogène tourne : le quartier est sous tension.");
            return;
        }
        int need = eco().generatorLitres();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!plugin.items().is(hand, ItemRegistry.JERRYCAN) || plugin.items().fuel(hand) + 1e-6 < need) {
            Text.warn(player, "Panne de courant. Le groupe électrogène repart avec " + need + " L d'essence : tiens un jerrican assez plein en main.");
            return;
        }
        plugin.items().setFuel(hand, plugin.items().fuel(hand) - need);
        player.getInventory().setItemInMainHand(hand);
        long district = PowerGrid.district(fixture.x(), fixture.z());
        power.restore(district);
        refreshAll();
        fixture.world().playSound(fixture.at(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.4f);
        plugin.noise().emit(fixture.at(), 28, player);
        tell(district, "Le groupe électrogène est reparti : pompes et distributeurs fonctionnent de nouveau.");
        plugin.events().add("economy", player.getName() + " a rétabli le courant d'un quartier.");
    }

    private void tell(long district, String message) {
        World world = plugin.scenario().world();
        if (world == null) return;
        for (Player player : world.getPlayers())
            if (PowerGrid.district(player.getLocation().getBlockX(), player.getLocation().getBlockZ()) == district) Text.info(player, message);
    }

    // ------------------------------------------------------------------ vending menu

    private static ItemStack button(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = ItemStack.of(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) lines.add(Component.text(line, NamedTextColor.GRAY).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    private void openVending(Player player, Interaction hit) {
        Menu menu = new Menu(Kind.VENDING, hit.getUniqueId());
        menu.inventory = Bukkit.createInventory(menu, 27, Component.text("Distributeur", NamedTextColor.DARK_AQUA));
        renderVending(menu.inventory, hit, player);
        player.openInventory(menu.inventory);
    }

    private void renderVending(Inventory inventory, Interaction hit, Player player) {
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY, List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, filler);
        Map<String, Integer> stock = freshStock(hit);
        int[] slots = {11, 15};
        for (int n = 0; n < PRODUCTS.length; n++) {
            String product = PRODUCTS[n];
            int left = stock.getOrDefault(product, 0);
            ItemStack shown = plugin.items().create(product, 1);
            ItemMeta meta = shown.getItemMeta();
            var details = new ArrayList<Component>();
            details.add(Component.text("Prix · " + price(product) + " $", left > 0 ? NamedTextColor.GREEN : NamedTextColor.RED));
            details.add(Component.text(left > 0 ? "Stock · " + left : "ÉPUISÉ", NamedTextColor.GRAY));
            if (ItemRegistry.WATER.equals(product)) details.add(Component.text("+50 points d’hydratation", NamedTextColor.AQUA));
            meta.lore(details);
            shown.setItemMeta(meta);
            inventory.setItem(slots[n], shown);
        }
        inventory.setItem(22, button(Material.PAPER, "Tes billets : " + trade.balance(player.getInventory()) + " $", NamedTextColor.GREEN,
                List.of("Clique sur un produit pour l'acheter.")));
    }

    /** One sale out of a machine's real stock: nothing changes unless the whole purchase goes through. */
    Trade.Result sell(Inventory buyer, Interaction hit, String product) {
        return trade.buy(buyer, plugin.items().create(product, 1), price(product), () -> freshStock(hit).getOrDefault(product, 0), left -> {
            Map<String, Integer> fresh = stockOf(hit);
            fresh.put(product, left);
            saveStock(hit, fresh);
        });
    }

    private void buy(Player player, Menu menu, int index) {
        if (!(Bukkit.getEntity(menu.fixture) instanceof Interaction hit) || !loaded.containsKey(hit.getUniqueId())) {
            player.closeInventory();
            return;
        }
        Fixture fixture = loaded.get(hit.getUniqueId());
        if (off(fixture)) {
            Text.warn(player, "Panne de courant : le distributeur s'éteint.");
            player.closeInventory();
            return;
        }
        String product = PRODUCTS[index];
        Trade.Result result = sell(player.getInventory(), hit, product);
        switch (result) {
            case OK -> {
                Text.good(player, plugin.items().label(product) + " : " + price(product) + " $ payés. Il en reste " + stockOf(hit).getOrDefault(product, 0) + ".");
                player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_DISPENSE, 0.9f, 1.2f);
            }
            case SOLD_OUT -> Text.warn(player, "Épuisé.");
            case BROKE -> Text.warn(player, "Solde insuffisant : il te faut " + price(product) + " $, tu en as " + trade.balance(player.getInventory()) + ".");
            case FULL -> Text.warn(player, "Ton inventaire est plein : rien n'a été débité.");
        }
        renderVending(menu.inventory, hit, player);
    }

    // ------------------------------------------------------------------ pump menu

    private int room(Player player, Menu menu) {
        if (menu.car != null) {
            VehicleService.Ride ride = plugin.vehicles().ride(menu.car);
            return ride == null ? 0 : Prices.room(ride.capacity(), ride.fuel());
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (player.getInventory().getHeldItemSlot() != menu.canSlot || !plugin.items().singleCan(hand)) return 0;
        return Prices.room(plugin.settings().play().vehicles().jerrycanLitres(), plugin.items().fuel(hand));
    }

    private void openPump(Player player, Interaction hit, UUID car) {
        Menu menu = new Menu(Kind.PUMP, hit.getUniqueId());
        if (car != null) menu.car = car;
        else {
            VehicleService.Ride ride = plugin.vehicles().drivenBy(player);
            if (ride != null) menu.car = ride.id();
            else if (plugin.items().singleCan(player.getInventory().getItemInMainHand())) menu.canSlot = player.getInventory().getHeldItemSlot();
            else {
                Text.info(player, "Pompe : " + eco().fuelPrice() + " $ le litre. Arrive en voiture, ou tiens un jerrican en main.");
                return;
            }
        }
        int room = room(player, menu);
        if (room <= 0) {
            Text.info(player, menu.car == null ? "Ton jerrican ne peut plus recevoir un litre entier." : "Le réservoir ne peut plus recevoir un litre entier.");
            return;
        }
        menu.litres = Math.max(1, Prices.affordable(trade.balance(player.getInventory()), eco().fuelPrice(), room));
        menu.inventory = Bukkit.createInventory(menu, 27, Component.text("Pompe à essence", NamedTextColor.GOLD));
        renderPump(menu, player);
        player.openInventory(menu.inventory);
    }

    private void renderPump(Menu menu, Player player) {
        Inventory inventory = menu.inventory;
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY, List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, filler);
        int room = room(player, menu), perLitre = eco().fuelPrice();
        menu.price = perLitre;
        menu.litres = Prices.litres(menu.litres, room);
        int cost = Prices.fuelCost(menu.litres, perLitre), balance = trade.balance(player.getInventory());
        String target;
        if (menu.car != null) {
            VehicleService.Ride ride = plugin.vehicles().ride(menu.car);
            target = ride == null ? "Véhicule" : "Réservoir : " + Math.round(ride.fuel()) + " / " + Math.round(ride.capacity()) + " L";
        } else {
            ItemStack hand = player.getInventory().getItemInMainHand();
            target = "Jerrican : " + Math.round(plugin.items().fuel(hand)) + " / " + Math.round(plugin.settings().play().vehicles().jerrycanLitres()) + " L";
        }
        inventory.setItem(4, button(menu.car == null ? Material.BUCKET : Material.BARREL, target, NamedTextColor.GOLD,
                List.of(perLitre + " $ le litre", "Place disponible pour " + room + " L", "Tu possèdes " + balance + " $.")));
        inventory.setItem(10, button(Material.RED_STAINED_GLASS_PANE, "- 5 L", NamedTextColor.RED, List.of()));
        inventory.setItem(11, button(Material.RED_STAINED_GLASS_PANE, "- 1 L", NamedTextColor.RED, List.of()));
        inventory.setItem(13, button(Material.LAVA_BUCKET, menu.litres + " L = " + cost + " $", cost <= balance ? NamedTextColor.GREEN : NamedTextColor.RED,
                List.of(cost <= balance ? "Il te restera " + (balance - cost) + " $." : "Il te manque " + (cost - balance) + " $.")));
        inventory.setItem(15, button(Material.LIME_STAINED_GLASS_PANE, "+ 1 L", NamedTextColor.GREEN, List.of()));
        inventory.setItem(16, button(Material.LIME_STAINED_GLASS_PANE, "+ 5 L", NamedTextColor.GREEN, List.of()));
        int affordable = Prices.affordable(balance, perLitre, room);
        inventory.setItem(19, button(Material.EMERALD, "Mon budget · " + affordable + " L", NamedTextColor.YELLOW, List.of("Choisit le maximum selon tes billets.")));
        inventory.setItem(20, button(Material.WATER_BUCKET, "Plein (" + room + " L)", NamedTextColor.AQUA, List.of("Le plein coûte " + Prices.fuelCost(room, perLitre) + " $.")));
        inventory.setItem(22, button(Material.EMERALD_BLOCK, "Confirmer · " + menu.litres + " L pour " + cost + " $",
                cost <= balance && menu.litres > 0 ? NamedTextColor.GREEN : NamedTextColor.RED, List.of("Rien n'est payé avant ce clic.")));
        inventory.setItem(24, button(Material.BARRIER, "Annuler", NamedTextColor.RED, List.of()));
    }

    private void confirmPump(Player player, Menu menu) {
        Fixture fixture = loaded.get(menu.fixture);
        if (!canUse(player) || fixture == null || fixture.kind() != Kind.PUMP || !fixture.world().equals(player.getWorld())
                || !(Bukkit.getEntity(menu.fixture) instanceof Interaction hit) || !intact(fixture, hit)) {
            player.closeInventory();
            return;
        }
        if (off(fixture)) {
            Text.warn(player, "Panne de courant : la pompe s'arrête, rien n'est débité.");
            player.closeInventory();
            return;
        }
        double reach = menu.car != null ? 9 : 5;
        VehicleService.Ride ride = plugin.vehicles().drivenBy(player);
        if (menu.car != null && (ride == null || !menu.car.equals(ride.id()) || Math.abs(ride.speed()) > 0.12)) {
            Text.warn(player, "Reste au volant du véhicule arrêté pour faire le plein. Aucun débit.");
            player.closeInventory();
            return;
        }
        Location where = menu.car != null ? ride.at() : player.getLocation();
        if (where == null || !where.getWorld().equals(fixture.world()) || where.distance(fixture.at()) > reach) {
            Text.warn(player, "Tu t'es éloigné de la pompe : rien n'est débité.");
            player.closeInventory();
            return;
        }
        int litres = menu.litres;
        if (litres <= 0 || litres > room(player, menu)) {
            Text.info(player, "Quantité indisponible. Aucun débit.");
            player.closeInventory();
            return;
        }
        if (menu.price != eco().fuelPrice()) {
            Text.warn(player, "Le prix a changé. Vérifie le nouveau montant avant de confirmer.");
            renderPump(menu, player);
            return;
        }
        int cost = Prices.fuelCost(litres, menu.price);
        if (trade.balance(player.getInventory()) < cost) {
            Text.warn(player, "Solde insuffisant : " + litres + " L coûtent " + cost + " $, tu en as " + trade.balance(player.getInventory()) + ".");
            renderPump(menu, player);
            return;
        }
        int delivered = litres;
        if (menu.car != null) {
            if (!trade.charge(player.getInventory(), cost)) return;
            delivered = (int) Math.round(plugin.vehicles().addFuel(menu.car, litres));
        } else if (!fillCan(player.getInventory(), menu.canSlot, litres)) {
            Text.warn(player, "Remplissage impossible. Aucun débit.");
            player.closeInventory();
            return;
        }
        if (delivered < litres) trade.pay(player.getInventory(), Prices.fuelCost(litres - delivered, eco().fuelPrice()));
        player.playSound(player.getLocation(), Sound.ITEM_BUCKET_EMPTY_LAVA, 1f, 1.1f);
        plugin.noise().emit(fixture.at(), 12, player);
        Text.good(player, "Livré : " + delivered + " L pour " + Prices.fuelCost(delivered, eco().fuelPrice()) + " $.");
        player.closeInventory();
    }

    /** Main thread only. Prepare the replacement before charging and publish it in the same slot. */
    private boolean fillCan(Inventory inventory, int slot, int litres) {
        ItemStack can = inventory.getItem(slot);
        if (!plugin.items().singleCan(can) || litres <= 0) return false;
        double before = plugin.items().fuel(can);
        if (litres > Prices.room(plugin.settings().play().vehicles().jerrycanLitres(), before)) return false;
        ItemStack filled = can.clone();
        plugin.items().setFuel(filled, before + litres);
        if (!trade.charge(inventory, Prices.fuelCost(litres, eco().fuelPrice()))) return false;
        inventory.setItem(slot, filled);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Menu menu) || !(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getInventory() || menu.confirming) return;
        int slot = event.getSlot();
        if (menu.kind == Kind.VENDING) {
            if (slot == 11) buy(player, menu, 0);
            else if (slot == 15) buy(player, menu, 1);
            return;
        }
        switch (slot) {
            case 10 -> menu.litres -= 5;
            case 11 -> menu.litres -= 1;
            case 15 -> menu.litres += 1;
            case 16 -> menu.litres += 5;
            case 19 -> menu.litres = Prices.affordable(trade.balance(player.getInventory()), eco().fuelPrice(), room(player, menu));
            case 20 -> menu.litres = room(player, menu);
            case 22 -> {
                // Close or replace the view after Bukkit finishes the click transaction. Ignore duplicate packets.
                menu.confirming = true;
                UUID id = player.getUniqueId();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Player current = Bukkit.getPlayer(id);
                    if (current == null || current.getOpenInventory().getTopInventory().getHolder(false) != menu) return;
                    menu.confirming = false;
                    confirmPump(current, menu);
                });
                return;
            }
            case 24 -> {
                player.closeInventory();
                return;
            }
            default -> {
                return;
            }
        }
        menu.litres = Prices.litres(menu.litres, room(player, menu));
        renderPump(menu, player);
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        darkened.remove(event.getPlayer().getUniqueId());
        lastClick.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        darkened.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
    }

    // ------------------------------------------------------------------ solid machines

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (fixtureAt(block) == null || event.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        event.setCancelled(true);
        Text.warn(event.getPlayer(), "Cet appareil est trop solide pour être cassé.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> fixtureAt(block) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> fixtureAt(block) != null);
    }

    // ------------------------------------------------------------------ outages and arrival at a pump

    /** Cuts the power of the district around a place; returns false when there is already an outage. */
    public boolean cut(Location at, int minutes) {
        long district = PowerGrid.district(at.getBlockX(), at.getBlockZ());
        if (power.isOff(at.getBlockX(), at.getBlockZ(), System.currentTimeMillis())) return false;
        power.cut(district, System.currentTimeMillis() + minutes * 60_000L);
        refreshAll();
        tell(district, "Panne de courant dans le quartier : pompes et distributeurs hors tension. Cherche le groupe électrogène et un jerrican d'essence.");
        plugin.events().add("economy", "Panne de courant dans un quartier (" + at.getBlockX() + ", " + at.getBlockZ() + ").");
        return true;
    }

    public boolean restore(Location at) {
        long district = PowerGrid.district(at.getBlockX(), at.getBlockZ());
        boolean was = power.restore(district);
        if (was) {
            refreshAll();
            tell(district, "Le courant est revenu dans le quartier.");
        }
        return was;
    }

    /** Replay the actual station drawings on Paper without loading their distant chunks. */
    private int verifyPumps(CityLayout layout) {
        int total = 0;
        for (CityLayout.Landmark spot : layout.landmarks()) {
            if (!spot.kind().equals("gas_station")) continue;
            var columns = new LinkedHashSet<Long>();
            for (int cx = (spot.x() - 17) >> 4; cx <= (spot.x() + 17) >> 4; cx++) {
                for (int cz = (spot.z() - 17) >> 4; cz <= (spot.z() + 17) >> 4; cz++) {
                    for (int[] pump : layout.pumps(cx, cz)) {
                        if ((pump[0] >> 4) != cx || (pump[2] >> 4) != cz || !columns.add(pack(pump[0], pump[1], pump[2])))
                            throw new IllegalStateException("Pompe mal indexée à " + pump[0] + ", " + pump[2]);
                    }
                }
            }
            if (columns.size() != 3) throw new IllegalStateException("Station " + spot + " avec " + columns.size() + " pompes");
            total += columns.size();
        }
        if (total != 24) throw new IllegalStateException("Nombre de pompes inattendu dans les huit stations : " + total);
        return total;
    }

    private void verifyRefill() {
        ItemRegistry items = plugin.items();
        Inventory bag = Bukkit.createInventory(null, 9);
        ItemStack can = items.create(ItemRegistry.JERRYCAN, 64);
        ItemStack kit = items.create(ItemRegistry.REPAIR_KIT, 64);
        if (!items.singleCan(can) || can.getMaxStackSize() != 1 || can.getType() != Material.PAPER || items.fuel(can) != 0
                || !items.is(kit, ItemRegistry.REPAIR_KIT) || kit.getType() != Material.PAPER || kit.getAmount() != 4)
            throw new IllegalStateException("Jerrican ou kit de réparation incorrect");
        double capacity = plugin.settings().play().vehicles().jerrycanLitres();
        items.setFuel(can, capacity + 12);
        if (items.fuel(can) != capacity) throw new IllegalStateException("Jerrican au-delà de sa capacité");
        items.setFuel(can, capacity - 1);
        bag.setItem(1, kit);
        bag.setItem(2, can);
        int price = eco().fuelPrice();
        if (price > 0 && fillCan(bag, 2, 1)) throw new IllegalStateException("Remplissage à crédit");
        trade.pay(bag, price * 2);
        if (fillCan(bag, 1, 1) || fillCan(bag, 2, 2) || trade.balance(bag) != price * 2 || items.fuel(bag.getItem(2)) != capacity - 1)
            throw new IllegalStateException("Débit ou remplissage invalide");
        if (!fillCan(bag, 2, 1) || fillCan(bag, 2, 1) || trade.balance(bag) != price || items.fuel(bag.getItem(2)) != capacity)
            throw new IllegalStateException("Débit et livraison du dernier litre");
    }

    /** Server self-test: the last ration, an empty purse, a full bag, fuel limits, a real machine and an outage. */
    public String selfTest(Location base) {
        World world = base.getWorld();
        int x = base.getBlockX(), y = base.getBlockY(), z = base.getBlockZ();
        ItemRegistry items = plugin.items();
        List<Entity> made = new ArrayList<>();
        try {
            Inventory first = Bukkit.createInventory(null, 36), second = Bukkit.createInventory(null, 36), poor = Bukkit.createInventory(null, 36), full = Bukkit.createInventory(null, 36);
            trade.pay(first, 10);
            trade.pay(second, 10);
            trade.pay(poor, 3);
            for (int slot = 0; slot < 36; slot++) full.setItem(slot, new ItemStack(Material.COBBLESTONE, 64));
            full.setItem(0, items.create(Trade.CASH, 10));
            int[] stock = {1};
            ItemStack ration = items.create(ItemRegistry.RATION, 1);
            Trade.Result a = trade.buy(first, ration, 6, () -> stock[0], n -> stock[0] = n);
            Trade.Result b = trade.buy(second, items.create(ItemRegistry.RATION, 1), 6, () -> stock[0], n -> stock[0] = n);
            if (a != Trade.Result.OK || b != Trade.Result.SOLD_OUT || trade.balance(first) != 4 || trade.balance(second) != 10 || stock[0] != 0)
                throw new IllegalStateException("dernière ration : " + a + "/" + b + ", soldes " + trade.balance(first) + "/" + trade.balance(second));
            stock[0] = 1;
            Trade.Result c = trade.buy(poor, items.create(ItemRegistry.RATION, 1), 6, () -> stock[0], n -> stock[0] = n);
            Trade.Result d = trade.buy(full, items.create(ItemRegistry.RATION, 1), 6, () -> stock[0], n -> stock[0] = n);
            if (c != Trade.Result.BROKE || d != Trade.Result.FULL || trade.balance(poor) != 3 || trade.balance(full) != 10 || stock[0] != 1)
                throw new IllegalStateException("solde ou sac plein : " + c + "/" + d + " sans débit attendu");
            if (Prices.room(45, 42) != 3 || Prices.room(20, 18) != 2 || Prices.litres(10, 3) != 3 || Prices.fuelCost(3, eco().fuelPrice()) != 3 * eco().fuelPrice())
                throw new IllegalStateException("Quantités de carburant incorrectes");
            verifyRefill();
            int pumps = verifyPumps(CityLayout.of(world));
            Interaction machine = spawn(world, Kind.VENDING, x, y, z, 2.0);
            made.add(machine);
            Fixture vending = loaded.get(machine.getUniqueId());
            Inventory buyer = Bukkit.createInventory(null, 36);
            trade.pay(buyer, 20);
            if (sell(buyer, machine, ItemRegistry.RATION) != Trade.Result.OK || trade.balance(buyer) != 20 - eco().rationPrice()
                    || freshStock(machine).get(ItemRegistry.RATION) != eco().vendingStock() - 1)
                throw new IllegalStateException("distributeur : achat, solde ou stock incorrects");
            Inventory thirsty = Bukkit.createInventory(null, 36);
            trade.pay(thirsty, eco().waterPrice());
            int chunks = world.getLoadedChunks().length;
            if (nearestWater(vending.at(), 0) == null || nearestWater(vending.at().add(3, 0, 0), 2) != null
                    || sell(thirsty, machine, ItemRegistry.WATER) != Trade.Result.OK || trade.balance(thirsty) != 0
                    || java.util.Arrays.stream(thirsty.getContents()).noneMatch(stack -> items.is(stack, ItemRegistry.WATER))
                    || stockOf(machine).get(ItemRegistry.WATER) != eco().vendingStock() - 1
                    || stockOf(machine).get(ItemRegistry.RATION) != eco().vendingStock() - 1)
                throw new IllegalStateException("Achat d’eau ou guidage incorrect");
            var empty = stockOf(machine);
            empty.put(ItemRegistry.WATER, 0);
            saveStock(machine, empty);
            if (nearestWater(vending.at(), 0) != null) throw new IllegalStateException("Distributeur épuisé signalé");
            machine.getPersistentDataContainer().set(nextKey, PersistentDataType.LONG, 0L);
            if (nearestWater(vending.at(), 0) == null || stockOf(machine).get(ItemRegistry.WATER) != 0
                    || world.getLoadedChunks().length != chunks)
                throw new IllegalStateException("Le GPS doit détecter le réassort sans modifier le stock ni charger de chunk");
            world.getBlockAt(x + 3, y, z).setType(Material.IRON_BLOCK, false);
            world.getBlockAt(x + 3, y + 1, z).setType(Material.ANDESITE_WALL, false);
            placePump(world, x + 3, y, z);
            UUID pump = fixtureAt(world.getBlockAt(x + 3, y, z));
            if (pump == null || !(Bukkit.getEntity(pump) instanceof Interaction pumpHit))
                throw new IllegalStateException("Pompe non enregistrée");
            made.add(pumpHit);
            if (!pump.equals(fixtureAt(world.getBlockAt(x + 3, y + 1, z)))) throw new IllegalStateException("Haut de pompe non protégé");
            Interaction generatorHit = spawn(world, Kind.GENERATOR, x + 6, y, z, 1.5);
            made.add(generatorHit);
            String lit = plainLabel(machine) + "|" + plainLabel(pumpHit) + "|" + plainLabel(generatorHit);
            if (!lit.contains("Ration " + eco().rationPrice()) || !lit.contains(eco().fuelPrice() + " $ le litre") || !lit.contains("En marche"))
                throw new IllegalStateException("étiquettes allumées : " + lit);
            long district = PowerGrid.district(x, z);
            power.cut(district, System.currentTimeMillis() + 60_000);
            refreshAll();
            String dark = plainLabel(machine) + "|" + plainLabel(pumpHit) + "|" + plainLabel(generatorHit);
            boolean neighbour = power.isOff(x + CityLayout.CELL, z, System.currentTimeMillis());
            if (!off(vending) || nearestWater(vending.at(), 0) != null || neighbour || dark.split("HORS TENSION", -1).length != 3 || !dark.contains("ARRÊTÉ")
                    || world.getBlockAt(x, y + 1, z).getType() != Material.GRAY_CONCRETE)
                throw new IllegalStateException("panne : étiquettes " + dark + ", quartier voisin " + neighbour);
            power.restore(district);
            refreshAll();
            if (off(vending) || world.getBlockAt(x, y + 1, z).getType() != Material.SEA_LANTERN || !plainLabel(generatorHit).contains("En marche"))
                throw new IllegalStateException("courant non rétabli");
            return "achat d’eau, GPS, rupture et réassort, 3 achats refusés sans débit, " + pumps + " pompes sur plan, jerrican rempli et facturé une fois, kit vérifié, panne limitée au quartier";
        } finally {
            for (Entity entity : made) {
                String stored = entity.getPersistentDataContainer().get(labelKey, PersistentDataType.STRING);
                Entity label = stored == null ? null : Bukkit.getEntity(UUID.fromString(stored));
                if (label != null) label.remove();
                Fixture fixture = loaded.remove(entity.getUniqueId());
                if (fixture != null) {
                    byBlock.remove(pack(fixture.x(), fixture.y(), fixture.z()));
                    byBlock.remove(pack(fixture.x(), fixture.y() + 1, fixture.z()));
                    world.getBlockAt(fixture.x(), fixture.y(), fixture.z()).setType(Material.AIR, false);
                    world.getBlockAt(fixture.x(), fixture.y() + 1, fixture.z()).setType(Material.AIR, false);
                }
                entity.remove();
            }
            power.restore(PowerGrid.district(x, z));
        }
    }

    private String plainLabel(Entity hit) {
        String stored = hit.getPersistentDataContainer().get(labelKey, PersistentDataType.STRING);
        Entity label = stored == null ? null : Bukkit.getEntity(UUID.fromString(stored));
        return label instanceof TextDisplay display
                ? net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(display.text()).replace('\n', ' ') : "?";
    }

    public boolean powerOffAt(int x, int z) {
        return eco().enabled() && eco().outages() && power.isOff(x, z, System.currentTimeMillis());
    }

    public int outages() {
        return power.active(System.currentTimeMillis());
    }

    /** Bills for bringing a survivor in: paid once per survivor, dropped at the feet when the inventory is full. */
    public int rescueBounty(Player player, Entity survivor) {
        int amount = eco().rescueBounty();
        NamespacedKey paid = new NamespacedKey(plugin, "bounty_paid");
        if (!eco().enabled() || amount <= 0 || survivor.getPersistentDataContainer().has(paid, PersistentDataType.BOOLEAN)) return 0;
        survivor.getPersistentDataContainer().set(paid, PersistentDataType.BOOLEAN, true);
        int overflow = trade.pay(player.getInventory(), amount);
        for (int left = overflow; left > 0; left -= 64) player.getWorld().dropItemNaturally(player.getLocation(), plugin.items().create(Trade.CASH, Math.min(64, left)));
        Text.good(player, "Prime de sauvetage : +" + amount + " $.");
        return amount;
    }

    private Fixture nearestPump(Location at, double radius) {
        Fixture best = null;
        double bestDistance = radius * radius;
        for (Fixture fixture : loaded.values()) {
            if (fixture.kind() != Kind.PUMP || !fixture.world().equals(at.getWorld())) continue;
            double distance = fixture.at().distanceSquared(at);
            if (distance <= bestDistance) {
                bestDistance = distance;
                best = fixture;
            }
        }
        return best;
    }

    /** Called every five server ticks. Street lighting also works when the economy is disabled. */
    public void tick() {
        ticks++;
        if (ticks % 4 == 0) refreshStreetLights(plugin.threat().eclipse());
        if (!eco().enabled()) return;
        PendingWork.drain(pending, 2, 8, this::process);
        if (ticks % 10 == 0) arrivals();
        if (ticks % POWER_CHECK_TICKS == 0) outageTick();
    }

    private void arrivals() {
        World world = plugin.scenario().world();
        if (world == null) return;
        for (Player player : world.getPlayers()) {
            VehicleService.Ride ride = plugin.vehicles().drivenBy(player);
            if (ride == null) continue;
            UUID pumpId = served.get(ride.id());
            if (pumpId != null) {
                Fixture known = loaded.get(pumpId);
                if (known == null || known.at().distance(ride.at()) > 9) served.remove(ride.id());
                continue;
            }
            Fixture pump = nearestPump(ride.at(), 5.5);
            if (pump == null || Math.abs(ride.speed()) > 0.12) continue;
            served.put(ride.id(), pump.id());
            if (!canUse(player) || player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) continue;
            if (off(pump)) {
                Text.warn(player, "Pompe hors tension : panne de courant dans le quartier.");
                continue;
            }
            if (Bukkit.getEntity(pump.id()) instanceof Interaction hit && intact(pump, hit)) openPump(player, hit, ride.id());
        }
        served.keySet().removeIf(id -> plugin.vehicles().ride(id) == null);
    }

    // ------------------------------------------------------------------ public lighting

    /** Street lamps stand on the pavement every 24 blocks, three above the road (see Streets.furnish). */
    private static final int LAMP_Y = 68;
    private final Map<UUID, Map<Long, int[]>> darkened = new HashMap<>();

    private static int roadDistance(int v) {
        int m = Math.floorMod(v - CityLayout.CELL / 2, CityLayout.CELL);
        return Math.min(m, CityLayout.CELL - m);
    }

    /** Reconcile both masks on eclipse exit. A dark district must stay dark until the generator restarts. */
    public void refreshStreetLights(boolean eclipse) {
        World world = plugin.scenario().world();
        if (world == null) {
            darkened.clear();
            return;
        }
        long now = System.currentTimeMillis();
        boolean outages = outagesActive(now);
        if (!eclipse && !outages && darkened.isEmpty()) return;
        for (Player player : world.getPlayers()) {
            boolean night = eclipse && plugin.threat().eclipseFor(player);
            refreshStreetLights(player, now, night, outages);
        }
    }

    private boolean outagesActive(long now) {
        return plugin.scenario().isEnabled() && eco().enabled() && eco().outages() && power.active(now) > 0;
    }

    /** Cross a doorway on the same tick as the client's fog, without rescanning other players. */
    public void refreshStreetLights(Player player, boolean eclipse) {
        long now = System.currentTimeMillis();
        refreshStreetLights(player, now, eclipse, outagesActive(now));
    }

    private void refreshStreetLights(Player player, long now, boolean eclipse, boolean outages) {
        boolean district = outages && plugin.sessions().isSurvivor(player);
        if (eclipse || district || darkened.containsKey(player.getUniqueId()))
            streetLights(player, new StreetLighting(now, eclipse, district));
    }

    record StreetLighting(long now, boolean eclipse, boolean outages) {
        boolean off(PowerGrid power, int x, int z) {
            return eclipse || (outages && power.isOff(x, z, now));
        }
    }

    private void streetLights(Player player, StreetLighting lighting) {
        World world = player.getWorld();
        Map<Long, int[]> shown = darkened.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
        Map<Long, int[]> dark = new HashMap<>();
        if (lighting.eclipse() || lighting.outages()) {
            int px = player.getLocation().getBlockX(), pz = player.getLocation().getBlockZ(), range = 56;
            int lowX = px - range, lowZ = pz - range;
            for (int along = lowX + Math.floorMod(11 - lowX, 24); along <= px + range; along += 24) {
                for (int line = lowZ - 5 + Math.floorMod(CityLayout.CELL / 2 - (lowZ - 5), CityLayout.CELL); line <= pz + range + 5; line += CityLayout.CELL) {
                    if (roadDistance(along) > 9) {
                        considerLamp(world, along, line - 5, lighting, dark);
                        considerLamp(world, along, line + 5, lighting, dark);
                    }
                }
            }
            for (int along = lowZ + Math.floorMod(11 - lowZ, 24); along <= pz + range; along += 24) {
                for (int line = lowX - 5 + Math.floorMod(CityLayout.CELL / 2 - (lowX - 5), CityLayout.CELL); line <= px + range + 5; line += CityLayout.CELL) {
                    if (roadDistance(along) > 9) {
                        considerLamp(world, line - 5, along, lighting, dark);
                        considerLamp(world, line + 5, along, lighting, dark);
                    }
                }
            }
        }
        for (Map.Entry<Long, int[]> entry : dark.entrySet()) {
            if (shown.containsKey(entry.getKey())) continue;
            int[] at = entry.getValue();
            player.sendBlockChange(new Location(world, at[0], at[1], at[2]), Material.AIR.createBlockData());
        }
        for (Map.Entry<Long, int[]> entry : shown.entrySet()) {
            if (dark.containsKey(entry.getKey())) continue;
            int[] at = entry.getValue();
            if (!world.isChunkLoaded(at[0] >> 4, at[2] >> 4)) continue;
            player.sendBlockChange(new Location(world, at[0], at[1], at[2]), world.getBlockAt(at[0], at[1], at[2]).getBlockData());
        }
        if (dark.isEmpty()) darkened.remove(player.getUniqueId());
        else darkened.put(player.getUniqueId(), dark);
    }

    private void considerLamp(World world, int x, int z, StreetLighting lighting, Map<Long, int[]> dark) {
        if (!world.isChunkLoaded(x >> 4, z >> 4) || world.getBlockAt(x, LAMP_Y, z).getType() != Material.LANTERN) return;
        if (!lighting.off(power, x, z)) return;
        dark.put(pack(x, LAMP_Y, z), new int[] {x, LAMP_Y, z});
    }

    private void outageTick() {
        long now = System.currentTimeMillis();
        for (Long district : power.expired(now)) {
            refreshAll();
            tell(district, "Le courant est revenu dans le quartier.");
        }
        World world = plugin.scenario().world();
        if (world == null || !eco().outages() || now < nextOutage || world.getPlayers().isEmpty()) return;
        nextOutage = now + (long) (eco().outageIntervalMinutes() * 60_000L * (0.7 + ThreadLocalRandom.current().nextDouble() * 0.6));
        List<Fixture> candidates = new ArrayList<>();
        for (Fixture fixture : loaded.values()) {
            if (fixture.kind() != Kind.GENERATOR || off(fixture)) continue;
            for (Player player : world.getPlayers()) {
                if (plugin.sessions().isSurvivor(player) && player.getLocation().distanceSquared(fixture.at()) < 250 * 250) {
                    candidates.add(fixture);
                    break;
                }
            }
        }
        if (!candidates.isEmpty()) cut(candidates.get(ThreadLocalRandom.current().nextInt(candidates.size())).at(), eco().outageMinutes());
    }
}
