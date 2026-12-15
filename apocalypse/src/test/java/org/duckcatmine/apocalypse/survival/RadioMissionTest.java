package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.junit.jupiter.api.Test;

class RadioMissionTest {
    @Test
    void theBusLineVisitsThreeGeneratedLandmarksAndReturnsToTheExposedBusTerminus() {
        for (long seed : new long[] {1, -72235, Long.MAX_VALUE}) {
            CityLayout layout = CityLayout.of(seed);
            var route = RadioMission.route(layout, -2, 4);
            assertEquals(List.of("pharmacy", "supermarket", "gas_station", "terminus"),
                    route.stream().map(CityLayout.Landmark::kind).toList());
            assertEquals(route, RadioMission.route(layout, -2, 4));
            assertEquals(new CityLayout.Landmark("terminus", "Place du terminus", -2, 4), route.getLast());
            int x = -2, z = 4;
            for (var stop : route.subList(0, 3)) {
                assertTrue(layout.landmarks().contains(stop));
                assertEquals(layout.nearest(stop.kind(), x, z), stop);
                assertTrue(Math.hypot(x - stop.x(), z - stop.z()) > 2 * RadioMission.RANGE);
                x = stop.x();
                z = stop.z();
            }
        }
    }

    @Test
    void tuningRequiresThreeUninterruptedSecondsWithinTheSignal() {
        var radio = new RadioMission.Tuning();
        assertEquals(0, radio.listen(0, true, true));
        assertEquals(2999, radio.listen(2999, true, true));
        assertEquals(0, radio.listen(3000, false, true));
        assertEquals(0, radio.listen(3100, true, true));
        assertEquals(0, radio.listen(6100, true, false));
        assertEquals(0, radio.listen(6200, true, true));
        assertEquals(2800, radio.listen(9000, true, true));
        assertEquals(3000, radio.listen(9200, true, true));
        assertEquals(3000, radio.listen(9900, true, true));
    }
}
