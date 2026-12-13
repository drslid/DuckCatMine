package org.duckcatmine.apocalypse.mobs;

import java.util.random.RandomGenerator;
import org.bukkit.Location;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** All distances are horizontal. Neither the waypoints nor the first lead retain a live player. */
final class NemesisRoute {
    static final int MIN = 80, MAX = 120;
    private static final int STEP = 14;  // within the loaded 3 × 3 square
    private NemesisRoute() {}

    static Location candidate(Location center, RandomGenerator random) {
        double angle = random.nextDouble() * Math.PI * 2;
        // Allow for rounding to the centre of a block, including at negative coordinates.
        double distance = random.nextDouble(MIN + 1, MAX - 1);
        double x = Math.floor(center.getX() + distance * Math.cos(angle)) + .5;
        double z = Math.floor(center.getZ() + distance * Math.sin(angle)) + .5;
        return new Location(center.getWorld(), x, center.getY(), z);
    }

    static boolean inRing(Location spot, Location player) {
        double dx = spot.getX() - player.getX(), dz = spot.getZ() - player.getZ();
        double squared = dx * dx + dz * dz;
        return squared >= MIN * MIN && squared <= MAX * MAX;
    }

    /** The nearest street corner to the wave. Never use the exact position of a silent survivor. */
    static Location district(Location wave) {
        return new Location(wave.getWorld(), corner(wave.getBlockX()), wave.getY(), corner(wave.getBlockZ()));
    }

    private static double corner(int coordinate) {
        return Math.floorDiv(coordinate, CityLayout.CELL) * CityLayout.CELL + CityLayout.CELL / 2 + .5;
    }

    /** A short step toward the evidence, or a lateral detour if the direct path hits a building. */
    static Location step(Location here, Location evidence, double turn) {
        double dx = evidence.getX() - here.getX(), dz = evidence.getZ() - here.getZ();
        double d = Math.hypot(dx, dz);
        if (d <= STEP && turn == 0) return evidence.clone();
        double angle = Math.atan2(dz, dx) + turn;
        double length = turn == 0 ? STEP : Math.min(STEP, Math.max(5, d));
        return here.clone().add(length * Math.cos(angle), 0, length * Math.sin(angle));
    }
}
