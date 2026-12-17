package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Narrow lots, including the 12×12 corners. Keep a three-block aisle between the two display areas. */
final class DistrictShops {
    private DistrictShops() {}

    static void render(Frame f, Placement p, PlaceType type) {
        int y = p.floorY();
        switch (type) {
            case HUNTING -> hunting(f, y, p.seed());
            case LIBRARY -> library(f, y, p.seed());
            case GREENHOUSE -> greenhouse(f, y, p.seed());
            case FACTORY -> factory(f, y, p.seed());
            default -> throw new IllegalArgumentException(type.name());
        }
        Storefronts.stock(f, y + 1, type);
    }

    /** Two shop windows flank the entry. The lintel carries the sign and the panes accept barricades. */
    private static void shell(Frame f, int y, Material floor, Material wall, Material trim, Material entry) {
        int w = f.width(), d = f.depth(), m = w / 2;
        f.fill(0, y, 0, w - 1, y, d - 1, B.of(floor));
        f.fill(1, y + 1, 1, w - 2, y + 4, d - 2, B.AIR);
        Structures.walls(f, w, d, y + 1, y + 4, B.of(wall));
        Structures.corners(f, w, d, y + 1, y + 4, B.of(trim));
        for (int u : new int[]{0, w - 1}) for (int v = 2; v < d - 2; v += 4)
            f.fill(u, y + 2, v, u, y + 3, v + 1, B.pane(Material.GLASS_PANE, false));
        f.fill(1, y + 2, 0, w - 2, y + 3, 0, B.pane(Material.GLASS_PANE, true));
        f.fill(m - 1, y + 1, 0, m + 1, y + 3, 0, B.of(trim));
        f.set(m, y + 1, 0, B.door(entry, BlockFace.NORTH, false, false));
        f.set(m, y + 2, 0, B.door(entry, BlockFace.NORTH, true, false));
        f.fill(2, y + 1, 3, m - 2, y + 1, 3, B.of(trim));
    }

    /** Low barrel vault with transverse ribs, glazed in the nursery and tiled above the outfitter. */
    private static void vault(Frame f, int y, Material cover, Material rib, Material gable) {
        int w = f.width(), d = f.depth();
        var roof = B.of(cover);
        var frame = B.of(rib);
        var end = B.of(gable);
        for (int u = 0; u < w; u++) {
            int h = Math.min(3, Math.min(u, w - 1 - u));
            for (int v : new int[]{0, d - 1}) f.fill(u, y + 5, v, u, y + 5 + h, v, end);
            f.fill(u, y + 5 + h, 0, u, y + 5 + h, d - 1, roof);
            for (int v : new int[]{0, d / 2, d - 1}) f.set(u, y + 5 + h, v, frame);
        }
        f.fill(1, y + 5, d / 2, w - 2, y + 5, d / 2, frame);
    }

    private static void hunting(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        shell(f, y, Material.SPRUCE_PLANKS, Material.STONE_BRICKS, Material.STRIPPED_DARK_OAK_WOOD, Material.SPRUCE_DOOR);
        vault(f, y, Material.DEEPSLATE_TILES, Material.DARK_OAK_WOOD, Material.SPRUCE_PLANKS);
        f.fill(0, y + 4, 0, w - 1, y + 4, 0, B.log(Material.SPRUCE_LOG, Axis.X));
        f.fill(m - 2, y + 4, -1, m + 2, y + 4, -1, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.SOUTH, false));
        f.set(m, y + 6, 0, B.of(Material.TARGET));
        f.set(m, y + 4, d / 2, B.lantern(true));
        f.set(2, y + 2, 3, B.of(Material.POTTED_SPRUCE_SAPLING));
        f.set(4, y + 1, 3, B.of(Material.FLETCHING_TABLE));
        f.set(w - 2, y + 1, 2, B.of(Material.CARTOGRAPHY_TABLE));
        f.set(w - 2, y + 1, 3, B.of(Material.SMITHING_TABLE));

