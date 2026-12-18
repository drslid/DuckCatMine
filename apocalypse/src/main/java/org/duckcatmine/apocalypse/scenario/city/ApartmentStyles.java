package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Dress existing flats without advancing the furniture or window draws. */
final class ApartmentStyles {
    private ApartmentStyles() {}

    enum Style {
        MANSARD(Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE, Material.POLISHED_ANDESITE,
                Material.DARK_OAK_PLANKS, Material.DARK_OAK_SLAB),
        GARDEN(Material.GREEN_TERRACOTTA, Material.STRIPPED_BIRCH_LOG, Material.BIRCH_PLANKS,
                Material.MOSS_BLOCK, Material.BIRCH_SLAB),
        LOFT(Material.BRICKS, Material.POLISHED_DEEPSLATE, Material.WAXED_EXPOSED_CUT_COPPER,
                Material.WAXED_WEATHERED_CUT_COPPER, Material.WAXED_EXPOSED_CUT_COPPER_SLAB),
        MODERN(Material.WHITE_CONCRETE, Material.GRAY_CONCRETE, Material.SMOOTH_QUARTZ,
                Material.ORANGE_TERRACOTTA, Material.SMOOTH_QUARTZ_SLAB),
        RIALTO(Material.BLACK_TERRACOTTA, Material.POLISHED_BLACKSTONE, Material.CUT_SANDSTONE,
                Material.RED_TERRACOTTA, Material.POLISHED_BLACKSTONE_SLAB),
        ARCADES(Material.YELLOW_TERRACOTTA, Material.SMOOTH_SANDSTONE, Material.RED_TERRACOTTA,
                Material.DARK_PRISMARINE, Material.BRICK_SLAB),
        GABLES(Material.CALCITE, Material.STRIPPED_DARK_OAK_LOG, Material.DARK_OAK_PLANKS,
                Material.STRIPPED_SPRUCE_LOG, Material.SPRUCE_SLAB),
        BEACON(Material.WHITE_CONCRETE, Material.BLUE_TERRACOTTA, Material.PRISMARINE_BRICKS,
                Material.RED_CONCRETE, Material.WARPED_SLAB),
        RELAY(Material.ANDESITE, Material.GRAY_CONCRETE, Material.SMOOTH_STONE,
                Material.YELLOW_CONCRETE, Material.POLISHED_ANDESITE_SLAB);

        final Material wall, pillar, cornice, accent, shelf;

        Style(Material wall, Material pillar, Material cornice, Material accent, Material shelf) {
            this.wall = wall;
            this.pillar = pillar;
            this.cornice = cornice;
            this.accent = accent;
            this.shelf = shelf;
        }
    }

    static Style style(long seed) {
        return style(seed, Structures.CURRENT);
    }

    static Style style(long seed, int revision) {
        // For four plots out of nine on average, keep the exact building that was there in V10.
        int pick = Math.floorMod(CityLayout.mix(seed, 0x464143414445L, 13), 9);
        if (revision < 13 || pick < 4) pick = Math.floorMod(CityLayout.mix(seed, 0x464143414445L, 10), 4);
        return Style.values()[pick];
    }

    static boolean supports(Placement p) {
        return ApartmentCellar.supports(p);
    }

    static void render(Placement p, Frame f) {
        render(p, f, Structures.CURRENT);
    }

    static void render(Placement p, Frame f, int revision) {
        if (!supports(p)) return;
        var style = style(p.seed(), revision);
        int floors = Homes.storeys(p.seed());
        for (int level = 0; level < floors; level++) {
            int floor = p.floorY() + level * 4;
            // Homes leaves the first five bays of the extra storeys burned through.
            boolean damaged = (p.seed() & 3) == 1 && level >= floors - 3;
            facade(f, floor, level, style, damaged);
            rooms(f, floor, level, style);
            if (style.ordinal() >= 4) ApartmentWings.furnish(f, floor, level, style, p.seed());
        }
        // Keep the entire bridge cross and the last stair clear. The camp starts
        // at v=2 on the right, the water tower and machinery at v=3 on the left.
        int roof = RoofRoutes.roof(p);
        switch (style) {
            case MANSARD -> mansard(f, roof);
            case GARDEN -> garden(f, roof);
            case LOFT -> loft(f, roof);
            case MODERN -> modern(f, roof);
            case RIALTO -> ApartmentWings.cinema(f, roof);
            case ARCADES -> ApartmentWings.patio(f, roof);
            case GABLES -> ApartmentWings.luthier(f, roof);
            case BEACON -> ApartmentWings.lighthouse(f, roof);
            case RELAY -> ApartmentWings.relay(f, roof);
        }
        // The tent is closed at the back. Enter under the right wing from the centre lane.
        if (RoofRoutes.camp(p.seed())) f.fill(9, roof + 1, 1, 11, roof + 2, 1, B.AIR);
        else if (style.ordinal() >= 4) ApartmentWings.annex(f, roof, style);
    }

