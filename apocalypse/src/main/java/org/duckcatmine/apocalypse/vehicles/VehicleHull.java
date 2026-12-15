package org.duckcatmine.apocalypse.vehicles;

import java.util.Arrays;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Mob;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Solid envelope of the visible displays. The narrower wheel probes are for driving over terrain only. */
record VehicleHull(double side, double rear, double front, double roof) {
    private static final VehicleHull[] HULLS = Arrays.stream(VehicleModel.values())
            .map(VehicleHull::measure).toArray(VehicleHull[]::new);

    static VehicleHull of(VehicleModel model) {
        return HULLS[model.ordinal()];
    }

    /** All parts are axis-aligned in model space. Include the wheels, bumpers and rear spare. */
    private static VehicleHull measure(VehicleModel model) {
        double side = 0, rear = 0, front = 0, roof = 0;
        for (var part : model.parts(Material.WHITE_CONCRETE)) {
            var origin = part.transformation().getTranslation();
            var end = part.transformation().getScale().add(origin, new org.joml.Vector3f());
            side = Math.max(side, Math.max(-origin.x, end.x));
            rear = Math.max(rear, -origin.z);
            front = Math.max(front, end.z);
            roof = Math.max(roof, end.y);
        }
        return new VehicleHull(side, rear, front, roof);
    }

    // A mob's square footprint stays aligned with the world, even when the car turns.
    static double radius(double width, double cos, double sin) {
        return width * .5 * (Math.abs(cos) + Math.abs(sin));
    }

    record Contact(double nx, double nz, double depth) {
        Location outside(Location at) {
            return at.clone().add(nx * (depth + .001), 0, nz * (depth + .001));
        }

        /** Keep sliding along the body, jumping and any outward knockback from the bumper. */
        Vector slide(Vector velocity) {
            double inward = Math.min(0, nx * velocity.getX() + nz * velocity.getZ());
            return velocity.subtract(new Vector(nx * inward, 0, nz * inward));
        }
    }

    /** Shortest horizontal separation in the vehicle's local frame, transformed back to world coordinates. */
    Contact contact(Location mob, double width, double height, double x, double y, double z, float yaw) {
        double dx = mob.getX() - x, dz = mob.getZ() - z;
        if (mob.getY() >= y + roof || mob.getY() + height <= y
                || Math.abs(dx) > side + Math.max(front, rear) + width
                || Math.abs(dz) > side + Math.max(front, rear) + width) return null;
        double angle = Math.toRadians(yaw), cos = Math.cos(angle), sin = Math.sin(angle);
        double lateral = dx * cos + dz * sin, along = dz * cos - dx * sin;
        double margin = radius(width, cos, sin);
        double door = side + margin - Math.abs(lateral);
        double hood = front + margin - along, trunk = rear + margin + along;
        if (door <= 0 || hood <= 0 || trunk <= 0) return null;
        if (door <= Math.min(hood, trunk))
            return lateral < 0 ? new Contact(-cos, -sin, door) : new Contact(cos, sin, door);
        return hood < trunk ? new Contact(-sin, cos, hood) : new Contact(sin, -cos, trunk);
    }

    /** Never push or carry an infected through a wall, the world border or into an unloaded chunk. */
    static boolean clearPath(Mob mob, Location at) {
        if (mob.getLocation().distanceSquared(at) > 6.25 || !at.getWorld().getWorldBorder().isInside(at)) return false;
        double r = mob.getWidth() * .5;
        BoundingBox swept = new BoundingBox(at.getX() - r, at.getY(), at.getZ() - r,
                at.getX() + r, at.getY() + mob.getHeight(), at.getZ() + r).union(mob.getBoundingBox());
        for (int x = (int) Math.floor(swept.getMinX()) >> 4; x <= (int) Math.floor(swept.getMaxX()) >> 4; x++)
            for (int z = (int) Math.floor(swept.getMinZ()) >> 4; z <= (int) Math.floor(swept.getMaxZ()) >> 4; z++)
                if (!at.getWorld().isChunkLoaded(x, z)) return false;
        return !mob.wouldCollideUsing(swept);
    }
}
