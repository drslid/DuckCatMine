package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Furnish the procedural homes without drawing from the façade, loot or roof random streams. */
final class HomeInteriors {
    private HomeInteriors() {}

    enum Resident { READER, TAILOR, GARDENER, MECHANIC, MUSICIAN, MASON }
    enum State { INTACT, ABANDONED, OVERGROWN }
    record Room(Resident resident, State state, boolean mirrored, boolean darkWood) {}

    static Room room(long seed, int level, boolean right) {
        long h = CityLayout.mix(seed, level, 0x484f4d45L);
        Resident[] residents = Resident.values();
        int index = Math.floorMod(h, residents.length);
        if (right) {
            // Different neighbours across the landing, even at the same address.
            h = CityLayout.mix(h, level, 1);
            index = (index + 1 + Math.floorMod(h, residents.length - 1)) % residents.length;
        }
        State state = switch ((int) (h >>> 24 & 3)) {
            case 0 -> State.INTACT;
            case 1 -> State.OVERGROWN;
            default -> State.ABANDONED;
        };
        return new Room(residents[index], state, (h & 0x100) != 0, (h & 0x200) != 0);
    }

    static boolean supports(Placement p) {
        return switch (p.kind()) {
            case APARTMENT -> p.width() == 15 && p.depth() == 15;
            case HOUSE_SMALL, HOUSE_LARGE -> p.width() >= 12 && p.depth() >= 15;
            default -> false;
        };
    }

    static void furnish(Placement p, Frame f) {
        if (p.kind() == Kind.APARTMENT) {
            int floors = Homes.storeys(p.seed());
            for (int level = 0; level < floors; level++) {
                int y = p.floorY() + level * 4 + 1;
                apartment(f, 1, y, room(p.seed(), level, false));
                apartment(f, 10, y, room(p.seed(), level, true));
            }
        } else {
            terrace(f, p.floorY() + 1, p.kind() == Kind.HOUSE_LARGE, room(p.seed(), 0, false));
        }
    }

    private static void apartment(Frame f, int x, int y, Room room) {
        // Leave the entire entrance row (v=4), the galley aisle and both bedroom doors clear.
        f.fill(x, y - 1, 1, x + 3, y - 1, 3, B.of(Material.POLISHED_DIORITE));
        f.fill(x, y - 1, 4, x + 3, y - 1, 9, B.of(room.darkWood ? Material.SPRUCE_PLANKS : Material.BIRCH_PLANKS));
        f.fill(x + 2, y - 1, 11, x + 3, y - 1, 13, B.of(Material.SMOOTH_QUARTZ));
        int end = room.mirrored ? x + 3 : x;
        f.set(end, y, 3, B.of(Material.CRAFTING_TABLE));
        f.set(end, y + 2, 3, B.slab(Material.SPRUCE_SLAB, true));

        // Replace the former two chairs, table and floating screen only inside the lounge.
        f.fill(x, y, 5, x + 3, y + 1, 7, B.AIR);
        lounge(f, x, y, 5, room);

        // Tiled wet room with privacy screen, plus a recessed wardrobe off the bedroom.
        f.fill(x + 2, y, 13, x + 3, y + 2, 13, B.of(Material.LIGHT_BLUE_TERRACOTTA));
        f.set(x + 2, y + 1, 12, B.facing(Material.TRIPWIRE_HOOK, BlockFace.NORTH));
        wardrobe(f, x, y, room, false);
        f.set(x + 1, y + 2, 13, B.slab(Material.SPRUCE_SLAB, true));
    }

    // The jamb separates the bathroom from the path to the bed. The cabinet faces the corridor.
    // Keep the five original furniture blocks reproducible for already generated rooms.
    static void wardrobe(Frame f, int x, int y, Room room, boolean legacy) {
        int post = legacy ? x : x + 1, depth = legacy ? 9 : 10;
        int cabinet = legacy ? x : x + 3, wall = legacy ? 10 : 9;
        f.fill(post, y, depth, post, y + 2, depth, B.of(Material.STRIPPED_SPRUCE_LOG));
        f.set(cabinet, y, wall, B.of(Material.DARK_OAK_PLANKS));
        f.set(cabinet, y + 1, wall, B.of(room.state == State.INTACT ? Material.POTTED_POPPY : Material.FLOWER_POT));
    }

