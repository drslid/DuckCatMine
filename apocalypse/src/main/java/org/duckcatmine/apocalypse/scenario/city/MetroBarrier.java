package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import org.bukkit.Axis;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Mob;

/** Station screens continue along the rails for pedestrians. No collision blocks in the train envelope. */
final class MetroBarrier {
    private static final double BOTTOM = Metro.FLOOR - .1, TOP = Metro.FLOOR + 6;
    private static final double EDGE = MetroCabin.SIDE;
    private static final List<Span> SPANS = spans();

    private MetroBarrier() {}

    // One rectangle per straight run, overlapping at bends. Never enumerate a packet's bounding box.
    private record Span(Axis along, int lo, int hi, int line, Integer turnaround) {
        double u(Location at) { return along == Axis.X ? at.getX() : at.getZ(); }
        double v(Location at) { return (along == Axis.X ? at.getZ() : at.getX()) - line - .5; }

        boolean hit(Location from, Location to, double enter, double exit, double edge, BiPredicate<Integer, Integer> recessed) {
            double a = v(from), b = v(to);
            if (Math.min(a, b) >= edge || Math.max(a, b) <= -edge) return false;
            double start = u(from), end = u(to), mid = (lo + hi + 1) * .5, half = (hi - lo) * .5 + edge;
            if (Math.min(start, end) >= mid + half || Math.max(start, end) <= mid - half) return false;
            // A reconnect or a safety exit can start inside a screen. Allow retreat to the same side.
            if (enter == 0 && Math.abs(a) < edge && Math.abs(start - mid) < half
                    && a * b >= 0 && Math.abs(b) >= Math.abs(a)) return false;
            if (!new MetroCabin(a, start - mid).hits(new MetroCabin(b, end - mid), edge, half, enter, exit))
                return false;
            double t = a == b ? enter : Math.clamp(a / (a - b), enter, exit);
            int point = Math.clamp((int) Math.floor(start + (end - start) * t), lo, hi);
            // Only the two short extensions of M1 need a sample at the last actual rail.
            return along == Axis.X ? recessed.test(turnaround == null ? point : turnaround, line)
                    : recessed.test(line, point);
        }
    }

    private static List<Span> spans() {
        var result = new ArrayList<Span>();
        for (var route : MetroNetwork.ALL_ROUTES) {
            for (int i = 0; i < route.tracks().size();) {
                var a = route.at(i);
                do { i++; } while (i < route.tracks().size() && route.at(i).dx() == a.dx() && route.at(i).dz() == a.dz());
                var b = route.at(i);
                result.add(a.dx() != 0
                        ? new Span(Axis.X, Math.min(a.x(), b.x()), Math.max(a.x(), b.x()), a.z(), null)
                        : new Span(Axis.Z, Math.min(a.z(), b.z()), Math.max(a.z(), b.z()), a.x(), null));
            }
        }
        // Beyond both M1 turnarounds the bore extends four more blocks to the end wall.
        result.add(new Span(Axis.X, -Metro.END - 4, -Metro.END, Metro.Z, -Metro.END));
        result.add(new Span(Axis.X, Metro.END, Metro.END + 4, Metro.Z, Metro.END));
        return List.copyOf(result);
    }

    static boolean level(Location from, Location to) {
        return Math.max(from.getY(), to.getY()) >= BOTTOM && Math.min(from.getY(), to.getY()) < TOP;
    }

    static Axis hit(Location from, Location to) {
        return loadedHit(from, to, EDGE);
    }

    static double infectedEdge(double width) {
        return MetroScreens.OUTER_FACE + width * .5;
    }

    static boolean blocks(Mob mob, Location from, Location to) {
        return level(from, to) && loadedHit(from, to, infectedEdge(mob.getWidth())) != null;
    }

    private static Axis loadedHit(Location from, Location to, double edge) {
        World world = from.getWorld();
        return hit(from, to, edge, (x, z) -> world.isChunkLoaded(x >> 4, z >> 4)
                // Raised M1 tracks predate the stairs. A removed rail still leaves its recessed bed.
                && (world.getBlockAt(x, Metro.FLOOR, z).getType() == Material.RAIL
                || world.getBlockAt(x, Metro.FLOOR - 1, z).getType() == Material.POLISHED_BLACKSTONE_BRICKS));
    }

    static Axis hit(Location from, Location to, BiPredicate<Integer, Integer> recessed) {
        return hit(from, to, EDGE, recessed);
    }

    static Axis hit(Location from, Location to, double edge, BiPredicate<Integer, Integer> recessed) {
        if (!level(from, to)) return null;
        double dy = to.getY() - from.getY(), enter = 0, exit = 1;
        if (dy != 0) {
            double a = (BOTTOM - from.getY()) / dy, b = (TOP - from.getY()) / dy;
            enter = Math.max(0, Math.min(a, b));
            exit = Math.min(1, Math.max(a, b));
        }
        if (enter >= exit) return null;
        for (var span : SPANS) if (span.hit(from, to, enter, exit, edge, recessed)) return span.along();
        return null;
    }
}
