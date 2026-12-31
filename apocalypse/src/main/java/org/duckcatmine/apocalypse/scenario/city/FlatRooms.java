package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** V14. Each flat is four blocks wide, from the galley at v=1 to the headboard at v=13. */
final class FlatRooms {
    private enum Divider { ARCH, BOOKCASE, SCREEN, HATCH, WALL }

    private enum Plan {
        LIBRARY("Bibliothèque de poche", Material.DARK_OAK_PLANKS, Material.GREEN_TERRACOTTA, Divider.BOOKCASE),
        GARDEN("Jardin d’hiver", Material.BIRCH_PLANKS, Material.MOSSY_STONE_BRICKS, Divider.ARCH),
        TAILOR("Atelier de couture", Material.PALE_OAK_PLANKS, Material.PINK_TERRACOTTA, Divider.HATCH),
        CLINIC("Poste de secours", Material.SMOOTH_QUARTZ, Material.RED_CONCRETE, Divider.SCREEN),
        RADIO("Studio radio", Material.DEEPSLATE_TILES, Material.YELLOW_TERRACOTTA, Divider.WALL),
        DINER("Cantine de quartier", Material.POLISHED_ANDESITE, Material.RED_TERRACOTTA, Divider.HATCH),
        MAPS("Cartographe", Material.SPRUCE_PLANKS, Material.CYAN_TERRACOTTA, Divider.ARCH),
        REPAIR("Atelier de réparation", Material.STONE_BRICKS, Material.WAXED_EXPOSED_CUT_COPPER, Divider.WALL),
        SHELTER("Refuge barricadé", Material.CRACKED_STONE_BRICKS, Material.STRIPPED_DARK_OAK_LOG, Divider.HATCH),
        MUSIC("Salon de musique", Material.MANGROVE_PLANKS, Material.BLACK_TERRACOTTA, Divider.BOOKCASE),
        NURSERY("Chambre d’enfant", Material.CHERRY_PLANKS, Material.LIGHT_BLUE_CONCRETE, Divider.ARCH),
        DARKROOM("Laboratoire photo", Material.BLACK_CONCRETE, Material.RED_NETHER_BRICKS, Divider.WALL),
        PAINTER("Loft du peintre", Material.OAK_PLANKS, Material.BLUE_TERRACOTTA, Divider.ARCH),
        AQUARIUM("Aquarium à sec", Material.PRISMARINE_BRICKS, Material.DARK_PRISMARINE, Divider.SCREEN),
        DETECTIVE("Bureau d’enquête", Material.DARK_OAK_PLANKS, Material.BROWN_TERRACOTTA, Divider.BOOKCASE),
        GYM("Salle de sport", Material.BAMBOO_PLANKS, Material.BLACK_CONCRETE, Divider.SCREEN),
        POTTER("Atelier de poterie", Material.PACKED_MUD, Material.BRICKS, Divider.HATCH),
        TEA("Salon de thé", Material.BAMBOO_MOSAIC, Material.STRIPPED_SPRUCE_LOG, Divider.SCREEN),
        LAUNDRY("Laverie", Material.SMOOTH_STONE, Material.LIGHT_BLUE_TERRACOTTA, Divider.WALL),
        MOVING("Dernier départ", Material.SPRUCE_PLANKS, Material.MUD_BRICKS, Divider.ARCH);

        final String label;
        final Material floor, trim;
        final Divider divider;

        Plan(String label, Material floor, Material trim, Divider divider) {
            this.label = label;
            this.floor = floor;
            this.trim = trim;
            this.divider = divider;
        }
    }

    private static final Plan[] PLANS = Plan.values();
    private final Frame f;
    private final int y;
    private final boolean workshop;

    private FlatRooms(Frame f, int y, boolean workshop) {
        this.f = f;
        this.y = y;
        this.workshop = workshop;
    }

    static String name(int variant) {
        return PLANS[variant].label;
    }

