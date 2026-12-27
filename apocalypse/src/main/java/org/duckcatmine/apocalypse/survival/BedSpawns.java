package org.duckcatmine.apocalypse.survival;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.ResidentialBeds;
import org.duckcatmine.apocalypse.scenario.city.ResidentialBeds.Foot;

/** A life starts on an intact bed. Picking a room never changes the player's saved bed by itself. */
public final class BedSpawns implements Listener {
    private static final int ATTEMPTS = 12;
    private static final int SEPARATION = 40;
    private static final double BED_HEIGHT = 9.0 / 16;
    private record Hold(Foot bed, int tick) {}
    private record Border(int x, int z, int radius) {}

    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final Map<UUID, Optional<Foot>> beds = new HashMap<>();
    private final Map<UUID, Hold> held = new HashMap<>();
    private final Map<UUID, CompletableFuture<Location>> pending = new HashMap<>();
    // Paper can unload the first room while the remaining neighbour lookups are still in flight.
    // Count only tickets this service acquired and release them after the handoff or a short timeout.
    private final Map<UUID, List<Chunk>> arrivals = new HashMap<>();
    private final Map<Long, Integer> tickets = new HashMap<>();
    private int epoch;
    private UUID worldId;
    private Border border;
    private ResidentialBeds houses;

