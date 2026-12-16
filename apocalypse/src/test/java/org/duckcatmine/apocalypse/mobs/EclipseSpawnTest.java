package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.junit.jupiter.api.Test;

class EclipseSpawnTest {
    @Test void onlyAnExposedPatrolMaySpendTheExtraDaytimeSlots() {
        assertEquals(4, SpawnDirector.encounterSlots(4, 1, true));
        // A selected building or a survivor reaching cover during the approach loses only the extra slots.
        assertEquals(1, SpawnDirector.encounterSlots(4, 1, false));
        assertEquals(0, SpawnDirector.encounterSlots(4, 0, false));
        // At natural night the regular budget already includes the normal bonus.
        assertEquals(4, SpawnDirector.encounterSlots(4, 7, false));
        assertEquals(4, SpawnDirector.encounterSlots(4, 7, true));
    }

    @Test void aShelteredAmbushKeepsItsNormalSpeciesAndRelativeWeights() {
        var sector = Map.of("walker", 9d, "crawler", 4d, "stalker", 2d, "smiler", 1d);
        for (String kind : new String[]{"basement", "gallery", "metro", "sewer", "house"}) {
            var site = new InteriorSite(kind, 1, 2, 8, 9, 55);
            var mix = IndoorSpawns.mix(site, sector);
            assertEquals(site.underground() ? Map.of("crawler", 4d, "stalker", 2d, "smiler", 1d)
                    : Map.of("walker", 9d, "crawler", 4d, "stalker", 2d), mix);
            mix.forEach((id, weight) -> assertEquals(weight.doubleValue(), SpawnDirector.eclipseWeight(id, weight, false)));
        }
    }

    @Test void boostOnlyPhotosensitiveInfectedAndRespectDisabledWeights() {
        for (String id : new String[]{"stalker","smiler"}) {
            assertEquals(10, SpawnDirector.eclipseWeight(id, 2, true));
            assertEquals(2, SpawnDirector.eclipseWeight(id, 2, false));
            assertEquals(0, SpawnDirector.eclipseWeight(id, 0, true));
        }
        assertEquals(2, SpawnDirector.eclipseWeight("walker", 2, true));
    }
}
