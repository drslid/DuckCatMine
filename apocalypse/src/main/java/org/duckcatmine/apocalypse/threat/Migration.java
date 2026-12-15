package org.duckcatmine.apocalypse.threat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.mobs.ApproachChunks;
import org.duckcatmine.apocalypse.mobs.SpawnDistance;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Streets.Axis;
import org.duckcatmine.apocalypse.survival.HandLight;

/**
 * An avenue picked once, never a path to the live position of a survivor. Empty stretches are simulated by
 * distance. Near players, one shared 3x3 lease carries real walkers. Kills and breakaways reduce the column
 * permanently for this crossing. Only members still marching are retired at the far end.
 */
public final class Migration {
    public static final int SIZE = 32;
    public static final int LIMIT_SECONDS = 600;
    private static final int[] LANES = {-2, -1, 1, 2};
    private static final int STREET_Y = GroundZeroGenerator.SURFACE + 1;
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Integer> ranks = new LinkedHashMap<>();
    private Axis axis;
    private World world;
    private int epoch, centre, remaining, ticks;
    private long deadline;
    private ApproachChunks.Lease lease;
    private int leaseX, leaseZ;
    private boolean loading;

    public Migration(DuckCatApocalypse plugin) { this.plugin = plugin; }

    public boolean active() { return axis != null; }
    public boolean marching(Entity entity) { return entity != null && ranks.containsKey(entity.getUniqueId()); }
    public String route() { return active() ? axis.label() : ""; }
    public int count() { return remaining; }
    int reservedWalkers() { return remaining - ranks.size(); }
    public int progress() { return active() ? Math.clamp(centre * 100 / Axis.LENGTH, 0, 100) : 0; }
    public long secondsLeft() { return active() ? Math.max(0, Math.ceilDiv(deadline - plugin.clock().now(), 1000)) : 0; }

    /** Prefer the nearest avenue and the upstream edge, leaving enough room for the eight ranks. */
    static long score(Axis path, int x, int z, int clearance) {
        int into = path.travelled(x, z);
        if (into < clearance + 24 || into > Axis.LENGTH || path.lateral(x, z) > 80) return Long.MAX_VALUE;
        return (long) path.lateral(x, z) * (Axis.LENGTH + 1) + into;
    }

    private int clearance() { return Math.max(SpawnDistance.MINIMUM, plugin.settings().spawning().minDistance()); }

    private boolean room(int amount) {
        var walker = plugin.settings().archetype(ApocalypseConfig.WALKER);
        return walker != null && walker.ability("spawn-weight", 1) > 0 && walker.minThreat() <= plugin.threat().level()
                && plugin.director().roomForColumn(amount);
    }

    public boolean eligible(World city, List<Player> survivors) {
        return routeFor(city, survivors) != null;
    }

    /** Keep fresh axis identities so a delayed lease cannot join a later march on the same road. */
    static List<Axis> avenues(CityLayout layout) {
        return Axis.avenues().stream().filter(path -> layout.throughAvenue(path.alongX(), path.line())).toList();
    }

    private Axis routeFor(World city, List<Player> survivors) {
        if (active() || city == null || !(city.getGenerator() instanceof GroundZeroGenerator)
                || !plugin.scenario().isScenarioWorld(city) || !plugin.scenario().isEnabled()
                || !plugin.settings().spawning().enabled() || !room(SIZE)) return null;
        List<Axis> avenues = avenues(CityLayout.of(city));
        Axis chosen = null;
        long best = Long.MAX_VALUE;
        for (Player player : survivors) {
            if (!plugin.threat().exposed(player)) continue;
            Location at = player.getLocation();
            for (Axis path : avenues) {
                long score = score(path, at.getBlockX(), at.getBlockZ(), clearance());
                if (score >= best || !city.getWorldBorder().isInside(point(city, path, 0, 0))
                        || !city.getWorldBorder().isInside(point(city, path, Axis.LENGTH, 0))) continue;
                best = score;
                chosen = path;
            }
        }
        return chosen;
    }

    public boolean start(World city, List<Player> survivors) {
        Axis chosen = routeFor(city, survivors);
        if (chosen == null) return false;
        axis = chosen;
        world = city;
        epoch = plugin.scenario().epoch();
        deadline = plugin.clock().now() + LIMIT_SECONDS * 1000L;
        remaining = SIZE;
        centre = 7;
        ticks = 0;
        return true;
    }