    public BedSpawns(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private void retain(UUID id, List<Chunk> rooms, Chunk chunk) {
        if (chunk == null || arrivals.get(id) != rooms || !chunk.isLoaded()) return;
        long key = chunk.getChunkKey();
        if (tickets.containsKey(key) || chunk.addPluginChunkTicket(plugin)) {
            tickets.merge(key, 1, Integer::sum);
            rooms.add(chunk);
        }
    }

    private void release(UUID id) {
        var rooms = arrivals.remove(id);
        if (rooms == null) return;
        for (var chunk : rooms) {
            long key = chunk.getChunkKey();
            if (tickets.merge(key, -1, Integer::sum) == 0) {
                tickets.remove(key);
                chunk.removePluginChunkTicket(plugin);
            }
        }
    }

    public void stop() {
        for (var future : List.copyOf(pending.values())) future.complete(null);
        for (UUID id : List.copyOf(arrivals.keySet())) release(id);
        held.clear();
    }

    @EventHandler
    public void quit(org.bukkit.event.player.PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        var request = pending.get(id);
        if (request != null) request.complete(null);
        release(id);
        held.remove(id);
        beds.remove(id);
    }

    private static String key(UUID id) { return "bed:" + id; }

    private boolean active(World world) {
        if (world == null || !plugin.isEnabled() || !plugin.scenario().isEnabled() || plugin.scenario().world() != world)
            return false;
        if (epoch != plugin.scenario().epoch() || !world.getUID().equals(worldId)) {
            stop();
            epoch = plugin.scenario().epoch();
            worldId = world.getUID();
            beds.clear();
            held.clear();
            houses = null;
        }
        return true;
    }

    private ResidentialBeds houses(World world) {
        var bounds = world.getWorldBorder();
        int half = Math.min(4096, (int) (bounds.getSize() / 2));
        int margin = Math.min(plugin.settings().play().spawn().borderMargin(), Math.max(0, half - 64));
        var center = bounds.getCenter();
        var area = new Border(center.getBlockX(), center.getBlockZ(), half - margin);
        if (houses == null || !area.equals(border)) {
            houses = new ResidentialBeds(CityLayout.of(world), area.x(), area.z(), area.radius());
            border = area;
        }
        return houses;
    }

    private Foot stored(UUID id) {
        try {
            return beds.computeIfAbsent(id, uuid -> {
                String value = plugin.database().call(c -> Store.meta(c, key(uuid)));
                try {
                    return Optional.ofNullable(Foot.decode(value));
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Coordonnées de lit illisibles pour " + uuid);
                    return Optional.empty();
                }
            }).orElse(null);
        } catch (PersistenceException ex) {
            // A transient read failure must not overwrite the cached or persisted address.
            plugin.getLogger().warning("Lecture du lit impossible pour " + id);
            return null;
        }
    }

    /** The GPS never requests a chunk. A destroyed bed disappears as soon as its chunk is loaded. */
    public Location marker(UUID id, World world) {
        if (!active(world)) return null;
        Foot foot = stored(id);
        if (foot == null || !inside(world, foot)) return null;
        Location point = location(world, foot);
        if (!point.isChunkLoaded()) return point;
        Block block = point.getBlock();
        if (block.getBlockData() instanceof Bed bed && bed.getPart() == Bed.Part.FOOT) {
            var pillow = point.clone().add(bed.getFacing().getDirection());
            if (!pillow.isChunkLoaded() || intact(block, bed, pillow.getBlock())) return point;
        }
        // Confirmed destruction, including the other half. An unloaded room alone never erases a bed.
        beds.put(id, Optional.empty());
        plugin.database().submit(c -> {
            Store.forgetBed(c, id, foot.encode());
            return null;
        });
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBed(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND || block == null
                || !(block.getBlockData() instanceof Bed bed)) return;
        Player player = event.getPlayer();
        if (!plugin.sessions().isSurvivor(player) || !plugin.scenario().isScenarioWorld(block.getWorld())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (player.isDead() || plugin.sessions().isJoining(player) || plugin.sessions().isTransitioning(player) || plugin.intro().playing(player)) return;
        Location foot = block.getLocation();
        if (bed.getPart() == Bed.Part.HEAD) foot.add(bed.getFacing().getOppositeFace().getDirection());
        if (commit(player.getUniqueId(), foot.add(.5, BED_HEIGHT, .5)))
            Text.good(player, "Lit mémorisé. La flèche de ton GPS te ramène ici.");
        else Text.warn(player, "Ce lit est indisponible. Choisis un lit à couvert, dégagé et accessible.");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSleep(PlayerBedEnterEvent event) {
        if (plugin.scenario().isScenarioWorld(event.getBed().getWorld())) event.setCancelled(true);
    }

    /** Separate from find so an interrupted transition cannot silently move the GPS or respawn point. */
    public boolean commit(UUID id, Location at) {
        if (!valid(id, at)) return false;
        Foot foot = coordinates(at);
        if (!Optional.of(foot).equals(beds.get(id))) {
            var encoded = foot.encode();
            try {
                plugin.database().call(c -> {
                    Store.putMeta(c, key(id), encoded);
                    return null;
                });
            } catch (PersistenceException ex) {
                plugin.getLogger().warning("Enregistrement du lit impossible pour " + id);
                return false;
            }
            beds.put(id, Optional.of(foot));
        }
        release(id);
        held.remove(id);
        return true;
    }

    public boolean valid(UUID id, Location at) {
        return at != null && active(at.getWorld()) && check(id, at.getWorld(), coordinates(at)) != null;
    }

    private static Foot coordinates(Location at) {
        return new Foot(at.getBlockX(), at.getBlockY(), at.getBlockZ());
    }

    private static Location location(World world, Foot foot) {
        return new Location(world, foot.x() + .5, foot.y() + BED_HEIGHT, foot.z() + .5);
    }

    private static boolean inside(World world, Foot foot) {
        return foot.y() > world.getMinHeight() && foot.y() < world.getMaxHeight() - 2
                && world.getWorldBorder().isInside(location(world, foot));
    }

    private boolean accessible(UUID id, Location at) {
        if (plugin.renovator().protectedArea(at.getWorld(), at.getBlockX(), at.getBlockZ())) return false;
        for (var claim : plugin.placed().claimsAt(at)) {
            if (claim.owner() == null || !id.equals(claim.owner()) && !plugin.teams().sameTeam(id, claim.owner())) return false;
        }
        return true;
    }

    private static boolean intact(Block foot, Bed bed, Block pillow) {
        return pillow.getType() == foot.getType() && pillow.getBlockData() instanceof Bed head
                && head.getPart() == Bed.Part.HEAD && head.getFacing() == bed.getFacing();
    }

    // Check the actual standing volume. High shelves, recessed lamps and wall decorations
    // can occupy the same two block cells without touching the waking player.
    private static boolean clearAbove(Block foot) {
        double x=foot.getX()+.5, y=foot.getY()+BED_HEIGHT, z=foot.getZ()+.5;
        var body=new org.bukkit.util.BoundingBox(x-.31,y,z-.31,x+.31,y+1.81,z+.31);
        for (int dy=1;dy<=2;dy++) {
            Block block=foot.getRelative(BlockFace.UP,dy);
            if (block.isLiquid() || block.getType()==org.bukkit.Material.FIRE
                    || block.getType()==org.bukkit.Material.SOUL_FIRE || block.getType()==org.bukkit.Material.COBWEB
                    || block.getCollisionShape().overlaps(body.clone().shift(-block.getX(),-block.getY(),-block.getZ()))) return false;
        }
        return true;
    }

    /** Both halves must still match. No cross-chunk block reads until both sides are loaded. */
    private Location check(UUID id, World world, Foot foot) {
        if (foot == null || !inside(world, foot) || !world.isChunkLoaded(foot.x() >> 4, foot.z() >> 4)) return null;
        Location at = location(world, foot);
        Block block = at.getBlock();
        if (!(block.getBlockData() instanceof Bed bed) || bed.getPart() != Bed.Part.FOOT || bed.isOccupied()) return null;
        Location pillow = at.clone().add(bed.getFacing().getDirection());
        if (!pillow.isChunkLoaded() || !world.getWorldBorder().isInside(pillow)
                || !intact(block, bed, pillow.getBlock()) || ((Bed) pillow.getBlock().getBlockData()).isOccupied()) return null;
        if (!clearAbove(block) || !block.getRelative(BlockFace.DOWN).isSolid()
                || !(IndoorSpawns.sheltered(at) || IndoorSpawns.sheltered(pillow))
                || !accessible(id, at) || !accessible(id, pillow)) return null;
        for (var entity : world.getNearbyEntities(at.clone().add(0, .9, 0), .31, .9, .31))
            if (entity instanceof LivingEntity living && living.isCollidable() && !entity.isDead() && !id.equals(entity.getUniqueId())) return null;
        return at.setDirection(bed.getFacing().getOppositeFace().getDirection());
    }

    /** Main-thread callbacks only. Each new lookup supersedes the previous lookup for the same player. */
    public CompletableFuture<Location> find(UUID id, World world, boolean useSaved) {
        return find(id, world, useSaved, false);
    }

    public CompletableFuture<Location> find(UUID id, World world, boolean useSaved, boolean firstArrival) {
        if (!active(world) || !plugin.database().healthy()) return CompletableFuture.completedFuture(null);
        var result = new CompletableFuture<Location>();
        var previous = pending.put(id, result);
        if (previous != null) previous.complete(null);
        result.whenComplete((at, error) -> {
            pending.remove(id, result);
            if (at == null) release(id);
            else {
                var rooms = arrivals.get(id);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (arrivals.get(id) == rooms) release(id);
                }, 100L);
            }
        });
        held.remove(id);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (pending.get(id) == result) result.complete(null);
        }, 400L);
        try {
            attempt(id, world, epoch, useSaved ? stored(id) : null, 0, firstArrival, result);
        } catch (RuntimeException error) {
            result.completeExceptionally(error);
        }
        return result;
    }

    private void attempt(UUID id, World world, int generation, Foot saved, int tries, boolean firstArrival, CompletableFuture<Location> result) {
        if (result.isDone()) return;
        release(id);
        if (!active(world) || epoch != generation || tries >= ATTEMPTS || !plugin.database().healthy()) {
            result.complete(null);
            return;
        }
        if (saved == null && !(world.getGenerator() instanceof GroundZeroGenerator)) {
            result.complete(nearbyBed(id, world));
            return;
        }
        Foot candidate = saved != null ? saved : draw(id, world, firstArrival && tries < ATTEMPTS/2);
        if (candidate == null || !inside(world, candidate)) {
            if (saved == null) result.complete(null);
            else attempt(id, world, generation, null, tries, firstArrival, result);
            return;
        }
        // Nearby claim beacons live in chunk PDC. Load existing neighbours but only generate the selected bedroom.
        var rooms = new ArrayList<Chunk>();
        arrivals.put(id, rooms);
        var chunks = new ArrayList<CompletableFuture<?>>();
        int x = candidate.x(), z = candidate.z(), margin = PlacedBlocks.CLAIM_RADIUS + 1;
        for (int i = (x - margin) >> 4; i <= (x + margin) >> 4; i++)
            for (int j = (z - margin) >> 4; j <= (z + margin) >> 4; j++) {
                boolean bedroom = saved == null && i >= ((x - 1) >> 4) && i <= ((x + 1) >> 4)
                        && j >= ((z - 1) >> 4) && j <= ((z + 1) >> 4);
                chunks.add(world.getChunkAtAsync(i, j, bedroom).thenAccept(chunk -> retain(id, rooms, chunk)));
            }
        // The bedroom ticket alone cannot guarantee a loaded road on first entry.
        if (firstArrival && saved == null) {
            var city = CityLayout.of(world);
            var road = org.duckcatmine.apocalypse.intro.IntroService.approach(city,x,z);
            if (road != null) chunks.add(world.getChunkAtAsync(road.x()>>4, road.z()>>4, true)
                    .thenAccept(chunk -> retain(id, rooms, chunk)));
        }
        CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new)).whenComplete((unused, failure) -> {
            if (result.isDone()) return;
            if (failure != null || !active(world) || epoch != generation) {
                result.complete(null);
                return;
            }
            Location at = choose(id, world, candidate, saved == null);
            if (at != null) result.complete(at);
            else attempt(id, world, generation, null, tries + 1, firstArrival, result);
        }).exceptionally(error -> {
            result.completeExceptionally(error);
            return null;
        });
    }

    private Foot draw(UUID id, World world, boolean firstArrival) {
        var pool = houses(world);
        double chance = plugin.settings().play().spawn().cityChance();
        for (int i = 0; i < 8; i++) {
            Foot foot = pool.draw(random, chance, firstArrival);
            if (foot != null && !crowded(id, world, foot)) return foot;
        }
        return null;
    }

    private boolean crowded(UUID id, World world, Foot foot) {
        for (var player : world.getPlayers()) {
            if (!player.getUniqueId().equals(id) && !player.isDead() && foot.near(coordinates(player.getLocation()), SEPARATION)) return true;
        }
        held.values().removeIf(hold -> Bukkit.getCurrentTick() - hold.tick() > 1200);
        for (var entry : held.entrySet())
            if (!entry.getKey().equals(id) && foot.near(entry.getValue().bed(), SEPARATION)) return true;
        return false;
    }

    private Location choose(UUID id, World world, Foot foot, boolean fresh) {
        if (fresh && crowded(id, world, foot)) return null;
        Location at = check(id, world, foot);
        if (at != null) held.put(id, new Hold(foot, Bukkit.getCurrentTick()));
        return at;
    }

    /** The respawn event may beat a chunk request. Check the saved bed, then only nearby, already loaded rooms. */
    public Location emergency(UUID id, World world) {
        if (!active(world)) return null;
        Location at = choose(id, world, stored(id), false);
        if (at != null) return at;
        return nearbyBed(id, world);
    }

    private Location nearbyBed(UUID id, World world) {
        Player player = Bukkit.getPlayer(id);
        Location center = player != null && player.getWorld() == world ? player.getLocation() : world.getWorldBorder().getCenter();
        int cx = center.getBlockX() >> 4, cz = center.getBlockZ() >> 4;
        for (int r = 0; r <= 4; r++)
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r || !world.isChunkLoaded(cx + dx, cz + dz)) continue;
                var chunk = world.getChunkAt(cx + dx, cz + dz);
                for (var state : chunk.getTileEntities(b -> Tag.BEDS.isTagged(b.getType()), false)) {
                    var foot = coordinates(state.getLocation());
                    if (world.getGenerator() instanceof GroundZeroGenerator
                            && !ResidentialBeds.homeAt(CityLayout.of(world), foot)) continue;
                    Location at = choose(id, world, foot, true);
                    if (at != null) return at;
                }
            }
        return null;
    }

    /** Disposable Paper fixture only. Inspect native, generated beds and invalidate one temporarily without changing it. */
    public String trial(World world) {
        if (!active(world)) throw new IllegalStateException("Scénario indisponible");
        UUID id = UUID.randomUUID();
        Foot committed = null;
        try {
            var rng = new Random(42);
            for (double chance : new double[]{1, 0}) {
                Location at = null;
                for (int i = 0; i < ATTEMPTS && at == null; i++) {
                    Foot foot = houses(world).draw(rng, chance);
                    if (foot == null) continue;
                    Block block = world.getBlockAt(foot.x(), foot.y(), foot.z());
                    if (block.getBlockData() instanceof Bed bed) block.getRelative(bed.getFacing()).getType();
                    at = choose(id, world, foot, true);
                }
                if (at == null || !valid(id, at) || crowded(id, world, coordinates(at))
                        || !crowded(UUID.randomUUID(), world, coordinates(at))) throw new IllegalStateException("Lit de maison absent ou partagé");
                if (!commit(id, at)) throw new IllegalStateException("Enregistrement du lit refusé");
                committed = coordinates(at);
                beds.remove(id);
                Location marker = marker(id, world);
                Location next = emergency(id, world);
                if (marker == null || next == null || marker.distanceSquared(at) != 0 || next.distanceSquared(at) != 0)
                    throw new IllegalStateException("Lit mémorisé introuvable");
                Block above = at.getBlock().getRelative(BlockFace.UP);
                var previous = above.getBlockData();
                try {
                    var high = above.getRelative(BlockFace.UP);
                    var savedHigh = high.getBlockData();
                    try {
                        var slab = (org.bukkit.block.data.type.Slab) org.bukkit.Material.OAK_SLAB.createBlockData();
                        slab.setType(org.bukkit.block.data.type.Slab.Type.TOP);
                        high.setBlockData(slab,false);
                        if (!valid(id,at)) throw new IllegalStateException("Étagère haute considérée comme obstacle");
                    } finally { high.setBlockData(savedHigh,false); }
                    above.setType(org.bukkit.Material.STONE, false);
                    if (valid(id, at)) throw new IllegalStateException("Lit obstrué accepté");
                } finally {
                    above.setBlockData(previous, false);
                }
            }
            return "lits à couvert, pied et tête présents, espace libre, reprise SQLite, GPS, séparation et obstacle vérifiés";
        } finally {
            beds.remove(id);
            held.remove(id);
            if (committed != null) {
                String encoded = committed.encode();
                plugin.database().call(c -> {
                    Store.forgetBed(c, id, encoded);
                    return null;
                });
            }
        }
    }
}
