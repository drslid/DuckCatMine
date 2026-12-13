package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Rail;
import org.bukkit.block.data.type.Switch;
import org.bukkit.block.data.FaceAttachable;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;

/** M1. All coordinates are world coordinates. Rendering is clipped, deterministic and generation-only. */
public final class Metro {
    public static final int FLOOR = 44;
    public static final int Z = -120;
    public static final int END = 495;
    public static final int LINK = 72;
    static final int LINK_Z = -3 * CityLayout.CELL + 2;
    static final int LANDING_Z = LINK_Z + CityLayout.SUBLEVEL_Y - FLOOR;
    public record Station(String name, int x, int z) {
        public int switchX(int direction) { return x + direction * 4; }
        public int entryX() { return x - 10; }
        public int entryZ() { return z + 4; }
        boolean derailed() { return x == -480 || x == -96 || x == 288; }
    }

    public static final List<Station> STATIONS = List.of(
            new Station("Les Docks", -480, Z), new Station("Briqueterie", -288, Z),
            new Station("Halles", -96, Z), new Station("République", 0, Z),
            new Station("Hôpital", 144, Z), new Station("Fonderie", 288, Z), new Station("Terminus Est", 480, Z));
    public static final List<InteriorSite> RECESSES = recesses();

    private Metro() {}

    public static boolean entrance(int x, int z) {
        if (z < Z + 4 || z > Z + 5) return false;
        for (Station station : STATIONS) if (x >= station.x - 13 && x <= station.x + 11) return true;
        return false;
    }

    public static int track(int direction) { return Z + direction * 2; }

    public static boolean inTunnel(int x, int y, int z) {
        if (Math.abs(x - LINK) <= 1 && z >= LINK_Z && z <= Z - 5) {
            int floor = Math.max(FLOOR, CityLayout.SUBLEVEL_Y - (z - LINK_Z));
            return y > floor && y <= floor + 3;
        }
        if (Math.abs(x) > END || y <= FLOOR || y > FLOOR + 4 || Math.abs(z - Z) > 7) return false;
        return Math.abs(z - Z) <= 4 || Math.abs(nearest(x).x - x) <= 14 || recess(x, z) != null;
    }

    public static Station next(Station station, int direction) {
        int i = STATIONS.indexOf(station), target = i + direction;
        return i >= 0 && Math.abs(direction) == 1 && target >= 0 && target < STATIONS.size() ? STATIONS.get(target) : null;
    }

    public static Station closestEntrance(int x) {
        Station best = STATIONS.getFirst();
        for (Station s : STATIONS) if (Math.abs(s.entryX() - x) < Math.abs(best.entryX() - x)) best = s;
        return best;
    }

    public static Station nearest(int x) {
        Station best = STATIONS.getFirst();
        for (Station s : STATIONS) if (Math.abs(s.x - x) < Math.abs(best.x - x)) best = s;
        return best;
    }

    /** Blind service bays alternate sides. Trains, stairs and boarding points are never spawn sites. */
    private static List<InteriorSite> recesses() {
        var result = new ArrayList<InteriorSite>();
        for (int x = -456; x <= 456; x += 24) {
            if (Math.abs(nearest(x).x - x) <= 16 || x == LINK) continue;
            int z = Z + (Math.floorMod(x / 24, 2) == 0 ? 6 : -6);
            result.add(new InteriorSite("metro", x - 2, z - 1, x + 2, z + 1, FLOOR));
        }
        return List.copyOf(result);
    }

    public static InteriorSite recess(int x, int z) {
        if (Math.abs(z - Z) < 5 || Math.abs(z - Z) > 7 || Math.abs(x) > END) return null;
        for (var site : RECESSES) if (site.contains(x, z)) return site;
        return null;
    }

    static boolean cache(int x, int z) {
        return z == Z - 6 && nearest(x).x + 10 == x;
    }

