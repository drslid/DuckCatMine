package org.duckcatmine.apocalypse.scenario.city;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

/** V14 interiors in the common bays of the nine built-in houses. All coordinates face the street. */
final class PavilionRooms {
    private enum Kitchen { HATCH, PANTRY, ARCH, BOOTH, ISLAND }
    private enum Suite { DRESSING, STUDY, ENSUITE, ALCOVE, GALLERY }

    // The order is part of the world plan. The owner's trade carries through to the upper rooms.
    private enum Style {
        LIBRARY("Bibliothèque", DARK_OAK_PLANKS, RED_TERRACOTTA, BOOKSHELF, Kitchen.HATCH, Suite.STUDY),
        GARDEN("Jardin d’hiver", BIRCH_PLANKS, GREEN_TERRACOTTA, MOSS_BLOCK, Kitchen.ARCH, Suite.ALCOVE),
        GYM("Salle de sport", POLISHED_ANDESITE, RED_CONCRETE, SMOOTH_STONE, Kitchen.PANTRY, Suite.ENSUITE),
        TAILOR("Atelier de couture", CHERRY_PLANKS, PINK_TERRACOTTA, LOOM, Kitchen.BOOTH, Suite.DRESSING),
        MAPS("Bureau du cartographe", SPRUCE_PLANKS, CYAN_TERRACOTTA, CARTOGRAPHY_TABLE, Kitchen.ISLAND, Suite.GALLERY),
        FEAST("Salle de banquet", DARK_OAK_PLANKS, YELLOW_TERRACOTTA, POLISHED_DIORITE, Kitchen.ARCH, Suite.DRESSING),
        TEA("Salon de thé", BAMBOO_MOSAIC, WHITE_TERRACOTTA, FLOWERING_AZALEA_LEAVES, Kitchen.BOOTH, Suite.ALCOVE),
        JOINER("Atelier de menuiserie", STRIPPED_OAK_WOOD, BROWN_TERRACOTTA, CRAFTING_TABLE, Kitchen.ISLAND, Suite.STUDY),
        RADIO("Salle radio", POLISHED_TUFF, LIGHT_BLUE_TERRACOTTA, NOTE_BLOCK, Kitchen.HATCH, Suite.GALLERY),
        ART("Galerie de sculptures", SMOOTH_QUARTZ, GRAY_TERRACOTTA, CHISELED_QUARTZ_BLOCK, Kitchen.PANTRY, Suite.DRESSING),
        GUARD("Poste de garde", POLISHED_DEEPSLATE, GREEN_TERRACOTTA, FLETCHING_TABLE, Kitchen.BOOTH, Suite.STUDY),
        TOYS("Salle de jeux", BIRCH_PLANKS, LIGHT_BLUE_CONCRETE, YELLOW_WOOL, Kitchen.HATCH, Suite.ALCOVE),
        POTTERY("Atelier du potier", BRICKS, ORANGE_TERRACOTTA, TERRACOTTA, Kitchen.ARCH, Suite.GALLERY),
        SEA("Salon marin", SPRUCE_PLANKS, DARK_PRISMARINE, PRISMARINE_BRICKS, Kitchen.ISLAND, Suite.ENSUITE),
        PRESS("Rédaction", MANGROVE_PLANKS, LIGHT_GRAY_TERRACOTTA, CARTOGRAPHY_TABLE, Kitchen.PANTRY, Suite.STUDY),
        CHEF("Cuisine du chef", POLISHED_DIORITE, BLACK_TERRACOTTA, SMOOTH_QUARTZ, Kitchen.ARCH, Suite.ENSUITE),
        HONEY("Miellerie", OAK_PLANKS, ORANGE_TERRACOTTA, HONEYCOMB_BLOCK, Kitchen.HATCH, Suite.DRESSING),
        MUSIC("Studio de musique", DARK_OAK_PLANKS, PURPLE_TERRACOTTA, NOTE_BLOCK, Kitchen.PANTRY, Suite.ALCOVE),
        FOSSILS("Cabinet de curiosités", MUD_BRICKS, CYAN_TERRACOTTA, BONE_BLOCK, Kitchen.BOOTH, Suite.GALLERY),
        ARCADE("Salle d’arcade", DEEPSLATE_TILES, MAGENTA_TERRACOTTA, WAXED_EXPOSED_CUT_COPPER, Kitchen.ISLAND, Suite.DRESSING);

