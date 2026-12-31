package org.duckcatmine.apocalypse.scenario.city;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/**
 * V15. Fit the existing households without re-rolling residents, shifting beds or creating
 * extra stock. Heights in this file start at the foot of the furniture, not at the floor.
 */
final class Household {
    private Household() {}

    static void furnish(Placement p, Frame f, int revision) {
        boolean salon = revision >= 16;
        int y = p.floorY() + 1;
        switch (p.kind()) {
            case APARTMENT -> {
                if (!ApartmentStyles.supports(p)) return;
                int floors = Homes.storeys(p.seed());
                for (int level = 0; level < floors; level++) {
                    for (int x : new int[]{1, 10}) {
                        int variant = Interiors.flat(p.seed(), level, x == 10);
                        flat(f, x, y + 4 * level, variant, salon);
                        if (salon) FlatRooms.salon(p, f, level, x == 10, variant);
                        else FlatRooms.seating(p, f, level, x == 10, variant);
                    }
                }
            }
            case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE -> {
                if (HomeRepairs.porch(p)) {
                    if (StructureLibrary.bundledHouses()) PavilionRooms.domestic(p, f, Interiors.house(p.seed()), salon);
                } else {
                    house(f, y, p.kind() == Kind.HOUSE_LARGE, Interiors.house(p.seed()), salon);
                }
            }
            case FARM -> house(f.sub(3, 4, 9, 9), y, false, Interiors.house(p.seed()), salon);
            case CABIN -> cabin(f.sub(2, 2, 7, 7), y, salon);
            default -> { }
        }
    }

    private static Material textile(int variant) {
        return switch (variant % 5) {
            case 0 -> GREEN_CARPET;
            case 1 -> ORANGE_CARPET;
            case 2 -> LIGHT_BLUE_CARPET;
            case 3 -> CYAN_CARPET;
            default -> RED_CARPET;
        };
    }

    private static void tap(Frame f, int x, int y, int z, BlockFace face) {
        f.set(x, y, z, B.of(CAULDRON));
        f.set(x, y + 1, z, B.facing(TRIPWIRE_HOOK, face));
        f.decor(x, y + 1, z, "sink", face);
    }

    /** Flush drain and ceiling rose. A shower never adds a solid collision to the wet-room aisle. */
    static void shower(Frame f, int x, int y, int z, BlockFace face) {
        f.set(x, y - 1, z, B.of(WAXED_EXPOSED_COPPER_GRATE));
        f.fill(x, y, z, x, y + 1, z, B.AIR);
        f.set(x, y + 2, z, B.slab(SMOOTH_STONE_SLAB, true));
        f.decor(x, y, z, "shower", face);
    }

    static void toilet(Frame f, int x, int y, int z, BlockFace face) {
        f.set(x, y - 1, z, B.of(QUARTZ_BRICKS));
        f.fill(x, y, z, x, y + 1, z, B.AIR);
        f.decor(x, y, z, "toilet", face);
    }

    private static void flat(Frame f, int x, int y, int variant, boolean salon) {
        // Four stations, work surface over the pantry. The shelf over the oven doubles as a hood.
        f.set(x, y + 2, 1, B.of(STRIPPED_DARK_OAK_WOOD));
        f.set(x + 1, y + 2, 1, B.of(WAXED_EXPOSED_COPPER_GRATE));
        f.set(x + 3, y + 2, 1, B.slab(SPRUCE_SLAB, true));
        f.decor(x, y + 1, 1, "dishes", SOUTH);
        f.decor(x + 2, y + 1, 1, "sink", SOUTH);
        // Keep the entire cross-aisle at v=4 and the workshop benches at v=5,6.
        f.fill(x + 3, y, 2, x + 3, y, 3, B.of(STRIPPED_BIRCH_WOOD));
        f.fill(x + 3, y + 1, 2, x + 3, y + 1, 3, B.AIR);
        f.fill(x + 3, y + 2, 2, x + 3, y + 2, 3, B.slab(SPRUCE_SLAB, true));
        f.decor(x + 3, y + 1, 2, "microwave", WEST);
        f.decor(x + 3, y + 1, 3, variant % 3 == 0 ? "coffee" : "toaster", WEST);
        f.fill(x + 1, y, 5, x + 2, y, 6, B.of(textile(variant)));
        f.set(x + 1, y + 2, 6, B.lantern(true));
        f.set(x + 2, y + 2, 6, B.slab(SPRUCE_SLAB, true));
        // A separate shower recess opens off the dressing area, before the washroom door.
        // Leave (2,11) free between the pharmacy, the washbasin and the corner WC.
        if (salon) {
            // The pharmacy and basin used to trap the WC in a blind corner. The new
            // recesses share the dry threshold between the two doors.
            shower(f, x + 1, y, 9, EAST);
            // The outside bay may have lost its masonry in the original decay pass.
            // v=9 is between windows. Keep the accent in the shared stairwell.
            if (x + 4 == f.width() - 1) f.fill(x + 4, y, 9, x + 4, y + 1, 9, B.of(POLISHED_ANDESITE));
            toilet(f, x + 3, y, 9, WEST);
            f.fill(x + 3, y, 12, x + 3, y + 1, 12, B.of(SMOOTH_QUARTZ));
            f.set(x + 3, y + 1, 12, B.slab(QUARTZ_SLAB, true));
        } else {
            shower(f, x + 3, y, 9, WEST);
            toilet(f, x + 3, y, 12, NORTH);
        }
        f.set(x + 3, y, 13, B.of(SMOOTH_QUARTZ));
        f.set(x + 3, y + 1, 13, B.of(QUARTZ_BRICKS));
        f.set(x + 2, y + 2, 13, B.of(LIGHT_BLUE_STAINED_GLASS));
        f.decor(x + 2, y + 1, 12, "sink", NORTH);
        f.decor(x + 1, y + 1, 13, "bedside", NORTH);
        f.set(x + 1, y, 12, B.of(textile(variant)));
    }

