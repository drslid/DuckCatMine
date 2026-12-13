package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

class VehicleClingersTest {
    @Test void rotatesWithBothSidesOnEveryVehicleAtNegativeCoordinates() {
        for (VehicleModel model : new VehicleModel[]{VehicleModel.SEDAN, VehicleModel.MOTORBIKE, VehicleModel.VAN, VehicleModel.JEEP}) {
            for (float yaw : new float[]{0, 90, 180, -90, 38, -217}) {
                Vehicle car = vehicle(model, yaw);
                for (int side : new int[]{1, -1}) {
                    Location anchor = VehicleClingers.anchor(car, side);
                    assertEquals(side, VehicleClingers.contact(car, "runner", anchor));
                    assertEquals(side, VehicleClingers.contact(car, "jumper", anchor));
                    assertEquals(0, VehicleClingers.contact(car, "walker", anchor));
                    assertEquals(0, VehicleClingers.contact(car, "runner", anchor.add(0, 2, 0)));
                }
            }
        }
    }

    @Test void bumperAndDistantInfectedCannotCatchTheDoor() {
        Vehicle car = vehicle(VehicleModel.SEDAN, 90);
        assertEquals(0, VehicleClingers.contact(car, "jumper", new Location(null, car.x - 2, car.y, car.z)));
        assertEquals(0, VehicleClingers.contact(car, "runner", new Location(null, car.x, car.y, car.z + 3)));
        assertEquals(1, VehicleClingers.contact(car, "runner", new Location(null, car.x, car.y, car.z + 1)));
        assertEquals(-1, VehicleClingers.contact(car, "runner", new Location(null, car.x, car.y, car.z - 1)));
    }

    @Test void aJumperCanCatchAFasterOrHigherFlankInEitherDirection() {
        Vehicle car = vehicle(VehicleModel.JEEP, 0);
        Location anchor = VehicleClingers.anchor(car, 1);
        for (double direction : new double[]{1, -1}) {
            car.speed = direction * .50;
            Location high = anchor.clone().add(0, 1.4, 0);
            assertEquals(1, VehicleClingers.contact(car, "jumper", high));
            assertEquals(0, VehicleClingers.contact(car, "runner", high));
            assertEquals(1, VehicleClingers.contact(car, "runner", anchor));
            car.speed = direction * .60;
            assertEquals(0, VehicleClingers.contact(car, "runner", anchor));
            assertEquals(1, VehicleClingers.contact(car, "jumper", anchor));
            car.speed = direction * .71;
            assertEquals(0, VehicleClingers.contact(car, "jumper", anchor));
        }
    }

    private Vehicle vehicle(VehicleModel model, float yaw) {
        Vehicle car = new Vehicle(UUID.randomUUID(), null, model, null, -30.5, 65.2, -15.75, yaw, 10, 100);
        car.speed = .25;
        return car;
    }
}
