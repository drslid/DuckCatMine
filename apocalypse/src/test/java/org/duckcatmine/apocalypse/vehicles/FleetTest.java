package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class FleetTest {
    @Test void onlyPatrolArmorDampensRoadImpactsAndBlasts() {
        for (var model : VehicleModel.values())
            assertEquals(model == VehicleModel.PATROL ? 6 : 10,model.impactDamage(10));
    }

    @Test void allBodiesRetainTheirFinishFuelAndIdentityWhenReloaded() {
        for (var model : VehicleModel.values()) {
            var car = new Vehicle(UUID.randomUUID(),null,model,Material.CYAN_CONCRETE,1,65,2,90,8,79);
            var copy = Vehicle.decode(car.id,null,car.encode(),1,65,2,90);
            assertEquals(model,copy.model);
            assertEquals(car.paint,copy.paint);
            assertEquals(car.health,copy.health);
            assertEquals(car.fuel,copy.fuel);
            if (!model.drivable()) continue;
            var body = model.parts(car.paint).stream().filter(p -> p.role().equals(VehicleModel.BODY)).toList();
            assertEquals(1,body.size());
            assertEquals(car.paint,body.getFirst().material());
            assertTrue(model.seatCount() <= Vehicle.SEATS);
            // The historic jeep has a 13 cm roof rack above the clickable cabin.
            assertTrue(VehicleHull.of(model).roof() <= model.hitboxHeight() + (model == VehicleModel.JEEP ? .14 : .01), model::name);
        }
    }
}
