package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SurvivalJournalTest {
    @Test void adviseHealingBeforeSuppliesOrRescue() {
        String message = SurvivalJournal.objective(14_001L, false, 0.1, true, 3, true);
        assertTrue(message.contains("00:15"));
        assertTrue(message.contains("pharmacie"));
        assertTrue(SurvivalJournal.objective(2_000L, true, 0.1, true, 3, true).contains("clic droit"));
    }

    @Test void adviceTracksResourcesAndPendingCalls() {
        String refill = SurvivalJournal.objective(null, false, 0.24, false, 6, true);
        assertTrue(refill.contains("fiole") && refill.contains("robinet") && refill.contains("lavabo"));
        assertTrue(SurvivalJournal.objective(null, false, 0.24, true, 6, true).contains("bouteille"));
        assertTrue(SurvivalJournal.objective(null, true, 0.25, false, 6, true).contains("Mange"));
        assertTrue(SurvivalJournal.objective(null, false, 1, false, 18, true).contains("pharmacie"));
        assertTrue(SurvivalJournal.objective(null, true, 1, false, 18, true).contains("recruter"));
        assertTrue(SurvivalJournal.objective(null, true, 1, false, 18, false).contains("fragments"));
    }

    @Test void directionsUseNegativeZForNorth() {
        var refuge = new SurvivalJournal.Bearing("Refuge", -5, -10);
        assertEquals("Refuge · 10 m au nord  (X -5 / Z -10)", refuge.from(-5, 0));
        assertTrue(refuge.from(-15, 0).contains("14 m au nord-est"));
        assertTrue(refuge.from(-4, -10).contains("sur place"));
    }
}
