package org.duckcatmine.apocalypse.scenario.city;

import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/** Furnished homes: living/sleeping spaces, kitchens, bathrooms, and usable stairs. */
final class Homes {
    private Homes() {}
    static void house(Frame f, Random r, int y0, int floors, PlaceType place) {
        house(f,r,y0,floors,place,true);
    }

    static void house(Frame f, Random r, int y0, int floors, PlaceType place, boolean modern) {
        LegacyHomes.house(f, r, y0, floors, place);
        int w = f.width(), d = f.depth(), y = y0 + 1;
        if (modern) {
            int roof = y0 + floors * 4;
            f.fill(0, roof + 1, 0, w - 1, roof + d / 2, d - 1, B.AIR);
            Structures.gable(f, w, d, roof, floors == 1 ? Material.DARK_OAK_STAIRS : Material.DEEPSLATE_TILE_STAIRS,
                    B.of(Material.DEEPSLATE_TILES), B.of(Material.BRICKS));
        }
        f.fill(1, y, 1, w - 2, y + 2, d - 2, B.AIR);
        kitchenSide(f,y,modern ? PlaceType.KITCHEN : place);
        if (floors == 1) {
            int partition = Math.max(4, d / 2);
            f.fill(1, y, partition, w - 2, y + 2, partition, B.of(Material.WHITE_TERRACOTTA));
            opening(f, w / 2, y, partition);
            Structures.bed(f, w - 2, y, d - 2, d - 3, Material.LIGHT_BLUE_BED);
            Structures.chest(f, 1, y, d - 2, BlockFace.NORTH, modern ? PlaceType.BEDROOM : place);
            f.set(1, y + 1, d - 2, B.AIR);
            f.set(1,y,partition+1,B.of(Material.BOOKSHELF));
            sofa(f,w-3,y,partition-1);
        } else {
            sofa(f, 1, y, d / 2);
            Structures.table(f, new Random(7), w / 2, y, d - 3);
            f.fill(1, y0 + 5, 1, w - 2, y0 + 7, d - 2, B.AIR);
            Structures.bed(f, 1, y0 + 5, d - 2, d - 3, Material.GREEN_BED);
            Structures.chest(f, 2, y0 + 5, d - 2, BlockFace.NORTH, modern ? PlaceType.BEDROOM : place);
            f.fill(1, y0 + 5, d / 2, w - 3, y0 + 7, d / 2, B.of(Material.WHITE_TERRACOTTA));
            opening(f, w / 2, y0 + 5, d / 2);
            bathroom(f, 1, y0 + 5, 1);
            stairs(f, w - 2, y0, 2);
            Structures.barrel(f, 1, y, d - 2, modern ? PlaceType.KITCHEN : place);
        }
        if (modern) {
            // Narrow plots share a wet wall. The wider terraces also have a separate washroom.
            int wash = y + (floors - 1) * 4;
            if (floors == 1) f.set(w - 2, wash, 1, B.of(Material.CAULDRON));
            Structures.barrel(f, floors == 1 ? w - 2 : 1, wash, 2, PlaceType.BATHROOM);
            if (w >= 12 && d >= 15) {
                if (floors == 2) {
                    f.fill(3, wash, 1, 3, wash + 2, 4, B.of(Material.WHITE_TERRACOTTA));
                    f.fill(1, wash, 4, 3, wash + 2, 4, B.of(Material.WHITE_TERRACOTTA));
                    opening(f, 3, wash, 3, BlockFace.EAST);
                    stairs(f, w - 3, y0, 2);
                }
                cellar(f, y0 - 4);
                for (int u : new int[]{2, 3}) stairs(f, u, y0 - 4, d - 6);
                f.fill(w - 4, y + 1, d - 2, w - 3, y + 1, d - 2, B.of(Material.BLACK_CONCRETE));
            }
        }
        f.set(w - 2, y + 2, d - 2, B.lantern(true));
        f.set(w / 2, y + 2, 0, B.of(Material.SEA_LANTERN));
        // A seven-block-wide home used to put the crafting table immediately behind the front door.
        f.fill(w/2,y,1,w/2,y+1,2,B.AIR);
        f.set(w/2,y,0,B.door(Material.OAK_DOOR,BlockFace.NORTH,false,false));
        f.set(w/2,y+1,0,B.door(Material.OAK_DOOR,BlockFace.NORTH,true,false));
    }
    static int storeys(long seed) {
        return LegacyHomes.storeys(new Random(seed)) + ((seed & 3) == 1 ? 3 : 0);
    }

