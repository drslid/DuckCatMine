package org.duckcatmine.apocalypse.radar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** Public roads only. Planning reads the immutable street raster, never a world, entity or chunk. */
public final class RoadGuide {
    RoadGuide() {}

    public record Point(int x, int z) {
        double squared(double px, double pz) {
            double dx = x + .5 - px, dz = z + .5 - pz;
            return dx * dx + dz * dz;
        }
        double distance(double px, double pz) { return Math.sqrt(squared(px, pz)); }
    }

    private static final int STEP = 3;
    private static int extent(CityLayout city) { return city.valley() ? 7680 : city.gradedRoads() ? 3840 : 1536; }
    private static final int[] DX = {1, 0, -1, 0, 1, -1, -1, 1}, DZ = {0, 1, 0, -1, 1, 1, -1, -1};
    private static Grid cached;

    /** One shared graph for the active plan. The default border includes the four rural approaches and NEXUS. */
    private static synchronized Grid grid(CityLayout city) {
        if (cached == null || cached.city != city) cached = new Grid(city);
        return cached;
    }

    private static final class Grid {
        final CityLayout city;
        // Zero is outside the network. The search arrays are indexed by road node only.
        final int limit, width;
        final int[][] ids;
        final Point[] points;
        final byte[] exits, penalty;

        Grid(CityLayout city) {
            this.city = city;
            limit = extent(city);
            width = 2 * limit / STEP + 1;
            ids = new int[(width * width + 63) >> 6][];
            var roads = new ArrayList<Point>();
            roads.add(null);
            for (int z = -limit; z <= limit; z += STEP) for (int x = -limit; x <= limit; x += STEP) {
                if (!city.roadway(x, z)) continue;
                int cell = index(x,z);
                if (ids[cell >> 6] == null) ids[cell >> 6] = new int[64];
                ids[cell >> 6][cell & 63] = roads.size();
                roads.add(new Point(x, z));
            }
            points = roads.toArray(Point[]::new);
            exits = new byte[points.length];
            penalty = new byte[points.length];
            for (int id = 1; id < points.length; id++) {
                Point p = points[id];
                for (int d = 0; d < DX.length; d++) {
                    if (d < 4 && !city.roadway(p.x + DX[d], p.z + DZ[d])) penalty[id] = 5;
                    if (linked(p, DX[d], DZ[d])) exits[id] |= 1 << d;
                }
            }
        }

        private int id(int cell) {
            int[] page = ids[cell >> 6];
            return page == null ? 0 : page[cell & 63];
        }
        private int index(int x, int z) { return (z + limit) / STEP * width + (x + limit) / STEP; }

        // Test the whole span. Never jump a kerb, an island or a corner between two sampled points.
        private boolean linked(Point p, int dx, int dz) {
            int x = p.x, z = p.z;
            if (Math.abs(x + STEP * dx) > limit || Math.abs(z + STEP * dz) > limit) return false;
            for (int step = 0; step < STEP; step++) {
                if (dx != 0 && dz != 0 && (!city.roadway(x + dx, z) || !city.roadway(x, z + dz))) return false;
                x += dx;
                z += dz;
                if (!city.roadway(x, z)) return false;
            }
            return true;
        }

        private int nearest(int x, int z) {
            // Regional platforms can stand beyond the first 48-block parcel.
            int reach = city.valley() ? CityLayout.CELL * 2 : CityLayout.CELL;
            int best = 0, score = reach * reach;
            int cx = Math.floorDiv(x, STEP) * STEP, cz = Math.floorDiv(z, STEP) * STEP;
            for (int v = Math.max(-limit, cz - reach); v <= Math.min(limit, cz + reach); v += STEP) {
                for (int u = Math.max(-limit, cx - reach); u <= Math.min(limit, cx + reach); u += STEP) {
                    int id = id(index(u, v));
                    if (exits[id] == 0) continue;
                    int cost = (u - x) * (u - x) + (v - z) * (v - z) + penalty[id];
                    if (cost < score) { best = id; score = cost; }
                }
            }
            return best;
        }
    }

    private record Visit(int id, int cost, int estimate) {}

