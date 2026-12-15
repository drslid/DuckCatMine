package org.duckcatmine.apocalypse.vehicles;

/** Speed and steering of a car, per server tick. Speeds are blocks per tick (x 72 = km/h). */
final class VehiclePhysics {
    static final double ACCELERATION = 0.011;
    static final double BRAKING = 0.04;
    static final double REVERSE_ACCELERATION = 0.006;
    static final double MAX_REVERSE = 0.2;
    static final double ROLLING = 0.982;
    static final double HANDBRAKE = 0.86;
    static final double TURN_DEGREES = 4.2;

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

    /** Yaw change in degrees: none at rest, full lock from walking pace, a little less at high speed; reversed backwards. */
    static float steer(double speed, boolean left, boolean right) {
        if (left == right || speed == 0) return 0;
        double grip = Math.min(1, Math.abs(speed) / 0.2) * (Math.abs(speed) > 0.55 ? 0.8 : 1);
        double rate = TURN_DEGREES * grip * Math.signum(speed);
        return (float) (left ? -rate : rate);
    }

    /** Follow the mouse through the shortest angle, with bounded turning and no pivot at rest. */
    static float steerToward(double speed, float yaw, float lookYaw) {
        if (!Float.isFinite(yaw) || !Float.isFinite(lookYaw) || !Double.isFinite(speed)) return 0;
        float delta = ((lookYaw - yaw) % 360 + 540) % 360 - 180;
        float limit = Math.abs(steer(speed, true, false));
        return Math.max(-limit, Math.min(limit, delta));
    }

    static int kmh(double speed) {
        return (int) Math.round(Math.abs(speed) * 72);
    }
}