        final String title;
        final Material finish, accent, keepsake;
        final Kitchen kitchen;
        final Suite suite;

        Style(String title, Material finish, Material accent, Material keepsake, Kitchen kitchen, Suite suite) {
            this.title = title;
            this.finish = finish;
            this.accent = accent;
            this.keepsake = keepsake;
            this.kitchen = kitchen;
            this.suite = suite;
        }
    }

    private static final Style[] STYLES = Style.values();

    static String name(int variant) {
        return STYLES[variant].title;
    }

    static void furnish(CityLayout.Placement p, Frame f, int variant) {
        var garage = StructureLibrary.garage(p.seed());
        if (garage == null) return;
        var rooms = new PavilionRooms(f, p.floorY(), garage.mirrored(), STYLES[variant]);
        rooms.lounge();
        rooms.kitchen();
        rooms.upstairs(garage.front() == 4);
    }

    /** V15. The nine façades share the galley wall, from the pantry to the fridge. */
    static void domestic(CityLayout.Placement p, Frame f, int variant, boolean salon) {
        var garage = StructureLibrary.garage(p.seed());
        if (garage == null) return;
        var rooms = new PavilionRooms(f, p.floorY(), garage.mirrored(), STYLES[variant]);
        rooms.appliances();
        if (salon) rooms.sittingRoom();
    }

    private void appliances() {
        // A separate return for hot appliances keeps the pantry and the oven usable.
        put(2, 3, 8, finish);
        put(2, 3, 10, B.of(WAXED_EXPOSED_COPPER_GRATE));
        put(2, 3, 11, B.slab(SPRUCE_SLAB, true));
        f.decor(x(2), y + 2, 8, "dishes", facing(EAST));
        f.decor(x(2), y + 2, 9, "sink", facing(EAST));
        fill(6, 1, 8, 6, 1, 9, finish);
        fill(6, 2, 8, 6, 2, 9, B.AIR);
        put(6, 3, 8, B.slab(SPRUCE_SLAB, true));
        f.decor(x(6), y + 2, 8, "microwave", facing(WEST));
        f.decor(x(6), y + 2, 9, style.kitchen == Kitchen.PANTRY ? "coffee" : "toaster", facing(EAST));
        // Keep the garage door at u=9,v=5 and the gallery through u=7 clear.
        chair(8, 4, EAST);
        put(8, 1, 6, finish);
        put(8, 2, 6, B.AIR);
        f.decor(x(8), y + 2, 6, "radio", facing(WEST));
        fill(3, 6, 4, 3, 6, 5, B.of(LIGHT_GRAY_CARPET));
        f.decor(x(4), y + 7, 3, "bedside", SOUTH);
        f.decor(x(8), y + 7, 3, "sink", facing(WEST));
        put(8, 8, 3, B.of(LIGHT_BLUE_STAINED_GLASS));
        // Keep the original wall-mounted shower head at (6,8,3).
        put(6, 5, 3, B.of(WAXED_EXPOSED_COPPER_GRATE));
        fill(6, 6, 3, 7, 7, 3, B.AIR);
        f.decor(x(6), y + 6, 3, "shower", facing(EAST));
        Household.toilet(f, x(6), y + 6, 6, facing(EAST));
        put(6, 8, 6, B.slab(QUARTZ_SLAB, true));
        put(7, 6, 5, B.of(CYAN_CARPET));
    }

    /** V16. A two-seater facing the low console, away from the door and stair landing.
     * Retain the owner's displays along the windows and the radio in its own recess. */
    private void sittingRoom() {
        fill(3, 1, 4, 6, 3, 5, B.AIR);
        if (style == Style.GYM) put(6, 4, 4, B.AIR);
        put(8, 1, 4, finish);
        put(8, 2, 4, B.of(POTTED_FERN));
        for (int v : new int[]{4,5}) f.decor(x(3), y + 1, v, "sofa", facing(EAST));
        put(6, 1, 4, finish);
        put(6, 3, 4, B.slab(SPRUCE_SLAB, true));
        f.decor(x(6), y + 2, 4, "tv", facing(WEST));
        f.decor(x(6), y + 1, 5, "table", facing(WEST));
        fill(4, 1, 4, 5, 1, 5, B.of(style.ordinal() % 2 == 0 ? LIGHT_GRAY_CARPET : WHITE_CARPET));
        put(4, 0, 4, accent);
        // The original gallery and dressing variants had a glazed panel behind the WC.
        fill(5, 6, 6, 5, 7, 6, B.of(POLISHED_DIORITE));
    }