    /** V15. Add one chair only in plans without a seat. Keep the alternate workshops intact. */
    static void seating(Placement p, Frame f, int level, boolean right, int variant) {
        if (workshop(p, level, right)) return;
        var flat = new FlatRooms(f.sub(right ? 10 : 1, 0, 4, 14), p.floorY() + 4 * level, false);
        switch (PLANS[variant]) {
            case REPAIR, LAUNDRY -> flat.seat(3, 5, Material.POLISHED_ANDESITE_STAIRS);
            case NURSERY -> flat.seat(0, 7, Material.CHERRY_STAIRS);
            case PAINTER, MOVING -> flat.seat(0, 7, Material.OAK_STAIRS);
            case GYM -> flat.seat(0, 6, Material.BAMBOO_STAIRS);
            case DARKROOM -> flat.seat(3, 6, Material.POLISHED_BLACKSTONE_STAIRS);
            case POTTER -> flat.seat(3, 5, Material.BRICK_STAIRS);
            case TEA -> flat.seat(0, 5, Material.BAMBOO_MOSAIC_STAIRS);
            default -> { }
        }
    }

    /** V16. Maintain the two central lanes, the entrance to the sleeping nook on
     * the left and the tradesman's worktop beside the television on the opposite wall. */
    static void salon(Placement p, Frame f, int level, boolean right, int variant) {
        var room = f.sub(right ? 10 : 1, 0, 4, 14);
        var plan = PLANS[variant];
        int y = p.floorY() + 1 + 4 * level;
        int desk = HomeInteriors.room(p.seed(), level, right).mirrored() ? 3 : 0;
        int seat = 3 - desk;
        var face = desk == 3 ? BlockFace.WEST : BlockFace.EAST;
        room.fill(seat, y, 5, seat, y + 1, 6, B.AIR);
        for (int v : new int[]{5,6}) room.decor(seat, y, v, "sofa", face.getOppositeFace());
        room.set(desk, y, 5, B.of(plan.floor));
        room.set(desk, y + 1, 5, B.AIR);
        room.decor(desk, y + 1, 5, "tv", face);
        if (!workshop(p, level, right)) {
            room.set(desk, y, 6, B.of(plan.trim));
            room.set(desk, y + 1, 6, B.of((variant & 1) == 0 ? Material.POTTED_FERN : Material.FLOWER_POT));
        }
        room.fill(3, y, 7, 3, y + 1, 7, B.AIR);
        room.decor(3, y, 7, "table", BlockFace.WEST);
        // The bedroom and shower now have independent approaches around the two taps.
        room.fill(0, y, 7, 0, y + 1, 8, B.AIR);
        room.set(0, y + 2, 8, B.of(plan.trim));
    }

    private static boolean workshop(Placement p, int level, boolean right) {
        return ApartmentStyles.style(p.seed()).ordinal() >= 4 && right == (((p.seed() ^ level) & 1) != 0);
    }

    static void furnish(Placement p, Frame f, int level, boolean right, int variant) {
        // ApartmentWings reserves the two furniture runs at v=5,6 on alternate sides.
        boolean workshop = workshop(p, level, right);
        var flat = new FlatRooms(f.sub(right ? 10 : 1, 0, 4, 14), p.floorY() + 4 * level, workshop);
        var plan = PLANS[variant];
        flat.fitOut(plan);
        flat.furniture(plan);
        flat.patina(HomeInteriors.room(p.seed(), level, right).state());
    }

