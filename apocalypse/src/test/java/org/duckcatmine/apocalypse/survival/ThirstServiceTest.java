package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;

import org.duckcatmine.apocalypse.survival.ThirstService.Drink;
import org.junit.jupiter.api.Test;

class ThirstServiceTest {
    @Test void refillsAllowAnEmergencyEscapeButCannotReplaceBottledWater() {
        for (Drink drink : new Drink[]{Drink.REFILL, Drink.PURIFIED, Drink.MILK}) {
            double level = 0;
            for (int i = 0; i < 10; i++) level = drink.after(level, true);
            assertEquals(.35, level, 1e-8);
            assertEquals(.8, drink.after(.8, true));
        }
        assertEquals(.2, Drink.MILK.after(0, true));
        assertEquals(.85, Drink.SEALED.after(.35, true), 1e-8);
        assertEquals(1, Drink.SEALED.after(.85, true));
    }

    @Test void withoutVendingThePreviousGainsAndFullRefillRemainAvailable() {
        assertEquals(.85, Drink.REFILL.after(.5, false), 1e-8);
        assertEquals(1, Drink.PURIFIED.after(.5, false));
        assertEquals(.9, Drink.MILK.after(.7, false), 1e-8);
        assertEquals(1, Drink.REFILL.after(.9, false));
    }

    @Test void journalUsesTheActualPriceAndOnlyRequestsMissingBills() {
        assertTrue(SurvivalJournal.waterTip(1, 3).contains("manque 2 $"));
        assertTrue(SurvivalJournal.waterTip(5, 5).contains("Eau 5 $"));
        assertFalse(SurvivalJournal.waterTip(0, 0).contains("manque"));
        assertTrue(SurvivalJournal.waterTip(0, null).contains("Aucune bouteille"));
    }
}
