package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Point;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Route;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Track;

/** Closed timetables in scenario ticks. An unloaded stretch needs no cart, ticket or saved entity. */
final class MetroTimetable {
    static final int SLIDE = 10;
    static final int OPEN = 200;
    static final int STOP = SLIDE + OPEN + SLIDE;
    private static final int RAMP = 20;
    private static final double SPEED = .36; // Cruise up to 7.2 blocks/s at 20 TPS.
    // Let two ticks of deck motion plus a small input step reach the client before resyncing.
    static final double RIDER_DRIFT = 2 * SPEED + .07;
    static final List<MetroTimetable> LINES = MetroNetwork.ROUTES.stream().map(MetroTimetable::new).toList();
    private static final Map<Stop, List<Leg>> PLATFORMS = LINES.stream().flatMap(line -> line.legs.stream())
            .collect(Collectors.groupingBy(leg -> leg.platform.stop(), Collectors.toUnmodifiableList()));
    static final int VIEW = 64;
    private static final Map<Point, List<MetroTimetable>> SERVICE = serviceAreas();

    static List<Leg> platforms(Stop stop) { return PLATFORMS.getOrDefault(stop, List.of()); }

    // Index schedules once. Check exact train, screen and board distances only on nearby circuits.
    private static Point cell(int x, int z) { return new Point(Math.floorDiv(x, VIEW), Math.floorDiv(z, VIEW)); }

    private static Map<Point, List<MetroTimetable>> serviceAreas() {
        var index = new HashMap<Point, List<MetroTimetable>>();
        for (var table : LINES) {
            var cells = new HashSet<Point>();
            for (var rail : table.route.tracks()) cells.add(cell(rail.x(), rail.z()));
            var area = new HashSet<Point>();
            for (var p : cells) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                area.add(new Point(p.x() + dx, p.z() + dz));
            for (var point : area) index.computeIfAbsent(point, ignored -> new ArrayList<>()).add(table);
        }
        index.replaceAll((point, tables) -> List.copyOf(tables));
        return Map.copyOf(index);
    }

    static List<MetroTimetable> nearby(int x, int z) {
        return SERVICE.getOrDefault(cell(x, z), List.of());
    }

    /** A few milliseconds of scheduler jitter would otherwise alternate a standstill and double speed.
     * Stay within one tick of the scenario clock and resynchronise after longer pauses. */
    static long frame(long previous, long now) {
        return previous >= 0 && Math.abs(now - previous - 1) <= 1 ? previous + 1 : now;
    }

    record Leg(int departure, int distance, int start, int travel, Track platform, Stop next) {
        int end() { return start + STOP + travel; }
        boolean terminus() { return platform.stop().equals(next); }
        // Local v of the sign on the island, one block in from the actual rail.
        int signSide() {
            var s = platform.stop();
            return s.vertical() ? Integer.signum(s.x() - platform.x()) : Integer.signum(platform.z() - s.z());
        }
        String direction() {
            if (terminus()) return "Terminus";
            return "→ " + next.name();
        }
    }

    record Run(MetroTimetable timetable, int phase) {
        State at(long tick) { return timetable.state(tick + phase); }
    }

    record State(Leg leg, int age, double position) {
        boolean stopped() { return age < STOP; }
        boolean open() { return age >= SLIDE && age < SLIDE + OPEN; }
        double door() { return Math.clamp(Math.min(age, STOP - age) / (double) SLIDE, 0, 1); }
        int seconds() { return Math.ceilDiv((stopped() ? SLIDE + OPEN : STOP + leg.travel) - age, 20); }
    }

    record Pose(Track track, double x, double z, double dx, double dz) {}

    final Route route;
    final List<Leg> legs;
    final int period;
    final List<Run> runs;

    MetroTimetable(Route route) {
        this.route = route;
        List<Integer> stops = new ArrayList<>();
        for (int i = 0; i < route.tracks().size(); i++) if (route.at(i).stop() != null) stops.add(i);
        var parts = new ArrayList<Leg>();
        int time = 0;
        for (int i = 0; i < stops.size(); i++) {
            int from = stops.get(i), to = stops.get((i + 1) % stops.size());
            int length = Math.floorMod(to - from, route.tracks().size());
            int travel = (int) Math.ceil(length / SPEED) + RAMP;
            var leg = new Leg(from, length, time, travel, route.at(from), route.at(to).stop());
            parts.add(leg);
            time = leg.end();
        }
        legs = List.copyOf(parts);
        period = time;
        // At most a minute between consecutive services. Stagger both directions on every loop.
        int count = Math.ceilDiv(period, 1200);
        var trains = new ArrayList<Run>();
        for (int i = 0; i < count; i++)
            trains.add(new Run(this, (i * period + (route.direction() < 0 ? period / 2 : 0)) / count));
        runs = List.copyOf(trains);
    }

    State state(long tick) {
        int t = Math.floorMod(tick, period);
        for (var leg : legs) if (t < leg.end()) {
            int age = t - leg.start;
            int moving = Math.max(0, age - STOP);
            int remaining = leg.travel - moving;
            double distance = moving < RAMP ? moving * moving / (2.0 * RAMP)
                    : remaining < RAMP ? leg.travel - RAMP - remaining * remaining / (2.0 * RAMP)
                    : moving - RAMP * .5;
            return new State(leg, age, leg.departure + leg.distance * distance / (leg.travel - RAMP));
        }
        throw new IllegalStateException("Aucune desserte " + route.line());
    }

    /** Fractional positions run from one rail edge to the next, including the diagonals on native bends. */
    Pose pose(double position) {
        int i = (int) Math.floor(position + .5);
        Track track = route.at(i), before = route.at(i - 1);
        double t = position - i + .5;
        int dx = before.dx() + track.dx(), dz = before.dz() + track.dz();
        double length = Math.hypot(dx, dz);
        return new Pose(track, track.x() + .5 + (dx * t - before.dx()) * .5,
                track.z() + .5 + (dz * t - before.dz()) * .5, dx / length, dz / length);
    }

    /** Use the chord between the two bogies so a passenger doesn't snap through 45° at a rail edge. */
    Pose carPose(double position) {
        var centre = pose(position);
        var front = pose(position + 1.15);
        var rear = pose(position - 1.15);
        double dx = front.x() - rear.x(), dz = front.z() - rear.z();
        double length = Math.hypot(dx, dz);
        return new Pose(centre.track(), centre.x(), centre.z(), dx / length, dz / length);
    }

    /** Time to the next opening, or zero while boarding is possible. */
    int waitTicks(Leg leg, long tick) {
        int wait = period;
        for (Run run : runs) {
            int since = Math.floorMod(tick + run.phase - leg.start - SLIDE, period);
            wait = Math.min(wait, since < OPEN ? 0 : period - since);
        }
        return wait;
    }
}