    private static Location point(World world, Axis path, int distance, int lane) {
        return new Location(world, path.x(distance, lane) + .5, STREET_Y, path.z(distance, lane) + .5);
    }

    private boolean valid() {
        return active() && plugin.scenario().isEnabled() && plugin.scenario().isScenarioWorld(world)
                && epoch == plugin.scenario().epoch() && plugin.settings().spawning().enabled()
                && plugin.clock().now() < deadline;
    }

    /** Once per second. An unavailable chunk budget delays the crossing rather than forcing more chunks. */
    public void tick(List<Player> survivors) {
        if (!active()) return;
        if (!valid() || remaining == 0 || (centre >= Axis.LENGTH && ranks.isEmpty())) { stop(); return; }
        if (ranks.isEmpty() && !room(remaining)) {
            plugin.events().add("atmosphere", "Migration interrompue · Le plafond ou les règles des Errants ne permettent plus de former la colonne.");
            stop();
            return;
        }
        Location middle = point(world, axis, centre, 0);
        boolean near = false;
        int range = ranks.isEmpty() ? Math.max(190, clearance() + 28) : 240;
        for (Player player : survivors) {
            if (!plugin.threat().exposed(player)) continue;
            Location at = player.getLocation();
            if (!SpawnDistance.outside(middle.getX(), middle.getZ(), at.getX(), at.getZ(), range)) near = true;
            if (ticks % 4 == 0) rumble(player, middle);
        }
        ticks++;
        if (!near) {
            if (!ranks.isEmpty()) {
                ranks.keySet().removeIf(id -> walker(id) == null);
                remaining = ranks.size();
                retire();
            }
            release();
            centre += 4;
            return;
        }
        // Existing approaches can still be on their way when the warning ends. Never pin chunks while waiting.
        if (ranks.isEmpty() && !plugin.director().columnLeaseAvailable()) {
            release();
            return;
        }
        int cx = middle.getBlockX() >> 4, cz = middle.getBlockZ() >> 4;
        if (lease == null || cx != leaseX || cz != leaseZ) acquire(cx, cz);
        if (lease == null) return;
        if (ranks.isEmpty()) {
            form(world.getPlayers().stream().map(Player::getLocation).toList());
            return;
        }
        march(survivors);
    }

    private void rumble(Player player, Location at) {
        Location here = player.getLocation();
        double distance = here.distance(at);
        if (distance > 320) return;
        // A short directional source remains audible even beyond the vanilla sound attenuation distance.
        Location from = distance < 12 ? at : here.clone().add(at.toVector().subtract(here.toVector()).multiply(12 / distance));
        float volume = (float) (1.1 + (320 - distance) / 160);
        player.playSound(from, Sound.ENTITY_RAVAGER_STEP, SoundCategory.HOSTILE, volume, .5f);
        if (distance < 96) player.playSound(from, Sound.ENTITY_ZOMBIE_AMBIENT, SoundCategory.HOSTILE, volume, .6f);
    }

    private void acquire(int x, int z) {
        if (loading) return;
        var path = axis;
        loading = plugin.director().approachLeases().acquire(world, x, z, next -> {
            if (axis != path || !loading || !valid() || (ranks.isEmpty() && !plugin.director().columnLeaseAvailable())) {
                if (axis == path) loading = false;
                if (next != null) next.close();
                return;
            }
            loading = false;
            if (next == null) return;
            release();
            lease = next;
            leaseX = x;
            leaseZ = z;
        });
    }

    private void release() {
        loading = false; // Any outstanding callback must discard its lease, even if the same avenue is still active.
        if (lease != null) lease.close();
        lease = null;
    }

    static int rankOffset(int slot) { return 7 - 2 * (slot / 4); }
    static int lane(int slot) { return LANES[slot % LANES.length]; }

