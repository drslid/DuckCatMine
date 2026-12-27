package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

/** Addresses on the original parcel axes. Only sign a real stretch of road, never a missing link. */
final class StreetAtlas {
    private static final int CURB = CityLayout.ROAD_HALF + 2;
    private static final String[] EAST = {
        "du Rempart", "des Glaces", "des Pins", "du Refuge", "des Brumes", "du Nord",
        "des Forges", "de la Scierie", "des Tisserands", "de la Chapelle", "des Halles",
        "de la Liberté", "du Cinéma", "des Archives", "des Rosiers", "du Canal", "du Parc",
        "des Moulins", "de la Gare", "des Écluses", "du Midi", "des Dunes", "des Salines",
        "du Stade", "des Genêts", "du Littoral"
    };
    private static final String[] SOUTH = {
        "du Ponant", "du Phare", "des Docks", "du Port", "du Bassin", "des Grues",
        "de la Fabrique", "des Métallos", "de la Poste", "du Campus", "des Quais",
        "des Platanes", "du Marché", "de la République", "de la Paix", "de la Presse",
        "des Lilas", "du Lavoir", "des Verriers", "des Aciéries", "du Levant", "du Fort",
        "des Cèdres", "des Potiers", "des Vignes", "de la Plaine"
    };
    static final List<Stop> ENTRIES = MetroNetwork.STOPS.stream().filter(Metro::streetAccess).toList();

    private StreetAtlas() {}

    record Post(int x, int z, boolean east, int side) {
        String street() {
            int line = (east ? z : x) - side * CURB;
            String type = StreetPlan.through(east, line) ? (east ? "Bd " : "Av. ") : "Rue ";
            return type + (east ? EAST : SOUTH)[(line + CityLayout.CITY_EDGE) / CityLayout.CELL];
        }
        // Face the traffic approaching the junction on the right-hand side of the road.
        float yaw() { return east ? 90 * side : side > 0 ? 0 : 180; }
        double distance(double px, double pz) { return Math.hypot(x + .5 - px, z + .5 - pz); }
    }

    static List<Post> nearby(CityLayout city, double x, double z, int radius) {
        var posts = new ArrayList<Post>();
        // Historical lamp sockets sit 13 blocks before and 11 after each junction.
        // Take just the inbound pair on each axis.
        int reach = radius + 14;
        for (int u = Math.floorDiv((int) Math.floor(x) - reach, CityLayout.CELL); u <= Math.floorDiv((int) Math.floor(x) + reach, CityLayout.CELL); u++) {
            for (int v = Math.floorDiv((int) Math.floor(z) - reach, CityLayout.CELL); v <= Math.floorDiv((int) Math.floor(z) + reach, CityLayout.CELL); v++) {
                int cx = CityLayout.CELL * u + CityLayout.CELL / 2, cz = CityLayout.CELL * v + CityLayout.CELL / 2;
                add(posts, city, x, z, radius, new Post(cx - 13, cz + CURB, true, 1));
                add(posts, city, x, z, radius, new Post(cx + 11, cz - CURB, true, -1));
                add(posts, city, x, z, radius, new Post(cx - CURB, cz - 13, false, -1));
                add(posts, city, x, z, radius, new Post(cx + CURB, cz + 11, false, 1));
            }
        }
        posts.sort(Comparator.comparingDouble(p -> p.distance(x, z)));
        return posts;
    }

    private static void add(List<Post> out, CityLayout city, double x, double z, int radius, Post p) {
        if (p.distance(x, z) > radius || !StreetDetails.lampSocket(city, p.x, p.z)) return;
        int lane = p.side * CURB;
        if (city.roadway(p.x - (p.east ? 0 : lane), p.z - (p.east ? lane : 0))) out.add(p);
    }

    static Stop closest(double x, double z) {
        return ENTRIES.stream().min(Comparator.comparingDouble(s -> distance(s, x, z))).orElseThrow();
    }

    static double distance(Stop s, double x, double z) {
        return Math.hypot(s.entryX() + .5 - x, s.entryZ() + .5 - z);
    }

    static String bearing(Stop s, double x, double z) {
        double angle = Math.atan2(s.entryX() + .5 - x, z - s.entryZ() - .5);
        int metres = (int) Math.round(distance(s, x, z));
        if (metres < 2) return "ici";
        return metres + " m " + switch (Math.floorMod(Math.round(angle * 4 / Math.PI), 8)) {
            case 0 -> "N"; case 1 -> "NE"; case 2 -> "E"; case 3 -> "SE";
            case 4 -> "S"; case 5 -> "SO"; case 6 -> "O"; default -> "NO";
        };
    }

    record Passage(String line, String next, int seconds) {}

    static List<Passage> timetable(Stop entry, long tick) {
        return timetable(entry,tick,entry.regional());
    }

    static List<Passage> timetable(Stop entry, long tick, boolean regional) {
        var rows = new ArrayList<Passage>();
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var stop = leg.platform().stop();
            if (stop.regional() && !regional) continue;
            if (stop.entryX() != entry.entryX() || stop.entryZ() != entry.entryZ() || leg.terminus()) continue;
            rows.add(new Passage(stop.line(), leg.next().name(), Math.ceilDiv(table.waitTicks(leg, tick), 20)));
        }
        return rows;
    }
}