    /** A run along all four elevations, omitting the scorched section on the street side. */
    private static void band(Frame f, int y, int a, int b, BlockData block, boolean damaged) {
        if (!damaged || b > 5) f.fill(damaged ? Math.max(a, 6) : a, y, 0, b, y, 0, block);
        f.fill(a, y, 14, b, y, 14, block);
        for (int x : new int[]{0, 14}) f.fill(x, y, a, x, y, b, block);
    }

    private static void facade(Frame f, int y, int level, Style style, boolean damaged) {
        var wall = B.of(style.wall);
        var pillar = B.of(style.pillar);
        var accent = B.of(style.accent);
        // Keep the plinth, glazed front door and every even-numbered opening at eye height.
        if (level > 0) band(f, y + 1, 1, 13, wall, damaged);
        for (int i = 1; i < 14; i += 2) {
            if (i == 7 && level == 0) continue;
            band(f, y + 2, i, i, i % 4 == 1 ? pillar : wall, damaged);
        }
        band(f, y + 3, 1, 13, wall, false);
        Structures.walls(f, 15, 15, y + 4, y + 4, B.of(style.cornice));
        Structures.corners(f, 15, 15, y + 1, y + 3, pillar);
        switch (style) {
            case MANSARD -> {
                var keystone = B.of(Material.CHISELED_SANDSTONE);
                for (int i = 2; i <= 12; i += 2) band(f, y + 3, i, i, keystone, false);
                for (int i : new int[]{3, 11}) band(f, y + 2, i, i, accent, damaged);
                if (level > 0) band(f, y + 1, 6, 8, B.of(Material.STONE_BRICKS), false);
            }
            case GARDEN -> {
                // Stagger the planted bays. Persistent leaves cannot spread down over the windows.
                var leaves = B.leaves(level % 2 == 0 ? Material.FLOWERING_AZALEA_LEAVES : Material.AZALEA_LEAVES);
                for (int start : new int[]{1, 9}) {
                    int x = start + (level & 1) * 2;
                    band(f, y + 3, x, x + 2, leaves, false);
                    band(f, y + 4, x, x + 2, accent, false);
                }
            }
            case LOFT -> {
                var glass = B.of(Material.GRAY_STAINED_GLASS);
                for (int i : new int[]{2, 6, 10}) band(f, y + 3, i, i + 2, glass, false);
                for (int i : new int[]{1, 5, 9, 13}) {
                    band(f, y + 3, i, i, pillar, false);
                    band(f, y + 4, i, i, accent, false);
                }
            }
            case MODERN -> {
                band(f, y + 3, 1, 13, B.of(Material.LIGHT_BLUE_STAINED_GLASS), false);
                int fin = (level / 2) % 2 == 0 ? 5 : 9;
                for (int h = 1; h <= 4; h++) band(f, y + h, fin, fin, accent, damaged && h <= 2);
                if (level > 0) band(f, y + 1, 6, 8, pillar, false);
            }
            case RIALTO -> {
                for (int i : new int[]{3, 5, 9, 11}) {
                    band(f, y + 3, i, i, B.of(Material.YELLOW_STAINED_GLASS), false);
                    band(f, y + 4, i, i, B.of(Material.CHISELED_SANDSTONE), false);
                }
                if (level > 0) band(f, y + 1, 5, 9, accent, damaged);
            }
            case ARCADES -> {
                for (int i : new int[]{2, 6, 10}) {
                    band(f, y + 3, i, i + 2, pillar, false);
                    band(f, y + 4, i + 1, i + 1, accent, false);
                }
                if (level > 0) band(f, y + 1, 1, 13, B.of(Material.CUT_SANDSTONE), damaged);
            }
            case GABLES -> {
                // Offset scarf joints on alternate timber courses.
                for (int i = 1; i < 14; i += 4) band(f, y + 3, i, i, pillar, false);
                for (int i = 2; i < 14; i += 4) {
                    int brace = (level & 1) == 0 ? i : i + 2;
                    band(f, y + 3, brace, brace, accent, false);
                    if (level > 0) band(f, y + 1, brace, brace, accent, damaged);
                }
            }
            case BEACON -> {
                band(f, y + 3, 1, 13, B.of(Material.CYAN_STAINED_GLASS), false);
                band(f, y + 4, 1, 13, level % 3 == 2 ? accent : pillar, false);
                if (level > 0) band(f, y + 1, 6, 8, B.of(Material.PRISMARINE_BRICKS), false);
            }
            case RELAY -> {
                int start = (level & 1) == 0 ? 1 : 9;
                band(f, y + 3, 1, 13, pillar, false);
                band(f, y + 3, start, start + 4, B.of(Material.WAXED_WEATHERED_COPPER_GRATE), false);
                band(f, y + 4, start, start + 4, accent, false);
                if (level > 0) band(f, y + 1, 6, 8, B.of(Material.CRACKED_STONE_BRICKS), false);
            }
        }
        if (level == 0) {
            f.fill(6, y + 3, 0, 8, y + 3, 0, accent);
            f.set(7, y + 3, 0, B.of(Material.SEA_LANTERN));
        }
    }

