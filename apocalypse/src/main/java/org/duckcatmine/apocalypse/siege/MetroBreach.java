package org.duckcatmine.apocalypse.siege;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Mob;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.Terrain;

/** One dry shaft to the last echo. No player lookups, rail crossings or chunk requests. */
public final class MetroBreach {
    private static final int ROOF = Metro.FLOOR + 5;
    private static final int RADIUS = 6;
    private final DuckCatApocalypse plugin;
    private Location entry;
    private long nextSurvey;

    public MetroBreach(DuckCatApocalypse plugin) { this.plugin = plugin; }

    static boolean underground(int x, int y, int z) {
        return y >= Metro.FLOOR && y < ROOF && Metro.inTunnel(x, y, z);
    }

    static boolean landing(int x, int z) {
        if (!Metro.inTunnel(x, Metro.FLOOR + 1, z) || Metro.entrance(x, z)) return false;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (MetroNetwork.track(x + dx, z + dz) != null) return false;
        return true;
    }

    static boolean layer(int y, Material type) {
        if (y == ROOF) return type == Material.DEEPSLATE_BRICKS;
        if (y == ROOF + 1) return type == Material.STONE_BRICKS || type == Material.STONE;
        if (y < ROOF || y > Terrain.CITY_Y) return false;
        if (y < Terrain.CITY_Y - 3) return type == Material.STONE;
        if (y < Terrain.CITY_Y) return type == Material.DIRT;
        return switch (type) {
            case GRAY_CONCRETE, WHITE_CONCRETE, YELLOW_CONCRETE, BLACK_CONCRETE,
                    SMOOTH_STONE, ANDESITE, POLISHED_ANDESITE, GRASS_BLOCK, MOSS_BLOCK, DIRT, COARSE_DIRT,
                    ROOTED_DIRT, COBBLESTONE, MOSSY_COBBLESTONE, STONE_BRICKS, CRACKED_STONE_BRICKS,
                    MOSSY_STONE_BRICKS -> true;
            default -> false;
        };
    }

    private static boolean near(Location sound, int x, int z) {
        double dx = sound.getX() - x - .5, dz = sound.getZ() - z - .5;
        return dx * dx + dz * dz <= RADIUS * RADIUS;
    }

    /** Validate the entire remaining column before removing even the top paving stone. */
    private static boolean intact(DuckCatApocalypse plugin, World world, int x, int top, int z) {
        if (top < ROOF || top > Terrain.CITY_Y || !world.isChunkLoaded(x >> 4, z >> 4) || !landing(x, z)) return false;
        if (CityLayout.of(world).inSewer(x, CityLayout.SUBLEVEL_Y + 1, z)) return false;
        switch (world.getType(x, Metro.FLOOR, z)) {
            case POLISHED_ANDESITE, SMOOTH_STONE, QUARTZ_BRICKS, DEEPSLATE_TILES -> {}
            default -> { return false; }
        }
        for (int y = Metro.FLOOR + 1; y < ROOF; y++) if (!world.getType(x, y, z).isAir()) return false;
        int roof = world.getType(x, ROOF, z).isAir() ? ROOF + 1 : ROOF;
        if (top < roof || roof == ROOF + 1 && world.getType(x, roof, z) != Material.STONE_BRICKS) return false;
        for (int y = roof; y <= top; y++) {
            Block block = world.getBlockAt(x, y, z);
            if (!layer(y, block.getType()) || !plugin.siege().canExcavate(block)) return false;
        }
        return true;
    }

    public void clear() { entry = null; nextSurvey = 0; }

    /** Stay on the same opening while the echo remains close. Below street level, never drill sideways. */
    public Location route(Mob mob, Location sound, long now) {
        int top = mob.getLocation().getBlockY() - 1;
        if (top < ROOF || top > Terrain.CITY_Y || !plugin.scenario().generatedCity() || !plugin.siege().enabled()
                || !underground(sound.getBlockX(), sound.getBlockY(), sound.getBlockZ())) {
            clear();
            return null;
        }
        if (entry != null && !near(sound, entry.getBlockX(), entry.getBlockZ())) clear();
        if (entry != null || !mob.isOnGround() || now < nextSurvey
                || Math.hypot(mob.getX() - sound.getX(), mob.getZ() - sound.getZ()) > 10) return entry;
        nextSurvey = now + 1000;
        int range = top == Terrain.CITY_Y ? RADIUS : 0;
        int sx = range == 0 ? mob.getLocation().getBlockX() : sound.getBlockX();
        int sz = range == 0 ? mob.getLocation().getBlockZ() : sound.getBlockZ();
        World world = mob.getWorld();
        for (int r = 0; r <= range; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            int x = sx + dx, z = sz + dz;
            if (!near(sound, x, z) || !world.isChunkLoaded(x >> 4, z >> 4)
                    || !world.getType(x, top + 1, z).isAir() || !world.getType(x, top + 2, z).isAir()
                    || !world.getType(x, top + 3, z).isAir() || !intact(plugin, world, x, top, z)) continue;
            entry = new Location(world, x + .5, top + 1, z + .5);
            return entry;
        }
        return null;
    }

    public static boolean aligned(Mob mob, Location entry) {
        double margin = (1 - mob.getWidth()) / 2;
        return Math.abs(mob.getX() - entry.getX()) < margin && Math.abs(mob.getZ() - entry.getZ()) < margin;
    }

    /** Recheck after EntityChangeBlockEvent. Never authorize a block from a cached route alone. */
    static Block floor(DuckCatApocalypse plugin, Mob mob, Location sound) {
        var here = mob.getLocation();
        int x = here.getBlockX(), y = here.getBlockY() - 1, z = here.getBlockZ();
        if (!mob.isOnGround() || !plugin.scenario().generatedCity()
                || !underground(sound.getBlockX(), sound.getBlockY(), sound.getBlockZ()) || !near(sound, x, z)
                || !aligned(mob, new Location(here.getWorld(), x + .5, y + 1, z + .5))
                || !intact(plugin, mob.getWorld(), x, y, z)) return null;
        return mob.getWorld().getBlockAt(x, y, z);
    }
}
