package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;

/** Probe one chunk of the same drawings used for new blocks. No reads from the live world. */
final class FurniturePlan implements Canvas {
    record Decor(String model, BlockFace facing) {
        boolean electric() { return model.equals("toaster") || model.equals("microwave") || model.equals("coffee"); }
        boolean tall() { return model.equals("shower") || model.equals("toilet"); }
        boolean sink() { return model.equals("sink"); }
        boolean lounge() { return model.equals("sofa") || model.equals("table") || model.equals("tv"); }
        boolean floorStanding() {
            return tall() || model.equals("bin") || model.equals("sofa") || model.equals("table");
        }
        boolean needsFront() { return tall() || electric() || sink(); }
        float yaw() {
            return switch (facing) {
                case SOUTH -> 0;
                case NORTH -> 180;
                case EAST -> -90;
                case WEST -> 90;
                default -> throw new IllegalArgumentException("Invalid furniture direction " + facing);
            };
        }
    }

    record Piece(Pos pos, Decor decor, Material support) {
        boolean accepts(Material base, Material space, Material above) {
            if (decor.sink()) {
                return (base == Material.CAULDRON || base == Material.WATER_CAULDRON)
                        && (space == Material.TRIPWIRE_HOOK || space.isAir());
            }
            return base == support && space.isAir() && (!decor.tall() || above.isAir());
        }
    }

    private final int x0, z0;
    private final Map<Integer, Material[]> layers = new HashMap<>();
    private final Map<Pos, Decor> hints = new LinkedHashMap<>();

    FurniturePlan(int cx, int cz) {
        x0 = cx << 4;
        z0 = cz << 4;
    }

    private boolean inside(int x, int z) {
        return x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16;
    }

    @Override public void decor(int x, int y, int z, String model, BlockFace facing) {
        if (inside(x, z)) hints.put(new Pos(x, y, z), new Decor(model, facing));
    }

    private Material[] layer(int y) {
        return layers.computeIfAbsent(y, ignored -> new Material[256]);
    }

    @Override public void set(int x, int y, int z, BlockData data) {
        if (inside(x, z)) layer(y)[(z-z0)*16 + x-x0] = data.getMaterial();
    }

    @Override public void container(int x, int y, int z, BlockData data, PlaceType place) {
        set(x, y, z, data);
    }

    @Override public void fill(int ax, int ay, int az, int bx, int by, int bz, BlockData data) {
        int left = Math.max(0, Math.min(ax,bx)-x0), right = Math.min(15, Math.max(ax,bx)-x0);
        int front = Math.max(0, Math.min(az,bz)-z0), back = Math.min(15, Math.max(az,bz)-z0);
        if (left > right || front > back) return;
        for (int y = Math.min(ay,by); y <= Math.max(ay,by); y++) {
            var plane = layer(y);
            for (int z = front; z <= back; z++)
                Arrays.fill(plane, z*16 + left, z*16 + right + 1, data.getMaterial());
        }
    }

    List<Piece> pieces() {
        var result = new ArrayList<Piece>();
        hints.forEach((pos, decor) -> {
            var plane = layers.get(pos.y()-1);
            Material base = plane == null ? null : plane[(pos.z()-z0)*16 + pos.x()-x0];
            if (base != null && !base.isAir()) result.add(new Piece(pos, decor, base));
        });
        return List.copyOf(result);
    }
}
