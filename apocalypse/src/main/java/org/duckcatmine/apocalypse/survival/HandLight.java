package org.duckcatmine.apocalypse.survival;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Light;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.duckcatmine.apocalypse.scenario.city.EclipseWindows;

/** Personal night, fog and lights are sent to clients only. The server clock, blocks and potion state stay intact. */
public final class HandLight implements Listener {
    private static final int VIEW = 64 * 64;
    private static final double COS_HALF_ANGLE = Math.cos(Math.toRadians(25));
    private static final long MIDNIGHT = 18_000;
    private static final long DAY = 24_000;
    private final DuckCatApocalypse plugin;
    private final EclipseWindows windows;
    private final Map<UUID, Night> nights = new HashMap<>();
    private final Set<UUID> crossing = new HashSet<>();
    private Map<Location, Integer> lit = Map.of();
    private long ticks;

    public HandLight(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        windows = new EclipseWindows(plugin);
        clearEffects();
    }

    public boolean obscured(Player viewer, Location eye, Location target) {
        return windows.obscured(viewer, eye, target);
    }

    public boolean effectsEnabled(Player player) {
        return !player.getPersistentDataContainer().getOrDefault(plugin.keys().postEffectsOff, PersistentDataType.BOOLEAN, false);
    }

    public void setEffectsEnabled(Player player, boolean enabled) {
        var data = player.getPersistentDataContainer();
        if (enabled) data.remove(plugin.keys().postEffectsOff);
        else data.set(plugin.keys().postEffectsOff, PersistentDataType.BOOLEAN, true);
        refreshEffects(player);
    }

    private boolean eligible(Player player) {
        return plugin.scenario().isEnabled() && plugin.sessions().isSurvivor(player)
                && !plugin.sessions().isTransitioning(player) && !player.isDead() && !plugin.intro().playing(player);
    }

    /** Also used between ticks on cure, a pack status change or a change of comfort preference. */
    public void refreshEffects(Player player) {
        boolean eligible = eligible(player);
        // A stage change or pack response can precede the first personal-night tick.
        boolean exposed = eligible && plugin.threat().eclipseFor(player);
        syncEffects(player, eligible, exposed, exposed && level(player) > 0);
    }

    private void syncEffects(Player player, boolean eligible, boolean exposed, boolean holding) {
        boolean active = eligible && plugin.clock().running() && player.isOnline() && player.getGameMode() == GameMode.SURVIVAL
                && plugin.horrorModels().postEffectsReady(player.getUniqueId()) && effectsEnabled(player);
        GroundZeroLens.apply(player.postEffects(), active
                ? GroundZeroLens.select(plugin.infections().visibleStage(player), exposed, holding,
                        plugin.horrorModels().hasDusk()) : null);
    }

    public void clearEffects() {
        for (Player player : plugin.getServer().getOnlinePlayers()) GroundZeroLens.apply(player.postEffects(), null);
    }

    /** Light level given by what the player holds, 0 for none. */
    public static int level(Player player) {
        return Math.max(level(player.getInventory().getItemInMainHand().getType()), level(player.getInventory().getItemInOffHand().getType()));
    }

    static int level(Material type) {
        return switch (type) {
            case TORCH, LANTERN, GLOWSTONE, SEA_LANTERN, JACK_O_LANTERN, SHROOMLIGHT, BEACON, CAMPFIRE -> 14;
            case SOUL_TORCH, SOUL_LANTERN, SOUL_CAMPFIRE -> 10;
            case REDSTONE_TORCH -> 7;
            default -> type.name().contains("COPPER_TORCH") || type.name().contains("COPPER_LANTERN") ? 13 : 0;
        };
    }

    // Paper adds a fixed personal time to the start of the current world day.
    // Midnight alone would keep today's moon phase, even during an eclipse.
    static long eclipseOffset(long fullTime) {
        long daysToNewMoon = Math.floorMod(4L - fullTime / DAY, 8L);
        return daysToNewMoon * DAY + MIDNIGHT;
    }

    private static final class Night {
        final long offset;
        final boolean relative;
        long applied;
        PotionEffectType mask;

        Night(Player player) {
            offset = player.getPlayerTimeOffset();
            relative = player.isPlayerTimeRelative();
            applied = eclipseOffset(player.getWorld().getFullTime());
            player.setPlayerTime(applied, false);
        }

