package org.duckcatmine.apocalypse.radar;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.Terrain;

/** Main-thread cache of public surfaces. No entities, container contents, buried rooms or chunk tickets. */
final class GpsTerrain {
    static final int UNKNOWN = 0x0C1C24, WALL = 0x182732, STREET = 0x243440, RAIL = 0xA7BEC4;
    static final int CURB = 0x54676B, FOOTPATH = 0xA57758, GREEN = 0x385F49;
    static final int FLOOR = 0x657D87, WATER = 0x335ED8, GRATE = 0x598D70;
    static final int LADDER = 0xFFF990, EXIT = 0xDAB32F;
    static final int M1 = MetroNetwork.color("M1"), M2 = MetroNetwork.color("M2"), M3 = MetroNetwork.color("M3"),
            M4 = MetroNetwork.color("M4"), M5 = MetroNetwork.color("M5");
    private static final int LOW = 0x576B7F, MID = 0x7D879E, HIGH = 0x987D79;

    static boolean roof(int color) { return color == LOW || color == MID || color == HIGH; }

    static boolean stripe(int color) {
        return color == LADDER || color == EXIT || color == WATER
                || color == M1 || color == M2 || color == M3 || color == M4 || color == M5;
    }

    enum Level {
        SURFACE(0, "Surface"), TUNNELS(CityLayout.SUBLEVEL_Y, "Galeries"), METRO(Metro.FLOOR, "Métro"),
        PASSAGE(Metro.UNDERPASS, "Passage");
        final int floor;
        final String label;
        Level(int floor, String label) { this.floor = floor; this.label = label; }

        static Level at(Location at, boolean city) {
            if (!city || Math.abs(at.getX()) > CityLayout.CITY_EDGE || Math.abs(at.getZ()) > CityLayout.CITY_EDGE
                    || at.getY() >= Terrain.CITY_Y - 1) return SURFACE;
            if (at.getBlockY() > Metro.UNDERPASS && at.getBlockY() <= Metro.UNDERPASS + 3
                    && Metro.inTunnel(at.getBlockX(), at.getBlockY(), at.getBlockZ())) return PASSAGE;
            return at.getY() <= Metro.FLOOR + 6 ? METRO : TUNNELS;
        }
    }

    private record Key(int x, int z, Level level) {}
    private record Tile(long sampled, int[] pixels) {}
    private final Map<Key, Tile> tiles = new LinkedHashMap<>(128, .75f, true);
    private World world;
    private int epoch, budget, perViewer;
    private long now;

    void begin(World current, int generation, long time, int players) {
        if (world != current || epoch != generation || time < now) tiles.clear();
        world = current;
        epoch = generation;
        now = time;
        // A shared ceiling, even when multiple survivors spread out in vehicles.
        budget = 12 + Math.min(20, players * 2);
        perViewer = Math.clamp(budget / Math.max(1, players), 1, 12);
    }

    /** Gather chunk references once, centre first, leaving unsimulated terrain dark. */
    GpsChart.Surface window(Location at, Level level, int radius, CityLayout city) {
        if (world == null || at.getWorld() != world) return (x, z) -> UNKNOWN;
        int cx = at.getBlockX() >> 4, cz = at.getBlockZ() >> 4;
        int span = Math.ceilDiv(radius, 16), size = span * 2 + 1;
        int[][] parts = new int[size * size][];
        int allowance = Math.min(perViewer, budget);
        for (int ring = 0; ring <= span; ring++) {
            for (int dz = -ring; dz <= ring; dz++) for (int dx = -ring; dx <= ring; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                int x = cx + dx, z = cz + dz;
                if (!world.isChunkLoaded(x, z)) continue;
                Key key = new Key(x, z, level);
                Tile tile = tiles.get(key);
                if (allowance > 0 && (tile == null || now - tile.sampled >= 12_000)) {
                    int[] colors = new int[256];
                    for (int i = 0; i < 256; i++)
                        colors[i] = sample(world, x * 16 + (i & 15), z * 16 + (i >> 4), level, city);
                    tile = new Tile(now, colors);
                    if (tiles.size() >= 1024 && !tiles.containsKey(key)) tiles.remove(tiles.keySet().iterator().next());
                    tiles.put(key, tile);
                    budget--;
                    allowance--;
                }
                if (tile != null) parts[(dz + span) * size + dx + span] = tile.pixels;
            }
        }
        return (x, z) -> {
            int dx = (x >> 4) - cx + span, dz = (z >> 4) - cz + span;
            if (dx < 0 || dz < 0 || dx >= size || dz >= size) return UNKNOWN;
            int[] tile = parts[dz * size + dx];
            return tile == null ? UNKNOWN : tile[(z & 15) * 16 + (x & 15)];
        };
    }

