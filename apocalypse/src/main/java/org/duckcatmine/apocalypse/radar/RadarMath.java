package org.duckcatmine.apocalypse.radar;

import java.util.function.BiConsumer;

/** Minecraft yaw zero faces +Z. Position zero on the dial is straight ahead. */
public final class RadarMath {
    /** Range of the admin panel's sonar. The player's GPS has no distance information. */
    public static final int RANGE = 100;
    static final int STEPS = 64, HERE = -1;
    private static final double STEP = 2 * Math.PI / STEPS;
    // Only use the four arrows in the base Minecraft bitmap font, even without Unifont.
    private static final String[] ARROWS = {"↑", "↑→", "→", "↓→", "↓", "↓←", "←", "↑←"};

    private RadarMath() {}

    static int bearing(double dx, double dz, float yaw) {
        if (dx * dx + dz * dz < 1) return HERE;
        double angle = Math.atan2(-dx, dz) - Math.toRadians(yaw);
        return Math.floorMod((int) Math.round(angle / STEP), STEPS);
    }

    static String symbol(int bearing) {
        return bearing == HERE ? "•" : ARROWS[((bearing + 4) / 8) % 8];
    }

    /** Draw a chevron at a fixed radius. At the destination draw a small halo around the viewer. */
    static void draw(int bearing, int center, int radius, BiConsumer<Integer, Integer> pixel) {
        if (bearing == HERE) {
            for (int y = -7; y <= 7; y++) for (int x = -7; x <= 7; x++) {
                int squared = x * x + y * y;
                if (squared >= 37 && squared <= 49) pixel.accept(center + x, center + y);
            }
            return;
        }
        double ux = Math.sin(bearing * STEP), uy = -Math.cos(bearing * STEP);
        int sx = (int) Math.round(radius * ux), sy = (int) Math.round(radius * uy);
        for (int y = sy - 5; y <= sy + 5; y++) for (int x = sx - 5; x <= sx + 5; x++) {
            double along = x * ux + y * uy - radius;
            double across = Math.abs(x * uy - y * ux);
            // Include the tip even for cardinal bearings with a tiny nonzero cosine.
            if (along <= 4 - 1.8 * across + 1e-9 && along >= -1 - .5 * across - 1e-9)
                pixel.accept(center + x, center + y);
        }
    }
}
