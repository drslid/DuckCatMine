package org.duckcatmine.apocalypse.mobs;

import java.util.random.RandomGenerator;
import org.bukkit.Location;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** Street distances are horizontal. Neither the waypoints nor the first lead retain a live player. */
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

    /** A public lead shared by the district. Do not follow a silent survivor's exact position. */
    static Location district(Location wave, CityLayout city) {
        Location lead = new Location(wave.getWorld(), corner(wave.getBlockX()), wave.getY(), corner(wave.getBlockZ()));
        if (city == null || !city.modernStreets()) return lead;
        int x = lead.getBlockX(), z = lead.getBlockZ();
        if (Math.max(Math.abs(x), Math.abs(z)) > CityLayout.CITY_EDGE || city.roadway(x, z)) return lead;
        // A former junction may now be a planted island, path or verge. Search the plan without loading chunks.
        int best = Integer.MAX_VALUE, dx = 0, dz = 0;
        for (int i = -CityLayout.CELL; i <= CityLayout.CELL; i++) {
            for (int j = -CityLayout.CELL; j <= CityLayout.CELL; j++) {
                int distance = i * i + j * j;
                if (distance < best && city.roadway(x + i, z + j)) {
                    best = distance;
                    dx = i;
                    dz = j;
                }
            }
        }
        return lead.add(dx, 0, dz);
    }

    private static double corner(int coordinate) {
        return Math.floorDiv(coordinate, CityLayout.CELL) * CityLayout.CELL + CityLayout.CELL / 2 + .5;
    }

    static boolean upstairs(Location here, Location goal) {
        return goal.getY() - here.getY() >= .5 && here.toVector().distanceSquared(goal.toVector()) <= 24 * 24;
    }

    static boolean reachesLanding(Location end, Location goal) {
        return end != null && Math.abs(end.getY() - goal.getY()) < 1 && end.toVector().distanceSquared(goal.toVector()) <= 2.25;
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
