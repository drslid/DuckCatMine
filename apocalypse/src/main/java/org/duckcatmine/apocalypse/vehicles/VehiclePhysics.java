package org.duckcatmine.apocalypse.vehicles;

/** Speed and steering of a car, per server tick. Speeds are blocks per tick (x 72 = km/h). */
final class VehiclePhysics {
    static final double ACCELERATION = 0.011;
    static final double BRAKING = 0.04;
    static final double REVERSE_ACCELERATION = 0.006;
    static final double MAX_REVERSE = 0.2;
    static final double ROLLING = 0.982;
    static boolean parking(boolean pending, boolean brake, boolean forward, boolean backward) {
        return (pending || brake) && !forward && !backward;
    }

    static boolean cutIgnition(boolean brake, boolean forward, boolean backward, double speed) {
        return brake && !forward && !backward && Math.abs(speed) < .02;
    }

    static double afterStrike(double integrity) {
        return Math.max(0, integrity - 1);
    }

    static final double HANDBRAKE = 0.86;
    static final double TURN_DEGREES = 4.2;
    // At full lock this follows a radius of 6.7 blocks, midway around a street-plan roundabout.
    static final double CORNER_SPEED = .49;

    private VehiclePhysics() {
    }

    /** A flush wooden deck is a floor, but even a short stump must stop a 4x4. */
    static boolean canClimb(double rise, double climb, boolean log) {
        return rise <= (log ? 0 : climb) + 1e-6;
    }

    /** Next speed: the engine pulls less near top speed, a car above the ground's limit slows down. */
    static double speed(double speed, boolean forward, boolean backward, boolean handbrake, boolean engine, double max) {
        return speed(speed, forward, backward, handbrake, engine, max, 0);
    }

    static double speed(double speed, boolean forward, boolean backward, boolean handbrake, boolean engine, double max, int clingers) {
        double pull = 1 - .2 * Math.clamp(clingers, 0, 2);
        max *= pull;
        double reverse = MAX_REVERSE * pull;
        double next = speed;
        if (forward && engine) {
            if (speed < 0) next = Math.min(0, speed + BRAKING);
            else if (speed < max) next = Math.min(max, speed + ACCELERATION * pull * (1 - 0.6 * speed / max));
        } else if (backward) {
            if (speed > 0) next = Math.max(0, speed - BRAKING);
            else if (!engine) next = speed * ROLLING;
            else if (speed > -reverse) next = Math.max(-reverse, speed - REVERSE_ACCELERATION * pull);
        } else {
            next = speed * ROLLING;
        }
        if (handbrake) next *= HANDBRAKE;
        if (next > max) next = Math.max(max, next - BRAKING);
        if (next < -reverse) next = Math.min(-reverse, next + BRAKING);
        boolean pulling = engine && (forward || backward);
        if (!pulling && Math.abs(next) < 0.004) next = 0;
        return next;
    }

    /** Sample the pull before collisions, so braking and rebounds never sound like acceleration. */
    static double engineNoise(double base, double health, double previous, double next) {
        if (base <= 0) return 0;
        double pull = (Math.abs(next) - Math.abs(previous)) / (next < 0 ? REVERSE_ACCELERATION : ACCELERATION);
        double damage = 1 - Math.clamp(health, 0, 100) / 100;
        return Math.min(160, base * (1 + damage) + 30 * Math.abs(next) + 16 * Math.clamp(pull, 0, 1));
    }

    private static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float headingError(float yaw, float lookYaw) {
        if (!Float.isFinite(yaw) || !Float.isFinite(lookYaw)) return 0;
        return ((lookYaw - yaw) % 360 + 540) % 360 - 180;
    }

    /** Feed the normal brakes a lower target on tight bends. Small mouse corrections cost no speed. */
    static double cornerLimit(double max, boolean left, boolean right, float yaw, float lookYaw) {
        if (max <= CORNER_SPEED) return max;
        if (left != right) return CORNER_SPEED;
        double error = Math.abs(headingError(yaw, lookYaw));
        if (error <= TURN_DEGREES) return max;
        if (error >= 24) return CORNER_SPEED;
        return max - (max - CORNER_SPEED) * smooth((error - TURN_DEGREES) / (24 - TURN_DEGREES));
    }

    /** No pivot at rest. Blend out up to a fifth of the lock between cornering and cruising speed. */
    static float steer(double speed, boolean left, boolean right) {
        if (left == right || speed == 0) return 0;
        double grip = Math.min(1, Math.abs(speed) / .2) * (1 - .2 * smooth((Math.abs(speed) - .5) / .25));
        double rate = TURN_DEGREES * grip * Math.signum(speed);
        return (float) (left ? -rate : rate);
    }

    /** Follow the mouse through the shortest angle, with bounded turning and no pivot at rest. */
    static float steerToward(double speed, float yaw, float lookYaw) {
        if (!Double.isFinite(speed)) return 0;
        float delta = headingError(yaw, lookYaw);
        float limit = Math.abs(steer(speed, true, false));
        return Math.max(-limit, Math.min(limit, delta));
    }

    static int kmh(double speed) {
        return (int) Math.round(Math.abs(speed) * 72);
    }
}
