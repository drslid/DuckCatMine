package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/** Civic infill for both the 12×12 corner plots and the deeper rows of shops. */
final class PublicBuildings {
    private PublicBuildings() {}

    static void render(Frame f, int y0, PlaceType type, long seed) {
        switch (type) {
            case SCHOOL -> school(f, y0, seed);
            case TOWN_HALL -> townHall(f, y0, seed);
            case BANK -> bank(f, y0, seed);
            case CHURCH -> church(f, y0, seed);
            default -> throw new IllegalArgumentException("Bâtiment public inconnu " + type);
        }
        for (var slot : stock(type, f.width(), f.depth()))
            f.container(slot.u, y0 + 1, slot.v, B.facing(slot.material, slot.face), type);
    }

    // Keep loot off the original shop shelves, rear chest and stock barrels, even on the short plots.
    record Stock(int u, int v, Material material, BlockFace face) {}

    private static Stock chest(int u, int v) { return new Stock(u, v, Material.CHEST, BlockFace.NORTH); }
    private static Stock barrel(int u, int v, BlockFace face) { return new Stock(u, v, Material.BARREL, face); }

    static List<Stock> stock(PlaceType type, int w, int d) {
        return switch (type) {
            case SCHOOL -> List.of(barrel(1, 2, BlockFace.EAST), barrel(w / 2 - 1, d - 3, BlockFace.NORTH),
                    chest(w - 3, d - 2));
            case TOWN_HALL -> List.of(barrel(1, 1, BlockFace.EAST), barrel(w - 2, 4, BlockFace.NORTH),
                    chest(2, d - 2));
            case BANK -> List.of(barrel(2, 4, BlockFace.NORTH), barrel(w - 3, 4, BlockFace.NORTH),
                    chest(2, d - 2), chest(w - 3, d - 2));
            case CHURCH -> List.of(barrel(2, 1, BlockFace.SOUTH), barrel(w - 2, 3, BlockFace.WEST),
                    chest(w - 3, d - 2));
            default -> throw new IllegalArgumentException("Réserves inconnues " + type);
        };
    }

    private static void door(Frame f, int u, int y, int v, Material material) {
        f.set(u, y + 1, v, B.door(material, BlockFace.NORTH, false, false));
        f.set(u, y + 2, v, B.door(material, BlockFace.NORTH, true, false));
    }

    /** Keep a full lintel for the street sign and two plain glass bays for barricading. */
    private static void shell(Frame f, int y, Material floor, Material wall, Material trim, Material entry) {
        int w = f.width(), d = f.depth(), m = w / 2;
        f.fill(0, y, 0, w - 1, y, d - 1, B.of(floor));
        f.fill(1, y + 1, 1, w - 2, y + 4, d - 2, B.AIR);
        Structures.walls(f, w, d, y + 1, y + 4, B.of(wall));
        Structures.corners(f, w, d, y + 1, y + 4, B.of(trim));
        for (int u : new int[]{2, w - 4}) {
            f.fill(u, y + 2, 0, u + 1, y + 3, 0, B.pane(Material.GLASS_PANE, true));
            f.fill(u, y + 4, -1, u + 1, y + 4, -1, B.slab(Material.STONE_BRICK_SLAB, true));
        }
        for (int u : new int[]{0, w - 1}) for (int v = 2; v < d - 2; v += 4)
            f.fill(u, y + 2, v, u, y + 3, v + 1, B.pane(Material.GLASS_PANE, false));
        f.fill(m - 1, y + 1, 0, m + 1, y + 3, 0, B.of(trim));
        door(f, m, y, 0, entry);
    }

