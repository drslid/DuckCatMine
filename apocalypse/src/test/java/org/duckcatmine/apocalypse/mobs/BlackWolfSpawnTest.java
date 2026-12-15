package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import org.duckcatmine.apocalypse.fauna.FaunaService;
import org.duckcatmine.apocalypse.scenario.city.Sector;
import org.junit.jupiter.api.Test;

class BlackWolfSpawnTest {
    @Test
    void blackWolvesReplaceOneQuarterOfWolfRollsWithoutAddingMoreAnimals() {
        for (Sector sector : Sector.values()) {
            var counts = new HashMap<String, Integer>();
            for (int i = 0; i < 8000; i++) {
                String kind = SpawnDirector.animalKind(sector, .15, (i + .5) / 8000);
                if (kind != null) counts.merge(kind, 1, Integer::sum);
            }
            int wolves = switch (sector) {
                case STARTER, REFUGE -> 0;
                case COUNTRYSIDE -> 840;
                case OUTSKIRTS -> 1440;
                default -> 1200;
            };
            int livestock = switch (sector) {
                case COUNTRYSIDE, OUTSKIRTS -> 2400 - wolves;
                default -> 0;
            };
            assertEquals(wolves / 4, counts.getOrDefault(FaunaService.BLACK_WOLF, 0), sector.id());
            assertEquals(wolves * 3 / 4, counts.getOrDefault(FaunaService.WOLF, 0), sector.id());
            assertEquals(livestock, counts.getOrDefault(FaunaService.LIVESTOCK, 0), sector.id());
            assertNull(SpawnDirector.animalKind(sector, 0, 0));
            assertNull(SpawnDirector.animalKind(sector, .6, .9));
        }
    }
}
