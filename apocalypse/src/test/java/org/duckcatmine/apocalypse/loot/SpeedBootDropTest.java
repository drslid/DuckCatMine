package org.duckcatmine.apocalypse.loot;

import static org.duckcatmine.apocalypse.scenario.city.PlaceType.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SpeedBootDropTest {
    @Test void onlyFastInfectedAndTheBossCanDropAPair() {
        assertEquals(.12, LootRules.bootsFromKill("runner", .12));
        assertEquals(.12, LootRules.bootsFromKill("jumper", .12));
        assertEquals(.60, LootRules.bootsFromKill("nemesis", .12), 1e-9);
        assertEquals(1, LootRules.bootsFromKill("nemesis", .9));
        assertEquals(0, LootRules.bootsFromKill("nemesis", 0));
        assertEquals(0, LootRules.bootsFromKill("walker", 1));
    }

    @Test void searchBonusRespectsChestSizeAndOldStockMigration() {
        assertEquals(.06, LootRules.bootsFromSearch(SHOP, .12, -1, 4, 5, 6));
        assertEquals(.06, LootRules.bootsFromSearch(WAREHOUSE, .12, -1, 4, 5, 6));
        assertEquals(.12, LootRules.bootsFromSearch(POLICE, .12, -1, 4, 5, 6));
        assertEquals(.12, LootRules.bootsFromSearch(MILITARY, .12, -1, 1, 3, 6));
        assertEquals(0, LootRules.bootsFromSearch(SUBLEVEL, 1, -1, 2, 4, 6));
        assertEquals(0, LootRules.bootsFromSearch(POLICE, 1, 3, 3, 6, 9));
        assertEquals(0, LootRules.bootsFromSearch(POLICE, 1, -1, 0, 5, 6));
        assertEquals(0, LootRules.bootsFromSearch(POLICE, 1, -1, 4, 5, 4));
        assertEquals(0, LootRules.bootsFromSearch(POLICE, 1, -1, 5, 5, 6));
        assertEquals(0, LootRules.bootsFromSearch(POLICE, 0, -1, 1, 3, 6));
    }
}
