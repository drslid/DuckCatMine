package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.block.data.Rail;

/** One closed, ordered rail path per circuit. Used by both the chunk writer and train control. */
public final class MetroNetwork {
    public record Point(int x, int z) {}
    public record Stop(String line, String name, int x, int z, int entryX, int entryZ, boolean vertical) {
        public boolean regional() { return line.charAt(1) >= '6'; }
        public boolean lift() { return regional() && entryX == x && entryZ == z; }
        public boolean sharedEntry() {
            return entryX == -10 && entryZ == Metro.Z + 4;
        }
        public String accessLabel() { return (sharedEntry() ? "M1 / M2" : line) + " · " + name; }

        boolean at(int rx, int rz) {
            return vertical ? z == rz && Math.abs(rx - x) == 2 : x == rx && Math.abs(rz - z) == 2;
        }
    }
    /** Outgoing direction. On a bend the other end joins the preceding track. */
    public record Track(String line, int x, int z, Rail.Shape shape, int dx, int dz, Stop stop) {}
    public record Route(String line, int direction, List<Track> tracks) {
        Track at(int index) { return tracks.get(Math.floorMod(index, tracks.size())); }
    }

    public static final List<Stop> M1 = Metro.STATIONS.stream()
            .map(s -> new Stop("M1", s.name(), s.x(), s.z(), s.entryX(), s.entryZ(), false)).toList();
    public static final List<Point> M2_CORNERS = List.of(
            new Point(-168, 24), new Point(-72, 24), new Point(-72, -96), new Point(72, -96),
            new Point(72, 24), new Point(264, 24), new Point(264, 264), new Point(-168, 264));
    public static final List<Stop> M2 = List.of(
            station("M2", "Atelier", -96, 24, false),
            new Stop("M2", "République", 0, -96, -10, Metro.Z + 4, false),
            station("M2", "Archives", 96, 24, false), station("M2", "Jardin Est", 264, 152, true),
            station("M2", "Verrerie", 192, 264, false), station("M2", "Gare du Sud", 48, 264, false),
            station("M2", "Marché Sud", -96, 264, false), station("M2", "Université", -168, 140, true));
    // Keep station mouths on the public strip of a parcel. Each loop has a pair of independent
    // tracks and an island at every stop. Turns leave the full 31-block platform envelope clear.
    public static final List<Point> M3_CORNERS = List.of(
            new Point(-552, -504), new Point(360, -504), new Point(360, -456), new Point(552, -456),
            new Point(552, -216), new Point(504, -216), new Point(504, -168), new Point(264, -168),
            new Point(264, -216), new Point(-264, -216), new Point(-264, -168), new Point(-504, -168),
            new Point(-504, -216), new Point(-552, -216));
    public static final List<Stop> M3 = List.of(
            station("M3", "Glacière", -480, -504, false), station("M3", "Les Pins", -336, -504, false),
            station("M3", "Remparts", -192, -504, false), station("M3", "Belvédère", -96, -504, false),
            station("M3", "Observatoire", 48, -504, false), station("M3", "Neiges", 192, -504, false),
            station("M3", "Fort Nord", 336, -504, false), station("M3", "Cèdres", 480, -456, false),
            station("M3", "Fourneaux", 552, -336, true), station("M3", "Aciéries", 480, -168, false),
            station("M3", "Les Forges", 288, -168, false), station("M3", "Sanatorium", 192, -216, false),
            station("M3", "Tisserands", 48, -216, false), station("M3", "Chapelle", -96, -216, false),
            station("M3", "Scierie", -288, -168, false), station("M3", "Vieux Port", -480, -168, false),
            station("M3", "Les Grues", -552, -336, true));

    public static final List<Point> M4_CORNERS = List.of(
            new Point(-504, -72), new Point(-216, -72), new Point(-216, 504), new Point(-504, 504));
    public static final List<Stop> M4 = List.of(
            station("M4", "Entrepôts", -480, -72, false), station("M4", "La Fabrique", -288, -72, false),
            station("M4", "Poste", -216, 0, true), station("M4", "Campus", -216, 140, true),
            station("M4", "Moulins", -216, 288, true), station("M4", "Les Dunes", -216, 432, true),
            station("M4", "Stade", -384, 504, false), station("M4", "Phare", -504, 436, true),
            station("M4", "Canal", -504, 288, true), station("M4", "Écluses", -504, 144, true),
            station("M4", "Bassin", -504, 48, true));

