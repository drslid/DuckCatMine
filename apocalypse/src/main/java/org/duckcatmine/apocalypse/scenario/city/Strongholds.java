package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Stairs;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Two former shop fronts. Keep all three existing surface stores and the central approach. */
final class Strongholds {
    private Strongholds() {}

    static void render(Frame f, Placement p, PlaceType type) {
        int w = f.width(), d = f.depth(), y = p.floorY(), m = w / 2;
        boolean camp = type == PlaceType.RAIDER_CAMP;
        var post = B.of(camp ? Material.DARK_OAK_LOG : Material.POLISHED_DEEPSLATE);
        f.fill(0, y, 0, w - 1, y, d - 1, B.of(camp ? Material.CRACKED_STONE_BRICKS : Material.POLISHED_ANDESITE));
        f.fill(1, y + 1, 1, w - 2, y + 4, d - 2, B.AIR);
        Structures.walls(f, w, d, y + 1, y + 4, B.of(camp ? Material.BRICKS : Material.LIGHT_GRAY_CONCRETE));
        Structures.corners(f, w, d, y + 1, y + 4, post);
        for (int u : new int[]{2, w - 4}) {
            f.fill(u, y + 2, 0, u + 1, y + 2, 0, B.pane(Material.GLASS_PANE, true));
            f.fill(u, y + 3, 0, u + 1, y + 3, 0, camp ? B.log(Material.SPRUCE_LOG, Axis.X)
                    : B.pane(Material.IRON_BARS, true));
        }
        f.fill(m - 1, y + 1, 0, m + 1, y + 3, 0, post);
        var door = camp ? Material.SPRUCE_DOOR : Material.WAXED_WEATHERED_COPPER_DOOR;
        f.set(m, y + 1, 0, B.door(door, BlockFace.NORTH, false, false));
        f.set(m, y + 2, 0, B.door(door, BlockFace.NORTH, true, false));
        if (camp) camp(f, y, p.seed());
        else bunker(f, y, p.seed());
        Storefronts.stock(f, y + 1, type);
    }

