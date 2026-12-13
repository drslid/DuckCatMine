package org.duckcatmine.apocalypse.mobs;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExtractionSpawnTest {
    @Test void probesStayOutsideTheCircleAndOnTheSameRoofForBothCoordinateSigns() {
        for (int sign : new int[]{-1, 1}) {
            Location center = new Location(null, 142 * sign + .5, 80, -142 * sign + .5);
            for (int i = 0; i < 360; i++) {
                Location spot = SpawnDirector.extractionCandidate(center, Math.toRadians(i));
                assertEquals(80, spot.getY());
                assertEquals(.5, spot.getX() - spot.getBlockX());
                assertEquals(.5, spot.getZ() - spot.getBlockZ());
                double dx = spot.getX() - center.getX(), dz = spot.getZ() - center.getZ();
                assertTrue(Math.hypot(dx, dz) >= 11);
                assertTrue(Math.abs(dx) <= 12 && Math.abs(dz) <= 12);
            }
        }
    }
}
