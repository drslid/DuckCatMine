package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.data.type.HangingMoss;

/** Weathering pass for 15×15 towers in new chunks. The occupied floors and bridge height stay fixed. */
record TowerRuins(long seed, boolean right, int breachedFloors, int tiers) {
    static TowerRuins plan(long seed) {
        long h = CityLayout.mix(seed, 15, 14);
        int broken = Math.min(Homes.storeys(seed) - 1, (int) (h >>> 1 & 3));
        return new TowerRuins(seed, (h & 1) != 0, broken, Math.max(0, (int) (h >>> 3 & 7) - 4));
    }

    /** Local distance from the broken corner. The centre three lanes are reserved on every side. */
    int u(int inset) {
        return right ? 14 - inset : inset;
    }

    void draw(Frame f, int roof) {
        if (breachedFloors > 0) breach(f, roof);
        if (tiers > 0) skeleton(f, roof);
        // Plant the intact balcony on the other side. The moss hangs from solid masonry
        // rather than thin railings and cannot spread down to a door as living vines would.
        int rail = roof - 4 * (int) (seed >>> 4 & 1);
        int start = 10 + (int) (seed >>> 5 & 1), end = 12 - (int) (seed >>> 6 & 1);
        for (int i = start; i <= end; i++) {
            long h = CityLayout.mix(seed, i, rail);
            f.set(u(i), rail, -1, B.of(Material.MOSSY_STONE_BRICKS));
            f.set(u(i), rail + 1, -1, B.leaves((h & 1) == 0 ? Material.AZALEA_LEAVES : Material.OAK_LEAVES));
            if ((h & 6) == 0) f.set(u(i), rail + 2, -1, B.leaves(Material.OAK_LEAVES));
            int length = 1 + (int) (h >>> 3 & 3);
            for (int drop = 1; drop <= length; drop++) {
                var moss = (HangingMoss) B.of(Material.PALE_HANGING_MOSS);
                moss.setTip(drop == length);
                f.set(u(i), rail - drop, -1, moss);
            }
        }
    }

    private void breach(Frame f, int roof) {
        // A stepped bite out of the street corner. Keep the floor plates, kitchen tap
        // supports and all interior blocks, even when the last balcony has fallen away.
        int tap = right ? 12 : 3;
        for (int level = 0; level < breachedFloors; level++) {
            int top = roof - 4 * level, width = 4 - level;
            f.fill(u(1), top - 3, -1, u(width), top + 1, -1, B.AIR);
            for (int dy = 1; dy <= 3; dy++) {
                int y = top - dy, cut = dy == 3 ? width - 1 : width;
                f.fill(u(0), y, 0, u(0), y, cut, B.AIR);
                for (int i = 1; i <= cut; i++) if (u(i) != tap) f.set(u(i), y, 0, B.AIR);
                f.set(u(0), y, cut + 1, B.of(Material.CRACKED_STONE_BRICKS));
            }
            f.set(u(0), top - 3, 0, B.of(Material.IRON_BARS));
        }
        f.fill(u(0), roof, 0, u(2), roof + 1, 0, B.AIR);
        f.fill(u(0), roof, 1, u(0), roof + 1, 3, B.AIR);
        f.set(u(0), roof + 1, 4, B.of(Material.IRON_BARS));
    }

    // Only the rear and side frames of the burned-out floors remain above the playable roof.
    // Columns at 0, 5, 9 and 14 keep the cross free even with all four bridges attached.
    int span(int tier) {
        return switch (tiers - tier) {
            case 3 -> 14;
            case 2 -> 9;
            default -> 5;
        };
    }

    private void skeleton(Frame f, int roof) {
        var beam = B.of(Material.CRACKED_STONE_BRICKS);
        var column = B.of(Material.POLISHED_BASALT);
        var steel = B.of(Material.IRON_BARS);
        for (int tier = 0; tier < tiers; tier++) {
            int y = roof + tier * 4, width = span(tier);
            f.fill(u(0), y + 4, 14, u(width), y + 4, 14, beam);
            f.fill(u(0), y + 4, 14, u(0), y + 4, 14 - Math.min(width, 9), beam);
            for (int i : new int[]{0, 5, 9, 14}) {
                if (i > width) break;
                f.fill(u(i), y + 1, 14, u(i), y + 3, 14, column);
                f.fill(u(i), y + 5, 14, u(i), y + 6, 14, steel);
                if (i == 0 || i == 14) continue;
                f.fill(u(0), y + 1, 14 - i, u(0), y + 3, 14 - i, column);
                f.set(u(0), y + 5, 14 - i, steel);
            }
            f.set(u(width - 1), y + 5, 14, steel);
            f.set(u(0), y + 3, 13, B.of(Material.CRACKED_DEEPSLATE_TILES));
        }
        int peak = roof + tiers * 4;
        f.set(u(0), peak + 3, 14, B.of(Material.RED_CONCRETE));
        f.set(u(0), peak + 4, 14, B.lit(Material.REDSTONE_TORCH));
    }
}
