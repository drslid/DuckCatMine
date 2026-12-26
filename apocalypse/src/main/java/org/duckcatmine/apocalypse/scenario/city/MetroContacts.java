package org.duckcatmine.apocalypse.scenario.city;

import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.entity.EntityMoveEvent;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.core.MobClearance;
import org.duckcatmine.apocalypse.scenario.city.MetroService.Car;

/** The display entities have no collision of their own. Doors admit pedestrians only. */
final class MetroContacts implements Listener {
    private final DuckCatApocalypse plugin;
    private World world;
    private List<Car> cars = List.of();

    MetroContacts(DuckCatApocalypse plugin) { this.plugin = plugin; }

    void update(World scenario, List<Car> active) {
        // The screens remain closed between trains. Only stop listening when the metro goes idle.
        if (world == null && scenario != null) plugin.getServer().getPluginManager().registerEvents(this, plugin);
        else if (world != null && scenario == null) HandlerList.unregisterAll(this);
        world = scenario;
        cars = active;
    }

    private boolean infected(Mob mob) {
        return mob.isValid() && !mob.isDead() && !mob.isInsideVehicle() && plugin.mobs().isScenarioMob(mob);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(EntityMoveEvent event) {
        if (world == null || !(event.getEntity() instanceof Mob mob) || !event.hasChangedPosition()
                || mob.getWorld() != world) return;
        Location from = event.getFrom(), to = event.getTo();
        boolean platform = MetroBarrier.level(from, to);
        if (!platform && (cars.isEmpty() || Math.min(from.getY(), to.getY()) >= MetroCar.TOP
                || Math.max(from.getY(), to.getY()) + mob.getHeight() <= MetroHull.BASE)) return;
        if (!infected(mob)) return;
        if (platform && MetroBarrier.blocks(mob, from, to)) {
            event.setCancelled(true);
            return;
        }
        for (Car car : cars) {
            var hull = MetroHull.of(car.pose, mob.getWidth(), mob.getHeight());
            if (!hull.hits(from, to) || hull.contains(from)) continue;
            // Keep the last safe position on the approach side. Do not snap a fast mob through the far wall.
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void teleport(EntityTeleportEvent event) {
        Location to = event.getTo();
        if (world == null || to == null || to.getWorld() != world
                || !(event.getEntity() instanceof Mob mob) || !infected(mob)) return;
        if (occupied(cars, mob, to) || event.getFrom().getWorld() == world
                && MetroBarrier.blocks(mob, event.getFrom(), to)) event.setCancelled(true);
    }

    private static boolean occupied(List<Car> active, Mob mob, Location at) {
        for (Car other : active)
            if (MetroHull.of(other.pose, mob.getWidth(), mob.getHeight()).contains(at)) return true;
        return false;
    }

    /** Also handle a train advancing on a stationary infected, a bend, or a car appearing nearby. */
    boolean makeRoom(Car car, List<Car> active, Set<UUID> struck) {
        double reach = Math.hypot(MetroCar.HALF_LENGTH, MetroCar.HALF_WIDTH);
        for (Mob mob : car.world.getNearbyEntitiesByType(Mob.class, car.location().add(0, 1.5, 0), reach, 1.5, reach)) {
            if (!infected(mob)) continue;
            var at = mob.getLocation();
            var hull = MetroHull.of(car.pose, mob.getWidth(), mob.getHeight());
            if (!hull.contains(at)) continue;
            // The projected width changes in bends. Compare both car poses before displacing the mob.
            var before = MetroHull.of(car.previous, mob.getWidth(), mob.getHeight());
            double damage = hull.impact(before, car.y, at);
            if (damage > 0 && at.isChunkLoaded()
                    && car.world.getBlockAt(at.getBlockX(), car.y, at.getBlockZ()).getType() == Material.RAIL
                    && struck.add(mob.getUniqueId())) {
                // Environmental damage respects normal immunity, carrier protection and death handling.
                mob.damage(damage, DamageSource.builder(DamageType.FLY_INTO_WALL).build());
                if (!infected(mob) || mob.getWorld() != car.world) continue;
                at = mob.getLocation();
                if (!hull.contains(at)) continue;
            }
            var local = car.local(at);
            int side = local.x() < 0 ? -1 : 1;
            if (displace(active, mob, hull.beside(at, side))) continue;
            // Only a mob in the middle of the rail may step to either side.
            if (Math.abs(local.x()) < .5 && displace(active, mob, hull.beside(at, -side))) continue;
            if (!displace(active, mob, hull.beyond(at))) return false;
        }
        return true;
    }

    private static boolean displace(List<Car> active, Mob mob, Location to) {
        if (occupied(active, mob, to) || !MobClearance.clear(mob, to, true)) return false;
        var velocity = mob.getVelocity();
        if (!mob.teleport(to, TeleportFlag.EntityState.RETAIN_PASSENGERS)) return false;
        mob.setVelocity(velocity.setX(0).setZ(0));
        return true;
    }
}
