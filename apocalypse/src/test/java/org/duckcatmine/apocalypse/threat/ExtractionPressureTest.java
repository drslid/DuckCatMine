package org.duckcatmine.apocalypse.threat;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExtractionPressureTest {
    private static Location roof() { return new Location(null, 142.5, 80, -141.5); }

    @Test void sixWavesAccelerateWithoutStartingABossOrDuplicatingTheFirstTick() {
        var pressure = new ExtractionPressure(roof());
        var times = new ArrayList<Integer>();
        var sizes = new ArrayList<Integer>();
        for (int second = 0; second <= 120; second++) {
            var wave = pressure.advance(second);
            assertTrue(pressure.advance(second).isEmpty());
            if (wave.isEmpty()) continue;
            times.add(second);
            sizes.add(wave.size());
            assertTrue(wave.contains("runner"));
            assertEquals(second >= 30, wave.contains("spitter"));
            assertEquals(second >= 75, wave.contains("breaker"));
            assertFalse(wave.contains("nemesis"));
        }
        assertEquals(List.of(0, 30, 55, 75, 90, 105), times);
        assertEquals(List.of(2, 2, 3, 3, 4, 4), sizes);
    }

    @Test void lateTicksSkipBacklogAndNeverSpawnAtTheDeadline() {
        var pressure = new ExtractionPressure(roof());
        assertTrue(pressure.advance(-1).isEmpty());
        assertEquals(List.of("runner", "runner"), pressure.advance(0));
        assertEquals(List.of("breaker", "runner", "spitter"), pressure.advance(76));
        assertTrue(pressure.advance(30).isEmpty());
        assertTrue(pressure.advance(89).isEmpty());
        assertTrue(pressure.advance(120).isEmpty());
        assertEquals(2, new ExtractionPressure(roof()).advance(0).size());
    }

    @Test void sirenIsAFixedLeadWithoutSiegeConfirmationAndCannotStealADiversion() {
        var center = roof();
        var pressure = new ExtractionPressure(center);
        center.add(10, 0, 0);
        var hunt = new HuntMemory<Location>();
        assertTrue(pressure.guide(null, hunt, 1000));
        assertEquals(roof(), hunt.goal(1000));
        assertFalse(hunt.confirmed(1000));
        assertEquals(HuntMemory.State.ALERT, hunt.state(1000));
        assertTrue(hunt.divert(center, 1250, 4000));
        assertFalse(pressure.guide(null, hunt, 3000));
        assertSame(center, hunt.goal(3000));
        assertTrue(pressure.guide(null, hunt, 4000));
        assertEquals(roof(), hunt.goal(4000));
        assertNull(hunt.goal(5000));
    }
}
