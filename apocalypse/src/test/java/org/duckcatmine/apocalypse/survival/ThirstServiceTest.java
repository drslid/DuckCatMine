package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;

import org.duckcatmine.apocalypse.survival.ThirstService.Drink;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

class ThirstServiceTest {
    @Test void sprintDrainsTenPercentMoreThanWalking() {
        for (int minutes : new int[]{1, 10, 30}) {
            double walking = 1.0 / (minutes * 60);
            assertEquals(walking, ThirstService.drain(minutes, false, 0), 1e-12);
            assertEquals(walking * 1.10, ThirstService.drain(minutes, true, 0), 1e-12);
            assertEquals(walking * 1.10, ThirstService.drain(minutes, true, 24), 1e-12);
        }
    }

    @Test void onlyAnEmptyMainHandDrinksAndOffhandBottlesKeepPriority() {
        assertTrue(ContaminatedRain.directSip(EquipmentSlot.HAND, Material.AIR, Material.AIR));
        assertTrue(ContaminatedRain.directSip(EquipmentSlot.HAND, Material.AIR, Material.FILLED_MAP));
        assertFalse(ContaminatedRain.directSip(EquipmentSlot.OFF_HAND, Material.AIR, Material.AIR));
        assertFalse(ContaminatedRain.directSip(EquipmentSlot.HAND, Material.AIR, Material.GLASS_BOTTLE));
        assertFalse(ContaminatedRain.directSip(EquipmentSlot.HAND, Material.GLASS_BOTTLE, Material.AIR));
        assertFalse(ContaminatedRain.directSip(EquipmentSlot.HAND, Material.STONE, Material.AIR));
    }

    @Test void tapWaterMatchesSealedWaterAtEveryHydrationLevel() {
        for (boolean vending : new boolean[]{true, false}) {
            assertFalse(Drink.TAP.limited(vending));
            for (int i = 0; i <= 100; i++) {
                double current = i / 100.0;
                assertEquals(Drink.SEALED.after(current, vending), Drink.TAP.after(current, vending));
                assertEquals(Math.min(1, current + .5), Drink.TAP.after(current, vending), 1e-8);
            }
        }
    }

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

    @Test void beerRestoresHalfABottleEvenAboveTheEmergencyLimit() {
        for (boolean vending : new boolean[]{true, false}) {
            assertFalse(Drink.BEER.limited(vending));
            assertEquals(.25, Drink.BEER.after(0, vending));
            assertEquals(Drink.SEALED.after(.4, vending),
                    Drink.BEER.after(Drink.BEER.after(.4, vending), vending), 1e-8);
            assertEquals(1, Drink.BEER.after(.92, vending));
        }
    }

    @Test void withoutVendingThePreviousGainsAndFullRefillRemainAvailable() {
        assertEquals(.85, Drink.REFILL.after(.5, false), 1e-8);
        assertEquals(1, Drink.PURIFIED.after(.5, false));
        assertEquals(.9, Drink.MILK.after(.7, false), 1e-8);
        assertEquals(1, Drink.REFILL.after(.9, false));
    }

    @Test void journalUsesTheActualPriceAndOnlyRequestsMissingBills() {
        assertTrue(SurvivalJournal.waterTip(1, 3, false).contains("manque 2 $"));
        assertTrue(SurvivalJournal.waterTip(5, 5, false).contains("Eau 5 $"));
        assertFalse(SurvivalJournal.waterTip(0, 0, false).contains("manque"));
        assertTrue(SurvivalJournal.waterTip(0, null, false).contains("Aucune bouteille"));
        assertTrue(SurvivalJournal.waterTip(0, null, true).contains("station"));
        String metro = SurvivalJournal.waterTip(3, 4, true);
        assertTrue(metro.contains("bleu") && metro.contains("manque 1 $"));
        assertFalse(metro.contains("quartier"));
    }
}