    private final Frame f;
    private final int y;
    private final boolean mirrored;
    private final Style style;
    private final BlockData finish, accent, keepsake;

    private PavilionRooms(Frame f, int y, boolean mirrored, Style style) {
        this.f = f;
        this.y = y;
        this.mirrored = mirrored;
        this.style = style;
        finish = B.of(style.finish);
        accent = B.of(style.accent);
        keepsake = style == Style.TEA ? B.leaves(style.keepsake) : B.of(style.keepsake);
    }

    private int x(int u) {
        return mirrored ? 14 - u : u;
    }

    private BlockFace facing(BlockFace face) {
        return mirrored && (face == EAST || face == WEST) ? face.getOppositeFace() : face;
    }

    private void put(int u, int h, int v, BlockData block) {
        f.set(x(u), y + h, v, block);
    }

    private void fill(int u, int h, int v, int uu, int hh, int vv, BlockData block) {
        f.fill(x(u), y + h, v, x(uu), y + hh, vv, block);
    }

    private void chair(int u, int v, BlockFace back) {
        put(u, 1, v, B.stairs(DARK_OAK_STAIRS, facing(back), false));
    }

    private void stand(int u, int v, Material exhibit) {
        put(u, 1, v, finish);
        put(u, 2, v, B.of(exhibit));
    }

