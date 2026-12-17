package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/** Small-frontage businesses. Keep the centre aisle open from the pavement to the rear counter. */
final class Storefronts {
    private Storefronts() {}

    static void render(Frame f, int y0, PlaceType type, long seed) {
        Material trim = switch (type) {
            case CAFE -> Material.GREEN_CONCRETE;
            case BAR -> Material.PURPLE_CONCRETE;
            case RESTAURANT -> Material.RED_CONCRETE;
            case SALON -> Material.LIGHT_BLUE_CONCRETE;
            case CLOTHING -> Material.PINK_TERRACOTTA;
            case REPAIR_SHOP -> Material.ORANGE_CONCRETE;
            case ARMORY -> Material.GRAY_CONCRETE;
            default -> throw new IllegalArgumentException(type.name());
        };
        int w = f.width(), d = f.depth(), mid = w / 2, y = y0 + 1;
        boolean industrial = type == PlaceType.ARMORY || type == PlaceType.REPAIR_SHOP;
        var wall = B.of(industrial ? Material.STONE_BRICKS : (seed & 2) == 0 ? Material.BRICKS : Material.WHITE_TERRACOTTA);
        f.fill(0, y, 0, w - 1, y + 5, d - 1, B.AIR);
        f.fill(0, y0, 0, w - 1, y0, d - 1, B.of(industrial ? Material.POLISHED_ANDESITE :
                type == PlaceType.SALON ? Material.POLISHED_DIORITE : Material.SPRUCE_PLANKS));
        Structures.walls(f, w, d, y, y + 3, wall);
        Structures.corners(f, w, d, y, y + 3, B.of(Material.POLISHED_DEEPSLATE));
        Structures.flatRoof(f, w, d, y + 4, B.of(Material.SMOOTH_STONE), B.slab(Material.STONE_BRICK_SLAB, false));
        // Two glazed bays with full jambs. The awning stays above both the approach and the sign.
        for (int u = 1; u < w - 1; u++) {
            f.set(u, y + 3, 0, B.of(trim));
            f.set(u, y + 3, -1, B.of(!industrial && u % 2 == 0 ? Material.WHITE_CONCRETE : trim));
            if (Math.abs(u - mid) <= 1) continue;
            f.set(u, y, 0, B.of(trim));
            f.set(u, y + 1, 0, B.pane(Material.GLASS_PANE, true));
            f.set(u, y + 2, 0, B.pane(industrial ? Material.IRON_BARS : Material.GLASS_PANE, true));
        }
        f.set(mid, y, 0, B.door(Material.DARK_OAK_DOOR, BlockFace.NORTH, false, false));
        f.set(mid, y + 1, 0, B.door(Material.DARK_OAK_DOOR, BlockFace.NORTH, true, false));
        f.set(mid, y + 2, 0, B.of(trim));
        f.set(mid, y, 1, B.of(Material.BLACK_CARPET));
        for (int u : new int[]{3, w - 4}) {
            f.set(u, y + 3, 4, B.lantern(true));
            f.set(u, y + 3, d - 4, B.of((seed & 4) == 0 ? Material.COBWEB : Material.SHROOMLIGHT));
        }
        // Each counter is usable from either side. The two rear corners belonged to V4 stock.
        f.fill(1, y, 3, mid - 2, y, 3, B.of(industrial ? Material.POLISHED_BLACKSTONE : Material.STRIPPED_DARK_OAK_WOOD));
        f.set(mid - 2, y + 1, 3, B.facing(Material.POLISHED_BLACKSTONE_STAIRS, BlockFace.NORTH));
        switch (type) {
            case CAFE, BAR, RESTAURANT -> dining(f, y, type);
            case SALON -> salon(f, y);
            case CLOTHING -> boutique(f, y, seed);
            case REPAIR_SHOP -> workshop(f, y);
            case ARMORY -> secured(f, y);
            default -> throw new IllegalArgumentException(type.name());
        }
        stock(f, y, type);
    }

    /** Keep the V6 counter, shelf and rear chest positions clear of the historical V4 corners. */
    static void stock(Frame f, int y, PlaceType type) {
        int w = f.width(), d = f.depth();
        if (type != PlaceType.ARMORY) {
            f.container(1, y, 3, B.facing(Material.BARREL, BlockFace.SOUTH), type);
            f.container(w - 2, y, 5, B.facing(Material.BARREL, BlockFace.WEST), type);
        }
        Structures.chest(f, w - 3, y, d - 2, BlockFace.NORTH, type);
    }