    private static void house(Frame f, int y, boolean tall, int variant, boolean salon) {
        int w = f.width(), d = f.depth(), rear = d - 2;
        boolean row = w >= 12 && d >= 15;
        int night = tall ? y + 4 : y;
        // The odd third bay has a solid side wall even when the adjoining glass is missing.
        tap(f, 1, y, 3, EAST);
        f.set(1, y + 2, 1, B.of(STRIPPED_SPRUCE_WOOD));
        f.set(1, y + 2, 2, B.of(WAXED_EXPOSED_COPPER_GRATE));
        f.set(1, y + 2, 3, B.slab(SPRUCE_SLAB, true));
        f.decor(1, y + 1, 1, "dishes", EAST);
        if (row) {
            // The new return closes the original north passage. Keep a direct route to the pantry.
            f.fill(2, y, 3, 4, y + 1, 3, B.AIR);
            f.fill(3, y, 1, 3, y + 1, 1, B.of(IRON_BLOCK));
            f.set(3, y + 2, 1, B.slab(SPRUCE_SLAB, true));
            f.fill(4, y, 1, 4, y, 2, B.of(STRIPPED_OAK_WOOD));
            f.fill(4, y + 1, 1, 4, y + 1, 2, B.AIR);
            f.set(4, y + 2, 1, B.of(STRIPPED_SPRUCE_WOOD));
            f.decor(4, y + 1, 1, "microwave", EAST);
            f.decor(4, y + 1, 2, variant % 2 == 0 ? "coffee" : "toaster", EAST);
            f.fill(3, y, 2, 3, y + 1, 2, B.AIR);
            f.decor(3, y, 2, "bin", SOUTH);
            if (salon) RowRooms.salon(f, y, variant);
            else f.fill(w - 6, y, 5, w - 5, y, 5, B.stairs(DARK_OAK_STAIRS, NORTH, false));
            f.fill(w - 6, y, 6, w - 5, y, 6, B.of(textile(variant)));
            f.set(w - 3, night + 1, rear, B.AIR);
            f.decor(w - 3, night + 1, rear, tall ? "radio" : "bedside", NORTH);
            if (tall) f.decor(2, night + 1, rear, "bedside", NORTH);
        } else {
            // In the compact plan the bed may be directly under the old hanging lamp.
            f.set(w - 2, y + 2, rear, B.AIR);
            f.set(w / 2, y + 2, 2, B.lantern(true));
            if (!salon || tall) f.decor(tall ? 2 : 1, night + 1, rear, "bedside", NORTH);
            if (salon && tall) duplex(f, y, variant);
        }
        if (salon) {
            // Reserve an opaque service pier between the two historical windows.
            int pier = tall ? 0 : w - 1;
            f.fill(pier, night, 3, pier, night + 1, 3, B.of(POLISHED_ANDESITE));
        }
        if (tall) {
            f.decor(1, night + 1, 1, "sink", EAST);
            f.fill(2, night, 1, 2, night + 1, row ? 4 : 3, B.AIR);
            toilet(f, 1, night, 3, EAST);
            if (row) shower(f, 1, night, 4, EAST);
            else shower(f, 3, night, 1, SOUTH);
            f.set(2, night, 2, B.of(LIGHT_GRAY_CARPET));
            if (row) f.fill(1, night, 5, 3, night + 2, 5, B.of(LIGHT_GRAY_TERRACOTTA));
        } else {
            f.decor(w - 2, night + 1, 1, "sink", WEST);
            f.fill(w - 3, night, 1, w - 3, night + 1, 3, B.AIR);
            toilet(f, w - 2, night, 3, WEST);
            if (row) {
                f.fill(w - 3, y, 4, w - 3, y + 1, 4, B.AIR);
                shower(f, w - 2, night, 4, WEST);
                f.fill(w - 4, y, 4, w - 4, y + 2, 4, B.of(LIGHT_GRAY_TERRACOTTA));
                f.fill(w - 4, y, 5, w - 2, y + 2, 5, B.of(LIGHT_GRAY_TERRACOTTA));
                f.set(w - 2, y + 1, 5, B.of(LIGHT_BLUE_STAINED_GLASS));
                for (int h = 0; h <= 1; h++)
                    f.set(w - 3, y + h, 5, B.door(BIRCH_DOOR, SOUTH, h == 1, false));
            } else {
                shower(f, 1, night, d / 2 + 1, EAST);
                if (salon) compact(f, y, variant);
                else f.set(w - 3, night, rear, B.stairs(SPRUCE_STAIRS, SOUTH, false));
            }
        }
    }

