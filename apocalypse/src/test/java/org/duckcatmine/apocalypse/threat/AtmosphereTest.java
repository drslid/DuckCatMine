package org.duckcatmine.apocalypse.threat;

import static org.duckcatmine.apocalypse.threat.Atmosphere.Event.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class AtmosphereTest {
    @Test void noticePrecedesEffectsAndDurationStartsAtActualActivation() {
        var sky = new Atmosphere();
        assertTrue(sky.announce(ECLIPSE, 1_000, 2, 120));
        assertEquals(20, sky.secondsLeft(1_001));
        assertFalse(sky.announce(RAIN, 4_000, 2, 100));
        assertFalse(sky.active(ECLIPSE));
        assertFalse(sky.begin(20_999));
        assertTrue(sky.begin(22_000));
        assertFalse(sky.begin(22_001));
        assertTrue(sky.active(ECLIPSE));
        assertFalse(sky.stale(2));
        assertTrue(sky.stale(3));
        assertEquals(.5f, sky.remaining(82_000));
        assertFalse(sky.expired(141_999));
        assertTrue(sky.expired(142_000));
        sky.clear();
        assertFalse(sky.busy());
        assertFalse(sky.stale(3));
        assertFalse(sky.expired(150_000));
    }

    @Test void cancelDuringWarningAndLeaveEndOfMarchToColumn() {
        var sky = new Atmosphere();
        sky.announce(RAIN, 0, 3, 60);
        sky.clear();
        assertFalse(sky.begin(20_000));
        assertTrue(sky.announce(MIGRATION, 21_000, 3, 0));
        assertTrue(sky.begin(41_000));
        assertFalse(sky.expired(120_000));
        assertTrue(Float.isFinite(sky.remaining(41_000)));
    }

    @Test void rotatesEligibleEventsEvenOnStormyNights() {
        var sky = new Atmosphere();
        var random = new Random(11);
        Atmosphere.Event previous = null;
        for (boolean avenue : new boolean[]{true, true, false, false}) {
            var pending = EnumSet.allOf(Atmosphere.Event.class);
            if (!avenue) pending.remove(MIGRATION);
            while (!pending.isEmpty()) {
                var event = sky.draw(random, true, true, avenue);
                assertNotEquals(previous, event);
                previous = event;
                assertTrue(pending.remove(event));
                sky.announce(event, 0, 2, 60);
                assertTrue(sky.begin(20_000));
                sky.clear();
            }
        }
    }
}