    /** Bounded A* for a worker thread. A failed connection leaves the ordinary compass available. */
    public static List<Point> plan(CityLayout city, int x, int z, int tx, int tz) {
        if (!inside(city, x, z) || !inside(city, tx, tz)) return List.of();
        Grid g = grid(city);
        int start = g.nearest(x, z), end = g.nearest(tx, tz);
        if (start == 0 || end == 0 || start == end) return List.of();
        var open = new PriorityQueue<>(Comparator.comparingInt(Visit::estimate)
                .thenComparingInt(Visit::cost).thenComparingInt(Visit::id));
        int[] cost = new int[g.points.length], parent = new int[g.points.length];
        Arrays.fill(cost, Integer.MAX_VALUE);
        cost[start] = 0;
        open.add(new Visit(start, 0, 0));
        Point goal = g.points[end];
        // Long interurban trips favour progress towards the goal within the existing work budget.
        // Weighted A* may choose a longer road. Every edge still passes the clearance test.
        int weight = city.valley() && goal.distance(x, z) > 2000 ? 2 : 1;
        var settled = new java.util.BitSet();
        for (int budget = 80_000; !open.isEmpty() && budget > 0; budget--) {
            Visit visit = open.remove();
            int id = visit.id;
            if (visit.cost != cost[id]) continue;
            if (weight > 1) settled.set(id);
            if (id == end) {
                var reverse = new ArrayList<Point>();
                for (int i = end; i != 0; i = parent[i]) {
                    if (reverse.size() >= (city.valley() ? 8192 : 2048)) return List.of();
                    reverse.add(g.points[i]);
                }
                return List.copyOf(reverse.reversed());
            }
            Point p = g.points[id];
            int index = g.index(p.x, p.z);
            for (int d = 0; d < DX.length; d++) {
                if ((g.exits[id] & (1 << d)) == 0) continue;
                int next = g.id(index + DX[d] + g.width * DZ[d]);
                if (settled.get(next)) continue;
                int distance = cost[id] + (d < 4 ? 10 : 14) + g.penalty[next];
                if (distance >= cost[next]) continue;
                cost[next] = distance;
                parent[next] = id;
                Point n = g.points[next];
                int a = Math.abs(n.x - goal.x) / STEP, b = Math.abs(n.z - goal.z) / STEP;
                open.add(new Visit(next, distance, distance + weight * (10 * Math.max(a, b) + 4 * Math.min(a, b))));
            }
        }
        return List.of();
    }

    private static boolean inside(CityLayout city, int x, int z) {
        int limit = extent(city);
        return x >= -limit && x <= limit && z >= -limit && z <= limit;
    }

    record Leg(List<Point> points, int first, double dx, double dz, long metres) {}

    /** Immutable result published by the worker. Remaining distances include the final walk to the pin. */
    private record Trip(CityLayout city, int x, int z, int tx, int tz, List<Point> path, double[] remaining) {
        static Trip build(CityLayout city, int x, int z, int tx, int tz) {
            List<Point> path = plan(city, x, z, tx, tz);
            double[] remaining = new double[path.size()];
            double px = tx + .5, pz = tz + .5, metres = 0;
            for (int i = path.size() - 1; i >= 0; i--) {
                Point p = path.get(i);
                remaining[i] = metres += p.distance(px, pz);
                px = p.x + .5;
                pz = p.z + .5;
            }
            return new Trip(city, x, z, tx, tz, path, remaining);
        }

        Leg leg(int first, double px, double pz) {
            if (first >= path.size() - 2) return null;
            // Use the next node too, so remaining metres don't increase when we pass a grid point.
            double metres = Math.min(path.get(first).distance(px, pz) + remaining[first],
                    path.get(first + 1).distance(px, pz) + remaining[first + 1]);
            int ahead = first;
            while (ahead < path.size() - 1) {
                var p = path.get(ahead);
                double distance = p.squared(px, pz);
                if (distance >= 9 * 9) break;
                // Look ahead on straight sections, but point at a bend instead of across the island.
                if (ahead > first && distance >= STEP * STEP) {
                    var a = path.get(ahead - 1);
                    var b = path.get(ahead + 1);
                    if (a.x + b.x != 2 * p.x || a.z + b.z != 2 * p.z) break;
                }
                ahead++;
            }
            Point p = path.get(ahead);
            return new Leg(path, first, p.x + .5 - px, p.z + .5 - pz, Math.round(metres));
        }
    }

    private volatile Trip ready;
    private volatile boolean pending;
    private long next;

    /** Main-thread view shared by the dial and map for a single survivor run. */
    Leg follow(CityLayout city, double x, double z, Gps.Pin pin, long now, Predicate<Runnable> submit) {
        int sx = (int) Math.floor(x), sz = (int) Math.floor(z);
        int tx = (int) Math.floor(x + pin.dx()), tz = (int) Math.floor(z + pin.dz());
        if (!inside(city, sx, sz) || !inside(city, tx, tz) || pin.squared() < 24 * 24) return null;
        Trip trip = ready;
        if (trip != null && trip.city == city && trip.tx == tx && trip.tz == tz) {
            int first = 0;
            double nearest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < trip.path.size(); i++) {
                double d = trip.path.get(i).squared(x, z);
                if (d < nearest) { nearest = d; first = i; }
            }
            boolean nearStart = Math.hypot(trip.x - sx, trip.z - sz) < 10;
            if (nearest <= 8 * 8 || nearStart) return trip.leg(first, x, z);
        }
        // A changed target or a missed turn invalidates the old route immediately, even while busy.
        if (!pending && now >= next) {
            pending = true;
            if (submit.test(() -> {
                try { ready = Trip.build(city, sx, sz, tx, tz); }
                finally { pending = false; }
            })) next = now + 1_000;
            else pending = false;
        }
        return null;
    }
}
