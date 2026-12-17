package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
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

    /** A few milliseconds of scheduler jitter would otherwise alternate a standstill and double speed.
     * Stay within one tick of the scenario clock and resynchronise after longer pauses. */
    static long frame(long previous, long now) {
        return previous >= 0 && Math.abs(now - previous - 1) <= 1 ? previous + 1 : now;
    }

    record Leg(int departure, int distance, int start, int travel, Track platform, Stop next) {
        int end() { return start + STOP + travel; }
        boolean terminus() { return platform.stop().equals(next); }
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
        // At most a minute between consecutive services per platform. Stagger the two M2 directions.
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
