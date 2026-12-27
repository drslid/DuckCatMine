package org.duckcatmine.apocalypse.vehicles;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.entity.EntityMoveEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.core.PendingWork;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.perception.PersonalNoise;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Streets;

/**
 * Abandoned cars that survivors can enter and drive, without client mod: the body is made of item and block displays, a
 * hitbox lets players climb in, seats are invisible displays they ride. The server reads the driver's movement keys,
 * moves the car one tick at a time against the real blocks (steps up kerbs, stops at walls, falls), runs over
 * infected, burns fuel and makes noise. A parked empty car fills its footprint with barrier blocks so it stays solid.
 * Chunks generated before cars were entities get their block cars swapped (and street trees added) once, when loaded.
 */
public final class VehicleService implements Listener {
    public static final int MAP_LIMIT = 256;
    public record Position(String id, int x, int y, int z, String model, String label, boolean occupied, float yaw) {}

    public static final int REVISION = 9;

    // Revision 9 adds moorings only. Never replay a garage or a road-vehicle migration.
    static boolean current(Integer revision, int cx, int cz) {
        return revision != null && (revision >= REVISION
                || revision == 8 && BoatPassage.berth(cx,cz) == null);
    }
    /** Distance from a parked car's centre to the motorbike behind it (clear of a van's rear). */
    private static final double BIKE_GAP = 4.3;
    private static final String ESCORT_SEAT = "escort_seat";
    private static final Set<Material> SIDEWALK = Set.of(Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS,
            Material.MOSSY_STONE_BRICKS, Material.SMOOTH_STONE);

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Vehicle> vehicles = new HashMap<>();
    private final Set<UUID> active = new LinkedHashSet<>();
    private final Map<UUID, UUID> seatToCar = new HashMap<>();
    private final Map<UUID, UUID> riderToCar = new HashMap<>();
    private final Map<UUID, Location> seatMoves = new HashMap<>();
    private final LinkedHashSet<Long> pending = new LinkedHashSet<>();
    private final Set<UUID> legacyBodies = new LinkedHashSet<>();
    private final Set<Long> fresh = new HashSet<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final VehicleHold holds;
    private final VehicleClingers clingers;
    private final BodyContacts contacts = new BodyContacts();
    private BukkitTask task;
    private long ticks;
    private int converted;

    public VehicleService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        holds = new VehicleHold(plugin, vehicles);
        clingers = new VehicleClingers(plugin);
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(holds, plugin);
        World world = plugin.scenario().world();
        if (world != null) {
            register(world.getEntities());
            for (Chunk chunk : world.getLoadedChunks()) consider(chunk, false);
        }
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Server stop: everyone gets out beside the car, cars are parked (solid) and saved in their chunks. */
    public void stop() {
        if (task != null) task.cancel();
        holds.closeAll();
        clingers.clear();
        for (Vehicle vehicle : List.copyOf(vehicles.values())) {
            for (int seat = 0; seat < Vehicle.SEATS; seat++) {
                Player rider = vehicle.riders[seat] == null ? null : Bukkit.getPlayer(vehicle.riders[seat]);
                Entity chair = vehicle.seats[seat] == null ? null : Bukkit.getEntity(vehicle.seats[seat]);
                clearSeat(vehicle, seat);
                if (rider != null) {
                    rider.leaveVehicle();
                    Location out = exitSpot(vehicle, seat, rider);
                    if (out != null) rider.teleport(out);
                }
                if (chair != null) chair.remove();
            }
            vehicle.speed = 0;
            vehicle.engineOn = false;
            lights(vehicle);
            park(vehicle);
        }
        active.clear();
        contacts.listen(false);
    }

    /** What a pump needs to know about a car: where it is, how fast, litres in the tank and the tank's size. */
    public record Ride(UUID id, double speed, double fuel, double capacity, Location at) {
    }

    /** The car this player drives, or {@code null}. */
    public Ride drivenBy(Player player) {
        UUID carId = riderToCar.get(player.getUniqueId());
        Vehicle vehicle = carId == null ? null : vehicles.get(carId);
        return vehicle == null || !player.getUniqueId().equals(vehicle.riders[0]) ? null : ride(vehicle);
    }

    public Ride ride(UUID id) {
        Vehicle vehicle = vehicles.get(id);
        return vehicle == null ? null : ride(vehicle);
    }

    private Ride ride(Vehicle vehicle) {
        double capacity = capacity(vehicle);
        return new Ride(vehicle.id, vehicle.speed, vehicle.fuel, capacity, new Location(vehicle.world, vehicle.x, vehicle.y, vehicle.z));
    }

    private double capacity(Vehicle vehicle) {
        return plugin.settings().play().vehicles().tankLitres() * vehicle.model.tankFactor();
    }

    /** Pours litres into a tank, never past its capacity; returns what it took. */
    public double addFuel(UUID id, double litres) {
        Vehicle vehicle = vehicles.get(id);
        if (vehicle == null) return 0;
        double poured = vehicle.fill(litres, capacity(vehicle));
        if (poured > 0) save(vehicle);
        return poured;
    }

    public record Gauges(String model, int kmh, double fuel, double capacity, int engine, int noise, int attached) {}

    /** Read the same instrument panel as the driver, without loading a chunk or disclosing the cargo. */
    public Gauges gauges(Player rider) {
        Vehicle car = vehicles.get(riderToCar.get(rider.getUniqueId()));
        if (car == null || !car.world.equals(rider.getWorld()) || !car.model.drivable()) return null;
        return new Gauges(car.model.label(), VehiclePhysics.kmh(car.speed), car.fuel, capacity(car), car.enginePercent(),
                (int) Math.round(car.audibleRadius), clingers.count(car));
    }

    public int loaded() {
        return vehicles.size();
    }

    /** Include bumpers and wheels even when the driver has left the vehicle. */
    public boolean occupiesColumn(Location center, double height) {
        for (Vehicle car : vehicles.values())
            if (car.world == center.getWorld() && VehicleHull.of(car.model).contact(center, 1, height,
                    car.x, car.y, car.z, car.yaw) != null) return true;
        return false;
    }

    /** Look up only the registered body. Looking for nearby parts could load neighbouring chunks. */
    public List<Position> positions(World world) {
        if (!plugin.scenario().isEnabled() || !scenarioWorld(world)) return List.of();
        return positions(vehicles.values(), car -> world.equals(car.world) && car.body != null
                && world.isChunkLoaded((int) Math.floor(car.x) >> 4, (int) Math.floor(car.z) >> 4)
                && world.getEntity(car.body) instanceof Display body && body.isValid() && !body.isDead());
    }

    static List<Position> positions(Collection<Vehicle> fleet, Predicate<Vehicle> loaded) {
        List<Position> result = new ArrayList<>();
        for (boolean occupied : List.of(true, false)) {
            for (Vehicle car : fleet) {
                if (car.occupied() != occupied || !loaded.test(car)) continue;
                result.add(new Position(car.id.toString(), (int) Math.floor(car.x), (int) Math.floor(car.y),
                        (int) Math.floor(car.z), car.model.name().toLowerCase(Locale.ROOT),
                        car.model == VehicleModel.WRECK ? "épave" : car.model.label(), occupied, car.yaw));
                if (result.size() == MAP_LIMIT) return List.copyOf(result);
            }
        }
        return List.copyOf(result);
    }

    public int driven() {
        int count = 0;
        for (UUID id : active) {
            Vehicle vehicle = vehicles.get(id);
            if (vehicle != null && vehicle.riders[0] != null) count++;
        }
        return count;
    }

    public int converted() {
        return converted;
    }

    public boolean isRiding(Player player) {
        return riderToCar.containsKey(player.getUniqueId());
    }