    public static final List<Point> M5_CORNERS = List.of(
            new Point(312, -72), new Point(552, -72), new Point(552, 504),
            new Point(-168, 504), new Point(-168, 360), new Point(312, 360),
            new Point(312, 216), new Point(360, 216), new Point(360, 72), new Point(312, 72));
    public static final List<Stop> M5 = List.of(
            station("M5", "Potiers", 336, -72, false), station("M5", "Levant", 480, -72, false),
            station("M5", "Vignes", 552, 48, true), station("M5", "La Plaine", 552, 192, true),
            station("M5", "Parc Est", 552, 288, true), station("M5", "Citadelle", 552, 432, true),
            station("M5", "Les Genêts", 480, 504, false), station("M5", "Salines", 336, 504, false),
            station("M5", "Littoral", 192, 504, false), station("M5", "Les Bains", 0, 504, false),
            station("M5", "Plage Ouest", -168, 432, true), station("M5", "Marché Neuf", -96, 360, false),
            station("M5", "Midi", 48, 360, false), station("M5", "Rosiers", 192, 360, false),
            station("M5", "Lavoir", 312, 288, true), station("M5", "Orangerie", 360, 152, true),
            station("M5", "Les Lilas", 312, 48, true));

    static final List<Stop> ORIGINAL = java.util.stream.Stream.concat(M1.stream(), M2.stream()).toList();
    public static final List<Stop> STOPS = java.util.stream.Stream.of(ORIGINAL, M3, M4, M5)
            .flatMap(List::stream).toList();
    public static final List<List<Point>> LOOPS = List.of(M2_CORNERS, M3_CORNERS, M4_CORNERS, M5_CORNERS);
    public static final List<Route> ROUTES = routes();

    private static List<Route> routes() {
        var routes = new ArrayList<Route>();
        routes.add(circuit("M1", 0, M1, List.of(new Point(-Metro.END, Metro.track(1)), new Point(Metro.END, Metro.track(1)),
                new Point(Metro.END, Metro.track(-1)), new Point(-Metro.END, Metro.track(-1)))));
        var lines = List.of(M2, M3, M4, M5);
        for (int i = 0; i < lines.size(); i++) {
            var stops = lines.get(i);
            var corners = LOOPS.get(i);
            String line = stops.getFirst().line();
            routes.add(circuit(line, 1, stops, offset(corners)));
            routes.add(circuit(line, -1, stops, offset(corners.reversed())));
        }
        return List.copyOf(routes);
    }

    /** Direct extensions of the underpasses. République has its own historic concourse at platform level. */
    public record Transfer(Stop from, Stop to) {}
    public static final List<Transfer> TRANSFERS = List.of(
            transfer("Vieux Port", "Les Docks"), transfer("Scierie", "Briqueterie"),
            transfer("Chapelle", "Halles"), transfer("Les Forges", "Fonderie"),
            transfer("Aciéries", "Terminus Est"), transfer("Les Docks", "Entrepôts"),
            transfer("Briqueterie", "La Fabrique"), transfer("Terminus Est", "Levant"),
            transfer("Campus", "Université"), transfer("Jardin Est", "Orangerie"),
            transfer("Gare du Sud", "Midi"), transfer("Les Dunes", "Plage Ouest"));

    private static Transfer transfer(String a, String b) {
        return new Transfer(stop(a), stop(b));
    }

    private static Stop stop(String name) {
        return STOPS.stream().filter(s -> s.name.equals(name)).findFirst().orElseThrow();
    }

    public static Material concrete(String line) {
        return switch (line) {
            case "M1" -> Material.ORANGE_CONCRETE;
            case "M2" -> Material.CYAN_CONCRETE;
            case "M3" -> Material.LIME_CONCRETE;
            case "M4" -> Material.PURPLE_CONCRETE;
            case "M5" -> Material.PINK_CONCRETE;
            case "M6" -> Material.RED_CONCRETE;
            case "M7" -> Material.BLUE_CONCRETE;
            case "M8" -> Material.YELLOW_CONCRETE;
            case "M9" -> Material.WHITE_CONCRETE;
            default -> throw new IllegalArgumentException("Ligne inconnue " + line);
        };
    }

    public static boolean isStripe(Material material) {
        return material == Material.ORANGE_CONCRETE || material == Material.CYAN_CONCRETE
                || material == Material.LIME_CONCRETE || material == Material.PURPLE_CONCRETE
                || material == Material.PINK_CONCRETE || material == Material.RED_CONCRETE
                || material == Material.BLUE_CONCRETE || material == Material.YELLOW_CONCRETE
                || material == Material.WHITE_CONCRETE;
    }

