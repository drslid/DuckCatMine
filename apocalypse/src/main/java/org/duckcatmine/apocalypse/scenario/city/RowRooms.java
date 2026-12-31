package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Narrow-front adaptations of the twenty households. The wet wall and both stair approaches stay in place. */
final class RowRooms {
    private RowRooms() {}

    // Viewed from above, street first. The first three * cells are the original pantry, oven and worktop.
    // The open aisle at u=5 connects the entrance to the cellar and, upstairs, to the back bedroom.
    private record Plan(Material floor, Material trim, Material textile, Material feature, String[] rows) {
        Plan(Material floor, Material trim, Material textile, Material feature, String map) {
            this(floor, trim, textile, feature, map.split("/"));
        }
    }

    private static final Plan[] PLANS = {
        // Reading bays, window garden, gym with bench and weights, tailor's cutting table.
        new Plan(Material.SPRUCE_PLANKS, Material.DARK_OAK_PLANKS, Material.RED_CARPET, Material.BOOKSHELF,
                "*.bb/*..p/*.-./b::./b:nl/b..."),
        new Plan(Material.MOSSY_STONE_BRICKS, Material.MUD_BRICKS, Material.GREEN_CARPET, Material.MOSS_BLOCK,
                "*.pg/*..g/*.../pa.p/j::./j..p"),
        new Plan(Material.BIRCH_PLANKS, Material.GRAY_CONCRETE, Material.BLACK_CARPET, Material.IRON_BLOCK,
                "*.ll/*.../*.:./w.:a/w.:./a..l"),
        new Plan(Material.OAK_PLANKS, Material.PINK_TERRACOTTA, Material.MAGENTA_CARPET, Material.PINK_WOOL,
                "*.ac/*.../*.n./t:-c/ta../l..."),
        // Surveyor's desk, long refectory, tea counter and carpenter's shop.
        new Plan(Material.JUNGLE_PLANKS, Material.SMOOTH_SANDSTONE, Material.YELLOW_CARPET, Material.CARTOGRAPHY_TABLE,
                "*.bp/*..g/*.../m:-n/m:../l..b"),
        new Plan(Material.POLISHED_GRANITE, Material.MANGROVE_PLANKS, Material.RED_CARPET, Material.HAY_BLOCK,
                "*.nn/*.-l/*.../w-.e/w-.e/a..p"),
        new Plan(Material.CHERRY_PLANKS, Material.PALE_OAK_PLANKS, Material.PINK_CARPET, Material.BAMBOO_MOSAIC,
                "*.ap/*.../*g../p-:e/w.:./p..l"),
        new Plan(Material.SPRUCE_PLANKS, Material.STRIPPED_OAK_LOG, Material.BROWN_CARPET, Material.CRAFTING_TABLE,
                "*.ac/*..b/*.../u..a/a--./a..l"),
        // Radio bench, sculpture plinths, security desk and a board game left out.
        new Plan(Material.POLISHED_ANDESITE, Material.GRAY_TERRACOTTA, Material.CYAN_CARPET, Material.NOTE_BLOCK,
                "*.al/*.../*..g/r-../w::./l..b"),
        new Plan(Material.SMOOTH_STONE, Material.QUARTZ_BRICKS, Material.GRAY_CARPET, Material.CHISELED_QUARTZ_BLOCK,
                "*.ba/*.../*..p/a.:./..:a/g..l"),
        new Plan(Material.POLISHED_TUFF, Material.DEEPSLATE_TILES, Material.LIGHT_GRAY_CARPET, Material.SMITHING_TABLE,
                "*.ll/*.../*g../a-.e/c.:./b..r"),
        new Plan(Material.ACACIA_PLANKS, Material.BLUE_TERRACOTTA, Material.ORANGE_CARPET, Material.TARGET,
                "*.aa/*.../*..b/w-.e/w:../l..b"),
        // Kiln and pottery, salvaged cabin, newspaper office and chef's island.
        new Plan(Material.BRICKS, Material.TERRACOTTA, Material.ORANGE_CARPET, Material.CHISELED_TUFF_BRICKS,
                "*.pc/*.../*.-./ppa./a..p/l..."),
        new Plan(Material.DARK_OAK_PLANKS, Material.WARPED_PLANKS, Material.BLUE_CARPET, Material.DARK_PRISMARINE,
                "*.al/*..g/*.../g::./w.:e/m..p"),
        new Plan(Material.POLISHED_DIORITE, Material.OAK_PLANKS, Material.BROWN_CARPET, Material.CARTOGRAPHY_TABLE,
                "*.bb/*.../*..c/m-n./a:../b..l"),
        new Plan(Material.POLISHED_BLACKSTONE, Material.SMOOTH_QUARTZ, Material.WHITE_CARPET, Material.CUT_COPPER,
                "*.lp/*.../*.-./p.-e/a.../c..p"),
        // Beekeeper, keyboard and speakers, collector's display cases and arcade cabinets.
        new Plan(Material.BAMBOO_PLANKS, Material.YELLOW_TERRACOTTA, Material.YELLOW_CARPET, Material.HONEYCOMB_BLOCK,
                "*.pa/*.../*..p/a.:./ca:l/p..."),
        new Plan(Material.DARK_OAK_PLANKS, Material.BLACK_TERRACOTTA, Material.PURPLE_CARPET, Material.NOTE_BLOCK,
                "*.rl/*.../*..g/a-../a:.e/r..e"),
        new Plan(Material.MUD_BRICKS, Material.PACKED_MUD, Material.GREEN_CARPET, Material.CHISELED_POLISHED_BLACKSTONE,
                "*.pg/*.../*..b/g:../a:.g/p..b"),
        new Plan(Material.DEEPSLATE_TILES, Material.CYAN_CONCRETE, Material.LIME_CARPET, Material.LIME_CONCRETE,
                "*.rr/*.../*.../r::e/r::./a..l")
    };

