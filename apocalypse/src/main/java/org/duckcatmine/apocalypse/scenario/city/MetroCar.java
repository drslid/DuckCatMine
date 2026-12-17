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

/** A walk-in carriage. Local +Z follows the line and +X is (dz, -dx) in world coordinates. */
final class MetroCar {
    // Shared with the walkable envelope. The pivot sits 1/16 above the rail block.
    static final float SILL = .9375f;
    static final float HALF_WIDTH = .90f, HALF_LENGTH = 1.68f;
    static final float INNER_X = .80f, INNER_Z = 1.58f;
    static final float HALF_OPENING = 1f, HEADROOM = 1.90f;
    // Lift just the rendered surface off the overlapping platform tiles to avoid flicker.
    private static final float DECK = SILL + 1f / 512;
    private static final float ROOF = DECK + HEADROOM;
    static final double TOP = MetroCabin.DECK - SILL + ROOF + .08;
    private static final float HALF_DOOR = HEADROOM / 2;
    private static final float LEAF_SCALE = .32f;
    private static final float LEAF_INNER = HALF_WIDTH - LEAF_SCALE * 3 / 16;
    private final List<BlockDisplay> parts = new ArrayList<>(30);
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
        // The entire running gear fits in the lowered track. Neither end has a raised step.
        box(Material.POLISHED_BLACKSTONE, -.47f, .03f, -1.49f, .94f, .73f, 2.98f);
        box(Material.SMOOTH_STONE, -HALF_WIDTH, .76f, -HALF_LENGTH, 2 * HALF_WIDTH, DECK - .76f, 2 * HALF_LENGTH);
        box(stripe, -HALF_WIDTH, ROOF + .02f, -HALF_LENGTH, 2 * HALF_WIDTH, .06f, 2 * HALF_LENGTH);
        box(Material.SEA_LANTERN, -.16f, ROOF, -1.40f, .32f, .02f, 2.80f);
        float waist = .52f, glazing = HEADROOM - waist;
        float grip = .06f, bay = INNER_Z - HALF_OPENING - grip;
        for (int end : new int[]{-1, 1}) {
            float z = end < 0 ? -INNER_Z - .06f : INNER_Z;
            box(stripe, -.84f, DECK, z, 1.68f, waist, .06f);
            box(Material.GRAY_STAINED_GLASS, -.84f, DECK + waist, z, 1.68f, glazing, .06f);
            for (int side : new int[]{-1, 1}) {
                // Slim grab rails flank the opening. The leaves slide outside the windows.
                float x = side < 0 ? -.835f : INNER_X;
                float panel = end < 0 ? -INNER_Z : HALF_OPENING + grip;
                box(Material.YELLOW_CONCRETE, x, DECK, end < 0 ? -HALF_OPENING - grip : HALF_OPENING,
                        .035f, HEADROOM, grip);
                box(Material.WHITE_CONCRETE, x, DECK, panel, .035f, waist, bay);
                box(Material.LIGHT_BLUE_STAINED_GLASS, x, DECK + waist, panel, .035f, glazing, bay);
                door(side, end, false);
                door(side, end, true);
                if (end == (front ? 1 : -1))
                    lamps.add(box(front ? Material.SEA_LANTERN : Material.RED_CONCRETE,
                            side < 0 ? -.73f : .43f, DECK + .23f, front ? INNER_Z + .06f : -HALF_LENGTH,
                            .30f, .14f, .04f));
            }
        }
    }

    private void door(int side, int end, boolean upper) {
        Door leaf = (Door) B.door(Material.IRON_DOOR, side < 0 ? BlockFace.WEST : BlockFace.EAST, upper, false);
        leaf.setHinge(side * end < 0 ? Door.Hinge.LEFT : Door.Hinge.RIGHT);
        // The 3/16 thick door occupies opposite edges of its unit cube when flipped.
        var closed = shape(side < 0 ? -LEAF_INNER - LEAF_SCALE : LEAF_INNER,
                DECK + (upper ? HALF_DOOR : 0), end < 0 ? -HALF_OPENING : 0, LEAF_SCALE, HALF_DOOR, HALF_OPENING);
        var display = part(leaf, closed);
        display.setInterpolationDuration(1);
        doors.add(new Slider(display, closed, side, end));
    }

    // The part of each sliding leaf beyond the window disappears inside its pocket.
    static Transformation slideLeaf(Transformation closed, int end, float fraction) {
        float travel = fraction * HALF_OPENING;
        float length = Math.min(HALF_OPENING, INNER_Z - travel);
        var offset = new Vector3f(closed.getTranslation());
        offset.z = end < 0 ? -travel - length : travel;
        var size = new Vector3f(closed.getScale());
        size.z = length;
        return new Transformation(offset, closed.getLeftRotation(), size, closed.getRightRotation());
    }

    private record Slider(BlockDisplay display, Transformation closed, int side, int end) {
        void slide(float fraction) {
            display.setTransformation(slideLeaf(closed, end, fraction));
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
            entity.setTeleportDuration(1);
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

    /** Signed opening in [-1, 1]. Only the doors facing the selected platform slide. */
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
        float fraction = (float) Math.clamp(open, -1, 1);
        if (opening == fraction) return;
        float amount = Math.abs(fraction);
        float eased = amount * amount * (3 - 2 * amount);
        for (var door : doors) {
            if (door.side * fraction > 0) door.slide(eased);
            else if (door.side * opening > 0) door.slide(0);
        }
        opening = fraction;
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