    /** Probe the actual road surface after the async handoff. No partial column or spawning near late arrivals. */
    private void form(List<Location> viewers) {
        var spots = new ArrayList<Location>(remaining);
        if (viewers.isEmpty()) return;
        for (int row = 0; row < 8; row++) {
            for (int side : new int[]{-2, -1, 1, 2, 0, 3, -3}) {
                int s = centre + rankOffset(row * 4);
                int x = axis.x(s, side), z = axis.z(s, side);
                if (!lease.contains(x >> 4, z >> 4)) return;
                Location spot = plugin.director().outdoorSpot(world, x, z);
                if (spot != null && viewers.stream().allMatch(p -> SpawnDistance.outside(spot.getX(), spot.getZ(), p.getX(), p.getZ(), clearance())))
                    spots.add(spot);
                if (spots.size() == remaining || spots.size() == (row + 1) * 4) break;
            }
            if (spots.size() == remaining) break;
        }
        if (spots.size() < remaining) {
            // Advance only through unobserved, blocked sections. A late arrival holds the column back.
            int x = axis.x(centre, 0), z = axis.z(centre, 0);
            if (viewers.stream().allMatch(p -> SpawnDistance.outside(x, z, p.getX(), p.getZ(), clearance() + 16))) centre += 4;
            return;
        }
        if (!spawn(spots)) {
            plugin.events().add("atmosphere", "Migration interrompue · Apparition refusée, colonne retirée.");
            stop();
        }
    }

    private boolean spawn(List<Location> spots) {
        for (Location spot : spots) {
            Mob mob = plugin.mobs().spawnWalker(spot);
            if (mob == null) return false;
            ranks.put(mob.getUniqueId(), ranks.size());
            if (!mob.isValid()) return false;
        }
        return true;
    }

    private Mob walker(UUID id) {
        return plugin.getServer().getEntity(id) instanceof Mob mob && mob.isValid() && !mob.isDead()
                && world.equals(mob.getWorld()) && plugin.mobs().tracks(mob) ? mob : null;
    }

    private void march(List<Player> survivors) {
        var offsets = new ArrayList<Integer>();
        for (var entry : List.copyOf(ranks.entrySet())) {
            Mob mob = walker(entry.getKey());
            int slot = entry.getValue();
            if (mob == null) { leave(entry.getKey()); continue; }
            Location here = mob.getLocation();
            int s = axis.travelled(here.getBlockX(), here.getBlockZ());
            if (s >= Axis.LENGTH - 1) {
                leave(entry.getKey());
                plugin.mobs().forget(entry.getKey());
                mob.remove();
                continue;
            }
            if (lit(mob, survivors)) continue;
            offsets.add(s - rankOffset(slot));
            advance(mob, s, slot);
        }
        if (offsets.isEmpty()) { stop(); return; }
        offsets.sort(Comparator.naturalOrder());
        centre = Math.clamp(offsets.get(offsets.size() / 2), centre, Axis.LENGTH);
    }

