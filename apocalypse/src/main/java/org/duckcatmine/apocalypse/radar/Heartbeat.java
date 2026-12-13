package org.duckcatmine.apocalypse.radar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.mobs.NemesisService;

/** Short-lived, private proximity warning. It never writes to the infected's sound or targeting systems. */
final class Heartbeat {
    static final int RANGE = 15;
    static final double LIMIT = RANGE * RANGE;
    private static final double COS_HALF_FOV = Math.cos(Math.toRadians(55));
    private final Map<UUID, Long> lastBeat = new HashMap<>();

    /** A visible member reveals the group. A lone hunter can still approach unseen from another direction. */
    static final class Scan {
        private double lone = LIMIT;
        // A visible group is marked with LIMIT. A different horde may still be closing in from behind.
        private final Map<String, Double> groups = new HashMap<>();

        boolean needed(String kind, String group) {
            return hunter(kind) || group != null && groups.getOrDefault(group, 0d) < LIMIT;
        }

        private boolean hunter(String kind) {
            return "stalker".equals(kind) || NemesisService.NEMESIS.equals(kind);
        }

        void observe(String kind, String group, double squared, boolean visible) {
            if (!(squared >= 0 && squared < LIMIT)) return;
            if (hunter(kind) && !visible) lone = Math.min(lone, squared);
            if (group == null) return;
            if (visible) groups.put(group, LIMIT);
            else {
                double previous = groups.getOrDefault(group, Double.POSITIVE_INFINITY);
                if (previous != LIMIT && squared < previous) groups.put(group, squared);
            }
        }

        double nearest() {
            double nearest = lone;
            for (double squared : groups.values()) nearest = Math.min(nearest, squared);
            return nearest;
        }
    }

    /** The server knows head orientation, including pitch, but not the client's FOV setting. */
    static boolean inView(Vector direction, Vector delta) {
        return direction.dot(delta) >= COS_HALF_FOV * delta.length();
    }

    /** Five distance bands, quantized to the HUD's quarter-second updates. No burst after a slow tick. */
    boolean beat(UUID player, double squared, long now) {
        if (!(squared >= 0 && squared < LIMIT)) return false;
        int interval = 500 + 250 * (int) (Math.sqrt(squared) / 3);
        Long previous = lastBeat.get(player);
        if (previous != null && now - previous < interval) return false;
        lastBeat.put(player, now);
        return true;
    }

    void expire(long now) {
        lastBeat.values().removeIf(at -> now - at >= 1500);
    }

    void clear() { lastBeat.clear(); }
}