    /** Compact duplex. Leave the old dining table behind the sofa and the stair lane on the right. */
    private static void duplex(Frame f, int y, int variant) {
        f.fill(1, y, 4, 5, y + 1, 5, B.AIR);
        f.decor(1, y, 4, "sofa", EAST);
        f.decor(1, y, 5, "sofa", EAST);
        f.fill(2, y, 4, 4, y, 5, B.of(textile(variant)));
        f.set(3, y, 4, B.AIR);
        f.decor(3, y, 4, "table", WEST);
        f.set(5, y, 4, B.of(STRIPPED_DARK_OAK_WOOD));
        f.decor(5, y + 1, 4, "tv", WEST);
        f.set(5, y, 5, B.of(BOOKSHELF));
        f.set(5, y + 1, 5, B.of(POTTED_FERN));
    }

    /** The small houses share a sleeping and sitting room. Leave the bedside aisle open. */
    private static void compact(Frame f, int y, int variant) {
        int seat = f.width() - 3, rear = f.depth() - 2;
        f.decor(1, y + 1, rear, "tv", EAST);
        f.decor(seat, y, rear, "sofa", WEST);
        f.fill(2, y, rear, seat - 1, y, rear, B.of(textile(variant)));
        if (f.depth() >= 9) f.decor(2, y, rear - 1, "table", EAST);
    }

    private static void cabin(Frame f, int y, boolean salon) {
        // The hearth stays opposite the entrance, right beside the sleeping nook.
        tap(f, 1, y, 2, EAST);
        f.decor(1, y + 1, 1, "coffee", EAST);
        f.set(1, y + 2, 1, B.slab(SPRUCE_SLAB, true));
        if (salon) {
            // One-seat fireside corner, with access on either side of the low cabinet.
            f.decor(1, y, 3, "sofa", EAST);
            f.set(2, y, 3, B.of(RED_CARPET));
            f.set(3, y, 3, B.of(STRIPPED_SPRUCE_WOOD));
            f.decor(3, y + 1, 3, "tv", WEST);
        } else f.set(1, y, 3, B.stairs(SPRUCE_STAIRS, WEST, false));
        f.fill(5, y, 4, 5, y + 2, 4, B.of(STRIPPED_SPRUCE_WOOD));
        tap(f, 5, y, 3, WEST);
        // Tie the spout to the solid partition rather than the breakable window behind it.
        f.set(5, y + 1, 3, B.facing(TRIPWIRE_HOOK, NORTH));
        if (salon) f.fill(6, y, 2, 6, y + 1, 2, B.of(SPRUCE_PLANKS));
        toilet(f, 5, y, 2, WEST);
        shower(f, 4, y, 4, WEST);
        f.set(4, y + 2, 3, B.of(LIGHT_BLUE_STAINED_GLASS));
        f.set(4, y + 2, 2, B.of(LIGHT_BLUE_STAINED_GLASS));
        f.set(3, y + 2, 3, B.lantern(true));
    }
}
