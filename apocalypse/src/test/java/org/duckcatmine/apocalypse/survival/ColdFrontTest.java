package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;
import static org.duckcatmine.apocalypse.survival.ColdFront.Phase.*;
import org.junit.jupiter.api.Test;

class ColdFrontTest {
    private final ColdFront front = new ColdFront();

    @Test void vacantCityAndPausedClockDoNotConsumeAutomaticFronts() {
        front.advance(400_000, false, true, 300_000, 60_000);
        assertEquals(300, front.secondsLeft(true, 300_000));
        front.advance(300_000, true, true, 300_000, 60_000);
        assertEquals(WARNING, front.phase());
        front.advance(70_000, false, true, 300_000, 60_000);
        assertEquals(30, front.secondsLeft(true, 300_000));
        front.advance(29_999, true, true, 300_000, 60_000);
        assertEquals(1, front.secondsLeft(true, 300_000));
        front.advance(1, true, true, 300_000, 60_000);
        assertEquals(ACTIVE, front.phase());
        front.advance(120_000, false, true, 300_000, 60_000);
        front.advance(0, true, true, 300_000, 60_000);
        assertEquals(60, front.secondsLeft(true, 300_000));
        front.advance(60_000, true, true, 300_000, 60_000);
        assertEquals(IDLE, front.phase());
        assertEquals(300, front.secondsLeft(true, 300_000));
    }

    @Test void manualFrontRunsInEmptyCityWithoutEnablingAutomaticWaves() {
        front.advance(500_000, true, false, 300_000, 60_000);
        assertEquals(0, front.secondsLeft(false, 300_000));
        assertTrue(front.start(180_000, true));
        assertFalse(front.start(60_000, true));
        front.advance(30_000, false, false, 300_000, 60_000);
        assertEquals(ACTIVE, front.phase());
        assertFalse(front.start(60_000, true));
        assertEquals(180, front.secondsLeft(false, 300_000));
        front.advance(180_000, false, false, 300_000, 60_000);
        assertEquals(IDLE, front.phase());
        assertEquals(0, front.secondsLeft(false, 300_000));
    }

    @Test void manualStopAndRebindingResetTheWholeCycle() {
        front.start(60_000, true);
        front.advance(29_000, true, true, 300_000, 60_000);
        front.reset();
        front.advance(300_000, false, true, 300_000, 60_000);
        assertEquals(IDLE, front.phase());
        assertEquals(300, front.secondsLeft(true, 300_000));
        front.advance(999_999, true, true, 300_000, 60_000);
        assertEquals(WARNING, front.phase());
        assertEquals(30, front.secondsLeft(true, 300_000));
    }

    @Test void oneWarningAfterALongStallAndNoReschedulingAnActiveWave() {
        front.advance(2_000_000, true, true, 300_000, 180_000);
        front.advance(30_000, true, false, 600_000, 60_000);
        assertEquals(ACTIVE, front.phase());
        assertEquals(180, front.secondsLeft(false, 600_000));
        front.advance(180_000, true, false, 600_000, 60_000);
        assertEquals(IDLE, front.phase());
        front.advance(900_000, true, false, 300_000, 60_000);
        assertEquals(IDLE, front.phase());
    }

    @Test void exposureRequiresFortyFiveSamplesAndNoiseIsRateLimited() {
        var gauge = new ColdFront.Exposure();
        for (int i = 1; i < 45; i++) assertFalse(gauge.sample(i * 1000L, false));
        assertTrue(gauge.sample(45_000, false));
        assertEquals(100, gauge.percent());
        assertFalse(gauge.sample(56_999, false));
        assertTrue(gauge.sample(57_000, false));
        assertFalse(gauge.sample(80_000, true));
        assertTrue(gauge.percent() < 100);
        for (int i = 1; i <= 8; i++) assertFalse(gauge.sample(80_000 + i * 1000L, true));
        assertEquals(0, gauge.percent());
    }
}
