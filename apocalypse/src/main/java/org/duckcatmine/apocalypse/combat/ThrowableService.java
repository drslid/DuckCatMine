package org.duckcatmine.apocalypse.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.ItemRegistry;

/**
 * Tactical projectiles have their own non-damaging impact path.
 * A pipe bomb is lit when thrown, lands, rolls and blows up when its fuse ends: damage fades with distance
 * and is reduced behind a wall, the thrower is not spared, survivors follow the PvP and team rules, siege handles façades
 * and the whole district hears it. A Molotov cocktail breaks where it lands and keeps a small area burning for a few
 * seconds; nothing is set on fire in the world itself.
 */
public final class ThrowableService implements Listener {
    private static final int MAX_FLIGHTS = 64, MAX_DECOYS = 12;
    private record Flight(UUID owner, String run, String kind, long until) {}

    static final class Decoy {
        final Location at;
        final long until;
        private long next;

        Decoy(Location impact, long now) {
            at = impact.clone();
            until = now + 12_000;
            next = now;
        }

        // Skip missed beats after a slow tick, without drifting or extending the diversion.
        boolean pulse(long now) {
            if (now < next || now >= until) return false;
            next += ((now - next) / 1_000 + 1) * 1_000;
            return true;
        }
    }

    private record Bomb(UUID thrower, long explodeAt, Location last) {
    }

    private record Fire(Location center, UUID thrower, long endsAt) {
    }

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Flight> flights = new HashMap<>();
    private final List<Decoy> decoys = new ArrayList<>();
    private final SmokeScreen smoke;
    private final SnareField snares;
    private int epoch = -1;
    private final Map<UUID, Bomb> bombs = new HashMap<>();
    private final List<Fire> fires = new ArrayList<>();
    private org.bukkit.scheduler.BukkitTask task;
    private long ticks;

