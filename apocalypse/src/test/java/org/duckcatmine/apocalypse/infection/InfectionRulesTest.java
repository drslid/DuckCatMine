package org.duckcatmine.apocalypse.infection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.duckcatmine.apocalypse.survival.ThirstService;
import org.junit.jupiter.api.Test;

class InfectionRulesTest {
    @Test
    void stagesUseTheSavedIntervalDownToTheLastMillisecond() {
        long start = 10_000_000;
        for (long duration : new long[]{10_000, 60_000, 135_000, 180_000, 360_000, 600_000}) {
            long deadline = start + duration;
            assertEquals(0, InfectionRules.percent(start, deadline, start - 1));
            for (int threshold : new int[]{25, 50, 80, 100}) {
                long at = start + duration * threshold / 100;
                assertEquals(threshold - 1, InfectionRules.percent(start, deadline, at - 1));
                assertEquals(threshold, InfectionRules.percent(start, deadline, at));
            }
            assertEquals(100, InfectionRules.percent(start, deadline, deadline + 60_000));
        }
        assertEquals("Incubation", InfectionRules.stageLabel(24));
        assertEquals("Fièvre", InfectionRules.stageLabel(25));
        assertEquals("Toux", InfectionRules.stageLabel(50));
        assertEquals("Hallucinations", InfectionRules.stageLabel(80));
        assertEquals("Hallucinations", InfectionRules.stageLabel(99));
        assertEquals("Zombification", InfectionRules.stageLabel(100));
    }

    @Test
    void aLatePackResponseMustNotRestoreHiddenOrExpiredSymptoms() {
        assertEquals(InfectionRules.Stage.INCUBATION, InfectionRules.visibleStage(-1, 1000, 1000));
        assertEquals(InfectionRules.Stage.FEVER, InfectionRules.visibleStage(25, 1000, 250));
        assertEquals(InfectionRules.Stage.COUGH, InfectionRules.visibleStage(50, 1000, 500));
        assertEquals(InfectionRules.Stage.HALLUCINATIONS, InfectionRules.visibleStage(99, 1000, 999));
        assertEquals(InfectionRules.Stage.TERMINAL, InfectionRules.visibleStage(99, 1000, 1000));
    }

    @Test
    void feverDoublesTheUsualDrainAndPersistsDuringCoughAndHallucinations() {
        double base = ThirstService.drain(10, false);
        assertEquals(base, ThirstService.drain(10, false, 24));
        for (int progress : new int[]{25, 50, 80, 99}) {
            assertEquals(base * 2, ThirstService.drain(10, false, progress));
            assertEquals(base * 2.2, ThirstService.drain(10, true, progress), 1e-12);
        }
    }

    @Test
    void coughIntervalsAreBoundedAndAnAbsenceNeverTriggersABurst() {
        var state = new InfectionSymptoms.State();
        var random = new Random(4217);
        long now = 15_000;
        assertFalse(state.coughDue(now, true, random));
        assertFalse(state.coughDue(now + 999, true, random));
        now += 3_000;
        assertTrue(state.coughDue(now, true, random));
        for (int i = 0; i < 10; i++) {
            assertFalse(state.coughDue(now + 3_999, true, random));
            now += 8_000;
            assertTrue(state.coughDue(now, true, random));
        }
        assertTrue(state.coughDue(now + 40_000, true, random));
        assertFalse(state.coughDue(now + 40_001, true, random));
        assertFalse(state.coughDue(now + 60_000, false, random));
        assertFalse(state.coughDue(now + 60_001, true, random));
    }

    @Test
    void onlyDamageThatReachesThePlayerInfects() {
        assertFalse(InfectionRules.reachedPlayer(0, 0), "full shield block or zero damage");
        assertTrue(InfectionRules.reachedPlayer(0.5, 0));
        assertTrue(InfectionRules.reachedPlayer(0, 2), "absorption hearts still mean the bite landed");
    }

    @Test
    void referenceBiteChanceAlwaysInfects() {
        assertTrue(InfectionRules.bites(1.0, 0.999_999));
        assertTrue(InfectionRules.bites(0.25, 0.10));
        assertFalse(InfectionRules.bites(0.25, 0.30));
        assertFalse(InfectionRules.bites(0.0, 0.0));
    }

    @Test
    void contaminatedWaterUsesConfiguredInfectionMultiplier() {
        assertFalse(InfectionRules.contaminatedDrink(0, 0));
        assertTrue(InfectionRules.contaminatedDrink(1, .349));
        assertFalse(InfectionRules.contaminatedDrink(1, .35));
        assertTrue(InfectionRules.contaminatedDrink(2, .699));
        assertTrue(InfectionRules.contaminatedDrink(3, .999));
    }

    @Test
    void administrationMustCompleteBeforeTheDeadline() {
        long deadline = 60_000;
        assertTrue(InfectionRules.curable(59_999, deadline));
        assertFalse(InfectionRules.curable(60_000, deadline));
        long startedAtOneSecondLeft = 59_000;
        assertFalse(InfectionRules.curable(startedAtOneSecondLeft + 2_000, deadline), "starting at 00:01 with 2 s to go cannot save");
    }

    @Test
    void warningsFireOnceWhenCrossingThresholds() {
        assertEquals(0, InfectionRules.crossedWarning(Long.MAX_VALUE, 60_000));
        assertEquals(30, InfectionRules.crossedWarning(30_100, 29_900));
        assertEquals(0, InfectionRules.crossedWarning(29_900, 29_650));
        assertEquals(10, InfectionRules.crossedWarning(10_200, 10_000));
        assertEquals(5, InfectionRules.crossedWarning(5_100, 4_900));
        assertEquals(5, InfectionRules.crossedWarning(Long.MAX_VALUE, 2_500), "late reconnection");
        assertEquals(0, InfectionRules.crossedWarning(4_900, 1_000));
    }
}
