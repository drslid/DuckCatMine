package org.duckcatmine.apocalypse.survival;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.MetroService;

/** Private environmental cues. No world sounds, mob alerts, block edits or delayed tasks. */
public final class SewerAmbience {
    private static final int FLOOR = CityLayout.SUBLEVEL_Y;
    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final Map<UUID, Listener> listeners = new HashMap<>();
    private int epoch;
    private int ticks;

    public SewerAmbience(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private static final class Listener {
        long seen, nextDrop, nextTrain;
        Drop drop;
    }

    /** Ignore stale impacts after a stall or a teleport. Hold no World, Location or Player references. */
    record Drop(int x, int z, long due, boolean echo) {
        boolean expired(long now, int px, int pz) {
            double dx = (double) px - x, dz = (double) pz - z;
            return now > due + 450 || dx * dx + dz * dz > 100;
        }
    }

    /** Called every five ticks. Only a falling drop needs finer timing than the one-second survey. */
    public void tick() {
        var scenario = plugin.scenario();
        World world = scenario.world();
        if (epoch != scenario.epoch()) {
            listeners.clear();
            epoch = scenario.epoch();
        }
        if (world == null || !scenario.isEnabled() || !scenario.generatedCity() || !plugin.clock().running()) {
            listeners.clear();
            return;
        }
        boolean survey = ++ticks % 4 == 0;
        if (!survey && listeners.isEmpty()) return;
        long now = plugin.clock().now();
        for (Player player : world.getPlayers()) {
            var id = player.getUniqueId();
            var listener = listeners.get(id);
            if (!survey && (listener == null || listener.drop == null)) continue;
            var at = player.getLocation();
            int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
            if (y < FLOOR || y > FLOOR + 3 || !plugin.sessions().canAssist(player)
                    || !CityLayout.of(world).inSewer(x, y, z) || !gallery(world, x, z)) {
                listeners.remove(id);
                continue;
            }
            if (listener == null) {
                listener = new Listener();
                listener.nextDrop = now + random.nextInt(1_000, 4_000);
                listeners.put(id, listener);
            }
            listener.seen = now;
            if (listener.drop != null) {
                listener.drop = impact(player, listener.drop, now, x, z);
            } else if (survey) {
                if (now >= listener.nextTrain && rumble(player, x, z, now)) {
                    listener.nextTrain = now + 22_000;
                    listener.nextDrop = Math.max(listener.nextDrop, now + 2_000);
                } else if (now >= listener.nextDrop) {
                    listener.drop = drip(player, x, z, now);
                    listener.nextDrop = now + random.nextInt(4_000, 10_000);
                }
            }
        }
        if (survey) listeners.values().removeIf(listener -> listener.seen != now);
    }

    private static boolean gallery(World world, int x, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        Material floor = world.getBlockAt(x, FLOOR, z).getType();
        Material roof = world.getBlockAt(x, FLOOR + 4, z).getType();
        return shell(floor, roof) && world.getBlockAt(x, FLOOR + 1, z).isPassable()
                && world.getBlockAt(x, FLOOR + 2, z).isPassable();
    }

    static boolean shell(Material floor, Material roof) {
        // The narrow links to the metro leave the natural stone ceiling in place.
        boolean walkway = floor == Material.DEEPSLATE_TILES || floor == Material.POLISHED_DEEPSLATE
                || floor == Material.ORANGE_CONCRETE || floor == Material.CYAN_CONCRETE;
        if (roof == Material.STONE) return walkway;
        if (roof != Material.DEEPSLATE_BRICKS && roof != Material.SEA_LANTERN
                && roof != Material.MOSSY_STONE_BRICKS) return false;
        return walkway || floor == Material.WATER || floor == Material.WAXED_WEATHERED_COPPER_GRATE
                || floor == Material.WAXED_CUT_COPPER || floor == Material.YELLOW_TERRACOTTA;
    }

    /** Follow the tunnel axis in either direction. A leak may hit the catwalk or the water. */
    private Drop drip(Player player, int x, int z, long now) {
        World world = player.getWorld();
        var city = CityLayout.of(world);
        int start = random.nextInt(4), distance = random.nextInt(2, 6), offset = random.nextInt(-1, 2);
        for (int i = start; i < start + 4; i++) {
            int sign = (i & 2) == 0 ? 1 : -1;
            int u = x + sign * ((i & 1) == 0 ? distance : offset);
            int v = z + sign * ((i & 1) == 0 ? offset : distance);
            if (!city.inSewer(u, FLOOR + 1, v) || !gallery(world, u, v)
                    || !world.getBlockAt(u, FLOOR + 3, v).isEmpty()) continue;
            if (plugin.handLight().effectsEnabled(player)) {
                player.spawnParticle(Particle.FALLING_WATER, u + .5, FLOOR + 3.85, v + .5, 3, .09, .05, .09, 0);
                if (random.nextBoolean()) player.spawnParticle(Particle.CLOUD, u + .5, FLOOR + 1.15, v + .5,
                        2, .23, .05, .23, .004);
            }
            return new Drop(u, v, now + 450, false);
        }
        return null;
    }

    private Drop impact(Player player, Drop drop, long now, int x, int z) {
        if (drop.expired(now, x, z)) return null;
        if (now < drop.due) return drop;
        World world = player.getWorld();
        if (!gallery(world, drop.x, drop.z)) return null;
        var source = new Location(world, drop.x + .5, FLOOR + 1.05, drop.z + .5);
        if (drop.echo) {
            player.playSound(source.add(0, 2.7, 0), Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER,
                    SoundCategory.AMBIENT, .07f, .72f);
            return null;
        }
        boolean wet = world.getBlockAt(drop.x, FLOOR, drop.z).getType() == Material.WATER;
        player.playSound(source, wet ? Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON
                        : Sound.BLOCK_POINTED_DRIPSTONE_DRIP_WATER, SoundCategory.AMBIENT, .24f, .85f + random.nextFloat() * .25f);
        if (wet && plugin.handLight().effectsEnabled(player))
            player.spawnParticle(Particle.SPLASH, source, 3, .08, .02, .08, .01);
        return new Drop(drop.x, drop.z, now + 200, true);
    }

    private static boolean rumble(Player player, int x, int z, long now) {
        var track = MetroNetwork.passingTrain(x, z, now / 50, 8);
        if (track == null) return false;
        World world = player.getWorld();
        int y = MetroService.railLevel(world, track);
        if (y < 0) return false;
        var source = new Location(world, track.x() + .5, y + 1, track.z() + .5);
        player.playSound(source, Sound.ENTITY_MINECART_RIDING, SoundCategory.AMBIENT, .52f, .62f);
        return true;
    }
}
