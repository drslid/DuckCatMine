package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VehiclePhysicsTest {
    @Test void oneTapBrakesToSilenceUnlessTheDriverAccelerates() {
        for(double initial:new double[]{.75,-.3}) {
            double speed=initial;
            boolean braking=false;
            for(int i=0;i<60;i++) {
                braking=VehiclePhysics.parking(braking,i==0,false,false);
                if(VehiclePhysics.cutIgnition(braking,false,false,speed)) break;
                speed=VehiclePhysics.speed(speed,false,false,braking,true,1);
            }
            assertTrue(VehiclePhysics.cutIgnition(braking,false,false,speed));
            assertFalse(VehiclePhysics.parking(braking,false,true,false));
            assertFalse(VehiclePhysics.parking(braking,false,false,true));
        }
    }

    @Test void brakingToRestCutsIgnitionAndEachStrikeCostsOnePoint() {
        assertTrue(VehiclePhysics.cutIgnition(true, false, false, .01));
        assertFalse(VehiclePhysics.cutIgnition(false, false, false, 0));
        assertFalse(VehiclePhysics.cutIgnition(true, true, false, 0));
        assertFalse(VehiclePhysics.cutIgnition(true, false, false, -.2));
        assertEquals(97, VehiclePhysics.afterStrike(VehiclePhysics.afterStrike(VehiclePhysics.afterStrike(100))));
        assertEquals(0, VehiclePhysics.afterStrike(.2));
    }

    private static final double ROAD = 0.75;

    @Test
    void normalBrakingTakesTightBendsAndRestoresCruisingSpeedOnExit() {
        for (var model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            double max = ROAD * model.speedFactor();
            assertEquals(max, VehiclePhysics.cornerLimit(max, false, false, 0, Float.NaN));
            assertEquals(max, VehiclePhysics.cornerLimit(max, false, false, -179, 179));
            assertEquals(max, VehiclePhysics.cornerLimit(max, false, false, 0, 4));
            double gentle = VehiclePhysics.cornerLimit(max, false, false, 0, 12);
            assertTrue(gentle > VehiclePhysics.CORNER_SPEED && gentle < max);
            double tight = VehiclePhysics.cornerLimit(max, true, false, 0, 0);
            assertEquals(tight, VehiclePhysics.cornerLimit(max, false, false, 0, -45));
            double speed = max;
            for (int tick = 0; tick < 15; tick++) {
                double next = VehiclePhysics.speed(speed, true, false, false, true, tight);
                assertTrue(next <= speed && speed - next <= VehiclePhysics.BRAKING + 1e-9);
                speed = next;
            }
            assertEquals(VehiclePhysics.CORNER_SPEED, speed);
            for (int tick = 0; tick < 200; tick++)
                speed = VehiclePhysics.speed(speed, true, false, false, true, max);
            assertEquals(max, speed);
        }
        assertEquals(.42, VehiclePhysics.cornerLimit(.42, false, true, 0, 80));
        assertTrue(Math.abs(VehiclePhysics.steer(.551, false, true) - VehiclePhysics.steer(.549, false, true)) < .02);
    }

    @Test
    void fullLockStaysOnTheRoundaboutWithEitherControlInBothDirections() {
        for (var model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            double width = model.halfWidth() + .2, length = model.halfLength() + .25;
            for (int sign : new int[]{-1, 1}) for (boolean mouse : new boolean[]{true, false}) {
                boolean left = !mouse && sign < 0, right = !mouse && sign > 0;
                double x = sign * 6.7, z = 0, speed = .49;
                float yaw = 0;
                for (int tick = 0; tick < 86; tick++) {
                    float look = mouse ? yaw + 45 * sign : Float.NaN;
                    double limit = VehiclePhysics.cornerLimit(ROAD * model.speedFactor(), left, right, yaw, look);
                    speed = VehiclePhysics.speed(speed, true, false, false, true, limit);
                    yaw += mouse ? VehiclePhysics.steerToward(speed, yaw, look) : VehiclePhysics.steer(speed, left, right);
                    double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
                    x -= sin * speed;
                    z += cos * speed;
                    // StreetPlan.circle paints the driveable ring between squared radii 16 and 90.
                    for (double a : new double[]{-width, 0, width}) for (double b : new double[]{-length, 0, length}) {
                        long bx = Math.round(x + a * cos - b * sin), bz = Math.round(z + a * sin + b * cos);
                        long r2 = bx * bx + bz * bz;
                        assertTrue(r2 > 16 && r2 <= 90, model::name);
                    }
                }
                assertEquals(360 * sign, yaw, 2);
                assertTrue(Math.hypot(x - sign * 6.7, z) < .2);
            }
        }
    }

    @Test
    void stumpsBlockEveryModelButFlushTimberAndNormalStepsStillWork() {
        for (VehicleModel model : VehicleModel.values()) {
            if (!model.drivable()) continue;
            double climb = model.climb();
            assertFalse(VehiclePhysics.canClimb(1, climb, true));
            assertFalse(VehiclePhysics.canClimb(.5, climb, true));
            assertTrue(VehiclePhysics.canClimb(0, climb, true));
            assertTrue(VehiclePhysics.canClimb(1, climb, false));
            assertEquals(model == VehicleModel.JEEP, VehiclePhysics.canClimb(1.5, climb, false));
            assertFalse(VehiclePhysics.canClimb(2, climb, false));
        }
    }

    @Test
    void throttleDamageAndRoadSpeedAllIncreaseHearingRange() {
        double coast = VehiclePhysics.engineNoise(24, 100, .21, .2);
        assertTrue(coast > VehiclePhysics.engineNoise(24, 100, 0, 0));
        double pulling = VehiclePhysics.engineNoise(24, 100, .195, .2);
        assertTrue(pulling > coast);
        assertTrue(VehiclePhysics.engineNoise(24, 30, .195, .2) > pulling);
        assertTrue(VehiclePhysics.engineNoise(24, 100, -.195, -.2) > coast);
        assertEquals(coast, VehiclePhysics.engineNoise(24, 100, -.21, -.2));
        assertEquals(160, VehiclePhysics.engineNoise(160, 10, .71, .72));
        assertEquals(0, VehiclePhysics.engineNoise(0, 10, .71, .72));
    }

    @Test
    void passengersOnTheFlanksReducePullAndTopSpeedInBothDirections() {
        for (int n = 0; n <= 2; n++) {
            double factor = 1 - n * .2;
            double speed = VehiclePhysics.speed(0, true, false, false, true, ROAD, n);
            assertEquals(VehiclePhysics.ACCELERATION * factor, speed, 1e-8);
            double reverse = 0;
            for (int k = 0; k < 300; k++) {
                speed = VehiclePhysics.speed(speed, true, false, false, true, ROAD, n);
                reverse = VehiclePhysics.speed(reverse, false, true, false, true, ROAD, n);
            }
            assertEquals(ROAD * factor, speed, 1e-8);
            assertEquals(-VehiclePhysics.MAX_REVERSE * factor, reverse, 1e-8);
        }
        assertEquals(ROAD - VehiclePhysics.BRAKING, VehiclePhysics.speed(ROAD, true, false, false, true, ROAD, 2), 1e-8);
    }

    private Vehicle car() {
        return Vehicle.decode(java.util.UUID.randomUUID(), null, "1;SEDAN;WHITE_CONCRETE;43.75;55.1;0;", 0, 0, 0, 0);
    }

    @Test
    void useUpOnlyRoomInTheTankAndActualRepairSupplies() {
        Vehicle v = car();
        assertEquals(0, v.fill(Double.NaN, 45));
        assertEquals(0, v.fill(-2, 45));
        assertEquals(1.25, v.fill(10, 45));
        assertEquals(0, v.fill(10, 45));
        assertEquals(45, v.fuel);
        assertEquals(15, v.repair(false));
        assertEquals(29.9, v.repair(true), 1e-9);
        assertEquals(0, v.repair(true));
        v.health = 0;
        v.riders[1] = java.util.UUID.randomUUID();
        assertEquals(0, v.repair(true));
        v.riders[1] = null;
        v.speed = -.01;
        assertEquals(0, v.repair(true));
        v.speed = 0;
        v.burning = true;
        assertEquals(0, v.repair(true));
        assertEquals(0, v.fill(10, 60));
        v.burning = false;
        assertEquals(50, v.repair(true));
        v.model = VehicleModel.WRECK;
        assertEquals(0, v.repair(true));
    }

    @Test
    void wearSurvivesEvenShortTripsAcrossUnloadReloadBoundaries() {
        Vehicle v = car();
        v.travel(20, .017);
        assertEquals(43.75, v.fuel);
        for (int i = 0; i < 400; i++) {
            v.engineOn = true;
            v.travel(.5, .017);
            v = Vehicle.decode(v.id, null, v.encode(), 0, 0, 0, 0);
        }
        assertEquals(54.1, v.health, 1e-9);
        assertEquals(43.75 - 200 * .017 * .5, v.fuel, 1e-9);
        v.engineOn = true;
        v.travel(0, .017);
        assertEquals(54.1, v.health, 1e-9);
        v.travel(20000, .017);
        assertEquals(0, v.health);
        assertEquals(0, v.fuel);
    }

    @Test
    void reachesTopSpeedInAFewSecondsAndNeverMore() {
        double speed = 0;
        int ticks = 0;
        while (speed < ROAD * 0.95 && ticks < 400) {
            speed = VehiclePhysics.speed(speed, true, false, false, true, ROAD);
            ticks++;
        }
        assertTrue(ticks > 40 && ticks < 200, "0 to 95 % in " + ticks + " ticks");
        for (int k = 0; k < 200; k++) speed = VehiclePhysics.speed(speed, true, false, false, true, ROAD);
        assertTrue(speed <= ROAD + 1e-9);
        assertEquals(54, VehiclePhysics.kmh(ROAD));
    }

    @Test
    void noEngineNoPullAndBrakesStopQuickly() {
        assertEquals(0, VehiclePhysics.speed(0, true, false, false, false, ROAD));
        double speed = ROAD;
        int ticks = 0;
        while (speed > 0 && ticks < 100) {
            speed = VehiclePhysics.speed(speed, false, true, false, true, ROAD);
            ticks++;
        }
        assertEquals(0, speed);
        assertTrue(ticks <= 25, "stops in " + ticks + " ticks");
    }

    @Test
    void reverseIsSlowAndOffroadSlowsDown() {
        double speed = 0;
        for (int k = 0; k < 200; k++) speed = VehiclePhysics.speed(speed, false, true, false, true, ROAD);
        assertEquals(-VehiclePhysics.MAX_REVERSE, speed, 1e-9);
        double fast = ROAD;
        for (int k = 0; k < 40; k++) fast = VehiclePhysics.speed(fast, true, false, false, true, 0.42);
        assertEquals(0.42, fast, 1e-9);
    }

    @Test
    void steeringNeedsSpeedAndReversesBackwards() {
        assertEquals(0f, VehiclePhysics.steer(0, true, false));
        assertEquals(0f, VehiclePhysics.steer(0.5, true, true));
        assertTrue(VehiclePhysics.steer(0.5, true, false) < 0);
        assertTrue(VehiclePhysics.steer(-0.15, true, false) > 0);
        assertTrue(Math.abs(VehiclePhysics.steer(0.05, false, true)) < Math.abs(VehiclePhysics.steer(0.3, false, true)));
    }

    @Test
    void mouseSteeringFollowsTheShortestAngleWithoutSnappingOrPivotingAtRest() {
        assertEquals(0, VehiclePhysics.steerToward(0, 0, 90));
        assertEquals(2f, VehiclePhysics.steerToward(.5, 179, -179), .001f);
        assertEquals(-2f, VehiclePhysics.steerToward(.5, -179, 179), .001f);
        assertEquals(.5f, VehiclePhysics.steerToward(.5, 12, 12.5f), .001f);
        assertTrue(VehiclePhysics.steerToward(.5,0,90) <= VehiclePhysics.TURN_DEGREES);
        assertTrue(VehiclePhysics.steerToward(-.2,0,90) > 0);
        assertEquals(0,VehiclePhysics.steerToward(.5,0,Float.NaN));
    }

    @Test
    void stateSurvivesARoundTrip() {
        Vehicle car = new Vehicle(java.util.UUID.randomUUID(), null, VehicleModel.SEDAN, org.bukkit.Material.RED_CONCRETE,
                10.5, 65, -3, 90f, 12.34, 77.5);
        car.salvaged = true;
        car.barriers.add(new int[]{10, 65, -3});
        car.barriers.add(new int[]{11, 66, -2});
        Vehicle copy = Vehicle.decode(car.id, null, car.encode(), 0, 0, 0, 0);
        assertEquals(VehicleModel.SEDAN, copy.model);
        assertEquals(org.bukkit.Material.RED_CONCRETE, copy.paint);
        assertEquals(12.34, copy.fuel, 1e-9);
        assertEquals(77.5, copy.health, 1e-9);
        assertTrue(copy.salvaged);
        assertEquals(2, copy.barriers.size());
        assertEquals(66, copy.barriers.get(1)[1]);
        assertEquals(VehicleModel.SEDAN, Vehicle.decode(car.id, null, "garbage;;;", 0, 0, 0, 0).model);
    }
}
