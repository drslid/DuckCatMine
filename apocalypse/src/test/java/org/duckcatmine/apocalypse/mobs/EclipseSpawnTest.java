package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EclipseSpawnTest {
    @Test void boostOnlyPhotosensitiveInfectedAndRespectDisabledWeights() {
        for (String id : new String[]{"stalker","smiler"}) {
            assertEquals(10, SpawnDirector.eclipseWeight(id, 2, true));
            assertEquals(2, SpawnDirector.eclipseWeight(id, 2, false));
            assertEquals(0, SpawnDirector.eclipseWeight(id, 0, true));
        }
        assertEquals(2, SpawnDirector.eclipseWeight("walker", 2, true));
    }
}
