package org.duckcatmine.apocalypse.mobs;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MarineHabitatTest {
    @Test void onlyDeepWaterCanProduceAProbeOnItsDedicatedRoll() {
        assertEquals(60, MarineHabitat.SPAWN_Y);
        for (int depth = 1; depth <= 10; depth++) {
            int available = depth;
            MarineHabitat.Column water = (x, z, required) -> available >= required;
            assertEquals(depth < 3 ? null : MarineHabitat.SHALLOWS, MarineHabitat.pick(0, 0, false, water));
            assertEquals(depth < 3 ? null : depth < 8 ? MarineHabitat.SHALLOWS : MarineHabitat.DEEP,
                    MarineHabitat.pick(0, 0, true, water));
        }
    }

    @Test void pierPilesClaimsAndMissingChunksBlockEveryCornerOfTheFootprint() {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int obstacleX = -16 + dx, obstacleZ = 15 + dz;
            MarineHabitat.Column water = (x, z, required) -> x != obstacleX || z != obstacleZ;
            assertNull(MarineHabitat.pick(-16, 15, true, water));
            assertNull(MarineHabitat.pick(-16, 15, false, water));
        }
    }

    @Test void onlyAProbeCandidateChecksBelowTheBodyAndOnlyInTheCentre() {
        var probes = new AtomicInteger();
        MarineHabitat.Column water = (x, z, required) -> {
            probes.incrementAndGet();
            return required <= 3 || (x == -1 && z == 0 && required == 8);
        };
        assertEquals(MarineHabitat.SHALLOWS, MarineHabitat.pick(-1, 0, false, water));
        assertEquals(9, probes.getAndSet(0));
        assertEquals(MarineHabitat.DEEP, MarineHabitat.pick(-1, 0, true, water));
        assertEquals(10, probes.get());
    }
}
