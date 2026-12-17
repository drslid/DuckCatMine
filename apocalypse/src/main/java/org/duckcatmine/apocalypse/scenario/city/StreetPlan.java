package org.duckcatmine.apocalypse.scenario.city;

import static org.duckcatmine.apocalypse.scenario.city.CityLayout.CELL;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.CITY_EDGE;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * Street plan 1. One immutable raster per city, shared by chunk writers, the GPS, parking and driving.
 * The old parcel coordinates still locate buildings, not every boundary has to be a road.
 */
final class StreetPlan {
    enum Surface {
        LOT, VERGE, PATH, WALK, CURB, LOCAL, AVENUE, LINE, ZEBRA, RIM, ISLAND, CENTRE;
        boolean drive() { return this == LOCAL || this == AVENUE || this == LINE || this == ZEBRA; }
        boolean street() { return drive() || this == CURB || this == WALK; }
    }

    private static final Surface[] SURFACES = Surface.values();
    private static final int LIMIT = CITY_EDGE + CityLayout.ROAD_HALF;
    private static final int SIZE = 2 * LIMIT + 1;
    private final byte[] surface = new byte[SIZE * SIZE];

    StreetPlan(long seed) {
        // Keep the country approaches, station platforms and long migration corridors straight.
        for (int line = -CITY_EDGE + CELL; line < CITY_EDGE; line += CELL) {
            for (boolean east : new boolean[]{true, false}) {
                if (!through(east, line)) continue;
                for (int a = -LIMIT; a <= LIMIT; a++) for (int b = -5; b <= 5; b++) {
                    Surface type = switch (Math.abs(b)) {
                        case 5 -> Surface.WALK;
                        case 4 -> Surface.CURB;
                        default -> b == 0 && Math.floorMod(a, 7) < 4 ? Surface.LINE : Surface.AVENUE;
                    };
                    put(east ? a : line + b, east ? line + b : a, type);
                }
            }
        }

        // Old belt road and its four approaches. Control points skirt the civic lots and the M1 staircases.
        route(-216,-168, -133,-224, -25,-239, 106,-223, 216,-168, 237,-67, 245,34, 216,120,
                121,172, 12,202, -113,214, -216,168, -263,78, -270,-36, -248,-120, -216,-168);
        route(-408,-515, -354,-430, -292,-354, -233,-272, -216,-168);
        route(380,-464, 350,-407, 331,-343, 304,-252, 216,-168);
        route(-521,307, -439,284, -383,211, -303,187, -216,168);
        route(216,120, 293,151, 383,226, 426,343, 502,456);
        // Diagonal links into the dense centre and slower roads skirting the outer fields.
        route(-216,-168, -141,-111, -71,-76, -24,-24);
        route(-216,168, -142,151, -65,130, 24,72);
        route(216,120, 177,73, 100,-6, 24,-24);
        route(-408,-515, -518,-399, -505,-221, -560,-63, -566,22, -498,114, -521,307,
                -408,452, -218,510, -68,481, 89,515, 231,496, 361,532, 502,456, 484,236,
                535,100, 565,15, 551,-114, 527,-290, 463,-411, 380,-464, 264,-503, 132,-538,
                -25,-491, -147,-531, -254,-492, -408,-515);

        neighbourhoods(seed);
        for (int[] p : new int[][]{{-216,-168}, {216,-168}, {-216,168}, {216,120}}) circle(p[0], p[1]);
        // Continue a pavement through a verge or a missing road. Never cut into a real lane.
        for (var stop : StreetAtlas.ENTRIES) {
            var frame = Metro.frame(null, stop);
            for (int u = -13; u <= 11; u++) for (int v = 4; v <= 5; v++) {
                put(frame.worldX(u, v), frame.worldZ(u, v), Surface.WALK);
            }
        }
    }

    static boolean through(boolean east, int line) {
        return east ? line == -360 || line == Metro.Z || line == 24 || line == 264
                    : line == -168 || line == 24 || line == 264;
    }

    Surface at(int x, int z) {
        return CityLayout.urban(x, z) ? SURFACES[surface[(z + LIMIT) * SIZE + x + LIMIT]] : Surface.LOT;
    }