    public static int color(String line) {
        return switch (line) {
            case "M1" -> 0xffad43;
            case "M2" -> 0x37d4e5;
            case "M3" -> 0x95da52;
            case "M4" -> 0xb284ff;
            case "M5" -> 0xff82b5;
            case "M6" -> 0xff6759;
            case "M7" -> 0x589cff;
            case "M8" -> 0xffdf55;
            case "M9" -> 0xe7f4ff;
            default -> throw new IllegalArgumentException("Ligne inconnue " + line);
        };
    }
    // The first stop on each outer loop shares a surface entrance with a central line.
    public static final List<List<Point>> OUTER = List.of(
            polygon(-480,-640, 528,-640, 528,-4896, -48,-4896, -48,-760, -480,-760),
            polygon(672,480, 672,-1872, 2160,-1872, 2160,-2990, 4368,-2990,
                    4368,-816, 2064,-816, 2064,256, 1008,256, 1008,-240, 840,-240, 840,480),
            polygon(-240,672, 480,672, 480,1776, 4176,1776, 4176,4944, -2736,4944,
                    -2736,1776, -1100,1776, -1100,2304, 48,2304, 48,800, -240,800),
            polygon(-672,528, -672,-320, -912,-320, -912,256, -1152,256, -1152,-1968,
                    -1968,-1968, -1968,-900, -1584,-900, -1584,-384, -4944,-384, -4944,528));
    private static List<Point> polygon(int... coordinates) {
        var points = new ArrayList<Point>();
        for (int i=0; i<coordinates.length; i+=2) points.add(new Point(coordinates[i],coordinates[i+1]));
        return List.copyOf(points);
    }
    private static Stop hub(String line, String name, int axis) {
        var s = stop(name);
        return new Stop(line, name, s.vertical ? axis : s.x, s.vertical ? s.z : axis, s.entryX, s.entryZ, s.vertical);
    }
    private static Stop lift(String line, String name, boolean vertical) {
        var s = Valley.STOPS.stream().filter(a -> a.name().equals(name)).findFirst().orElseThrow();
        return new Stop(line, name, s.x(), s.z(), s.x(), s.z(), vertical);
    }
    public static final List<List<Stop>> EXTENSIONS = List.of(
            List.of(hub("M6","Observatoire",-640), lift("M6","Belvédère",true), lift("M6","Col Blanc",true),
                    lift("M6","Cryoparc",true), lift("M6","Nacelle",true)),
            List.of(hub("M7","La Plaine",672), lift("M7","Solstice",false), lift("M7","Chantiers",true),
                    lift("M7","Verre Noir",false), lift("M7","Arcades",true), lift("M7","Silex",true)),
            List.of(hub("M8","Les Bains",672), lift("M8","Silice",false), lift("M8","Cantera",true),
                    lift("M8","Bois Long",false), lift("M8","Roselière",true), lift("M8","Vergers",false),
                    lift("M8","Canopée",true), lift("M8","Équinoxe",true)),
            List.of(hub("M9","Écluses",-672), lift("M9","Marée",true), lift("M9","Aurore",false),
                    lift("M9","Ferrières",true), lift("M9","Amirauté",true), lift("M9","Serrières",true),
                    lift("M9","Digue",false)));
    private static <T> List<T> join(List<T> a,List<T> b) {
        return java.util.stream.Stream.concat(a.stream(),b.stream()).toList();
    }
    public static final List<Stop> ALL_STOPS = join(STOPS, EXTENSIONS.stream().flatMap(List::stream).toList());
    public static final List<Transfer> ALL_TRANSFERS = join(TRANSFERS, EXTENSIONS.stream().map(stops -> {
        var outer = stops.getFirst();
        var inner = stop(outer.name);
        return outer.x < inner.x || outer.z < inner.z ? new Transfer(outer,inner) : new Transfer(inner,outer);
    }).toList());
    public static final List<Route> ALL_ROUTES = join(ROUTES, regionalRoutes());
    public static List<Stop> stops(CityLayout city) { return city.regionalMetro() ? ALL_STOPS : STOPS; }
    private static List<Route> regionalRoutes() {
        var result = new ArrayList<Route>();
        for (int i=0; i<EXTENSIONS.size(); i++) {
            var stops = EXTENSIONS.get(i);
            String line = stops.getFirst().line;
            result.add(circuit(line,1,stops,offset(OUTER.get(i))));
            result.add(circuit(line,-1,stops,offset(OUTER.get(i).reversed())));
        }
        return List.copyOf(result);
    }
    private static final Map<Point, Track> TRACKS = index();

    private MetroNetwork() {}

    public static Track track(int x, int z) { return TRACKS.get(new Point(x, z)); }

    /** Nearest scheduled train in motion, or null. No rendered cart, loaded chunk or ticket required. */
    public static Track passingTrain(int x, int z, long tick, int radius) {
        if (radius < 0) return null;
        Track nearest = null;
        double limit = (double) radius * radius;
        for (var line : radius <= MetroTimetable.VIEW ? MetroTimetable.nearby(x, z) : MetroTimetable.LINES) for (var run : line.runs) {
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

    private static Stop station(String line, String name, int x, int z, boolean vertical) {
        return new Stop(line, name, x, z, x - (vertical ? 4 : 10), z + (vertical ? -10 : 4), vertical);
    }

    private static Map<Point, Track> index() {
        var index = new HashMap<Point, Track>();
        for (Route route : ALL_ROUTES) for (Track t : route.tracks) {
            if (index.put(new Point(t.x, t.z), t) != null) throw new IllegalStateException("Voies superposées " + t);
        }
        return java.util.Collections.unmodifiableMap(index);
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
            tracks.add(new Track(line, b.x, b.z, shape(a, b, c), c.x - b.x, c.z - b.z, stop));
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
