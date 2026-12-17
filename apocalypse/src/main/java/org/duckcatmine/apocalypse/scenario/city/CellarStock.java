package org.duckcatmine.apocalypse.scenario.city;

import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** An independent roll, so the existing beds, cellar stairs and loot keep their coordinates. */
final class CellarStock {
    private CellarStock() {}

    /** Same footprint and seed gate as the old trapdoor generator, independent of the front door. */
    static boolean trapdoor(Placement p) {
        return (p.kind() == CityLayout.Kind.HOUSE_SMALL || p.kind() == CityLayout.Kind.HOUSE_LARGE
                || p.kind() == CityLayout.Kind.FARMHOUSE)
                && !HomeRepairs.porch(p) && !(p.width() >= 12 && p.depth() >= 15)
                && p.width() >= 9 && p.depth() >= 9 && Math.floorMod(p.seed() >>> 11, 3L) == 0;
    }

    static boolean corner(Placement p, int x, int y, int z) {
        int dx = x - p.minX(), dz = z - p.minZ();
        return y == p.floorY() - 4 && (dx == 2 || dx == 6) && (dz == 2 || dz == 6) && trapdoor(p);
    }

    static boolean rich(Placement p) {
        if (p.kind() != CityLayout.Kind.HOUSE_SMALL && p.kind() != CityLayout.Kind.HOUSE_LARGE) return false;
        if (!HomeInteriors.supports(p) && !(p.width() == 15 && p.depth() == 14)) return false;
        return Math.floorMod(CityLayout.mix(p.seed(), 0x43415645L, 6), 5) == 0;
    }

    static void render(Placement p, Frame f, boolean modular) {
        if (!rich(p)) return;
        if (modular) {
            if (!StructureLibrary.bundledHouses()) return;
            int y = p.floorY() - 4;
            Structures.barrel(f, 4, y, 3, PlaceType.STOCKPILE);
            Structures.barrel(f, 4, y, 7, PlaceType.STOCKPILE);
            Structures.barrel(f, 5, y, 8, PlaceType.STOCKPILE);
            Structures.barrel(f, 9, y, 8, PlaceType.STOCKPILE);
        } else if (HomeInteriors.supports(p)) {
            int y = p.floorY() - 3;
            Structures.barrel(f, 1, y, 4, PlaceType.STOCKPILE);
            Structures.barrel(f, 5, y, 3, PlaceType.STOCKPILE);
            Structures.barrel(f, f.width() - 2, y, 6, PlaceType.STOCKPILE);
            Structures.barrel(f, f.width() - 3, y, f.depth() - 3, PlaceType.STOCKPILE);
        }
    }
}
