package org.duckcatmine.apocalypse.scenario.city;

import java.util.function.BiPredicate;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Track;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Pose;

/** Horizontal player centre relative to one moving car. +x is across the aisle, +z is forward. */
record MetroCabin(double x, double z) {
    static final double DECK = Metro.FLOOR + 1;
    private static final double RADIUS = .30;
    static final double SIDE = MetroCar.HALF_WIDTH + RADIUS;
    static final double END = MetroCar.HALF_LENGTH + RADIUS;
    private static final double WALL = MetroCar.INNER_X - RADIUS;
    private static final double WINDOW = MetroCar.INNER_Z - RADIUS;
    private static final double DOOR = MetroCar.HALF_OPENING - RADIUS + 1e-6; // world/local round trip
    private static final double SUB_STEP = .063;

    static MetroCabin local(Pose pose, double wx, double wz) {
        double dx = wx - pose.x(), dz = wz - pose.z();
        return new MetroCabin(dx * pose.dz() - dz * pose.dx(), dx * pose.dx() + dz * pose.dz());
    }

    double worldX(Pose pose) { return pose.x() + x * pose.dz() + z * pose.dx(); }
    double worldZ(Pose pose) { return pose.z() - x * pose.dx() + z * pose.dz(); }

    /** Local X pointing away from the island, towards this track's lateral platform. */
    static int platformSide(Track rail) {
        var stop = rail.stop();
        return Integer.signum((rail.x() - stop.x()) * rail.dz() - (rail.z() - stop.z()) * rail.dx());
    }

    /** Both cars must serve the same platform. The old staircase can block the outer landing. */
    static int boardingSide(Track rail, BiPredicate<Integer, Integer> walkable) {
        int outer = platformSide(rail);
        for (int side : new int[]{outer, -outer}) {
            boolean clear = true;
            // Each door straddles the three blocks centred on the car at offset ±2.
            for (int car : new int[]{-3, -2, -1, 1, 2, 3}) {
                for (int step = 1; step <= 2; step++) {
                    int x = rail.x() + car * rail.dx() + side * step * rail.dz();
                    int z = rail.z() + car * rail.dz() - side * step * rail.dx();
                    if (!walkable.test(x, z)) clear = false;
                }
            }
            if (clear) return side;
        }
        return 0;
    }

    boolean overlaps() { return Math.abs(x) < SIDE && Math.abs(z) < END; }

    // Paper can batch steps smaller than 1/16 block before firing the next move event.
    boolean atThreshold(int side) {
        return nearEntrance(side) && Math.abs(z) <= DOOR;
    }

    boolean nearEntrance(int side) {
        return side != 0 && Math.abs(x * side - SIDE) <= SUB_STEP && Math.abs(z) <= MetroCar.HALF_OPENING;
    }

    boolean approaching(MetroCabin to, int side) {
        return (x * side >= SIDE || nearEntrance(side)) && to.x * side < x * side && to.overlaps();
    }

    boolean smallStepFrom(MetroCabin last) {
        return Math.hypot(x - last.x, z - last.z) <= SUB_STEP;
    }

    boolean onMovingDeck() {
        return Math.abs(x) <= WALL + .10 && Math.abs(z) <= WINDOW + .10;
    }

    /** Test the full swept step, including a diagonal sprint or knockback that ends beyond the car. */
    boolean hits(MetroCabin to) {
        return hits(to, SIDE, END, 0, 1);
    }

    /** Intersect both horizontal slabs during the part of the step within the car's height. */
    boolean hits(MetroCabin to, double side, double end, double enter, double exit) {
        if (x == to.x && Math.abs(x) >= side || z == to.z && Math.abs(z) >= end) return false;
        if (x != to.x) {
            double a = (-side - x) / (to.x - x), b = (side - x) / (to.x - x);
            enter = Math.max(enter, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
        }
        if (z != to.z) {
            double a = (-end - z) / (to.z - z), b = (end - z) / (to.z - z);
            enter = Math.max(enter, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
        }
        return enter < exit;
    }

    /** The threshold extends through the complete thickness of the door, including the player's radius. */
    boolean through(MetroCabin to, int side) {
        if (side == 0 || x == to.x || Math.max(x * side, to.x * side) < SIDE - 1e-5
                || Math.min(x * side, to.x * side) >= SIDE || Math.min(x * side, to.x * side) < -WALL) return false;
        return betweenJambs(to, side);
    }

    /** Check the swept shoulder at both faces, even when starting halfway through the door. */
    boolean betweenJambs(MetroCabin to, int side) {
        if (side == 0 || x == to.x || Math.max(x * side, to.x * side) <= WALL) return true;
        double outer = Math.clamp((side * SIDE - x) / (to.x - x), 0, 1);
        double inner = Math.clamp((side * WALL - x) / (to.x - x), 0, 1);
        return Math.abs(z + outer * (to.z - z)) <= DOOR && Math.abs(z + inner * (to.z - z)) <= DOOR;
    }

    /** A shoulder caught on an open door slides inwards. Never draw someone through glass,
     * along the platform, across the far wall, or out of a knockback. Called only on a blocked step. */
    MetroCabin guide(MetroCabin to, int side) {
        double from = x * side, next = to.x * side, across = next - from, along = to.z - z;
        if (side == 0 || Math.min(from, next) >= SIDE || Math.max(from, next) <= WALL
                || across == 0 || Math.abs(along) > 2 * Math.abs(across) || Math.hypot(across, along) > .5) return null;
        boolean entering = across < 0;
        double contact = Math.clamp(((entering ? SIDE : WALL) - from) / across, 0, 1);
        if (Math.abs(z + along * contact) > MetroCar.HALF_OPENING) return null;

        // Keep the requested stride. For a diagonal heading into the jamb, leave room for
        // the next packet instead of repeatedly bouncing the player back to the same point.
        double inset = DOOR - .04;
        double guided = Math.clamp(to.z, -inset, inset);
        double remaining = entering ? next - WALL : SIDE - next;
        if (remaining > 0 && guided * along > 0) {
            double drift = Math.abs(along / across);
            double room = Math.min(.25, remaining * drift);
            guided = Math.clamp(guided, -inset + room, inset - room);
        }
        return new MetroCabin(to.x, guided);
    }

    boolean clear(int side) {
        return Math.abs(z) <= WINDOW && (Math.abs(x) <= WALL
                || side != 0 && x * side > 0 && x * side < SIDE && Math.abs(z) <= DOOR);
    }

    MetroCabin inside() {
        return new MetroCabin(Math.clamp(x, -WALL, WALL), Math.clamp(z, -WINDOW, WINDOW));
    }

    boolean onPlatform(int side) { return x * side >= MetroCar.HALF_WIDTH; }

    /** Advance the desired walking position independently of rail motion and client round trip time. */
    MetroCabin walk(Pose pose, double wx, double wz) {
        // Reserve a little clearance for the next input packet as the body rotates.
        return new MetroCabin(Math.clamp(x + wx * pose.dz() - wz * pose.dx(), -WALL + .07, WALL - .07),
                Math.clamp(z + wx * pose.dx() + wz * pose.dz(), -WINDOW + .10, WINDOW - .10));
    }
}
