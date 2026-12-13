package org.duckcatmine.apocalypse.mobs;

import java.util.HashSet;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BestiarySpawnTest {
    @Test void allThreeSearchRingsAreDistinctAndNearThePlayerEvenAcrossChunkBoundaries() {
        for (double x : new double[]{-16.01, -.5, 0, 15.99, 32.5}) {
            Location center = new Location(null, x, 72, -x);
            for (int angle = 0; angle < 360; angle += 7) {
                var seen = new HashSet<Location>();
                for (int index = 0; index < 48; index++) {
                    Location spot = SpawnDirector.bestiaryCandidate(center, Math.toRadians(angle), index);
                    assertTrue(seen.add(spot));
                    assertEquals(.5, spot.getX() - spot.getBlockX());
                    assertEquals(.5, spot.getZ() - spot.getBlockZ());
                    double radius = Math.hypot(spot.getX() - x, spot.getZ() + x);
                    assertTrue(radius >= 12 && radius <= 28);
                }
                assertEquals(new Location(null, x, 72, -x), center);
            }
        }
    }
}
