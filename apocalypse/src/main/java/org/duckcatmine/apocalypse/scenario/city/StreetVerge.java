package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.data.type.HangingMoss;

/** Generation only. A strip is keyed to the whole block between two crossings, never to its chunk. */
record StreetVerge(boolean alongX, int distance, Patch patch, int wireHeight) {
    private static final int CURB = CityLayout.ROAD_HALF + 1;
    private static final int HALF = CityLayout.CELL / 2;

    record Patch(Material soil, Material plant) {}

    static StreetVerge at(long seed, int x, int z) {
        int dx = StreetDetails.offset(x), dz = StreetDetails.offset(z);
        boolean alongX = Math.abs(dx) > Math.abs(dz);
        int across = alongX ? dz : dx;
        int lane = Math.abs(across), distance = Math.abs(alongX ? dx : dz);
        if (lane < CityLayout.ROAD_HALF || lane > CURB || distance < 12 || Metro.entrance(x, z)) return null;
        if (lane == CityLayout.ROAD_HALF && StreetDetails.paving(dx, dz) != null) return null;
        int radius = Math.max(Math.abs(x), Math.abs(z));
        if (radius <= 40 || radius >= CityLayout.CITY_EDGE - 6) return null;

        int along = alongX ? x : z, middle = CityLayout.cellOf(along) * CityLayout.CELL;
        int line = (alongX ? z : x) - across, side = Integer.signum(across);
        int height = lane == CURB ? wireHeight(seed, middle, line, alongX, side, distance) : 0;
        int edge = line + side * CURB;
        long bed = CityLayout.mix(seed ^ 0xAD3EL, alongX ? middle : edge, alongX ? edge : middle);
        Patch patch = (bed & 7) == 0 ? null : patch(bed, along - middle, lane, CityLayout.mix(bed, x, z));
        if (height == 0 && patch == null) return null;
        return new StreetVerge(alongX, distance, patch, height);
    }

    /** A root bed under the kerb tapers to small cracks in the outermost strip of asphalt. */
    private static Patch patch(long bed, int offset, int lane, long h) {
        int centre = (int) ((bed >>> 8) & 15) - 8;
        int width = 5 + (int) ((bed >>> 16) & 3);
        int depth = width - Math.abs(offset - centre) - (lane == CURB ? 0 : 2 + (int) (h & 1));
        if (depth < 0) return null;
        if (lane == CURB && offset == 0) return new Patch(Material.MOSSY_STONE_BRICKS, null);
        if (depth == 0) return new Patch(Material.MOSSY_COBBLESTONE, null);
        Material soil = (h & 4) == 0 ? Material.ROOTED_DIRT : Material.MOSS_BLOCK;
        // Vehicle lanes have no new collision shapes.
        if (lane != CURB) return new Patch(soil, (h & 2) == 0 ? Material.SHORT_GRASS : null);
        Material plant = switch ((int) (h >>> 4) & 7) {
            case 0, 1 -> Material.FERN;
            case 2 -> Material.BUSH;
            case 3 -> Material.AZALEA_LEAVES;
            case 4, 5 -> depth >= 3 ? Material.DARK_OAK_LEAVES : Material.MOSS_CARPET;
            default -> Material.SHORT_GRASS;
        };
        return new Patch(soil, plant);
    }

    /** A single sagging cable on one side of selected stretches. All columns agree on both anchors. */
    private static int wireHeight(long seed, int middle, int line, boolean alongX, int side, int distance) {
        if (distance < 14) return 0;
        if (Math.abs(line) <= 40 && Math.abs(middle) - (HALF - 14) <= 40) return 0;
        if (alongX && line == Metro.Z && side > 0) return 0;
        long h = CityLayout.mix(seed ^ 0xC4B1EL, alongX ? middle : line, alongX ? line : middle);
        if ((h & 1) == 0 || ((h & 2) == 0 ? -1 : 1) != side) return 0;
        return distance < 17 ? 10 : distance < 21 ? 9 : 8;
    }

    void draw(Canvas out, long seed, int x, int z) {
        int y = Terrain.CITY_Y;
        if (patch != null) {
            out.set(x, y, z, B.of(patch.soil()));
            Material plant = patch.plant();
            if (plant != null) out.set(x, y + 1, z, switch (plant) {
                case DARK_OAK_LEAVES, AZALEA_LEAVES -> B.leaves(plant);
                default -> B.of(plant);
            });
        }
        if (wireHeight == 0) return;
        if (distance == 14) {
            pole(out, x, y, z, alongX, CityLayout.mix(seed, x, z));
        } else if (distance == 17 || distance == 21) {
            out.fill(x, y + wireHeight, z, x, y + wireHeight + 1, z, B.pane(Material.IRON_BARS, alongX));
        } else {
            out.set(x, y + wireHeight, z, B.log(Material.IRON_CHAIN, alongX ? Axis.X : Axis.Z));
        }
    }

    private static void pole(Canvas out, int x, int y, int z, boolean alongX, long h) {
        int dx = alongX ? 0 : 1, dz = alongX ? 1 : 0;
        out.set(x, y + 1, z, B.of(Material.MOSSY_COBBLESTONE));
        out.fill(x, y + 2, z, x, y + 8, z, B.log(Material.STRIPPED_DARK_OAK_LOG, Axis.Y));
        // The entire crossarm sits in the same chunk (avenues are centred at chunk offset eight).
        out.fill(x - dx, y + 9, z - dz, x + dx, y + 9, z + dz, B.log(Material.DARK_OAK_LOG, alongX ? Axis.Z : Axis.X));
        out.set(x, y + 10, z, B.of(Material.POLISHED_BLACKSTONE_WALL));
        for (int sign = -1; sign <= 1; sign += 2) {
            int sx = x + sign * dx, sz = z + sign * dz;
            out.set(sx, y + 10, sz, B.slab(Material.WAXED_WEATHERED_CUT_COPPER_SLAB, false));
            int length = (int) ((h >>> (sign < 0 ? 8 : 10)) & 3);
            for (int i = 1; i <= length; i++) {
                HangingMoss moss = (HangingMoss) B.of(Material.PALE_HANGING_MOSS);
                moss.setTip(i == length);
                out.set(sx, y + 9 - i, sz, moss);
            }
        }
    }
}