    static void render(Canvas out) {
        int lo = -END, hi = END;
        if (out instanceof ChunkCanvas chunk) {
            if (!chunk.touches(-END - 1, LINK_Z, END + 1, Z + 9)) return;
            lo = Math.max(lo, chunk.minX());
            hi = Math.min(hi, chunk.minX() + 15);
        }
        int y = FLOOR;
        var tiles = B.of(Material.DEEPSLATE_TILES);
        var brick = B.of(Material.DEEPSLATE_BRICKS);
        var copper = B.of(Material.WAXED_WEATHERED_CUT_COPPER);
        var light = B.of(Material.SEA_LANTERN);
        out.fill(-END - 1, y, Z - 5, END + 1, y + 5, Z + 5, brick);
        out.fill(-END, y + 1, Z - 4, END, y + 4, Z + 4, B.AIR);
        out.fill(-END, y, Z - 4, END, y, Z + 4, tiles);
        for (int side : new int[]{-1, 1}) {
            out.fill(-END, y + 3, Z + 5 * side, END, y + 3, Z + 5 * side, copper);
            out.fill(-END, y, Z + side, END, y, Z + side, B.of(Material.POLISHED_DEEPSLATE));
        }
        for (int x = lo; x <= hi; x++) {
            if (Math.floorMod(x, 8) == 0) {
                for (int side : new int[]{-1, 1})
                    out.fill(x, y + 1, Z + side * 4, x, y + 4, Z + side * 4, B.of(Material.POLISHED_BASALT));
                out.fill(x, y + 4, Z - 3, x, y + 4, Z + 3, B.of(Material.POLISHED_DEEPSLATE));
                // Two lit bays, then four dark bays. The walking strip remains continuous.
                if (Math.floorMod(x, 48) < 16) out.set(x, y + 4, Z, light);
            }
        }
        for (var site : RECESSES) {
            if (site.maxX() + 1 < lo || site.minX() - 1 > hi) continue;
            int x = site.minX() + 2;
            int side = site.minZ() > Z ? 1 : -1;
            out.fill(x - 3, y, Z + side * 5, x + 3, y + 4, Z + side * 8, brick);
            out.fill(x - 2, y + 1, Z + side * 5, x + 2, y + 3, Z + side * 7, B.AIR);
            out.fill(x - 2, y, Z + side * 5, x + 2, y, Z + side * 7, tiles);
            out.fill(x - 1, y + 1, Z + side * 4, x + 1, y + 3, Z + side * 4, copper);
            out.set(x, y + 2, Z + side * 4, B.of(Material.WAXED_COPPER_GRATE));
            out.set(x, y + 1, Z + side * 8, B.of(Material.CUT_COPPER));
        }
        for (Station s : STATIONS) {
            if (s.x + 15 >= lo && s.x - 15 <= hi) station(out, s);
        }
        if (lo <= LINK + 2 && hi >= LINK - 2) interchange(out);

        Rail rail = (Rail) B.of(Material.RAIL);
        rail.setShape(Rail.Shape.EAST_WEST);
        for (int side : new int[]{-1, 1}) {
            int z = track(side);
            out.fill(-END, y, z, END, y, z, B.of(Material.POLISHED_BLACKSTONE_BRICKS));
            out.fill(-END, y + 1, z, END, y + 1, z, rail);
        }
    }

