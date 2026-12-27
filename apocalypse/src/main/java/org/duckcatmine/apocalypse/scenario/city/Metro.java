package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Rail;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;

/** Metro infrastructure. All coordinates are world coordinates. Rendering is clipped, deterministic and generation-only. */
public final class Metro {
    public static final int FLOOR = 44;
    public static final int UNDERPASS = FLOOR - 5;
    static final int TRANSFER_Z = -96;
    public static final int Z = -120;
    public static final int END = 495;
    public static final int LINK = 72;
    static final int LINK_Z = -3 * CityLayout.CELL + 2;
    static final int LANDING_Z = LINK_Z + CityLayout.SUBLEVEL_Y - FLOOR;
    private static final int OPEN_TREADS = 4;
    public record Station(String name, int x, int z) {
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
        return entranceOffset(x, z) != Integer.MIN_VALUE;
    }

    /** Street generation tests every column. Only allocate a tile for chunks containing steps. */
    private static final class Entrances {
        static final int EDGE = Math.ceilDiv(CityLayout.CITY_EDGE + CityLayout.ROAD_HALF, 16);
        static final int SIDE = 2 * EDGE + 1;
        static final byte[][] STEPS = steps();

        static int index(int x, int z) { return ((z >> 4) + EDGE) * SIDE + (x >> 4) + EDGE; }

        private static byte[][] steps() {
            var result = new byte[SIDE * SIDE][];
            for (var s : StreetAtlas.ENTRIES) {
                var f = frame(null, s);
                for (int u = -13; u <= 11; u++) for (int v = 4; v <= 5; v++) {
                    int x = f.worldX(u, v), z = f.worldZ(u, v), i = index(x, z);
                    if (result[i] == null) result[i] = new byte[256];
                    result[i][(z & 15) * 16 + (x & 15)] = (byte) (u + 14);
                }
            }
            return result;
        }
    }

    /** Zero is the first tread. Offsets -3 through 21 include the pavement margin. */
    private static int entranceOffset(int x, int z) {
        if (x < -CityLayout.CITY_EDGE || x > CityLayout.CITY_EDGE || z < -CityLayout.CITY_EDGE || z > CityLayout.CITY_EDGE) return Integer.MIN_VALUE;
        var tile = Entrances.STEPS[Entrances.index(x, z)];
        int value = tile == null ? 0 : tile[(z & 15) * 16 + (x & 15)];
        return value == 0 ? Integer.MIN_VALUE : value - 4;
    }

    /** The sign, glass canopy and first open steps are still part of the street. */
    public static boolean outdoorEntrance(int x, int y, int z) {
        int street = Terrain.CITY_Y;
        if (y <= street - OPEN_TREADS || y > street + 3) return false;
        int step = entranceOffset(x, z);
        if (y > street) return step >= -2 && step <= 5;
        return step >= 0 && step < OPEN_TREADS && y >= street - step;
    }

    /** Eclipse coverage follows the actual pedestrian routes, including the low half of each stair. */
    public static boolean eclipseShelter(int x, int y, int z) {
        if (y <= UNDERPASS || y >= Terrain.CITY_Y) return false;
        // The train body and a player stepping down beside a rail can straddle the track
        // centreline at a bend. Apply the whole tunnel section at rail height as well.
        if (inTunnel(x, y == FLOOR ? FLOOR + 1 : y, z, true)) return true;
        int step = entranceOffset(x, z);
        if (step < OPEN_TREADS || step >= Terrain.CITY_Y - FLOOR) return false;
        int tread = Terrain.CITY_Y - step;
        return y >= tread && y <= tread + 3;
    }

    public static int track(int direction) { return Z + direction * 2; }

    public static boolean inTunnel(int x, int y, int z) {
        return inTunnel(x, y, z, false);
    }

