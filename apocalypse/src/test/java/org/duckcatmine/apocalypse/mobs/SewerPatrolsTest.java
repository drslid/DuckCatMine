package org.duckcatmine.apocalypse.mobs;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SewerPatrolsTest {
    @Test void undergroundCeilingStillRespectsSmallerLocalAndPerTickCaps() {
        assertEquals(3, SewerPatrols.slots(18, 0, 4));
        assertEquals(2, SewerPatrols.slots(18, 4, 4));
        assertEquals(0, SewerPatrols.slots(18, 6, 4));
        assertEquals(0, SewerPatrols.slots(0, 0, 4));
        assertEquals(1, SewerPatrols.slots(3, 2, 4));
        assertEquals(0, SewerPatrols.slots(2, 4, 4));
        assertEquals(1, SewerPatrols.slots(18, 1, 1));
    }

    @Test void aPatrolRunsAboveTheStreetBurstAndCanStillAccelerate() {
        assertTrue(MobService.patrolSpeed(.21) > .34);
        assertTrue(MobService.patrolSpeed(.34) > MobService.patrolSpeed(.21));
        assertEquals(.6, MobService.patrolSpeed(.6));
        assertEquals(.18, MobService.patrolSpeed(.1), .00001);
    }
}