    private static void station(Canvas out, Station s) {
        int x = s.x, y = FLOOR;
        var white = B.of(Material.WHITE_CONCRETE);
        var beam = B.of(Material.POLISHED_DEEPSLATE);
        var lamp = B.of(Material.SEA_LANTERN);
        var yellow = B.of(Material.YELLOW_CONCRETE);
        out.fill(x - 15, y, Z - 8, x + 15, y + 6, Z + 8, B.of(Material.STONE_BRICKS));
        out.fill(x - 15, y + 1, Z - 4, x + 15, y + 4, Z + 4, B.AIR);
        out.fill(x - 14, y + 1, Z - 7, x + 14, y + 5, Z + 7, B.AIR);
        out.fill(x - 14, y, Z - 7, x + 14, y, Z + 7, B.of(Material.POLISHED_ANDESITE));
        for (int d : new int[]{-1, 1}) {
            var accent = B.of(d > 0 ? Material.ORANGE_CONCRETE : Material.LIGHT_BLUE_CONCRETE);
            int wall = Z + d * 8;
            out.fill(x - 14, y + 1, wall, x + 14, y + 4, wall, white);
            out.fill(x - 14, y + 3, wall, x + 14, y + 3, wall, accent);
            out.fill(x - 14, y, Z + d * 3, x + 14, y, Z + d * 3, yellow);
            for (int i = -14; i <= 14; i += 2) {
                out.set(x + i, y, Z + d * 4, B.of(Material.QUARTZ_BRICKS));
                out.set(x + i, y, Z + d * 6, B.of(Material.QUARTZ_BRICKS));
            }
            for (int i = -12; i <= 12; i += 6) {
                out.fill(x + i, y + 1, Z + d * 7, x + i, y + 5, Z + d * 7, beam);
                out.fill(x + i, y + 5, Z - 6, x + i, y + 5, Z + 6, beam);
                out.fill(x + i, y + 5, Z + d * 3, x + i, y + 5, Z + d * 5, lamp);
            }
            // Both direction controls face the central boarding island. A matching lever is mandatory.
            if (next(s, d) != null) {
                int post = s.switchX(d);
                out.fill(post, y + 1, Z, post, y + 3, Z, accent);
                out.set(post, y + 4, Z, lamp);
                Switch lever = (Switch) B.of(Material.LEVER);
                lever.setAttachedFace(FaceAttachable.AttachedFace.WALL);
                lever.setFacing(BlockFace.SOUTH);
                out.set(post, y + 1, Z + 1, lever);
                out.set(post, y + 2, Z + 1, B.facing(Material.WARPED_WALL_SIGN, BlockFace.SOUTH));
            }
        }
        // Bench, end stops, station name and a maintenance cache away from the rolling stock.
        out.fill(x - 10, y + 1, Z - 7, x - 8, y + 1, Z - 7, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.NORTH, false));
        out.set(x, y + 2, Z - 6, B.facing(Material.WARPED_WALL_SIGN, BlockFace.SOUTH));
        ticketOffice(out, s);
        // A stranded carriage replaces the maintenance bay. Keep the same loot coordinate and
        // clear signalling and boarding strips on both sides, including the approach at z-3.
        boolean wreck = s.derailed() && carriage(out, s);
        // Match the protected underground loot signature checked by SearchService on old worlds.
        out.set(x + 10, y, Z - 6, B.of(Material.POLISHED_DEEPSLATE));
        if (wreck) out.set(x + 10, y + 4, Z - 6, B.of(Material.DEEPSLATE_BRICKS));
        else {
            out.fill(x + 10, y + 4, Z - 6, x + 10, y + 5, Z - 6, lamp);
            out.container(x + 10, y + 1, Z - 6, B.facing(Material.BARREL, BlockFace.SOUTH), PlaceType.SUBLEVEL);
        }
        stairs(out, s);
    }

    private static boolean carriage(Canvas out, Station s) {
        int x = s.x + 5, z = Z - 7;
        var p = new CityLayout.Placement(CityLayout.Kind.RUIN, x, z, 7, 4, BlockFace.SOUTH,
                CityLayout.mix(1, x, z), FLOOR);
        return StructureLibrary.render("subway", p, new Frame(out, x, z, 7, 4, p.front()), PlaceType.SUBLEVEL);
    }

    private static void ticketOffice(Canvas out, Station s) {
        int x = s.x - 5, y = FLOOR;
        var metal = B.of(Material.WAXED_EXPOSED_CUT_COPPER);
        var window = B.pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, true);
        out.fill(x, y + 1, Z - 6, x + 3, y + 1, Z - 6, metal);
        out.fill(x, y + 2, Z - 6, x + 3, y + 3, Z - 6, window);
        out.set(x + 1, y + 2, Z - 6, B.AIR);
        out.fill(x + 2, y + 1, Z - 6, x + 2, y + 2, Z - 6, B.AIR);
        out.fill(x - 1, y + 4, Z - 7, x + 3, y + 4, Z - 5, B.of(Material.DARK_PRISMARINE));
        out.set(x + 1, y + 4, Z - 5, s.derailed() ? B.of(Material.BLACK_CONCRETE) : B.of(Material.SEA_LANTERN));
        out.set(x + 3, y + 1, Z - 7, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.NORTH, false));
        // Damaged fare readers. No container or redstone activation near the train controls.
        for (int i : new int[]{0, 3}) {
            out.set(x + i, y + 1, Z - 5, B.of(Material.IRON_BLOCK));
            out.set(x + i, y + 2, Z - 5, B.of(i == 0 ? Material.RED_CARPET : Material.LIME_CARPET));
        }
    }

    private static void stairs(Canvas out, Station s) {
        var tread = B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.WEST, false);
        var support = B.of(Material.DEEPSLATE_BRICKS);
        int start = s.entryX(), street = Terrain.CITY_Y;
        for (int i = 0; i < street - FLOOR; i++) {
            int x = start + i, y = street - i;
            // Keep the outside pavement passable. Widen to two lanes below its slab.
            int width = i < 4 ? 0 : 1;
            if (y > FLOOR + 1) out.fill(x, FLOOR + 1, Z + 4, x, y - 1, Z + 4 + width, support);
            out.fill(x, y, Z + 4, x, y, Z + 4 + width, tread);
            out.fill(x, y + 1, Z + 4, x, y + 3, Z + 4 + width, B.AIR);
            if (i >= 4 && i <= 16) {
                out.fill(x, y + 4, Z + 4, x, y + 4, Z + 5, support);
                if (i % 5 == 0) out.set(x, y + 3, Z + 5, B.of(Material.SEA_LANTERN));
            }
        }
        out.fill(start - 2, street, Z + 4, start - 1, street, Z + 4, B.of(Material.YELLOW_CONCRETE));
        out.fill(start - 2, street + 1, Z + 4, start - 1, street + 3, Z + 4, B.AIR);
        out.fill(start - 1, street + 4, Z + 4, start + 5, street + 4, Z + 5, B.of(Material.CYAN_CONCRETE));
        out.fill(start, street + 4, Z + 4, start + 3, street + 4, Z + 4, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
        out.fill(start + 4, street + 1, Z + 4, start + 4, street + 3, Z + 4, B.of(Material.DEEPSLATE_BRICKS));
        out.set(start + 4, street + 3, Z + 4, B.of(Material.SEA_LANTERN));
        out.set(start - 1, street + 4, Z + 4, B.of(Material.SEA_LANTERN));
        out.set(start - 2, street + 4, Z + 4, B.facing(Material.WARPED_WALL_SIGN, BlockFace.WEST));
    }

    /** Open into the existing east-west utility gallery, leaving its floor and width intact. */
    private static void interchange(Canvas out) {
        for (int i = 0; i < CityLayout.SUBLEVEL_Y - FLOOR; i++) {
            int z = LINK_Z + i, y = CityLayout.SUBLEVEL_Y - i;
            out.fill(LINK - 2, y, z, LINK + 2, y + 4, z, B.of(Material.DEEPSLATE_BRICKS));
            out.fill(LINK - 1, y, z, LINK + 1, y, z, B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.NORTH, false));
            out.fill(LINK - 1, y + 1, z, LINK + 1, y + 3, z, B.AIR);
            if (i == 6) out.set(LINK, y + 4, z, B.of(Material.SEA_LANTERN));
        }
        out.fill(LINK - 2, FLOOR, LANDING_Z, LINK + 2, FLOOR + 4, Z - 5, B.of(Material.DEEPSLATE_BRICKS));
        out.fill(LINK - 1, FLOOR + 1, LANDING_Z, LINK + 1, FLOOR + 3, Z - 4, B.AIR);
        out.fill(LINK - 1, FLOOR, LANDING_Z, LINK + 1, FLOOR, Z - 4, B.of(Material.YELLOW_CONCRETE));
    }
}