        private boolean ownsTime(Player player) {
            return !player.isPlayerTimeRelative() && player.getPlayerTimeOffset() == applied;
        }

        void fog(Player player, boolean holding, boolean refresh) {
            long next = eclipseOffset(player.getWorld().getFullTime());
            if (next != applied && ownsTime(player)) {
                applied = next;
                player.setPlayerTime(applied, false);
            }
            PotionEffectType fog = holding ? PotionEffectType.DARKNESS : PotionEffectType.BLINDNESS;
            boolean real = player.hasPotionEffect(fog);
            // Cover the sky with the new effect before removing the old one.
            if (!real && (mask != fog || refresh))
                player.sendPotionEffectChange(player, new PotionEffect(fog, 60, 0, false, false, false));
            if (mask != fog) unmask(player);
            mask = real ? null : fog;
        }

        void unmask(Player player) {
            if (mask == null) return;
            PotionEffect effect = player.getPotionEffect(mask);
            if (effect == null) player.sendPotionEffectChangeRemove(player, mask);
            else player.sendPotionEffectChange(player, effect);
            mask = null;
        }

        void restore(Player player) {
            unmask(player);
            if (ownsTime(player)) player.setPlayerTime(offset, relative);
        }
    }

    private void restoreNight(Player player) {
        Night night = nights.remove(player.getUniqueId());
        if (night != null) night.restore(player);
    }

    private void leave(Player player) {
        crossing.remove(player.getUniqueId());
        windows.clear(player);
        restoreNight(player);
        GroundZeroLens.apply(player.postEffects(), null);
    }

