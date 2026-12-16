package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.block.data.Rail;

/** One closed, ordered rail path per circuit. Used by both the chunk writer and train control. */
public final class MetroNetwork {
    public record Point(int x, int z) {}
    public record Stop(String line, String name, int x, int z, int entryX, int entryZ, boolean vertical) {
        public boolean sharedEntry() {
            return (line.equals("M1") ? M2 : M1).stream().anyMatch(s -> s.entryX == entryX && s.entryZ == entryZ);
        }
        public String accessLabel() { return (sharedEntry() ? "M1 / M2" : line) + " · " + name; }

        boolean at(int rx, int rz) {
            return vertical ? z == rz && Math.abs(rx - x) == 2 : x == rx && Math.abs(rz - z) == 2;
        }
    }
    /** Outgoing direction. On a bend the other end joins the preceding track. */
    public record Track(int x, int z, Rail.Shape shape, int dx, int dz, Stop stop) {}
    public record Route(String line, int direction, List<Track> tracks) {
        Track at(int index) { return tracks.get(Math.floorMod(index, tracks.size())); }
    }

    public static final List<Stop> M1 = Metro.STATIONS.stream()
            .map(s -> new Stop("M1", s.name(), s.x(), s.z(), s.entryX(), s.entryZ(), false)).toList();
    public static final List<Point> M2_CORNERS = List.of(
            new Point(-168, 24), new Point(-72, 24), new Point(-72, -96), new Point(72, -96),
            new Point(72, 24), new Point(264, 24), new Point(264, 264), new Point(-168, 264));
    public static final List<Stop> M2 = List.of(
            station("Atelier", -96, 24, false),
            new Stop("M2", "République", 0, -96, -10, Metro.Z + 4, false),
            station("Archives", 96, 24, false), station("Jardin Est", 264, 152, true),
            station("Verrerie", 192, 264, false), station("Gare du Sud", 48, 264, false),
            station("Marché Sud", -96, 264, false), station("Université", -168, 140, true));
    public static final List<Stop> STOPS = java.util.stream.Stream.concat(M1.stream(), M2.stream()).toList();

    public static final List<Route> ROUTES = List.of(
            circuit("M1", 0, M1, List.of(new Point(-Metro.END, Metro.track(1)), new Point(Metro.END, Metro.track(1)),
                    new Point(Metro.END, Metro.track(-1)), new Point(-Metro.END, Metro.track(-1)))),
            circuit("M2", 1, M2, offset(M2_CORNERS)), circuit("M2", -1, M2, offset(M2_CORNERS.reversed())));
    private static final Map<Point, Track> TRACKS = index();

    private MetroNetwork() {}

    public static Track track(int x, int z) { return TRACKS.get(new Point(x, z)); }

    /** Nearest scheduled train in motion, or null. No rendered cart, loaded chunk or ticket required. */
    public static Track passingTrain(int x, int z, long tick, int radius) {
        if (radius < 0) return null;
        Track nearest = null;
        double limit = (double) radius * radius;
        for (var line : MetroTimetable.LINES) for (var run : line.runs) {
            var state = run.at(tick);
            if (state.stopped()) continue;
            var track = line.route.at((int) Math.round(state.position()));
            double dx = track.x() - (double) x, dz = track.z() - (double) z;
            double distance = dx * dx + dz * dz;
            if (distance > limit) continue;
            nearest = track;
            limit = distance;
        }
        return nearest;
    }

    private static Stop station(String name, int x, int z, boolean vertical) {
        return new Stop("M2", name, x, z, x - (vertical ? 4 : 10), z + (vertical ? -10 : 4), vertical);
    }

    private static Map<Point, Track> index() {
        var index = new HashMap<Point, Track>();
        for (Route route : ROUTES) for (Track t : route.tracks) {
            if (index.put(new Point(t.x, t.z), t) != null) throw new IllegalStateException("Voies superposées " + t);
        }
        return Map.copyOf(index);
    }

    // Shift both perpendicular segments at every corner, so both rails stay two blocks off the centreline.
    private static List<Point> offset(List<Point> centre) {
        var result = new ArrayList<Point>();
        for (int i = 0; i < centre.size(); i++) {
            Point a = centre.get(Math.floorMod(i - 1, centre.size())), b = centre.get(i), c = centre.get((i + 1) % centre.size());
            result.add(new Point(b.x - 2 * Integer.signum(c.z - a.z), b.z + 2 * Integer.signum(c.x - a.x)));
        }
        return result;
    }

    private static Route circuit(String line, int direction, List<Stop> stops, List<Point> corners) {
        var points = new ArrayList<Point>();
        for (int i = 0; i < corners.size(); i++) {
            Point p = corners.get(i), end = corners.get((i + 1) % corners.size());
            int dx = Integer.signum(end.x - p.x), dz = Integer.signum(end.z - p.z);
            if (Math.abs(dx) + Math.abs(dz) != 1) throw new IllegalArgumentException("Segment de métro invalide");
            for (; !p.equals(end); p = new Point(p.x + dx, p.z + dz)) points.add(p);
        }
        var tracks = new ArrayList<Track>();
        for (int i = 0; i < points.size(); i++) {
            Point a = points.get(Math.floorMod(i - 1, points.size())), b = points.get(i), c = points.get((i + 1) % points.size());
            Stop stop = stops.stream().filter(s -> s.at(b.x, b.z)).findFirst().orElse(null);
            tracks.add(new Track(b.x, b.z, shape(a, b, c), c.x - b.x, c.z - b.z, stop));
        }
        return new Route(line, direction, List.copyOf(tracks));
    }

    private static Rail.Shape shape(Point a, Point b, Point c) {
        if (a.x == c.x) return Rail.Shape.NORTH_SOUTH;
        if (a.z == c.z) return Rail.Shape.EAST_WEST;
        boolean north = a.z < b.z || c.z < b.z;
        boolean west = a.x < b.x || c.x < b.x;
        if (north) return west ? Rail.Shape.NORTH_WEST : Rail.Shape.NORTH_EAST;
        return west ? Rail.Shape.SOUTH_WEST : Rail.Shape.SOUTH_EAST;
    }
}
