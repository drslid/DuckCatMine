package org.duckcatmine.apocalypse.vehicles;

import io.papermc.paper.entity.TeleportFlag;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.mobs.HorrorRig;

/** Real infected hanging from the sides. Their temporary mounts never occupy a passenger seat or disable AI. */
final class VehicleClingers {
    private static final double MAX_RUNNER_SPEED = .50, MAX_JUMPER_SPEED = .70;
    private record Grip(UUID mob, UUID mount, int side, long until) {}
    private final DuckCatApocalypse plugin;
    private final Map<UUID, List<Grip>> grips = new HashMap<>();
    private final Set<UUID> attached = new HashSet<>();

    VehicleClingers(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    boolean attached(UUID mob) { return attached.contains(mob); }

    int count(Vehicle v) { return grips.getOrDefault(v.id, List.of()).size(); }

    void tick(Vehicle v, Player driver, boolean handbrake) {
        if (driver == null || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(v.world)
                || !v.world.equals(driver.getWorld()) || !plugin.horror().eligible(driver)
                || plugin.intro().playing(driver) || plugin.sessions().isTransitioning(driver)) {
            release(v);
            return;
        }
        update(v, handbrake);
    }

    private void update(Vehicle v, boolean handbrake) {
        if (handbrake || !v.engineOn || !v.model.drivable() || Math.abs(v.speed) < .05
                || plugin.scenario().refugeArea().near((int) Math.floor(v.x), (int) Math.floor(v.z), 3)) {
            release(v);
            return;
        }
        long now = plugin.clock().now();
        List<Grip> existing = grips.get(v.id);
        if (existing != null) {
            existing.removeIf(grip -> {
                if (now < grip.until() && follow(v, grip)) return false;
                detach(grip);
                return true;
            });
            if (existing.isEmpty()) grips.remove(v.id);
        }
        int limit = v.model == VehicleModel.MOTORBIKE ? 1 : 2;
        if (count(v) >= limit || v.ticks % 3 != 0 || Math.abs(v.speed) > MAX_JUMPER_SPEED) return;
        Location center = new Location(v.world, v.x, v.y + .5, v.z);
        for (Mob mob : v.world.getNearbyEntitiesByType(Mob.class, center, 2.5, 1.8, 2.5)) {
            if (!mob.isValid() || mob.isDead() || mob.isInsideVehicle() || attached(mob.getUniqueId())
                    || !plugin.mobs().canGrip(mob) || plugin.director().approaching(mob)) continue;
            int side = contact(v, plugin.mobs().archetypeOf(mob), mob.getLocation());
            if (side == 0 || grips.getOrDefault(v.id, List.of()).stream().anyMatch(g -> g.side() == side)) continue;
            Location at = anchor(v, side);
            if (!clearPath(mob, at)) continue;
            ItemDisplay mount = v.world.spawn(at, ItemDisplay.class, seat -> {
                seat.setPersistent(false);
                seat.setTeleportDuration(2);
            });
            boolean boarded = false;
            try {
                boarded = mount.addPassenger(mob);
            } finally {
                if (!boarded) mount.remove();
            }
            if (!boarded) continue;
            grips.computeIfAbsent(v.id, id -> new ArrayList<>(2))
                    .add(new Grip(mob.getUniqueId(), mount.getUniqueId(), side, now + 6000));
            attached.add(mob.getUniqueId());
            v.world.playSound(at, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 1f, .55f);
            plugin.horrorModels().play(mob, HorrorRig.Action.STRIKE);
            if (count(v) >= limit) break;
        }
    }

    /** A passing flank is reachable. Frontal hits stay under the ordinary collision rules. */
    static int contact(Vehicle v, String kind, Location mob) {
        boolean jumper = "jumper".equals(kind);
        if ((!jumper && !"runner".equals(kind)) || Math.abs(v.speed) > (jumper ? MAX_JUMPER_SPEED : MAX_RUNNER_SPEED)) return 0;
        double rad = Math.toRadians(v.yaw);
        double lateral = (mob.getX() - v.x) * Math.cos(rad) + (mob.getZ() - v.z) * Math.sin(rad);
        if (Math.abs(lateral) < v.model.halfWidth()) return 0;
        int side = lateral > 0 ? 1 : -1;
        Location at = anchor(v, side);
        if (Math.abs(mob.getY() - at.getY()) > (jumper ? 1.6 : .95)) return 0;
        return Math.hypot(mob.getX() - at.getX(), mob.getZ() - at.getZ()) <= 1.1 ? side : 0;
    }

    static Location anchor(Vehicle v, int side) {
        double rad = Math.toRadians(v.yaw), offset = side * (v.model.halfWidth() + .35);
        return new Location(v.world, v.x + Math.cos(rad) * offset, v.y + .35, v.z + Math.sin(rad) * offset,
                v.yaw + side * 90, 0);
    }

    private boolean follow(Vehicle v, Grip grip) {
        if (!(Bukkit.getEntity(grip.mount()) instanceof ItemDisplay mount) || !mount.isValid()
                || !(Bukkit.getEntity(grip.mob()) instanceof Mob mob) || !mob.isValid() || mob.isDead()
                || mob.getVehicle() != mount || !plugin.mobs().tracks(mob) || !v.world.equals(mob.getWorld())) return false;
        Location at = anchor(v, grip.side());
        if (!clearPath(mob, at) || !mount.teleport(at, TeleportFlag.EntityState.RETAIN_PASSENGERS)) return false;
        mob.setBodyYaw(at.getYaw());
        return true;
    }

    /** Check the swept volume before moving the mount. Never pull a zombie through a wall or load the next chunk. */
    private boolean clearPath(Mob mob, Location at) {
        if (mob.getLocation().distanceSquared(at) > 6.25 || !at.getWorld().getWorldBorder().isInside(at)
                || plugin.scenario().inRefuge(at) || plugin.scenario().inRefuge(mob.getLocation())) return false;
        double r = mob.getWidth() * .5;
        BoundingBox swept = new BoundingBox(at.getX() - r, at.getY(), at.getZ() - r,
                at.getX() + r, at.getY() + mob.getHeight(), at.getZ() + r).union(mob.getBoundingBox());
        for (int x = (int) Math.floor(swept.getMinX()) >> 4; x <= (int) Math.floor(swept.getMaxX()) >> 4; x++)
            for (int z = (int) Math.floor(swept.getMinZ()) >> 4; z <= (int) Math.floor(swept.getMaxZ()) >> 4; z++)
                if (!at.getWorld().isChunkLoaded(x, z)) return false;
        return !mob.wouldCollideUsing(swept);
    }

    private void detach(Grip grip) {
        attached.remove(grip.mob());
        plugin.mobs().shakenOff(grip.mob());
        if (Bukkit.getEntity(grip.mount()) instanceof ItemDisplay mount) mount.remove();
    }

    void release(Vehicle v) {
        List<Grip> removed = grips.remove(v.id);
        if (removed != null) removed.forEach(this::detach);
    }

    void clear() {
        grips.values().forEach(list -> list.forEach(this::detach));
        grips.clear();
    }

    /** Exercise both sides, a real noise, native passenger movement and release in the empty sky arena. */
    String selfTest(Location base) {
        Vehicle v = new Vehicle(UUID.randomUUID(), base.getWorld(), VehicleModel.SEDAN, Material.RED_CONCRETE,
                base.getBlockX() + .5, base.getBlockY(), base.getBlockZ() + .5, 0, 5, 100);
        v.engineOn = true;
        v.speed = .25;
        List<Mob> fixtures = new ArrayList<>();
        try {
            for (int side : new int[]{1, -1}) {
                Mob mob = plugin.mobs().spawn(side > 0 ? "runner" : "jumper", Appearance.CITIZEN, anchor(v, side));
                if (mob == null) throw new IllegalStateException("Infecté d'essai indisponible");
                fixtures.add(mob);
            }
            update(v, false);
            if (count(v) != 0) throw new IllegalStateException("Accroche sans bruit");
            Location source = base.clone();
            plugin.noise().vehicle(source, 8, null);
            source.add(20, 0, 0);
            update(v, false);
            if (count(v) != 2) throw new IllegalStateException("Accroche des deux infectés refusée");
            v.z += .5;
            update(v, false);
            for (Mob mob : fixtures) {
                if (!base.equals(plugin.mobs().searchGoal(mob)) || !(mob.getVehicle() instanceof ItemDisplay mount)
                        || mount.isPersistent() || Math.abs(mount.getZ() - v.z) > .01 || !attached(mob.getUniqueId()))
                    throw new IllegalStateException("Écho ou déplacement de l'infecté incorrect");
            }
            update(v, true);
            update(v, false);
            if (count(v) != 0 || fixtures.stream().anyMatch(m -> m.isInsideVehicle() || attached(m.getUniqueId()) || !m.hasAI()))
                throw new IllegalStateException("Décrochage incomplet au freinage");
            return "Sprinteur et Bondisseur alertés, emportés sur les flancs puis décrochés au frein à main";
        } finally {
            release(v);
            for (Mob mob : fixtures) {
                plugin.mobs().forget(mob.getUniqueId());
                mob.remove();
            }
        }
    }
}