    private static void bunker(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        var stripe = B.of(Material.ORANGE_CONCRETE);
        var armour = B.of(Material.POLISHED_DEEPSLATE);
        Structures.flatRoof(f, w, d, y + 5, armour, B.slab(Material.STONE_BRICK_SLAB, false));
        Structures.walls(f, w, d, y + 4, y + 4, stripe);
        for (int u : new int[]{1, m - 2, m + 2, w - 2})
            f.fill(u, y + 1, 0, u, y + 4, 0, armour);
        for (int u = m - 2; u <= m + 2; u++)
            f.set(u, y + 4, -1, B.of((u & 1) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE));
        // Blue civil defence triangle and the emergency radio mast.
        f.fill(m - 2, y + 5, 0, m + 2, y + 7, 0, stripe);
        for (int h = 0; h <= 2; h++)
            f.fill(m - 2 + h, y + 5 + h, 0, m + 2 - h, y + 5 + h, 0, B.of(Material.BLUE_CONCRETE));
        int mast = (seed & 1) == 0 ? 2 : w - 3;
        f.fill(mast - 1, y + 6, 2, mast + 1, y + 6, 4, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
        f.fill(mast, y + 7, 3, mast, y + 11, 3, B.of(Material.IRON_BARS));
        for (int h : new int[]{8, 10})
            f.fill(mast - 1, y + h, 3, mast + 1, y + h, 3, B.pane(Material.IRON_BARS, true));
        f.set(mast, y + 12, 3, B.of(Material.RED_STAINED_GLASS));

        // Radio desk by the entrance, operations table and a row of steel lockers.
        f.fill(1, y + 1, 1, 3, y + 1, 1, armour);
        f.set(2, y + 2, 1, B.facing(Material.POLISHED_BLACKSTONE_STAIRS, BlockFace.NORTH));
        f.set(3, y + 2, 1, B.of(Material.NOTE_BLOCK));
        f.set(3, y + 3, 1, B.of(Material.IRON_BARS));
        f.fill(w - 2, y + 1, 2, w - 2, y + 2, 5, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
        f.fill(m + 2, y + 1, 7, w - 2, y + 1, 7, B.slab(Material.SMOOTH_STONE_SLAB, true));
        f.set(m + 2, y + 1, 7, B.of(Material.CARTOGRAPHY_TABLE));
        f.set(w - 2, y + 2, 7, B.lantern(false));
        f.fill(m - 1, y + 1, d - 2, m + 1, y + 2, d - 2, B.of(Material.GREEN_TERRACOTTA));
        f.set(m, y + 2, d - 2, B.of(Material.WAXED_COPPER_GRATE));
        f.fill(2, y, 4, m, y, 4, stripe);
        f.fill(m, y, 1, m, y, 3, stripe);
        f.fill(2, y + 4, 5, 3, y + 4, 5, B.of(Material.SEA_LANTERN));
        shelter(f, y - 4);
    }

    /** Three clear blocks below the shop. The floor at Y 60 never cuts the sewer roof at Y 59. */
    private static void shelter(Frame f, int y) {
        int w = f.width(), d = f.depth(), m = w / 2;
        var lining = B.of(Material.DEEPSLATE_BRICKS);
        var medical = B.of(Material.WHITE_CONCRETE);
        f.fill(0, y, 0, w - 1, y, d - 1, B.of(Material.SMOOTH_STONE));
        f.fill(1, y + 1, 1, w - 2, y + 3, d - 2, B.AIR);
        Structures.walls(f, w, d, y + 1, y + 3, lining);
        Structures.walls(f, w, d, y + 2, y + 2, B.of(Material.CYAN_TERRACOTTA));
        // A two-wide descent. Reserve both landings even on the short corner plots.
        f.fill(2, y + 1, 5, 3, y + 4, 8, B.AIR);
        for (int i = 0; i < 4; i++) {
            f.fill(2, y + 1, 5 + i, 3, y + 4 - i, 5 + i, lining);
            f.fill(2, y + 4 - i, 5 + i, 3, y + 4 - i, 5 + i,
                    B.stairs(Material.POLISHED_ANDESITE_STAIRS, BlockFace.NORTH, false));
        }
        for (int u : new int[]{1, 4}) {
            f.fill(u, y + 1, 5, u, y + 4, 8, lining);
            f.set(u, y + 4, 5, B.of(Material.YELLOW_CONCRETE));
            f.fill(u, y + 5, 5, u, y + 5, 8, B.pane(Material.IRON_BARS, false));
        }
        f.fill(1, y + 5, 9, 4, y + 5, 9, B.pane(Material.IRON_BARS, true));
        f.fill(2, y, 9, m, y, 9, B.of(Material.YELLOW_CONCRETE));
        f.set(1, y + 2, 9, B.of(Material.SEA_LANTERN));

        // Generator bank opposite the infirmary. Keep both stores off the circulation strip.
        f.fill(1, y + 1, 1, 4, y + 2, 1, B.of(Material.WAXED_EXPOSED_CUT_COPPER));
        f.fill(1, y + 3, 1, 4, y + 3, 1, B.of(Material.WAXED_COPPER_GRATE));
        for (int u : new int[]{1, 3}) f.set(u, y + 1, 1, B.facing(Material.BLAST_FURNACE, BlockFace.SOUTH));
        f.container(2, y + 1, 1, B.facing(Material.BARREL, BlockFace.SOUTH), PlaceType.BUNKER);
        f.fill(m + 1, y, 1, w - 2, y, 4, B.of(Material.POLISHED_DIORITE));
        f.fill(w - 1, y + 1, 1, w - 1, y + 3, 5, medical);
        f.fill(w - 1, y + 1, 3, w - 1, y + 3, 3, B.of(Material.RED_CONCRETE));
        f.fill(w - 1, y + 2, 2, w - 1, y + 2, 4, B.of(Material.RED_CONCRETE));
        f.fill(w - 4, y + 1, 2, w - 2, y + 1, 2, B.slab(Material.WHITE_WOOL_SLAB, false));
        f.set(w - 2, y + 3, 2, B.of(Material.SEA_LANTERN));
        f.container(w - 2, y + 1, 4, B.facing(Material.BARREL, BlockFace.WEST), PlaceType.BUNKER);
        f.fill(m + 1, y + 1, 5, w - 2, y + 2, 5, B.pane(Material.CYAN_STAINED_GLASS_PANE, true));
        for (int v = 7; v <= d - 2; v += 3) {
            f.fill(w - 4, y + 1, v, w - 3, y + 1, v, B.slab(Material.GREEN_WOOL_SLAB, false));
            f.set(w - 2, y + 1, v, B.slab(Material.WHITE_WOOL_SLAB, false));
        }
    }

    private static void camp(Frame f, int y, long seed) {
        int w = f.width(), d = f.depth(), m = w / 2;
        var timber = B.of(Material.STRIPPED_DARK_OAK_LOG);
        var tin = B.of(Material.WAXED_EXPOSED_CUT_COPPER);
        var tarp = B.of((seed & 1) == 0 ? Material.RED_WOOL : Material.BROWN_WOOL);
        // Spiked uprights and corrugated panels along the old brick walls.
        for (int u : new int[]{1, m - 2, m + 2, w - 2}) {
            f.fill(u, y + 1, 0, u, y + 4, 0, timber);
            f.set(u, y + 3, -1, B.of(Material.IRON_BARS));
        }
        f.fill(m - 1, y + 4, -1, m + 1, y + 4, -1, tarp);
        for (int u : new int[]{0, w - 1}) for (int v = 2; v < d - 2; v += 3) {
            f.fill(u, y + 1, v, u, y + 4, v, timber);
            f.fill(u, y + 2, v + 1, u, y + 4, v + 2, tin);
            f.set(u, y + 5, v, B.of(Material.DARK_OAK_FENCE));
        }
        f.fill(0, y + 5, 0, w - 1, y + 5, 4, B.of(Material.SPRUCE_PLANKS));
        for (int u = m; u < w; u += 2)
            f.fill(u, y + 6, 0, u, y + 6, 4, B.slab(Material.WAXED_EXPOSED_CUT_COPPER_SLAB, false));
        // Left lookout reached from beside the first barrel. The pole faces the road.
        for (int u : new int[]{0, 4}) for (int v : new int[]{0, 4})
            f.fill(u, y + 6, v, u, y + 8, v, timber);
        f.fill(1, y + 6, 0, 3, y + 6, 0, B.of(Material.SPRUCE_PLANKS));
        f.fill(0, y + 6, 1, 0, y + 6, 3, tin);
        f.fill(0, y + 9, 0, 4, y + 9, 4, B.slab(Material.DARK_OAK_SLAB, false));
        f.fill(0, y + 9, 0, 0, y + 12, 0, B.of(Material.IRON_BARS));
        f.fill(1, y + 11, 0, 3, y + 12, 0, tarp);
        f.set(2, y + 11, 0, B.of(Material.BLACK_WOOL));
        f.set(3, y + 11, 0, B.AIR);
        f.set(3, y + 7, 0, B.lantern(false));
        Structures.ladder(f, 1, y + 1, y + 5, 2, BlockFace.EAST);

        // Sheltered workbench, barred pen and an open hearth with a clear smoke column.
        f.set(w - 2, y + 1, 2, B.of(Material.CRAFTING_TABLE));
        f.set(w - 2, y + 1, 3, B.facing(Material.SMOKER, BlockFace.WEST));
        f.fill(w - 4, y + 1, 6, w - 4, y + 3, 8, B.pane(Material.IRON_BARS, false));
        for (int v : new int[]{6, 8})
            f.fill(w - 3, y + 1, v, w - 2, y + 3, v, B.pane(Material.IRON_BARS, true));
        f.set(w - 4, y + 1, 7, B.open(Material.DARK_OAK_FENCE_GATE, BlockFace.WEST, true));
        f.set(w - 4, y + 2, 7, B.AIR);
        f.fill(w - 4, y + 4, 6, w - 2, y + 4, 8, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
        f.fill(2, y, 5, 4, y, 7, B.of(Material.BLACKSTONE));
        f.set(3, y + 1, 6, B.lit(Material.CAMPFIRE));
        for (int v : new int[]{5, 7}) f.fill(2, y + 1, v, 4, y + 1, v, B.slab(Material.SPRUCE_SLAB, false));
        // A patched awning over the sleeping mats and the last cache.
        for (int u = 1; u < w - 1; u++)
            f.fill(u, y + 5, d - 4, u, y + 5, d - 1, u % 3 == 0 ? B.of(Material.GRAY_WOOL) : tarp);
        for (int u : new int[]{1, m - 1}) f.fill(u, y + 1, d - 4, u, y + 4, d - 4, timber);
        f.fill(2, y + 1, d - 2, 3, y + 1, d - 2, B.slab(Material.BROWN_WOOL_SLAB, false));
        f.set(4, y + 1, d - 2, B.slab(Material.WHITE_WOOL_SLAB, false));
        f.set(m, y + 4, d - 3, B.of(Material.IRON_CHAIN));
        f.set(m, y + 3, d - 3, B.lantern(true));
    }

    /** Paper checks the actual stair geometry in addition to the walk to each store. */
    static void verify(Placement p, PlaceType type, BlueprintCanvas plan) {
        var path = AccessAudit.verify(p, plan, true);
        Frame f = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        if (type == PlaceType.RAIDER_CAMP) {
            if (!path.contains(new Pos(f.worldX(2, 2), p.floorY() + 6, f.worldZ(2, 2))))
                throw new IllegalStateException("Guet des pillards inaccessible " + p);
            return;
        }
        if (plan.containers.entrySet().stream().filter(e -> e.getKey().y() == p.floorY() - 3
                && e.getValue() == PlaceType.BUNKER).count() != 2)
            throw new IllegalStateException("Réserves de l’abri manquantes " + p);
        for (int u : new int[]{2, 3}) for (int i = 0; i <= 4; i++) {
            int x = f.worldX(u, 5 + i), z = f.worldZ(u, 5 + i), y = p.floorY() - i;
            if (!path.contains(new Pos(x, y + 1, z))
                    || i < 4 && (!(plan.blocks.get(new Pos(x, y, z)) instanceof Stairs step)
                    || step.getFacing() != p.front() || !plan.blocks.get(new Pos(x, y + 3, z)).getMaterial().isAir()))
                throw new IllegalStateException("Escalier de l’abri obstrué " + x + ", " + y + ", " + z);
        }
    }
}