    private static int sample(World world, int x, int z, Level level, CityLayout city) {
        if (level != Level.SURFACE) {
            Material feet = world.getType(x, level.floor + 1, z);
            if (feet == Material.LADDER) return LADDER;
            if (feet.name().endsWith("_STAIRS")) return 0xF9BA65;
            if (feet.isSolid() || world.getType(x, level.floor + 2, z).isSolid()) return WALL;
            int marker = undergroundMarker(feet);
            if (marker == RAIL) return railColor(x, z);
            if (marker != 0) return marker;
            // The drainage channel and recessed rails occupy the floor itself, one below the walkway.
            Material floor = world.getType(x, level.floor, z);
            marker = undergroundMarker(floor);
            if (marker == RAIL) return railColor(x, z);
            if (marker != 0) return marker;
            return floor.isSolid() ? FLOOR : UNKNOWN;
        }
        if (city != null) {
            if (city.isStreet(x, z)) {
                if (Math.max(Math.abs(x), Math.abs(z)) > CityLayout.CITY_EDGE) return STREET;
                return paving(world.getType(x, Terrain.CITY_Y, z), false);
            }
            if (city.footpath(x, z)) return paving(world.getType(x, Terrain.CITY_Y, z), true);
        }
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
        if (y < world.getMinHeight()) return UNKNOWN;
        Material type = world.getType(x, y, z);
        return switch (type) {
            case WATER, ICE, BLUE_ICE, FROSTED_ICE -> 0x20618A;
            case GRASS_BLOCK, MOSS_BLOCK, ROOTED_DIRT, FARMLAND, PODZOL -> GREEN;
            case DIRT_PATH, GRAVEL, DIRT, COARSE_DIRT, MUD, SAND -> 0x786548;
            default -> {
                if (type.name().endsWith("_LEAVES")) yield 0x1C4939;
                int height = city == null ? 0 : y - city.groundY(x, z);
                if (height <= 2) yield 0x46555D;
                yield height >= 14 ? HIGH : height >= 8 ? MID : LOW;
            }
        };
    }

    private static int railColor(int x, int z) {
        var track = MetroNetwork.track(x, z);
        return track == null ? RAIL : MetroNetwork.color(track.line());
    }

    static int undergroundMarker(Material block) {
        return switch (block) {
            case RAIL, POWERED_RAIL, DETECTOR_RAIL -> RAIL;
            case LADDER -> LADDER;
            case YELLOW_TERRACOTTA -> EXIT;
            case WATER -> WATER;
            case ORANGE_CONCRETE -> M1;
            case CYAN_CONCRETE -> M2;
            case LIME_CONCRETE -> M3;
            case PURPLE_CONCRETE -> M4;
            case PINK_CONCRETE -> M5;
            case WAXED_WEATHERED_COPPER_GRATE, WAXED_CUT_COPPER -> GRATE;
            default -> 0;
        };
    }

    /** Read beneath tree crowns. A patch of gravel in worn asphalt is not a pedestrian shortcut. */
    static int paving(Material surface, boolean footpath) {
        return switch (surface) {
            case WHITE_CONCRETE -> 0x82979B;
            case YELLOW_CONCRETE, YELLOW_TERRACOTTA -> 0xB4995A;
            case GRASS_BLOCK, MOSS_BLOCK, ROOTED_DIRT -> GREEN;
            case STONE_BRICKS, SMOOTH_STONE, POLISHED_ANDESITE, CRACKED_STONE_BRICKS, MOSSY_STONE_BRICKS,
                    WAXED_WEATHERED_COPPER_GRATE, ANDESITE_SLAB, STONE_BRICK_SLAB, SMOOTH_STONE_SLAB ->
                    footpath ? FOOTPATH : CURB;
            default -> footpath ? FOOTPATH : STREET;
        };
    }
}