    private static boolean inTunnel(int x, int y, int z, boolean includeTreads) {
        if (Math.abs(x - LINK) <= 1 && z >= LINK_Z && z <= Z - 5) {
            int floor = Math.max(FLOOR, CityLayout.SUBLEVEL_Y - (z - LINK_Z));
            return y <= floor + 3 && (y > floor || includeTreads && z < LANDING_Z && y == floor);
        }
        if (y <= UNDERPASS || y > FLOOR + 4) return false;
        if (y <= UNDERPASS + 3 && MetroTransfers.contains(x, z)) return true;
        if (y == FLOOR && MetroNetwork.track(x, z) != null) return true;
        for (var s : MetroNetwork.ALL_STOPS) {
            int u = s.vertical() ? z - s.z() : x - s.x();
            int v = s.vertical() ? s.x() - x : z - s.z();
            if (Math.abs(u) > 14 || Math.abs(v) > 7) continue;
            if (y > FLOOR) return true;
            if (u >= -13 && u <= -11 && v >= -5 && v <= 6) return y <= UNDERPASS + 3;
            if (u >= -10 && u <= -6 && (v == -4 || v == 0 || v == 6)) {
                int step = FLOOR + u + 6;
                return y <= step + 3 && (y > step || includeTreads && y == step);
            }
        }
        if (y <= FLOOR) return false;
        if (x >= 2 && x <= 4 && z >= Z + 8 && z <= TRANSFER_Z - 8) return true;
        if (recess(x, z) != null) return true;
        for (Tube tube : Tunnels.ALL) if (tube.contains(x, z)) return true;
        return false;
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

    public static boolean cache(int x, int z) {
        return MetroFurniture.marketAt(x, z) == MetroMarket.RARE;
    }

    /** Carve the union of straight runs after placing the shells. A turn must never seal the next run. */
    private record Tube(int x0, int z0, int x1, int z1) {
        boolean contains(int x, int z) {
            return x >= x0 - 4 && x <= x1 + 4 && z >= z0 - 4 && z <= z1 + 4;
        }

        boolean touches(Canvas out) {
            return !(out instanceof ChunkCanvas c) || c.touches(x0 - 5, z0 - 5, x1 + 5, z1 + 5);
        }

        void shell(Canvas out) {
            out.fill(x0 - 5, FLOOR, z0 - 5, x1 + 5, FLOOR + 5, z1 + 5, B.of(Material.DEEPSLATE_BRICKS));
            out.fill(x0 - 5, FLOOR + 3, z0 - 5, x1 + 5, FLOOR + 3, z1 + 5, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
        }

        void hollow(Canvas out) {
            out.fill(x0 - 4, FLOOR, z0 - 4, x1 + 4, FLOOR, z1 + 4, B.of(Material.DEEPSLATE_TILES));
            out.fill(x0 - 4, FLOOR + 1, z0 - 4, x1 + 4, FLOOR + 4, z1 + 4, B.AIR);
            boolean vertical = x0 == x1;
            var frame = vertical ? new Frame(out, x0, 0, 1, 1, BlockFace.EAST)
                    : new Frame(out, 0, z0, 1, 1, BlockFace.NORTH);
            int start = (vertical ? z0 : x0) + 6, end = (vertical ? z1 : x1) - 6;
            if (out instanceof ChunkCanvas c) {
                int first = vertical ? c.minZ() : c.minX();
                start = Math.max(start, first);
                end = Math.min(end, first + 15);
            }
            for (int u = start; u <= end; u++) {
                if (Math.floorMod(u, 8) != 0) continue;
                for (int v : new int[]{-4, 4})
                    frame.fill(u, FLOOR + 1, v, u, FLOOR + 4, v, B.of(Material.POLISHED_BASALT));
                frame.fill(u, FLOOR + 4, -3, u, FLOOR + 4, 3, B.of(Material.POLISHED_DEEPSLATE));
                // Two lit bays, then four dark bays.
                if (Math.floorMod(u, 48) < 16) frame.set(u, FLOOR + 4, 0, B.of(Material.SEA_LANTERN));
            }
        }
    }

    // Initialised lazily because MetroNetwork itself uses the retained M1 station list.
    private static final class Tunnels {
        static final List<Tube> CORE = tubes(false), ALL = tubes(true);

        private static List<Tube> tubes(boolean regional) {
            var tubes = new ArrayList<Tube>();
            tubes.add(new Tube(-END, Z, END, Z));
            var loops = new ArrayList<>(MetroNetwork.LOOPS);
            if (regional) loops.addAll(MetroNetwork.OUTER);
            for (var loop : loops) {
                var previous = loop.getLast();
                for (var p : loop) {
                    tubes.add(new Tube(Math.min(previous.x(), p.x()), Math.min(previous.z(), p.z()),
                            Math.max(previous.x(), p.x()), Math.max(previous.z(), p.z())));
                    previous = p;
                }
            }
            return List.copyOf(tubes);
        }
    }

    static boolean overTube(int x,int z) {
        for (var t : Tunnels.ALL)
            if (x>=t.x0-16 && x<=t.x1+16 && z>=t.z0-16 && z<=t.z1+16) return true;
        return false;
    }

    static void render(Canvas out, CityLayout city) {
        boolean regional = city.regionalMetro() && out instanceof ChunkCanvas;
        var tubes = regional ? Tunnels.ALL : Tunnels.CORE;
        boolean onLine = false;
        for (var tube : tubes) if (tube.touches(out)) {
            tube.shell(out);
            onLine = true;
        }
        if (onLine) for (var tube : tubes) if (tube.touches(out)) tube.hollow(out);

        for (var site : RECESSES) {
            if (out instanceof ChunkCanvas c && !c.touches(site.minX() - 1, site.minZ() - 1,
                    site.maxX() + 1, site.maxZ() + 1)) continue;
            int x = site.minX() + 2;
            int side = site.minZ() > Z ? 1 : -1;
            out.fill(x - 3, FLOOR, Z + side * 5, x + 3, FLOOR + 4, Z + side * 8, B.of(Material.DEEPSLATE_BRICKS));
            out.fill(x - 2, FLOOR + 1, Z + side * 5, x + 2, FLOOR + 3, Z + side * 7, B.AIR);
            out.fill(x - 2, FLOOR, Z + side * 5, x + 2, FLOOR, Z + side * 7, B.of(Material.DEEPSLATE_TILES));
            out.fill(x - 1, FLOOR + 1, Z + side * 4, x + 1, FLOOR + 3, Z + side * 4, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
            out.set(x, FLOOR + 2, Z + side * 4, B.of(Material.WAXED_COPPER_GRATE));
            out.set(x, FLOOR + 1, Z + side * 8, B.of(Material.CUT_COPPER));
        }
        for (var s : regional ? MetroNetwork.ALL_STOPS : MetroNetwork.STOPS) {
            if (out instanceof ChunkCanvas c && !c.touches(s.x() - 15, s.z() - 15, s.x() + 15, s.z() + 15)) continue;
            var frame = frame(out, s);
            station(frame, s, false);
            if (streetAccess(s)) shopSigns(out, frame, city);
        }
        if (!(out instanceof ChunkCanvas c) || c.touches(LINK - 2, LINK_Z, LINK + 2, Z - 4)) interchange(out);
        if (!(out instanceof ChunkCanvas c) || c.touches(1, Z + 7, 5, TRANSFER_Z - 7)) transfer(out);
        MetroTransfers.render(out, regional);
        if (onLine) rails(out);
    }

    /** A storefront can project over the outside landing. Keep the original facing for CityPopulator. */
    static void shopSigns(Canvas out, Frame stairs, CityLayout city) {
        for (int u = -12; u <= -10; u++) {
            int x = stairs.worldX(u, 5), z = stairs.worldZ(u, 5);
            for (var p : city.placementsAt(x, z)) {
                if (p.kind() != CityLayout.Kind.SHOP) continue;
                var shop = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                int mid = p.width() / 2;
                if (shop.worldX(mid, -1) == x && shop.worldZ(mid, -1) == z)
                    out.set(x, p.floorY() + 3, z, B.facing(Material.DARK_OAK_WALL_SIGN, p.front()));
            }
        }
    }

    /** Draw exactly the rail shapes used by train control. Keep the two channels one block below the island. */
    private static void rails(Canvas out) {
        var bed = B.of(Material.POLISHED_BLACKSTONE_BRICKS);
        var shapes = new EnumMap<Rail.Shape, Rail>(Rail.Shape.class);
        java.util.function.Consumer<MetroNetwork.Track> lay = t -> {
            Rail rail = shapes.computeIfAbsent(t.shape(), shape -> {
                Rail data = (Rail) B.of(Material.RAIL);
                data.setShape(shape);
                return data;
            });
            out.set(t.x(), FLOOR - 1, t.z(), bed);
            out.set(t.x(), FLOOR, t.z(), rail);
        };
        if (out instanceof ChunkCanvas c) {
            for (int x = c.minX(); x < c.minX() + 16; x++) for (int z = c.minZ(); z < c.minZ() + 16; z++) {
                var t = MetroNetwork.track(x, z);
                if (t != null) lay.accept(t);
            }
        } else for (var route : MetroNetwork.ROUTES) route.tracks().forEach(lay);
    }

    /** Local origin at the centre of the island, +u towards the east or south. */
    static Frame frame(Canvas out, MetroNetwork.Stop stop) {
        return new Frame(out, stop.x(), stop.z(), 1, 1, stop.vertical() ? BlockFace.EAST : BlockFace.NORTH);
    }

    static boolean streetAccess(MetroNetwork.Stop stop) {
        return !stop.regional() && (!stop.sharedEntry() || stop.line().equals("M1"));
    }

    static void station(Frame out, MetroNetwork.Stop s, boolean legacyFurniture) {
        int y = FLOOR;
        var white = B.of(Material.WHITE_CONCRETE);
        var beam = B.of(Material.POLISHED_DEEPSLATE);
        var lamp = B.of(Material.SEA_LANTERN);
        var yellow = B.of(Material.YELLOW_CONCRETE);
        boolean m1 = s.line().equals("M1");
        var accent = B.of(MetroNetwork.concrete(s.line()));
        out.fill(-15, y, -8, 15, y + 6, 8, B.of(Material.STONE_BRICKS));
        out.fill(-15, y + 1, -4, 15, y + 4, 4, B.AIR);
        out.fill(-14, y + 1, -7, 14, y + 5, 7, B.AIR);
        out.fill(-14, y, -7, 14, y, 7, B.of(Material.POLISHED_ANDESITE));
        out.fill(-14, y, 0, 14, y, 0, B.of(Material.SMOOTH_STONE));
        for (int d : new int[]{-1, 1}) {
            int wall = d * 8;
            out.fill(-14, y + 1, wall, 14, y + 4, wall, white);
            out.fill(-14, y + 3, wall, 14, y + 3, wall, accent);
            out.fill(-14, y, d, 14, y, d, yellow);
            out.fill(-14, y, d * 3, 14, y, d * 3, yellow);
            for (int u = -14; u <= 14; u += 2) {
                out.set(u, y, d * 4, B.of(Material.QUARTZ_BRICKS));
                out.set(u, y, d * 6, B.of(Material.QUARTZ_BRICKS));
            }
            for (int u = -12; u <= 12; u += 6) {
                out.fill(u, y + 1, d * 7, u, y + 5, d * 7, beam);
                out.fill(u, y + 5, -6, u, y + 5, 6, beam);
                out.fill(u, y + 5, d * 3, u, y + 5, d * 5, lamp);
            }
            // Suspend direction panels above the island, leaving both doors and the exit path clear.
            out.fill(6, y + 4, d, 6, y + 5, d, accent);
            out.set(5, y + 4, d, B.facing(Material.WARPED_WALL_SIGN, BlockFace.WEST));
            for (int u : new int[]{-2, 2}) out.set(u, y, d, accent);
        }
        if (legacyFurniture) out.fill(-10, y + 1, -7, -8, y + 1, -7, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.NORTH, false));
        out.set(0, y + 2, -6, B.facing(Material.WARPED_WALL_SIGN, BlockFace.SOUTH));
        boolean derailed = m1 && nearest(s.x()).derailed();
        if (legacyFurniture) legacyTicketOffice(out, derailed);
        boolean wreck = derailed && carriage(out, nearest(s.x()));
        if (m1 && legacyFurniture) {
            // Keep the historical M1 loot coordinates, including the overturned carriages.
            out.set(10, y, -6, B.of(Material.POLISHED_DEEPSLATE));
            if (wreck) out.set(10, y + 4, -6, B.of(Material.DEEPSLATE_BRICKS));
            else {
                out.fill(10, y + 4, -6, 10, y + 5, -6, lamp);
                out.container(10, y + 1, -6, B.facing(Material.BARREL, BlockFace.SOUTH), PlaceType.SUBLEVEL);
            }
        } else if (legacyFurniture) {
            // A second waiting room with illuminated route colours and a row of seats.
            out.fill(5, y + 1, -7, 11, y + 1, -7, B.stairs(Material.SPRUCE_STAIRS, BlockFace.NORTH, false));
            out.fill(5, y + 3, -7, 11, y + 3, -7, accent);
            out.set(8, y + 3, -7, lamp);
        }
        if (!legacyFurniture) MetroFurniture.render(out, s, wreck);
        if (s.lift()) out.set(0, y, 0, B.of(Material.BEACON));
        if (streetAccess(s)) stairs(out, s.line(), false);
        underpass(out);
    }

    private static boolean carriage(Canvas out, Station s) {
        int x = s.x + 5, z = Z - 7;
        var p = new CityLayout.Placement(CityLayout.Kind.RUIN, x, z, 7, 4, BlockFace.SOUTH,
                CityLayout.mix(1, x, z), FLOOR);
        return StructureLibrary.render("subway", p, new Frame(out, 5, -7, 7, 4, p.front()), PlaceType.SUBLEVEL);
    }

    /** Match the obsolete counter, glass and fare readers when upgrading an existing station. */
    private static void legacyTicketOffice(Frame out, boolean derailed) {
        int x = -5, y = FLOOR;
        var metal = B.of(Material.WAXED_EXPOSED_CUT_COPPER);
        var window = B.pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, true);
        out.fill(x, y + 1, -6, x + 3, y + 1, -6, metal);
        out.fill(x, y + 2, -6, x + 3, y + 3, -6, window);
        out.set(x + 1, y + 2, -6, B.AIR);
        out.fill(x + 2, y + 1, -6, x + 2, y + 2, -6, B.AIR);
        out.fill(x - 1, y + 4, -7, x + 3, y + 4, -5, B.of(Material.DARK_PRISMARINE));
        out.set(x + 1, y + 4, -5, derailed ? B.of(Material.BLACK_CONCRETE) : B.of(Material.SEA_LANTERN));
        out.set(x + 3, y + 1, -7, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.NORTH, false));
        // Damaged fare readers.
        for (int i : new int[]{0, 3}) {
            out.set(x + i, y + 1, -5, B.of(Material.IRON_BLOCK));
            out.set(x + i, y + 2, -5, B.of(i == 0 ? Material.RED_CARPET : Material.LIME_CARPET));
        }
    }

