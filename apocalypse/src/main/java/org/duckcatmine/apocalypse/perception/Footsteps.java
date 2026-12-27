package org.duckcatmine.apocalypse.perception;

import org.bukkit.Material;

/** Sampled once per second: turning the camera and teleports are not footsteps. Sneaking is quiet. */
public final class Footsteps {
    public enum Sound {
        NONE, WALK, SPRINT;

        double reach(boolean silentBoots, double walk, double sprint) {
            return switch (this) {
                case NONE -> 0;
                case WALK -> silentBoots ? 0 : walk;
                case SPRINT -> sprint;
            };
        }
    }
    private Footsteps() {}
    static boolean quietStep(double horizontalSquared, boolean grounded) {
        return grounded && horizontalSquared > 0 && horizontalSquared <= 100;
    }

    public static Sound sound(double horizontalSquared, boolean onGround, boolean sneaking, boolean sprinting, boolean riding) {
        if (!onGround || sneaking || riding || horizontalSquared < .04 || horizontalSquared > 100) return Sound.NONE;
        // A careful step (up to 1.5 blocks in the sample) stays quiet even if shift was released just before the tick.
        if (!sprinting && horizontalSquared <= 1.5 * 1.5) return Sound.NONE;
        return sprinting ? Sound.SPRINT : Sound.WALK;
    }

    /** Street verges also grow grass on dirt and moss. Count the ground and its cover only once. */
    static double onSurface(double radius, Material floor, Material feet) {
        return soft(floor, feet) ? radius / 2 : radius;
    }

    static boolean soft(Material floor, Material feet) {
        return switch (floor) {
            case GRASS_BLOCK, SAND, RED_SAND, SUSPICIOUS_SAND -> true;
            default -> switch (feet) {
                case SHORT_GRASS, TALL_GRASS, SHORT_DRY_GRASS, TALL_DRY_GRASS -> true;
                default -> false;
            };
        };
    }

    /** A real step can wash a veil away even when the floor or posture masks its sound. */
    static boolean onFoot(double dx, double dz, boolean riding) {
        return !riding && dx * dx + dz * dz > 1e-8;
    }

    /** A fast horse can travel over ten blocks per sample. Ignore jumps, idle drift and teleports. */
    public static double hooves(double horizontalSquared, boolean onGround, double walkRadius) {
        return onGround && horizontalSquared >= .04 && horizontalSquared <= 400 && walkRadius > 0
                ? Math.min(3, walkRadius) : 0;
    }
}