    @EventHandler public void join(PlayerJoinEvent event) { leave(event.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent event) { leave(event.getPlayer()); }
    @EventHandler public void changeWorld(PlayerChangedWorldEvent event) { leave(event.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent event) { leave(event.getEntity()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (plugin.threat().eclipse() && event.hasChangedBlock()) checkCrossing(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        if (plugin.threat().eclipse()) checkCrossing(event.getPlayer());
    }

    /** Movement events still expose the previous position. Read the committed position next tick,
     * once per survivor, so a sprint does not carry the street mask through the doorway. */
    private void checkCrossing(Player player) {
        UUID id = player.getUniqueId();
        if (!plugin.scenario().isScenarioWorld(player.getWorld()) || !crossing.add(id)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!crossing.remove(id) || !plugin.threat().eclipse()) return;
            Player current = Bukkit.getPlayer(id);
            if (current == null || !plugin.scenario().isScenarioWorld(current.getWorld()) || !eligible(current)) return;
            boolean exposed = plugin.threat().eclipseFor(current);
            if (exposed != nights.containsKey(id)) syncNight(current, true, exposed, level(current));
            else windows.sync(current, !exposed);
        }, 1L);
    }

    private void syncNight(Player player, boolean eligible, boolean exposed, int level) {
        windows.sync(player, eligible && !exposed && plugin.threat().eclipse());
        if (exposed != nights.containsKey(player.getUniqueId()))
            plugin.fixtures().refreshStreetLights(player, exposed);
        if (exposed) nights.computeIfAbsent(player.getUniqueId(), id -> new Night(player)).fog(player, level > 0, ticks % 4 == 0);
        else restoreNight(player);
        syncEffects(player, eligible, exposed, level > 0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() != null && plugin.scenario().isScenarioWorld(event.getEntity().getWorld())
                && plugin.mobs().repelled(event.getEntity()))
            event.setCancelled(true);
    }

    /** Every five ticks. Merge overlapping head and beam lights before restoring moved lights. */
    public void tick() {
        ticks++;
        World world = plugin.scenario().world();
        Map<Location, Integer> next = new HashMap<>();
        if (world != null) for (Player player : world.getPlayers()) {
            boolean eligible = eligible(player);
            boolean exposed = eligible && plugin.threat().eclipseFor(player);
            int level = eligible ? level(player) : 0;
            syncNight(player, eligible, exposed, level);
            if (level == 0) continue;
            Location eye = player.getEyeLocation();
            Block block = eye.getBlock();
            if (!block.getType().isAir()) block = player.getLocation().getBlock();
            if (block.getType().isAir()) next.merge(block.getLocation(), level, Math::max);
            if (exposed || plugin.scenario().generatedCity() && IndoorSpawns.inTunnel(player.getLocation()))
                beam(eye, level, next);
        }
        for (Location at : lit.keySet()) if (!next.containsKey(at)) restore(at);
        next.forEach((at, level) -> {
            if (ticks % 8 != 0 && Objects.equals(lit.get(at), level)) return;
            Light light = (Light) Material.LIGHT.createBlockData();
            light.setLevel(level);
            for (Player viewer : at.getWorld().getPlayers()) if (viewer.getLocation().distanceSquared(at) < VIEW) viewer.sendBlockChange(at, light);
        });
        lit = next;
    }

    static int range(int level) {
        return Math.clamp(level - 2, 0, 12);
    }

    static boolean inBeam(Vector direction, Vector delta, int level) {
        double distance2 = delta.lengthSquared();
        double forward = direction.dot(delta);
        int range = range(level);
        return forward > 0 && distance2 <= range * range
                && forward * forward >= COS_HALF_ANGLE * COS_HALF_ANGLE * distance2 * direction.lengthSquared();
    }

    /** At most four chunks intersect this short ray. A flashlight must never load any. */
    private static boolean loaded(Location eye, Location end) {
        int x0 = eye.getBlockX() >> 4, z0 = eye.getBlockZ() >> 4;
        int x1 = end.getBlockX() >> 4, z1 = end.getBlockZ() >> 4;
        World world = eye.getWorld();
        return world.isChunkLoaded(x0, z0) && world.isChunkLoaded(x1, z1)
                && world.isChunkLoaded(x0, z1) && world.isChunkLoaded(x1, z0);
    }

    private void beam(Location eye, int level, Map<Location, Integer> next) {
        World world = eye.getWorld();
        Vector direction = eye.getDirection();
        int reach = range(level);
        // Keep the spot on the near side of a wall. Shorten it at the edge of loaded terrain.
        while (reach > 0 && !loaded(eye, eye.clone().add(direction.clone().multiply(reach)))) reach--;
        if (reach > 0) {
            var hit = world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.NEVER, true);
            double distance = hit == null ? reach : hit.getHitPosition().distance(eye.toVector()) - .1;
            for (; distance >= 1; distance--) {
                Location spot = eye.clone().add(direction.clone().multiply(distance));
                if (spot.getY() < world.getMinHeight() || spot.getY() >= world.getMaxHeight() || !spot.getBlock().getType().isAir()) continue;
                next.merge(spot.getBlock().getLocation(), level, Math::max);
                break;
            }
        }
        for (Mob mob : world.getNearbyEntitiesByType(Mob.class, eye, range(level))) {
            if (plugin.mobs().tracks(mob) && !mob.isDead()) illuminate(eye, level, mob);
        }
    }

    private void illuminate(Location eye, int level, Mob mob) {
        Location target = mob.getEyeLocation();
        Vector delta = target.toVector().subtract(eye.toVector());
        if (!inBeam(eye.getDirection(), delta, level) || !loaded(eye, target)) return;
        double distance = delta.length();
        if (eye.getWorld().rayTraceBlocks(eye, delta.normalize(), distance, FluidCollisionMode.NEVER, true) == null)
            plugin.mobs().repel(mob, eye);
    }

    private void restore(Location at) {
        World world = at.getWorld();
        if (world == null || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        var real = at.getBlock().getBlockData();
        for (Player viewer : world.getPlayers()) if (viewer.getLocation().distanceSquared(at) < VIEW) viewer.sendBlockChange(at, real);
    }

    public void endEclipse() {
        crossing.clear();
        windows.clear();
        nights.forEach((id, night) -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null) night.restore(player);
        });
        nights.clear();
        World world = plugin.scenario().world();
        if (world != null) for (Player player : world.getPlayers()) syncEffects(player, eligible(player), false, false);
        lit.keySet().forEach(this::restore);
        lit = Map.of();
        plugin.mobs().endEclipse();
        plugin.fixtures().refreshStreetLights(false);
    }

    public void stop() {
        endEclipse();
        clearEffects();
    }