    // Save the original owner's workbench along the windows (u=2 or v=3).
    // Leave the full cross aisle at v=6 and the entry alongside u=7 unobstructed.
    private void lounge() {
        fill(3, 1, 4, 6, 2, 5, B.AIR);
        fill(3, 0, 4, 6, 0, 5, finish);
        fill(7, 0, 3, 7, 0, 9, finish);
        put(7, 0, 4, accent);
        put(7, 0, 8, accent);
        switch (style) {
            case LIBRARY -> {
                fill(6, 1, 3, 6, 3, 4, keepsake);
                fill(3, 1, 5, 4, 1, 5, B.slab(SPRUCE_SLAB, false));
                chair(5, 5, EAST);
                put(4, 1, 4, B.of(RED_CARPET));
            }
            case GARDEN -> {
                fill(4, 1, 5, 5, 1, 5, B.of(COMPOSTER));
                put(4, 2, 5, B.leaves(AZALEA_LEAVES));
                put(5, 2, 5, B.leaves(FLOWERING_AZALEA_LEAVES));
                put(6, 1, 3, B.of(MOSS_BLOCK));
                fill(6, 2, 3, 6, 3, 3, B.leaves(OAK_LEAVES));
                put(3, 1, 4, B.of(MOSS_CARPET));
            }
            case GYM -> {
                // Padded bench and a hanging punch bag.
                fill(3, 1, 5, 4, 1, 5, B.slab(POLISHED_ANDESITE_SLAB, false));
                put(6, 4, 4, B.of(IRON_CHAIN));
                fill(6, 2, 4, 6, 3, 4, accent);
                put(6, 1, 4, B.of(BLACK_WOOL));
                fill(5, 1, 4, 5, 1, 5, B.of(GRAY_CARPET));
            }
            case TAILOR -> {
                put(3, 1, 5, keepsake);
                chair(4, 5, EAST);
                stand(6, 3, WHITE_WOOL);
                put(6, 3, 3, B.of(PINK_WOOL));
                stand(6, 4, MAGENTA_WOOL);
                put(5, 1, 4, B.of(PINK_CARPET));
            }
            case MAPS -> {
                put(4, 1, 4, keepsake);
                put(4, 1, 5, finish);
                chair(5, 4, EAST);
                put(4, 2, 5, B.of(LIGHT_BLUE_CARPET));
                stand(6, 3, BOOKSHELF);
                put(6, 3, 3, B.lantern(false));
            }
            case FEAST -> {
                chair(3, 5, WEST);
                chair(6, 5, EAST);
                fill(4, 1, 5, 5, 1, 5, finish);
                put(4, 2, 5, B.of(CAKE));
                put(5, 2, 5, B.of(WHITE_CARPET));
                put(6, 1, 3, B.of(MELON));
            }
            case TEA -> {
                fill(4, 1, 4, 5, 1, 4, B.slab(BAMBOO_MOSAIC_SLAB, false));
                put(4, 1, 5, B.of(GREEN_CARPET));
                put(5, 1, 5, B.of(WHITE_CARPET));
                put(6, 1, 5, B.of(COMPOSTER));
                put(6, 2, 5, keepsake);
            }
            case JOINER -> {
                fill(6, 1, 3, 6, 1, 5, B.log(STRIPPED_SPRUCE_LOG, org.bukkit.Axis.Z));
                put(6, 2, 4, B.slab(OAK_SLAB, false));
                put(3, 1, 4, keepsake);
                put(3, 1, 5, B.stairs(SPRUCE_STAIRS, facing(WEST), true));
            }
            case RADIO -> {
                stand(6, 3, NOTE_BLOCK);
                put(6, 3, 3, B.pane(IRON_BARS, false));
                fill(6, 1, 4, 6, 1, 5, finish);
                put(6, 2, 4, B.of(BLACK_CONCRETE));
                put(6, 2, 5, B.of(IRON_TRAPDOOR));
                chair(5, 4, WEST);
            }
            case ART -> {
                stand(3, 5, CHISELED_QUARTZ_BLOCK);
                put(3, 3, 5, B.stairs(QUARTZ_STAIRS, facing(EAST), false));
                stand(5, 4, WAXED_CHISELED_COPPER);
                stand(6, 5, POLISHED_BLACKSTONE_WALL);
            }
            case GUARD -> {
                fill(3, 1, 5, 4, 1, 5, B.of(MUD_BRICKS));
                put(3, 2, 5, B.pane(IRON_BARS, true));
                put(6, 1, 5, keepsake);
                stand(6, 3, HAY_BLOCK);
                put(6, 1, 4, B.of(CRAFTING_TABLE));
            }
            case TOYS -> {
                put(3, 1, 4, keepsake);
                put(3, 2, 4, B.of(BLUE_WOOL));
                put(4, 1, 4, B.of(RED_WOOL));
                put(4, 1, 5, B.of(WHITE_CARPET));
                put(5, 1, 5, B.of(RED_CARPET));
                chair(6, 4, EAST);
            }
            case POTTERY -> {
                put(4, 1, 5, B.of(POLISHED_TUFF_WALL));
                put(4, 2, 5, B.slab(BRICK_SLAB, false));
                stand(6, 3, WHITE_TERRACOTTA);
                stand(6, 4, RED_GLAZED_TERRACOTTA);
                put(6, 1, 5, keepsake);
            }
            case SEA -> {
                fill(3, 1, 4, 3, 1, 5, B.stairs(SPRUCE_STAIRS, facing(WEST), false));
                fill(5, 1, 4, 6, 1, 4, accent);
                fill(5, 2, 4, 6, 2, 4, B.of(LIGHT_BLUE_STAINED_GLASS));
                fill(5, 3, 4, 6, 3, 4, B.slab(SPRUCE_SLAB, false));
                put(5, 0, 5, keepsake);
            }
            case PRESS -> {
                chair(3, 4, WEST);
                put(4, 1, 4, keepsake);
                put(5, 1, 4, finish);
                put(5, 2, 4, B.of(WHITE_CARPET));
                chair(6, 4, EAST);
                fill(6, 1, 3, 6, 2, 3, B.of(BOOKSHELF));
            }
            case CHEF -> {
                fill(4, 1, 5, 6, 1, 5, keepsake);
                put(4, 2, 5, B.of(PUMPKIN));
                put(5, 2, 5, B.of(IRON_TRAPDOOR));
                put(6, 2, 5, B.of(CAKE));
                fill(5, 4, 5, 6, 4, 5, B.slab(POLISHED_ANDESITE_SLAB, true));
            }
            case HONEY -> {
                fill(3, 1, 4, 3, 1, 5, finish);
                put(3, 2, 5, keepsake);
                stand(6, 5, HONEYCOMB_BLOCK);
                put(6, 3, 5, B.slab(OAK_SLAB, false));
                fill(4, 1, 4, 5, 1, 4, B.of(YELLOW_CARPET));
            }
            case MUSIC -> {
                fill(3, 1, 4, 5, 1, 4, keepsake);
                put(3, 2, 4, B.of(BLACK_CONCRETE));
                put(4, 2, 4, B.of(WHITE_CARPET));
                put(5, 2, 4, B.of(BLACK_CONCRETE));
                chair(4, 5, SOUTH);
                fill(6, 1, 3, 6, 3, 3, B.of(PURPLE_WOOL));
            }
            case FOSSILS -> {
                stand(4, 4, BONE_BLOCK);
                put(4, 3, 4, B.of(QUARTZ_PILLAR));
                stand(6, 3, AMETHYST_BLOCK);
                stand(6, 5, CALCITE);
                put(6, 3, 5, B.of(PURPLE_STAINED_GLASS));
            }
            case ARCADE -> {
                for (int u : new int[]{3, 5}) {
                    put(u, 1, 4, keepsake);
                    put(u, 2, 4, B.of(u == 3 ? CYAN_STAINED_GLASS : MAGENTA_STAINED_GLASS));
                    put(u, 3, 4, B.slab(DEEPSLATE_TILE_SLAB, false));
                    put(u, 1, 5, B.stairs(POLISHED_BLACKSTONE_STAIRS, NORTH, false));
                }
            }
        }
    }