    /** Native collision-aware paths only, short enough for the moving window and with room to bypass wrecks. */
    private void advance(Mob mob, int travelled, int slot) {
        var navigator = mob.getPathfinder();
        int expected = centre + rankOffset(slot);
        if (travelled > expected + 5) { navigator.stopPathfinding(); return; }
        int goal = Math.min(Axis.LENGTH, Math.min(expected + 10, travelled + 14));
        while (goal > travelled && !lease.contains(axis.x(goal, 0) >> 4, axis.z(goal, 0) >> 4)) goal--;
        if (goal <= travelled) return;
        var current = navigator.getCurrentPath();
        if (current != null && current.getFinalPoint() != null) {
            Location end = current.getFinalPoint();
            if (axis.travelled(end.getBlockX(), end.getBlockZ()) > travelled + 4
                    && axis.lateral(end.getBlockX(), end.getBlockZ()) <= 3) return;
        }
        Location next = point(world, axis, goal, lane(slot));
        if (!world.isChunkLoaded(next.getBlockX() >> 4, next.getBlockZ() >> 4)) return;
        var path = navigator.findPath(next);
        if (path == null || path.getPoints().stream().anyMatch(at -> !lease.contains(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                || axis.lateral(at.getBlockX(), at.getBlockZ()) > 5)) return;
        navigator.moveTo(path, travelled < expected - 2 ? 1.4 : 1.1);
    }

    private boolean lit(Mob mob, List<Player> players) {
        for (Player player : players) {
            if (!plugin.threat().exposed(player)) continue;
            int light = HandLight.level(player);
            if (light == 0 || !within(mob.getLocation(), player.getLocation(), light * 32.0 / 14) || !plugin.mobs().canSee(mob, player)) continue;
            leave(mob.getUniqueId());
            mob.getPathfinder().stopPathfinding();
            mob.setTarget(player);
            plugin.mobs().send(mob, player.getLocation(), 15_000);
            return true;
        }
        return false;
    }

    static boolean within(Location here, Location point, double radius) {
        if (!Double.isFinite(radius) || radius <= 0 || here.getWorld() != point.getWorld()) return false;
        double x = here.getX() - point.getX(), y = here.getY() - point.getY(), z = here.getZ() - point.getZ();
        return x * x + y * y + z * z <= radius * radius;
    }

    /** Called only for an audible player signal. Investigating a fixed sound cannot authorize a siege. */
    public void hear(Location at, double radius) {
        if (!active() || ranks.isEmpty() || !world.equals(at.getWorld())) return;
        for (UUID id : List.copyOf(ranks.keySet())) {
            Mob mob = walker(id);
            if (mob == null || !within(mob.getLocation(), at, radius)) continue;
            leave(id);
            mob.getPathfinder().stopPathfinding();
            plugin.mobs().send(mob, at, 15_000);
        }
    }

    private void leave(UUID id) {
        if (ranks.remove(id) != null) remaining--;
    }

    private void retire() {
        for (UUID id : ranks.keySet()) {
            Mob mob = walker(id);
            if (mob != null) mob.remove();
            plugin.mobs().forget(id);
        }
        ranks.clear();
    }

    public void stop() {
        axis = null;
        loading = false;
        retire();
        release();
        world = null;
        remaining = 0;
    }

    /** Offline fixture 200 blocks above the street. Exercise a real column and isolate one audible signal. */
    public String test(Location base) {
        if (active() || !base.getWorld().getPlayers().isEmpty()) throw new IllegalStateException("Test réservé à la ville vide");
        int before = plugin.mobs().count();
        var floor = new ArrayList<Block>();
        Mob first = null;
        try {
            world = base.getWorld();
            axis = new Axis(true, base.getBlockZ(), 1);
            remaining = SIZE;
            for (int x = -7; x <= 7; x++) for (int z = -2; z <= 2; z++) {
                Block block = base.getBlock().getRelative(x, -1, z);
                if (!block.getType().isAir()) throw new IllegalStateException("Plateforme occupée");
                floor.add(block);
                block.setType(Material.STONE, false);
            }
            var spots = new ArrayList<Location>();
            for (int i = 0; i < SIZE; i++) spots.add(base.getBlock().getLocation().add(.5 + rankOffset(i), 0, .5 + lane(i)));
            if (reservedWalkers() != SIZE || !spawn(spots) || ranks.size() != SIZE || reservedWalkers() != 0
                    || plugin.mobs().count() != before + SIZE)
                throw new IllegalStateException("Colonne incomplète");
            plugin.mobs().alarm(base, 32);
            for (UUID id : ranks.keySet()) {
                Mob mob = walker(id);
                if (!marching(mob) || mob.isPersistent() || mob.getTarget() != null || mob.getRemoveWhenFarAway()
                        || plugin.mobs().searchGoal(mob) != null)
                    throw new IllegalStateException("Errant hors du rang");
            }
            first = walker(ranks.keySet().iterator().next());
            Location sound = first.getLocation(), heard = sound.clone();
            hear(sound, .25);
            sound.add(8, 0, 0);
            if (marching(first) || first.getTarget() != null || !heard.equals(plugin.mobs().searchGoal(first))
                    || count() != SIZE - 1 || ranks.size() != SIZE - 1 || reservedWalkers() != 0)
                throw new IllegalStateException("Réaction au bruit incorrecte");
        } finally {
            if (first != null) {
                first.remove();
                plugin.mobs().forget(first.getUniqueId());
            }
            stop();
            for (Block block : floor) block.setType(Material.AIR, false);
        }
        if (plugin.mobs().count() != before) throw new IllegalStateException("Errants résiduels");
        return SIZE + " Errants, une sortie de rang au bruit, colonne libérée";
    }
}
