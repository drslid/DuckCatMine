package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class VehicleHullTest {
    private static final double X = -25.5, Y = 68, Z = -48.125;

    @Test void visibleBodyIncludesWheelsBumpersAndSpareBeyondWheelProbes() {
        var car = VehicleHull.of(VehicleModel.SEDAN);
        assertEquals(.97, car.side(), .001);
        assertEquals(2.16, car.front(), .001);
        assertEquals(2.52, VehicleHull.of(VehicleModel.VAN).rear(), .001);
        assertEquals(2.45, VehicleHull.of(VehicleModel.JEEP).rear(), .001);
        assertEquals(.38, VehicleHull.of(VehicleModel.MOTORBIKE).side(), .001);
    }

    @Test void clippingHoldsBothDoorsAndBothBumpersInReverseAndOnDiagonals() {
        for (VehicleModel model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            var hull = VehicleHull.of(model);
            for (float yaw : new float[]{0, 90, 180, -90, 45, -217}) {
                double c = Math.cos(Math.toRadians(yaw)), s = Math.sin(Math.toRadians(yaw));
                for (double width : new double[]{.27, .6, 1.2}) {
                    double r = width / 2 * (Math.abs(c) + Math.abs(s));
                    for (int sign : new int[]{-1, 1}) {
                        checkFace(hull, yaw, width, c * sign, s * sign, hull.side() + r);
                        checkFace(hull, yaw, width, -s * sign, c * sign, (sign > 0 ? hull.front() : hull.rear()) + r);
                    }
                }
            }
        }
    }

    private void checkFace(VehicleHull hull, float yaw, double width, double nx, double nz, double edge) {
        Location at = new Location(null, X + nx * (edge - .17), Y, Z + nz * (edge - .17), 53, -8);
        var hit = hull.contact(at, width, 1.8, X, Y, Z, yaw);
        assertNotNull(hit);
        Location out = hit.outside(at);
        assertEquals(X + nx * (edge + .001), out.getX(), 1e-6);
        assertEquals(Z + nz * (edge + .001), out.getZ(), 1e-6);
        assertEquals(at.getYaw(), out.getYaw());
        assertEquals(Y, out.getY());
        assertNull(hull.contact(out, width, 1.8, X, Y, Z, yaw));
        Vector slide = new Vector(-nz, .65, nx);
        Vector push = new Vector(nx, 0, nz);
        assertEquals(0, hit.slide(slide.clone().subtract(push)).distance(slide), 1e-6);
        assertEquals(0, hit.slide(push.clone()).distance(push), 1e-6);
    }

    @Test void roofTunnelAndNeighbouringLaneRemainClear() {
        var hull = VehicleHull.of(VehicleModel.VAN);
        for (Location point : new Location[]{new Location(null, X, Y + hull.roof(), Z),
                new Location(null, X, Y - 2, Z), new Location(null, X + 3, Y, Z)}) {
            assertNull(hull.contact(point, .6, 2, X, Y, Z, 0));
        }
    }

    @Test void bothGripsStayOutsideEvenAtFortyFiveDegrees() {
        for (VehicleModel model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            var vehicle = new Vehicle(UUID.randomUUID(), null, model, null, X, Y, Z, 45, 10, 100);
            for (int side : new int[]{-1, 1}) {
                Location at = VehicleClingers.anchor(vehicle, side);
                assertNull(VehicleHull.of(model).contact(at, .6, 1.95, X, Y, Z, vehicle.yaw));
            }
        }
    }
}