    // Keep the fridge, stove, tap and barrel on the west wall. An L-shaped route from
    // the door via (5,8), (4,8), (3,8) to the foot of the stairs stays walkable.
    private void kitchen() {
        fill(2, 1, 7, 4, 3, 7, finish);
        fill(6, 1, 7, 6, 3, 7, finish);
        fill(2, 4, 7, 6, 4, 7, accent);
        put(5, 3, 7, accent);
        fill(6, 1, 8, 6, 2, 9, B.AIR);
        fill(3, 0, 8, 6, 0, 9, B.of(POLISHED_DIORITE));
        fill(2, 3, 8, 2, 3, 10, B.slab(DARK_OAK_SLAB, true));
        switch (style.kitchen) {
            case HATCH -> {
                put(3, 1, 7, B.stairs(SPRUCE_STAIRS, SOUTH, true));
                fill(3, 2, 7, 3, 3, 7, B.AIR);
                fill(5, 1, 9, 6, 1, 9, B.slab(SPRUCE_SLAB, false));
                put(6, 1, 8, finish);
                put(6, 2, 8, B.lantern(false));
            }
            case PANTRY -> {
                fill(3, 2, 7, 3, 3, 7, B.pane(GRAY_STAINED_GLASS_PANE, true));
                fill(6, 1, 8, 6, 3, 8, accent);
                put(6, 1, 9, finish);
                put(6, 2, 9, B.of(MELON));
                put(4, 1, 9, B.of(COMPOSTER));
            }
            case ARCH -> {
                fill(3, 1, 7, 3, 3, 7, B.AIR);
                fill(3, 0, 7, 3, 0, 9, finish);
                put(6, 1, 8, B.stairs(QUARTZ_STAIRS, NORTH, true));
                put(6, 2, 8, B.of(WHITE_CARPET));
                chair(6, 9, SOUTH);
            }
            case BOOTH -> {
                fill(3, 1, 7, 3, 3, 7, accent);
                put(3, 2, 7, keepsake);
                chair(4, 9, WEST);
                put(5, 1, 9, finish);
                put(5, 2, 9, B.of(WHITE_CARPET));
                chair(6, 9, EAST);
                put(5, 4, 9, B.lantern(true));
            }
            case ISLAND -> {
                put(3, 2, 7, B.AIR);
                fill(4, 1, 9, 5, 1, 9, finish);
                put(4, 2, 9, B.of(IRON_TRAPDOOR));
                put(5, 2, 9, B.of(PUMPKIN));
                put(6, 1, 8, B.of(CRAFTING_TABLE));
            }
        }
    }

