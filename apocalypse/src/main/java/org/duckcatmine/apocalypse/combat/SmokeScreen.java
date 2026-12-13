package org.duckcatmine.apocalypse.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.mobs.NemesisService;
import org.joml.Matrix4f;

/** Temporary optical cover. All gameplay uses the scenario clock, independent of client particles. */
final class SmokeScreen {
    private static final int RADIUS = 8, LIMIT = 12;
    private static final long DURATION_MS = 12_000, STUN_MS = 3_000;
    private record Cloud(Location center, long expires, Set<UUID> exposed, BlockDisplay beacon) {}
    private record Stun(Cloud source, long expires) {}

    private final DuckCatApocalypse plugin;
    private final NamespacedKey dazzle;
    private final List<Cloud> clouds = new ArrayList<>();
    private final Map<UUID, Stun> stuns = new HashMap<>();
    private long nextPulse;

    SmokeScreen(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        dazzle = new NamespacedKey(plugin, "smoke_stun");
    }

    private boolean available(Location at) {
        World world = plugin.scenario().world();
        return world != null && at.isWorldLoaded() && world.equals(at.getWorld())
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4) && !plugin.scenario().inRefuge(at);
    }

    void start(Location impact, long now) {
        if (!plugin.clock().running() || !plugin.scenario().isEnabled() || !available(impact)) return;
        if (clouds.size() >= LIMIT) clouds.removeFirst().beacon.remove();
        Cloud cloud = new Cloud(impact.clone(), now + DURATION_MS, new HashSet<>(), beacon(impact));
        clouds.add(cloud);
        impact.getWorld().playSound(impact, Sound.BLOCK_FIRE_EXTINGUISH, 1.1f, 1.4f);
        pulse(cloud, now);
        if (clouds.size() == 1) nextPulse = now + 250;
    }

    /** A glowing outline keeps the signal identifiable under eclipse fog, without placing a light block. */
    private static BlockDisplay beacon(Location center) {
        Location at = center.clone().add(0, 9, 0);
        at.setY(Math.min(at.getY(), at.getWorld().getMaxHeight() - 9));
        at.setYaw(0);
        at.setPitch(0);
        return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.VERDANT_FROGLIGHT.createBlockData());
            display.setTransformationMatrix(new Matrix4f().translate(-.15f, 0, -.15f).scale(.3f, 9, .3f));
            display.setBrightness(new Display.Brightness(15, 15));
            display.setGlowColorOverride(Color.fromRGB(0x9EFFDA));
            display.setGlowing(true);
            display.setViewRange(2.5f);
        });
    }

    void tick(long now) {
        if (clouds.isEmpty() && stuns.isEmpty()) return;
        clouds.removeIf(cloud -> {
            if (now < cloud.expires && cloud.beacon.isValid() && available(cloud.center)) return false;
            cloud.beacon.remove();
            return true;
        });
        releaseExpired(now);
        if (now < nextPulse) return;
        nextPulse = now + 250;
        for (Cloud cloud : clouds) pulse(cloud, now);
    }

    /** Project onto the finite eye-to-eye segment, including both endpoints and degenerate segments. */
    static boolean intersects(Location from, Location to, Location center) {
        double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        double x = center.getX() - from.getX(), y = center.getY() - from.getY(), z = center.getZ() - from.getZ();
        double length2 = dx * dx + dy * dy + dz * dz;
        double t = length2 == 0 ? 0 : Math.clamp((x * dx + y * dy + z * dz) / length2, 0, 1);
        x -= t * dx;
        y -= t * dy;
        z -= t * dz;
        return x * x + y * y + z * z <= RADIUS * RADIUS;
    }

    boolean obscured(LivingEntity observer, LivingEntity target) {
        if (clouds.isEmpty() || !observer.getWorld().equals(target.getWorld())
                || !plugin.scenario().isScenarioWorld(observer.getWorld())) return false;
        Location from = observer.getEyeLocation(), to = target.getEyeLocation();
        long now = plugin.clock().now();
        for (Cloud cloud : clouds) {
            if (now < cloud.expires && cloud.center.isWorldLoaded() && observer.getWorld().equals(cloud.center.getWorld())
                    && intersects(from, to, cloud.center)) return true;
        }
        return false;
    }

    boolean stunned(Entity entity) {
        Stun stun = stuns.get(entity.getUniqueId());
        return stun != null && plugin.clock().now() < stun.expires;
    }

    private void pulse(Cloud cloud, long now) {
        Location center = cloud.center;
        World world = center.getWorld();
        // Only the luminous shaft and its crown are broadcast at long range.
        world.spawnParticle(Particle.WHITE_SMOKE, center.clone().add(0, 1, 0), 26, 3, .7, 3, .02);
        world.spawnParticle(Particle.CLOUD, center.clone().add(0, .6, 0), 10, 2.5, .3, 2.5, .035);
        world.spawnParticle(Particle.END_ROD, center.clone().add(0, 9, 0), 14, .16, 4.5, .16, .01, null, true);
        world.spawnParticle(Particle.END_ROD, center.clone().add(0, 18, 0), 6, .6, .6, .6, .015, null, true);
        for (Mob mob : world.getNearbyEntitiesByType(Mob.class, center, RADIUS)) {
            UUID id = mob.getUniqueId();
            if (cloud.exposed.contains(id) || mob.isDead() || !plugin.mobs().tracks(mob)
                    || !NemesisService.SMILER.equals(plugin.mobs().archetypeOf(mob))) continue;
            Location feet = mob.getLocation();
            if (feet.distanceSquared(center) > RADIUS * RADIUS || plugin.scenario().inRefuge(feet)) continue;
            // The light must reach the eyes. Even a diagonal ray must stay in loaded terrain.
            if (!world.isChunkLoaded(center.getBlockX() >> 4, feet.getBlockZ() >> 4)
                    || !world.isChunkLoaded(feet.getBlockX() >> 4, center.getBlockZ() >> 4)
                    || !mob.hasLineOfSight(center)) continue;
            cloud.exposed.add(id);
            if (stuns.putIfAbsent(id, new Stun(cloud, Math.min(now + STUN_MS, cloud.expires))) != null) continue;
            mob.setTarget(null);
            mob.getPathfinder().stopPathfinding();
            var speed = mob.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null && speed.getModifier(dazzle) == null)
                speed.addTransientModifier(new AttributeModifier(dazzle, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            world.spawnParticle(Particle.END_ROD, mob.getEyeLocation(), 12, .3, .15, .3, .04);
        }
    }

    private void releaseExpired(long now) {
        stuns.entrySet().removeIf(entry -> {
            if (!(plugin.getServer().getEntity(entry.getKey()) instanceof Mob mob)) return true;
            Stun stun = entry.getValue();
            if (now < stun.expires && clouds.contains(stun.source) && mob.isValid() && available(mob.getLocation())) return false;
            var speed = mob.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(dazzle);
            return true;
        });
    }

    void clear() {
        for (Cloud cloud : clouds) cloud.beacon.remove();
        clouds.clear();
        releaseExpired(Long.MAX_VALUE);
    }

    String selfTest(Location base) {
        if (!available(base) || !base.getWorld().getPlayers().isEmpty() || !clouds.isEmpty())
            throw new IllegalStateException("Test de brume réservé à une rue vide");
        Location at = base.clone().add(.5, 0, .5);
        long now = plugin.clock().now();
        Mob walker = plugin.mobs().spawnWalker(at);
        Mob smiler = null;
        try {
            smiler = plugin.mobs().spawn(NemesisService.SMILER, Appearance.SMILER, at.clone().add(0, 4, 0));
            if (walker == null || smiler == null || !plugin.mobs().canSee(walker, smiler))
                throw new IllegalStateException("Visibilité initiale absente");
            var speed = smiler.getAttribute(Attribute.MOVEMENT_SPEED);
            double initial = speed.getValue();
            start(at, now);
            BlockDisplay signal = clouds.getFirst().beacon;
            if (!signal.isValid() || signal.isPersistent() || !signal.isGlowing())
                throw new IllegalStateException("Balise temporaire absente");
            if (plugin.mobs().canSee(walker, smiler) || !stunned(smiler) || stunned(walker) || speed.getValue() > .0001)
                throw new IllegalStateException("Écran ou éblouissement sélectif absent");
            tick(now + STUN_MS);
            if (stunned(smiler) || Math.abs(speed.getValue() - initial) > .0001 || !obscured(walker, smiler))
                throw new IllegalStateException("Récupération du Souriant incorrecte");
            tick(now + DURATION_MS);
            if (signal.isValid() || !plugin.mobs().canSee(walker, smiler))
                throw new IllegalStateException("Brume ou balise persistante");
            start(at, now + DURATION_MS);
            signal = clouds.getFirst().beacon;
            clear();
            if (signal.isValid() || stunned(smiler) || Math.abs(speed.getValue() - initial) > .0001 || obscured(walker, smiler))
                throw new IllegalStateException("Éblouissement persistant à l’arrêt");
            return "Vue coupée 12 s, Souriant seul immobilisé 3 s, vitesse restaurée et balise retirée";
        } finally {
            clear();
            for (Mob mob : new Mob[]{walker, smiler}) if (mob != null) {
                plugin.mobs().forget(mob.getUniqueId());
                mob.remove();
            }
        }
    }
}