    private static void terrace(Frame f, int y, boolean tall, Room room) {
        int w = f.width(), d = f.depth(), partition = d / 2;
        // A dining nook beside the kitchen, well away from the basement stairwell at v=d-6.
        f.fill(1, y - 1, 1, 4, y - 1, 3, B.of(Material.POLISHED_DIORITE));
        f.fill(3, y, 2, 4, y, 2, B.slab(Material.OAK_SLAB, true));
        f.fill(3, y, 1, 4, y, 1, B.stairs(Material.OAK_STAIRS, BlockFace.NORTH, false));
        f.set(4, y + 1, 2, B.of(Material.FLOWER_POT));

        if (tall) f.fill(1, y, partition, 2, y, partition, B.AIR);
        else f.fill(w - 3, y, partition - 1, w - 2, y, partition - 1, B.AIR);
        lounge(f, 1, y, 4, room);
        // Keep both flights and the centre aisle clear. A coat rack screens the front door.
        f.fill(w - 5, y, 2, w - 5, y + 2, 3, B.of(Material.STRIPPED_DARK_OAK_LOG));
        f.set(w - 5, y + 1, 1, B.facing(Material.TRIPWIRE_HOOK, BlockFace.NORTH));
        f.set(w - 5, y, 1, B.slab(Material.SPRUCE_SLAB, false));
        if (tall) {
            f.fill(1, y + 3, 1, 2, y + 3, 3, B.of(Material.POLISHED_DIORITE));
            f.fill(1, y + 4, partition + 1, 1, y + 6, partition + 2, B.of(Material.BOOKSHELF));
            f.fill(w - 4, y + 4, d - 2, w - 2, y + 4, d - 2, B.of(Material.DARK_OAK_PLANKS));
            f.set(w - 3, y + 5, d - 2, B.of(Material.POTTED_FERN));
            f.set(w - 2, y + 4, d - 3, B.stairs(Material.SPRUCE_STAIRS, BlockFace.NORTH, false));
        } else {
            // Move the low pendant off the pillow and leave two air blocks above either bed half.
            f.set(w - 2, y + 2, d - 2, B.AIR);
            f.set(w - 4, y + 2, d - 3, B.lantern(true));
            // Partition the washroom from the entrance. The barrel remains accessible via v=3.
            f.fill(w - 4, y, 1, w - 4, y + 2, 3, B.of(Material.WHITE_TERRACOTTA));
            f.fill(w - 3, y, 4, w - 3, y + 2, 4, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
            f.set(w - 3, y, 1, B.stairs(Material.QUARTZ_STAIRS, BlockFace.NORTH, false));
            f.fill(w - 4, y, d - 2, w - 3, y, d - 2, B.of(Material.DARK_OAK_PLANKS));
        }
    }

    /** Two furniture runs along the edges of a 4×3 room. The centre stays walkable. */
    private static void lounge(Frame f, int x, int y, int v, Room room) {
        int desk = room.mirrored ? x + 3 : x, seat = room.mirrored ? x : x + 3;
        BlockFace facing = room.mirrored ? BlockFace.WEST : BlockFace.EAST;
        var chair = B.stairs(room.darkWood ? Material.DARK_OAK_STAIRS : Material.OAK_STAIRS, facing, false);
        var shelf = B.slab(room.darkWood ? Material.SPRUCE_SLAB : Material.OAK_SLAB, true);
        f.set(seat, y, v, chair);
        f.set(desk, y, v + 2, B.of(Material.SPRUCE_PLANKS));
        f.set(desk, y + 2, v + 1, shelf);
        switch (room.resident) {
            case READER -> {
                f.fill(desk, y, v, desk, y + 2, v, B.of(Material.BOOKSHELF));
                f.set(desk, y, v + 1, B.of(Material.CARTOGRAPHY_TABLE));
                f.set(seat, y, v + 1, chair);
            }
            case TAILOR -> {
                f.set(desk, y, v, B.facing(Material.LOOM, facing));
                f.set(desk, y, v + 1, shelf);
                f.set(desk, y + 1, v + 1, B.of(Material.PINK_CARPET));
                f.set(seat, y, v + 2, B.of(Material.CYAN_WOOL));
                f.set(seat, y + 1, v + 2, B.of(Material.PINK_WOOL));
            }
            case GARDENER -> {
                f.set(desk, y, v, B.of(Material.COMPOSTER));
                f.set(desk, y, v + 1, B.of(Material.MOSS_BLOCK));
                f.set(desk, y + 1, v + 1, B.of(Material.POTTED_FERN));
                f.set(seat, y, v + 2, B.of(Material.ROOTED_DIRT));
                f.set(seat, y + 1, v + 2, B.leaves(Material.AZALEA_LEAVES));
            }
            case MECHANIC -> {
                f.set(desk, y, v, B.facing(Material.GRINDSTONE, facing));
                f.set(desk, y, v + 1, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
                f.set(seat, y, v + 2, B.of(Material.CAULDRON));
            }
            case MUSICIAN -> {
                f.fill(desk, y, v, desk, y, v + 1, B.of(Material.DARK_OAK_PLANKS));
                f.set(desk, y + 1, v, B.of(Material.NOTE_BLOCK));
                f.set(desk, y + 1, v + 1, B.of(Material.BLACK_CONCRETE));
                f.set(seat, y, v + 1, chair);
            }
            case MASON -> {
                f.set(desk, y, v, B.facing(Material.STONECUTTER, facing));
                f.set(desk, y, v + 1, B.of(Material.BRICKS));
                f.set(seat, y, v + 2, B.slab(Material.BRICK_SLAB, false));
            }
        }
        switch (room.state) {
            case INTACT -> {
                f.set(desk, y + 1, v + 2, B.lantern(false));
                f.fill(x + 1, y, v, x + 1, y, v + 2, B.of(room.darkWood ? Material.RED_CARPET : Material.CYAN_CARPET));
            }
            case ABANDONED -> {
                f.set(desk, y + 1, v + 2, B.of(Material.POTTED_DEAD_BUSH));
                f.set(seat, y + 2, v, B.COBWEB);
                f.set(x + 1, y, v + 1, B.of(Material.GRAY_CARPET));
            }
            case OVERGROWN -> {
                f.set(desk, y + 1, v + 2, B.of(Material.POTTED_FERN));
                f.set(desk, y + 2, v + 2, B.leaves(Material.OAK_LEAVES));
                f.fill(x + 1, y, v + 1, x + 1, y, v + 2, B.of(Material.MOSS_CARPET));
            }
        }
    }
}