    private void fitOut(Plan plan) {
        // Keep both centre lanes and the entire cross-aisle at v=4 open.
        for (int u : new int[]{0, 3}) {
            f.fill(u, y + 1, 3, u, y + 3, 3, B.AIR);
            f.fill(u, y + 1, workshop ? 7 : 5, u, y + 3, 7, B.AIR);
        }
        f.fill(1, y + 1, 5, 1, y + 1, 7, B.AIR); // V6 carpet
        var floor = B.of(plan.floor);
        var trim = B.of(plan.trim);
        f.fill(0, y, 4, 0, y, 13, floor);
        f.fill(3, y, 4, 3, y, 9, floor);
        f.fill(1, y, workshop ? 8 : 4, 2, y, 10, floor);
        f.fill(1, y, 11, 1, y, 13, floor);
        // Keep a solid backing for the bathroom tap. The wet-room stripe also marks the door.
        f.fill(2, y + 1, 13, 3, y + 1, 13, trim);
        f.fill(2, y + 2, 13, 3, y + 2, 13, B.of(Material.POLISHED_DIORITE));
        f.fill(2, y + 3, 10, 3, y + 3, 10, trim);
        f.fill(3, y + 1, 10, 3, y + 2, 10, floor);
        f.fill(1, y + 1, 8, 1, y + 2, 8, trim);
        f.fill(3, y + 1, 8, 3, y + 2, 8, trim);
        // Preserve the V13 lintel and both doors. A second way into the bedroom
        // is possible along the left wall when the resident left v=7 unfurnished.
        switch (plan.divider) {
            case ARCH -> {
                f.fill(0, y + 1, 8, 0, y + 2, 8, B.AIR);
                f.fill(0, y, 5, 0, y, 10, trim);
                f.set(0, y + 3, 8, B.stairs(Material.SPRUCE_STAIRS, BlockFace.EAST, true));
            }
            case BOOKCASE -> {
                f.fill(0, y + 1, 8, 1, y + 2, 8, B.of(Material.BOOKSHELF));
                if (!workshop) f.fill(0, y, 4, 3, y, 4, trim);
            }
            case SCREEN -> {
                f.fill(0, y + 1, 8, 0, y + 2, 8, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
                f.set(1, y + 2, 8, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
                f.fill(0, y + 3, 7, 1, y + 3, 7, trim);
            }
            case HATCH -> {
                f.set(0, y + 1, 8, B.slab(Material.SPRUCE_SLAB, true));
                f.set(0, y + 2, 8, B.AIR);
                f.fill(0, y, 3, 3, y, 3, trim);
            }
            case WALL -> {
                f.fill(0, y + 1, 8, 0, y + 2, 8, floor);
                f.fill(3, y, 2, 3, y, 7, trim);
                if (!workshop) f.fill(0, y + 3, 4, 3, y + 3, 4, B.log(Material.STRIPPED_SPRUCE_LOG, Axis.X));
            }
        }
    }

    private void patina(HomeInteriors.State state) {
        switch (state) {
            case INTACT -> f.set(1, y + 3, 3, B.lantern(true));
            case ABANDONED -> {
                f.set(0, y + 3, 2, B.COBWEB);
                f.set(3, y + 3, 9, B.COBWEB);
            }
            case OVERGROWN -> {
                f.set(0, y + 3, 2, B.leaves(Material.OAK_LEAVES));
                f.set(0, y + 3, 9, B.leaves(Material.AZALEA_LEAVES));
                f.set(0, y, 9, B.of(Material.MOSSY_COBBLESTONE));
            }
        }
    }

    private void put(int u, int h, int v, BlockData block) {
        if (workshop && (v == 5 || v == 6)) return;
        f.set(u, y + h, v, block);
    }

    private void stack(int u, int v, Material... blocks) {
        for (int i = 0; i < blocks.length; i++) {
            var material = blocks[i];
            var data = switch (material) {
                case LOOM, GRINDSTONE, STONECUTTER -> B.facing(material, u == 0 ? BlockFace.EAST : BlockFace.WEST);
                case AZALEA_LEAVES, FLOWERING_AZALEA_LEAVES -> B.leaves(material);
                default -> B.of(material);
            };
            put(u, i + 1, v, data);
        }
    }

    private void seat(int u, int v, Material stairs) {
        put(u, 1, v, B.stairs(stairs, u == 0 ? BlockFace.WEST : BlockFace.EAST, false));
    }

    private void bench(int u, Material shelf) {
        stack(u, 3, Material.CRAFTING_TABLE);
        put(u, 3, 3, B.slab(shelf, true));
    }

    /** Turn the worktop alongside the fridge, leaving an open bay next to the entrance. */
    private void galley(Material shelf) {
        stack(3, 2, Material.CRAFTING_TABLE);
        put(3, 3, 2, B.slab(shelf, true));
    }

    private void furniture(Plan plan) {
        switch (plan) {
            case LIBRARY -> {
                bench(3, Material.DARK_OAK_SLAB);
                stack(0, 3, Material.BOOKSHELF, Material.BOOKSHELF, Material.BOOKSHELF);
                stack(0, 5, Material.BOOKSHELF, Material.BOOKSHELF);
                seat(0, 6, Material.DARK_OAK_STAIRS);
                put(0, 3, 7, B.lantern(true));
                stack(3, 5, Material.CARTOGRAPHY_TABLE);
                stack(3, 7, Material.BOOKSHELF, Material.BOOKSHELF);
                stack(3, 9, Material.BOOKSHELF, Material.POTTED_FERN);
            }
            case GARDEN -> {
                bench(0, Material.BIRCH_SLAB);
                stack(3, 2, Material.MOSS_BLOCK, Material.POTTED_BAMBOO);
                stack(3, 3, Material.COMPOSTER);
                stack(0, 5, Material.ROOTED_DIRT, Material.AZALEA_LEAVES, Material.FLOWERING_AZALEA_LEAVES);
                stack(0, 6, Material.MOSS_BLOCK, Material.POTTED_FERN);
                seat(3, 6, Material.BIRCH_STAIRS);
                stack(3, 7, Material.ROOTED_DIRT, Material.FLOWERING_AZALEA_LEAVES);
                stack(3, 9, Material.MOSS_BLOCK, Material.POTTED_AZALEA_BUSH);
            }
            case TAILOR -> {
                bench(0, Material.PALE_OAK_SLAB);
                stack(3, 3, Material.LOOM);
                put(3, 3, 3, B.of(Material.CYAN_WOOL));
                stack(0, 5, Material.MAGENTA_WOOL, Material.PINK_WOOL);
                put(0, 1, 6, B.slab(Material.PALE_OAK_SLAB, true));
                put(0, 2, 6, B.of(Material.PINK_CARPET));
                stack(0, 7, Material.LOOM);
                seat(3, 5, Material.CHERRY_STAIRS);
                stack(3, 7, Material.CYAN_WOOL, Material.WHITE_WOOL, Material.PINK_WOOL);
                stack(3, 9, Material.CHERRY_PLANKS, Material.CYAN_CARPET);
            }
            case CLINIC -> {
                galley(Material.QUARTZ_SLAB);
                stack(0, 3, Material.WHITE_CONCRETE, Material.RED_CONCRETE, Material.WHITE_CONCRETE);
                // The cross is inlaid in the floor, out of the doorway.
                f.fill(0, y, 2, 2, y, 2, B.of(Material.RED_CONCRETE));
                f.fill(1, y, 1, 1, y, 3, B.of(Material.RED_CONCRETE));
                stack(0, 5, Material.WHITE_WOOL, Material.WHITE_CARPET);
                stack(0, 6, Material.WHITE_WOOL);
                stack(0, 7, Material.WHITE_CONCRETE, Material.LIGHT_BLUE_STAINED_GLASS);
                stack(3, 5, Material.QUARTZ_BRICKS, Material.LANTERN);
                seat(3, 7, Material.QUARTZ_STAIRS);
                stack(3, 9, Material.WHITE_CONCRETE, Material.POTTED_POPPY);
            }
            case RADIO -> {
                bench(0, Material.WAXED_CUT_COPPER_SLAB);
                stack(3, 2, Material.NOTE_BLOCK);
                stack(3, 3, Material.BLACK_WOOL, Material.WAXED_COPPER_GRATE, Material.BLACK_WOOL);
                seat(0, 5, Material.POLISHED_BLACKSTONE_STAIRS);
                stack(0, 7, Material.NOTE_BLOCK, Material.BLACK_WOOL);
                stack(3, 5, Material.NOTE_BLOCK, Material.GREEN_STAINED_GLASS);
                stack(3, 6, Material.POLISHED_BLACKSTONE, Material.LIME_CARPET);
                stack(3, 7, Material.NOTE_BLOCK, Material.WAXED_EXPOSED_COPPER_GRATE, Material.NOTE_BLOCK);
                stack(3, 9, Material.NOTE_BLOCK, Material.LANTERN);
            }
            case DINER -> {
                bench(3, Material.BRICK_SLAB);
                stack(3, 2, Material.SMOOTH_QUARTZ, Material.FLOWER_POT);
                seat(0, 3, Material.RED_NETHER_BRICK_STAIRS);
                put(0, 1, 5, B.stairs(Material.RED_NETHER_BRICK_STAIRS, BlockFace.NORTH, false));
                put(0, 1, 6, B.slab(Material.QUARTZ_SLAB, true));
                put(0, 2, 6, B.of(Material.FLOWER_POT));
                put(0, 1, 7, B.stairs(Material.RED_NETHER_BRICK_STAIRS, BlockFace.SOUTH, false));
                stack(3, 5, Material.BRICKS);
                stack(3, 6, Material.SMOOTH_QUARTZ, Material.RED_CARPET);
                stack(3, 7, Material.BRICKS, Material.POTTED_RED_TULIP);
                stack(3, 9, Material.BRICKS, Material.FLOWER_POT);
            }
            case MAPS -> {
                bench(0, Material.SPRUCE_SLAB);
                stack(3, 3, Material.CARTOGRAPHY_TABLE);
                stack(0, 5, Material.CARTOGRAPHY_TABLE, Material.WHITE_CARPET);
                seat(0, 6, Material.SPRUCE_STAIRS);
                stack(3, 5, Material.BOOKSHELF, Material.BOOKSHELF);
                stack(3, 7, Material.CARTOGRAPHY_TABLE, Material.LANTERN);
                stack(3, 9, Material.SPRUCE_PLANKS, Material.POTTED_CACTUS);
                f.fill(1, y, 1, 1, y, 3, B.of(Material.CYAN_TERRACOTTA));
                f.fill(2, y, 3, 3, y, 3, B.of(Material.CYAN_TERRACOTTA));
            }
            case REPAIR -> {
                bench(3, Material.POLISHED_ANDESITE_SLAB);
                stack(3, 2, Material.GRINDSTONE);
                stack(0, 3, Material.SMITHING_TABLE, Material.WAXED_COPPER_GRATE);
                stack(0, 5, Material.WAXED_EXPOSED_CUT_COPPER, Material.GRINDSTONE);
                stack(0, 6, Material.STONECUTTER);
                stack(3, 6, Material.POLISHED_ANDESITE);
                stack(3, 7, Material.SMITHING_TABLE, Material.WAXED_WEATHERED_COPPER_GRATE);
                stack(3, 9, Material.WAXED_CUT_COPPER, Material.GRINDSTONE);
            }
            case SHELTER -> {
                bench(0, Material.DARK_OAK_SLAB);
                stack(3, 3, Material.MUD_BRICKS, Material.SPRUCE_PLANKS, Material.CRACKED_STONE_BRICKS);
                stack(0, 5, Material.MUD_BRICKS, Material.STRIPPED_DARK_OAK_LOG);
                put(0, 1, 6, B.slab(Material.MUD_BRICK_SLAB, false));
                stack(0, 7, Material.MUD_BRICKS);
                stack(3, 5, Material.COARSE_DIRT, Material.MUD_BRICKS);
                seat(3, 6, Material.SPRUCE_STAIRS);
                stack(3, 7, Material.FLETCHING_TABLE, Material.LANTERN);
                stack(3, 9, Material.STRIPPED_SPRUCE_LOG, Material.POTTED_DEAD_BUSH);
                put(0, 2, 8, B.pane(Material.IRON_BARS, true));
            }
            case MUSIC -> {
                galley(Material.MANGROVE_SLAB);
                stack(0, 3, Material.NOTE_BLOCK, Material.NOTE_BLOCK);
                // A spinet and a bench along the opposite wall.
                for (int v = 5; v <= 7; v++) {
                    stack(3, v, Material.NOTE_BLOCK);
                    put(3, 2, v, B.slab(Material.QUARTZ_SLAB, false));
                }
                stack(0, 5, Material.DARK_OAK_PLANKS, Material.POTTED_POPPY);
                put(0, 1, 6, B.slab(Material.MANGROVE_SLAB, false));
                seat(0, 7, Material.MANGROVE_STAIRS);
                stack(3, 9, Material.NOTE_BLOCK, Material.BLACK_CARPET);
            }
            case NURSERY -> {
                bench(0, Material.CHERRY_SLAB);
                seat(3, 3, Material.CHERRY_STAIRS);
                stack(0, 5, Material.PINK_WOOL, Material.LIGHT_BLUE_WOOL, Material.YELLOW_WOOL);
                put(0, 1, 6, B.slab(Material.CHERRY_SLAB, false));
                stack(3, 5, Material.BOOKSHELF);
                stack(3, 7, Material.YELLOW_WOOL, Material.PINK_WOOL);
                stack(3, 9, Material.BOOKSHELF, Material.POTTED_DANDELION);
                f.fill(0, y + 3, 11, 1, y + 3, 11, B.slab(Material.CHERRY_SLAB, true));
                f.set(0, y, 11, B.of(Material.PINK_WOOL));
                f.set(1, y, 12, B.of(Material.LIGHT_BLUE_WOOL));
                f.set(1, y, 11, B.of(Material.YELLOW_WOOL));
            }
            case DARKROOM -> {
                galley(Material.POLISHED_BLACKSTONE_SLAB);
                stack(0, 3, Material.BLACK_WOOL, Material.RED_STAINED_GLASS, Material.BLACK_WOOL);
                stack(0, 5, Material.POLISHED_BLACKSTONE, Material.GRAY_CARPET);
                stack(0, 6, Material.POLISHED_BLACKSTONE, Material.WHITE_CARPET);
                stack(0, 7, Material.POLISHED_BLACKSTONE, Material.BLACK_CARPET);
                put(0, 3, 6, B.of(Material.BLACK_CONCRETE));
                stack(3, 5, Material.BLACK_CONCRETE, Material.BLACK_WOOL);
                stack(3, 7, Material.RED_STAINED_GLASS, Material.OCHRE_FROGLIGHT, Material.RED_STAINED_GLASS);
                stack(3, 9, Material.BLACK_WOOL, Material.RED_CARPET);
            }
            case PAINTER -> {
                bench(3, Material.OAK_SLAB);
                stack(0, 3, Material.YELLOW_TERRACOTTA, Material.POTTED_BLUE_ORCHID);
                stack(0, 5, Material.STRIPPED_BIRCH_LOG, Material.WHITE_WOOL, Material.BLUE_WOOL);
                stack(0, 6, Material.STRIPPED_BIRCH_LOG, Material.WHITE_WOOL);
                stack(3, 5, Material.OAK_PLANKS, Material.FLOWER_POT);
                put(3, 1, 6, B.slab(Material.OAK_SLAB, false));
                stack(3, 7, Material.RED_TERRACOTTA, Material.YELLOW_TERRACOTTA, Material.BLUE_TERRACOTTA);
                stack(3, 9, Material.OAK_PLANKS, Material.POTTED_RED_TULIP);
            }
            case AQUARIUM -> {
                bench(0, Material.DARK_PRISMARINE_SLAB);
                stack(3, 3, Material.DARK_PRISMARINE, Material.DEAD_BRAIN_CORAL_BLOCK);
                stack(0, 5, Material.PRISMARINE, Material.DEAD_TUBE_CORAL_BLOCK);
                stack(0, 6, Material.PRISMARINE, Material.CYAN_STAINED_GLASS);
                stack(0, 7, Material.PRISMARINE, Material.DEAD_FIRE_CORAL_BLOCK);
                seat(3, 5, Material.PRISMARINE_BRICK_STAIRS);
                seat(3, 6, Material.PRISMARINE_BRICK_STAIRS);
                stack(3, 7, Material.DARK_PRISMARINE, Material.SEA_LANTERN);
                stack(3, 9, Material.DARK_PRISMARINE, Material.POTTED_DEAD_BUSH);
            }
            case DETECTIVE -> {
                galley(Material.SPRUCE_SLAB);
                stack(0, 3, Material.BOOKSHELF, Material.BOOKSHELF);
                stack(3, 5, Material.BOOKSHELF, Material.BOOKSHELF, Material.BOOKSHELF);
                stack(3, 6, Material.CARTOGRAPHY_TABLE, Material.WHITE_CARPET);
                stack(3, 7, Material.DARK_OAK_PLANKS, Material.LANTERN);
                seat(0, 5, Material.DARK_OAK_STAIRS);
                seat(0, 7, Material.DARK_OAK_STAIRS);
                stack(3, 9, Material.CARTOGRAPHY_TABLE, Material.WHITE_CARPET);
            }
            case GYM -> {
                bench(0, Material.BAMBOO_SLAB);
                stack(3, 3, Material.BLACK_WOOL, Material.RED_WOOL, Material.BLACK_WOOL);
                // Punching bag hung above the floor; open wall opposite the exercise bench.
                put(0, 3, 5, B.of(Material.BLACK_WOOL));
                put(0, 2, 5, B.of(Material.RED_WOOL));
                stack(0, 7, Material.POLISHED_BASALT, Material.POLISHED_BLACKSTONE);
                put(3, 1, 5, B.slab(Material.POLISHED_BLACKSTONE_SLAB, false));
                put(3, 1, 6, B.slab(Material.POLISHED_BLACKSTONE_SLAB, false));
                stack(3, 7, Material.POLISHED_BASALT, Material.POLISHED_BLACKSTONE);
                stack(3, 9, Material.BAMBOO_PLANKS, Material.WHITE_CARPET);
            }
            case POTTER -> {
                bench(3, Material.BRICK_SLAB);
                stack(3, 2, Material.CLAY);
                stack(0, 3, Material.BRICKS, Material.FLOWER_POT);
                stack(0, 5, Material.STONECUTTER);
                stack(0, 6, Material.CLAY, Material.TERRACOTTA);
                stack(0, 7, Material.BRICKS, Material.FLOWER_POT);
                stack(3, 6, Material.BRICKS, Material.POTTED_CACTUS);
                stack(3, 7, Material.TERRACOTTA, Material.ORANGE_GLAZED_TERRACOTTA);
                stack(3, 9, Material.BRICKS, Material.POTTED_BROWN_MUSHROOM);
            }
            case TEA -> {
                bench(0, Material.BAMBOO_MOSAIC_SLAB);
                stack(3, 2, Material.BAMBOO_MOSAIC, Material.POTTED_BAMBOO);
                stack(3, 3, Material.BAMBOO_MOSAIC, Material.FLOWER_POT);
                put(0, 1, 5, B.slab(Material.BAMBOO_MOSAIC_SLAB, false));
                put(0, 1, 6, B.slab(Material.SPRUCE_SLAB, true));
                put(0, 2, 6, B.of(Material.FLOWER_POT));
                put(0, 1, 7, B.slab(Material.BAMBOO_MOSAIC_SLAB, false));
                stack(3, 5, Material.SPRUCE_PLANKS, Material.POTTED_BAMBOO);
                stack(3, 7, Material.MOSS_BLOCK, Material.AZALEA_LEAVES);
                stack(3, 9, Material.BAMBOO_MOSAIC, Material.POTTED_WHITE_TULIP);
            }
            case LAUNDRY -> {
                bench(3, Material.SMOOTH_STONE_SLAB);
                stack(0, 3, Material.WHITE_CONCRETE, Material.LIGHT_BLUE_WOOL);
                // Portholes, folded linen and a long ironing board.
                stack(0, 5, Material.WHITE_CONCRETE, Material.GRAY_STAINED_GLASS, Material.WHITE_CONCRETE);
                stack(0, 6, Material.WHITE_CONCRETE, Material.CYAN_CARPET);
                stack(0, 7, Material.WHITE_CONCRETE, Material.GRAY_STAINED_GLASS, Material.WHITE_CONCRETE);
                put(3, 1, 5, B.slab(Material.SMOOTH_STONE_SLAB, true));
                put(3, 1, 6, B.slab(Material.SMOOTH_STONE_SLAB, true));
                put(3, 2, 6, B.of(Material.WHITE_CARPET));
                stack(3, 7, Material.LOOM, Material.LIGHT_BLUE_CARPET);
                stack(3, 9, Material.WHITE_WOOL, Material.LIGHT_BLUE_WOOL);
            }
            case MOVING -> {
                bench(0, Material.SPRUCE_SLAB);
                stack(3, 2, Material.STRIPPED_OAK_WOOD);
                stack(3, 3, Material.STRIPPED_BIRCH_WOOD, Material.STRIPPED_OAK_WOOD);
                stack(0, 5, Material.STRIPPED_BIRCH_WOOD, Material.STRIPPED_SPRUCE_WOOD, Material.COBWEB);
                put(3, 1, 6, B.stairs(Material.SPRUCE_STAIRS, BlockFace.NORTH, true));
                stack(3, 7, Material.STRIPPED_SPRUCE_WOOD, Material.STRIPPED_OAK_WOOD);
                stack(3, 9, Material.STRIPPED_OAK_WOOD, Material.AIR);
            }
        }
    }
}
