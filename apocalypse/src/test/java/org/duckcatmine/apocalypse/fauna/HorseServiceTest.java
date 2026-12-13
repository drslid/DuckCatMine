package org.duckcatmine.apocalypse.fauna;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class HorseServiceTest {
    @Test
    void onlyNearbySoundsStartleAHorse() {
        assertTrue(HorseService.reacts(12 * 12, 12, null, 0));
        assertFalse(HorseService.reacts(145, 12, null, 0));
        assertFalse(HorseService.reacts(0, 0, null, 0));
        assertFalse(HorseService.reacts(0, Double.NaN, null, 0));
    }

    @Test
    void repeatedSoundsCannotLockAHorseInTheRearingPose() {
        assertFalse(HorseService.reacts(1, 20, 200L, 200 + HorseService.REAR_MS));
        assertFalse(HorseService.reacts(1, 20, 200L, 6199));
        assertTrue(HorseService.reacts(1, 20, 200L, 6200));
    }
}
