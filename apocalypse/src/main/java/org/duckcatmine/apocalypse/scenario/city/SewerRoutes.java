package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.CELL;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

/** Patrols use the dry centre of a collector. The finish is a fixed section of pipe beyond the crossing. */
public final class SewerRoutes {
    private SewerRoutes() {}

    public record Route(int x, int z, int dx, int dz, int endX, int endZ) {
        public int x(int step) { return x + dx * step; }
        public int z(int step) { return z + dz * step; }
    }

    /** Bounded plan lookup. No world access, including for a tunnel not generated yet. */
    public static List<Route> lanes(CityLayout city, int x, int y, int z, int min, int max) {
        var routes = new ArrayList<Route>();
        if (min >= max || y < SUBLEVEL_Y || y > SUBLEVEL_Y + 2 || !city.inSewer(x, y, z)) return routes;
        for (var run : city.sewers().runs()) {
            int side = run.east() ? run.z() - z : run.x() - x;
            if (Math.abs(side) > 8) continue; // Include pump rooms, blind side passages and shaft landings.
            int along = run.east() ? x - run.x() : z - run.z();
            int direction = Integer.signum(along);
            if (Math.abs(along) + 24 < min || Math.abs(along) - 24 >= max) continue;
            // Keep space for three distinct feet. Never start under a shaft, in an ambush or on metro stairs.
            for (int d = min + 5; d < max; d++) {
                int a = along - direction * d;
                if (a < run.start() || a > run.end()) continue;
                if (!clear(run, a) || !clear(run, a + direction * 2) || !clear(run, a + direction * 4)) continue;
                int finish = Math.clamp(CityLayout.cellOf(run.east() ? x : z) * CELL + direction * CELL,
                        -SewerGrid.EDGE + 2, SewerGrid.EDGE - 2);
                routes.add(new Route(run.wx(a, 0), run.wz(a, 0),
                        run.east() ? direction : 0, run.east() ? 0 : direction,
                        run.east() ? finish : run.x(), run.east() ? run.z() : finish));
                break;
            }
        }
        return routes;
    }

    private static boolean clear(SewerGrid.Run run, int a) {
        return a >= run.start() && a <= run.end() && !run.exit(a)
                && (!(run.crossing() || (run.seed() & 3) == 0) || Math.abs(a) > 4)
                && (run.link() == null || Math.abs(run.x() + a - run.link().x()) > 4);
    }
}