    /** One block above the pavement clearance. TowerRuins cuts through this layer last. */
    static void balconies(Frame f, int y, int floors, long seed, int revision) {
        var style = style(seed, revision);
        if (style.ordinal() >= 4) {
            ApartmentWings.balconies(f, y, floors, style);
            return;
        }
        var pillar = B.of(style == Style.MODERN ? style.wall : style.pillar);
        var ledge = B.slab(switch (style) {
            case MANSARD -> Material.SANDSTONE_SLAB;
            case GARDEN -> Material.BIRCH_SLAB;
            case LOFT -> Material.WAXED_WEATHERED_CUT_COPPER_SLAB;
            case MODERN -> Material.SMOOTH_QUARTZ_SLAB;
            default -> throw new IllegalArgumentException("Balcon inconnu " + style);
        }, true);
        f.fill(6, y + 3, -1, 8, y + 3, -1, ledge);
        for (int x : new int[]{1, 9}) {
            for (int edge : new int[]{x, x + 4})
                f.fill(edge, y + 3, -1, edge, y + 4 * floors, -1, pillar);
            for (int level = 1; level <= floors; level++) {
                int fy = y + 4 * level;
                f.fill(x + 1, fy, -1, x + 3, fy, -1, ledge);
                switch (style) {
                    case MANSARD -> {
                        for (int edge : new int[]{x, x + 4})
                            f.set(edge, fy - 1, -1, B.of(Material.CHISELED_SANDSTONE));
                        if (level == 1 || level == floors)
                            f.fill(x + 1, fy - 1, -1, x + 3, fy - 1, -1, B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.SOUTH, true));
                    }
                    case GARDEN -> {
                        int corner = ((level + x / 8) & 1) == 0 ? x : x + 4;
                        f.set(corner, fy, -1, B.of(Material.MOSS_BLOCK));
                        f.set(corner, fy + 1, -1, B.leaves(Material.FLOWERING_AZALEA_LEAVES));
                        f.set(corner == x ? x + 1 : x + 3, fy + 1, -1, B.leaves(Material.AZALEA_LEAVES));
                    }
                    case LOFT -> {
                        for (int edge : new int[]{x, x + 4}) {
                            f.set(edge, fy, -1, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
                            f.set(edge, fy - 1, -1, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
                        }
                    }
                    case MODERN -> {
                        f.fill(x, fy, -1, x + 4, fy, -1, B.of(Material.SMOOTH_QUARTZ));
                        if (level < floors && (CityLayout.mix(seed, x, level) & 7) > 1)
                            f.fill(x + 1, fy + 1, -1, x + 3, fy + 1, -1, B.pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, true));
                    }
                }
            }
        }
    }