    /** Inside a car or a van, only the heavyweight infected can still hurt you. */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onShielded(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player || event.getEntity() instanceof Mannequin)) return;
        UUID id = riderToCar.get(event.getEntity().getUniqueId());
        Vehicle vehicle = id == null ? null : vehicles.get(id);
        if (vehicle == null || !vehicle.occupied() || !scenarioWorld(vehicle.world)) return;
        Entity source = event.getDamageSource().getCausingEntity();
        if (source == null && event instanceof org.bukkit.event.entity.EntityDamageByEntityEvent hit) source = hit.getDamager();
        String kind = source == null ? null : plugin.mobs().archetypeOf(source);
        if (kind == null) return;
        if (event.getDamage() > 0 && vehicle.health > 0 && plugin.scenario().isEnabled()) {
            vehicle.health = VehiclePhysics.afterStrike(vehicle.health);
            if (vehicle.health <= 0) engineDestroyed(vehicle);
        }
        if (vehicle.model.shields() && !VehicleModel.HEAVY_INFECTED.contains(kind)) event.setCancelled(true);
    }

    /** Only synchronous passenger moves of a registered seat, in the same world and next to its new position. */
    public boolean isSeatMovement(Player player, Location from, Location to) {
        Location expected = seatMoves.get(player.getUniqueId());
        // Paper may temporarily detach a passenger while dispatching its teleport event.
        return expected != null && riderToCar.containsKey(player.getUniqueId())
                && from.getWorld().equals(to.getWorld()) && expected.getWorld().equals(to.getWorld())
                && expected.distanceSquared(to) < 4;
    }

    /** An explicit admin move must not be overwritten by the ordinary next-tick dismount beside the old car. */
    public void dismountForTeleport(Player player) {
        UUID id = riderToCar.get(player.getUniqueId());
        Vehicle vehicle = id == null ? null : vehicles.get(id);
        int seat = vehicle == null ? -1 : vehicle.seatOf(player.getUniqueId());
        if (seat < 0) { if (player.isInsideVehicle()) player.leaveVehicle(); return; }
        Entity chair = vehicle.seats[seat] == null ? null : Bukkit.getEntity(vehicle.seats[seat]);
        clearSeat(vehicle, seat);
        player.leaveVehicle();
        if (chair != null) chair.remove();
        if (seat == 0 && vehicle.engineOn) stopEngine(vehicle);
    }

    // ------------------------------------------------------------------ registry

    private boolean scenarioWorld(World world) {
        return plugin.scenario().isScenarioWorld(world);
    }

    private String tag(Entity entity, NamespacedKeyKind kind) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        return data.get(kind == NamespacedKeyKind.ID ? plugin.keys().vehicle : plugin.keys().vehiclePart, PersistentDataType.STRING);
    }

    private enum NamespacedKeyKind { ID, PART }

    private void register(Collection<? extends Entity> entities) {
        Map<UUID, List<Entity>> groups = new HashMap<>();
        for (Entity entity : entities) {
            // A crash can save a follower riding a seat. Restore the original NPC, including its bag.
            if (entity instanceof ItemDisplay && ESCORT_SEAT.equals(tag(entity, NamespacedKeyKind.PART))) {
                UUID seat = entity.getUniqueId();
                if (!seatToCar.containsKey(seat)) plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (seatToCar.containsKey(seat) || !(Bukkit.getEntity(seat) instanceof ItemDisplay orphan)) return;
                    orphan.eject();
                    orphan.remove();
                });
                continue;
            }
            String id = tag(entity, NamespacedKeyKind.ID);
            if (id == null) continue;
            try {
                groups.computeIfAbsent(UUID.fromString(id), key -> new ArrayList<>()).add(entity);
            } catch (IllegalArgumentException ignored) {
                // Foreign or broken tag: not one of our cars.
            }
        }
        groups.forEach(this::build);
    }

    private void build(UUID id, List<Entity> entities) {
        Vehicle vehicle = vehicles.get(id);
        boolean firstLoad = vehicle == null;
        if (firstLoad) {
            Entity body = null;
            for (Entity entity : entities) if (VehicleModel.BODY.equals(tag(entity, NamespacedKeyKind.PART))) body = entity;
            if (!(body instanceof Display)) return;
            Location at = body.getLocation();
            vehicle = Vehicle.decode(id, body.getWorld(), body.getPersistentDataContainer().get(plugin.keys().vehicleState,
                    PersistentDataType.STRING), at.getX(), at.getY(), at.getZ(), at.getYaw());
            vehicle.body = body.getUniqueId();
            vehicles.put(id, vehicle);
            if (body instanceof BlockDisplay && vehicle.model.drivable()) legacyBodies.add(id);
        }
        Display.Brightness ambient = lampAmbient(vehicle);
        for (Entity entity : entities) {
            if (entity instanceof Interaction) {
                vehicle.interaction = entity.getUniqueId();
                for (int seat = 0; seat < Vehicle.SEATS; seat++) {
                    Player occupant = rider(vehicle, seat);
                    if (occupant != null) vehicle.syncDoor(plugin, occupant);
                }
            } else if (entity instanceof Display display) {
                UUID part = display.getUniqueId();
                if (!vehicle.parts.contains(part)) vehicle.parts.add(part);
                // A chunk may bring back a known UUID with stale light, glow or shadow metadata.
                String role = tag(entity, NamespacedKeyKind.PART);
                if (VehicleModel.BODY.equals(role) && !part.equals(vehicle.body)) role = null;
                vehicle.model.applyLighting(display, role, ambient);
            }
        }
        if (firstLoad && vehicle.model == VehicleModel.MOTORBIKE && !vehicle.barriers.isEmpty()) {
            unpark(vehicle);
            save(vehicle);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (scenarioWorld(event.getWorld())) register(event.getEntities());
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (!VehicleModel.BODY.equals(tag(entity, NamespacedKeyKind.PART))) continue;
            String id = tag(entity, NamespacedKeyKind.ID);
            if (id == null) continue;
            UUID carId;
            try {
                carId = UUID.fromString(id);
            } catch (IllegalArgumentException e) {
                continue;
            }
            Vehicle vehicle = vehicles.get(carId);
            if (vehicle != null && !vehicle.occupied()) {
                holds.close(vehicle);
                clingers.release(vehicle);
                vehicles.remove(carId);
                legacyBodies.remove(carId);
                active.remove(carId);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        for (Vehicle car : List.copyOf(vehicles.values())) {
            if (!car.world.equals(event.getWorld())) continue;
            holds.close(car);
            clingers.release(car);
            for (int seat = 0; seat < Vehicle.SEATS; seat++) clearSeat(car, seat);
            vehicles.remove(car.id);
        }
        active.removeIf(id -> !vehicles.containsKey(id));
        pending.clear();
        legacyBodies.clear();
        fresh.clear();
    }

    // ------------------------------------------------------------------ old chunks: block cars to entities, street trees

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private void consider(Chunk chunk, boolean isNew) {
        if (!(chunk.getWorld().getGenerator() instanceof GroundZeroGenerator)) return;
        Integer revision = chunk.getPersistentDataContainer().get(plugin.keys().chunkRevision, PersistentDataType.INTEGER);
        if (current(revision, chunk.getX(), chunk.getZ())) return;
        long key = key(chunk.getX(), chunk.getZ());
        if (isNew) fresh.add(key);
        pending.add(key);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        if (scenarioWorld(event.getWorld())) consider(event.getChunk(), event.isNewChunk());
    }

    private void upgradePending() {
        World world = plugin.scenario().world();
        if (world == null) {
            pending.clear();
            return;
        }
        PendingWork.drain(pending, 2, 8, key -> {
            boolean isNew = fresh.remove(key);
            int cx = (int) (key >> 32), cz = (int) (long) key;
            if (!world.isChunkLoaded(cx, cz)) return false;
            return upgrade(world, world.getChunkAt(cx, cz), isNew);
        });
    }

    /** Loads and upgrades every chunk of a square at once (admin command); returns chunks upgraded and cars present after. */
    public int[] upgradeArea(World world, int centerX, int centerZ, int radius) {
        int chunks = 0;
        for (int cx = (centerX - radius) >> 4; cx <= (centerX + radius) >> 4; cx++) {
            for (int cz = (centerZ - radius) >> 4; cz <= (centerZ + radius) >> 4; cz++) {
                if (upgrade(world, world.getChunkAt(cx, cz), false)) chunks++;
            }
        }
        return new int[]{chunks, vehicles.size()};
    }

    private boolean upgrade(World world, Chunk chunk, boolean isNew) {
        if (!(world.getGenerator() instanceof GroundZeroGenerator)) return false;
        Integer revision = chunk.getPersistentDataContainer().get(plugin.keys().chunkRevision, PersistentDataType.INTEGER);
        if (current(revision, chunk.getX(), chunk.getZ())) return false;
        int cx = chunk.getX(), cz = chunk.getZ();
        try {
            CityLayout layout = CityLayout.of(world);
            var berth = BoatPassage.berth(cx, cz);
            if (berth != null && layout.harbour()) launch(world, layout, berth);
            if (revision == null || revision < 8) upgradeRoad(world, layout, cx, cz, revision, isNew);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Mise à niveau du tronçon " + cx + "," + cz + " incomplète", e);
        }
        chunk.getPersistentDataContainer().set(plugin.keys().chunkRevision, PersistentDataType.INTEGER, REVISION);
        return true;
    }

    private void launch(World world, CityLayout layout, BoatPassage.Mooring berth) {
        int x = berth.x(), z = berth.z(), y = BoatPassage.DECK;
        if (!layout.flooded(x,z) || !BoatPassage.clear(world, berth.model(), x+.5, y, z+.5, berth.yaw())) return;
        Location at = new Location(world,x+.5,y,z+.5);
        if (!world.getNearbyEntities(at, 3, 2, 3, e -> e instanceof Display || e instanceof Interaction
                || e instanceof org.bukkit.entity.Boat || e instanceof Player).isEmpty()) return;
        if (!VehicleHull.clear(berth.model(), x+.5,z+.5,berth.yaw(), (bx,bz) ->
                !plugin.renovator().protectedArea(world,bx,bz)
                && plugin.placed().claimsAt(new Location(world,bx,y,bz)).isEmpty())) return;
        var paint = berth.model() == VehicleModel.SPEEDBOAT ? Material.ORANGE_CONCRETE : Material.GREEN_CONCRETE;
        park(spawn(world,x+.5,y,z+.5,berth.yaw(),berth.model(),paint,12,75));
    }

    private void upgradeRoad(World world, CityLayout layout, int cx, int cz, Integer revision, boolean isNew) {
        boolean old = revision == null || revision < 2;
        for (CityLayout.VehicleSpot spot : layout.vehicles(cx, cz)) {
            if (old) convert(world, spot, layout);
            else if (revision == 7) refreshFleet(world, layout, spot);
            else if (revision < 4) toVan(spot);
            if (!old && revision < 7 && jeep(spot.seed())) swap(spot, VehicleModel.JEEP);
            if (!old && revision < 5) moreFuel(spot);
            if (revision == null || revision < 3) motorbike(world, spot);
            else if (revision < 6) moveBike(world, spot);
        }
        for (var bay : layout.garageBays(plugin, world, cx, cz)) {
            if (!bikeFits(world, bay.x(), bay.y(), bay.z(), bay.yaw(), null)) continue;
            Location at = new Location(world, bay.x(), bay.y(), bay.z());
            if (!world.getNearbyEntities(at, 1, 1.5, 1.5).isEmpty()) continue;
            park(spawn(world, bay.x(), bay.y(), bay.z(), bay.yaw(), VehicleModel.MOTORBIKE,
                    Streets.carPaint(bay.seed()), 2 + Math.floorMod(bay.seed(), 5), 65));
            converted++;
        }
        if (!isNew && old) plantTrees(world, layout, cx, cz);
    }

    /** Exact 4×2 generator signature before 3651395. A wall made of car paint is never enough. */
    static Material legacyCell(Material paint, boolean burnt, long seed, int along, int height) {
        Material body = burnt ? Material.BLACKSTONE : paint;
        boolean middle = along == 1 || along == 2;
        if (height == 0) return middle || burnt ? body : Material.COAL_BLOCK;
        if (height == 2) return middle ? body : Material.AIR;
        if (!middle) return body;
        if (burnt) return Material.AIR;
        return Math.floorMod(seed >>> 33,3L) == 0 ? Material.TINTED_GLASS : Material.GLASS;
    }

    private Set<Block> legacyBlocks(World world, CityLayout.VehicleSpot spot) {
        Set<Block> legacy = new HashSet<>();
        Material paint = Streets.carPaint(spot.seed());
        boolean burnt = Streets.carBurnt(spot.seed());
        for (int u=0; u<4; u++) for (int v=0; v<2; v++) {
            int x = spot.minX() + (spot.alongX() ? u : v);
            int z = spot.minZ() + (spot.alongX() ? v : u);
            if (!world.isChunkLoaded(x >> 4,z >> 4)) return Set.of();
            for (int h=0; h<3; h++) {
                Block b = world.getBlockAt(x,spot.y()+h,z);
                if (b.getType() != legacyCell(paint,burnt,spot.seed(),u,h)) return Set.of();
                if (b.isEmpty()) continue;
                if (plugin.placed().get(b) != null || plugin.placed().unreadable(b)) return Set.of();
                legacy.add(b);
            }
        }
        return legacy;
    }

    /** Validate the entire parking space before touching a single block of a legacy car. */
    private void convert(World world, CityLayout.VehicleSpot spot, CityLayout layout) {
        int y = spot.y();
        Set<Block> legacy = legacyBlocks(world, spot);
        Location center = new Location(world, spot.centerX(), y, spot.centerZ());
        for (Entity near : world.getNearbyEntities(center, 1.5, 2, 1.5)) if (tag(near, NamespacedKeyKind.ID) != null) return;
        long seed = spot.seed();
        boolean burnt = Streets.carBurnt(seed);
        float yaw = parkedYaw(spot);
        double fuel = burnt || Math.floorMod(seed >>> 40, 100L) < 35 ? 0 : 4 + 2 * Math.floorMod(seed >>> 48, 13L);
        double health = burnt ? 0 : 45 + Math.floorMod(seed >>> 52, 56L);
        VehicleModel model = fleet(layout, spot);
        if (!clearance(world, spot, model, null, legacy)) return;
        Vehicle vehicle = spawn(world, spot.centerX(), y, spot.centerZ(), yaw, model,
                Streets.carPaint(seed), fuel, health);
        for (Block b : legacy) b.setType(Material.AIR, false);
        park(vehicle);
        converted++;
    }

    private static float parkedYaw(CityLayout.VehicleSpot spot) {
        boolean flip = ((spot.seed() >>> 5) & 1) == 0;
        return spot.alongX() ? (flip ? 90f : -90f) : (flip ? 0f : 180f);
    }

    static VehicleModel fleet(CityLayout layout, CityLayout.VehicleSpot spot) {
        long seed = spot.seed();
        if (Streets.carBurnt(seed)) return VehicleModel.WRECK;
        if (van(seed)) return VehicleModel.VAN;
        if (jeep(seed)) return VehicleModel.JEEP;
        int roll = Math.floorMod(seed ^ (seed >>> 32), 100);
        for (var site : layout.landmarks()) {
            if (Math.abs(site.x() - spot.centerX()) > 60 || Math.abs(site.z() - spot.centerZ()) > 60) continue;
            if (site.kind().equals("hospital") && roll < 55) return VehicleModel.AMBULANCE;
            if ((site.kind().equals("police") || site.kind().equals("checkpoint")) && roll < 30)
                return VehicleModel.PATROL;
        }
        String area = layout.district(spot.minX(), spot.minZ());
        if (area.equals("Verre Noir") && roll < 36) return VehicleModel.COUPE;
        if (area.equals("Forges mortes") && roll < 38) return VehicleModel.TRUCK;
        if (area.equals("Les Vergers") && roll < 40) return VehicleModel.PICKUP;
        if (roll < 4) return VehicleModel.PATROL;
        if (roll < 11) return VehicleModel.AMBULANCE;
        if (roll < 21) return VehicleModel.COUPE;
        if (roll < 32) return VehicleModel.TRUCK;
        if (roll < 51) return VehicleModel.PICKUP;
        if (roll < 71) return VehicleModel.SUV;
        return VehicleModel.SEDAN;
    }

    /** Test the actual roof and overhangs, not just the old two-by-four wheel footprint. */
    private boolean clearance(World world, CityLayout.VehicleSpot spot, VehicleModel model, Vehicle old, Set<Block> legacy) {
        var hull = VehicleHull.of(model);
        int length = (int) Math.ceil(Math.max(hull.front(), hull.rear()));
        int side = (int) Math.ceil(hull.side());
        for (int u = -length; u < length; u++) for (int v = -side; v < side; v++) {
            int x = (int) spot.centerX() + (spot.alongX() ? u : v);
            int z = (int) spot.centerZ() + (spot.alongX() ? v : u);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
            Block ground = world.getBlockAt(x, spot.y()-1, z);
            if (plugin.renovator().protectedArea(world,x,z) || !plugin.placed().claimsAt(ground.getLocation()).isEmpty()) return false;
            if (v >= -1 && v < 1 && u >= -2 && u < 2 && !ground.isSolid()) return false;
            for (int h = 0; h < hull.roof(); h++) {
                Block b = ground.getRelative(0, h+1, 0);
                if (b.isLiquid()) return false;
                if (legacy.contains(b) || b.isPassable() || softVegetation(b.getType())) continue;
                if (old == null || b.getType() != Material.BARRIER ||
                        old.barriers.stream().noneMatch(c -> c[0] == x && c[1] == b.getY() && c[2] == z)) return false;
            }
        }
        return true;
    }

    private void refreshFleet(World world, CityLayout layout, CityLayout.VehicleSpot spot) {
        var next = fleet(layout, spot);
        if (next == VehicleModel.SEDAN || next == VehicleModel.WRECK || van(spot.seed()) || jeep(spot.seed())) return;
        long seed = spot.seed();
        for (Vehicle car : vehicles.values()) {
            if (car.world != world || car.model != VehicleModel.SEDAN || !car.stationary() || car.salvaged
                    || car.x != spot.centerX() || car.z != spot.centerZ() || car.y != spot.y()
                    || (car.yaw - parkedYaw(spot)) % 360 != 0 || car.interaction == null
                    || !(Bukkit.getEntity(car.interaction) instanceof Interaction)
                    || car.paint != Streets.carPaint(seed) || active.contains(car.id)
                    || car.health != 45 + Math.floorMod(seed >>> 52, 56L)
                    || car.fuel != (Math.floorMod(seed >>> 40, 100L) < 35 ? 0 : 4 + 2 * Math.floorMod(seed >>> 48, 13L))
                    || car.body == null || car.parts.stream().anyMatch(id -> Bukkit.getEntity(id) == null)
                    || !clearance(world, spot, next, car, Set.of())) continue;
            Entity body = Bukkit.getEntity(car.body);
            if (body != null && !body.getPersistentDataContainer().has(plugin.keys().vehicleHold))
                replaceBody(car, next);
            return;
        }
    }

    private static boolean van(long seed) {
        return Math.floorMod(seed >>> 13, 4L) == 0 && !Streets.carBurnt(seed);
    }

    /** One parked car in six that is not a van is a 4x4. */
    private static boolean jeep(long seed) {
        return !van(seed) && Math.floorMod(seed >>> 21, 6L) == 0 && !Streets.carBurnt(seed);
    }

    /** Parked cars of already converted streets: one in four becomes a van, same paint, fuel and state. */
    private void toVan(CityLayout.VehicleSpot spot) {
        if (van(spot.seed())) swap(spot, VehicleModel.VAN);
    }

    private void swap(CityLayout.VehicleSpot spot, VehicleModel model) {
        for (Vehicle vehicle : List.copyOf(vehicles.values())) {
            if (vehicle.model != VehicleModel.SEDAN || vehicle.occupied() || active.contains(vehicle.id)
                    || !vehicle.stationary() || vehicle.x != spot.centerX() || vehicle.z != spot.centerZ()
                    || vehicle.y != spot.y() || (vehicle.yaw - parkedYaw(spot)) % 360 != 0
                    || !clearance(vehicle.world, spot, model, vehicle, Set.of())) continue;
            replaceBody(vehicle, model);
            return;
        }
    }

    private void replaceBody(Vehicle vehicle, VehicleModel model) {
        byte[] cargo = holds.takeSnapshot(vehicle);
        if (cargo != null) VehicleHold.checkedSlots(cargo, model);
        // Keep the original display and cargo alive until the replacement exists.
        var next = new Vehicle(vehicle.id, vehicle.world, model, vehicle.paint,
                vehicle.x, vehicle.y, vehicle.z, vehicle.yaw, vehicle.fuel, vehicle.health);
        try {
            spawnParts(next);
            holds.restore(next, cargo);
        } catch (RuntimeException failure) {
            for (UUID id : next.parts) {
                Entity part = Bukkit.getEntity(id);
                if (part != null) part.remove();
            }
            throw failure;
        }
        for (UUID id : vehicle.parts) {
            Entity part = Bukkit.getEntity(id);
            if (part != null) part.remove();
        }
        vehicle.parts.clear();
        vehicle.parts.addAll(next.parts);
        vehicle.body = next.body;
        vehicle.model = next.model;
        vehicle.paint = next.paint;
        Entity door = vehicle.interaction == null ? null : Bukkit.getEntity(vehicle.interaction);
        if (door instanceof Interaction hitbox) { hitbox.setInteractionWidth(model.hitboxWidth()); hitbox.setInteractionHeight(model.hitboxHeight()); }
        park(vehicle);
        converted++;
    }

    /** Cars and vans parked before fuel was doubled: double what is left in the tank, once. */
    private void moreFuel(CityLayout.VehicleSpot spot) {
        for (Vehicle vehicle : vehicles.values()) {
            if (!vehicle.model.shields() || vehicle.occupied() || active.contains(vehicle.id)
                    || Math.abs(vehicle.x - spot.centerX()) > 1.5 || Math.abs(vehicle.z - spot.centerZ()) > 1.5) continue;
            vehicle.fuel = Math.min(plugin.settings().play().vehicles().tankLitres() * vehicle.model.tankFactor(), vehicle.fuel * 2);
            save(vehicle);
            return;
        }
    }

    /** Older motorbikes stood 3.4 blocks behind the car, touching a van: move them back and turn them away from it. */
    private void moveBike(World world, CityLayout.VehicleSpot spot) {
        double oldX = spot.centerX() + (spot.alongX() ? 3.4 : 0), oldZ = spot.centerZ() + (spot.alongX() ? 0 : 3.4);
        double x = spot.centerX() + (spot.alongX() ? BIKE_GAP : 0), z = spot.centerZ() + (spot.alongX() ? 0 : BIKE_GAP);
        for (Vehicle bike : List.copyOf(vehicles.values())) {
            if (bike.model != VehicleModel.MOTORBIKE || bike.occupied() || active.contains(bike.id)
                    || Math.abs(bike.x - oldX) > 0.6 || Math.abs(bike.z - oldZ) > 0.6) continue;
            float yaw = spot.alongX() ? -90f : 0f;
            if (bike.y != spot.y() || !bikeFits(world, x, spot.y(), z, yaw, bike)) return;
            unpark(bike);
            bike.x = x;
            bike.z = z;
            bike.yaw = yaw;
            place(bike);
            save(bike);
            converted++;
            return;
        }
    }

    private boolean bikeFits(World world, double x, int y, double z, float yaw, Vehicle self) {
        if (!VehicleHull.clear(VehicleModel.MOTORBIKE,x,z,yaw,(bx,bz) -> {
            if (!world.isChunkLoaded(bx>>4,bz>>4) || plugin.renovator().protectedArea(world,bx,bz)) return false;
            Block feet = world.getBlockAt(bx,y,bz);
            return feet.isEmpty() && feet.getRelative(0,1,0).isEmpty()
                    && feet.getRelative(0,-1,0).isSolid() && plugin.placed().claimsAt(feet.getLocation()).isEmpty();
        })) return false;
        for (Vehicle other : vehicles.values()) {
            if (other == self || !other.world.equals(world)) continue;
            double reach = other.model.halfLength() + VehicleModel.MOTORBIKE.halfLength() + 0.3;
            if (Math.hypot(other.x - x, other.z - z) < reach) return false;
        }
        return true;
    }

    /** One parking spot in five also gets a motorbike, parked behind the car along the street. */
    private void motorbike(World world, CityLayout.VehicleSpot spot) {
        long seed = spot.seed();
        if (Math.floorMod(seed >>> 17, 5L) != 0 || Streets.carBurnt(seed)) return;
        int y = spot.y();
        double x = spot.centerX() + (spot.alongX() ? BIKE_GAP : 0), z = spot.centerZ() + (spot.alongX() ? 0 : BIKE_GAP);
        float yaw = spot.alongX() ? -90f : 0f;
        if (!bikeFits(world, x, y, z, yaw, null)) return;
        for (Entity near : world.getNearbyEntities(new Location(world, x, y, z), 1.2, 2, 1.2)) if (tag(near, NamespacedKeyKind.ID) != null) return;
        double fuel = Math.floorMod(seed >>> 23, 100L) < 30 ? 0 : 1 + Math.floorMod(seed >>> 29, 8L);
        Vehicle vehicle = spawn(world, x, y, z, yaw, VehicleModel.MOTORBIKE, Streets.carPaint(seed >>> 3), fuel, 50 + Math.floorMod(seed >>> 37, 51L));
        park(vehicle);
        converted++;
    }

    /** Street trees for chunks generated before they existed: whole trees inside the chunk, on intact sidewalk, in free air. */
    private void plantTrees(World world, CityLayout layout, int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        for (List<Streets.TreeBlock> tree : Streets.streetTrees(layout, x0, z0)) {
            boolean fits = true;
            for (Streets.TreeBlock block : tree) {
                if (block.x() < x0 || block.x() > x0 + 15 || block.z() < z0 || block.z() > z0 + 15) {
                    fits = false;
                    break;
                }
            }
            if (!fits) continue;
            Streets.TreeBlock base = tree.getFirst();
            if (!SIDEWALK.contains(world.getBlockAt(base.x(), base.y(), base.z()).getType())) continue;
            boolean free = true;
            for (int k = 1; k < tree.size() && free; k++) {
                Streets.TreeBlock block = tree.get(k);
                free = world.getBlockAt(block.x(), block.y(), block.z()).getType().isAir();
            }
            if (!free) continue;
            for (Streets.TreeBlock block : tree) world.getBlockAt(block.x(), block.y(), block.z()).setBlockData(block.data(), false);
        }
    }

    // ------------------------------------------------------------------ spawning, parking, saving

    private void mark(Entity entity, UUID id, String role) {
        entity.getPersistentDataContainer().set(plugin.keys().vehicle, PersistentDataType.STRING, id.toString());
        entity.getPersistentDataContainer().set(plugin.keys().vehiclePart, PersistentDataType.STRING, role);
    }

    Vehicle spawn(World world, double x, double y, double z, float yaw, VehicleModel model, Material paint, double fuel, double health) {
        UUID id = UUID.randomUUID();
        Vehicle vehicle = new Vehicle(id, world, model, paint, x, y, z, yaw, fuel, health);
        vehicle.fuel = Math.min(vehicle.fuel, capacity(vehicle));
        spawnParts(vehicle);
        Location at = new Location(world, x, y, z, yaw, 0);
        Interaction door = world.spawn(at, Interaction.class, hit -> {
            hit.setInteractionWidth(model.hitboxWidth());
            hit.setInteractionHeight(model.hitboxHeight());
            hit.setResponsive(true);
            mark(hit, id, "door");
        });
        vehicle.interaction = door.getUniqueId();
        vehicles.put(id, vehicle);
        save(vehicle);
        return vehicle;
    }

    private void spawnParts(Vehicle vehicle) {
        Location at = new Location(vehicle.world, vehicle.x, vehicle.y, vehicle.z, vehicle.yaw, 0);
        for (VehicleModel.Part part : vehicle.model.parts(vehicle.paint)) {
            Display display = vehicle.model.spawn(at, part, d -> mark(d, vehicle.id, part.role()));
            vehicle.parts.add(display.getUniqueId());
            if (VehicleModel.BODY.equals(part.role())) vehicle.body = display.getUniqueId();
        }
    }

    /** Upgrade only complete, parked cars, outside the chunk-load callback. Keep the old entities until commit. */
    private boolean upgradeBody(UUID id) {
        Vehicle car = vehicles.get(id);
        if (car == null || !car.stationary() || !car.model.drivable() || active.contains(id)) return false;
        List<VehicleModel.Part> expected = car.model.parts(car.paint);
        if (car.parts.size() != expected.size()) return false;
        List<BlockDisplay> sources = new ArrayList<>();
        for (UUID part : car.parts) {
            if (!(car.world.getEntity(part) instanceof BlockDisplay block) || !block.isValid()) return false;
            String role = tag(block, NamespacedKeyKind.PART);
            Material material = block.getBlock().getMaterial();
            // The order of entities inside a saved chunk is not guaranteed. Match each wheel separately.
            var match = expected.stream().filter(p -> p.role().equals(role) && p.material() == material).findFirst();
            if (match.isEmpty()) return false;
            expected.remove(match.get());
            if (car.model.surface(role) != null) sources.add(block);
        }
        UUID original = car.body;
        Map<UUID, Display> replacements = new HashMap<>();
        try {
            byte[] cargo = holds.takeSnapshot(car);
            for (BlockDisplay source : sources) {
                var part = new VehicleModel.Part(tag(source, NamespacedKeyKind.PART), source.getBlock().getMaterial(), source.getTransformation());
                Display replacement = car.model.spawn(source.getLocation(), part,
                        target -> source.getPersistentDataContainer().copyTo(target.getPersistentDataContainer(), true));
                replacements.put(source.getUniqueId(), replacement);
                if (!replacement.isValid()) throw new IllegalStateException("Affichage du véhicule refusé");
            }
            car.body = replacements.get(original).getUniqueId();
            holds.restore(car, cargo);
        } catch (RuntimeException failure) {
            car.body = original;
            replacements.values().forEach(Entity::remove);
            plugin.getLogger().log(Level.WARNING, "Carrosserie conservée sur " + id, failure);
            return true;
        }
        car.parts.replaceAll(part -> replacements.containsKey(part) ? replacements.get(part).getUniqueId() : part);
        sources.forEach(Entity::remove);
        return true;
    }

    private void save(Vehicle vehicle) {
        Entity body = vehicle.body == null ? null : Bukkit.getEntity(vehicle.body);
        if (body != null) body.getPersistentDataContainer().set(plugin.keys().vehicleState, PersistentDataType.STRING, vehicle.encode());
    }

    /** An empty car standing still becomes solid: barrier blocks in its free footprint, removed when someone gets in. */
    private void park(Vehicle vehicle) {
        clingers.release(vehicle);
        unpark(vehicle);
        if (vehicle.model == VehicleModel.MOTORBIKE || vehicle.model.afloat()) {
            // Boats must never leave barriers in a channel.
            // Barriers would enclose the bike's small hitbox: clicks would hit the blocks, never the bike.
            active.remove(vehicle.id);
            save(vehicle);
            return;
        }
        double rad = Math.toRadians(vehicle.yaw);
        double fx = -Math.sin(rad), fz = Math.cos(rad), lx = Math.cos(rad), lz = Math.sin(rad);
        Set<Long> cells = new HashSet<>();
        double halfWidth = vehicle.model.halfWidth(), halfLength = vehicle.model.halfLength();
        for (double a = -halfWidth; a <= halfWidth + 0.01; a += 0.4) {
            for (double b = -halfLength; b <= halfLength + 0.01; b += 0.5) {
                int bx = (int) Math.floor(vehicle.x + fx * b + lx * a), bz = (int) Math.floor(vehicle.z + fz * b + lz * a);
                cells.add(key(bx, bz));
            }
        }
        int low = (int) Math.floor(vehicle.y + 0.01), high = (int) Math.floor(vehicle.y + 1.6);
        for (long cell : cells) {
            int bx = (int) (cell >> 32), bz = (int) cell;
            if (!vehicle.world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
            for (int by = low; by <= high; by++) {
                Block block = vehicle.world.getBlockAt(bx, by, bz);
                if (!block.getType().isAir()) continue;
                block.setType(Material.BARRIER, false);
                vehicle.barriers.add(new int[]{bx, by, bz});
            }
        }
        active.remove(vehicle.id);
        save(vehicle);
    }

    private void unpark(Vehicle vehicle) {
        for (int[] cell : vehicle.barriers) {
            if (!vehicle.world.isChunkLoaded(cell[0] >> 4, cell[2] >> 4)) continue;
            Block block = vehicle.world.getBlockAt(cell[0], cell[1], cell[2]);
            if (block.getType() == Material.BARRIER) block.setType(Material.AIR, false);
        }
        vehicle.barriers.clear();
    }

    /** Moves every display, the hitbox and the seats (with their riders) to the car's position. */
    private void place(Vehicle vehicle) {
        Location at = new Location(vehicle.world, vehicle.x, vehicle.y, vehicle.z, vehicle.yaw, 0);
        for (UUID id : vehicle.parts) {
            Entity part = Bukkit.getEntity(id);
            if (part != null) part.teleport(at);
        }
        Entity door = vehicle.interaction == null ? null : Bukkit.getEntity(vehicle.interaction);
        if (door != null) door.teleport(at);
        for (int seat = 0; seat < Vehicle.SEATS; seat++) {
            Entity chair = vehicle.seats[seat] == null ? null : Bukkit.getEntity(vehicle.seats[seat]);
            if (chair != null) {
                Player player = rider(vehicle, seat);
                Location target = seatLocation(vehicle, seat);
                if (player != null) seatMoves.put(player.getUniqueId(), target);
                try { chair.teleport(target, TeleportFlag.EntityState.RETAIN_PASSENGERS); }
                finally { if (player != null) seatMoves.remove(player.getUniqueId()); }
            }
        }
    }

    private Location local(Vehicle vehicle, double lx, double ly, double lz) {
        double rad = Math.toRadians(vehicle.yaw);
        return new Location(vehicle.world, vehicle.x - Math.sin(rad) * lz + Math.cos(rad) * lx, vehicle.y + ly,
                vehicle.z + Math.cos(rad) * lz + Math.sin(rad) * lx, vehicle.yaw, 0);
    }

    private Location seatLocation(Vehicle vehicle, int seat) {
        double[] at = vehicle.model.seat(seat);
        Location location = local(vehicle, at[0], vehicle.model.seatY(), at[1]);
        // Keep the invisible mount's rotation fixed: changing it would rotate the player's camera every tick.
        location.setYaw(0);
        return location;
    }

    // ------------------------------------------------------------------ getting in and out

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction door) || !scenarioWorld(door.getWorld())) return;
        String id = tag(door, NamespacedKeyKind.ID);
        if (id == null) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        UUID carId;
        try { carId = UUID.fromString(id); }
        catch (IllegalArgumentException ex) { return; }
        if (!vehicles.containsKey(carId)) register(door.getWorld().getNearbyEntities(door.getLocation(), 1, 2, 1));
        Vehicle car = vehicles.get(carId);
        if (car != null && door.getUniqueId().equals(car.interaction)) use(event.getPlayer(), car);
    }

    /** At the rear, the solid parked footprint can hide the central Interaction entity. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBody(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || block.getType() != Material.BARRIER
                || !scenarioWorld(block.getWorld()) || isRiding(event.getPlayer())) return;
        Vehicle car = parkedAt(block);
        if (car == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) use(event.getPlayer(), car);
    }

    private Vehicle parkedAt(Block block) {
        for (Entity entity : block.getWorld().getNearbyEntities(block.getLocation().add(.5, .5, .5), 4, 3, 4)) {
            if (!(entity instanceof Interaction)) continue;
            String id = tag(entity, NamespacedKeyKind.ID);
            if (id == null) continue;
            Vehicle car;
            try { car = vehicles.get(UUID.fromString(id)); }
            catch (IllegalArgumentException ex) { continue; }
            if (car == null || !entity.getUniqueId().equals(car.interaction)) continue;
            for (int[] cell : car.barriers)
                if (cell[0] == block.getX() && cell[1] == block.getY() && cell[2] == block.getZ()) return car;
        }
        return null;
    }

    private void use(Player player, Vehicle vehicle) {
        if (!plugin.scenario().isEnabled() || !plugin.sessions().isSurvivor(player) || plugin.sessions().isTransitioning(player)
                || player.isDead() || plugin.intro().playing(player) || player.isInsideVehicle()
                || player.getGameMode() != GameMode.SURVIVAL || !player.getWorld().equals(vehicle.world)) return;
        if (ticks - lastClick.getOrDefault(player.getUniqueId(), -5L) < 5) return;
        lastClick.put(player.getUniqueId(), ticks);
        if (vehicle.burning) {
            Text.warn(player, "Véhicule en feu ! Éloigne-toi.");
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.isEmpty() && holds.interact(player, vehicle)) return;
        boolean can = plugin.items().is(hand, ItemRegistry.JERRYCAN);
        boolean kit = plugin.items().is(hand, ItemRegistry.REPAIR_KIT);
        boolean scrap = plugin.items().is(hand, "scrap");
        if (!vehicle.model.drivable()) {
            if (kit || can) Text.warn(player, "Une épave calcinée ne roulera plus.");
            else salvage(player, vehicle);
            return;
        }
        if ((kit || scrap || can) && !vehicle.stationary()) {
            Text.warn(player, "Pour intervenir, gare le véhicule et fais descendre les occupants.");
            return;
        }
        if (can) {
            if (!plugin.items().singleCan(hand)) Text.warn(player, "Prends un seul jerrican en main.");
            else if (player.isSneaking()) siphon(player, vehicle, hand);
            else if (!refuel(player, vehicle, hand)) enter(player, vehicle);
        } else if (kit || scrap) {
            repair(player, vehicle, hand, kit);
        } else {
            enter(player, vehicle);
        }
    }

    public String clingersTest(Location base) {
        return clingers.selfTest(base);
    }

    /** Self-test: each model keeps its stacks through a save, a restart of the cache and a reload. */
    public String holdTest(Location base) {
        World world = base.getWorld();
        verifyLegacyBody(base);
        var city = CityLayout.of(4242, true, true, 6);
        BoatPassage.verifyMoorings(city,world);
        var random = new java.util.Random(148);
        var models = java.util.EnumSet.noneOf(VehicleModel.class);
        for (int i=0; i<1000; i++) {
            var spot = new CityLayout.VehicleSpot(1600, 65, 1800, true, random.nextLong());
            var model = fleet(city, spot);
            if (model != fleet(city,spot) || Streets.carBurnt(spot.seed()) != (model == VehicleModel.WRECK))
                throw new IllegalStateException("Plan de stationnement incohérent");
            models.add(model);
        }
        var roads = java.util.EnumSet.allOf(VehicleModel.class);
        roads.removeIf(m -> m == VehicleModel.MOTORBIKE || m.afloat());
        if (!models.equals(roads))
            throw new IllegalStateException("Flotte incomplète " + models);
        StringBuilder summary = new StringBuilder();
        for (VehicleModel model : VehicleModel.values()) {
            if (model.holdSlots() == 0) continue;
            Vehicle vehicle = spawn(world, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0f, model, Material.RED_CONCRETE, 5, 100);
            try {
                holds.selfTest(vehicle, () -> toWreck(vehicle));
                verifyDisplays(vehicle, false);
                summary.append(model.label()).append(' ').append(model.holdSlots()).append(" places, ");
            } finally {
                holds.close(vehicle);
                remove(vehicle);
            }
        }
        return summary + "contenu conservé après rechargement et conversion des anciennes carrosseries";
    }

    /** A pre-PBR body with an opaque hold must survive registration and the deferred display conversion. */
    private void verifyLegacyBody(Location base) {
        UUID id = UUID.randomUUID();
        VehicleModel model = VehicleModel.SEDAN;
        List<Entity> old = new ArrayList<>();
        byte[] raw = {7, 42, -1};
        try {
            for (VehicleModel.Part part : model.parts(Material.CYAN_CONCRETE)) {
                old.add(base.getWorld().spawn(base, BlockDisplay.class, display -> {
                    mark(display, id, part.role());
                    display.setBlock(part.material().createBlockData());
                    display.setTransformation(part.transformation());
                    if (VehicleModel.BODY.equals(part.role())) {
                        var data = display.getPersistentDataContainer();
                        data.set(plugin.keys().vehicleState, PersistentDataType.STRING, "1;SEDAN;CYAN_CONCRETE;4.0;73.0;0;");
                        data.set(plugin.keys().vehicleHold, PersistentDataType.BYTE_ARRAY, raw);
                    }
                    if (VehicleModel.HEADLIGHT.equals(part.role())) {
                        display.setBlock(Material.SEA_LANTERN.createBlockData());
                        display.setBrightness(new Display.Brightness(12, 14));
                    }
                }));
            }
            register(old);
            Vehicle car = vehicles.get(id);
            if (!legacyBodies.remove(id) || !upgradeBody(id) || old.getFirst().isValid() || upgradeBody(id)
                    || !java.util.Arrays.equals(raw, holds.takeSnapshot(car)))
                throw new IllegalStateException("Conversion de carrosserie ou conservation de la soute incorrecte");
            verifyDisplays(car, false);
            String state = car.world.getEntity(car.body).getPersistentDataContainer().get(plugin.keys().vehicleState, PersistentDataType.STRING);
            if (!car.encode().equals(state)) throw new IllegalStateException("État perdu pendant la conversion");
        } finally {
            legacyBodies.remove(id);
            if (vehicles.containsKey(id)) remove(vehicles.get(id));
            old.forEach(Entity::remove);
        }
    }

    private void verifyReloadedLights(Vehicle car) {
        List<Entity> parts = new ArrayList<>();
        for (UUID id : car.parts) {
            Display display = (Display) car.world.getEntity(id);
            parts.add(display);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setGlowing(true);
            display.setShadowRadius(2f);
            display.setShadowStrength(1f);
            String role = tag(display, NamespacedKeyKind.PART);
            Material wrongLamp = VehicleModel.lamp(role, !car.engineOn);
            if (wrongLamp != null) ((BlockDisplay) display).setBlock(wrongLamp.createBlockData());
        }
        register(parts);
        if (parts.size() != car.parts.size()) throw new IllegalStateException("Pièces dupliquées au rechargement");
        verifyDisplays(car, car.engineOn);
    }

    private void verifyDisplays(Vehicle car, boolean engineOn) {
        if (car.engineOn != engineOn) throw new IllegalStateException("État des feux incohérent");
        Display.Brightness ambient = lampAmbient(car);
        int shadows = 0;
        for (UUID id : car.parts) {
            if (!(car.world.getEntity(id) instanceof Display display)) throw new IllegalStateException("Pièce absente");
            String role = tag(display, NamespacedKeyKind.PART);
            String surface = car.model.surface(role);
            if (surface != null) {
                if (!(display instanceof ItemDisplay item) || item.getItemDisplayTransform() != ItemDisplay.ItemDisplayTransform.NONE)
                    throw new IllegalStateException("Pièce non convertie " + role);
                var data = item.getItemStack().getData(DataComponentTypes.CUSTOM_MODEL_DATA);
                if (data == null || !data.strings().equals(List.of(surface))
                        || id.equals(car.body) && item.getItemStack().getType() != car.paint)
                    throw new IllegalStateException("Matériau manquant " + role);
            } else if (!(display instanceof BlockDisplay block) || VehicleModel.lamp(role, engineOn) != null
                    && block.getBlock().getMaterial() != VehicleModel.lamp(role, engineOn)) {
                throw new IllegalStateException("Bloc ou feu incorrect " + role);
            }
            if (display.isGlowing() || !java.util.Objects.equals(display.getBrightness(), VehicleModel.brightness(role, ambient))
                    || (display.getShadowRadius() > 0) != id.equals(car.body)
                    || (display.getShadowStrength() > 0) != id.equals(car.body) || display.getShadowStrength() > .35f)
                throw new IllegalStateException("Éclairage ou ombre incorrect " + role);
            if (display.getShadowRadius() > 0) shadows++;
        }
        if (shadows != 1) throw new IllegalStateException("Ombre de carrosserie absente ou répétée");
    }

    private void enter(Player player, Vehicle vehicle) {
        if (Math.abs(vehicle.speed) > 0.2) {
            Text.warn(player, "Elle roule trop vite pour monter.");
            return;
        }
        int seat = vehicle.freeSeat(false);
        if (seat < 0) {
            Text.warn(player, "Plus de place dans cette " + vehicle.model.label() + ".");
            return;
        }
        holds.close(vehicle);
        if (!vehicle.occupied()) unpark(vehicle);
        if (seat == 0) player.setRotation(vehicle.yaw, player.getLocation().getPitch());
        if (!mount(vehicle, seat, player, null)) {
            if (!vehicle.occupied()) park(vehicle);
            return;
        }
        active.add(vehicle.id);
        vehicle.world.playSound(seatLocation(vehicle, seat), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.9f, 1.4f);
        boardFollowers(player);
        if (seat == 0) {
            Text.info(player, "Au volant. Avancer/reculer : tes touches habituelles. Direction : souris (ou gauche/droite). Appuie une fois sur Saut sans accélérer pour freiner et couper le moteur. Sprint : klaxon."
                    + " Maj : descendre. Le moteur s'entend de loin.");
            if (!plugin.settings().play().vehicles().enabled()) Text.warn(player, "Les voitures sont immobilisées sur ce serveur.");
            else if (vehicle.health <= 0) Text.warn(player, "Véhicule en panne. Descends puis utilise un kit de réparation ou de la ferraille.");
            else if (vehicle.fuel <= 0) Text.warn(player, "Réservoir vide : siphonne une autre voiture avec un jerrican.");
            else Text.info(player, "Plus tu accélères, plus les infectés t’entendent. Un coup de frein à main les décroche.");
            if (vehicle.model.holdSlots() > 0) Text.info(player, "Coffre partagé à l’arrêt. Clic droit à main vide à l’arrière.");
        } else {
            Text.info(player, "Passager. Maj pour descendre.");
        }
    }

    private boolean mount(Vehicle vehicle, int seat, LivingEntity rider, UUID leader) {
        ItemDisplay chair = vehicle.world.spawn(seatLocation(vehicle, seat), ItemDisplay.class, d -> {
            // Paper saves passengers with the root entity. A non-persistent seat would lose the NPC.
            d.setPersistent(leader != null);
            if (leader != null) d.getPersistentDataContainer().set(plugin.keys().vehiclePart, PersistentDataType.STRING, ESCORT_SEAT);
            d.setTeleportDuration(2);
            d.setShadowStrength(0);
            d.setShadowRadius(0);
        });
        if (!chair.addPassenger(rider)) {
            chair.remove();
            return false;
        }
        vehicle.seats[seat] = chair.getUniqueId();
        vehicle.riders[seat] = rider.getUniqueId();
        vehicle.leaders[seat] = leader;
        seatToCar.put(chair.getUniqueId(), vehicle.id);
        riderToCar.put(rider.getUniqueId(), vehicle.id);
        if (rider instanceof Player player) vehicle.syncDoor(plugin, player);
        return true;
    }

    /** Also handles a rescue or a new follow order while already seated. */
    public void boardFollowers(Player player) {
        UUID id = player.getUniqueId();
        Vehicle car = vehicles.get(riderToCar.get(id));
        if (car == null || !car.world.equals(player.getWorld()) || Math.abs(car.speed) > .2
                || car.burning || !car.model.drivable() || !plugin.sessions().isSurvivor(player)
                || plugin.sessions().isTransitioning(player) || !plugin.scenario().isEnabled()) return;
        var group = plugin.survivors().followers(id, local(car, 0, 0, 0));
        if (group.isEmpty()) return;
        int aboard = board(car, id, group);
        if (aboard > 0) Text.good(player, aboard == 1 ? "Un survivant monte avec toi." : aboard + " survivants montent avec toi.");
        if (aboard < group.size()) Text.warn(player, "Tout le monde n’a pas pu monter. Les autres attendent sur place.");
    }

    private int board(Vehicle car, UUID leader, List<Mannequin> group) {
        int count = 0;
        for (Mannequin follower : group) {
            int seat = car.freeSeat(true);
            if (seat < 0) break;
            if (mount(car, seat, follower, leader)) {
                follower.setRotation(car.yaw, 0);
                count++;
            }
        }
        return count;
    }

    private void clearSeat(Vehicle vehicle, int seat) {
        UUID chairId = vehicle.seats[seat], rider = vehicle.riders[seat], leader = vehicle.leaders[seat];
        if (chairId != null) seatToCar.remove(chairId);
        if (rider != null) riderToCar.remove(rider);
        vehicle.seats[seat] = null;
        vehicle.riders[seat] = null;
        vehicle.leaders[seat] = null;
        if (leader != null) {
            Entity chair = chairId == null ? null : vehicle.world.getEntity(chairId);
            if (chair == null) return;
            if (vehicle.world.getEntity(rider) instanceof Mannequin npc && chair.equals(npc.getVehicle())) {
                npc.leaveVehicle();
                Location out = exitSpot(vehicle, seat, npc);
                if (out != null && !npc.isDead()) npc.teleport(out);
            }
            chair.remove();
        } else if (rider != null) {
            Player player = Bukkit.getPlayer(rider);
            if (player != null) vehicle.syncDoor(plugin, player);
            for (int i = 1; i < Vehicle.SEATS; i++)
                if (rider.equals(vehicle.leaders[i])) clearSeat(vehicle, i);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        UUID carId = seatToCar.get(event.getDismounted().getUniqueId());
        if (carId == null || !(event.getEntity() instanceof Player player)) return;
        Vehicle vehicle = vehicles.get(carId);
        if (vehicle == null) return;
        int seat = vehicle.seatOf(player.getUniqueId());
        if (seat < 0) return;
        Entity chair = event.getDismounted();
        double speed = Math.abs(vehicle.speed);
        clearSeat(vehicle, seat);
        if (seat == 0 && vehicle.engineOn) stopEngine(vehicle);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            chair.remove();
            if (!player.isOnline() || player.isDead() || player.isInsideVehicle() || !player.getWorld().equals(vehicle.world)
                    || plugin.sessions().isTransitioning(player) || player.getLocation().distanceSquared(local(vehicle, 0, 0, 0)) > 36) return;
            Location out = exitSpot(vehicle, seat, player);
            if (out != null) plugin.sessions().teleport(player, out);
            if (speed > 0.3) player.damage((speed - 0.25) * 16, DamageSource.builder(DamageType.FALL).build());
            vehicle.world.playSound(player.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_OPEN, 0.9f, 1.4f);
        });
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        lastClick.remove(player.getUniqueId());
        UUID carId = riderToCar.get(player.getUniqueId());
        if (carId == null) return;
        Vehicle vehicle = vehicles.get(carId);
        int seat = vehicle == null ? -1 : vehicle.seatOf(player.getUniqueId());
        Entity chair = seat < 0 ? null : Bukkit.getEntity(vehicle.seats[seat]);
        if (vehicle != null && seat >= 0) clearSeat(vehicle, seat);
        else riderToCar.remove(player.getUniqueId());
        player.leaveVehicle();
        if (chair != null) chair.remove();
        if (vehicle != null && seat >= 0) {
            if (seat == 0 && vehicle.engineOn) stopEngine(vehicle);
            Location out = exitSpot(vehicle, seat, player);
            if (out != null) player.teleport(out);
        }
    }

    /** Beside the door, else the other side, the front or the back; the ground must hold and the head be free. */
    private Location exitSpot(Vehicle vehicle, int seat, LivingEntity rider) {
        double side = vehicle.model.seat(seat)[0] >= 0 ? 1 : -1, lz = vehicle.model.seat(seat)[1];
        double[][] tries = {{side * 1.6, lz}, {-side * 1.6, lz}, {0, 3.0}, {0, -3.0}};
        Location swim = null;
        for (double[] attempt : tries) {
            Location spot = local(vehicle, attempt[0], 0, attempt[1]);
            int bx = spot.getBlockX(), bz = spot.getBlockZ();
            if (!vehicle.world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
            for (int dy : new int[]{0, 1, -1}) {
                int by = (int) Math.floor(vehicle.y + 0.01) + dy;
                Block feet = vehicle.world.getBlockAt(bx, by, bz);
                if (vehicle.model.afloat() && swim == null && dy == 0 && feet.isEmpty()
                        && feet.getRelative(0, 1, 0).isEmpty() && feet.getRelative(0, -1, 0).getType() == Material.WATER)
                    swim = new Location(vehicle.world, bx + .5, by, bz + .5, rider.getYaw(), rider.getPitch());
                if (!feet.isPassable() || feet.isLiquid() || !feet.getRelative(0, 1, 0).isPassable()
                        || !feet.getRelative(0, -1, 0).getType().isSolid()) continue;
                return new Location(vehicle.world, bx + 0.5, by, bz + 0.5, rider.getYaw(), rider.getPitch());
            }
        }
        return swim;
    }

    // ------------------------------------------------------------------ fuel, repairs, wrecks

    private void siphon(Player player, Vehicle vehicle, ItemStack can) {
        double capacity = plugin.settings().play().vehicles().jerrycanLitres();
        double room = capacity - plugin.items().fuel(can);
        if (room <= 1e-6) {
            Text.warn(player, "Ton jerrican est plein.");
            return;
        }
        if (vehicle.fuel <= 1e-6) {
            Text.warn(player, "Réservoir vide : rien à siphonner.");
            return;
        }
        double taken = Math.min(room, vehicle.fuel);
        vehicle.fuel -= taken;
        plugin.items().setFuel(can, plugin.items().fuel(can) + taken);
        player.getInventory().setItemInMainHand(can);
        vehicle.world.playSound(player.getLocation(), Sound.ITEM_BUCKET_FILL, 1f, 0.8f);
        Text.good(player, String.format(java.util.Locale.ROOT, "Siphonné %.1f L. Il reste %.1f L dans le réservoir.", taken, vehicle.fuel));
        save(vehicle);
    }

    /** Pours the jerrycan into the tank; false when there is nothing to pour (the click then gets the player in). */
    private boolean refuel(Player player, Vehicle vehicle, ItemStack can) {
        double litres = plugin.items().fuel(can);
        if (litres == 0 && vehicle.fuel == 0) {
            Text.warn(player, "Jerrican vide. Remplis-le à une pompe ou siphonne un véhicule avec Maj + clic droit.");
            return true;
        }
        double poured = vehicle.fill(litres, capacity(vehicle));
        if (poured <= 0) return false;
        plugin.items().setFuel(can, litres - poured);
        player.getInventory().setItemInMainHand(can);
        vehicle.world.playSound(player.getLocation(), Sound.ITEM_BUCKET_EMPTY_LAVA, 1f, 1.2f);
        Text.good(player, String.format(Locale.FRANCE, "Ajout de %.1f L. Réservoir %.1f / %.1f L. Clique à nouveau pour monter.",
                poured, vehicle.fuel, capacity(vehicle)));
        save(vehicle);
        return true;
    }

    private void repair(Player player, Vehicle vehicle, ItemStack supplies, boolean kit) {
        double restored = vehicle.repair(kit);
        if (restored <= 0) {
            Text.info(player, "Le véhicule est en bon état.");
            return;
        }
        if (supplies.getAmount() == 1) player.getInventory().setItemInMainHand(null);
        else player.getInventory().setItemInMainHand(supplies.asQuantity(supplies.getAmount() - 1));
        save(vehicle);
        vehicle.world.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.8f, 1.3f);
        plugin.noise().emit(player.getLocation(), 10, player, PersonalNoise.Kind.CRAFT);
        Text.good(player, String.format(Locale.FRANCE, "Véhicule réparé de %.0f points · état %.0f %%", restored, vehicle.health));
    }

    /** A burnt-out car gives a little scrap, once. */
    private void salvage(Player player, Vehicle vehicle) {
        if (vehicle.salvaged) {
            Text.info(player, "Épave déjà dépouillée.");
            return;
        }
        vehicle.salvaged = true;
        int amount = 1 + (int) Math.floorMod(vehicle.id.getLeastSignificantBits(), 3L);
        ItemStack scrap = plugin.items().create("scrap", amount);
        for (ItemStack left : player.getInventory().addItem(scrap).values()) vehicle.world.dropItemNaturally(player.getLocation(), left);
        if (Math.floorMod(vehicle.id.getMostSignificantBits(), 4L) == 0) {
            for (ItemStack left : player.getInventory().addItem(plugin.items().create("spring", 1)).values())
                vehicle.world.dropItemNaturally(player.getLocation(), left);
        }
        vehicle.world.playSound(player.getLocation(), Sound.BLOCK_CHAIN_BREAK, 1f, 0.7f);
        plugin.noise().emit(player.getLocation(), 12, player, PersonalNoise.Kind.CRAFT);
        Text.good(player, "Tu récupères " + amount + " ferraille sur l'épave.");
        save(vehicle);
    }

    // ------------------------------------------------------------------ driving

    /** Displays have no physical surface once the parking barriers are removed. */
    private final class BodyContacts implements Listener {
        private boolean listening;

        // A registered move handler makes Paper build events for moving mobs in every world.
        void listen(boolean enable) {
            if (listening == enable) return;
            if (enable) plugin.getServer().getPluginManager().registerEvents(this, plugin);
            else EntityMoveEvent.getHandlerList().unregister(this);
            listening = enable;
        }

        private boolean infected(Mob mob) {
            return mob.isValid() && !mob.isDead() && !mob.isInsideVehicle()
                    && !clingers.attached(mob.getUniqueId()) && plugin.mobs().isScenarioMob(mob);
        }

        /** Clip native movement before the position is sent. Leave pathfinding and the target intact. */
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onMove(EntityMoveEvent event) {
            if (!(event.getEntity() instanceof Mob mob) || !event.hasChangedPosition()
                    || !scenarioWorld(mob.getWorld()) || !infected(mob)) return;
            for (UUID id : active) {
                Vehicle car = vehicles.get(id);
                if (car == null || !car.occupied() || car.world != mob.getWorld()) continue;
                var hit = VehicleHull.of(car.model).contact(event.getTo(), mob.getWidth(), mob.getHeight(),
                        car.x, car.y, car.z, car.yaw);
                if (hit == null) continue;
                Location outside = hit.outside(event.getTo());
                if (VehicleHull.clearPath(mob, outside)) event.setTo(outside);
                else event.setCancelled(true);
                mob.setVelocity(hit.slide(mob.getVelocity()));
                return;
            }
        }

        /** Also handle the inverse case: a turn or a slow manoeuvre moves a door onto a stationary mob. */
        boolean makeRoom(Vehicle car, double x, double y, double z, float yaw) {
            VehicleHull hull = VehicleHull.of(car.model);
            Location center = new Location(car.world, x, y + hull.roof() / 2, z);
            double reach = Math.hypot(hull.side(), Math.max(hull.front(), hull.rear()));
            for (Mob mob : car.world.getNearbyEntitiesByType(Mob.class, center, reach, hull.roof() / 2, reach)) {
                if (!infected(mob)) continue;
                Location at = mob.getLocation();
                var hit = hull.contact(at, mob.getWidth(), mob.getHeight(), x, y, z, yaw);
                if (hit == null) continue;
                Location outside = hit.outside(at);
                Vector velocity = hit.slide(mob.getVelocity());
                if (!VehicleHull.clearPath(mob, outside)
                        || !mob.teleport(outside, TeleportFlag.EntityState.RETAIN_PASSENGERS)) return false;
                mob.setVelocity(velocity);
            }
            return true;
        }
    }

    private void tick() {
        ticks++;
        upgradePending();
        if (!legacyBodies.isEmpty()) PendingWork.drain(legacyBodies, 2, 8, this::upgradeBody);
        holds.tick();
        contacts.listen(!active.isEmpty() && plugin.scenario().isEnabled());
        if (active.isEmpty()) return;
        for (UUID id : List.copyOf(active)) {
            Vehicle vehicle = vehicles.get(id);
            if (vehicle == null) {
                active.remove(id);
                continue;
            }
            try {
                step(vehicle);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Voiture " + id + " immobilisée après une erreur", e);
                vehicle.speed = 0;
                clingers.release(vehicle);
                if (vehicle.engineOn) stopEngine(vehicle);
            }
        }
    }

    private Player rider(Vehicle vehicle, int seat) {
        return vehicle.riders[seat] == null ? null : Bukkit.getPlayer(vehicle.riders[seat]);
    }

    private record Controls(boolean forward, boolean backward, boolean left, boolean right, boolean handbrake, boolean horn) {
    }

    private void step(Vehicle vehicle) {
        // Death, transformation, dismissal and guard orders can all end a ride independently.
        for (int i = 1; i < Vehicle.SEATS; i++) {
            UUID leader = vehicle.leaders[i];
            if (leader == null) continue;
            if (!(vehicle.world.getEntity(vehicle.riders[i]) instanceof Mannequin npc)
                    || npc.getVehicle() == null || !vehicle.seats[i].equals(npc.getVehicle().getUniqueId())
                    || !plugin.survivors().follows(npc, leader)) clearSeat(vehicle, i);
            else npc.setRotation(vehicle.yaw, 0);
        }
        Player driver = rider(vehicle, 0);
        Input input = driver == null ? null : driver.getCurrentInput();
        Controls controls = input == null ? new Controls(false, false, false, false, true, false)
                : new Controls(input.isForward(), input.isBackward(), input.isLeft(), input.isRight(), input.isJump(), input.isSprint());
        drive(vehicle, controls, driver, false);
    }

    private record Motion(double x, double z, float yaw, double fx, double fz, double ground) {
        boolean blocked() { return Double.isNaN(ground); }
    }

    private Motion preview(Vehicle vehicle, double speed, float steering) {
        float yaw = vehicle.yaw + steering;
        double rad = Math.toRadians(yaw), fx = -Math.sin(rad), fz = Math.cos(rad);
        double x = vehicle.x + fx * speed, z = vehicle.z + fz * speed;
        double ground = speed == 0 ? vehicle.y : probe(vehicle, x, z, yaw, speed);
        return new Motion(x, z, yaw, fx, fz, ground);
    }

    /** While parking, unwind the steering only if the entire car can pass straight ahead. */
    private Motion manoeuvre(Vehicle vehicle, double speed, float steering) {
        var requested = preview(vehicle, speed, steering);
        if (!requested.blocked() || steering == 0 || Math.abs(speed) >= .18) return requested;
        var straight = preview(vehicle, speed, 0);
        if (straight.blocked()) return requested;
        var eased = preview(vehicle, speed, steering / 2);
        return eased.blocked() ? straight : eased;
    }

    private void drive(Vehicle vehicle, Controls controls, Player driver, boolean simulated) {
        vehicle.ticks++;
        ApocalypseConfig.Vehicles rules = plugin.settings().play().vehicles();
        boolean forward = controls.forward(), backward = controls.backward(), left = controls.left(), right = controls.right();
        boolean handbrake = controls.handbrake(), horn = controls.horn();
        boolean driven = driver != null || simulated;
        boolean canRun = (simulated || rules.enabled() && plugin.scenario().isEnabled()) && vehicle.model.drivable()
                && vehicle.fuel > 0 && vehicle.health > 0;
        vehicle.parking = driven && vehicle.engineOn &&
                VehiclePhysics.parking(vehicle.parking, handbrake, forward, backward);
        handbrake |= vehicle.parking;
        if (driven && vehicle.engineOn && VehiclePhysics.cutIgnition(handbrake, forward, backward, vehicle.speed)) {
            vehicle.speed = 0;
            stopEngine(vehicle);
            if (driver != null) Text.info(driver, "Moteur coupé · avance ou recule pour redémarrer.");
        }
        if (driven && canRun && !handbrake && !vehicle.engineOn && (forward || backward)) startEngine(vehicle);
        if (vehicle.engineOn && (!driven || !canRun)) {
            if (driver != null && vehicle.fuel <= 0) Text.warn(driver, "Panne sèche : le réservoir est vide.");
            stopEngine(vehicle);
        }
        CityLayout layout = vehicle.world.getGenerator() instanceof GroundZeroGenerator ? CityLayout.of(vehicle.world) : null;
        boolean street = vehicle.model.afloat() || layout == null || layout.isStreet((int) Math.floor(vehicle.x), (int) Math.floor(vehicle.z));
        double max = (street || vehicle.model.offroad() ? rules.maxSpeedRoad() : rules.maxSpeedOffroad()) * vehicle.model.speedFactor();
        float lookYaw = driver != null && left == right ? driver.getLocation().getYaw() : Float.NaN;
        max = VehiclePhysics.cornerLimit(max, left, right, vehicle.yaw, lookYaw);
        double speed = VehiclePhysics.speed(vehicle.speed, forward, backward, handbrake, vehicle.engineOn, max, clingers.count(vehicle));
        if (vehicle.engineOn) {
            // Keep a brief acceleration audible even if the driver releases the key before the one-second pulse.
            vehicle.peakNoise = Math.max(vehicle.peakNoise, VehiclePhysics.engineNoise(rules.engineNoise(), vehicle.health, vehicle.speed, speed));
        }
        float steering = driver != null && left == right
                ? VehiclePhysics.steerToward(speed, vehicle.yaw, lookYaw)
                : VehiclePhysics.steer(speed, left, right);
        var move = manoeuvre(vehicle, speed, steering);
        float yaw = move.yaw();
        double nx = move.x(), nz = move.z(), ground = move.ground();
        if (move.blocked()) {
            crash(vehicle, speed, driver);
            speed = vehicle.speed;
            nx = vehicle.x;
            nz = vehicle.z;
            yaw = vehicle.yaw;
            ground = vehicle.y;
        }
        double y = vehicle.y;
        if (ground > y + 0.01) {
            if (ground - y > 0.4) speed *= vehicle.model.offroad() ? 0.92 : 0.75;
            y = ground;
            vehicle.fall = 0;
        } else if (ground < y - 0.01 || vehicle.fall > 0) {
            vehicle.fall = Math.min(1.2, vehicle.fall + 0.08);
            y = Math.max(ground, y - vehicle.fall);
            if (y <= ground + 0.001) land(vehicle);
        }
        // An infected pinned against masonry cannot be swept through it. Keep the bumper impact below.
        boolean pinned = vehicle.occupied() && plugin.scenario().isEnabled()
                && !contacts.makeRoom(vehicle, nx, y, nz, yaw);
        if (pinned) {
            nx = vehicle.x;
            nz = vehicle.z;
            yaw = vehicle.yaw;
            y = vehicle.y;
        }
        double moved = Math.hypot(nx - vehicle.x, nz - vehicle.z);
        boolean changed = moved > 0 || yaw != vehicle.yaw || y != vehicle.y;
        vehicle.x = nx;
        vehicle.z = nz;
        vehicle.y = y;
        vehicle.yaw = yaw;
        double previousSpeed = vehicle.speed;
        vehicle.speed = speed;
        if (changed) place(vehicle);
        vehicle.travel(moved, rules.fuelPerBlock());
        if (vehicle.engineOn && vehicle.health <= 0) engineDestroyed(vehicle);
        if (vehicle.engineOn && vehicle.ticks % 4 == 0) lights(vehicle);
        clingers.tick(vehicle, driver, handbrake);
        if (Math.abs(vehicle.speed) > 0.02) hit(vehicle, driver, move.fx(), move.fz());
        if (pinned) vehicle.speed = 0;
        boolean pulling = !handbrake && (forward && vehicle.speed > 0 || backward && vehicle.speed < 0);
        effects(vehicle, driver, horn, rules, pulling, vehicle.speed > previousSpeed);
        if (driver != null && vehicle.ticks % 5 == 0) gauge(driver, vehicle);
        if (vehicle.ticks % 100 == 0) {
            save(vehicle);
            vehicle.hits.values().removeIf(at -> System.currentTimeMillis() - at > 2000);
        }
        if (!vehicle.occupied() && vehicle.speed == 0 && vehicle.fall == 0 && !simulated) park(vehicle);
    }

    /**
     * Self-test on the real server, high in the sky: a car on a short test road drives into a wall, then everything is
     * removed. Checks the body, the barrier blocks of a parked car, acceleration, the collision and the damage.
     */
    public String selfTest(Location base) {
        return selfTest(base, VehicleModel.SEDAN);
    }

    public String selfTest(Location base, VehicleModel model) {
        World world = base.getWorld();
        List<Block> built = new ArrayList<>();
        Vehicle vehicle = null;
        ArmorStand passenger = null;
        List<Mannequin> followers = new ArrayList<>();
        try {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -3; dz <= 16; dz++) {
                    Block floor = base.clone().add(dx, -1, dz).getBlock();
                    if (!floor.getType().isAir()) throw new IllegalStateException("emplacement de test occupé");
                    floor.setType(model.afloat() ? Material.WATER : Material.SMOOTH_STONE, false);
                    built.add(floor);
                    if (model.afloat()) {
                        var lower = floor.getRelative(0,-1,0);
                        if (!lower.isEmpty()) throw new IllegalStateException("Chenal occupé");
                        lower.setType(Material.WATER, false);
                        built.add(lower);
                    }
                }
                for (int dy = 0; dy <= 1; dy++) {
                    Block wall = base.clone().add(dx, dy, 16).getBlock();
                    wall.setType(Material.STONE_BRICKS, false);
                    built.add(wall);
                }
            }
            if (model.afloat()) testDraft(base,model);
            else {
                if (model == VehicleModel.TRUCK) testGarage(base);
                testManoeuvre(base, model);
            }
            vehicle = spawn(world, base.getBlockX() + 0.5, base.getBlockY(), base.getBlockZ() + 0.5, 0f, model,
                    Material.RED_CONCRETE, 10, 100);
            int parts = vehicle.parts.size();
            if (parts != model.parts(Material.RED_CONCRETE).size() || vehicle.interaction == null)
                throw new IllegalStateException(parts + " pièces, portière " + vehicle.interaction);
            verifyDisplays(vehicle, false);
            verifyReloadedLights(vehicle);
            park(vehicle);
            int barriers = vehicle.barriers.size();
            if (model == VehicleModel.MOTORBIKE || model.afloat() ? barriers != 0 : barriers < 12)
                throw new IllegalStateException(model.label() + " garée : " + barriers + " blocs barrière (une moto doit rester cliquable, une voiture solide)");
            if (barriers > 0) {
                int[] cell = vehicle.barriers.getFirst();
                if (parkedAt(world.getBlockAt(cell[0], cell[1], cell[2])) != vehicle)
                    throw new IllegalStateException("Carrosserie garée inaccessible au clic");
            }
            unpark(vehicle);
            passenger = world.spawn(seatLocation(vehicle,0),ArmorStand.class, entity -> { entity.setGravity(false); entity.setVisible(false); });
            passenger.setRotation(63f,17f);
            if (!mount(vehicle, 0, passenger, null)) throw new IllegalStateException("Passager de test refusé");
            var testSeat = passenger.getVehicle();
            testBodyContacts(vehicle);
            UUID leader = passenger.getUniqueId();
            // One too many followers, plus a closer stranger who belongs to another player.
            for (int i = 0; i < model.seatCount(); i++)
                followers.add(plugin.survivors().trialFollower(local(vehicle, 1.8, 0, i), leader));
            followers.add(plugin.survivors().trialFollower(local(vehicle, 1, 0, 0), UUID.randomUUID()));
            var candidates = plugin.survivors().followers(leader, local(vehicle, 0, 0, 0));
            if (candidates.size() != model.seatCount() || board(vehicle, leader, candidates) != model.seatCount() - 1
                    || vehicle.freeSeat(true) >= 0 || !leader.equals(vehicle.riders[0]))
                throw new IllegalStateException("Attribution des places incorrecte");
            for (int i = 0; i < followers.size(); i++) {
                Mannequin npc = followers.get(i);
                if (i < model.seatCount() - 1) {
                    if (npc.getVehicle() == null || !npc.getVehicle().isPersistent()
                            || !vehicle.seats[i + 1].equals(npc.getVehicle().getUniqueId()))
                        throw new IllegalStateException("PNJ sans siège persistant");
                } else if (npc.isInsideVehicle()) throw new IllegalStateException("PNJ embarqué à tort");
            }
            Block hedge = model.afloat() ? null : testHedge(vehicle, base, built);
            double startZ = vehicle.z, top = 0;
            int ticks = 0;
            while (ticks < 200 && (ticks < 5 || vehicle.speed > 0)) {
                drive(vehicle, new Controls(true, false, false, false, false, false), null, true);
                if (vehicle.y != base.getBlockY()) throw new IllegalStateException("Le véhicule a grimpé sur la haie");
                if (ticks == 0) {
                    if (vehicle.nextEngineSound != vehicle.ticks + (plugin.horrorModels().hasRecordedEngines() ? 24 : 12)
                            || vehicle.nextVanillaSound != vehicle.ticks + 12)
                        throw new IllegalStateException("Démarrage et premier régime superposés");
                    verifyDisplays(vehicle, true);
                    verifyReloadedLights(vehicle);
                }
                if (vehicle.engineOn && (vehicle.nextEngineSound <= vehicle.ticks || vehicle.nextVanillaSound <= vehicle.ticks))
                    throw new IllegalStateException("Cadence sonore du moteur interrompue");
                top = Math.max(top, vehicle.speed);
                ticks++;
            }
            double travelled = vehicle.z - startZ;
            if (hedge != null && hedge.getType() != Material.AZALEA_LEAVES) throw new IllegalStateException("Haie détruite au passage");
            if (travelled < 8) throw new IllegalStateException("n'a roulé que " + Math.round(travelled) + " blocs");
            if (vehicle.z > base.getZ() + 16 - model.halfLength()) throw new IllegalStateException("a traversé le mur (z " + vehicle.z + ")");
            if (vehicle.health >= 100 - travelled / 200 - .01) throw new IllegalStateException("choc sans dégât");
            if (vehicle.fuel >= 10) throw new IllegalStateException("aucune essence consommée");
            if (!testSeat.getPassengers().contains(passenger) || Math.abs(passenger.getLocation().getYaw()-63f) > .01
                    || Math.abs(passenger.getLocation().getPitch()-17f) > .01) throw new IllegalStateException("Direction du passager écrasée pendant le déplacement");
            String id = vehicle.id.toString();
            Position point = positions(world).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
            for (int i = 1; i < model.seatCount(); i++) {
                var npc = followers.get(i - 1);
                if (!npc.isInsideVehicle() || npc.getLocation().distanceSquared(seatLocation(vehicle, i)) > 2)
                    throw new IllegalStateException("PNJ perdu pendant le trajet");
            }
            clearSeat(vehicle, 0);
            passenger.leaveVehicle();
            testSeat.remove();
            for (int i = 0; i < model.seatCount() - 1; i++) {
                var npc = followers.get(i);
                if (npc.isInsideVehicle() || riderToCar.containsKey(npc.getUniqueId())
                        || !plugin.survivors().follows(npc, leader) || npc.getLocation().distanceSquared(local(vehicle, 0, 0, 0)) > 16
                        || !(model.afloat() ? npc.getLocation().getBlock().getRelative(0,-1,0).getType() == Material.WATER
                                : npc.getLocation().getBlock().getRelative(0,-1,0).getType().isSolid()))
                    throw new IllegalStateException("PNJ mal descendu ou suivi interrompu");
            }
            if (!point.occupied() || !point.model().equals(model.name().toLowerCase(Locale.ROOT))
                    || point.x() != Math.floor(vehicle.x) || point.z() != Math.floor(vehicle.z) || point.yaw() != vehicle.yaw)
                throw new IllegalStateException("Position du véhicule incorrecte sur la carte");
            double afterImpact = vehicle.health, consumed = 10 - vehicle.fuel;
            stopEngine(vehicle);
            if (vehicle.nextEngineSound != 0 || vehicle.nextVanillaSound != 0)
                throw new IllegalStateException("Relance sonore après coupure");
            verifyDisplays(vehicle, false);
            vehicle.speed = 0;
            vehicle.health = 0;
            if (vehicle.repair(true) != 50 || vehicle.repair(false) != 15 || vehicle.repair(true) != 35 || vehicle.repair(true) != 0)
                throw new IllegalStateException("Réparation du moteur incorrecte");
            double tank = capacity(vehicle);
            vehicle.fuel = tank - .25;
            if (addFuel(vehicle.id, 4) != .25 || addFuel(vehicle.id, 1) != 0)
                throw new IllegalStateException("Dépassement du réservoir");
            Entity body = world.getEntity(vehicle.body);
            String state = body.getPersistentDataContainer().get(plugin.keys().vehicleState, PersistentDataType.STRING);
            Vehicle restored = Vehicle.decode(vehicle.id, world, state, 0, 0, 0, 0);
            if (restored.health != 100 || restored.fuel != tank)
                throw new IllegalStateException("État du moteur ou carburant perdu");
            body.remove();
            if (positions(world).stream().anyMatch(p -> p.id().equals(id)))
                throw new IllegalStateException("Véhicule retiré encore publié");
            if (model.afloat()) return parts+" pièces, tirant d’eau, chenal, collision, équipage, carburant et sortie à la nage vérifiés";
            return String.format(java.util.Locale.ROOT, "%d pièces, %d blocs barrière garée, %.0f blocs parcourus jusqu'à %d km/h, infecté maintenu dehors à l’arrêt et en manœuvre, haie traversée, souche et mur bloquants (état %.0f %%, %.2f L consommés), réparation, plein, rechargement, regard du passager, embarquement et sortie des PNJ et carte vérifiés",
                    parts, barriers, travelled, VehiclePhysics.kmh(top), afterImpact, consumed);
        } finally {
            if (passenger != null) {
                Entity chair = passenger.getVehicle();
                if (vehicle != null) clearSeat(vehicle, 0);
                passenger.remove();
                if (chair != null) chair.remove();
            }
            for (Mannequin follower : followers) follower.remove();
            if (vehicle != null) remove(vehicle);
            for (Block block : built) block.setType(Material.AIR, false);
        }
    }

    /** Disposable garage. A beam catches a high cab and a parked bike must clear both ends. */
    private void testGarage(Location base) {
        World world = base.getWorld();
        int x = base.getBlockX(), z = base.getBlockZ()+5, y = base.getBlockY();
        var spot = new CityLayout.VehicleSpot(x-1,y,z-2,false,1L);
        var truck = new Vehicle(UUID.randomUUID(),world,VehicleModel.TRUCK,Material.RED_CONCRETE,x,y,z,0,10,100);
        Block beam = world.getBlockAt(x,y+2,z);
        Block rear = world.getBlockAt(x,y,z-1);
        if (!beam.isEmpty() || !rear.isEmpty() || !clearance(world,spot,truck.model,null,Set.of())
                || !bikeFits(world,x+.5,y,z+.5,0,null) || Double.isNaN(probe(truck,x,z,0,.1)))
            throw new IllegalStateException("Garage libre refusé");
        try {
            beam.setType(Material.STONE_BRICKS,false);
            if (clearance(world,spot,truck.model,null,Set.of()) || !Double.isNaN(probe(truck,x,z,0,.1)))
                throw new IllegalStateException("Linteau traversé par le camion");
            rear.setType(Material.WHITE_CONCRETE,false);
            if (bikeFits(world,x+.5,y,z+.5,0,null))
                throw new IllegalStateException("Roue arrière dans le mur du garage");
        } finally {
            rear.setType(Material.AIR,false);
            beam.setType(Material.AIR,false);
        }
    }

    private void testDraft(Location base, VehicleModel model) {
        Block shoal = base.getBlock().getRelative(0,-2,0);
        shoal.setType(Material.SAND, false);
        boolean shallow = BoatPassage.clear(base.getWorld(),model,base.getBlockX()+.5,base.getBlockY(),base.getBlockZ()+.5,0);
        if (shallow != (model == VehicleModel.RIVER_PATROL))
            throw new IllegalStateException("Tirant d’eau incorrect pour " + model);
        shoal.setType(Material.WATER, false);
    }

    /** A post just inside the turning bumper's arc. Check both ends of a car on the temporary test road. */
    private void testManoeuvre(Location base, VehicleModel model) {
        Block post = base.getBlock().getRelative(-1, 0, 5);
        Block top = post.getRelative(0, 1, 0);
        if (!post.getType().isAir() || !top.getType().isAir()) throw new IllegalStateException("Potelet d’essai occupé");
        try {
            post.setType(Material.STONE_BRICKS, false);
            top.setType(Material.STONE_BRICKS, false);
            for (int sign : new int[]{-1, 1}) {
                double speed = sign * .1;
                float steering = VehiclePhysics.steer(speed, false, true);
                double reach = model.halfLength() + .25 + Math.abs(speed);
                double margin = .65 * reach * Math.abs(Math.sin(Math.toRadians(steering)));
                var test = new Vehicle(UUID.randomUUID(), base.getWorld(), model, Material.RED_CONCRETE,
                        base.getBlockX() + model.halfWidth() + .15 + margin, base.getBlockY(),
                        post.getZ() + .4 - sign * reach, 0, 0, 100);
                var eased = manoeuvre(test, speed, steering);
                if (!preview(test, speed, steering).blocked() || eased.blocked() || eased.yaw() != steering / 2
                        || eased.ground() != test.y || sign * (eased.z() - test.z) <= 0)
                    throw new IllegalStateException("Manœuvre au ras du potelet impossible " + sign);
                if (!manoeuvre(test, sign * .3, VehiclePhysics.steer(sign * .3, false, true)).blocked())
                    throw new IllegalStateException("Collision à vitesse normale évitée à tort " + sign);
                test.x = post.getX() + .5;
                if (!manoeuvre(test, speed, steering).blocked() || !manoeuvre(test, speed, 0).blocked())
                    throw new IllegalStateException("Potelet traversé de face " + sign);
            }
        } finally {
            top.setType(Material.AIR, false);
            post.setType(Material.AIR, false);
        }
    }

    /** A real occupied seat with no engine, then a manoeuvre below the normal impact threshold. */
    private void testBodyContacts(Vehicle car) {
        VehicleHull hull = VehicleHull.of(car.model);
        Mob walker = plugin.mobs().trialPedestrian(ApocalypseConfig.WALKER, local(car, hull.side() + .15, 0, 0));
        if (walker == null) throw new IllegalStateException("Rôdeur d’essai absent");
        active.add(car.id);
        try {
            Location at = walker.getLocation();
            EntityMoveEvent move = new EntityMoveEvent(walker, at.clone().add(.5, 0, 0), at);
            contacts.onMove(move);
            double edge = car.x + hull.side() + walker.getWidth() / 2;
            if (move.isCancelled() || move.getTo().getX() < edge)
                throw new IllegalStateException("Portière traversée à l’arrêt · " + car.model + " · annulé=" + move.isCancelled()
                        + " · rôdeur=" + walker.getBoundingBox() + " · cible=" + move.getTo().toVector()
                        + " · bord attendu=" + edge + " · valide=" + walker.isValid() + " · monté=" + walker.isInsideVehicle());
            Controls idle = new Controls(false, false, false, false, false, false);
            drive(car, idle, null, true);
            if (walker.getX() < edge || car.engineOn) throw new IllegalStateException("Habitacle occupé moteur coupé");
            for (int sign : new int[]{1, -1}) {
                double offset = (sign > 0 ? hull.front() : hull.rear()) + walker.getWidth() / 2;
                if (!walker.teleport(local(car, 0, 0, sign * offset), TeleportFlag.EntityState.RETAIN_PASSENGERS))
                    throw new IllegalStateException("Positionnement au pare-chocs impossible");
                double before = car.z;
                car.speed = sign * .015;
                drive(car, idle, null, true);
                if (sign * (car.z - before) <= 0 || sign * (walker.getZ() - car.z) < offset
                        || !walker.hasAI() || walker.isInsideVehicle())
                    throw new IllegalStateException("Infecté dans la carrosserie en manœuvre " + sign);
            }
            car.speed = 0;
        } finally {
            active.remove(car.id);
            plugin.mobs().forget(walker.getUniqueId());
            walker.remove();
        }
    }

    /** Probe both bumpers against a single stump, then drive through the same hedge without it. */
    private Block testHedge(Vehicle vehicle, Location base, List<Block> built) {
        Block centre = base.getBlock().getRelative(0, 0, 6);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                Block block = centre.getRelative(dx, dy, 0);
                if (!block.getType().isAir()) throw new IllegalStateException("Emplacement de la haie occupé");
                built.add(block);
                block.setType(dy == 0 ? Material.AZALEA_LEAVES : Material.DARK_OAK_LEAVES, false);
            }
        }
        for (Material plant : List.of(Material.MOSS_CARPET, Material.AZALEA, Material.BAMBOO)) {
            centre.setType(plant, false);
            if (support(vehicle, vehicle.x, centre.getZ() + .5) != vehicle.y)
                throw new IllegalStateException("Sol masqué par " + plant);
        }
        for (int direction : new int[]{1, -1}) {
            double z = centre.getZ() + .5 - direction * vehicle.model.halfLength();
            centre.setType(Material.OAK_LOG, false);
            if (!Double.isNaN(probe(vehicle, vehicle.x, z, 0, direction)))
                throw new IllegalStateException("Souche franchie dans la haie");
            centre.setType(Material.AZALEA_LEAVES, false);
            if (probe(vehicle, vehicle.x, z, 0, direction) != vehicle.y)
                throw new IllegalStateException("Feuillage bloquant dans le sens " + direction);
        }
        return centre;
    }

    private void remove(Vehicle vehicle) {
        for (int i = 0; i < Vehicle.SEATS; i++) clearSeat(vehicle, i);
        holds.close(vehicle);
        clingers.release(vehicle);
        unpark(vehicle);
        for (UUID id : vehicle.parts) {
            Entity part = Bukkit.getEntity(id);
            if (part != null) part.remove();
        }
        Entity door = vehicle.interaction == null ? null : Bukkit.getEntity(vehicle.interaction);
        if (door != null) door.remove();
        vehicles.remove(vehicle.id);
        active.remove(vehicle.id);
    }

    /** Ground under the car at the next position, or NaN when a wall, water or the edge of the world is in the way. */
    private double probe(Vehicle vehicle, double nx, double nz, float yaw, double speed) {
        if (vehicle.model.afloat())
            return BoatPassage.clear(vehicle.world, vehicle.model, nx, (int)vehicle.y, nz, yaw) ? vehicle.y : Double.NaN;
        double rad = Math.toRadians(yaw), fx = -Math.sin(rad), fz = Math.cos(rad), lx = Math.cos(rad), lz = Math.sin(rad);
        double best = Double.NEGATIVE_INFINITY;
        // Footprint of the model (a sedan gives the original 0.75 × 1.85 probes); a car-sized probe jams motorbikes.
        double width = vehicle.model.halfWidth(), length = vehicle.model.halfLength();
        for (double a : new double[]{-width, width}) {
            for (double b : new double[]{-(length - 0.5), length - 0.5}) {
                double support = support(vehicle, nx + fx * b + lx * a, nz + fz * b + lz * a);
                if (Double.isNaN(support)) return Double.NaN;
                best = Math.max(best, support);
            }
        }
        double edge = speed >= 0 ? length + 0.25 : -(length + 0.25);
        for (double a : new double[]{-(width + 0.15), 0, width + 0.15}) {
            if (Double.isNaN(support(vehicle, nx + fx * edge + lx * a, nz + fz * edge + lz * a))) return Double.NaN;
        }
        for (double a : new double[]{-(width + 0.2), width + 0.2}) {
            for (double b : new double[]{-(length - 0.65), length - 0.65}) {
                if (Double.isNaN(support(vehicle, nx + fx * b + lx * a, nz + fz * b + lz * a))) return Double.NaN;
            }
        }
        // Wheel probes miss a lintel above a van or above a step. Test the actual roof after climbing.
        int head = (int)Math.ceil(Math.max(vehicle.y,best) + VehicleHull.of(vehicle.model).roof()) - 1;
        if (head >= vehicle.y + 2 && !VehicleHull.clear(vehicle.model,nx,nz,yaw,(x,z) -> {
            if (!vehicle.world.isChunkLoaded(x>>4,z>>4)) return false;
            Block b = vehicle.world.getBlockAt(x,head,z);
            return b.isPassable() || softVegetation(b.getType());
        })) return Double.NaN;
        return best;
    }

    private double support(Vehicle vehicle, double px, double pz) {
        World world = vehicle.world;
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        if (!world.isChunkLoaded(bx >> 4, bz >> 4) || !world.getWorldBorder().isInside(new Location(world, px, vehicle.y, pz)))
            return Double.NaN;
        double climb = vehicle.model.climb();
        int top = (int) Math.floor(vehicle.y + climb + 0.6), bottom = (int) Math.floor(vehicle.y) - 3;
        for (int by = top; by >= bottom; by--) {
            Block block = world.getBlockAt(bx, by, bz);
            if (block.isLiquid()) return Double.NaN;
            if (block.isPassable()) continue;
            // Keep looking below the foliage: it must neither lift the wheels nor hide a stump or water.
            Material type = block.getType();
            if (softVegetation(type)) continue;
            double surface = block.getBoundingBox().getMaxY();
            double rise = surface - vehicle.y;
            if (rise > 0 && !VehiclePhysics.canClimb(rise, climb, Tag.LOGS.isTagged(type))) return Double.NaN;
            return surface;
        }
        return vehicle.y - 3.5;
    }

    private static boolean softVegetation(Material type) {
        return switch (type) {
            case AZALEA, FLOWERING_AZALEA, MOSS_CARPET, PALE_MOSS_CARPET, BAMBOO -> true;
            default -> Tag.LEAVES.isTagged(type);
        };
    }

    private void crash(Vehicle vehicle, double speed, Player driver) {
        double impact = Math.abs(speed);
        vehicle.speed = impact > 0.08 ? -speed * 0.2 : 0;
        if (impact < 0.18) return;
        Location at = local(vehicle, 0, 0.8, Math.signum(speed) * 2.1);
        vehicle.world.playSound(at, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 1.4f, 0.6f);
        if (impact > 0.4) vehicle.world.playSound(at, Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
        vehicle.world.spawnParticle(Particle.CRIT, at, 12, 0.4, 0.3, 0.4, 0.1);
        vehicle.health = Math.max(0, vehicle.health - vehicle.model.impactDamage((impact - 0.15) * 70));
        plugin.noise().emit(at, 20, driver, PersonalNoise.Kind.IMPACT);
        if (impact > 0.45) {
            for (int seat = 0; seat < Vehicle.SEATS; seat++) {
                Player rider = rider(vehicle, seat);
                if (rider != null) rider.damage((impact - 0.4) * 18, DamageSource.builder(DamageType.FLY_INTO_WALL).build());
            }
        }
        if (vehicle.health <= 0) engineDestroyed(vehicle);
    }

    private void land(Vehicle vehicle) {
        double fall = vehicle.fall;
        vehicle.fall = 0;
        if (fall < 0.7) return;
        vehicle.world.playSound(local(vehicle, 0, 0, 0), Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 1.2f, 0.5f);
        vehicle.health = Math.max(0, vehicle.health - fall * 25);
        for (int seat = 0; seat < Vehicle.SEATS; seat++) {
            Player rider = rider(vehicle, seat);
            if (rider != null) rider.damage(fall * 8, DamageSource.builder(DamageType.FALL).build());
        }
        if (vehicle.health <= 0) engineDestroyed(vehicle);
    }

    /** Runs into what stands in front: infected and animals are hurt and thrown aside; protected survivors stop the car. */
    /** A dog in the way is moved to a free block beside the car, whoever drives and in either direction; its health is untouched. */
    private void nudgeDog(Vehicle vehicle, org.bukkit.entity.Wolf dog, double fx, double fz) {
        Location here = dog.getLocation();
        double side = Math.signum((here.getX() - vehicle.x) * -fz + (here.getZ() - vehicle.z) * fx);
        if (side == 0) side = 1;
        double reach = vehicle.model.halfWidth() + 1.5;
        for (double[] attempt : new double[][] {{side, reach}, {-side, reach}, {side, reach + 1.3}, {-side, reach + 1.3}, {side, reach + 2.6}, {-side, reach + 2.6}}) {
            double x = vehicle.x - fz * attempt[0] * attempt[1], z = vehicle.z + fx * attempt[0] * attempt[1];
            Location spot = landing(vehicle.world, x, here.getY(), z);
            if (spot == null) continue;
            spot.setYaw(here.getYaw());
            dog.teleport(spot);
            dog.setVelocity(new Vector(0, 0, 0));
            return;
        }
    }

    private static Location landing(World world, double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return null;
        for (int dy : new int[] {0, 1, -1}) {
            int by = (int) Math.floor(y) + dy;
            Block feet = world.getBlockAt(bx, by, bz);
            if (feet.isPassable() && !feet.isLiquid() && world.getBlockAt(bx, by + 1, bz).isPassable()
                    && world.getBlockAt(bx, by - 1, bz).getType().isSolid()) return new Location(world, bx + 0.5, by, bz + 0.5);
        }
        return null;
    }

    private void hit(Vehicle vehicle, Player driver, double fx, double fz) {
        double sign = Math.signum(vehicle.speed), ahead = vehicle.model.halfLength() + 0.4, reach = vehicle.model.halfWidth() + 0.45;
        // Only what stands in the path: a friend beside the doors must not pin the car in place.
        Location front = new Location(vehicle.world, vehicle.x + fx * ahead * sign, vehicle.y + 0.8, vehicle.z + fz * ahead * sign);
        long now = System.currentTimeMillis();
        for (Entity entity : vehicle.world.getNearbyEntities(front, reach, 0.9, reach)) {
            if (!(entity instanceof LivingEntity living) || living.isDead() || entity instanceof ArmorStand
                    || riderToCar.containsKey(entity.getUniqueId()) || clingers.attached(entity.getUniqueId())) continue;
            if (entity instanceof org.bukkit.entity.Wolf dog && plugin.dogs().isDog(dog)) {
                Long pushed = vehicle.hits.get(dog.getUniqueId());
                if (pushed == null || now - pushed > 400) {
                    vehicle.hits.put(dog.getUniqueId(), now);
                    nudgeDog(vehicle, dog, fx, fz);
                }
                continue;
            }
            if (living instanceof Player target && (target.getGameMode() == GameMode.SPECTATOR || target.getGameMode() == GameMode.CREATIVE)) continue;
            double impact = Math.abs(vehicle.speed);
            if (living instanceof Player target && (driver == null || !plugin.teams().canHarm(driver, target))) {
                vehicle.speed = 0;
                continue;
            }
            if (impact < 0.15) {
                living.setVelocity(new Vector(fx * sign, 0.1, fz * sign).multiply(0.3));
                vehicle.speed *= 0.3;
                continue;
            }
            Long last = vehicle.hits.get(entity.getUniqueId());
            if (last != null && now - last < 600) continue;
            vehicle.hits.put(entity.getUniqueId(), now);
            double damage = plugin.settings().play().vehicles().impactDamage() * impact;
            DamageSource source = driver == null ? DamageSource.builder(DamageType.GENERIC).build()
                    : DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(driver).withDirectEntity(driver).build();
            living.damage(damage, source);
            living.setVelocity(new Vector(fx * sign, 0, fz * sign).multiply(0.6 + impact * 1.5).setY(0.35 + impact * 0.3));
            AttributeInstance health = living.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            vehicle.health = Math.max(0, vehicle.health - 1 - (health == null ? 20 : health.getValue()) / 20);
            vehicle.speed *= 0.8;
            vehicle.world.playSound(living.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.7f);
            if (driver != null) plugin.protection().endByAction(driver);
            if (vehicle.health <= 0) engineDestroyed(vehicle);
        }
    }

    private void effects(Vehicle vehicle, Player driver, boolean horn, ApocalypseConfig.Vehicles rules, boolean pulling, boolean gainingSpeed) {
        Location hood = local(vehicle, 0, 1.0, 1.4);
        if (vehicle.engineOn && (vehicle.ticks >= vehicle.nextEngineSound || vehicle.ticks >= vehicle.nextVanillaSound)) {
            double limit = rules.maxSpeedRoad() * vehicle.model.speedFactor();
            var fallback = vehicle.ticks >= vehicle.nextVanillaSound ? VehicleAudio.engine(vehicle.speed, limit, pulling) : null;
            // The old pack and vanilla always share a cadence. A recorded engine cruises at the
            // speed cap even with the accelerator held, including on dirt and under extra load.
            VehicleAudio.Clip clip = fallback;
            if (plugin.horrorModels().hasRecordedEngines()) {
                clip = vehicle.ticks >= vehicle.nextEngineSound
                        ? VehicleAudio.recordedEngine(vehicle.speed, limit, pulling && gainingSpeed) : null;
            }
            VehicleAudio.road(plugin, vehicle, hood, clip, fallback);
            if (clip != null) vehicle.nextEngineSound = vehicle.ticks + clip.ticks();
            if (fallback != null) vehicle.nextVanillaSound = vehicle.ticks + fallback.ticks();
        }
        if (vehicle.model.afloat() && vehicle.speed > .12 && vehicle.ticks % 3 == 0)
            vehicle.world.spawnParticle(Particle.SPLASH, local(vehicle,0,0,-2.2), 8, .45,.04,.32,.06);
        if (vehicle.engineOn && vehicle.ticks % 20 == 0) {
            vehicle.audibleRadius = vehicle.peakNoise;
            vehicle.peakNoise = 0;
            plugin.noise().vehicle(hood, vehicle.audibleRadius, driver);
            if (vehicle.health < 40) vehicle.world.playSound(hood, Sound.BLOCK_CHAIN_HIT, .9f, .55f);
        }
        if (horn && driver != null && vehicle.ticks - vehicle.lastHorn > 20 && vehicle.model.drivable() && vehicle.health > 0) {
            vehicle.lastHorn = vehicle.ticks;
            VehicleAudio.road(plugin, vehicle, hood, VehicleAudio.HORN);
            plugin.noise().horn(hood, rules.hornNoise(), driver);
        }
        if (vehicle.model.drivable() && vehicle.health < 30 && vehicle.ticks % 10 == 0)
            vehicle.world.spawnParticle(vehicle.health <= 0 ? Particle.CAMPFIRE_COSY_SMOKE : Particle.LARGE_SMOKE, hood, 2, 0.2, 0.1, 0.2, 0.01);
    }

    private static Component meter(String label, double percent, String value) {
        int lit = percent <= 0 ? 0 : Math.clamp((int) Math.round(percent / 20), 1, 5);
        NamedTextColor color = percent < 20 ? NamedTextColor.RED : percent < 50 ? NamedTextColor.GOLD : NamedTextColor.GREEN;
        return Component.text("  " + label + " ", NamedTextColor.GRAY)
                .append(Component.text("▮".repeat(lit), color))
                .append(Component.text("▮".repeat(5 - lit), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + value, color));
    }

    private void gauge(Player driver, Vehicle vehicle) {
        int count = clingers.count(vehicle);
        String warn = vehicle.health <= 0 ? " · Panne" : vehicle.fuel <= 0 ? " · À sec"
                : count == 1 ? " · 1 accroché · Saut" : count == 2 ? " · 2 accrochés · Saut"
                : !vehicle.engineOn ? " · Moteur coupé · 0 m" : vehicle.parking ? " · Arrêt en cours"
                : " · Bruit " + Math.round(vehicle.audibleRadius) + " m · Saut pour couper";
        String litres = vehicle.fuel > 0 && vehicle.fuel < 1 ? "<1" : Long.toString(Math.round(vehicle.fuel));
        driver.sendActionBar(Component.text(VehiclePhysics.kmh(vehicle.speed) + " km/h", NamedTextColor.WHITE)
                .append(meter("Ess.", 100 * vehicle.fuel / capacity(vehicle), litres + " L"))
                .append(meter("État", vehicle.health, vehicle.enginePercent() + "%"))
                .append(Component.text(warn, vehicle.engineOn || vehicle.fuel <= 0 || vehicle.health <= 0
                        ? NamedTextColor.RED : NamedTextColor.GRAY)));
    }

    private void startEngine(Vehicle vehicle) {
        vehicle.engineOn = true;
        Location hood = local(vehicle, 0, 0.8, 1.4);
        var start = plugin.horrorModels().hasRecordedEngines() ? VehicleAudio.RECORDED_START : VehicleAudio.START;
        VehicleAudio.road(plugin, vehicle, hood, start, VehicleAudio.START);
        vehicle.nextEngineSound = vehicle.ticks + start.ticks();
        vehicle.nextVanillaSound = vehicle.ticks + VehicleAudio.START.ticks();
        vehicle.audibleRadius = VehiclePhysics.engineNoise(plugin.settings().play().vehicles().engineNoise(), vehicle.health,
                vehicle.speed, vehicle.speed);
        plugin.noise().vehicle(hood, vehicle.audibleRadius, rider(vehicle, 0));
        lights(vehicle);
    }

    private void stopEngine(Vehicle vehicle) {
        if (vehicle.engineOn) VehicleAudio.road(plugin, vehicle, local(vehicle, 0, .8, 1.4), VehicleAudio.STOP);
        vehicle.parking = false;
        vehicle.engineOn = false;
        vehicle.nextEngineSound = 0;
        vehicle.nextVanillaSound = 0;
        vehicle.peakNoise = vehicle.audibleRadius = 0;
        clingers.release(vehicle);
        lights(vehicle);
        save(vehicle);
    }

    /** One sample for all lamps at their shared entity origin, never fetch a neighbouring chunk. */
    private static Display.Brightness lampAmbient(Vehicle vehicle) {
        if (!vehicle.engineOn || !vehicle.model.drivable()) return null;
        int x = (int) Math.floor(vehicle.x), y = (int) Math.floor(vehicle.y), z = (int) Math.floor(vehicle.z);
        if (y < vehicle.world.getMinHeight() || y >= vehicle.world.getMaxHeight()
                || !vehicle.world.isChunkLoaded(x >> 4, z >> 4)) return null;
        Block at = vehicle.world.getBlockAt(x, y, z);
        return new Display.Brightness(at.getLightFromBlocks(), at.getLightFromSky());
    }

    private void lights(Vehicle vehicle) {
        Display.Brightness ambient = lampAmbient(vehicle);
        for (UUID id : vehicle.parts) {
            if (!(Bukkit.getEntity(id) instanceof BlockDisplay part)) continue;
            String role = tag(part, NamespacedKeyKind.PART);
            if (VehicleModel.HEADLIGHT.equals(role) || VehicleModel.TAILLIGHT.equals(role))
                vehicle.model.applyLighting(part, role, ambient);
        }
    }

    private void engineDestroyed(Vehicle vehicle) {
        if (vehicle.engineOn) stopEngine(vehicle);
        vehicle.world.playSound(local(vehicle, 0, 1, 1.4), Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.6f);
        Player driver = rider(vehicle, 0);
        if (driver != null) Text.warn(driver, "Le véhicule est immobilisé. À l’arrêt, utilise un kit de réparation ou de la ferraille.");
        save(vehicle);
    }

    // ------------------------------------------------------------------ explosions

    /** A blast damages nearby cars; a car with fuel left that gets destroyed burns out a few seconds later. */
    public void blast(Location center, double radius, double power, Player source) {
        for (Vehicle vehicle : List.copyOf(vehicles.values())) {
            if (!vehicle.world.equals(center.getWorld()) || !vehicle.model.drivable()) continue;
            double distance = local(vehicle, 0, 0.8, 0).distance(center);
            double reach = radius + 2;
            if (distance > reach) continue;
            boolean alive = vehicle.health > 0;
            vehicle.health = Math.max(0, vehicle.health - vehicle.model.impactDamage(power * 1.5 * (1 - distance / reach)));
            if (alive && vehicle.health <= 0) {
                engineDestroyed(vehicle);
                if (vehicle.fuel >= 3) burnOut(vehicle, source);
            }
            save(vehicle);
        }
    }

    private void burnOut(Vehicle vehicle, Player source) {
        vehicle.burning = true;
        holds.close(vehicle);
        int[] count = {0};
        BukkitTask[] fire = new BukkitTask[1];
        fire[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (vehicles.get(vehicle.id) != vehicle || !vehicle.model.drivable()) {
                fire[0].cancel();
                return;
            }
            Location hood = local(vehicle, 0, 1.0, 0.6);
            vehicle.world.spawnParticle(Particle.FLAME, hood, 12, 0.6, 0.3, 1.0, 0.02);
            vehicle.world.spawnParticle(Particle.LARGE_SMOKE, hood, 6, 0.5, 0.3, 0.8, 0.02);
            vehicle.world.playSound(hood, Sound.BLOCK_FIRE_AMBIENT, 1.5f, 0.8f);
            if (++count[0] < 8) return;
            fire[0].cancel();
            for (int seat = 0; seat < Vehicle.SEATS; seat++) {
                Player rider = rider(vehicle, seat);
                if (rider != null) rider.leaveVehicle();
            }
            plugin.throwables().explode(hood, 4, 18, source);
            toWreck(vehicle);
        }, 0L, 10L);
    }

    private void toWreck(Vehicle vehicle) {
        clingers.release(vehicle);
        byte[] cargo = holds.takeSnapshot(vehicle);
        vehicle.burning = false;
        for (UUID id : vehicle.parts) {
            Entity part = Bukkit.getEntity(id);
            if (part != null) part.remove();
        }
        vehicle.parts.clear();
        vehicle.body = null;
        vehicle.model = vehicle.model.afloat() ? VehicleModel.HULK : VehicleModel.WRECK;
        vehicle.engineOn = false;
        vehicle.fall = 0;
        vehicle.fuel = 0;
        vehicle.health = 0;
        vehicle.speed = 0;
        spawnParts(vehicle);
        holds.restore(vehicle, cargo);
        if (!vehicle.occupied()) park(vehicle);
        save(vehicle);
    }
}
