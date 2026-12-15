package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One visual carriage. All parts pivot about the minecart, with local +Z forward. */
final class MetroCar {
    private static final float SILL = .9375f; // Rail surface is 1/16 above the rail block.
    private static final float HALF_DOOR = .90f;
    private static final float ROOF = SILL + 2 * HALF_DOOR;
    private final List<BlockDisplay> parts = new ArrayList<>(26);
    private final List<Slider> doors = new ArrayList<>(8);
    private final List<BlockDisplay> lamps = new ArrayList<>(2);
    private final int lampLevel;
    private Location pose;
    private float opening;

    MetroCar(Location at, String line, boolean front) {
        lampLevel = front ? 13 : 8;
        if (!at.isWorldLoaded() || !at.isChunkLoaded()) return;
        pose = at.clone();
        pose.setPitch(0);
        try {
            build("M1".equals(line) ? Material.ORANGE_CONCRETE : Material.CYAN_CONCRETE, front);
            lightLamps();
        } catch (RuntimeException | Error failure) {
            remove();
            throw failure;
        }
    }

    private void build(Material stripe, boolean front) {
        // Recessed running gear and a step level with the platform. Keep the roof under
        // the three-block clearance in older tunnels and the aisle clear for a rider.
        box(Material.POLISHED_BLACKSTONE, -.51f, .03f, -1.53f, 1.02f, .55f, 3.06f);
        box(Material.LIGHT_GRAY_CONCRETE, -.87f, .58f, -1.66f, 1.74f, SILL - .58f, 3.32f);
        box(stripe, -.92f, ROOF, -1.68f, 1.84f, .10f, 3.36f);
        box(Material.IRON_BLOCK, -.84f, ROOF + .10f, -1.60f, 1.68f, .08f, 3.20f);
        for (int end : new int[]{-1, 1}) {
            float z = end < 0 ? -1.64f : .64f;
            box(stripe, -.84f, SILL, z, 1.68f, .14f, 1f);
            box(Material.GRAY_STAINED_GLASS, -.73f, SILL + .14f, end < 0 ? -1.63f : 1.59f,
                    1.46f, 1.66f, .04f);
            for (int side : new int[]{-1, 1}) {
                box(Material.WHITE_CONCRETE, side < 0 ? -.84f : .73f, SILL + .14f, end < 0 ? -1.64f : 1.53f,
                        .11f, 1.66f, .11f);
                box(Material.LIGHT_BLUE_STAINED_GLASS, side < 0 ? -.83f : .79f, SILL + .14f,
                        end < 0 ? -1.53f : .64f, .04f, 1.66f, .89f);
                door(side, end, false);
                door(side, end, true);
                if (end == (front ? 1 : -1))
                    lamps.add(box(front ? Material.SEA_LANTERN : Material.RED_CONCRETE,
                            side < 0 ? -.73f : .43f, SILL + .01f, front ? 1.64f : -1.70f, .30f, .12f, .06f));
            }
        }
    }

    private void door(int side, int end, boolean upper) {
        Door leaf = (Door) B.door(Material.IRON_DOOR, side < 0 ? BlockFace.WEST : BlockFace.EAST, upper, false);
        leaf.setHinge(side * end < 0 ? Door.Hinge.LEFT : Door.Hinge.RIGHT);
        // The 3/16 thick door occupies opposite edges of its unit cube when flipped.
        var closed = shape(side < 0 ? -1.25f : .85f, SILL + (upper ? HALF_DOOR : 0), end < 0 ? -.64f : 0,
                .4f, HALF_DOOR, .64f);
        var display = part(leaf, closed);
        display.setInterpolationDuration(2);
        doors.add(new Slider(display, closed, end * .64f));
    }

    private record Slider(BlockDisplay display, Transformation closed, float travel) {
        void slide(float fraction) {
            var offset = new Vector3f(closed.getTranslation()).add(0, 0, fraction * travel);
            display.setTransformation(new Transformation(offset, closed.getLeftRotation(),
                    closed.getScale(), closed.getRightRotation()));
            display.setInterpolationDelay(0);
        }
    }

    private static Transformation shape(float x, float y, float z, float w, float h, float length) {
        return new Transformation(new Vector3f(x, y, z), new Quaternionf(), new Vector3f(w, h, length), new Quaternionf());
    }

    private BlockDisplay box(Material material, float x, float y, float z, float w, float h, float length) {
        return part(material.createBlockData(), shape(x, y, z, w, h, length));
    }

    private BlockDisplay part(BlockData block, Transformation shape) {
        var display = pose.getWorld().spawn(pose, BlockDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setGravity(false);
            entity.setTeleportDuration(2);
            entity.setViewRange(.75f);
            entity.setBlock(block);
            entity.setTransformation(shape);
        });
        parts.add(display);
        return display;
    }

    private void lightLamps() {
        var block = pose.getBlock();
        var light = block.getLightFromBlocks() < lampLevel ? new Display.Brightness(lampLevel, block.getLightFromSky()) : null;
        for (var lamp : lamps) if (!Objects.equals(lamp.getBrightness(), light)) lamp.setBrightness(light);
    }

    void update(Location at, double dx, double dz, double open) {
        if (parts.isEmpty()) return;
        if (!at.isWorldLoaded() || !at.isChunkLoaded() || at.getWorld() != pose.getWorld()) {
            remove();
            return;
        }
        float yaw = dx == 0 && dz == 0 ? pose.getYaw() : (float) Math.toDegrees(Math.atan2(-dx, dz));
        if (pose.getYaw() != yaw || pose.distanceSquared(at) > 0) {
            boolean moved = pose.getBlockX() != at.getBlockX() || pose.getBlockZ() != at.getBlockZ()
                    || pose.getBlockY() != at.getBlockY();
            pose.set(at.getX(), at.getY(), at.getZ());
            pose.setYaw(yaw);
            for (var part : parts) if (!part.teleport(pose)) {
                remove();
                return;
            }
            if (moved) lightLamps();
        }
        float fraction = (float) Math.clamp(open, 0, 1);
        if (opening == fraction) return;
        opening = fraction;
        float eased = fraction * fraction * (3 - 2 * fraction);
        for (var door : doors) door.slide(eased);
    }

    boolean valid() {
        for (var part : parts) if (!part.isValid()) return false;
        return !parts.isEmpty();
    }

    void remove() {
        parts.forEach(Entity::remove);
        parts.clear();
        doors.clear();
        lamps.clear();
    }
}