    private static void school(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        shell(f, y, Material.OAK_PLANKS, Material.BRICKS, Material.SMOOTH_SANDSTONE, Material.OAK_DOOR);
        Structures.flatRoof(f, w, d, y + 5, B.of(Material.SMOOTH_STONE), B.of(Material.BRICK_SLAB));
        for (int u : new int[]{3, w - 4}) {
            f.fill(u, y + 5, 3, u, y + 5, d - 4, B.of(Material.GLASS));
            f.fill(u, y + 4, 0, u + 1, y + 4, 0, B.of(Material.YELLOW_TERRACOTTA));
        }
        // A stopped clock on the stepped brick gable above the entrance.
        f.fill(m - 3, y + 6, 0, m + 3, y + 6, 1, B.of(Material.BRICKS));
        f.fill(m - 2, y + 7, 0, m + 2, y + 8, 1, B.of(Material.BRICKS));
        f.fill(m - 1, y + 9, 0, m + 1, y + 9, 1, B.of(Material.BRICKS));
        f.fill(m - 1, y + 6, 0, m + 1, y + 8, 0, B.of(Material.BONE_BLOCK));
        f.fill(m, y + 7, 0, m, y + 8, 0, B.of(Material.BLACK_CONCRETE));
        f.set(m + ((seed & 1) == 0 ? 1 : -1), y + 7, 0, B.of(Material.BLACK_CONCRETE));
        f.fill(m - 2, y + 4, -1, m + 2, y + 4, -1, B.slab(Material.BRICK_SLAB, true));

        // Lockers, paired desks facing the chalkboard and a teacher's station.
        f.fill(1, y + 1, 1, 1, y + 2, 3, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
        f.fill(w - 2, y + 1, 1, w - 2, y + 3, 3, B.of(Material.BOOKSHELF));
        for (int v = 4; v <= d - 5; v += 3) for (int u : new int[]{2, w - 4}) {
            f.fill(u, y + 1, v, u + 1, y + 1, v, B.slab(Material.SPRUCE_SLAB, true));
            f.fill(u, y + 1, v - 1, u + 1, y + 1, v - 1, B.stairs(Material.OAK_STAIRS, BlockFace.NORTH, false));
        }
        f.set(2, y + 2, 4, B.of(Material.POTTED_DEAD_BUSH));
        f.set(w - 3, y + 2, 7, B.of((seed & 2) == 0 ? Material.WHITE_CARPET : Material.FLOWER_POT));
        f.fill(m - 2, y + 2, d - 1, m + 2, y + 3, d - 1, B.of(Material.GREEN_CONCRETE));
        f.fill(m - 2, y + 1, d - 2, m + 2, y + 1, d - 2, B.slab(Material.BIRCH_SLAB, true));
        f.set(m, y + 1, d - 3, B.facing(Material.LECTERN, BlockFace.NORTH));
        f.set(1, y + 1, d - 2, B.of(Material.CARTOGRAPHY_TABLE));
        f.set(1, y + 4, d - 2, B.COBWEB);
    }

    private static void townHall(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2, partition = d - 6;
        shell(f, y, Material.POLISHED_DIORITE, Material.CALCITE, Material.QUARTZ_PILLAR, Material.DARK_OAK_DOOR);
        for (int u : new int[]{1, m - 1, m + 1, w - 2}) {
            f.fill(u, y + 1, 0, u, y + 4, 0, B.of(Material.QUARTZ_PILLAR));
            f.set(u, y + 4, -1, B.stairs(Material.QUARTZ_STAIRS, BlockFace.SOUTH, true));
        }
        Structures.flatRoof(f, w, d, y + 5, B.of(Material.SMOOTH_QUARTZ), null);
        f.fill(0, y + 5, -1, w - 1, y + 5, -1, B.slab(Material.QUARTZ_SLAB, false));
        f.fill(1, y + 6, 1, w - 2, y + 6, d - 2, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
        for (int r = 3; r >= 0; r--)
            f.fill(m - r, y + 9 - r, 0, m + r, y + 9 - r, 1, B.of(Material.QUARTZ_BRICKS));
        f.set(m, y + 7, 0, B.of(Material.CHISELED_QUARTZ_BLOCK));
        f.fill(m, y + 10, 0, m, y + 13, 0, B.of(Material.IRON_BARS));
        for (int i = 1; i <= 3; i++)
            f.fill(m + i, y + 12, 0, m + i, y + 13, 0, B.of(i == 1 ? Material.BLUE_WOOL
                    : i == 2 ? Material.WHITE_WOOL : Material.RED_WOOL));

        // Civil registry and waiting room, then a glazed screen into the council chamber.
        for (int v = 1; v < partition; v++) for (int u : new int[]{m - 1, m + 1})
            f.set(u, y, v, B.of((v & 1) == 0 ? Material.POLISHED_ANDESITE : Material.POLISHED_BLACKSTONE));
        f.set(m, y + 4, 3, B.lantern(true));
        f.fill(1, y + 1, 3, 1, y + 1, partition - 2, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.WEST, false));
        f.fill(w - 4, y + 1, 4, w - 2, y + 1, 4, B.of(Material.STRIPPED_DARK_OAK_WOOD));
        f.set(w - 4, y + 2, 4, B.of((seed & 1) == 0 ? Material.FLOWER_POT : Material.POTTED_FERN));
        f.fill(w - 2, y + 1, 1, w - 2, y + 3, 2, B.of(Material.BOOKSHELF));
        f.fill(1, y + 1, partition, w - 2, y + 4, partition, B.of(Material.SPRUCE_PLANKS));
        for (int u : new int[]{2, w - 4})
            f.fill(u, y + 2, partition, u + 1, y + 3, partition, B.pane(Material.GLASS_PANE, true));
        door(f, m, y, partition, Material.SPRUCE_DOOR);
        f.fill(1, y + 1, d - 5, 1, y + 3, d - 2, B.of(Material.BOOKSHELF));
        f.fill(m - 2, y + 1, d - 3, m + 2, y + 1, d - 3, B.slab(Material.DARK_OAK_SLAB, true));
        for (int u = m - 2; u <= m + 2; u += 2) {
            f.set(u, y + 1, d - 4, B.stairs(Material.SPRUCE_STAIRS, BlockFace.NORTH, false));
            f.set(u, y + 1, d - 2, B.stairs(Material.SPRUCE_STAIRS, BlockFace.SOUTH, false));
        }
        f.set(m, y + 4, d - 3, B.lantern(true));
        f.set(w - 2, y + 1, d - 2, B.of(Material.CARTOGRAPHY_TABLE));
    }

    private static void bank(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2, vault = d - 5;
        shell(f, y, Material.SMOOTH_STONE, Material.POLISHED_TUFF, Material.DEEPSLATE_TILES, Material.DARK_OAK_DOOR);
        Structures.flatRoof(f, w, d, y + 5, B.of(Material.POLISHED_DEEPSLATE), B.of(Material.TUFF_BRICKS));
        f.fill(0, y + 4, 0, w - 1, y + 4, 0, B.of(Material.WAXED_CUT_COPPER));
        f.fill(m - 2, y + 5, -1, m + 2, y + 7, 0, B.of(Material.POLISHED_BLACKSTONE));
        f.fill(m - 1, y + 6, -1, m + 1, y + 6, -1, B.of(Material.WAXED_CUT_COPPER));
        f.set(m, y + 6, -1, B.of(Material.WAXED_CHISELED_COPPER));
        for (int u : new int[]{2, w - 4}) {
            f.fill(u, y + 3, 0, u + 1, y + 3, 0, B.pane(Material.IRON_BARS, true));
            f.fill(u, y + 4, 3, u + 1, y + 4, 5, B.of(Material.REDSTONE_LAMP));
        }

        // Two teller windows, a bronze inlay down the queue and a working copper vault door.
        f.fill(m, y, 1, m, y, vault - 1, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
        for (int u : new int[]{1, w - 5}) {
            f.fill(u, y + 1, 4, u + 3, y + 1, 4, B.of(Material.POLISHED_BLACKSTONE));
            f.fill(u, y + 2, 4, u + 3, y + 3, 4, B.pane(Material.IRON_BARS, true));
            f.set(u == 1 ? 2 : w - 3, y + 2, 4, B.AIR);
            f.set(u + 2, y + 1, 2, B.stairs(Material.POLISHED_TUFF_STAIRS, BlockFace.NORTH, false));
        }
        for (int v = 6; v < vault - 1; v += 2) {
            f.set(1, y + 1, v, B.of(Material.CARTOGRAPHY_TABLE));
            f.set(w - 2, y + 1, v, B.of(Material.BOOKSHELF));
        }
        f.fill(1, y + 1, vault, w - 2, y + 4, vault, B.of(Material.DEEPSLATE_TILES));
        f.fill(m - 1, y + 1, vault, m + 1, y + 3, vault, B.of(Material.IRON_BLOCK));
        door(f, m, y, vault, Material.WAXED_EXPOSED_COPPER_DOOR);
        for (int u : new int[]{1, w - 2})
            f.fill(u, y + 1, vault + 1, u, y + 3, d - 2, B.of(Material.WAXED_EXPOSED_CHISELED_COPPER));
        f.fill(m - 1, y + 1, d - 2, m + 1, y + 2, d - 2, B.of(Material.POLISHED_BLACKSTONE));
        f.set(m, y + 2, d - 2, B.of((seed & 1) == 0 ? Material.WAXED_CHISELED_COPPER : Material.IRON_BLOCK));
        f.set(m, y + 4, vault + 1, B.lantern(true));
    }

    private static void church(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        shell(f, y, Material.STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.SPRUCE_DOOR);
        f.set(m - 1, y + 3, -1, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.WEST, true));
        f.set(m + 1, y + 3, -1, B.stairs(Material.STONE_BRICK_STAIRS, BlockFace.EAST, true));
        f.fill(m - 1, y + 4, -1, m + 1, y + 4, -1, B.slab(Material.STONE_BRICK_SLAB, false));
        // Closed gables, timber ties and a pitched nave roof. The bell opens onto the street.
        for (int u = 0; u < w; u++) {
            int ridge = y + 5 + Math.min(u, w - 1 - u);
            for (int v : new int[]{0, d - 1}) f.fill(u, y + 5, v, u, ridge, v, B.of(Material.STONE_BRICKS));
            var tile = u == w - 1 - u ? B.slab(Material.DEEPSLATE_TILE_SLAB, false)
                    : B.stairs(Material.DEEPSLATE_TILE_STAIRS, u < m ? BlockFace.EAST : BlockFace.WEST, false);
            f.fill(u, ridge, 0, u, ridge, d - 1, tile);
        }
        for (int v : new int[]{2, (d - 1) / 2, d - 3}) {
            f.fill(1, y + 5, v, w - 2, y + 5, v, B.log(Material.STRIPPED_DARK_OAK_LOG, Axis.X));
            f.set(m, y + 4, v, B.lantern(true));
        }
        for (int u : new int[]{0, w - 1}) for (int v = 2; v < d - 2; v += 4) {
            f.fill(u, y + 4, v, u, y + 4, v + 1, B.of(Material.BLUE_STAINED_GLASS));
            f.fill(u, y + 2, v, u, y + 3, v, B.of(Material.RED_STAINED_GLASS));
        }
        for (int i = -2; i <= 2; i++) {
            int r = 2 - Math.abs(i);
            f.fill(m + i, y + 6 - r, 0, m + i, y + 6 + r, 0, B.of(Material.RED_STAINED_GLASS));
            f.set(m + i, y + 6, 0, B.of(Material.YELLOW_STAINED_GLASS));
        }
        f.set(m, y + 6, 0, B.of(Material.ORANGE_STAINED_GLASS));
        f.fill(1, y + 5, 0, 3, y + 9, 2, B.of(Material.STONE_BRICKS));
        for (int u : new int[]{1, 3}) for (int v : new int[]{0, 2})
            f.fill(u, y + 10, v, u, y + 12, v, B.of(Material.POLISHED_ANDESITE));
        f.set(2, y + 10, 1, B.facing(Material.BELL, BlockFace.NORTH));
        f.fill(1, y + 13, 0, 3, y + 13, 2, B.of(Material.DEEPSLATE_TILES));
        f.fill(2, y + 14, 1, 2, y + 17, 1, B.of(Material.DARK_OAK_WOOD));
        f.fill(1, y + 16, 1, 3, y + 16, 1, B.of(Material.DARK_OAK_WOOD));

        // Baptismal font, pairs of pews, lectern, votive candles and altar.
        f.set(w - 2, y + 1, 1, B.of(Material.CAULDRON));
        f.fill(m, y, 1, m, y, d - 4, B.of(Material.RED_WOOL));
        for (int v = 4; v <= d - 6; v += 2) {
            var pew = B.stairs(Material.SPRUCE_STAIRS, BlockFace.NORTH, false);
            f.fill(2, y + 1, v, m - 2, y + 1, v, pew);
            f.fill(m + 2, y + 1, v, w - 3, y + 1, v, pew);
        }
        f.set(m - 3, y + 1, d - 4, B.facing(Material.LECTERN, BlockFace.NORTH));
        f.fill(m - 2, y + 1, d - 3, m + 2, y + 1, d - 3, B.of(Material.SMOOTH_QUARTZ));
        f.set(m - 2, y + 2, d - 3, B.lit(Material.WHITE_CANDLE));
        f.set(m + 2, y + 2, d - 3, B.lit(Material.WHITE_CANDLE));
        f.fill(m, y + 2, d - 1, m, y + 6, d - 1, B.of(Material.BIRCH_WOOD));
        f.fill(m - 1, y + 5, d - 1, m + 1, y + 5, d - 1, B.of(Material.BIRCH_WOOD));
        f.set((seed & 1) == 0 ? 1 : w - 2, y + 4, d - 2, B.COBWEB);
    }
}