    static void furnish(Placement p, Frame f, int variant) {
        Plan plan = PLANS[variant];
        int y = p.floorY() + 1;
        f.fill(1, y - 1, 1, 4, y - 1, 6, B.of(plan.floor));
        f.fill(1, y, 4, 4, y + 2, 6, B.AIR);
        f.fill(2, y, 1, 4, y + 2, 3, B.AIR);
        for (int z = 1; z <= 6; z++) for (int x = 1; x <= 4; x++)
            piece(f, plan, x, y, z, plan.rows[z - 1].charAt(x - 1));
        f.fill(5, y - 1, 1, 5, y - 1, 6, B.of(plan.trim));
        int rack = f.width() - 5;
        f.fill(rack, y, 2, rack, y + 2, 3, B.of(plan.trim));
        f.set(rack, y + 1, 2, B.of((variant & 1) == 0 ? Material.TINTED_GLASS : Material.BOOKSHELF));
        f.set(rack, y + 2, 4, B.lantern(true));
        boolean tall = p.kind() == Kind.HOUSE_LARGE;
        int bed = tall ? y + 4 : y;
        int divide = f.depth() / 2;
        // A clerestory, glazed partition, library wall or panelled bedroom. Keep both door jambs.
        f.fill(1, bed, divide, 4, bed + 2, divide, B.of(plan.trim));
        switch (variant % 4) {
            case 0 -> f.fill(1, bed + 2, divide, 4, bed + 2, divide, B.of(Material.LIGHT_GRAY_STAINED_GLASS));
            case 1 -> f.fill(2, bed + 1, divide, 3, bed + 2, divide, B.of(Material.TINTED_GLASS));
            case 2 -> f.fill(1, bed, divide, 2, bed + 1, divide, B.of(Material.BOOKSHELF));
            case 3 -> f.fill(2, bed, divide, 3, bed + 2, divide, B.of(plan.floor));
        }
        if (tall) {
            // The bathroom opens at (3,3) and the upper flight ends at v=6.
            f.fill(4, bed - 1, 1, 7, bed - 1, 4, B.of(plan.floor));
            for (int x = 4; x <= 7; x++) piece(f, plan, x, bed, 1, (switch (variant % 5) {
                case 0 -> "b-ap";
                case 1 -> "jp.l";
                case 2 -> "ga-g";
                case 3 -> "l.bc";
                default -> "pr-a";
            }).charAt(x - 4));
            f.set(5, bed, 2, B.of(plan.textile));
            f.set(6, bed, 2, B.of(plan.textile));
            f.set(1, bed + 1, divide + 1, B.of(plan.feature));
        }
        int end = f.depth() - 2;
        f.fill(f.width() - 4, bed, end, f.width() - 3, bed, end, B.of(plan.trim));
        f.set(f.width() - 4, bed + 1, end, B.of((variant & 1) == 0 ? Material.POTTED_FERN : Material.FLOWER_POT));
    }

