package org.duckcatmine.apocalypse.perception;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.duckcatmine.apocalypse.perception.NoiseService.NoiseZone;

/** Main-thread history of nearby sounds. Only the displayed markers are grouped, never the sound events. */
final class NoiseZones {
    private static final int LIMIT = 64;
    private static final long LIFETIME_MS = 12_000;
    private static final int MERGE_DISTANCE = 4;

    private record Burst(String id, int x, int y, int z, double radius, boolean shot, int count, long expiresAt) {
        boolean near(int x, int y, int z) {
            double dx = (double) this.x - x, dy = (double) this.y - y, dz = (double) this.z - z;
            return dx * dx + dy * dy + dz * dz <= MERGE_DISTANCE * MERGE_DISTANCE;
        }

        NoiseZone snapshot(long now) {
            return new NoiseZone(id, x, y, z, radius, shot ? "shot" : "noise", count, expiresAt - now);
        }
    }

    private final List<Burst> recent = new ArrayList<>();
    private UUID world;
    private int epoch;

    void add(UUID world, int epoch, long now, int x, int y, int z, double radius, boolean shot) {
        if (radius <= 0 || !Double.isFinite(radius)) return;
        if (!world.equals(this.world) || epoch != this.epoch) {
            recent.clear();
            this.world = world;
            this.epoch = epoch;
        }
        recent.removeIf(b -> b.expiresAt <= now);
        for (int i = recent.size() - 1; i >= 0; i--) {
            Burst b = recent.get(i);
            if (b.shot != shot || !b.near(x, y, z)) continue;
            // Anchor the area at its first event so a moving survivor leaves separate groups along the route.
            recent.remove(i);
            recent.add(new Burst(b.id, b.x, b.y, b.z, radius, shot, b.count + 1, now + LIFETIME_MS));
            return;
        }
        if (recent.size() == LIMIT) recent.removeFirst();
        recent.add(new Burst(UUID.randomUUID().toString(), x, y, z, radius, shot, 1, now + LIFETIME_MS));
    }

    List<NoiseZone> snapshot(UUID world, int epoch, long now) {
        if (!world.equals(this.world) || epoch != this.epoch) return List.of();
        recent.removeIf(b -> b.expiresAt <= now);
        return recent.reversed().stream().map(b -> b.snapshot(now)).toList();
    }
}
