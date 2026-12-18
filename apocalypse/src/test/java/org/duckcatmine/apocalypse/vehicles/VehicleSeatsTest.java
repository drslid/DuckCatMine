package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.World;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class VehicleSeatsTest {
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    @Test void onlyOccupantsLoseTheBoardingHitboxAndEachGetsItBackOnExit() {
        var plugin = stub(Plugin.class, (p, method, args) -> null);
        var door = stub(Interaction.class, (p, method, args) -> null);
        UUID doorId = UUID.randomUUID(), viewerId = UUID.randomUUID();
        var world = stub(World.class, (p, method, args) -> doorId.equals(args[0]) ? door : null);
        var changes = new ArrayList<String>();
        var player = stub(Player.class, (p, method, args) -> {
            if (method.getName().equals("getUniqueId")) return viewerId;
            assertSame(plugin, args[0]);
            assertSame(door, args[1]);
            changes.add(method.getName());
            return null;
        });
        for (VehicleModel model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            var car = new Vehicle(UUID.randomUUID(), world, model, null, 0, 64, 0, 0, 10, 100);
            car.interaction = doorId;
            for (int seat = 0; seat < model.seatCount(); seat++) {
                changes.clear();
                car.riders[(seat + 1) % model.seatCount()] = UUID.randomUUID();
                car.syncDoor(plugin, player);
                car.riders[seat] = viewerId;
                car.syncDoor(plugin, player);
                car.riders[seat] = null;
                car.syncDoor(plugin, player);
                assertEquals(List.of("showEntity", "hideEntity", "showEntity"), changes, model + " seat " + seat);
            }
        }
    }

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