    static void apartment(Frame f, Random r, int y0, long seed, boolean modern) {
        int floors = LegacyHomes.apartment(f, r, y0), w = f.width(), d = f.depth(), mid = w / 2;
        if (modern) {
            int height = storeys(seed);
            for (int level = floors; level < height; level++) {
                int fy = y0 + level * 4;
                Structures.walls(f, w, d, fy + 1, fy + 3, B.of(Material.GRAY_CONCRETE));
                Structures.corners(f, w, d, fy + 1, fy + 3, B.of(Material.POLISHED_BASALT));
                Structures.windows(f, r, w, d, fy + 2, w, w, Material.SPRUCE_PLANKS);
                // Smoke-blackened corner where the curtain wall has fallen away.
                for (int x = 1; x <= 5; x++) {
                    var panel = (seed + x + level) % 4 == 0 ? B.AIR : B.pane(Material.GRAY_STAINED_GLASS_PANE, true);
                    f.fill(x, fy + 1, 0, x, fy + 2, 0, panel);
                }
                f.fill(0, fy + 4, 0, w - 1, fy + 4, d - 1, B.of(Material.POLISHED_ANDESITE));
            }
            floors = height;
            int roof = y0 + floors * 4;
            Structures.flatRoof(f, w, d, roof, B.of(Material.POLISHED_ANDESITE), B.of(Material.STONE_BRICK_WALL));
        }
        for (int level = 0; level < floors; level++) {
            int fy = y0 + level * 4, y = fy + 1;
            f.fill(1, y, 1, w - 2, y + 2, d - 2, B.AIR);
            f.fill(mid - 2, y, 1, mid - 2, y + 2, d - 2, B.of(Material.WHITE_TERRACOTTA));
            f.fill(mid + 2, y, 1, mid + 2, y + 2, d - 2, B.of(Material.WHITE_TERRACOTTA));
            for (int doorX : new int[]{mid - 2, mid + 2}) opening(f, doorX, y, 4, BlockFace.EAST);
            for (int x : new int[]{1, mid + 3}) {
                kitchen(f, y, x, 1, modern ? PlaceType.KITCHEN : PlaceType.HOUSE);
                sofa(f, x, y, 5);
                f.fill(x, y, 8, x + 3, y + 2, 8, B.of(Material.WHITE_TERRACOTTA));
                opening(f, x + 2, y, 8);
                Structures.bed(f, x, y, d - 2, d - 3, level % 2 == 0 ? Material.CYAN_BED : Material.ORANGE_BED);
                Structures.chest(f, x + 1, y, d - 2, BlockFace.NORTH, modern ? PlaceType.BEDROOM : PlaceType.HOUSE);
                bathroom(f, x + 2, y, d - 3);
                if (modern) {
                    f.fill(x + 3, y, 1, x + 3, y + 1, 1, B.of(Material.IRON_BLOCK));
                    f.set(x + 2, y, 1, B.of(Material.CAULDRON));
                    f.set(x + 2, y + 1, 1, B.facing(Material.TRIPWIRE_HOOK, BlockFace.SOUTH));
                    f.set(x + 1, y, 6, B.slab(Material.DARK_OAK_SLAB, false));
                    f.set(x + 3, y + 1, 6, B.of(Material.BLACK_CONCRETE));
                    f.fill(x + 2, y, 10, x + 3, y + 2, 10, B.of(Material.WHITE_TERRACOTTA));
                    opening(f, x + 2, y, 10);
                    Structures.barrel(f, x + 3, y, 11, PlaceType.BATHROOM);
                    f.set(x + 2, y + 1, d - 3, B.AIR);
                }
            }
            f.fill(mid - 1, fy, 1, mid + 1, fy, d - 2, B.of(Material.POLISHED_DIORITE));
            if (!modern && level < floors - 1) stairs(f, mid, fy, d - 6);
            f.set(mid, y + 2, 3, B.of(Material.SEA_LANTERN));
        }
        if (modern) {
            // Cut the shaft only after every floor is finished. A third, unobstructed lane
            // at mid-1 lets occupants turn around on each landing without crossing a bed.
            apartmentCellar(f, y0);
            for (int level = 0; level < floors; level++)
                for (int u = mid; u <= mid + 1; u++) stairs(f, u, y0 + level * 4, d - 6);
            if (RoofRoutes.camp(seed)) RoofRoutes.camp(f, y0 + floors * 4);
        } else {
            Structures.ladder(f, mid, y0 + 1, y0 + floors * 4, d - 2, BlockFace.NORTH);
            for (int level = 1; level < floors; level++) {
                f.fill(mid, y0 + level * 4, d - 6, mid, y0 + level * 4, d - 4, B.AIR);
                f.set(mid, y0 + level * 4, d - 3, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.SOUTH, false));
            }
        }
        f.fill(mid - 1, y0 + 1, 0, mid + 1, y0 + 2, 0, B.AIR);
    }
    /** Unfurnished basement and stairwell shared with the one-time upgrade of existing towers. */
    static void apartmentCellar(Frame f, int y0) {
        cellar(f, y0 - 4);
        for (int u = f.width() / 2; u <= f.width() / 2 + 1; u++) stairs(f, u, y0 - 4, f.depth() - 6);
    }

    private static void cellar(Frame f, int y) {
        int w = f.width(), d = f.depth();
        f.fill(0, y, 0, w - 1, y, d - 1, B.of(Material.STONE_BRICKS));
        Structures.walls(f, w, d, y + 1, y + 3, B.of(Material.CRACKED_STONE_BRICKS));
        f.fill(1, y + 1, 1, w - 2, y + 3, d - 2, B.AIR);
        f.fill(1, y + 1, 1, 5, y + 1, 1, B.of(Material.SPRUCE_PLANKS));
        f.fill(1, y + 3, 1, 5, y + 3, 1, B.slab(Material.SPRUCE_SLAB, true));
        f.set(2, y + 1, 1, B.of(Material.CRAFTING_TABLE));
        Structures.chest(f, 1, y + 1, 1, BlockFace.SOUTH, PlaceType.CELLAR);
        f.fill(w - 3, y + 1, 1, w - 2, y + 2, 1, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
        f.set(w - 2, y + 3, 1, B.of(Material.WAXED_COPPER_GRATE));
        f.set(w - 3, y + 1, 2, B.facing(Material.FURNACE, BlockFace.SOUTH));
        for (int u : new int[]{3, w - 4}) f.fill(u, y + 1, 5, u, y + 3, 5, B.of(Material.POLISHED_BASALT));
        f.set(w - 2, y + 3, d - 2, B.COBWEB);
    }

    private static void kitchenSide(Frame f,int y,PlaceType place) {
        Structures.barrel(f,1,y,1,place);
        f.set(1,y,2,B.facing(Material.FURNACE,BlockFace.EAST));
        f.set(1,y,3,B.of(Material.CRAFTING_TABLE));
        f.set(1,y+2,1,B.slab(Material.OAK_SLAB,false));
        f.set(1,y+2,3,B.slab(Material.OAK_SLAB,false));
    }
    private static void kitchen(Frame f, int y, int x, int v, PlaceType place) {
        Structures.barrel(f, x, y, v, place);
        f.set(x + 1, y, v, B.facing(Material.FURNACE, BlockFace.SOUTH));
        f.set(x + 2, y, v, B.of(Material.CRAFTING_TABLE));
        f.set(x, y + 2, v, B.slab(Material.OAK_SLAB, false));
        f.set(x + 1, y + 2, v, B.of(Material.IRON_TRAPDOOR));
        f.set(x + 2, y + 2, v, B.slab(Material.OAK_SLAB, false));
    }
    private static void bathroom(Frame f, int x, int y, int v) {
        f.set(x, y, v, B.of(Material.CAULDRON));
        f.set(x + 1, y, v, B.stairs(Material.QUARTZ_STAIRS, BlockFace.SOUTH, false));
        f.set(x, y + 1, v, B.of(Material.TRIPWIRE_HOOK));
    }
    private static void sofa(Frame f, int x, int y, int v) {
        f.set(x, y, v, B.stairs(Material.SPRUCE_STAIRS, BlockFace.EAST, false));
        f.set(x + 1, y, v, B.stairs(Material.SPRUCE_STAIRS, BlockFace.EAST, false));

    }
    private static void opening(Frame f, int x, int y, int v) { opening(f,x,y,v,BlockFace.NORTH); }
    private static void opening(Frame f, int x, int y, int v, BlockFace facing) {
        f.fill(x, y, v, x, y + 1, v, B.AIR);
        f.set(x, y, v, B.door(Material.OAK_DOOR, facing, false, false));
        f.set(x, y + 1, v, B.door(Material.OAK_DOOR, facing, true, false));
    }
    private static void stairs(Frame f, int x, int fy, int v) {
        f.fill(x, fy + 1, v, x, fy + 6, v + 3, B.AIR);
        for (int step = 0; step < 4; step++) f.set(x, fy + 1 + step, v + step, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.SOUTH, false));
    }
    static void ruin(Frame f, Random r, int y) { LegacyHomes.ruin(f, r, y); }
    static void yard(Frame f, Random r, int y) { LegacyHomes.yard(f, r, y); }
}
