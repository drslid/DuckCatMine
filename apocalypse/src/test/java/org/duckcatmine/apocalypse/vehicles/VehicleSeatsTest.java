package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class VehicleSeatsTest {
    @Test void followersNeverTakeTheWheelOrReplaceAnotherRider() {
        for (VehicleModel model : VehicleModel.values()) {
            Vehicle car = new Vehicle(UUID.randomUUID(), null, model, null, 0, 64, 0, 0, 10, 100);
            if (!model.drivable()) {
                assertEquals(-1, car.freeSeat(true));
                continue;
            }
            for (int i = 1; i < model.seatCount(); i++) {
                assertEquals(i, car.freeSeat(true));
                car.riders[i] = UUID.randomUUID();
            }
            assertEquals(-1, car.freeSeat(true));
            assertEquals(0, car.freeSeat(false));
            car.riders[0] = UUID.randomUUID();
            assertEquals(-1, car.freeSeat(false));
            car.riders[1] = null;
            assertEquals(1, car.freeSeat(true));
            car.burning = true;
            assertEquals(-1, car.freeSeat(true));
        }
    }
}
