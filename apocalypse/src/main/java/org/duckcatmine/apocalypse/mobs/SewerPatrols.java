package org.duckcatmine.apocalypse.mobs;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.SewerRoutes.Route;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

/** Mobile groups are independent of the one-shot ambush markers. They never refill a surveyed room. */
final class SewerPatrols {
    static final int SIZE = 3;
    private static final long INTERVAL = 30_000;
    private final DuckCatApocalypse plugin;
    private final IndoorSpawns indoor;
    private final Map<UUID, Long> next = new HashMap<>();

    SewerPatrols(DuckCatApocalypse plugin, IndoorSpawns indoor) {
        this.plugin = plugin;
        this.indoor = indoor;
    }

    static int slots(int cap, int nearby, int perTick) {
        return Math.max(0, Math.min(Math.min(cap, 6) - nearby, Math.min(perTick, SIZE)));
    }

    static boolean inSewer(CityLayout city, Location here) {
        int y = here.getBlockY();
        return y >= SUBLEVEL_Y && y <= SUBLEVEL_Y + 2 && city.inSewer(here.getBlockX(), y, here.getBlockZ());
    }

    int budget(Player player, CityLayout city) {
        Location here = player.getLocation();
        var rules = plugin.settings().spawning();
        if (rules.indoorChance() <= 0 || !inSewer(city, here) || !plugin.threat().exposed(player)
                || plugin.clock().now() < next.getOrDefault(player.getUniqueId(), 0L)) return 0;
        var sector = plugin.settings().sector(city.sectorAt(here.getBlockX(), here.getBlockZ()).id());
        if (sector == null || sector.localCap() == 0) return 0;
        int nearby = 0;
        // The neighbourhood may already be full on the street. Count this floor separately under the global cap.
        for (var id : plugin.mobs().trackedIds()) {
            if (here.getWorld().getEntity(id) instanceof Mob mob && mob.isValid() && !mob.isDead()
                    && mob.getLocation().distanceSquared(here) <= 200 * 200 && inSewer(city, mob.getLocation())) nearby++;
        }
        return slots(SpawnDirector.localCap(sector, rules), nearby, rules.perTick());
    }

    void departed(Player player) {
        long now = plugin.clock().now();
        next.values().removeIf(t -> t <= now);
        next.put(player.getUniqueId(), now + INTERVAL);
    }

    Location spot(World world, CityLayout city, Route route, int step) {
        int x = route.x(step), z = route.z(step);
        if (!world.isChunkLoaded(x >> 4, z >> 4) || !city.inSewer(x, SUBLEVEL_Y + 1, z)
                || city.interiorAt(x, SUBLEVEL_Y + 1, z) != null) return null;
        var site = new CityLayout.InteriorSite("sewer", x, z, x, z, SUBLEVEL_Y);
        if (!indoor.allowed(world, site)) return null;
        Location at = indoor.spot(world, x, z, site);
        if (at == null || world.getType(x, SUBLEVEL_Y, z) != Material.POLISHED_DEEPSLATE
                || plugin.placed().get(at.getBlock().getRelative(0, -1, 0)) != null
                || plugin.placed().unreadable(at.getBlock().getRelative(0, -1, 0))
                || !world.getNearbyLivingEntities(at, .8).isEmpty()) return null;
        return at;
    }

    /** Stay underground. Use intermediate targets in the group's existing lease, never the player's location. */
    static void advance(Mob mob, Location goal, ApproachChunks.Lease lease) {
        var here = mob.getLocation();
        // Rejoin the dry centreline even if the native AI wandered sideways before the first tick.
        // Shorter steps also let an escort catch up when the next chunk is still being acquired.
        for (int step = 12; step >= 4; step -= 4) {
            double x = here.getX() + Math.clamp(goal.getX() - here.getX(), -step, step);
            double z = here.getZ() + Math.clamp(goal.getZ() - here.getZ(), -step, step);
            if (navigate(mob, new Location(mob.getWorld(), x, SUBLEVEL_Y + 1, z), lease)) return;
        }
    }

    private static boolean navigate(Mob mob, Location to, ApproachChunks.Lease lease) {
        int x = to.getBlockX(), z = to.getBlockZ();
        if (!lease.contains(x >> 4, z >> 4) || !to.isChunkLoaded()
                || !CityLayout.of(mob.getWorld()).inSewer(x, SUBLEVEL_Y + 1, z)) return false;
        if (!to.getBlock().isPassable() || !to.getBlock().getRelative(0, 1, 0).isPassable()) return false;
        var path = mob.getPathfinder().findPath(to);
        if (path == null || path.getPoints().stream().anyMatch(p -> p.getBlockY() != SUBLEVEL_Y + 1
                || !lease.contains(p.getBlockX() >> 4, p.getBlockZ() >> 4))) return false;
        return mob.getPathfinder().moveTo(path, 1);
    }
}