    /** The old profile is read only by the console upgrade to identify unmodified entrances. */
    static void stairs(Frame out, String line, boolean legacy) {
        var tread = B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.WEST, false);
        var support = B.of(Material.DEEPSLATE_BRICKS);
        int start = -10, street = Terrain.CITY_Y;
        for (int i = 0; i < street - FLOOR; i++) {
            int x = start + i, y = street - i;
            // The pavement already supports the four outer treads. Keep the hall below them open.
            if (y > FLOOR + 1) out.fill(x, FLOOR + 1, 4, x, y - 1, i < OPEN_TREADS ? 4 : 5, support);
            int edge = legacy && i < OPEN_TREADS ? 4 : 5;
            out.fill(x, y, 4, x, y, edge, tread);
            out.fill(x, y + 1, 4, x, y + 3, edge, B.AIR);
            if (i >= OPEN_TREADS && i <= 16) {
                out.fill(x, y + 4, 4, x, y + 4, 5, support);
                if (i % 5 == 0) {
                    if (legacy) out.set(x, y + 3, 5, B.of(Material.SEA_LANTERN));
                    else out.fill(x, y + 4, 4, x, y + 4, 5, B.of(Material.SEA_LANTERN));
                }
            }
        }
        // The yellow strip alone leaves exactly 0.60 m between the stair support and a
        // stopped carriage. Open a cross-passage under the flight, keeping the lintel.
        if (!legacy) out.fill(-4, FLOOR + 1, 4, 4, FLOOR + 3, 5, B.AIR);
        out.fill(start - 2, street, 4, start - 1, street, legacy ? 4 : 5, B.of(Material.YELLOW_CONCRETE));
        out.fill(start - 2, street + 1, 4, start - 1, street + 3, legacy ? 4 : 5, B.AIR);
        // A glass and copper canopy with an illuminated line marker.
        var colour = B.of(MetroNetwork.concrete(line));
        out.fill(start - 1, street + 4, 4, start + 5, street + 4, 5, colour);
        out.fill(start, street + 4, 4, start + 3, street + 4, 4, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
        out.fill(start, street + 4, 5, start + 3, street + 4, 5, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
        if (!legacy) {
            out.fill(start + 1, street + 4, 5, start + 2, street + 4, 5, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
            // Guard the drop for pedestrians approaching from behind the canopy.
            out.fill(start + 4, street + 1, 5, start + 4, street + 2, 5, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
            out.set(start + 4, street + 3, 5, colour);
        }
        out.fill(start + 4, street + 1, 4, start + 4, street + 3, 4, B.of(Material.POLISHED_DEEPSLATE));
        out.fill(start + 5, street + 1, 4, start + 5, street + 3, 4, B.pane(Material.IRON_BARS, true));
        out.set(start + 4, street + 3, 4, B.of(Material.SEA_LANTERN));
        out.set(start - 1, street + 4, 4, B.of(Material.SEA_LANTERN));
        out.set(start - 2, street + 4, 4, B.facing(Material.WARPED_WALL_SIGN, BlockFace.WEST));
    }

    /** Routes from the ticket hall to the island never require walking across live rails. */
    private static void underpass(Frame out) {
        int base = UNDERPASS;
        var white = B.of(Material.SMOOTH_QUARTZ);
        var light = B.of(Material.SEA_LANTERN);
        out.fill(-14, base, -6, -10, base + 4, 7, white);
        out.fill(-13, base + 1, -5, -11, base + 3, 6, B.AIR);
        out.fill(-12, base, -5, -12, base, 6, B.of(Material.YELLOW_CONCRETE));
        for (int v : new int[]{-4, 0, 6}) {
            out.set(-12, base + 4, v, light);
            for (int i = 0; i < FLOOR - base; i++) {
                int x = -6 - i, y = FLOOR - i;
                out.set(x, y - 1, v, white);
                out.set(x, y, v, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.EAST, false));
                out.fill(x, y + 1, v, x, FLOOR + 3, v, B.AIR);
            }
            out.set(-5, FLOOR, v, B.of(Material.YELLOW_CONCRETE));
            out.set(-5, FLOOR + 4, v, B.facing(Material.WARPED_WALL_SIGN, BlockFace.EAST));
            out.fill(-6, FLOOR + 4, v, -6, FLOOR + 5, v, light);
        }
    }

    /** The two République concourses share a street entrance. Keep the stairs and waiting areas intact. */
    private static void transfer(Canvas out) {
        int start = Z + 8, end = TRANSFER_Z - 8;
        out.fill(1, FLOOR, start, 5, FLOOR + 4, end, B.of(Material.QUARTZ_BRICKS));
        out.fill(2, FLOOR + 1, start, 4, FLOOR + 3, end, B.AIR);
        out.fill(2, FLOOR, start, 2, FLOOR, end, B.of(Material.ORANGE_CONCRETE));
        out.fill(4, FLOOR, start, 4, FLOOR, end, B.of(Material.CYAN_CONCRETE));
        out.fill(3, FLOOR + 4, start, 3, FLOOR + 4, end, B.of(Material.SEA_LANTERN));
        out.set(3, FLOOR + 4, start - 1, B.facing(Material.WARPED_WALL_SIGN, BlockFace.NORTH));
        out.set(3, FLOOR + 4, end + 1, B.facing(Material.WARPED_WALL_SIGN, BlockFace.SOUTH));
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
