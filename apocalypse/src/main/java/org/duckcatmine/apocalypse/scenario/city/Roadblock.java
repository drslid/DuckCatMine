package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.StreetPlan.Surface;

/** Abandoned controls. Only the kerbs carry the posts, leaving the full lane and both footways open. */
record Roadblock(int x, int z, boolean east, int half, Style style) {
    enum Style { TRIAGE, WORKS, BREACH }

    /** The same segment key and midpoint are used by both chunks, including at negative boundaries. */
    static Roadblock at(CityLayout layout, int mx, int mz, boolean east, Sector sector, long key) {
        int radius = Math.max(Math.abs(mx), Math.abs(mz));
        if (radius <= 48 || radius >= CityLayout.CITY_EDGE - 6) return null;
        int chance = switch (sector) {
            case MEDICAL, DOWNTOWN -> 26;
            case INDUSTRIAL -> 18;
            default -> 6;
        };
        if (Math.floorMod(key >>> 40, 100) >= chance) return null;
        Style style = sector == Sector.MEDICAL ? Style.TRIAGE
                : (key & 0x1000) == 0 ? Style.WORKS : Style.BREACH;
        // Local roads bow one block off the historical centreline and are five blocks wide.
        StreetPlan plan = layout.streets();
        int shift = 0, half = 4;
        if (plan != null && plan.at(mx, mz) == Surface.LOCAL) {
            half = 3;
            shift = plan.at(mx - (east ? 0 : 4), mz - (east ? 4 : 0)) == Surface.CURB ? -1 : 1;
        }
        int x = east ? mx : mx + shift, z = east ? mz + shift : mz;
        for (int v = -2; v <= 2; v++) for (int u = -half - 1; u <= half + 1; u++) {
            int wx = x + (east ? v : u), wz = z + (east ? u : v);
            if (Metro.entrance(wx, wz)) return null;
            if (plan == null) continue;
            Surface type = plan.at(wx, wz);
            // Reject bends, pedestrian crossings, cut-throughs and junctions as a whole.
            if (Math.abs(u) > half && type != Surface.WALK) return null;
            if (Math.abs(u) == half && type != Surface.CURB) return null;
            if (Math.abs(u) < half && (!type.drive() || type == Surface.ZEBRA)) return null;
        }
        return new Roadblock(x, z, east, half, style);
    }

    void draw(Canvas out) {
        Frame frame = new Frame(out, x - (east ? 2 : half), z - (east ? half : 2),
                2 * half + 1, 5, east ? BlockFace.EAST : BlockFace.NORTH);
        gate(frame, Terrain.CITY_Y, style);
    }

    /** Capped concrete shoes, reflective bands, a raised clearance bar or its broken ends. */
    private static void gate(Frame f, int y, Style style) {
        int last = f.width() - 1, mid = last / 2;
        var stripe = B.of(switch (style) {
            case TRIAGE -> Material.RED_CONCRETE;
            case WORKS -> Material.ORANGE_CONCRETE;
            case BREACH -> Material.YELLOW_TERRACOTTA;
        });
        var white = B.of(style == Style.BREACH ? Material.POLISHED_BLACKSTONE : Material.WHITE_CONCRETE);
        var steel = B.of(Material.WAXED_WEATHERED_CUT_COPPER);
        for (int u : new int[]{0, last}) {
            int inner = u == 0 ? 1 : last - 1;
            f.fill(u, y + 1, 0, u, y + 1, 4, B.of(Material.ANDESITE));
            f.set(u, y + 1, 0, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.SOUTH, false));
            f.set(u, y + 1, 4, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.NORTH, false));
            f.fill(u, y + 2, 1, u, y + 2, 3, stripe);
            f.set(u, y + 2, 2, white);
            f.fill(u, y + 3, 2, u, y + 4, 2, steel);
            f.set(inner, y + 4, 2, style == Style.BREACH && u == last ? B.COBWEB : B.lantern(true));
        }
        for (int u = 0; u <= last; u++) {
            if (style == Style.BREACH && Math.abs(mid - u) <= 1) continue;
            f.set(u, y + 5, 2, (u & 1) == 0 ? stripe : white);
            f.set(u, y + 6, 2, B.slab(Material.WAXED_WEATHERED_CUT_COPPER_SLAB, false));
        }
        if (style == Style.TRIAGE) cross(f, mid, y + 5, 2);
    }

    private static void cross(Frame f, int u, int y, int v) {
        f.fill(u - 1, y - 1, v, u + 1, y + 1, v, B.of(Material.WHITE_CONCRETE));
        f.fill(u - 1, y, v, u + 1, y, v, B.of(Material.RED_CONCRETE));
        f.fill(u, y - 1, v, u, y + 1, v, B.of(Material.RED_CONCRETE));
    }

    /** The bundled 21×21 triage plot already contains a hospital chest and three supply caches. */
    static void checkpoint(Frame f, int y, long seed) {
        gate(f.sub(7, 0, 7, 5), y, Style.TRIAGE);
        // Cut the rear feet of the posts and the last moss block back to leave a cross aisle to both tents.
        f.fill(6, y + 1, 4, 13, y + 1, 4, B.AIR);
        // Keep a five-block drive through the tent camp. A painted spur leads to the first-aid tent.
        for (int v = 2; v < 18; v++) {
            for (int u : new int[]{8, 12}) {
                if ((CityLayout.mix(seed, u, v) & 7) != 0) f.set(u, y, v, B.of(Material.WHITE_CONCRETE));
            }
        }
        f.fill(12, y, 4, 16, y, 4, B.of(Material.RED_TERRACOTTA));
        f.fill(16, y, 5, 16, y, 7, B.of(Material.RED_TERRACOTTA));
        f.set(14, y + 3, 5, B.lantern(true));
        f.set(18, y + 3, 5, B.lantern(true));
        // A lookout under a corroded awning, entered from the lane. The original campfire is opposite.
        var stone = B.of(Material.MOSSY_STONE_BRICKS);
        f.fill(14, y, 16, 18, y, 19, B.of(Material.POLISHED_ANDESITE));
        f.fill(14, y + 1, 18, 18, y + 3, 18, B.AIR);
        f.fill(14, y + 1, 19, 18, y + 1, 19, stone);
        for (int u : new int[]{14, 18}) for (int v : new int[]{16, 19})
            f.fill(u, y + 1, v, u, y + 3, v, stone);
        f.fill(15, y + 2, 19, 17, y + 3, 19, B.pane(Material.GLASS_PANE, true));
        f.fill(14, y + 4, 16, 18, y + 4, 19, B.slab(Material.WAXED_OXIDIZED_CUT_COPPER_SLAB, false));
        f.set(17, y + 1, 17, B.of(Material.CARTOGRAPHY_TABLE));
        f.set(17, y + 2, 17, B.lantern(false));
        if ((seed & 1) == 0) {
            f.set(15, y + 4, 17, B.AIR);
            f.set(15, y + 3, 19, B.COBWEB);
        }
    }
}
