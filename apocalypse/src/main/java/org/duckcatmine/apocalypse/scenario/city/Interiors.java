package org.duckcatmine.apocalypse.scenario.city;

import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** V14 furniture is independent of the façade, resident, damage, loot and cellar rolls. */
final class Interiors {
    static final int COUNT = 20;
    // Each stride is coprime to 20. No two neighbours in a tower share a plan, even at eight floors.
    private static final int[] STRIDES = {1, 3, 7, 9, 11, 13, 17, 19};

    private Interiors() {}

    static int house(long seed) {
        return Math.floorMod(CityLayout.mix(seed, 0x484f555345L, 14), COUNT);
    }

    static int flat(long seed, int level, boolean right) {
        long roll = CityLayout.mix(seed, 0x464c4154L, 14);
        int start = Math.floorMod(roll, COUNT);
        int step = STRIDES[(int) (roll >>> 32) & 7];
        int door = 2 * level + (right ? 1 : 0);
        return (start + step * door) % COUNT;
    }

    static void furnish(Placement p, Frame f) {
        if (ApartmentStyles.supports(p)) {
            int floors = Homes.storeys(p.seed());
            for (int level = 0; level < floors; level++) {
                FlatRooms.furnish(p, f, level, false, flat(p.seed(), level, false));
                FlatRooms.furnish(p, f, level, true, flat(p.seed(), level, true));
            }
        } else if (RowAttics.supports(p)) {
            RowRooms.furnish(p, f, house(p.seed()));
        } else if (HomeRepairs.porch(p) && StructureLibrary.bundledHouses()) {
            PavilionRooms.furnish(p, f, house(p.seed()));
        }
    }
}
