package org.duckcatmine.apocalypse.combat;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Articulated vanilla displays. All entities stay anchored in the chunk of the original iron/gold block. */
final class LaserModel {
    static final double PIVOT = 1.5;
    private static final Display.Brightness LIT = new Display.Brightness(15, 0);
    private static final List<Part> WHITE = geometry(false), VIOLET = geometry(true);
    private final List<BlockDisplay> parts = new ArrayList<>();
    private final List<BlockDisplay> moving = new ArrayList<>();
    private final List<BlockDisplay> emitters = new ArrayList<>();
    private boolean lit;

    // Centres and full sizes in 1/32 blocks, measured from the centre of the base's bottom face. Barrel points +Z.
    record Part(Material material, boolean moving, boolean light, float x, float y, float z,
                float w, float h, float d, float roll) {
        Transformation shape() {
            var q = new Quaternionf().rotateZ((float) Math.toRadians(roll));
            var size = new Vector3f(w, h, d).div(32);
            var centre = new Vector3f(x, y - 48, z).div(32);
            var corner = centre.sub(q.transform(new Vector3f(size).mul(.5f)));
            return new Transformation(corner, q, size, new Quaternionf());
        }
    }

    static List<Part> geometry(boolean violet) {
        var parts = new ArrayList<Part>();
        var hull = violet ? Material.POLISHED_BLACKSTONE : Material.SMOOTH_QUARTZ;
        var dark = Material.GRAY_CONCRETE;
        var trim = violet ? Material.PURPLE_CONCRETE : Material.POLISHED_ANDESITE;
        var lens = violet ? Material.PEARLESCENT_FROGLIGHT : Material.SEA_LANTERN;
        var energy = violet ? Material.MAGENTA_CONCRETE : Material.WHITE_CONCRETE;
        // Armoured mounting with a recessed luminous belt and a short neck.
        parts.add(new Part(dark, false, false, 0,16,0, 32.2f,32.2f,32.2f,0));
        parts.add(new Part(Material.POLISHED_DEEPSLATE, false, false, 0,3,0, 33,6,33,0));
        parts.add(new Part(hull, false, false, 0,15,0, 32.6f,16,32.6f,0));
        parts.add(new Part(energy, false, true, 0,25,0, 32.5f,2,32.5f,0));
        parts.add(new Part(hull, false, false, 0,30,0, 33,6,33,0));
        parts.add(new Part(trim, false, false, 0,34,0, 22,2,22,0));
        parts.add(new Part(dark, false, false, 0,38,0, 12,7,12,0));
        // Chamfered breech, cooling fins and a contrasting optical aperture.
        parts.add(new Part(hull, true, false, 0,48,-4, 17,16,21,0));
        parts.add(new Part(dark, true, false, 0,48,-4, 14,14,22,45));
        parts.add(new Part(trim, true, false, 0,48,-13, 18,17,3,0));
        parts.add(new Part(lens, true, true, 0,48,-15, 9,3,1,0));
        if (violet) {
            // Four rails cradle a suspended crystal. The nested diamond muzzle frames the violet beam.
            parts.add(new Part(Material.AMETHYST_BLOCK, true, false, 0,48,9, 10,10,14,45));
            parts.add(new Part(energy, true, true, 0,48,10, 11,11,3,45));
            for (int side : new int[]{-1, 1}) {
                parts.add(new Part(hull, true, false, 10 * side,48,3, 5,7,31,0));
                parts.add(new Part(trim, true, false, 11 * side,48,6, 4,9,17,0));
                parts.add(new Part(energy, true, true, 13 * side,48,6, 1,2,13,0));
                parts.add(new Part(hull, true, false, 0,48 + 8 * side,6, 5,4,24,0));
                parts.add(new Part(Material.AMETHYST_BLOCK, true, false, 10 * side,56,-5, 4,12,7,-24 * side));
            }
            parts.add(new Part(hull, true, false, 0,48,17, 14,14,4,45));
            parts.add(new Part(energy, true, true, 0,48,19, 11,11,1,45));
            parts.add(new Part(Material.BLACK_CONCRETE, true, false, 0,48,20, 8,8,2,45));
            parts.add(new Part(lens, true, true, 0,48,21, 5,5,2,45));
        } else {
            for (int side : new int[]{-1, 1}) {
                parts.add(new Part(trim, true, false, 9 * side,48,-3, 4,12,17,0));
                parts.add(new Part(lens, true, true, 11 * side,48,-3, 1,2,12,0));
            }
            parts.add(new Part(dark, true, false, 0,48,11, 10,10,16,0));
            parts.add(new Part(hull, true, false, 0,48,12, 12,12,6,0));
            parts.add(new Part(Material.BLACK_CONCRETE, true, false, 0,48,18, 11,11,4,0));
            parts.add(new Part(energy, true, true, 0,48,20, 7,7,1,0));
            parts.add(new Part(lens, true, true, 0,48,21, 4,4,2,0));
        }
        return List.copyOf(parts);
    }

    LaserModel(Location pivot, boolean violet) {
        try {
            for (var part : violet ? VIOLET : WHITE) {
                var display = pivot.getWorld().spawn(pivot, BlockDisplay.class, d -> {
                    d.setBlock(part.material().createBlockData());
                    d.setTransformation(part.shape());
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                    d.setGravity(false);
                    d.setViewRange(.75f);
                    d.setTeleportDuration(2);
                    d.addScoreboardTag("gz_laser");
                });
                parts.add(display);
                if (part.moving()) moving.add(display);
                if (part.light()) emitters.add(display);
            }
        } catch (RuntimeException failed) {
            remove();
            throw failed;
        }
    }

    void power(boolean active) {
        if (lit == active) return;
        lit = active;
        for (var lamp : emitters) lamp.setBrightness(active ? LIT : null);
    }

    void aim(Location facing) {
        for (var part : moving) part.setRotation(facing.getYaw(), facing.getPitch());
    }

    boolean valid() { return parts.stream().allMatch(BlockDisplay::isValid); }
    void remove() { parts.forEach(BlockDisplay::remove); }
}
