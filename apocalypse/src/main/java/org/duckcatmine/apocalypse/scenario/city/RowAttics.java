package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** V9 terraces. The flight and all the furniture stay inside the party walls of one address. */
final class RowAttics {
    private RowAttics() {}

    enum Roof { GABLE, DORMERS, PARAPET }
    enum Finish {
        MILL(Material.BRICKS, Material.POLISHED_TUFF, Material.DEEPSLATE_TILE_STAIRS),
        TIMBER(Material.CALCITE, Material.DARK_OAK_PLANKS, Material.BRICK_STAIRS),
        COPPER(Material.PACKED_MUD, Material.MUD_BRICKS, Material.WAXED_WEATHERED_CUT_COPPER_STAIRS);

        final Material wall, trim, tile;

        Finish(Material wall, Material trim, Material tile) {
            this.wall = wall;
            this.trim = trim;
            this.tile = tile;
        }
    }

    record Design(Roof roof, Finish finish, PlaceType stash) {}
    private static final List<PlaceType> STASHES = List.of(PlaceType.HARDWARE, PlaceType.STOCKPILE, PlaceType.CELLAR);

    static boolean supports(Placement p) {
        return (p.kind() == Kind.HOUSE_SMALL || p.kind() == Kind.HOUSE_LARGE) && HomeInteriors.supports(p);
    }

    static int floorY(Placement p) {
        return p.floorY() + (p.kind() == Kind.HOUSE_LARGE ? 8 : 4);
    }

    static Pos stash(Placement p) {
        if (!supports(p)) return null;
        var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        return new Pos(f.worldX(2, 5), floorY(p) + 1, f.worldZ(2, 5));
    }

    static Design design(long seed) {
        long bits = CityLayout.mix(seed, 0x4154544943L, 9);
        return new Design(Roof.values()[Math.floorMod(bits, Roof.values().length)],
                Finish.values()[Math.floorMod(bits >>> 16, Finish.values().length)],
                STASHES.get(Math.floorMod(bits >>> 32, STASHES.size())));
    }

