package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class VehicleAudioTest {
    @Test
    void theFourVehiclesUseSeparateBanksWithIdleLoadAndCoast() {
        var ids = new HashSet<String>();
        for (var model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            var id = model.name().toLowerCase(Locale.ROOT);
            double max = .75 * model.speedFactor();
            var idle = VehicleAudio.engine(0, max, true);
            var rolling = VehicleAudio.engine(.4 * max, max, false);
            var pulling = VehicleAudio.engine(.4 * max, max, true);
            assertEquals("idle", idle.action());
            assertEquals("drive", rolling.action());
            assertEquals("rev", pulling.action());
            assertTrue(idle.volume() < rolling.volume() && rolling.volume() < pulling.volume());
            assertEquals(idle, VehicleAudio.engine(-.003, max, false));
            for (var clip : new VehicleAudio.Clip[]{idle, rolling, pulling, VehicleAudio.START, VehicleAudio.STOP, VehicleAudio.HORN})
                assertTrue(ids.add(clip.id(id)));
        }
        assertEquals(24, ids.size());
        assertEquals(12, VehicleAudio.START.ticks());
    }

    @Test
    void changingPitchKeepsTheFadeOverlappingAndNeverLeavesAHole() {
        for (int step = -25; step <= 110; step++) {
            for (boolean pull : new boolean[]{true, false}) {
                var clip = VehicleAudio.engine(step / 100., .75, pull);
                assertTrue(clip.pitch() >= .5f && clip.pitch() <= 2);
                assertTrue(clip.volume() > 0 && clip.volume() <= 1);
                double overlap = 14.4 / clip.pitch() - clip.ticks();
                assertTrue(overlap > 1 && overlap < 4, clip.toString());
            }
        }
    }

    @Test
    void upshiftsLowerTheToneWhileReverseStaysInLowGear() {
        assertTrue(VehicleAudio.engine(.33, 1, true).pitch() > VehicleAudio.engine(.36, 1, true).pitch());
        assertTrue(VehicleAudio.engine(.69, 1, true).pitch() > VehicleAudio.engine(.71, 1, true).pitch());
        assertEquals("drive", VehicleAudio.engine(-.14, 1, true).action());
        assertTrue(VehicleAudio.engine(-.17, 1, true).pitch() > VehicleAudio.engine(-.04, 1, true).pitch());
        assertTrue(VehicleAudio.engine(.23, 1, false).pitch() < VehicleAudio.engine(.71, 1, false).pitch());
    }
}
