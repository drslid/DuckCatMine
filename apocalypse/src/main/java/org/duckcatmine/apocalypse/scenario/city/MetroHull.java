package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Location;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Pose;

/** Car body expanded by the footprint of an infected. Its box stays world-aligned in curves. */
record MetroHull(Pose pose, double side, double end, double bottom) {
    static final double BASE = MetroCabin.DECK - MetroCar.SILL;

    static MetroHull of(Pose pose, double width, double height) {
        double radius = width * .5 * (Math.abs(pose.dx()) + Math.abs(pose.dz()));
        return new MetroHull(pose, MetroCar.HALF_WIDTH + radius, MetroCar.HALF_LENGTH + radius, BASE - height);
    }

    boolean contains(Location at) {
        if (at.getY() <= bottom || at.getY() >= MetroCar.TOP) return false;
        var point = MetroCabin.local(pose, at.getX(), at.getZ());
        return Math.abs(point.x()) < side && Math.abs(point.z()) < end;
    }

    /** A new contact on the rail bed. The wider collision box also brushes harmlessly past the platform. */
    double impact(MetroHull previous, int railY, Location feet) {
        if (feet.getY() < railY || feet.getY() > railY + 1 || !contains(feet) || previous.contains(feet)) return 0;
        var rail = MetroNetwork.track(feet.getBlockX(), feet.getBlockZ());
        if (rail == null || !rail.line().equals(pose.track().line())) return 0;
        double travel = Math.hypot(pose.x() - previous.pose.x(), pose.z() - previous.pose.z());
        return travel == 0 ? 0 : Math.clamp(24 * travel / MetroTimetable.SPEED, 2, 24);
    }

    /** Test the entire native step, even when a leap or knockback ends beyond the opposite wall. */
    boolean hits(Location from, Location to) {
        if (Math.max(from.getY(), to.getY()) <= bottom || Math.min(from.getY(), to.getY()) >= MetroCar.TOP) return false;
        double enter = 0, exit = 1, dy = to.getY() - from.getY();
        if (dy != 0) {
            double a = (bottom - from.getY()) / dy, b = (MetroCar.TOP - from.getY()) / dy;
            enter = Math.max(0, Math.min(a, b));
            exit = Math.min(1, Math.max(a, b));
        }
        var a = MetroCabin.local(pose, from.getX(), from.getZ());
        var b = MetroCabin.local(pose, to.getX(), to.getZ());
        return a.hits(b, side, end, enter, exit);
    }

    /** Let the train pass alongside the mob. Keep its feet above the lip of a recessed track. */
    Location beside(Location at, int sign) {
        var local = MetroCabin.local(pose, at.getX(), at.getZ());
        var point = new MetroCabin(sign * (side + .025), local.z());
        return at.clone().set(point.worldX(pose), Math.max(at.getY(), MetroCabin.DECK), point.worldZ(pose));
    }

    Location beyond(Location at) {
        var local = MetroCabin.local(pose, at.getX(), at.getZ());
        var point = new MetroCabin(local.x(), Math.copySign(end + .025, local.z()));
        return at.clone().set(point.worldX(pose), at.getY(), point.worldZ(pose));
    }
}
