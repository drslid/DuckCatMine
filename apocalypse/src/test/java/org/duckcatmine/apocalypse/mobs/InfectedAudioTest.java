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
        assertEquals(.2f, VOICE.mix(at(17, 72, -10), mob, 1).volume());
        assertEquals(.03846f, VOICE.mix(at(20, 72, -10), mob, 1).volume(), .001);
        assertEquals(.0122f, VOICE.mix(at(12, 60, -10), mob, 1).volume(), .001);
        assertNull(VOICE.mix(at(12, 56, -10), mob, 1));
        assertNull(VOICE.mix(at(12, 72, 6), mob, 1));
    }

    @Test void voicesRemainAtTheRealSourceAcrossFloorsAndWithQuieterPackCues() {
        Location mob = at(12, 72, -10);
        var above = VOICE.mix(at(12, 85, -10), mob, .82f);
        var diagonal = VOICE.mix(at(15, 76, 2), mob, 1);
        assertEquals(mob, above.at());
        assertEquals(mob, diagonal.at());
        assertEquals(diagonal.volume() * .82f, above.volume(), 1e-6);
        assertTrue(above.volume() > 0 && above.volume() < .025);
        assertNull(VOICE.mix(at(24, 84, -10), mob, 1));
    }

    @Test void warningsCarryBeyondOrdinaryGroansWithoutKeepingTheirCloseVolume() {
        Location source = at(0, 64, 0), target = at(20, 64, 0);
        assertNull(VOICE.mix(target, source, 1));
        assertTrue(ACTION.mix(target, source, 1).volume() > .05f);
        assertEquals(0, ACTION.gain(24));
        assertEquals(.03566f, CRY.gain(16), .001);
        assertTrue(CRY.gain(32) < .03 && CRY.gain(32) > 0);
        assertEquals(.12886f, ROAR.gain(16), .001);
        assertTrue(ROAR.gain(32) < .11 && ROAR.gain(32) > CRY.gain(32));
    }

    @Test void wallsMuffleLocalVoicesButPreserveDirectionalWarnings() {
        for (InfectedAudio profile : values()) assertEquals(1f, profile.transmission(false));
        assertEquals(.3f, VOICE.transmission(true));
        assertEquals(.3f, STEP.transmission(true));
        assertEquals(.65f, ACTION.transmission(true));
        assertEquals(.8f, CRY.transmission(true));
        assertEquals(1f, ROAR.transmission(true));
        assertEquals(1f, COLUMN.transmission(true));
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
        assertEquals(0, CRY.gain(48));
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
