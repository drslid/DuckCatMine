package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Cell;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Generation only. A bridge spans the alley, never the public street between cells. */
final class RoofRoutes {
    private RoofRoutes() {}

    static boolean camp(long seed) { return (seed & 12) == 0; }

    /** Keep the central cross clear for the stairwell and both possible bridge approaches. */
    static void camp(Frame f, int y) {
        Structures.tent(f, 9, y + 1, 2, 5, Material.GREEN_WOOL);
        f.set(11, y + 1, 3, B.of(Material.GREEN_CARPET));
        Structures.chest(f, 11, y + 1, 5, BlockFace.NORTH, PlaceType.SURVIVOR);
        f.set(11, y + 1, 9, B.unlit(Material.CAMPFIRE));
        f.set(12, y + 1, 9, B.stairs(Material.SPRUCE_STAIRS, BlockFace.EAST, false));
        f.fill(10, y + 1, 12, 13, y + 1, 12, B.of(Material.MUD_BRICKS));
        f.set(10, y + 2, 12, B.slab(Material.MUD_BRICK_SLAB, false));
        f.set(13, y + 2, 12, B.slab(Material.MUD_BRICK_SLAB, false));
        f.set(13, y + 1, 11, B.of(Material.CARTOGRAPHY_TABLE));
    }

    static int roof(Placement p) { return p.floorY() + 4 * Homes.storeys(p.seed()); }

    /** The two 15×15 towers must have four clear columns between aligned, level roofs. */
    static boolean connected(Placement a, Placement b) {
        return a.kind() == Kind.APARTMENT && b.kind() == Kind.APARTMENT
                && a.width() == 15 && a.depth() == 15 && b.width() == 15 && b.depth() == 15
                && (a.minX() == b.minX() && Math.abs(a.minZ() - b.minZ()) == 19
                    || a.minZ() == b.minZ() && Math.abs(a.minX() - b.minX()) == 19)
                && roof(a) == roof(b);
    }

    static void render(Cell cell, Canvas out) {
        List<Placement> plots = cell.placements();
        for (int i = 0; i < plots.size(); i++) {
            var a = plots.get(i);
            if (a.kind() != Kind.APARTMENT) continue;
            for (int j = i + 1; j < plots.size(); j++) {
                var b = plots.get(j);
                if (!connected(a, b)) continue;
                int dx = Integer.signum(b.minX() - a.minX()), dz = Integer.signum(b.minZ() - a.minZ());
                int x = a.minX() + 7 + dx * 7, z = a.minZ() + 7 + dz * 7, y = roof(a);
                // Two wooden boards at each step. The first and last replace the parapet.
                for (int step = 0; step <= 5; step++) {
                    int u = x + dx * step, v = z + dz * step;
                    var board = B.of(step % 2 == 0 ? Material.DARK_OAK_PLANKS : Material.SPRUCE_PLANKS);
                    out.fill(u, y, v, u + dz, y, v + dx, board);
                    out.fill(u, y + 1, v, u + dz, y + 2, v + dx, B.AIR);
                }
            }
        }
    }

    /** Paper probe from each lobby to the opposite lip, including the final façade and roof props. */
    static void verify(CityLayout layout) {
        for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            // Both sides of the largest collapse, with camp, water tower and bridge together.
            for (long seed : new long[]{81, 113, -159}) verifyTower(layout, face, seed);
        }
    }

    private static void verifyTower(CityLayout layout, BlockFace face, long seed) {
        int dx = -face.getModX(), dz = -face.getModZ();
        var a = new Placement(Kind.APARTMENT, -17, -17, 15, 15, face, seed, Terrain.CITY_Y);
        var b = new Placement(Kind.APARTMENT, a.minX() + dx * 19, a.minZ() + dz * 19,
                15, 15, face.getOppositeFace(), a.seed(), Terrain.CITY_Y);
        var plan = new BlueprintCanvas();
        Structures.render(a, plan, layout);
        var loot = java.util.Map.copyOf(plan.containers);
        UrbanDetails.decorate(a, plan);
        if (!loot.equals(plan.containers)) throw new IllegalStateException("Butin modifié en toiture");
        if (seed != 81) {
            var f = new Frame(plan, a.minX(), a.minZ(), 15, 15, face);
            int edge = seed == 113 ? 0 : 14;
            var light = new Pos(f.worldX(edge, 14), roof(a) + 16, f.worldZ(edge, 14));
            var gap = new Pos(f.worldX(edge, 2), roof(a) - 1, f.worldZ(edge, 2));
            if (plan.blocks.get(light).getMaterial() != Material.REDSTONE_TORCH
                    || !plan.blocks.get(gap).getMaterial().isAir()
                    || plan.blocks.values().stream().noneMatch(d -> d.getMaterial() == Material.PALE_HANGING_MOSS))
                throw new IllegalStateException("Ruine d’immeuble incomplète " + face);
        }
        render(new Cell(CityLayout.Ground.PAVED, Sector.DOWNTOWN, List.of(a, b)), plan);
        var reachable = AccessAudit.verify(a, plan);
        for (int lane = 0; lane < 2; lane++) {
            int x = a.minX() + 7 + dx * 12 + dz * lane, z = a.minZ() + 7 + dz * 12 + dx * lane;
            if (!reachable.contains(new Pos(x, roof(a) + 1, z)))
                throw new IllegalStateException("Passerelle inaccessible " + face);
        }
        for (var place : List.of(PlaceType.CELLAR, PlaceType.KITCHEN, PlaceType.BATHROOM,
                PlaceType.BEDROOM, PlaceType.SURVIVOR)) {
            if (!plan.containers.containsValue(place)) throw new IllegalStateException("Pièce absente " + place);
        }
    }
}