    private void put(int x, int z, Surface type) {
        if (!CityLayout.urban(x, z)) return;
        int i = (z + LIMIT) * SIZE + x + LIMIT;
        if (surface[i] < type.ordinal()) surface[i] = (byte) type.ordinal();
    }

    /** Overlapping discs spaced at most one block apart keep the same pavement width through bends. */
    private void route(int... points) {
        double travelled = 0;
        int last = points.length - 2;
        boolean loop = points[0] == points[last] && points[1] == points[last+1];
        for (int i = 0; i + 3 < points.length; i += 2) {
            int before = i == 0 ? (loop ? last - 2 : 0) : i - 2;
            int after = i + 2 == last ? (loop ? 2 : last) : i + 4;
            double x = points[i], z = points[i + 1];
            int steps = (int) Math.ceil(2 * Math.hypot(points[i+2] - x, points[i+3] - z));
            for (int k = 1; k <= steps; k++) {
                double t = (double) k / steps;
                double nx = spline(points[before], points[i], points[i+2], points[after], t);
                double nz = spline(points[before+1], points[i+1], points[i+3], points[after+1], t);
                travelled += Math.hypot(nx - x, nz - z);
                x = nx;
                z = nz;
                int cx = (int) Math.round(x), cz = (int) Math.round(z);
                for (int u = cx - 5; u <= cx + 5; u++) for (int v = cz - 5; v <= cz + 5; v++) {
                    double d = (u - x) * (u - x) + (v - z) * (v - z);
                    if (d <= 30.25) put(u, v, d <= 12.25 ? Surface.AVENUE : d <= 20.25 ? Surface.CURB : Surface.WALK);
                }
                if ((int) travelled % 7 < 3) put(cx, cz, Surface.LINE);
            }
        }
    }

    // Uniform Catmull-Rom interpolation passes through each junction, with matching tangents between spans.
    private static double spline(double a, double b, double c, double d, double t) {
        return b + .5 * t * (c - a + t * (2*a - 5*b + 4*c - d + t * (3*b - a - 3*c + d)));
    }

    private void circle(int x, int z) {
        for (int i = -11; i <= 11; i++) for (int j = -11; j <= 11; j++) {
            int d = i*i + j*j;
            if (d <= 90) surface[(z+j+LIMIT)*SIZE+x+i+LIMIT] = (byte)
                    (d == 0 ? Surface.CENTRE : d <= 9 ? Surface.ISLAND : d <= 16 ? Surface.RIM : Surface.AVENUE).ordinal();
            else if (d <= 132) put(x+i, z+j, Surface.WALK);
        }
    }

    private record Link(int x, int z, boolean east, long key) {
        int endX() { return east ? x + CELL : x; }
        int endZ() { return east ? z : z + CELL; }
    }

    /** Connect each inhabited junction to an artery, then add more loops downtown than in the suburbs. */
    private void neighbourhoods(long seed) {
        int n = CITY_EDGE * 2 / CELL + 1;
        int[] component = new int[n * n];
        var links = new ArrayList<Link>();
        int[] arms = new int[n * n];
        for (int z = -CITY_EDGE + CELL; z < CITY_EDGE; z += CELL) {
            for (int x = -CITY_EDGE + CELL; x < CITY_EDGE; x += CELL) {
                int id = node(x, z, n);
                component[id] = at(x, z).drive() ? 0 : id;
                for (boolean east : new boolean[]{true, false}) {
                    if (through(east, east ? z : x)) continue;
                    Link link = new Link(x, z, east, CityLayout.mix(seed ^ (east ? 0x5E18L : 0x810FL), x, z));
                    if (link.endX() >= CITY_EDGE || link.endZ() >= CITY_EDGE) continue;
                    if (Math.hypot(x, z) > 540 || Math.hypot(link.endX(), link.endZ()) > 540) continue;
                    links.add(link);
                }
            }
        }
        links.sort(Comparator.comparingLong(Link::key));
        for (Link link : links) {
            int a = root(component, node(link.x, link.z, n));
            int b = root(component, node(link.endX(), link.endZ(), n));
            boolean central = Math.hypot(link.x, link.z) < 215;
            boolean road = a != b || Math.floorMod(link.key, 100) < (central ? 50 : 14);
            component[Math.max(a, b)] = Math.min(a, b);
            if (road) {
                arms[node(link.x, link.z, n)] |= link.east ? 1 : 2;
                arms[node(link.endX(), link.endZ(), n)] |= link.east ? 4 : 8;
            }
            local(link, road);
        }
        for (int id = 0; id < arms.length; id++) {
            if (arms[id] != 0) corner(id % n * CELL - CITY_EDGE, id / n * CELL - CITY_EDGE, arms[id]);
        }
        // No zebra stripes at phantom crossings. Only mark an avenue where a real side street joins.
        for (Link link : links) {
            crossing(link, false);
            crossing(link, true);
        }
    }

