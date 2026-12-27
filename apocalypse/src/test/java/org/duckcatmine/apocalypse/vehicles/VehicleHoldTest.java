package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.util.UUID;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

class VehicleHoldTest {
    private Vehicle car(VehicleModel model) {
        return new Vehicle(UUID.randomUUID(), null, model, null, -15.75, 64.5, 23.75, 0, 5, 50);
    }

    @Test void rearFollowsTheVehicleAtAnyYawAndExcludesTheHoodRoofAndRoadside() {
        for (var model : VehicleModel.values()) {
            if (model == VehicleModel.MOTORBIKE) continue;
            Vehicle car = car(model);
            for (float yaw : new float[] { 0, 90, 180, 270, -90, 45, 122, 401 }) {
                car.yaw = yaw;
                double dx = Math.sin(Math.toRadians(yaw)), dz = -Math.cos(Math.toRadians(yaw));
                double x = car.x + dx * (model.halfLength() + 1), z = car.z + dz * (model.halfLength() + 1);
                assertTrue(VehicleHold.atRear(car, x, car.y, z));
                assertTrue(VehicleHold.atRear(car, x + dz, car.y + .5, z - dx));
                assertFalse(VehicleHold.atRear(car, car.x - dx * 3, car.y, car.z - dz * 3));
                assertFalse(VehicleHold.atRear(car, x, car.y + 2, z));
                assertFalse(VehicleHold.atRear(car, x + dz * 2, car.y, z - dx * 2));
                assertFalse(VehicleHold.atRear(car, x + dx * 2.1, car.y, z + dz * 2.1));
            }
        }
    }

    @Test void parkedMeansStationaryWithNoEngineOrPassengersAnywhere() {
        var van = car(VehicleModel.VAN);
        van.x = van.z = 0;
        assertTrue(van.stationary());
        van.speed = -.01;
        assertFalse(van.stationary());
        van.speed = 0;
        van.engineOn = true;
        assertFalse(van.stationary());
        van.engineOn = false;
        van.burning = true;
        assertFalse(van.stationary());
        van.burning = false;
        van.fall = .1;
        assertFalse(van.stationary());
        van.fall = 0;
        van.riders[3] = UUID.randomUUID();
        assertFalse(van.stationary());
        van.riders[3] = null;
        assertTrue(van.stationary());
    }

    @Test void wrecksPermitTakingItemsAndPreventDepositsIncludingSwaps() {
        assertTrue(VehicleHold.withdrawal(true, InventoryAction.PICKUP_ALL));
        assertTrue(VehicleHold.withdrawal(true, InventoryAction.MOVE_TO_OTHER_INVENTORY));
        assertTrue(VehicleHold.withdrawal(false, InventoryAction.PLACE_ALL));
        assertFalse(VehicleHold.withdrawal(false, InventoryAction.MOVE_TO_OTHER_INVENTORY));
        for (var action : new InventoryAction[]{ InventoryAction.HOTBAR_SWAP,
                InventoryAction.SWAP_WITH_CURSOR, InventoryAction.PLACE_ONE, InventoryAction.PLACE_FROM_BUNDLE,
                InventoryAction.PLACE_ALL_INTO_BUNDLE, InventoryAction.UNKNOWN })
            assertFalse(VehicleHold.withdrawal(true, action));
    }

    @Test void restorePreservesOldCapacityOnWreckAndExpandsOnlyWhenThereIsRoom() {
        byte[] car = emptySlots(9), van = emptySlots(27);
        assertEquals(9, VehicleHold.checkedSlots(car, VehicleModel.SEDAN));
        assertEquals(27, VehicleHold.checkedSlots(car, VehicleModel.VAN));
        assertEquals(27, VehicleHold.checkedSlots(van, VehicleModel.WRECK));
        assertEquals(36, VehicleHold.checkedSlots(emptySlots(36), VehicleModel.PICKUP));
        assertEquals(54, VehicleHold.checkedSlots(emptySlots(54), VehicleModel.TRUCK));
        assertEquals(54, VehicleHold.checkedSlots(emptySlots(54), VehicleModel.WRECK));
        assertThrows(IllegalArgumentException.class, () -> VehicleHold.checkedSlots(emptySlots(54), VehicleModel.PICKUP));
        assertThrows(IllegalArgumentException.class, () -> VehicleHold.checkedSlots(van, VehicleModel.JEEP));
        assertThrows(IllegalArgumentException.class, () -> VehicleHold.checkedSlots(car, VehicleModel.MOTORBIKE));
    }

    @Test void refusesBrokenPayloadsBeforeDeserializationOrOverwriting() {
        for (byte[] bytes : new byte[][] {
                new byte[0], emptySlots(10), emptySlots(63),
                ByteBuffer.wrap(emptySlots(9)).put(0, (byte) 2).array(),
                ByteBuffer.wrap(emptySlots(9)).putInt(1, Integer.MAX_VALUE).array(),
                ByteBuffer.wrap(emptySlots(9)).putInt(5, Integer.MAX_VALUE).array(),
                ByteBuffer.wrap(emptySlots(9)).putInt(5, -1).array(),
                ByteBuffer.wrap(emptySlots(9)).putInt(5, 1).array(),
                ByteBuffer.wrap(emptySlots(18)).putInt(1, 9).array() })
            assertThrows(IllegalArgumentException.class, () -> VehicleHold.checkedSlots(bytes, VehicleModel.WRECK));
    }

    private static byte[] emptySlots(int slots) {
        return ByteBuffer.allocate(5 + 4 * slots).put((byte) 1).putInt(slots).array();
    }
}
