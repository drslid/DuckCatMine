package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VehiclePositionsTest {
    @Test void prioritizesPassengersOverParkedCarsAndSkipsMissingBodies() {
        var fleet = new ArrayList<Vehicle>();
        Vehicle unloaded = car(VehicleModel.VAN);
        fleet.add(unloaded);
        for (int i = 0; i < 256; i++) fleet.add(car(VehicleModel.SEDAN));
        Vehicle ridden = car(VehicleModel.MOTORBIKE);
        ridden.riders[1] = UUID.randomUUID();
        fleet.add(ridden);
        var positions = VehicleService.positions(fleet, vehicle -> vehicle != unloaded);
        assertEquals(256, positions.size());
        assertTrue(positions.stream().noneMatch(p -> p.id().equals(unloaded.id.toString())));
        assertEquals(new VehicleService.Position(ridden.id.toString(), -1, 65, -17, "motorbike", "moto", true, 90),
                positions.getFirst());
        assertFalse(positions.getLast().occupied());
    }

    private Vehicle car(VehicleModel model) {
        return new Vehicle(UUID.randomUUID(), null, model, null, -.2, 65.2, -16.3, 90, 0, 100);
    }
}
