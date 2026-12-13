package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;

/** Read-only sites. Old forecourts need neither a marker block nor a renovation. */
public final class ExtractionSites {
    public static final int RADIUS = 7;
    private final DuckCatApocalypse plugin;

    public ExtractionSites(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public record Site(String label, int x, int y, int z) {
        public Location center(World world) {
            return new Location(world, x + 0.5, y, z + 0.5);
        }

        double distanceSquared(Location from) {
            double dx = from.getX() - (x + 0.5), dy = from.getY() - y, dz = from.getZ() - (z + 0.5);
            return dx * dx + dy * dy + dz * dz;
        }

        boolean accepts(Material floor) {
            if (floor == Material.WHITE_CONCRETE) return true;
            return y == Terrain.CITY_Y + 1 && (floor == Material.STONE_BRICKS
                    || floor == Material.CRACKED_STONE_BRICKS || floor == Material.MOSSY_STONE_BRICKS);
        }

        boolean overlaps(PlacedBlocks.Claim claim) {
            var building = claim.building();
            if (building != null) {
                return x + RADIUS >= building.minX() && x - RADIUS <= building.maxX()
                        && z + RADIUS >= building.minZ() && z - RADIUS <= building.maxZ();
            }
            int margin = RADIUS + PlacedBlocks.CLAIM_RADIUS;
            return Math.abs(x - claim.x()) <= margin && Math.abs(z - claim.z()) <= margin;
        }
    }

    public List<Site> all(World world) {
        if (!plugin.scenario().isScenarioWorld(world) || !(world.getGenerator() instanceof GroundZeroGenerator))
            return List.of();
        return CityLayout.of(world.getSeed()).extractionSites();
    }

    /** Unloaded sites may guide a survivor. Only a loaded and freshly checked site may host an extraction. */
    public Site nearest(Location from) {
        World world = from.getWorld();
        Site nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Site site : all(world)) {
            double distance = site.distanceSquared(from);
            if (distance < best && permitted(world, site)
                    && (!world.isChunkLoaded(site.x >> 4, site.z >> 4) || clear(world, site))) {
                best = distance;
                nearest = site;
            }
        }
        return nearest;
    }

    public Site at(Location from) {
        World world = from.getWorld();
        for (Site site : all(world)) {
            if (site.distanceSquared(from) <= 9 && available(world, site)) return site;
        }
        return null;
    }

    public boolean available(World world, Site site) {
        return site != null && all(world).contains(site) && world.isChunkLoaded(site.x >> 4, site.z >> 4)
                && permitted(world, site) && clear(world, site);
    }

    private boolean permitted(World world, Site site) {
        if (!plugin.scenario().isEnabled() || plugin.scenario().refugeArea().near(site.x, site.z, RADIUS)
                || plugin.renovator().protectedArea(world, site.x, site.z)) return false;
        var border = world.getWorldBorder();
        if (!border.isInside(site.center(world).subtract(RADIUS, 0, RADIUS))
                || !border.isInside(site.center(world).add(RADIUS, 0, RADIUS))) return false;
        for (var area : plugin.renovator().exclusions()) {
            if (area.intersects(world.getName(), site.x - RADIUS, site.z - RADIUS, site.x + RADIUS, site.z + RADIUS))
                return false;
        }
        for (var claim : plugin.placed().claims()) {
            if (world.getName().equals(claim.world()) && site.overlaps(claim)) return false;
        }
        return true;
    }

    /** Only called on a loaded chunk. WORLD_SURFACE also rejects a canopy over the beacon. */
    private boolean clear(World world, Site site) {
        var floor = world.getBlockAt(site.x, site.y - 1, site.z);
        return site.accepts(floor.getType()) && world.getHighestBlockYAt(site.x, site.z, HeightMap.WORLD_SURFACE) == site.y - 1
                && plugin.placed().get(floor) == null && !plugin.siege().hasDamage(floor);
    }

    /** Exercise the actual generator, including the four chunks meeting at each forecourt. */
    public String selfTest(World world) {
        var sites = all(world);
        if (sites.size() != 3) throw new IllegalStateException("Plan des extractions incomplet");
        var layout = CityLayout.of(world.getSeed());
        for (Site site : sites) {
            int edge = site.y == Terrain.CITY_Y + 1 ? 2 : 5;
            for (int dx : new int[]{-1, 0, 1}) for (int dz : new int[]{-1, 0, 1}) {
                if ((dx == 0) != (dz == 0)) continue;
                int x = site.x + dx * edge, z = site.z + dz * edge;
                var data = Bukkit.createChunkData(world);
                layout.generate(data, x >> 4, z >> 4);
                Material paint = dx == 0 ? Material.WHITE_CONCRETE : Material.YELLOW_CONCRETE;
                if (data.getType(x & 15, site.y - 1, z & 15) != paint
                        || !data.getType(x & 15, site.y, z & 15).isAir()
                        || !data.getType(x & 15, site.y + 1, z & 15).isAir())
                    throw new IllegalStateException("Extraction obstruée à " + x + ", " + site.y + ", " + z);
            }
        }
        return "Héliport et deux parvis dégagés, marquages vérifiés sur les limites de chunks";
    }
}
