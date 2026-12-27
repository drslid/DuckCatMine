package org.duckcatmine.apocalypse.survivors;

import static org.junit.jupiter.api.Assertions.*;
import org.duckcatmine.apocalypse.survivors.EscortRoute.Step;
import org.junit.jupiter.api.Test;

class EscortRouteTest {
    @Test void goesAwayFromLeaderToReachTheDoorAndStopsOneStepShort() {
        var route = EscortRoute.find(new Step(-2,64,-4), new Step(0,64,-4),
                (from,x,z) -> x == -1 && z != -9 ? null : new Step(x,64,z));
        assertEquals(11,route.size());
        assertTrue(route.contains(new Step(-1,64,-9)));
        assertEquals(new Step(0,64,-5),route.getLast());
    }

    @Test void differentFloorsAtSameCoordinatesRequireTheStairs() {
        var route = EscortRoute.find(new Step(0,64,0), new Step(0,67,0), (from,x,z) -> {
            if (z==0 && x>=0 && x<=3 && from.y()==64) return new Step(x,64,z);
            if (x==3 && z>=1 && z<=3 && Math.abs(64+z-from.y())<=1) return new Step(x,64+z,z);
            if (from.y()==67 && (z==3 || x==0)) return new Step(x,67,z);
            return null;
        });
        assertTrue(route.contains(new Step(3,65,1)));
        assertEquals(new Step(0,67,1),route.getLast());
    }

    @Test void sealedRoomDoesNotCauseWallHuggingOrUnboundedSearch() {
        int[] reads={0};
        var route = EscortRoute.find(new Step(1,64,0),new Step(3,64,0),(from,x,z)-> {
            reads[0]++;
            return x==2 ? null : new Step(x,64,z);
        });
        assertTrue(route.isEmpty());
        assertTrue(reads[0]<=2560);
    }
}
