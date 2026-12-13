package org.duckcatmine.apocalypse.perception;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HuntMemoryTest {
    @Test void inspectingAnEmptySpotOnlyShortensTheRemainingSearch() {
        var hunt = new HuntMemory<String>();
        hunt.see("corner", 0, 6_000);
        for (long now = 1_000; now < 3_000; now += 250) hunt.searched(now);
        assertEquals("corner", hunt.goal(2_999));
        assertEquals(HuntMemory.State.PATROL, hunt.state(3_000));
        assertFalse(hunt.confirmed(3_000));
        hunt.hear("footstep", 3_000, 6_000, true);
        hunt.searched(8_500);
        assertNull(hunt.goal(9_000));
    }

    @Test void freshEvidenceRestartsTheSearchAndDecoysKeepTheirDeadline() {
        var hunt = new HuntMemory<String>();
        hunt.see("corner", 0, 6_000);
        hunt.searched(1_000);
        hunt.hear("window", 2_000, 30_000, true);
        assertEquals("window", hunt.goal(3_000));
        hunt.divert("device", 4_000, 16_000);
        hunt.searched(5_000);
        assertTrue(hunt.diverted(15_999));
        assertEquals("device", hunt.goal(15_999));
        assertNull(hunt.goal(16_000));
    }

    @Test void decoyOverridesSightAndOrdinarySoundsWithoutAuthorizingASiege() {
        var hunt = new HuntMemory<String>();
        hunt.see("survivor", 800, 30_000);
        assertTrue(hunt.divert("impact", 1_000, 13_000));
        assertEquals(HuntMemory.State.ALERT, hunt.state(1_000));
        assertFalse(hunt.confirmed(1_000));
        hunt.see("survivor again", 1_500, 30_000);
        hunt.investigate("howler", 2_000, 30_000, true);
        assertFalse(hunt.hear("footsteps", 2_100, 30_000, true));
        assertFalse(hunt.followTrace("engine", 2_200, 30_000, 2_300));
        assertFalse(hunt.divert("impact", 3_000, 13_000));
        assertEquals(HuntMemory.State.PURSUIT, hunt.state(3_000));
        assertTrue(hunt.diverted(12_999));
        assertEquals("impact", hunt.goal(12_999));
        assertFalse(hunt.confirmed(12_999));
        assertFalse(hunt.diverted(13_000));
        assertNull(hunt.goal(13_000));
        assertFalse(hunt.followTrace("old engine", 12_999, 30_000, 13_000));
        assertTrue(hunt.followTrace("new alarm", 13_000, 30_000, 13_000));
        hunt.see("survivor", 13_001, 30_000);
        assertTrue(hunt.confirmed(13_001));
    }

    @Test void overlappingPulsesCannotPullTheHuntBackToTheFirstDevice() {
        var hunt = new HuntMemory<String>();
        assertTrue(hunt.divert("west", 1_000, 13_000));
        assertTrue(hunt.divert("east", 1_200, 13_200));
        assertFalse(hunt.divert("west", 2_000, 13_000));
        assertEquals("east", hunt.goal(13_000));
        assertFalse(hunt.divert("east", 13_200, 13_200));
        assertTrue(hunt.hear("timer", 13_200, 30_000, true));
        assertEquals("timer", hunt.goal(13_200));
    }

    @Test void cancellationReleasesTheHuntWithoutHidingFreshSignalsUntilTheOldDeadline() {
        var hunt = new HuntMemory<String>();
        hunt.divert("impact", 1_000, 13_000);
        hunt.cancelDiversion(1_500);
        assertNull(hunt.goal(1_500));
        assertFalse(hunt.followTrace("old engine", 1_499, 30_000, 1_500));
        assertTrue(hunt.followTrace("new engine", 1_500, 30_000, 1_500));
        hunt.cancelDiversion(1_600);
        assertEquals("new engine", hunt.goal(1_600));
    }

    @Test void anEchoCanReplaceTheArrivalWaypointButCannotOutliveItsOriginalDeadline() {
        var hunt = new HuntMemory<String>();
        hunt.investigate("arrival", 30_000, 60_000, false);
        assertTrue(hunt.followTrace("old shot", 100, 60_100, 30_001));
        assertEquals(HuntMemory.State.ALERT, hunt.state(30_001));
        assertFalse(hunt.confirmed(30_001));
        assertFalse(hunt.followTrace("old shot", 100, 60_100, 50_000));
        assertEquals("old shot", hunt.goal(60_099));
        assertNull(hunt.goal(60_100));
        assertFalse(hunt.followTrace("expired", 5_000, 60_100, 60_100));
    }

    @Test void onlyNewerSoundsCanReplaceSightAndTheyNeverConfirmAPlayer() {
        var hunt = new HuntMemory<String>();
        hunt.see("visible", 500, 60_000);
        assertFalse(hunt.followTrace("previous", 499, 60_499, 600));
        assertFalse(hunt.followTrace("simultaneous", 500, 60_500, 600));
        assertTrue(hunt.confirmed(600));
        assertTrue(hunt.followTrace("alarm", 800, 60_800, 900));
        assertFalse(hunt.confirmed(900));
        hunt.clear();
        assertFalse(hunt.followTrace("alarm", 800, 60_800, 1_000));
        assertNull(hunt.goal(1_000));
    }

    @Test void aMovingEngineUpdatesTheDestinationWithoutKeepingTheHunterStartled() {
        var hunt = new HuntMemory<String>();
        assertTrue(hunt.followTrace("street", 0, 60_000, 0));
        assertTrue(hunt.followTrace("square", 1_000, 61_000, 1_000));
        assertTrue(hunt.followTrace("station", 2_000, 62_000, 2_000));
        assertEquals("station", hunt.goal(2_000));
        assertEquals(HuntMemory.State.PURSUIT, hunt.state(2_000));
        assertFalse(hunt.followTrace("street", 0, 60_000, 2_000));
    }
    @Test void soundStartlesThenSendsTheCreatureToInvestigateBeforeItResumesPatrol() {
        var memory = new HuntMemory<String>();
        assertEquals(HuntMemory.State.PATROL, memory.state(0));
        assertTrue(memory.hear("glass", 100, 30_000, true));
        assertEquals(HuntMemory.State.ALERT, memory.state(100));
        assertFalse(memory.hear("other infected", 1_500, 30_000, false));
        assertEquals(HuntMemory.State.PURSUIT, memory.state(1_700));
        assertEquals("glass", memory.goal(1_700));
        assertFalse(memory.confirmed(1_700));
        assertEquals(HuntMemory.State.PATROL, memory.state(30_100));
    }

    @Test void sharedLeadCannotGrantSightOrKeepAnEarlierSiegeAlive() {
        var memory = new HuntMemory<String>();
        memory.see("window", 0, 30_000);
        memory.investigate("howler report", 100, 30_000, true);
        assertEquals(HuntMemory.State.ALERT, memory.state(101));
        assertFalse(memory.confirmed(101));
        memory.hear("howler itself", 150, 30_000, false);
        assertEquals("howler report", memory.goal(200));
        memory.see("visible survivor", 250, 30_000);
        assertTrue(memory.confirmed(250));
        assertEquals(HuntMemory.State.PURSUIT, memory.state(250));
        memory.investigate("timer", 300, 30_000, true);
        assertEquals("timer", memory.goal(301));
        assertFalse(memory.confirmed(301));
        assertEquals(HuntMemory.State.PATROL, memory.state(30_300));
    }

    @Test void silentWaypointsAndClearedMemoriesDoNotReplayAStartle() {
        var memory = new HuntMemory<String>();
        memory.hear("bell", 5, 800, true);
        memory.clear();
        assertEquals(HuntMemory.State.PATROL, memory.state(6));
        memory.investigate("waypoint", 7, 500, false);
        assertEquals(HuntMemory.State.PURSUIT, memory.state(7));
        assertEquals(HuntMemory.State.PATROL, memory.state(507));
    }

    @Test void abandonsExactlyThirtySecondsAfterTheLastSight() {
        var memory = new HuntMemory<String>();
        memory.see("last visible street", 1000, 30000);
        assertEquals("last visible street", memory.goal(30999));
        assertTrue(memory.confirmed(30999));
        assertNull(memory.goal(31000));
        assertFalse(memory.confirmed(31000));
    }
    @Test void visibleStationaryPlayerKeepsTheChaseAlive() {
        var memory = new HuntMemory<String>();
        memory.see("same window", 0, 30000);
        memory.see("same window", 29000, 30000);
        assertEquals("same window", memory.goal(58000));
    }
    @Test void realNoiseUpdatesOnlyTheHeardPointAndRestartsTheDeadline() {
        var memory = new HuntMemory<String>();
        memory.see("old street", 0, 30000);
        memory.hear("broken window", 25000, 30000, true);
        assertEquals("broken window", memory.goal(54000));
        assertTrue(memory.confirmed(54000));
        assertNull(memory.goal(55000));
    }
    @Test void infectedNoiseCannotCreateAnEndlessSiege() {
        var memory = new HuntMemory<String>();
        memory.see("hidden survivor", 0, 30000);
        for (int second=1; second<30; second++) memory.hear("pounding door", second*1000, 30000, false);
        assertEquals("hidden survivor", memory.goal(29999));
        assertNull(memory.goal(30000));
        memory.hear("neighbour howler", 31000, 30000, false);
        assertEquals("neighbour howler", memory.goal(31000));
        assertFalse(memory.confirmed(31000));
    }
    @Test void hearingAloneDoesNotGrantVisualConfirmation() {
        var memory = new HuntMemory<String>();
        memory.hear("footstep", 0, 30000, true);
        assertFalse(memory.confirmed(1000));
        memory.see("survivor", 2000, 30000);
        assertTrue(memory.confirmed(2000));
        memory.hear("new noise after forgetting", 40000, 30000, true);
        assertFalse(memory.confirmed(40000));
    }
}
