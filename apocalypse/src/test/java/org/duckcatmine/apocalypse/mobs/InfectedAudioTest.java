package org.duckcatmine.apocalypse.mobs;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import static org.duckcatmine.apocalypse.mobs.InfectedAudio.*;
import static org.junit.jupiter.api.Assertions.*;

class InfectedAudioTest {
    private static Location at(double x, double y, double z) {
        return new Location(null, x, y, z);
    }

    @Test void voicesAreStrongUpCloseThenDropRapidlyForEachListener() {
        Location mob = at(12, 72, -10);
        var near = VOICE.mix(at(10, 72, -10), mob, 1);
        assertEquals(mob, near.at());
        assertEquals(1f, near.volume());
        assertEquals(.5f, VOICE.mix(at(20, 72, -10), mob, 1).volume());
        assertEquals(.129f, VOICE.mix(at(12, 56, -10), mob, 1).volume(), .001);
        assertNull(VOICE.mix(at(12, 72, 14), mob, 1));
    }

    @Test void eachProfileIsBoundedAndFadesToSilence() {
        for (InfectedAudio profile : values()) {
            float previous = 1;
            assertEquals(1, profile.gain(3));
            for (double d = 0; d <= 321; d += .125) {
                float gain = profile.gain(d);
                assertTrue(gain >= 0 && gain <= previous);
                previous = gain;
            }
            assertEquals(0, previous);
        }
        assertEquals(0, STEP.gain(12));
        assertEquals(0, CRY.gain(64));
        assertTrue(ROAR.gain(80) < .06 && ROAR.gain(80) > ROAR.gain(120));
        assertTrue(ROAR.gain(120) > 0);
        assertEquals(0, ROAR.gain(160));
        assertTrue(COLUMN.gain(240) > 0 && COLUMN.gain(240) < .03);
        assertEquals(0, COLUMN.gain(320));
    }

    @Test void remoteCuesKeepTheirBearingButUseTheFullThreeDimensionalDistance() {
        Location listener = at(-40, 65, 50), mob = at(8, 29, -30);
        var cue = ROAR.mix(listener, mob, .75f);
        assertEquals(ROAR.gain(100) * .75f, cue.volume(), 1e-6);
        assertEquals(-40 + 3.84, cue.at().getX(), 1e-6);
        assertEquals(65 - 2.88, cue.at().getY(), 1e-6);
        assertEquals(50 - 6.4, cue.at().getZ(), 1e-6);
        assertEquals(at(-40, 65, 50), listener);
        assertEquals(at(8, 29, -30), mob);
    }

    @Test void noBoostBeyondClientLimitAndNoInvalidOrSilentPackets() {
        Location here = at(1, 25, -3);
        assertEquals(1, CRY.mix(here, here, 5).volume());
        assertNull(CRY.mix(here, here, 0));
        assertNull(VOICE.mix(here, at(Double.NaN, 0, 0), 1));
        assertNull(VOICE.mix(here, here, Float.NaN));
    }
}
