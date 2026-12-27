package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class VehicleAudioTest {
    @Test
    void recordedEnginesFollowTheAuditionedStartIdlePullAndCruise() {
        assertEquals(24, VehicleAudio.RECORDED_START.ticks());
        assertEquals(VehicleAudio.START.action(), VehicleAudio.RECORDED_START.action());
        assertEquals(VehicleAudio.START.volume(), VehicleAudio.RECORDED_START.volume());
        assertEquals(1f, VehicleAudio.RECORDED_START.pitch());
        for (var model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            double limit = .75 * model.speedFactor();
            var idle = VehicleAudio.recordedEngine(0, limit, true);
            var low = VehicleAudio.recordedEngine(.3 * limit, limit, true);
            var high = VehicleAudio.recordedEngine(.8 * limit, limit, true);
            var cruise = VehicleAudio.recordedEngine(limit, limit, false);
            var reverse = VehicleAudio.recordedEngine(-VehiclePhysics.MAX_REVERSE, limit, true);
            assertEquals("idle", idle.action());
            assertEquals(24, idle.ticks());
            assertEquals(.49f, idle.volume());
            assertEquals("rev", low.action());
            assertEquals("rev", high.action());
            assertEquals(26, low.ticks());
            assertEquals(22, high.ticks());
            assertEquals(.80f, low.volume());
            assertEquals(.87f, high.volume(), 1e-6);
            assertEquals("drive", cruise.action());
            assertEquals(20, cruise.ticks());
            assertEquals(24, VehicleAudio.recordedEngine(.5 * limit, limit, false).ticks());
            assertEquals(28, VehicleAudio.recordedEngine(.04 * limit, limit, false).ticks());
            assertEquals("drive", reverse.action());
            assertTrue(reverse.pitch() < cruise.pitch());
        }
    }

    @Test
    void eachRecordedStepPlaysItsFullBodyAndLeavesOnlyTheFade() {
        for (int step = -25; step <= 110; step++) {
            for (boolean pull : new boolean[]{true, false}) {
                var clip = VehicleAudio.recordedEngine(step / 100., .75, pull);
                assertTrue(clip.pitch() >= .85f && clip.pitch() <= 1.2f);
                assertTrue(clip.volume() > 0 && clip.volume() <= 1);
                assertEquals(24, clip.pitch() * clip.ticks(), 1e-5);
                double overlap = 27.2 / clip.pitch() - clip.ticks();
                assertTrue(overlap > 2.5 && overlap < 4, clip.toString());
            }
        }
    }

    @Test
    void theFourVehiclesUseSeparateBanksWithIdleLoadAndCoast() {
        var ids = new HashSet<String>();
        for (var model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            var id = model.soundBank();
            assertTrue(java.util.Set.of("van", "jeep", "sedan", "motorbike").contains(id));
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
                ids.add(clip.id(id));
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