    private static void dining(Frame f, int y, PlaceType type) {
        int w = f.width(), d = f.depth();
        boolean bar = type == PlaceType.BAR;
        f.fill(1, y, 1, 4, y, 1, B.of(Material.DARK_OAK_PLANKS));
        f.set(2, y + 1, 1, B.of(bar ? Material.BREWING_STAND : Material.CAULDRON));
        f.set(3, y + 1, 1, B.of(Material.FLOWER_POT));
        f.set(2, y + 1, 3, B.of(Material.FLOWER_POT));
        if (bar) {
            f.set(1, y, d - 2, B.of(Material.JUKEBOX));
            f.set(2, y, d - 2, B.of(Material.NOTE_BLOCK));
            for (int u = 2; u <= 4; u += 2) f.set(u, y, 4, B.slab(Material.CRIMSON_SLAB, false));
        } else if (type == PlaceType.RESTAURANT) {
            // Serving hatch with walk-around ends, ovens and a tiled kitchen.
            f.fill(1, y - 1, d - 5, 5, y - 1, d - 2, B.of(Material.POLISHED_DIORITE));
            f.fill(1, y, d - 5, 4, y, d - 5, B.of(Material.SMOOTH_QUARTZ));
            f.set(2, y, d - 2, B.facing(Material.SMOKER, BlockFace.NORTH));
            f.set(3, y, d - 2, B.of(Material.CAULDRON));
            f.set(2, y + 3, d - 2, B.slab(Material.SMOOTH_STONE_SLAB, true));
        } else {
            f.fill(1, y, d - 2, 4, y + 1, d - 2, B.of(Material.BOOKSHELF));
            f.set(2, y, d - 4, B.stairs(Material.SPRUCE_STAIRS, BlockFace.SOUTH, false));
            f.set(4, y, d - 4, B.of(Material.POTTED_FERN));
        }
        // Opposing banquettes, a pedestal table and clear access from the main aisle.
        for (int z = 3; z <= d - 5; z += 5) {
            int u = w - 4;
            f.set(u, y, z - 1, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.NORTH, false));
            f.set(u, y, z + 1, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.SOUTH, false));
            f.set(u, y, z, B.of(Material.OAK_FENCE));
            f.set(u, y + 1, z, B.of(bar ? Material.PURPLE_CARPET : Material.RED_CARPET));
        }
    }

    private static void salon(Frame f, int y) {
        int w = f.width(), d = f.depth(), u = w / 2 - 1;
        f.set(u, y, 0, B.of(Material.BLUE_CONCRETE));
        f.set(u, y + 1, 0, B.of(Material.WHITE_CONCRETE));
        f.set(u, y + 2, 0, B.of(Material.RED_CONCRETE));
        for (int v : new int[]{3, d - 5}) {
            f.set(w - 2, y, v, B.of(Material.SMOOTH_QUARTZ));
            f.fill(w - 2, y + 1, v, w - 2, y + 2, v, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
            f.set(w - 4, y, v, B.stairs(Material.QUARTZ_STAIRS, BlockFace.WEST, false));
            f.set(w - 4, y - 1, v, B.of(Material.BLACK_CONCRETE));
        }
        for (int v : new int[]{d - 5, d - 3}) {
            f.set(1, y, v, B.of(Material.CAULDRON));
            f.set(2, y, v, B.stairs(Material.SPRUCE_STAIRS, BlockFace.EAST, false));
        }
        f.set(2, y + 1, 3, B.of(Material.POTTED_AZURE_BLUET));
    }

    private static void boutique(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth();
        f.set(1, y, 1, B.facing(Material.LOOM, BlockFace.SOUTH));
        for (int u : new int[]{2, w - 3}) {
            int start = u == 2 ? 5 : 2;
            f.fill(u, y + 2, start, u, y + 2, start + 2, B.slab(Material.SPRUCE_SLAB, false));
            for (int v = start; v < start + 3; v++) {
                f.set(u, y, v, B.of(Material.SPRUCE_PLANKS));
                f.set(u, y + 1, v, B.of(v % 2 == 0 ? Material.WHITE_WOOL :
                        (seed & 8) == 0 ? Material.CYAN_WOOL : Material.MAGENTA_WOOL));
            }
        }
        // Two changing booths, curtain pulled to one side.
        for (int u : new int[]{1, 3, 5}) {
            f.fill(u, y, d - 3, u, y + 2, d - 2, B.of(Material.PURPLE_TERRACOTTA));
            f.fill(u, y + 2, d - 4, Math.min(u + 1, 5), y + 2, d - 4, B.of(Material.PINK_WOOL));
        }
    }

    private static void workshop(Frame f, int y) {
        int w = f.width(), d = f.depth();
        f.set(1, y, 1, B.of(Material.CRAFTING_TABLE));
        f.set(2, y, 1, B.of(Material.SMITHING_TABLE));
        f.set(w - 2, y, 3, B.of(Material.GRINDSTONE));
        f.set(2, y, d - 2, B.of(Material.ANVIL));
        f.set(3, y, d - 2, B.facing(Material.BLAST_FURNACE, BlockFace.NORTH));
        for (int v = 6; v <= d - 4; v++) {
            f.set(2, y - 1, v, B.of(v % 2 == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE));
            f.set(3, y, v, B.slab(Material.SMOOTH_STONE_SLAB, false));
            f.set(4, y - 1, v, B.of(v % 2 == 0 ? Material.BLACK_CONCRETE : Material.YELLOW_CONCRETE));
        }
        f.fill(1, y, 6, 1, y + 2, 6, B.of(Material.ORANGE_CONCRETE));
        f.fill(2, y + 2, 6, 3, y + 2, 6, B.of(Material.IRON_BLOCK));
    }

    private static void secured(Frame f, int y) {
        int w = f.width(), d = f.depth();
        for (int u = 1; u <= w - 2; u++) {
            if (Math.abs(u - w / 2) > 1)
                f.fill(u, y, d - 5, u, y + 3, d - 5, B.pane(Material.IRON_BARS, true));
        }
        f.fill(w - 2, y, 2, w - 2, y, 5, B.of(Material.POLISHED_DEEPSLATE));
        f.fill(w - 2, y + 1, 2, w - 2, y + 1, 5, B.of(Material.TINTED_GLASS));
        f.fill(1, y, d - 2, 3, y + 1, d - 2, B.of(Material.CHISELED_STONE_BRICKS));
        f.set(1, y + 2, d - 2, B.of(Material.REDSTONE_LAMP));
    }
}
