package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

/** Surface finish for new streets only. The original ground remains the baseline for old renovation plans. */
final class StreetDetails {
    private static final int CURB = CityLayout.ROAD_HALF + 1;

    private StreetDetails() {
    }

    /** Signed distance from the nearest avenue, including the negative quadrants. */
    static int offset(int coordinate) {
        return Math.floorMod(coordinate, CityLayout.CELL) - CityLayout.CELL / 2;
    }

    /** null leaves the worn asphalt and the original zebra markings visible. */
    static Material paving(int dx, int dz) {
        boolean alongX = Math.abs(dx) > Math.abs(dz);
        int along = alongX ? dx : dz, lane = alongX ? dz : dx;
        int distance = Math.abs(along), side = Math.abs(lane);
        if (side == CURB) {
            if (distance >= 5 && distance <= 7) return Material.YELLOW_TERRACOTTA;
            return distance % 6 == 0 ? Material.STONE_BRICKS : Material.POLISHED_ANDESITE;
        }
        if (side > CityLayout.ROAD_HALF || distance <= CityLayout.ROAD_HALF) return null;
        // Right-hand traffic. Only the half of the carriageway arriving at a crossing gets a stop bar.
        if (distance == 8 && (alongX ? along * lane < 0 : along * lane > 0)) return Material.WHITE_CONCRETE;
        if (side == CityLayout.ROAD_HALF && (distance == 12 || distance == 23))
            return Material.WAXED_WEATHERED_COPPER_GRATE;
        if (lane == -1 && along == 16) return Material.CHISELED_POLISHED_BLACKSTONE;
        return null;
    }

    static void column(Canvas canvas, CityLayout layout, int x, int z) {
        int dx = offset(x), dz = offset(z);
        int rx = Math.abs(dx), rz = Math.abs(dz);
        if (Math.min(rx, rz) > CURB || Metro.entrance(x, z)) return;
        int y = Terrain.CITY_Y;
        Material paving = paving(dx, dz);
        if (paving != null) canvas.set(x, y, z, B.of(paving));
        int radius = Math.max(Math.abs(x), Math.abs(z));
        if (radius <= 40 || radius >= CityLayout.CITY_EDGE) return;
        if (rx == CURB && rz == CURB) {
            // Crossings are centred at chunk offset 8, including negative chunks. The whole arm fits.
            int cx = x - dx, cz = z - dz;
            long h = CityLayout.mix(layout.seed() ^ 0x517AL, cx, cz);
            if ((h & 3) != 0 && layout.sectorAt(cx, cz) != Sector.OUTSKIRTS)
                signal(canvas, x, y, z, dx, dz, h);
            return;
        }
        // Keep the inner sidewalk open. Avoid zebra landings, lamp posts and the street trees.
        if (Math.min(rx, rz) != CURB || Math.max(rx, rz) < 8 || Math.max(rx, rz) > 10) return;
        boolean alongX = rz == CURB;
        int distance = alongX ? rx : rz;
        int mx = alongX ? x - dx + Integer.signum(dx) * 9 : x;
        int mz = alongX ? z : z - dz + Integer.signum(dz) * 9;
        long h = CityLayout.mix(layout.seed() ^ 0xB34CL, mx, mz);
        if ((h & 7) == 0) {
            BlockFace back = alongX ? dz < 0 ? BlockFace.NORTH : BlockFace.SOUTH : dx < 0 ? BlockFace.WEST : BlockFace.EAST;
            canvas.set(x, y + 1, z, B.stairs(Material.SPRUCE_STAIRS, back, false));
        } else if ((h & 7) == 1 && distance == 9) {
            canvas.set(x, y + 1, z, B.of(Material.RED_NETHER_BRICK_WALL));
            canvas.set(x, y + 2, z, B.slab(Material.WAXED_CUT_COPPER_SLAB, false));
        }
    }

    /** A rusted hood with an amber lens. The only light is the original lamp managed by FixtureService. */
    static void shade(Canvas out, int x, int z, boolean alongX) {
        int radius = Math.max(Math.abs(x), Math.abs(z));
        if (radius <= 40 || radius >= CityLayout.CITY_EDGE - 6) return;
        int sx = alongX ? x : x - Integer.signum(offset(x));
        int sz = alongX ? z - Integer.signum(offset(z)) : z;
        if (Metro.entrance(sx, sz)) return;
        int y = Terrain.CITY_Y + 4;
        out.fill(x, y + 1, z, sx, y + 1, sz, B.slab(Material.WAXED_EXPOSED_CUT_COPPER_SLAB, false));
        out.set(sx, y, sz, B.pane(Material.ORANGE_STAINED_GLASS_PANE, alongX));
    }

    private static void signal(Canvas canvas, int x, int y, int z, int dx, int dz, long h) {
        boolean alongX = dx * dz < 0;
        int sx = alongX ? x : x - Integer.signum(dx) * 2;
        int sz = alongX ? z - Integer.signum(dz) * 2 : z;
        BlockData mast = B.of(Material.POLISHED_DEEPSLATE_WALL);
        canvas.set(x, y + 1, z, B.of(Material.POLISHED_DEEPSLATE));
        canvas.fill(x, y + 2, z, x, y + 6, z, mast);
        canvas.fill(x, y + 7, z, sx, y + 7, sz, B.slab(Material.POLISHED_DEEPSLATE_SLAB, false));
        canvas.fill(sx, y + 4, sz, sx, y + 6, sz, B.of(Material.BLACK_CONCRETE));
        int fx = alongX ? sx + Integer.signum(dx) : sx, fz = alongX ? sz : sz + Integer.signum(dz);
        boolean dead = (h & 12) == 0;
        boolean stop = alongX == ((h & 16) == 0);
        canvas.set(fx, y + 6, fz, B.pane(dead || !stop ? Material.BLACK_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE, !alongX));
        canvas.set(fx, y + 5, fz, B.pane(Material.GRAY_STAINED_GLASS_PANE, !alongX));
        canvas.set(fx, y + 4, fz, B.pane(dead || stop ? Material.BLACK_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE, !alongX));
        canvas.set(fx, y + 7, fz, B.slab(Material.BLACKSTONE_SLAB, false));
    }
}