    /** V16. Keep the aisle on either side of the low table open to the stairs and galley. */
    static void salon(Frame f, int y, int variant) {
        Plan plan = PLANS[variant];
        int x = f.width() - 5;
        f.fill(4, y, 4, 4, y + 2, 6, B.AIR);
        f.decor(4, y, 5, "sofa", BlockFace.EAST);
        f.decor(4, y, 6, "sofa", BlockFace.EAST);
        f.set(x, y, 5, B.of(plan.floor));
        f.set(x, y + 1, 5, B.AIR);
        f.set(x, y + 2, 5, B.slab(Material.SPRUCE_SLAB, true));
        f.decor(x, y + 1, 5, "tv", BlockFace.WEST);
        f.decor(4, y, 4, "table", BlockFace.EAST);
        f.fill(5, y, 5, x - 1, y, 6, B.of(plan.textile));
    }

    private static void piece(Frame f, Plan plan, int x, int y, int z, char key) {
        switch (key) {
            case '*', '.' -> { }
            case ':' -> f.set(x, y, z, B.of(plan.textile));
            case 'b' -> f.fill(x, y, z, x, y + 2, z, B.of(Material.BOOKSHELF));
            case '-' -> f.set(x, y, z, B.slab(Material.OAK_SLAB, true));
            case 'a' -> f.set(x, y, z, B.of(plan.feature));
            case 't' -> f.set(x, y, z, B.facing(Material.LOOM, BlockFace.EAST));
            case 'u' -> f.set(x, y, z, B.facing(Material.GRINDSTONE, BlockFace.EAST));
            case 'm' -> f.set(x, y, z, B.of(Material.CARTOGRAPHY_TABLE));
            case 'w', 'n', 'e' -> f.set(x, y, z, B.stairs(Material.SPRUCE_STAIRS,
                    key == 'n' ? BlockFace.NORTH : key == 'w' ? BlockFace.WEST : BlockFace.EAST, false));
            case 'j' -> {
                f.set(x, y, z, B.of(Material.MOSS_BLOCK));
                f.set(x, y + 1, z, B.leaves(Material.AZALEA_LEAVES));
            }
            case 'c', 'r', 'g', 'p', 'l' -> {
                f.set(x, y, z, B.of(plan.trim));
                f.set(x, y + 1, z, switch (key) {
                    case 'c' -> B.of(plan.feature);
                    case 'r' -> B.of(Material.BLACK_CONCRETE);
                    case 'g' -> B.of(Material.LIGHT_BLUE_STAINED_GLASS);
                    case 'p' -> B.of(Material.POTTED_FERN);
                    default -> B.lantern(false);
                });
                if (key == 'r') f.set(x, y + 2, z, B.slab(Material.POLISHED_BLACKSTONE_SLAB, true));
            }
            default -> throw new IllegalStateException("Mobilier inconnu " + key);
        }
    }
}
