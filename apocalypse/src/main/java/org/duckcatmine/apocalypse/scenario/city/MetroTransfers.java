package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.generator.LimitedRegion;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

/** Extend the existing three-wide pedestrian underpasses, below the track beds and station furniture. */
final class MetroTransfers {
    private static final int Y = Metro.UNDERPASS;
    private static final List<Passage> PASSAGES = MetroNetwork.ALL_TRANSFERS.stream()
            .map(t -> new Passage(t.from(), t.to())).toList();

    private MetroTransfers() {}

    // Always north to south, or west to east. The local +v of a vertical platform points west.
    record Passage(Stop from, Stop to) {
        Passage {
            if (from.vertical() != to.vertical() || (from.vertical()
                    ? from.z() != to.z() || from.x() >= to.x()
                    : from.x() != to.x() || from.z() >= to.z()))
                throw new IllegalArgumentException("Correspondance désaxée " + from + " / " + to);
        }

        int x(int step, int side) { return from.x() + (from.vertical() ? step : side - 12); }
        int z(int step, int side) { return from.z() + (from.vertical() ? side - 12 : step); }
        int start() { return from.vertical() ? 6 : 7; }
        int end() { return (from.vertical() ? to.x() - from.x() - 7 : to.z() - from.z() - 6); }

        void render(Canvas out) {
            int a = start(), b = end();
            if (out instanceof ChunkCanvas c && !c.touches(x(a, -2), z(a, -2), x(b, 2), z(b, 2))) return;
            var first = B.of(MetroNetwork.concrete(from.line()));
            var last = B.of(MetroNetwork.concrete(to.line()));
            var lamp = B.of(Material.SEA_LANTERN);
            out.fill(x(a, -2), Y, z(a, -2), x(b, 2), Y + 4, z(b, 2), B.of(Material.SMOOTH_QUARTZ));
            out.fill(x(a, -1), Y + 1, z(a, -1), x(b, 1), Y + 3, z(b, 1), B.AIR);
            for (int side : new int[]{-1, 1}) {
                var stripe = side < 0 ? first : last;
                out.fill(x(a, side), Y, z(a, side), x(b, side), Y, z(b, side), stripe);
                out.fill(x(a, 2 * side), Y + 2, z(a, 2 * side), x(b, 2 * side), Y + 2, z(b, 2 * side), stripe);
            }
            for (int i = a; i <= b; i += 6) out.set(x(i, 0), Y + 4, z(i, 0), lamp);
            // Hanging from a lintel above head level, facing people leaving either platform.
            for (int direction : new int[]{1, -1}) {
                int i = direction > 0 ? a + 2 : b - 2;
                BlockFace face = from.vertical() ? BlockFace.WEST : BlockFace.NORTH;
                out.set(x(i + direction, 0), Y + 3, z(i + direction, 0), direction > 0 ? last : first);
                out.set(x(i, 0), Y + 3, z(i, 0), B.facing(Material.WARPED_WALL_SIGN,
                        direction > 0 ? face : face.getOppositeFace()));
            }
        }
    }

    static String connections(Stop stop) { return connections(stop,false); }

    static String connections(Stop stop,boolean regional) {
        if (stop.sharedEntry()) return stop.line().equals("M1") ? "M2" : "M1";
        return passages(regional).stream().filter(p -> p.from.equals(stop) || p.to.equals(stop))
                .map(p -> (p.from.equals(stop) ? p.to : p.from).line()).collect(Collectors.joining(" / "));
    }

    static boolean contains(int x, int z) {
        for (var p : PASSAGES) if (x >= p.x(p.start(), -1) && x <= p.x(p.end(), 1)
                && z >= p.z(p.start(), -1) && z <= p.z(p.end(), 1)) return true;
        return false;
    }

    private static List<Passage> passages(boolean regional) {
        return regional ? PASSAGES : PASSAGES.subList(0,MetroNetwork.TRANSFERS.size());
    }

    static void render(Canvas out,boolean regional) {
        for (var p : passages(regional)) p.render(out);
    }

    static void labels(LimitedRegion region, int x0, int z0, boolean regional) {
        for (var p : passages(regional)) {
            int a = p.start() + 2, b = p.end() - 2;
            CityPopulator.label(region, x0, z0, p.x(a, 0), Y + 3, p.z(a, 0), "↑ " + p.to.line(), p.to.name(), (b - a) + " m");
            CityPopulator.label(region, x0, z0, p.x(b, 0), Y + 3, p.z(b, 0), "↑ " + p.from.line(), p.from.name(), (b - a) + " m");
        }
    }
}