    /** Disposable Paper instance only. Test a real collision ray and the hunt/rig transition without a connected client. */
    public String eclipseTest(Location base) {
        Location at = base.getBlock().getLocation().add(.5, 0, .5);
        Block ceiling = at.clone().add(0, 3, 0).getBlock();
        if (!ceiling.isEmpty() || IndoorSpawns.eclipseShelter(at, true))
            throw new IllegalStateException("Rue d’essai couverte");
        var saved = new HashMap<Block, org.bukkit.block.data.BlockData>();
        saved.put(ceiling, ceiling.getBlockData());
        try {
            ceiling.setType(Material.GLASS, false);
            if (IndoorSpawns.eclipseShelter(at, true) || !IndoorSpawns.sheltered(at))
                throw new IllegalStateException("Auvent de rue confondu avec une pièce");
            for (int[] side : new int[][]{{1, 0}, {-1, 0}, {0, 1}}) {
                for (int y = 0; y <= 2; y++) {
                    var wall = at.getBlock().getRelative(side[0], y, side[1]);
                    if (!wall.isEmpty()) throw new IllegalStateException("Mur d’essai occupé");
                    saved.put(wall, wall.getBlockData());
                    wall.setType(Material.BRICKS, false);
                }
                if (side[0] == 1 && IndoorSpawns.eclipseShelter(at, true))
                    throw new IllegalStateException("Abri contre un seul mur");
            }
            if (!IndoorSpawns.eclipseShelter(at, true) || !IndoorSpawns.eclipseShelter(at, false)
                    || IndoorSpawns.eclipseShelter(at.clone().add(0, 4, 0), true))
                throw new IllegalStateException("Intérieur et toit non distingués");
            Block window = at.getBlock().getRelative(1, 1, 0);
            window.setType(Material.GLASS_PANE, false);
            EclipseWindows.verify(at);
            if (window.getType() != Material.GLASS_PANE) throw new IllegalStateException("Vitre remplacée");
            ceiling.setType(Material.OAK_LEAVES, false);
            if (IndoorSpawns.eclipseShelter(at, true)) throw new IllegalStateException("Feuillage pris pour un toit");
        } finally {
            saved.forEach((block, data) -> block.setBlockData(data, false));
        }
        if (IndoorSpawns.eclipseShelter(at, true)) throw new IllegalStateException("Retour dans la rue ignoré");
        // Fit both ends in the same loaded chunk regardless of the test position.
        double sign = Math.floorMod(at.getBlockZ(), 16) >= 7 ? 1 : -1;
        for (String kind : new String[]{"stalker", "smiler", "walker"}) {
            Mob mob = plugin.mobs().spawn(kind, Appearance.CITIZEN, at);
            if (mob == null) throw new IllegalStateException("Absent du bestiaire " + kind);
            try {
                Location eye = mob.getEyeLocation().subtract(0, 0, sign * 6).setDirection(new Vector(0, 0, sign));
                plugin.mobs().send(mob, eye, 5000);
                Block wall = eye.clone().add(0, 0, sign * 3).getBlock();
                if (!wall.getType().isAir()) throw new IllegalStateException("Emplacement d'essai occupé");
                var original = wall.getBlockData();
                try {
                    wall.setType(Material.BRICKS, false);
                    illuminate(eye, 14, mob);
                    if (plugin.mobs().repelled(mob)) throw new IllegalStateException("Faisceau à travers un mur");
                } finally {
                    wall.setBlockData(original, false);
                }
                illuminate(eye, 14, mob);
                boolean sensitive = !"walker".equals(kind);
                if (plugin.mobs().repelled(mob) != sensitive || (plugin.mobs().searchGoal(mob) == null) != sensitive
                        || sensitive && (plugin.mobs().huntState(mob, plugin.clock().now()) != HuntMemory.State.ALERT
                        || mob.getVelocity().getZ() * sign <= 0))
                    throw new IllegalStateException("Réaction au faisceau incorrecte pour " + kind);
            } finally {
                plugin.mobs().forget(mob.getUniqueId());
                mob.remove();
            }
        }
        return "Rue, toit vitré, fenêtre noire privée, feuillage et retour dehors vérifiés, Traqueur et Souriant en fuite, marcheur indifférent, faisceau bloqué par un mur";
    }
}
