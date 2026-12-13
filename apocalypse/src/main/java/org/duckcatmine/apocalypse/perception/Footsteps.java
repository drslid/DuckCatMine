package org.duckcatmine.apocalypse.perception;

/** Sampled once per second: turning the camera and teleports are not footsteps. Sneaking is quiet. */
public final class Footsteps {
    public enum Sound { NONE, WALK, SPRINT }
    private Footsteps() {}
    public static Sound sound(double horizontalSquared, boolean onGround, boolean sneaking, boolean sprinting, boolean riding) {
        if (!onGround || sneaking || riding || horizontalSquared < .04 || horizontalSquared > 100) return Sound.NONE;
        return sprinting ? Sound.SPRINT : Sound.WALK;
    }

    /** A fast horse can travel over ten blocks per sample. Ignore jumps, idle drift and teleports. */
    public static double hooves(double horizontalSquared, boolean onGround, double walkRadius) {
        return onGround && horizontalSquared >= .04 && horizontalSquared <= 400 && walkRadius > 0
                ? Math.min(3, walkRadius) : 0;
    }
}