        // A canvas tent and a bedroll on display. It must not create another respawn point.
        boolean amber = (seed & 2) == 0;
        Material canvas = amber ? Material.ORANGE_WOOL_STAIRS : Material.GREEN_WOOL_STAIRS;
        f.fill(1, y + 1, 6, 1, y + 1, 8, B.stairs(canvas, BlockFace.EAST, false));
        f.fill(3, y + 1, 6, 3, y + 1, 8, B.stairs(canvas, BlockFace.WEST, false));
        f.fill(2, y + 2, 6, 2, y + 2, 8, B.slab(amber ? Material.ORANGE_WOOL_SLAB : Material.GREEN_WOOL_SLAB, false));
        f.fill(2, y + 1, 6, 2, y + 1, 7, B.of(Material.CYAN_CARPET));
        f.set(2, y + 1, 8, B.slab(Material.WHITE_WOOL_SLAB, false));
        f.set(4, y + 1, 7, B.unlit(Material.CAMPFIRE));
        f.fill(1, y + 1, d - 2, 3, y + 2, d - 2, B.of(Material.HAY_BLOCK));
        f.set(2, y + 2, d - 2, B.of(Material.TARGET));
        f.fill(w - 2, y + 1, 7, w - 2, y + 2, d - 3, B.log(Material.SPRUCE_LOG, Axis.X));
        f.set(w - 2, y + 3, (seed & 4) == 0 ? 7 : d - 3, B.COBWEB);
    }

    private static void library(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        shell(f, y, Material.DARK_OAK_PLANKS, Material.BRICKS, Material.SMOOTH_SANDSTONE, Material.DARK_OAK_DOOR);
        Structures.flatRoof(f, w, d, y + 5, B.of(Material.WAXED_WEATHERED_CUT_COPPER), B.of(Material.BRICK_SLAB));
        f.fill(0, y + 4, -1, w - 1, y + 4, -1, B.stairs(Material.SANDSTONE_STAIRS, BlockFace.SOUTH, true));
        f.fill(m - 2, y + 5, 0, m + 2, y + 7, 0, B.of(Material.BRICKS));
        // Open book over the porch, skylights above the readers.
        for (int side : new int[]{-1, 1}) {
            f.set(m + 2 * side, y + 7, 0, B.of(Material.CALCITE));
            f.fill(m + side, y + 6, 0, m + 2 * side, y + 6, 0, B.of(Material.CALCITE));
            int u = m + 3 * side;
            f.fill(u, y + 5, 3, u, y + 5, d - 4, B.of(Material.GLASS));
        }
        f.set(m, y + 6, 0, B.of(Material.WAXED_CUT_COPPER));
        f.set(3, y + 2, 3, B.lit(Material.WHITE_CANDLE));
        f.set(4, y + 1, 3, B.facing(Material.LECTERN, BlockFace.NORTH));
        f.fill(m, y, 1, m, y, d - 2, B.of((seed & 2) == 0 ? Material.RED_WOOL : Material.BLUE_WOOL));
        f.fill(w - 2, y + 1, 1, w - 2, y + 3, 3, B.of(Material.BOOKSHELF));
        for (int v = 5; v <= d - 4; v += 3) {
            f.fill(1, y + 1, v, 4, y + 3, v, B.of(Material.BOOKSHELF));
            f.fill(4, y + 1, v, 4, y + 3, v, B.of(Material.STRIPPED_DARK_OAK_WOOD));
            f.set(2, y + 3, v, (seed & 4) == 0 ? B.COBWEB : B.AIR);
        }
        // Keep the cross aisle in front of the rear chest clear even in a short corner library.
        for (int v = 7; v <= d - 5; v += 4) {
            f.fill(w - 4, y + 1, v, w - 2, y + 1, v, B.slab(Material.SPRUCE_SLAB, true));
            f.set(w - 3, y + 1, v - 1, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.NORTH, false));
            f.set(w - 3, y + 1, v + 1, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.SOUTH, false));
            f.set(w - 2, y + 2, v, B.lantern(false));
            f.set(w - 4, y + 2, v, B.of(Material.WHITE_CARPET));
        }
        f.fill(1, y + 1, d - 2, 4, y + 3, d - 2, B.of(Material.BOOKSHELF));
        f.set(4, y + 1, d - 2, B.of(Material.CARTOGRAPHY_TABLE));
    }

    private static void greenhouse(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        var rib = Material.WAXED_OXIDIZED_CUT_COPPER;
        shell(f, y, Material.MUD_BRICKS, Material.MOSSY_STONE_BRICKS, rib, Material.WAXED_OXIDIZED_COPPER_DOOR);
        vault(f, y, Material.GLASS, rib, Material.LIGHT_BLUE_STAINED_GLASS);
        for (int u : new int[]{0, w - 1}) {
            f.fill(u, y + 2, 1, u, y + 4, d - 2, B.of(Material.GLASS));
            f.fill(u, y + 1, d / 2, u, y + 4, d / 2, B.of(rib));
        }
        f.fill(1, y + 2, d - 1, w - 2, y + 4, d - 1, B.of(Material.GLASS));
        f.fill(1, y + 4, 0, w - 2, y + 4, 0, B.of(rib));
        f.fill(m - 2, y + 4, -1, m + 2, y + 4, -1, B.slab(Material.WAXED_OXIDIZED_CUT_COPPER_SLAB, false));
        f.set(2, y + 2, 3, B.of(Material.POTTED_FERN));
        f.set(3, y + 2, 3, B.of(Material.FLOWER_POT));
        f.set(w - 2, y + 1, 2, B.of(Material.COMPOSTER));
        f.set(w - 2, y + 1, 3, B.of(Material.CAULDRON));

        // A broken pane above the potting bench. The blossom hangs from a solid copper crossbeam.
        int gap = (seed & 2) == 0 ? 2 : w - 3;
        f.set(gap, y + 7, 3, B.AIR);
        f.fill(gap, y + 6, 2, gap, y + 7, 2, B.leaves(Material.AZALEA_LEAVES));
        f.set(gap, y + 4, d / 2, B.of(Material.SPORE_BLOSSOM));
        for (int u : new int[]{3, w - 4}) {
            var crop = B.crop(u == 3 ? Material.BEETROOTS : (seed & 4) == 0 ? Material.CARROTS : Material.POTATOES);
            f.fill(u, y + 1, 6, u, y + 1, d - 4, B.farmland());
            f.fill(u, y + 2, 6, u, y + 2, d - 4, crop);
            f.set(u, y + 1, d - 4, B.of(Material.MOSS_BLOCK));
            f.set(u, y + 2, d - 4, B.of(Material.FLOWERING_AZALEA));
            f.set(u, y + 4, d / 2, B.of(Material.WAXED_COPPER_BULB));
        }
        f.fill(1, y + 1, 6, 1, y + 1, d - 2, B.of(Material.MOSS_BLOCK));
        f.fill(1, y + 2, 6, 1, y + 2, d - 2, B.leaves(Material.FLOWERING_AZALEA_LEAVES));
        f.set(2, y + 1, d - 2, B.of(Material.PUMPKIN));
    }

    private static void factory(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        shell(f, y, Material.POLISHED_ANDESITE, Material.BRICKS,
                Material.POLISHED_DEEPSLATE, Material.WAXED_EXPOSED_COPPER_DOOR);
        // Three sawtooth skylights and the striped furnace stack are visible above the row.
        for (int u = 0; u < w; u++) {
            int h = u % 4;
            for (int v : new int[]{0, d - 1}) f.fill(u, y + 5, v, u, y + 5 + h, v, B.of(Material.BRICKS));
            if (h == 3) f.fill(u, y + 5, 1, u, y + 7, d - 2, B.of(Material.LIGHT_GRAY_STAINED_GLASS));
            f.fill(u, y + 5 + h, 0, u, y + 5 + h, d - 1, B.of(Material.POLISHED_DEEPSLATE));
        }
        for (int h = 2; h <= 12; h++)
            f.set(2, y + h, d - 2, B.of(h == 8 || h == 11 ? Material.CALCITE : Material.BRICKS));
        f.set(2, y + 13, d - 2, B.of(Material.POLISHED_BLACKSTONE_WALL));
        f.set(2, y + 1, d - 2, B.facing(Material.BLAST_FURNACE, BlockFace.NORTH));
        f.set(2, y + 1, 3, B.of(Material.SMITHING_TABLE));
        f.set(3, y + 2, 3, B.facing(Material.GRINDSTONE, BlockFace.NORTH));
        f.fill(w - 2, y + 1, 1, w - 2, y + 1, 3, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
        f.set(w - 2, y + 2, 2, B.of(Material.WAXED_COPPER_GRATE));
        for (int u = 1; u < w - 1; u++)
            f.set(u, y + 4, -1, B.of((u & 1) == 0 ? Material.BLACK_CONCRETE : Material.YELLOW_CONCRETE));

        // The halted conveyor and suspended load stay to either side of the safe central route.
        for (int v = 6; v <= d - 4; v++) {
            f.set(3, y + 1, v, B.log(Material.POLISHED_BASALT, Axis.X));
            f.set(3, y + 2, v, B.of((v & 1) == 0 ? Material.BLACK_CARPET : Material.GRAY_CARPET));
            f.set(4, y, v, B.of((v & 1) == 0 ? Material.BLACK_CONCRETE : Material.YELLOW_CONCRETE));
        }
        f.set(3, y + 2, 7, B.of(Material.WAXED_CUT_COPPER));
        f.fill(1, y + 5, 7, w - 2, y + 5, 7, B.of(Material.YELLOW_TERRACOTTA));
        f.set(m, y + 4, 7, B.of(Material.REDSTONE_LAMP));
        int hook = (seed & 2) == 0 ? w - 3 : w - 4;
        f.fill(hook, y + 3, 7, hook, y + 4, 7, B.of(Material.IRON_CHAIN));
        f.set(hook, y + 2, 7, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
        f.fill(w - 4, y, 7, w - 2, y, 7, B.of(Material.WAXED_COPPER_GRATE));
        f.set(w - 2, y + 3, 2, (seed & 4) == 0 ? B.COBWEB : B.of(Material.WAXED_COPPER_BULB));
    }
}