    // The bed, its entire bedside lane (u=3), chest and old fitted bookshelf are
    // outside the furniture zones. The bathroom's taps and supply barrel stay put.
    private void upstairs(boolean wing) {
        fill(3, 5, 3, 3, 5, 6, finish);
        fill(6, 5, 4, 7, 5, 6, B.of(SMOOTH_QUARTZ));
        fill(3, 5, 8, 7, 5, 8, finish);
        put(5, 5, 8, accent);
        fill(5, 6, 3, 5, 9, 6, finish);
        fill(4, 6, 7, 7, 8, 7, finish);
        fill(2, 9, 7, 8, 9, 7, accent);
        put(2, 6, 6, keepsake);
        fill(4, 6, 5, 4, 8, 6, B.AIR);
        fill(6, 6, 4, 6, 8, 6, B.AIR);
        put(6, 6, 6, B.stairs(QUARTZ_STAIRS, facing(WEST), false));
        put(6, 7, 6, B.slab(QUARTZ_SLAB, false));
        switch (style.suite) {
            case DRESSING -> {
                fill(4, 6, 5, 4, 8, 5, finish);
                fill(4, 6, 6, 4, 7, 6, B.open(SPRUCE_TRAPDOOR, facing(EAST), true));
                put(4, 8, 6, finish);
                fill(5, 7, 6, 5, 8, 6, B.of(LIGHT_GRAY_STAINED_GLASS));
                fill(6, 6, 4, 6, 8, 4, B.pane(LIGHT_BLUE_STAINED_GLASS_PANE, true));
            }
            case STUDY -> {
                put(4, 6, 5, B.stairs(DARK_OAK_STAIRS, facing(EAST), true));
                put(4, 7, 5, B.of(WHITE_CARPET));
                put(4, 6, 6, B.stairs(SPRUCE_STAIRS, SOUTH, false));
                fill(4, 8, 5, 4, 8, 6, B.slab(SPRUCE_SLAB, true));
                put(5, 7, 5, B.of(BOOKSHELF));
                put(6, 6, 4, B.stairs(QUARTZ_STAIRS, SOUTH, false));
                put(6, 8, 6, B.of(LIGHT_BLUE_STAINED_GLASS));
            }
            case ENSUITE -> {
                // A second passage links bedroom and washroom directly.
                fill(5, 6, 5, 5, 8, 5, B.AIR);
                fill(4, 5, 5, 6, 5, 5, accent);
                fill(4, 6, 6, 4, 7, 6, finish);
                put(4, 8, 6, B.slab(SPRUCE_SLAB, false));
                fill(6, 6, 4, 6, 8, 4, B.pane(WHITE_STAINED_GLASS_PANE, true));
            }
            case ALCOVE -> {
                // Recessed storage faces the landing. The shower returns into the room.
                fill(5, 6, 7, 5, 8, 7, B.AIR);
                put(5, 6, 7, B.slab(OAK_SLAB, false));
                put(5, 7, 6, keepsake);
                fill(4, 6, 5, 4, 6, 6, B.slab(OAK_SLAB, false));
                fill(4, 8, 5, 4, 8, 6, B.slab(OAK_SLAB, true));
                put(6, 6, 4, B.stairs(QUARTZ_STAIRS, facing(WEST), false));
                fill(6, 7, 4, 6, 8, 4, B.pane(LIGHT_BLUE_STAINED_GLASS_PANE, false));
            }
            case GALLERY -> {
                fill(5, 7, 4, 5, 8, 5, B.of(CYAN_STAINED_GLASS));
                fill(5, 7, 7, 6, 8, 7, B.pane(LIGHT_GRAY_STAINED_GLASS_PANE, true));
                put(5, 7, 6, keepsake);
                put(4, 6, 6, B.of(BOOKSHELF));
                put(4, 7, 6, B.lantern(false));
                put(6, 6, 4, B.of(SMOOTH_QUARTZ));
                put(6, 7, 4, B.of(LIGHT_BLUE_STAINED_GLASS));
            }
        }
        if (wing) {
            put(12, 6, 8, keepsake);
            put(12, 6, 9, finish);
            put(12, 8, 9, accent);
            fill(11, 5, 7, 11, 5, 9, finish);
        }
    }
}
