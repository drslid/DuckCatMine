package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MetroScreensTest {
    @Test void eachDoorOpensTwoBlocksOnlyOnTheServedSideInAllFourDirections() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var rail = leg.platform();
            var pose = table.carPose(leg.departure());
            for (int served : new int[]{-1, 1}) for (int side : new int[]{-1, 1})
                for (int car : new int[]{-2, 2}) for (int end : new int[]{-1, 1})
                    for (int step = 0; step <= 10; step++) {
                        float open = step / 10f;
                        var leaf = MetroScreens.leaf(rail, side, car, end, served * open);
                        var offset = leaf.getTranslation();
                        var size = leaf.getScale();
                        var centre = MetroCabin.local(pose, pose.x() + offset.x + size.x / 2,
                                pose.z() + offset.z + size.z / 2);
                        double length = rail.dx() == 0 ? size.z : size.x;
                        double depth = rail.dx() == 0 ? size.x : size.z;
                        assertEquals(1, length, 1e-6);
                        assertTrue(side * centre.x() - depth / 2 > MetroCar.HALF_WIDTH);
                        assertEquals(served == side ? open : 0, end * (centre.z() - car) - length / 2, 1e-6);
                    }
        }
    }

    @Test void screensReachThePlatformEndsButClearBothM1Turnarounds() {
        for (var table : MetroTimetable.LINES) for (var leg : table.legs) {
            var rail = leg.platform();
            for (int direction : new int[]{-1, 1}) {
                float limit = MetroScreens.reach(rail, direction);
                boolean bend = rail.stop().line().equals("M1")
                        && Math.abs(rail.x() + direction * rail.dx() * 15) == Metro.END;
                assertEquals(bend ? 11.5f : 14.5f, limit);
                for (int i = 0; i <= 1700; i++) {
                    var car = table.carPose(leg.departure() + direction * i / 100d);
                    double along = Math.abs((car.x() - rail.x() - .5) * rail.dx() + (car.z() - rail.z() - .5) * rail.dz());
                    double across = Math.abs((car.x() - rail.x() - .5) * rail.dz() - (car.z() - rail.z() - .5) * rail.dx());
                    double c = Math.abs(car.dx() * rail.dx() + car.dz() * rail.dz());
                    double s = Math.abs(car.dx() * rail.dz() - car.dz() * rail.dx());
                    assertTrue(along - c * MetroCar.HALF_LENGTH - s * MetroCar.HALF_WIDTH > limit
                            || across + s * MetroCar.HALF_LENGTH + c * MetroCar.HALF_WIDTH < .925);
                }
            }
        }
    }
}