    private static int node(int x, int z, int n) {
        return (z + CITY_EDGE) / CELL * n + (x + CITY_EDGE) / CELL;
    }

    private static int root(int[] set, int id) {
        while (id != set[id]) id = set[id];
        return id;
    }

    private void local(Link link, boolean road) {
        int bow = (link.key & 1) == 0 ? -1 : 1;
        boolean path = !road && (link.key & 14) < 10;
        for (int step = 0; step <= CELL; step++) {
            int offset = (int) Math.round(bow * (road ? 1 : 2) * Math.sin(Math.PI * step / CELL));
            for (int b = -5; b <= 5; b++) {
                int side = Math.abs(b - offset);
                Surface type = Surface.VERGE;
                if (road && side <= 4) type = side <= 2 ? Surface.LOCAL : side == 3 ? Surface.CURB : Surface.WALK;
                if (path && side <= 1) type = Surface.PATH;
                put(link.x + (link.east ? step : b), link.z + (link.east ? b : step), type);
            }
        }
    }

    /** Round a two-arm bend within the public strip. A single arm ends in a turning head. */
    private void corner(int x, int z, int arms) {
        if (through(true, z) || through(false, x)) return;
        int east = (arms & 1) != 0 ? 1 : -1;
        int south = (arms & 2) != 0 ? 1 : -1;
        boolean bulb = Integer.bitCount(arms) == 1;
        if (!bulb && (Integer.bitCount(arms) != 2 || arms == 5 || arms == 10)) return;
        // Don't reshape a junction with a diagonal boulevard.
        for (int dx = -11; dx <= 11; dx++) for (int dz = -11; dz <= 11; dz++)
            if (at(x+dx, z+dz).ordinal() >= Surface.AVENUE.ordinal()) return;
        for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
            int u = dx * east, v = dz * south;
            int i = (z+dz+LIMIT)*SIZE+x+dx+LIMIT;
            if (bulb) {
                if (dx*dx + dz*dz <= 20) put(x+dx, z+dz, Surface.LOCAL);
            } else if (u >= -4 && v >= -4 && (u <= 5 || v <= 5)) {
                double d = Math.abs(Math.hypot(u - 9, v - 9) - 9);
                if (d < 4.5) put(x+dx, z+dz, d < 2.5 ? Surface.LOCAL : d < 3.5 ? Surface.CURB : Surface.WALK);
                else if (surface[i] >= Surface.WALK.ordinal()) surface[i] = (byte) Surface.VERGE.ordinal();
            }
        }
    }

    private void crossing(Link link, boolean end) {
        int x = end ? link.endX() : link.x, z = end ? link.endZ() : link.z;
        if (!through(!link.east, link.east ? x : z)) return;
        int sign = end ? -1 : 1;
        if (!at(x + (link.east ? sign * 9 : 0), z + (link.east ? 0 : sign * 9)).drive()) return;
        for (int side : new int[]{-1, 1}) for (int i = -3; i <= 3; i += 2) for (int k = 6; k <= 8; k++) {
            int u = x + (link.east ? i : side * k), v = z + (link.east ? side * k : i);
            put(u, v, Surface.ZEBRA);
        }
    }

    /** Only new parcels can yield space to a diagonal. Never clip a building halfway through. */
    boolean intersects(CityLayout.Placement p) {
        for (int x = p.minX(); x <= p.maxX(); x++) for (int z = p.minZ(); z <= p.maxZ(); z++)
            if (at(x, z) != Surface.LOT) return true;
        return false;
    }
}