    static void render(Placement p, Frame f) {
        if (!supports(p)) return;
        var design = design(p.seed());
        var finish = design.finish();
        int w = f.width(), d = f.depth(), y = floorY(p);
        var trim = B.of(finish.trim);
        // Replace the former pitched roof, including the slab ceiling of the old flat-roof palette.
        f.fill(0, y + 1, 0, w - 1, y + d / 2, d - 1, B.AIR);
        f.fill(0, y, 0, w - 1, y, d - 1, trim);
        f.fill(1, y, 1, w - 2, y, d - 2, B.of(Material.SPRUCE_PLANKS));
        for (int u : new int[]{0, w - 1}) f.fill(u, p.floorY() + 2, 0, u, y - 1, 0, trim);
        for (int h = p.floorY() + 3; h < y; h += 4) {
            f.fill(1, h, 0, w / 2 - 2, h, 0, B.of(finish.wall));
            f.fill(w / 2 + 2, h, 0, w - 2, h, 0, B.of(finish.wall));
        }
        switch (design.roof()) {
            case GABLE -> steep(f, y, finish);
            case DORMERS -> dormers(f, y, finish);
            case PARAPET -> parapet(f, y, finish);
        }
        // UrbanDetails adds the chimney cap and, on some lots, a third recessed dormer at v=1.
        int flue = (p.seed() & 2) == 0 ? 1 : w - 2;
        f.fill(flue, y + 1, d / 2, flue, y + (d - 1) / 2, d / 2, B.of(Material.BRICKS));
        if ((p.seed() & 4) != 0) {
            int m = w / 2;
            f.fill(m - 1, y + 1, 0, m + 1, y + 3, 2, trim);
            f.fill(m, y + 1, 0, m, y + 2, 2, B.AIR);
            f.fill(m, y + 1, 1, m, y + 2, 1, B.pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, true));
        }
        // The small bedroom's pendant hung over the approach to the first step.
        if (p.kind() == Kind.HOUSE_SMALL) f.set(w - 4, y - 1, d - 3, B.AIR);
        flight(f, y);
        furnish(f, y, design.stash());
    }

    /** A street-facing gable with an exposed king post and a high pair of windows. */
    private static void steep(Frame f, int y, Finish finish) {
        int w = f.width(), d = f.depth(), mid = w / 2;
        var wall = B.of(finish.wall);
        Structures.walls(f, w, d, y + 1, y + 2, wall);
        for (int u = 0; u < w; u++) {
            int top = y + 3 + Math.min(u, w - 1 - u);
            for (int v : new int[]{0, d - 1}) f.fill(u, y + 3, v, u, top, v, wall);
            var ridge = 2 * u == w - 1 ? B.of(finish.trim)
                    : B.stairs(finish.tile, u < mid ? BlockFace.EAST : BlockFace.WEST, false);
            f.fill(u, top, 0, u, top, d - 1, ridge);
        }
        for (int v : new int[]{0, d - 1}) {
            f.fill(1, y + 3, v, w - 2, y + 3, v, B.of(finish.trim));
            f.fill(mid, y + 4, v, mid, y + 6, v, B.of(finish.trim));
            for (int u : new int[]{mid - 1, mid + 1})
                f.fill(u, y + 4, v, u, y + 5, v, B.pane(Material.GLASS_PANE, true));
            for (int u : new int[]{2, w - 4})
                f.fill(u, y + 1, v, u + 1, y + 2, v, B.pane(Material.GLASS_PANE, true));
        }
    }

    /** Paired dormers cut through both slopes and open into the room behind them. */
    private static void dormers(Frame f, int y, Finish finish) {
        int w = f.width(), d = f.depth();
        Structures.gable(f, w, d, y + 1, finish.tile, B.of(finish.trim), B.of(finish.wall));
        for (int v : new int[]{0, d - 1}) for (int u : new int[]{1, w - 5}) {
            int inner = v == 0 ? 2 : d - 3;
            f.fill(u, y + 1, v, u + 3, y + 3, inner, B.of(finish.wall));
            f.fill(u + 1, y + 1, v, u + 2, y + 2, inner, B.AIR);
            f.fill(u + 1, y + 1, v, u + 2, y + 2, v, B.pane(Material.GLASS_PANE, true));
            f.fill(u, y + 3, v, u, y + 3, inner, B.stairs(finish.tile, BlockFace.EAST, false));
            f.fill(u + 3, y + 3, v, u + 3, y + 3, inner, B.stairs(finish.tile, BlockFace.WEST, false));
            f.fill(u + 1, y + 4, v, u + 2, y + 4, inner, B.slab(Material.DEEPSLATE_TILE_SLAB, false));
        }
    }

    /** Stepped brick parapet, broad workshop windows and a northlight over the central aisle. */
    private static void parapet(Frame f, int y, Finish finish) {
        int w = f.width(), d = f.depth();
        Structures.walls(f, w, d, y + 1, y + 3, B.of(finish.wall));
        Structures.flatRoof(f, w, d, y + 4, B.of(finish.trim), B.slab(Material.SMOOTH_STONE_SLAB, false));
        f.fill(3, y + 4, 6, 5, y + 4, 9, B.of(Material.LIGHT_GRAY_STAINED_GLASS));
        for (int v : new int[]{0, d - 1}) {
            for (int u : new int[]{1, w - 5})
                f.fill(u, y + 1, v, u + 3, y + 2, v, B.pane(Material.GLASS_PANE, true));
            for (int step = 1; step <= 3; step++) {
                int inset = 2 * step - 1;
                f.fill(inset, y + 4 + step, v, w - 1 - inset, y + 4 + step, v, B.of(finish.wall));
            }
        }
    }

    /** Two lanes rise away from the beds towards the partition. Leave the bedroom door and landing clear. */
    private static void flight(Frame f, int y) {
        int u = f.width() - 4, v = f.depth() - 4;
        var wood = B.of(Material.SPRUCE_PLANKS);
        var step = B.stairs(Material.SPRUCE_STAIRS, BlockFace.NORTH, false);
        for (int i = 0; i < 4; i++) {
            int tread = y - 3 + i;
            if (i > 0) f.fill(u, y - 3, v - i, u + 1, tread - 1, v - i, wood);
            f.fill(u, tread, v - i, u + 1, tread, v - i, step);
            f.fill(u, tread + 1, v - i, u + 1, y + 2, v - i, B.AIR);
        }
        for (int side : new int[]{u - 1, u + 2}) {
            f.fill(side, y - 3, v - 3, side, y - 1, v - 2, wood);
            f.fill(side, y + 1, v - 3, side, y + 1, v, B.pane(Material.SPRUCE_FENCE, false));
            f.fill(side, y + 1, v + 1, side, y + 2, v + 1, wood);
        }
        f.fill(u, y + 1, v + 1, u + 1, y + 1, v + 1, B.pane(Material.SPRUCE_FENCE, true));
        // The same lamp marks both ends, with no low hanging light over the stairs.
        f.set(u - 1, y - 3, v, wood);
        f.set(u - 1, y - 2, v, B.lantern(false));
        f.set(u - 1, y + 1, v - 3, wood);
        f.set(u - 1, y + 2, v - 3, B.lantern(false));
    }

    private static void furnish(Frame f, int y, PlaceType stash) {
        var bench = B.slab(Material.DARK_OAK_SLAB, true);
        f.fill(1, y + 1, 4, 1, y + 1, 6, bench);
        f.set(1, y + 2, 5, B.lantern(false));
        Structures.barrel(f, 2, y + 1, 5, stash);
        switch (stash) {
            case HARDWARE -> {
                f.set(2, y + 1, 4, B.of(Material.SMITHING_TABLE));
                f.set(2, y + 1, 6, B.facing(Material.CHIPPED_ANVIL, BlockFace.EAST));
                f.fill(2, y + 1, 9, 3, y + 1, 9, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
                f.set(3, y + 2, 9, B.of(Material.FLOWER_POT));
            }
            case STOCKPILE -> {
                f.fill(2, y + 1, 4, 2, y + 3, 4, B.of(Material.BOOKSHELF));
                f.set(2, y + 1, 6, B.of(Material.CARTOGRAPHY_TABLE));
                f.fill(2, y + 1, 9, 4, y + 1, 9, B.stairs(Material.DARK_OAK_STAIRS, BlockFace.SOUTH, false));
                f.fill(3, y + 1, 6, 4, y + 1, 7, B.of(Material.RED_CARPET));
            }
            case CELLAR -> {
                f.set(2, y + 1, 4, B.of(Material.COMPOSTER));
                f.fill(1, y + 1, 9, 3, y + 1, 9, B.of(Material.HAY_BLOCK));
                f.set(2, y + 2, 9, B.of(Material.HAY_BLOCK));
                f.set(2, y + 1, 6, B.of(Material.PUMPKIN));
            }
            default -> throw new IllegalStateException("Réserve de grenier inconnue");
        }
    }

    /** Exercise each roof on both bedroom plans and all rotations, including the final street decoration. */
    static int verify(CityLayout city) {
        int checked = 0;
        for (long seed : new long[]{-7, 3, -4}) for (Kind kind : List.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE)) {
            int shape = 0;
            for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                int w = 12 + shape % 2, d = 15 + shape / 2;
                var p = new Placement(kind, -20, -23, w, d, face, seed, Terrain.CITY_Y);
                var old = BuildingUpgrade.reference(p, city, 8);
                var plan = BuildingUpgrade.reference(p, city, 9);
                UrbanDetails.decorate(p, plan);
                var at = stash(p);
                if (!plan.containers.entrySet().containsAll(old.containers.entrySet())
                        || plan.containers.size() != old.containers.size() + 1
                        || plan.containers.get(at) != design(seed).stash()
                        || plan.blocks.get(at).getMaterial() != Material.BARREL)
                    throw new IllegalStateException("Réserves du logement modifiées " + p);
                for (var entry : old.blocks.entrySet()) {
                    if (entry.getValue() instanceof org.bukkit.block.data.type.Bed
                            && !entry.getValue().equals(plan.blocks.get(entry.getKey())))
                        throw new IllegalStateException("Lit déplacé sous le grenier " + p);
                }
                var walk = AccessAudit.verify(p, plan);
                var f = new Frame(null, p.minX(), p.minZ(), w, d, face);
                for (int u : new int[]{w - 4, w - 3}) for (int i = -1; i <= 4; i++) {
                    int v = d - 4 - i, y = floorY(p) - 2 + Math.min(i, 3);
                    var step = new Pos(f.worldX(u, v), y, f.worldZ(u, v));
                    if (!walk.contains(step) || i >= 0 && i < 4
                            && plan.blocks.get(new Pos(step.x(), y - 1, step.z())).getMaterial() != Material.SPRUCE_STAIRS)
                        throw new IllegalStateException("Volée du grenier obstruée " + step + " dans " + p);
                }
                if (!walk.contains(new Pos(f.worldX(3, 5), at.y(), f.worldZ(3, 5))))
                    throw new IllegalStateException("Réserve du grenier inaccessible " + p);
                shape++;
                checked++;
            }
        }
        return checked;
    }
}
