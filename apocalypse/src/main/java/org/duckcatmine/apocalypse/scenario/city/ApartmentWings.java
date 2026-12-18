package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.ApartmentStyles.Style;

/** V13. Keep the centre lanes open, even on a roof with four bridges, a tank and a tent. */
final class ApartmentWings {
    private ApartmentWings() {}

    /** One household per landing keeps the original resident's workshop. The other shares
     * the building's trade. Only use the two edges of the lounge, leaving a two-wide aisle. */
    static void furnish(Frame f, int y, int level, Style style, long seed) {
        boolean right = ((level ^ seed) & 1) != 0;
        var room = HomeInteriors.room(seed, level, right);
        int x = right ? 10 : 1;
        int desk = room.mirrored() ? x + 3 : x;
        int seat = room.mirrored() ? x : x + 3;
        var facing = room.mirrored() ? BlockFace.WEST : BlockFace.EAST;
        boolean intact = room.state() == HomeInteriors.State.INTACT;
        // Keep the windowsill and the resident's lamp, weeds or dried flowers at v=7.
        f.fill(desk, y + 1, 5, desk, y + 3, 6, B.AIR);
        f.fill(seat, y + 1, 5, seat, y + 2, 6, B.AIR);
        f.fill(desk, y + 3, 5, desk, y + 3, 6, B.slab(style.shelf, true));
        f.fill(x + 1, y, 4, x + 2, y, 7, B.of(style.cornice));
        f.fill(x, y + 3, 1, x + 2, y + 3, 1, B.slab(style.shelf, true));
        f.set(x + 1, y + 3, 1, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
        // A colour stripe links the apartment to its entrance from the stair.
        int jamb = right ? 9 : 5;
        f.fill(jamb, y + 1, 6, jamb, y + 2, 6, B.of(style.accent));
        f.set(jamb, y + 3, 6, B.of(Material.OCHRE_FROGLIGHT));
        switch (style) {
            case RIALTO -> {
                // Dark screening wall, two end speakers and joined velvet seats.
                f.fill(desk, y + 1, 5, desk, y + 1, 6, B.of(Material.NOTE_BLOCK));
                f.fill(desk, y + 2, 5, desk, y + 2, 6, B.of(intact ? Material.WHITE_CONCRETE : Material.BLACK_CONCRETE));
                f.fill(seat, y + 1, 5, seat, y + 1, 6, B.stairs(Material.RED_NETHER_BRICK_STAIRS, facing, false));
                f.fill(x + 1, y, 4, x + 1, y, 7, B.of(Material.RED_TERRACOTTA));
                f.set(x + 2, y + 3, 7, B.of(Material.BLACK_TERRACOTTA));
            }
            case ARCADES -> {
                // Potting bench, glazed splashback and a long cool sandstone daybed.
                f.set(desk, y + 1, 5, B.of(Material.COMPOSTER));
                f.set(desk, y + 1, 6, B.slab(Material.BRICK_SLAB, true));
                f.set(desk, y + 2, 6, B.of(intact ? Material.POTTED_RED_TULIP : Material.POTTED_CACTUS));
                f.fill(seat, y + 1, 5, seat, y + 1, 6, B.stairs(Material.SMOOTH_SANDSTONE_STAIRS, facing, false));
                for (int i = 0; i < 2; i++) {
                    int u = x + 1 + i;
                    f.set(u, y, 5 + i, B.of(Material.CYAN_GLAZED_TERRACOTTA));
                    f.set(u, y, 6 - i, B.of(Material.WHITE_TERRACOTTA));
                }
            }
            case GABLES -> {
                // A keyboard in a wood casing, sheet music and a single musician's stool.
                f.fill(desk, y + 1, 5, desk, y + 1, 6, B.of(Material.NOTE_BLOCK));
                f.fill(desk, y + 2, 5, desk, y + 2, 6, B.slab(Material.QUARTZ_SLAB, false));
                f.set(seat, y + 1, 5, B.stairs(Material.SPRUCE_STAIRS, facing, false));
                f.fill(seat, y + 1, 6, seat, y + 2, 6, B.of(Material.BOOKSHELF));
                f.fill(x, y + 3, 4, x + 3, y + 3, 4, B.log(Material.STRIPPED_DARK_OAK_LOG, Axis.X));
            }
            case BEACON -> {
                // Map press with a passenger berth in the opposite alcove.
                f.set(desk, y + 1, 5, B.of(Material.CARTOGRAPHY_TABLE));
                f.set(desk, y + 1, 6, B.of(Material.BOOKSHELF));
                f.set(desk, y + 2, 6, B.of(intact ? Material.SEA_LANTERN : Material.DARK_PRISMARINE));
                f.fill(seat, y + 1, 5, seat, y + 1, 6, B.stairs(Material.WARPED_STAIRS, facing, false));
                f.set(seat, y + 3, 6, B.slab(Material.WARPED_SLAB, true));
                f.fill(x + 1, y, 4, x + 2, y, 4, B.of(Material.WHITE_CONCRETE));
            }
            case RELAY -> {
                // The old radio repair bench. A bank of cooling slots faces the operator.
                f.set(desk, y + 1, 5, B.of(Material.SMITHING_TABLE));
                f.set(desk, y + 1, 6, B.of(Material.POLISHED_DEEPSLATE));
                f.set(desk, y + 2, 5, B.of(Material.WAXED_OXIDIZED_COPPER_GRATE));
                f.set(desk, y + 2, 6, B.of(intact ? Material.GREEN_STAINED_GLASS : Material.BLACK_CONCRETE));
                f.set(seat, y + 1, 6, B.stairs(Material.POLISHED_ANDESITE_STAIRS, facing, false));
                f.set(seat, y + 1, 5, B.of(Material.YELLOW_TERRACOTTA));
                f.set(seat, y + 2, 5, B.facing(Material.GRINDSTONE, facing));
            }
            default -> throw new IllegalArgumentException("Atelier inconnu " + style);
        }
    }

    /** Overhangs live on v=-1, starting at y+3. Keep the door, both side streets
     * and all eye-level glass in the original walls intact for the siege system. */
    static void balconies(Frame f, int y, int floors, Style style) {
        var accent = B.of(style.accent);
        var pillar = B.of(style.pillar);
        var ledge = B.slab(style.shelf, true);
        f.fill(6, y + 3, -1, 8, y + 3, -1, ledge);
        if (style == Style.RIALTO) {
            f.fill(4, y + 3, -1, 10, y + 3, -1, accent);
            f.fill(5, y + 4, -1, 9, y + 4, -1, B.of(Material.CUT_SANDSTONE));
            for (int i = 4; i <= 10; i += 2) f.set(i, y + 3, -1, B.of(Material.OCHRE_FROGLIGHT));
        }
        for (int x : new int[]{1, 9}) {
            for (int edge : new int[]{x, x + 4}) f.fill(edge, y + 4, -1, edge, y + 4 * floors, -1, pillar);
            for (int level = 1; level <= floors; level++) {
                int fy = y + 4 * level;
                f.fill(x + 1, fy, -1, x + 3, fy, -1, ledge);
                switch (style) {
                    case RIALTO -> {
                        f.fill(x + 1, fy, -1, x + 3, fy, -1, B.of(Material.CHISELED_SANDSTONE));
                        if (level < floors) {
                            f.fill(x + 1, fy + 1, -1, x + 3, fy + 1, -1, B.pane(Material.RED_STAINED_GLASS_PANE, true));
                            for (int edge : new int[]{x, x + 4})
                                f.fill(edge, fy + 1, -1, edge, fy + 3, -1, B.of(Material.CUT_SANDSTONE));
                        }
                    }
                    case ARCADES -> {
                        // Inverted stairs are the two springers of each arch.
                        f.set(x + 1, fy - 1, -1, B.stairs(Material.SMOOTH_SANDSTONE_STAIRS, BlockFace.WEST, true));
                        f.set(x + 3, fy - 1, -1, B.stairs(Material.SMOOTH_SANDSTONE_STAIRS, BlockFace.EAST, true));
                        for (int edge : new int[]{x, x + 4}) f.set(edge, fy, -1, accent);
                        if (level < floors && ((level + x / 8) & 1) == 0) {
                            f.fill(x + 1, fy + 1, -1, x + 3, fy + 1, -1, B.of(Material.MUD_BRICKS));
                            f.set(x + 1, fy + 2, -1, B.leaves(Material.FLOWERING_AZALEA_LEAVES));
                            f.set(x + 2, fy + 2, -1, B.leaves(Material.AZALEA_LEAVES));
                        }
                    }
                    case GABLES -> {
                        f.fill(x, fy, -1, x + 4, fy, -1, B.log(Material.STRIPPED_SPRUCE_LOG, Axis.X));
                        f.fill(x + 1, fy - 1, -1, x + 3, fy - 1, -1, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.SOUTH, true));
                        if (level < floors) f.fill(x + 1, fy + 1, -1, x + 3, fy + 1, -1, B.pane(Material.SPRUCE_FENCE, true));
                    }
                    case BEACON -> {
                        f.fill(x, fy, -1, x + 4, fy, -1, B.of(Material.WHITE_CONCRETE));
                        f.set(x + 2, fy, -1, level % 3 == 2 ? accent : pillar);
                        if (level < floors) {
                            f.fill(x + 1, fy + 1, -1, x + 3, fy + 1, -1, B.pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, true));
                            f.set(x + 4, fy + 2, -1, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
                        }
                    }
                    case RELAY -> {
                        // Cantilevered concrete boxes, staggered across the central service spine.
                        int fin = ((level + x / 8) & 1) == 0 ? x : x + 4;
                        f.fill(fin, fy - 1, -1, fin, fy, -1, accent);
                        f.fill(x + 1, fy - 1, -1, x + 3, fy - 1, -1, B.of(Material.SMOOTH_STONE));
                        if (level < floors) {
                            int shade = fin == x ? x + 1 : x + 3;
                            f.fill(shade, fy + 1, -1, shade, fy + 2, -1, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
                        }
                    }
                }
            }
        }
    }

    /** In occupied buildings these two bays contain the camp. Otherwise the front
     * service entrance at (11,4) and its approach from the west must remain usable. */
    static void annex(Frame f, int y, Style style) {
        switch (style) {
            case RIALTO -> {
                // Striped confectionery kiosk. The former ticket queue continues across the roof.
                for (int x : new int[]{10, 13}) for (int z : new int[]{2, 5})
                    f.fill(x, y + 1, z, x, y + 3, z, B.of(Material.POLISHED_BLACKSTONE));
                for (int x = 9; x <= 13; x++) {
                    boolean red = (x & 1) == 1;
                    f.fill(x, y + 4, 2, x, y + 4, 4, B.of(red ? Material.RED_WOOL : Material.WHITE_WOOL));
                    f.set(x, y + 4, 5, B.stairs(red ? Material.RED_WOOL_STAIRS : Material.WHITE_WOOL_STAIRS, BlockFace.NORTH, false));
                }
                f.fill(11, y + 1, 5, 12, y + 1, 5, B.of(Material.CUT_SANDSTONE));
                f.fill(13, y + 1, 3, 13, y + 1, 4, B.of(Material.RED_TERRACOTTA));
                f.set(13, y + 2, 3, B.of(Material.YELLOW_STAINED_GLASS));
                f.set(13, y + 2, 4, B.of(Material.WHITE_STAINED_GLASS));
                f.set(11, y + 3, 3, B.lantern(true));
                f.fill(11, y + 1, 9, 11, y + 1, 13, B.of(Material.RED_CARPET));
                for (int x : new int[]{10, 12}) {
                    f.fill(x, y + 1, 10, x, y + 1, 12, B.pane(Material.DARK_OAK_FENCE, false));
                    f.set(x, y + 2, 12, B.lantern(false));
                }
            }
            case ARCADES -> {
                // Broken greenhouse. One remaining pane shades the planting bench.
                for (int x : new int[]{10, 13}) for (int z : new int[]{2, 5})
                    f.fill(x, y + 1, z, x, y + 3, z, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
                for (int z : new int[]{2, 5}) {
                    f.fill(11, y + 1, z, 12, y + 1, z, B.of(Material.BRICKS));
                    f.fill(11, y + 2, z, 12, y + 3, z, B.pane(Material.LIME_STAINED_GLASS_PANE, true));
                    f.fill(10, y + 4, z, 13, y + 4, z, B.of(Material.DARK_PRISMARINE));
                }
                f.fill(10, y + 4, 3, 12, y + 4, 4, B.of(Material.GLASS));
                f.fill(13, y + 1, 3, 13, y + 1, 4, B.of(Material.ROOTED_DIRT));
                f.fill(13, y + 2, 3, 13, y + 4, 3, B.leaves(Material.AZALEA_LEAVES));
                f.fill(12, y + 5, 3, 13, y + 5, 4, B.leaves(Material.FLOWERING_AZALEA_LEAVES));
                f.set(13, y + 2, 4, B.of(Material.POTTED_RED_TULIP));
                f.fill(10, y + 1, 12, 13, y + 1, 13, B.of(Material.MUD_BRICKS));
                f.fill(10, y + 2, 13, 13, y + 2, 13, B.leaves(Material.AZALEA_LEAVES));
                f.set(12, y + 2, 12, B.of(Material.POTTED_FERN));
                f.set(13, y + 1, 11, B.of(Material.COMPOSTER));
            }
            case GABLES -> {
                // Drying rack with timbers sorted by species and a low tiled canopy.
                for (int x : new int[]{10, 13}) {
                    f.fill(x, y + 1, 2, x, y + 4, 2, B.of(Material.STRIPPED_DARK_OAK_LOG));
                    f.fill(x, y + 1, 5, x, y + 3, 5, B.of(Material.STRIPPED_DARK_OAK_LOG));
                    f.fill(x, y + 4, 3, x, y + 4, 5, B.log(Material.SPRUCE_LOG, Axis.Z));
                }
                for (int z = 2; z <= 5; z++) f.fill(10, y + 5, z, 13, y + 5, z,
                        z < 4 ? B.of(Material.DEEPSLATE_TILES) : B.slab(Material.DEEPSLATE_TILE_SLAB, false));
                f.fill(11, y + 1, 2, 12, y + 1, 3, B.log(Material.STRIPPED_OAK_LOG, Axis.X));
                f.fill(11, y + 2, 2, 12, y + 2, 2, B.log(Material.STRIPPED_SPRUCE_LOG, Axis.X));
                f.set(13, y + 1, 4, B.of(Material.CRAFTING_TABLE));
                f.set(13, y + 2, 4, B.lantern(false));
                f.fill(12, y + 1, 10, 13, y + 1, 13, B.log(Material.BIRCH_LOG, Axis.Z));
                f.fill(13, y + 2, 10, 13, y + 2, 13, B.log(Material.SPRUCE_LOG, Axis.Z));
                f.set(11, y + 1, 12, B.facing(Material.STONECUTTER, BlockFace.WEST));
            }
            case BEACON -> {
                // Pier crane with pulley and hanging line, spare coils piled behind the stair.
                f.fill(12, y + 1, 2, 13, y + 1, 5, B.of(Material.BLUE_TERRACOTTA));
                f.fill(13, y + 2, 3, 13, y + 5, 3, B.of(Material.RED_CONCRETE));
                f.fill(9, y + 6, 3, 13, y + 6, 3, B.of(Material.WHITE_CONCRETE));
                f.set(13, y + 7, 3, B.of(Material.RED_CONCRETE));
                f.set(12, y + 5, 3, B.stairs(Material.QUARTZ_STAIRS, BlockFace.EAST, true));
                f.set(10, y + 6, 3, B.of(Material.POLISHED_DEEPSLATE));
                f.fill(10, y + 4, 3, 10, y + 5, 3, B.of(Material.IRON_BARS));
                f.set(10, y + 3, 3, B.of(Material.POLISHED_BLACKSTONE_WALL));
                f.set(12, y + 2, 4, B.facing(Material.GRINDSTONE, BlockFace.WEST));
                f.fill(11, y + 1, 12, 13, y + 1, 12, B.log(Material.STRIPPED_SPRUCE_LOG, Axis.X));
                f.set(11, y + 2, 12, B.of(Material.RED_CONCRETE));
                f.set(12, y + 2, 12, B.of(Material.WHITE_CONCRETE));
                f.set(13, y + 2, 12, B.of(Material.RED_CONCRETE));
                f.set(13, y + 1, 11, B.of(Material.DARK_OAK_FENCE));
            }
            case RELAY -> {
                // Open generator casing, exhausts of different heights and a fallen mast.
                f.fill(10, y + 1, 2, 13, y + 1, 3, B.of(Material.POLISHED_DEEPSLATE));
                f.fill(10, y + 2, 2, 13, y + 2, 2, B.of(Material.YELLOW_CONCRETE));
                f.fill(10, y + 2, 3, 12, y + 2, 3, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
                f.fill(12, y + 1, 4, 13, y + 1, 5, B.of(Material.ANDESITE));
                for (int x : new int[]{12, 13}) {
                    int top = y + (x == 12 ? 4 : 6);
                    f.fill(x, y + 3, 2, x, top, 2, B.of(Material.POLISHED_BASALT));
                    f.set(x, top, 2, B.of(Material.WAXED_OXIDIZED_COPPER_GRATE));
                }
                f.set(13, y + 2, 4, B.of(Material.WAXED_CUT_COPPER));
                f.set(12, y + 2, 5, B.COBWEB);
                f.fill(10, y + 1, 11, 13, y + 1, 11, B.log(Material.POLISHED_BASALT, Axis.X));
                f.fill(10, y + 2, 10, 10, y + 2, 12, B.pane(Material.IRON_BARS, false));
                f.set(13, y + 1, 11, B.of(Material.RED_CONCRETE));
            }
            default -> throw new IllegalArgumentException("Annexe inconnue " + style);
        }
    }

    /** Twin stepped marquees. Across the roof a projector still faces a torn screen. */
    static void cinema(Frame f, int y) {
        var stone = B.of(Material.POLISHED_BLACKSTONE);
        var brass = B.of(Material.CUT_SANDSTONE);
        for (int centre : new int[]{3, 11}) {
            for (int i = -2; i <= 2; i++) {
                int top = y + 7 - Math.abs(i) * 2;
                int x = centre + i;
                f.fill(x, y + 1, 0, x, top, 1, stone);
                f.fill(x, y + 1, 0, x, top - 1, 0,
                        i % 2 == 0 ? brass : B.of(Material.RED_TERRACOTTA));
                f.set(x, top, 0, B.of(Material.CHISELED_SANDSTONE));
                f.set(x, top + 1, 0, B.slab(Material.CUT_SANDSTONE_SLAB, false));
            }
            f.fill(centre, y + 3, 0, centre, y + 5, 0, B.of(Material.YELLOW_STAINED_GLASS));
            f.set(centre, y + 4, 1, B.of(Material.OCHRE_FROGLIGHT));
        }
        f.fill(1, y + 1, 13, 5, y + 5, 13, stone);
        f.fill(2, y + 2, 13, 4, y + 4, 13, B.of(Material.WHITE_CONCRETE));
        f.set(2, y + 4, 13, B.of(Material.GRAY_WOOL));
        f.set(2, y + 3, 13, B.COBWEB);
        for (int x : new int[]{1, 5}) f.set(x, y + 2, 12, B.of(Material.NOTE_BLOCK));
        f.fill(2, y + 1, 10, 4, y + 1, 10, B.stairs(Material.RED_NETHER_BRICK_STAIRS, BlockFace.NORTH, false));
        f.set(1, y + 1, 9, stone);
        f.set(1, y + 2, 9, B.facing(Material.OBSERVER, BlockFace.SOUTH));
        f.set(1, y + 3, 9, B.of(Material.GRINDSTONE));
        f.fill(5, y + 1, 9, 5, y + 1, 11, B.of(Material.RED_CARPET));
    }

    /** Terracotta loggia, shaded bench and a dry tiled fountain with an old copper spout. */
    static void patio(Frame f, int y) {
        var stone = B.of(Material.SMOOTH_SANDSTONE);
        var tile = B.of(Material.DARK_PRISMARINE);
        for (int x : new int[]{1, 9}) {
            for (int u : new int[]{x, x + 4}) {
                f.fill(u, y + 1, 1, u, y + 3, 1, stone);
                f.set(u, y + 3, 0, tile);
            }
            f.set(x + 1, y + 3, 1, B.stairs(Material.SMOOTH_SANDSTONE_STAIRS, BlockFace.WEST, true));
            f.set(x + 3, y + 3, 1, B.stairs(Material.SMOOTH_SANDSTONE_STAIRS, BlockFace.EAST, true));
            f.fill(x, y + 4, 1, x + 4, y + 4, 1, B.of(Material.BRICKS));
            f.fill(x, y + 4, 0, x + 4, y + 4, 0, B.stairs(Material.BRICK_STAIRS, BlockFace.SOUTH, false));
            f.fill(x, y + 5, 1, x + 4, y + 5, 1, B.slab(Material.BRICK_SLAB, false));
            f.set(x + 2, y + 3, 1, B.lantern(true));
        }
        f.fill(1, y, 9, 5, y, 13, B.of(Material.SMOOTH_SANDSTONE));
        f.fill(2, y, 10, 4, y, 12, B.of(Material.CYAN_GLAZED_TERRACOTTA));
        for (int z : new int[]{9, 13}) {
            f.fill(1, y + 1, z, 1, y + 3, z, stone);
            f.fill(1, y + 4, z, 5, y + 4, z, B.log(Material.STRIPPED_ACACIA_LOG, Axis.X));
            f.fill(5, y + 1, z, 5, y + 3, z, stone);
        }
        for (int x = 1; x <= 5; x += 2) f.fill(x, y + 4, 10, x, y + 4, 12, B.slab(Material.ACACIA_SLAB, true));
        f.fill(1, y + 5, 12, 3, y + 5, 13, B.leaves(Material.FLOWERING_AZALEA_LEAVES));
        f.fill(1, y + 1, 10, 1, y + 1, 12, B.stairs(Material.ACACIA_STAIRS, BlockFace.WEST, false));
        f.set(3, y + 1, 11, B.of(Material.CAULDRON));
        f.fill(3, y + 1, 12, 3, y + 2, 12, tile);
        f.set(3, y + 2, 11, B.stairs(Material.WAXED_WEATHERED_CUT_COPPER_STAIRS, BlockFace.SOUTH, true));
        f.set(3, y + 3, 12, B.of(Material.POTTED_CACTUS));
    }

    /** Stepped timber gables over the street. The violin maker left a workbench under the eaves. */
    static void luthier(Frame f, int y) {
        var stud = B.of(Material.STRIPPED_DARK_OAK_LOG);
        var plaster = B.of(Material.CALCITE);
        var beam = B.log(Material.STRIPPED_SPRUCE_LOG, Axis.X);
        for (int centre : new int[]{3, 11}) {
            f.fill(centre - 2, y + 3, 0, centre + 2, y + 3, 0, beam);
            for (int i = -2; i <= 2; i++) {
                int x = centre + i;
                int top = y + 6 - Math.abs(i);
                f.fill(x, y + 1, 1, x, top - 1, 1, i % 2 == 0 ? stud : plaster);
                if (Math.abs(i) == 1) f.fill(x, y + 1, 1, x, y + 2, 1, B.of(Material.ORANGE_STAINED_GLASS));
                var tile = i == 0 ? B.of(Material.DEEPSLATE_TILES)
                        : B.stairs(Material.DEEPSLATE_TILE_STAIRS, i < 0 ? BlockFace.EAST : BlockFace.WEST, false);
                f.fill(x, top, 0, x, top, centre == 3 ? 2 : 1, tile);
            }
            f.set(centre, y + 4, 0, B.open(Material.SPRUCE_TRAPDOOR, BlockFace.NORTH, true));
        }
        var shop = f.sub(1, 9, 5, 5);
        for (int u : new int[]{0, 4}) for (int v : new int[]{0, 4}) shop.fill(u, y + 1, v, u, y + 3, v, stud);
        for (int v : new int[]{0, 4}) shop.fill(0, y + 3, v, 4, y + 3, v, beam);
        Structures.gable(shop, 5, 5, y + 4, Material.DEEPSLATE_TILE_STAIRS, stud, plaster);
        shop.fill(1, y + 4, 2, 3, y + 4, 2, beam);
        shop.fill(0, y + 1, 1, 0, y + 3, 3, plaster);
        shop.fill(0, y + 2, 1, 0, y + 2, 3, B.of(Material.GLASS));
        shop.set(1, y + 1, 1, B.of(Material.CRAFTING_TABLE));
        shop.fill(1, y + 1, 2, 1, y + 1, 3, B.of(Material.NOTE_BLOCK));
        shop.set(1, y + 2, 1, B.of(Material.GRINDSTONE));
        shop.set(1, y + 2, 2, B.slab(Material.SPRUCE_SLAB, false));
        shop.set(2, y + 1, 3, B.stairs(Material.SPRUCE_STAIRS, BlockFace.SOUTH, false));
        shop.set(3, y + 3, 2, B.lantern(true));
        shop.fill(0, y + 1, 4, 0, y + 6, 4, B.of(Material.BRICKS));
        shop.set(0, y + 7, 4, B.of(Material.BRICK_WALL));
    }

    /** A red and white seamark and a roof chart room looking over the city. */
    static void lighthouse(Frame f, int y) {
        var white = B.of(Material.WHITE_CONCRETE);
        var red = B.of(Material.RED_CONCRETE);
        var navy = B.of(Material.BLUE_TERRACOTTA);
        for (int start : new int[]{1, 9}) {
            f.fill(start, y + 1, 0, start + 4, y + 1, 0, navy);
            f.fill(start + 1, y + 2, 0, start + 3, y + 2, 0, white);
            f.set(start + 2, y + 2, 0, red);
            for (int x : new int[]{start, start + 4}) f.set(x, y + 2, 0, B.of(Material.SEA_LANTERN));
        }
        // The tall signal stands by the entrance to the navigation room.
        for (int level = 1; level <= 6; level++)
            f.fill(1, y + level, 9, 3, y + level, 11, level == 3 || level == 4 ? red : white);
        f.fill(1, y + 1, 10, 3, y + 2, 10, navy);
        f.set(3, y + 5, 10, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
        f.fill(1, y + 7, 9, 3, y + 7, 11, navy);
        f.fill(1, y + 8, 9, 3, y + 8, 11, B.of(Material.YELLOW_STAINED_GLASS));
        f.set(2, y + 8, 10, B.of(Material.SEA_LANTERN));
        f.fill(1, y + 9, 9, 3, y + 9, 11, red);
        f.set(2, y + 10, 10, B.of(Material.IRON_BARS));
        f.fill(1, y + 1, 13, 5, y + 3, 13, white);
        f.fill(2, y + 2, 13, 4, y + 2, 13, B.of(Material.CYAN_STAINED_GLASS));
        f.fill(1, y + 4, 12, 5, y + 4, 13, navy);
        f.fill(5, y + 1, 12, 5, y + 3, 12, B.of(Material.PRISMARINE_BRICKS));
        f.set(2, y + 1, 12, B.of(Material.BOOKSHELF));
        f.set(3, y + 1, 12, B.of(Material.WARPED_PLANKS));
        f.set(3, y + 2, 12, B.lantern(false));
        f.set(4, y + 1, 12, B.of(Material.CARTOGRAPHY_TABLE));
        f.set(5, y + 1, 10, B.stairs(Material.WARPED_STAIRS, BlockFace.EAST, false));
    }

    /** Ribbed concrete screen and a dish built on a steel truss above the radio operator's booth. */
    static void relay(Frame f, int y) {
        var frame = B.of(Material.GRAY_CONCRETE);
        var warning = B.of(Material.YELLOW_CONCRETE);
        var panel = B.of(Material.SMOOTH_STONE);
        for (int x : new int[]{1, 9}) {
            for (int i = 0; i < 5; i++) {
                int h = i % 2 == 0 ? 4 : 3;
                f.fill(x + i, y + 1, 0, x + i, y + h, 0, i % 2 == 0 ? frame : B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
                f.set(x + i, y + h + 1, 0, i == 2 ? warning : panel);
            }
        }
        for (int x : new int[]{1, 5}) for (int z : new int[]{9, 13})
            f.fill(x, y + 1, z, x, y + 3, z, frame);
        f.fill(1, y + 1, 10, 1, y + 3, 12, B.of(Material.WAXED_WEATHERED_COPPER_GRATE));
        f.fill(2, y + 1, 13, 4, y + 3, 13, frame);
        f.fill(1, y + 4, 9, 5, y + 4, 13, panel);
        f.fill(1, y + 4, 9, 5, y + 4, 9, warning);
        f.fill(2, y + 1, 12, 4, y + 1, 12, B.of(Material.POLISHED_ANDESITE));
        f.fill(2, y + 2, 12, 4, y + 2, 12, B.of(Material.BLACK_CONCRETE));
        f.set(3, y + 2, 12, B.of(Material.LIME_STAINED_GLASS));
        f.set(3, y + 2, 13, B.of(Material.SEA_LANTERN));
        f.set(3, y + 1, 10, B.stairs(Material.POLISHED_ANDESITE_STAIRS, BlockFace.NORTH, false));
        f.set(2, y + 1, 9, B.of(Material.NOTE_BLOCK));
        f.set(2, y + 2, 9, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
        f.fill(3, y + 5, 11, 3, y + 7, 11, B.of(Material.POLISHED_BASALT));
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) {
            int r2 = dx * dx + dy * dy;
            if (r2 > 5) continue;
            f.set(3 + dx, y + 8 + dy, r2 > 2 ? 10 : 11, B.of(Material.WHITE_CONCRETE));
        }
        f.set(3, y + 8, 10, frame);
        f.set(3, y + 8, 9, B.facing(Material.END_ROD, BlockFace.NORTH));
    }
}