    /** Inlaid hallway, door surrounds, bedroom cabinet and shelves. Nothing projects into a path. */
    private static void rooms(Frame f, int y, int level, Style style) {
        var trim = B.of(style.cornice);
        var wood = B.of(style.pillar);
        var accent = B.of(style.accent);
        if (level > 0) {
            f.fill(7, y, 1, 7, y, 7, trim);
            f.fill(6, y, 4, 8, y, 4, accent);
        }
        for (int wall : new int[]{5, 9}) {
            f.fill(wall, y + 1, 3, wall, y + 2, 3, wood);
            f.fill(wall, y + 1, 5, wall, y + 2, 5, wood);
            f.fill(wall, y + 3, 1, wall, y + 3, 7, trim);
            f.set(wall, y + 3, 4, accent);
        }
        for (int x : new int[]{1, 10}) {
            f.fill(x, y + 3, 8, x + 3, y + 3, 8, trim);
            f.set(x + 3, y + 1, 9, wood);
            f.set(x + 1, y + 3, 13, B.slab(style.shelf, true));
        }
    }

    /** Two steep slate wings with limestone dormers, skylights and copper ridge caps. */
    private static void mansard(Frame f, int y) {
        var slate = B.of(Material.DEEPSLATE_TILES);
        var tile = B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.SOUTH, false);
        var cap = B.slab(Material.WAXED_WEATHERED_CUT_COPPER_SLAB, false);
        for (int x : new int[]{1, 9}) {
            f.fill(x, y + 1, 1, x + 4, y + 3, 1, slate);
            f.fill(x, y + 2, 0, x + 4, y + 2, 0, tile);
            f.fill(x, y + 4, 1, x + 4, y + 4, 1, tile);
            f.fill(x, y + 4, 2, x + 4, y + 4, 2, cap);
            f.fill(x + 1, y + 2, 0, x + 3, y + 4, 0, B.of(Material.CUT_SANDSTONE));
            f.fill(x + 2, y + 2, 0, x + 2, y + 4, 1, B.of(Material.LIGHT_BLUE_STAINED_GLASS));
            f.fill(x + 1, y + 5, 0, x + 1, y + 5, 1, B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.EAST, false));
            f.fill(x + 3, y + 5, 0, x + 3, y + 5, 1, B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.WEST, false));
            f.fill(x + 2, y + 5, 0, x + 2, y + 5, 2, slate);
            f.fill(x + 2, y + 6, 0, x + 2, y + 6, 2, cap);
        }
        f.fill(1, y + 1, 10, 5, y + 2, 10, slate);
        f.fill(1, y + 1, 13, 5, y + 2, 13, slate);
        f.fill(2, y + 2, 10, 4, y + 2, 10, B.of(Material.GLASS));
        f.fill(1, y + 3, 10, 5, y + 3, 10, tile);
        f.fill(1, y + 3, 13, 5, y + 3, 13, B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.NORTH, false));
        f.fill(1, y + 4, 11, 5, y + 4, 12, slate);
        f.fill(2, y + 4, 11, 4, y + 4, 12, B.of(Material.GLASS));
        f.fill(1, y + 1, 11, 1, y + 3, 12, B.of(Material.BRICKS));
        f.fill(1, y + 4, 11, 1, y + 6, 11, B.of(Material.BRICKS));
        f.set(1, y + 7, 11, B.of(Material.MUD_BRICK_WALL));
        f.set(2, y + 1, 12, B.of(Material.BOOKSHELF));
    }

    private static void garden(Frame f, int y) {
        var post = B.of(Material.STRIPPED_BIRCH_LOG);
        var slat = B.slab(Material.BIRCH_SLAB, true);
        var bloom = B.leaves(Material.FLOWERING_AZALEA_LEAVES);
        var shrub = B.leaves(Material.AZALEA_LEAVES);
        for (int start : new int[]{1, 9}) {
            for (int x : new int[]{start, start + 4}) {
                f.fill(x, y + 1, 1, x, y + 3, 1, post);
                f.set(x, y + 3, 0, shrub);
            }
            f.fill(start, y + 4, 1, start + 4, y + 4, 1, B.of(Material.BIRCH_PLANKS));
            for (int i = 0; i <= 4; i += 2) f.fill(start + i, y + 4, 0, start + i, y + 4, 2, slat);
            f.fill(start, y + 5, 0, start + 2, y + 5, 1, bloom);
            f.fill(start + 3, y + 1, 1, start + 3, y + 2, 1, shrub);
        }
        for (int x : new int[]{1, 5}) for (int z : new int[]{9, 13}) f.fill(x, y + 1, z, x, y + 3, z, post);
        for (int x = 1; x <= 5; x += 2) f.fill(x, y + 4, 9, x, y + 4, 13, slat);
        for (int z : new int[]{9, 13}) f.fill(1, y + 4, z, 5, y + 4, z, post);
        f.fill(1, y + 1, 10, 1, y + 1, 12, B.of(Material.MOSS_BLOCK));
        f.fill(1, y + 2, 10, 1, y + 2, 12, bloom);
        f.fill(2, y + 1, 13, 4, y + 1, 13, B.stairs(Material.BIRCH_STAIRS, BlockFace.SOUTH, false));
        f.fill(1, y + 5, 11, 3, y + 5, 13, shrub);
        f.set(3, y + 4, 11, post);
        f.set(3, y + 3, 11, B.lantern(true));
    }

    private static void loft(Frame f, int y) {
        var copper = B.stairs(Material.WAXED_WEATHERED_CUT_COPPER_STAIRS, BlockFace.EAST, false);
        var dark = B.of(Material.POLISHED_DEEPSLATE);
        for (int start : new int[]{1, 9}) {
            f.fill(start, y + 1, 1, start + 4, y + 1, 1, dark);
            for (int i = 0; i < 5; i++) {
                int x = start + i, top = y + 3 + i % 3;
                f.fill(x, y + 2, 1, x, top - 1, 1, i % 3 == 2 ? dark : B.of(Material.GRAY_STAINED_GLASS));
                f.fill(x, top, 0, x, top, 2, copper);
            }
        }
        // A paired stack on the former machine room. No live fire or ticking block entities.
        f.fill(1, y + 1, 10, 4, y + 2, 13, B.of(Material.BRICKS));
        f.fill(1, y + 3, 10, 4, y + 3, 13, dark);
        f.fill(2, y + 2, 10, 3, y + 2, 10, B.pane(Material.IRON_BARS, true));
        for (int x : new int[]{1, 3}) {
            int top = y + (x == 1 ? 10 : 8);
            f.fill(x, y + 4, 11, x, top, 11, B.of(Material.BRICKS));
            f.set(x, y + 5, 11, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
            f.set(x, top - 1, 11, B.of(Material.SMOOTH_QUARTZ));
            f.set(x, top, 11, dark);
        }
    }

    private static void modern(Frame f, int y) {
        var white = B.of(Material.SMOOTH_QUARTZ);
        var glass = B.of(Material.LIGHT_BLUE_STAINED_GLASS);
        for (int x : new int[]{1, 9}) {
            f.fill(x, y + 1, 1, x + 4, y + 3, 1, glass);
            f.fill(x, y + 1, 1, x, y + 3, 1, white);
            f.fill(x - 1, y + 4, 0, x + 5, y + 4, 2, white);
            f.fill(x + 4, y + 1, 1, x + 4, y + 3, 1, B.of(Material.ORANGE_TERRACOTTA));
        }
        // Walk in from the stair landing through the open side of the glazed penthouse.
        Structures.walls(f.sub(1, 9, 5, 5), 5, 5, y + 1, y + 3, glass);
        f.fill(5, y + 1, 10, 5, y + 2, 11, B.AIR);
        f.fill(1, y + 1, 9, 1, y + 3, 9, white);
        f.fill(1, y + 1, 13, 1, y + 3, 13, white);
        f.fill(1, y + 4, 9, 5, y + 4, 13, white);
        f.fill(2, y + 5, 10, 4, y + 5, 12, B.slab(Material.SMOOTH_QUARTZ_SLAB, false));
        f.fill(2, y + 1, 11, 2, y + 1, 12, B.stairs(Material.QUARTZ_STAIRS, BlockFace.WEST, false));
        f.set(3, y + 1, 12, B.slab(Material.DARK_OAK_SLAB, false));
        f.set(3, y + 4, 11, B.of(Material.SEA_LANTERN));
    }

    // One example per style in catalogue order. JUnit checks that each set still exercises all nine.
    static final List<Long> LOW_RISE = List.of(-369L, -232L, -741L, -324L, -118L, -42L, -21L, -58L, -1106L);
    static final List<Long> HIGH_RISE = List.of(81L, 145L, 801L, 193L, 177L, 209L, 481L, 433L, 97L);

    /** Paper checks the intact low roofs and the damaged towers with a camp and water tank. */
    static void verify(CityLayout city) {
        var directions = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
        var samples = new ArrayList<>(LOW_RISE);
        samples.addAll(HIGH_RISE);
        for (long seed : samples) for (var face : directions) {
            var p = new Placement(Kind.APARTMENT, -17, -34, 15, 15, face, seed, Terrain.CITY_Y);
            var old = BuildingUpgrade.reference(p, city, 9);
            var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
            if (!old.containers.equals(plan.containers)) throw new IllegalStateException("Butin déplacé " + p);
            for (var entry : old.blocks.entrySet()) {
                var previous = entry.getValue();
                if ((previous instanceof Bed || previous instanceof Door || previous.getMaterial() == Material.GLASS_PANE
                        || previous.getMaterial() == Material.FURNACE || old.containers.containsKey(entry.getKey())
                        || previous.getMaterial() == Material.TRIPWIRE_HOOK || previous.getMaterial() == Material.STONE_BRICK_STAIRS)
                        && !previous.equals(plan.blocks.get(entry.getKey())))
                    throw new IllegalStateException("Repère résidentiel modifié " + entry.getKey() + " dans " + p);
            }
            UrbanDetails.decorate(p, old, 9);
            UrbanDetails.decorate(p, plan, Structures.CURRENT);
            var entrance = new Pos(p.minX() + 7 + face.getModX() * 8, p.floorY() + 3, p.minZ() + 7 + face.getModZ() * 8);
            if (old.blocks.containsKey(entrance) || !plan.blocks.containsKey(entrance)
                    || !old.containers.equals(plan.containers))
                throw new IllegalStateException("Auvent ou butin incohérent " + p);
            AccessAudit.verifyHomeDoors(p, plan, at -> plan.blocks.getOrDefault(at, B.AIR));
            var towers = new ArrayList<Placement>();
            towers.add(p);
            for (var dir : directions) towers.add(new Placement(Kind.APARTMENT, p.minX() + 19 * dir.getModX(),
                    p.minZ() + 19 * dir.getModZ(), 15, 15, face, seed, p.floorY()));
            RoofRoutes.render(new CityLayout.Cell(CityLayout.Ground.PAVED, Sector.DOWNTOWN, towers), plan);
            var walk = AccessAudit.verify(p, plan, true);
            int y = RoofRoutes.roof(p) + 1;
            for (var dir : directions) for (int lane = 0; lane < 2; lane++) {
                int x = p.minX() + 7 + dir.getModX() * 12 + dir.getModZ() * lane;
                int z = p.minZ() + 7 + dir.getModZ() * 12 + dir.getModX() * lane;
                if (!walk.contains(new Pos(x, y, z))) throw new IllegalStateException("Passerelle obstruée " + dir + " dans " + p);
            }
            var f = new Frame(plan, p.minX(), p.minZ(), 15, 15, face);
            for (int level = 0; level < Homes.storeys(seed); level++) {
                int feet = p.floorY() + 1 + level * 4;
                for (int x : new int[]{2, 3, 11, 12}) for (int z = 2; z <= 7; z++) {
                    if (!walk.contains(new Pos(f.worldX(x, z), feet, f.worldZ(x, z))))
                        throw new IllegalStateException("Allée du logement encombrée " + x + "," + feet + "," + z + " dans " + p);
                }
            }
            if ((RoofRoutes.camp(seed) || style(seed).ordinal() >= 4)
                    && !walk.contains(new Pos(f.worldX(11, 4), y, f.worldZ(11, 4))))
                throw new IllegalStateException("Tente ou annexe inaccessible " + p);
            if (style(seed) != Style.LOFT && !walk.contains(new Pos(f.worldX(4, 11), y, f.worldZ(4, 11))))
                throw new IllegalStateException("Terrasse inaccessible " + p);
        }
    }
}
