package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.junit.jupiter.api.Test;

class BoatPassageTest {
    @Test void noReplayOfGarageMotorcyclesOrRepeatedMooring() {
        assertTrue(VehicleService.current(8,0,0));
        assertFalse(VehicleService.current(7,0,0));
        assertFalse(VehicleService.current(null,0,0));
        var chunks = new HashSet<String>();
        for (var berth : BoatPassage.BERTHS) {
            int cx = berth.x() >> 4, cz = berth.z() >> 4;
            assertTrue(chunks.add(cx+","+cz));
            assertFalse(VehicleService.current(8,cx,cz));
            assertTrue(VehicleService.current(9,cx,cz));
            assertTrue(VehicleService.current(10,cx,cz));
            assertSame(berth,BoatPassage.berth(cx,cz));
            assertTrue(VehicleHull.clear(berth.model(),berth.x()+.5,berth.z()+.5,berth.yaw(),
                    (x,z) -> (x >> 4) == cx && (z >> 4) == cz));
        }
    }

    @Test void readyForTheHarbourAndForTheRiver() {
        var city = CityLayout.of(4242,true,true,6);
        for (var berth : BoatPassage.BERTHS) {
            assertTrue(VehicleHull.clear(berth.model(),berth.x()+.5,berth.z()+.5,berth.yaw(),
                    (x,z) -> city.flooded(x,z) && city.terrain().height(x,z)
                            <= (berth.model() == VehicleModel.SPEEDBOAT ? 60 : 61)),berth::toString);
        }
        assertTrue(VehicleModel.SPEEDBOAT.speedFactor() > VehicleModel.RIVER_PATROL.speedFactor());
        assertTrue(VehicleModel.RIVER_PATROL.holdSlots() > VehicleModel.SPEEDBOAT.holdSlots());
        assertFalse(VehicleModel.HULK.drivable());
        assertTrue(VehicleModel.HULK.afloat());
    }

    @Test void anIsolatedPileStopsBowSternAndMidshipWhileTurning() {
        for (var model : new VehicleModel[]{VehicleModel.SPEEDBOAT, VehicleModel.RIVER_PATROL}) {
            for (float yaw : new float[]{0,45,-45,90,135,180}) {
                for (int end : new int[]{-2,0,2}) {
                    int x = (int)Math.floor(-7.5 - end*Math.sin(Math.toRadians(yaw)));
                    int z = (int)Math.floor(-4.5 + end*Math.cos(Math.toRadians(yaw)));
                    assertFalse(VehicleHull.clear(model,-7.5,-4.5,yaw,(i,j) -> i!=x || j!=z));
                }
                assertTrue(VehicleHull.clear(model,-7.5,-4.5,yaw,(i,j) -> i!=-4 || j!=-5));
            }
        }
    }
}