    public ThrowableService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        smoke = new SmokeScreen(plugin);
        snares = new SnareField(plugin);
    }

    public void start() {
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Lit bombs and fires simply end with the server: nothing they would have done is replayed. */
    public void stop() {
        if (task != null) task.cancel();
        for (UUID id : bombs.keySet()) {
            Entity carrier = Bukkit.getEntity(id);
            if (carrier != null) carrier.remove();
        }
        bombs.clear();
        fires.clear();
        clearTactical();
    }

    public void clearTactical() {
        for (UUID id : flights.keySet()) {
            if (Bukkit.getEntity(id) instanceof Snowball ball) ball.remove();
        }
        flights.clear();
        decoys.clear();
        plugin.mobs().clearDecoys();
        smoke.clear();
        snares.clear();
        epoch = -1;
    }

    public boolean obscured(LivingEntity observer, LivingEntity target) {
        return smoke.obscured(observer, target);
    }

    public boolean stunned(Entity entity) {
        return smoke.stunned(entity);
    }

    static boolean tactical(String id) {
        return ItemRegistry.SONIC_DECOY.equals(id) || ItemRegistry.SMOKE_FLARE.equals(id) || ItemRegistry.SNARE.equals(id);
    }

    private boolean playing(Player player) {
        return player != null && player.isOnline() && !player.isDead() && player.getGameMode() == GameMode.SURVIVAL
                && plugin.scenario().isEnabled() && plugin.clock().running() && plugin.sessions().isSurvivor(player)
                && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player)
                && !plugin.scenario().inRefuge(player.getLocation()) && plugin.sessions().runOf(player) != null;
    }

    private boolean allowed(Player player, Location at) {
        return at.isWorldLoaded() && at.getWorld() == player.getWorld() && at.isChunkLoaded()
                && at.getY() >= at.getWorld().getMinHeight() && at.getY() < at.getWorld().getMaxHeight()
                && at.getWorld().getWorldBorder().isInside(at) && !plugin.scenario().inRefuge(at)
                && plugin.teams().mayAlterClaim(player, at.getBlock());
    }

    private ApocalypseConfig.Explosives rules() {
        return plugin.settings().play().explosives();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Snowball ball)) return;
        String kind = plugin.items().idOf(ball.getItem());
        if (tactical(kind)) {
            Player owner = ball.getShooter() instanceof Player p ? p : null;
            if (flights.size() >= MAX_FLIGHTS) {
                event.setCancelled(true);
                if (owner != null) Text.warn(owner, "Trop d’objets en vol. Réessaie dans un instant.");
                return;
            }
            if (!playing(owner) || !allowed(owner, ball.getLocation())) {
                event.setCancelled(true);
                if (owner != null) Text.warn(owner, "Lancer impossible ici. Réessaie hors du Refuge et des bases protégées.");
                return;
            }
            if (epoch != plugin.scenario().epoch()) {
                if (epoch != -1) clearTactical();
                epoch = plugin.scenario().epoch();
            }
            ball.setPersistent(false);
            ball.getPersistentDataContainer().set(plugin.keys().thrown, PersistentDataType.STRING, kind);
            flights.put(ball.getUniqueId(), new Flight(owner.getUniqueId(), plugin.sessions().runOf(owner),
                    kind, plugin.clock().now() + 15_000));
            plugin.protection().endByAction(owner);
            return;
        }
        if (!ItemRegistry.PIPE_BOMB.equals(kind) && !ItemRegistry.MOLOTOV.equals(kind)) return;
        if (!(ball.getShooter() instanceof Player player) || !plugin.sessions().isSurvivor(player)
                || plugin.scenario().inRefuge(player.getLocation())) {
            event.setCancelled(true);
            if (ball.getShooter() instanceof Player player) Text.warn(player, "Pas d'explosif ni de feu dans le refuge.");
            return;
        }
        ball.getPersistentDataContainer().set(plugin.keys().thrown, PersistentDataType.STRING, kind);
        if (ItemRegistry.PIPE_BOMB.equals(kind)) {
            bombs.put(ball.getUniqueId(), new Bomb(player.getUniqueId(), plugin.clock().now() + (long) (rules().fuseSeconds() * 1000),
                    ball.getLocation()));
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_TNT_PRIMED, 1f, 1.2f);
        }
        plugin.protection().endByAction(player);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onContact(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Snowball ball
                && tactical(ball.getPersistentDataContainer().get(plugin.keys().thrown, PersistentDataType.STRING))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        String kind = projectile.getPersistentDataContainer().get(plugin.keys().thrown, PersistentDataType.STRING);
        if (kind == null) return;
        Player thrower = projectile.getShooter() instanceof Player player ? player : null;
        if (tactical(kind)) {
            Flight flight = flights.remove(projectile.getUniqueId());
            try {
                if (event.isCancelled()) return;
                event.setCancelled(true);
                long now = plugin.clock().now();
                if (flight == null || !flight.kind().equals(kind) || now >= flight.until()
                        || epoch != plugin.scenario().epoch() || !playing(thrower)
                        || !flight.owner().equals(thrower.getUniqueId()) || !flight.run().equals(plugin.sessions().runOf(thrower))) return;
                Location impact = impact(event);
                if (!allowed(thrower, impact)) {
                    Text.warn(thrower, "Objet neutralisé en zone protégée.");
                    return;
                }
                switch (kind) {
                    case ItemRegistry.SONIC_DECOY -> {
                        if (decoys.size() >= MAX_DECOYS) decoys.removeFirst();
                        Decoy decoy = new Decoy(impact, now);
                        decoys.add(decoy);
                        ring(decoy, now);
                    }
                    case ItemRegistry.SMOKE_FLARE -> smoke.start(impact, now);
                    case ItemRegistry.SNARE -> snares.place(thrower, impact, projectile.getVelocity(), now);
                }
            } finally {
                projectile.remove();
            }
            return;
        }
        Location at = event.getHitEntity() != null ? event.getHitEntity().getLocation() : projectile.getLocation();
        if (ItemRegistry.MOLOTOV.equals(kind)) {
            ignite(at, thrower);
            return;
        }
        if (!ItemRegistry.PIPE_BOMB.equals(kind)) return;
        Bomb bomb = bombs.remove(projectile.getUniqueId());
        long explodeAt = bomb == null ? plugin.clock().now() + (long) (rules().fuseSeconds() * 1000) : bomb.explodeAt();
        Vector drift = projectile.getVelocity().multiply(0.15);
        Item resting = at.getWorld().dropItem(at, plugin.items().create(ItemRegistry.PIPE_BOMB, 1), item -> {
            item.setCanPlayerPickup(false);
            item.setCanMobPickup(false);
            item.setUnlimitedLifetime(true);
            item.setPersistent(false);
            item.setVelocity(drift);
            item.getPersistentDataContainer().set(plugin.keys().thrown, PersistentDataType.STRING, kind);
        });
        bombs.put(resting.getUniqueId(), new Bomb(thrower == null ? null : thrower.getUniqueId(), explodeAt, at));
    }

    private static Location impact(ProjectileHitEvent event) {
        if (event.getHitEntity() != null) return event.getHitEntity().getLocation();
        Block block = event.getHitBlock();
        BlockFace face = event.getHitBlockFace();
        if (block == null || face == null) return event.getEntity().getLocation();
        // Keep the effect on the side that was hit, never behind a wall.
        return block.getLocation().add(.5 + .51 * face.getModX(), .5 + .51 * face.getModY(), .5 + .51 * face.getModZ());
    }

    private void ring(Decoy decoy, long now) {
        if (!decoy.pulse(now)) return;
        Location at = decoy.at;
        at.getWorld().playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 3f, 1.95f);
        at.getWorld().spawnParticle(Particle.NOTE, at.clone().add(0, .35, 0), 3, .15, .12, .15, .8);
        plugin.noise().decoy(at, decoy.until);
    }

    private void tickTactical(long now) {
        if (epoch == -1) return;
        if (epoch != plugin.scenario().epoch() || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            clearTactical();
            return;
        }
        flights.entrySet().removeIf(entry -> {
            Entity ball = Bukkit.getEntity(entry.getKey());
            if (ball == null || !ball.isValid()) return true;
            if (now < entry.getValue().until()) return false;
            ball.remove();
            return true;
        });
        decoys.removeIf(d -> now >= d.until || !d.at.isWorldLoaded() || !d.at.isChunkLoaded());
        for (Decoy d : decoys) ring(d, now);
        smoke.tick(now);
        snares.tick(now);
    }

    public String verifySmoke(Location base) {
        return smoke.selfTest(base);
    }

    public String verifySnare(Location base) {
        return snares.selfTest(base);
    }

    /** Every tick: fuses burn down, fires keep burning. */
    private void tick() {
        ticks++;
        long now = plugin.clock().now();
        tickTactical(now);
        Iterator<Map.Entry<UUID, Bomb>> entries = bombs.entrySet().iterator();
        List<Runnable> blasts = new ArrayList<>();
        while (entries.hasNext()) {
            Map.Entry<UUID, Bomb> entry = entries.next();
            Entity carrier = Bukkit.getEntity(entry.getKey());
            Bomb bomb = entry.getValue();
            Location at = carrier != null && carrier.isValid() ? carrier.getLocation() : bomb.last();
            if (carrier != null) entry.setValue(new Bomb(bomb.thrower(), bomb.explodeAt(), at));
            if (now < bomb.explodeAt()) {
                if (ticks % 2 == 0 && at.getWorld() != null) at.getWorld().spawnParticle(Particle.SMOKE, at.clone().add(0, 0.3, 0), 1, 0.02, 0.02, 0.02, 0.01);
                continue;
            }
            entries.remove();
            if (carrier != null) carrier.remove();
            Player thrower = bomb.thrower() == null ? null : Bukkit.getPlayer(bomb.thrower());
            blasts.add(() -> explode(at.clone().add(0, 0.3, 0), rules().bombRadius(), rules().bombDamage(), thrower));
        }
        blasts.forEach(Runnable::run);
        if (ticks % 5 != 0) return;
        fires.removeIf(fire -> fire.endsAt() <= now);
        for (Fire fire : List.copyOf(fires)) burn(fire, ticks % 10 == 0);
    }

    /** Blast at a point: damage fades with distance, cars nearby are hit too. */
    public void explode(Location center, double radius, double damage, Player thrower) {
        World world = center.getWorld();
        if (world == null || !world.isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) return;
        if (plugin.scenario().inRefuge(center)) {
            world.spawnParticle(Particle.SMOKE, center, 20, 0.3, 0.3, 0.3, 0.02);
            world.playSound(center, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1f);
            return;
        }
        world.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
        world.spawnParticle(Particle.LARGE_SMOKE, center, 40, radius / 4, radius / 6, radius / 4, 0.03);
        world.spawnParticle(Particle.FLAME, center, 25, radius / 5, radius / 8, radius / 5, 0.05);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.85f);
        for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || living.isDead() || entity instanceof ArmorStand) continue;
            Location body = living.getLocation().add(0, living.getHeight() / 2, 0);
            double distance = body.distance(center);
            if (distance > radius) continue;
            double factor = Math.pow(1 - distance / radius, 1.3);
            Vector toward = body.toVector().subtract(center.toVector());
            RayTraceResult wall = toward.lengthSquared() < 1e-4 ? null
                    : world.rayTraceBlocks(center, toward.clone().normalize(), distance, FluidCollisionMode.NEVER, true);
            double dealt = damage * factor * (wall == null ? 1 : 0.4);
            if (dealt < 0.5) continue;
            if (living instanceof Player victim && thrower != null && !plugin.teams().canHarm(thrower, victim)) continue;
            DamageSource source = thrower == null
                    ? DamageSource.builder(DamageType.EXPLOSION).withDamageLocation(center).build()
                    : DamageSource.builder(DamageType.PLAYER_EXPLOSION).withCausingEntity(thrower).withDirectEntity(thrower)
                    .withDamageLocation(center).build();
            living.damage(dealt, source);
            Vector push = toward.lengthSquared() < 1e-4 ? new Vector(0, 1, 0) : toward.normalize();
            living.setVelocity(push.multiply(0.4 + factor * 1.2).setY(0.25 + factor * 0.5));
        }
        plugin.vehicles().blast(center, radius, damage, thrower);
        plugin.siege().blast(center, radius, thrower);
        plugin.noise().explosion(center, thrower);
        plugin.events().add("explosion", (thrower == null ? "Une explosion" : "Explosion déclenchée par " + thrower.getName())
                + " (" + center.getBlockX() + ", " + center.getBlockZ() + ")");
    }

    private void ignite(Location at, Player thrower) {
        World world = at.getWorld();
        if (world == null) return;
        world.playSound(at, Sound.BLOCK_GLASS_BREAK, 1.2f, 1f);
        if (plugin.scenario().inRefuge(at) || at.getBlock().isLiquid()) {
            world.spawnParticle(Particle.SMOKE, at, 15, 0.3, 0.2, 0.3, 0.02);
            return;
        }
        world.playSound(at, Sound.ITEM_FIRECHARGE_USE, 1.2f, 0.8f);
        fires.add(new Fire(at.clone(), thrower == null ? null : thrower.getUniqueId(), plugin.clock().now() + (long) (rules().fireSeconds() * 1000)));
        plugin.noise().emit(at, plugin.settings().play().noise().glass(), thrower);
    }

    private void burn(Fire fire, boolean hurt) {
        World world = fire.center().getWorld();
        if (world == null || !world.isChunkLoaded(fire.center().getBlockX() >> 4, fire.center().getBlockZ() >> 4)) return;
        double radius = rules().fireRadius();
        world.spawnParticle(Particle.FLAME, fire.center(), 18, radius / 2, 0.2, radius / 2, 0.01);
        world.spawnParticle(Particle.SMOKE, fire.center().clone().add(0, 0.5, 0), 6, radius / 2, 0.3, radius / 2, 0.01);
        if (!hurt) return;
        world.playSound(fire.center(), Sound.BLOCK_FIRE_AMBIENT, 1.2f, 1f);
        Player thrower = fire.thrower() == null ? null : Bukkit.getPlayer(fire.thrower());
        for (Entity entity : world.getNearbyEntities(fire.center(), radius, 1.5, radius)) {
            if (!(entity instanceof LivingEntity living) || living.isDead() || entity instanceof ArmorStand) continue;
            if (living instanceof Player victim && thrower != null && !plugin.teams().canHarm(thrower, victim)) continue;
            living.setFireTicks(Math.max(living.getFireTicks(), 80));
            double dealt = rules().fireDamagePerSecond() / 2;
            if (dealt <= 0) continue;
            DamageSource source = thrower == null ? DamageSource.builder(DamageType.IN_FIRE).build()
                    : DamageSource.builder(DamageType.IN_FIRE).withCausingEntity(thrower).withDirectEntity(thrower).build();
            living.damage(dealt, source);
        }
    }
}
