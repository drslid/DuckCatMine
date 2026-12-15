package org.duckcatmine.apocalypse.perception;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Loud echoes can outlive the HUD, but never carry an entity or a chunk reference. Main thread only. */
final class NemesisTrail {
    private static final int LIMIT = 128;
    private static final double MAX_REACH = 128;

    record Trace(double x, double y, double z, double reach, long emittedAt, long expiresAt, Awareness.Source source) {
        double distanceSquared(double x, double y, double z) {
            double dx = this.x - x, dy = this.y - y, dz = this.z - z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private final List<Trace> traces = new ArrayList<>();
    private UUID world;
    private int epoch;

    void add(UUID world, int epoch, long now, long lifetimeMs, double x, double y, double z, double radius) {
        add(world, epoch, now, lifetimeMs, x, y, z, radius, null);
    }

    void add(UUID world, int epoch, long now, long lifetimeMs, double x, double y, double z, double radius,
             Awareness.Source source) {
        if (lifetimeMs <= 0 || !Double.isFinite(radius) || radius <= 0) return;
        if (!world.equals(this.world) || epoch != this.epoch) {
            traces.clear();
            this.world = world;
            this.epoch = epoch;
        }
        double reach = Math.min(MAX_REACH, radius * 3);
        // Repeated bells and bursts at the same spot must not evict an entire route.
        traces.removeIf(t -> t.expiresAt <= now || (t.reach == reach && t.distanceSquared(x, y, z) <= 1));
        if (traces.size() == LIMIT) traces.removeFirst();
        traces.add(new Trace(x, y, z, reach, now, now + lifetimeMs, source));
    }

    /** A distant, newer sound can become audible after the hunter reaches the next street. */
    Trace newest(UUID world, int epoch, long now, double x, double y, double z) {
        if (!world.equals(this.world) || epoch != this.epoch) return null;
        for (Trace t : traces.reversed()) {
            if (t.emittedAt <= now && now < t.expiresAt && t.distanceSquared(x, y, z) <= t.reach * t.reach)
                return t;
        }
        return null;
    }
}
