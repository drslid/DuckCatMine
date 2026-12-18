package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/**
 * New chunks only. The façade projects at most one block, above pedestrian head height.
 * Keep weathering out of historical plans, indoor furniture and street access.
 */
public final class UrbanDetails {
    private UrbanDetails() {}

    static void decorate(Placement p, Canvas out) {
        decorate(p, out, Structures.CURRENT);
    }

    static void decorate(Placement p, Canvas out, int revision) {
        Frame f = new Frame(out, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        int y = p.floorY(), w = p.width();
        long seed = p.seed();
        switch (p.kind()) {
            case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE -> house(f, y, p.kind() == Kind.HOUSE_LARGE, seed);
            case APARTMENT -> apartments(f, y, seed, ApartmentStyles.supports(p) ? revision : 0);
            case SHOP -> {
                awning(f, y + 4, seed);
                condenser(f, w - 5, y + 6, 3);
            }
            case PHARMACY -> {
                // Leave the green cross visible above the entrance.
                BlockData glass = B.of(Material.GREEN_STAINED_GLASS);
                f.fill(1, y + 4, -1, w / 2 - 2, y + 4, -1, glass);
                f.fill(w / 2 + 2, y + 4, -1, w - 2, y + 4, -1, glass);
                condenser(f, 2, y + 7, 3);
            }
            case SUPERMARKET -> {
                f.fill(1, y + 4, -1, w - 2, y + 4, -1, B.slab(Material.QUARTZ_SLAB, true));
                f.fill(w / 2 - 3, y + 5, -1, w / 2 + 3, y + 5, -1, B.of(Material.RED_CONCRETE));
                for (int u = 3; u < w - 4; u += 6) condenser(f, u, y + 7, 4);
            }
            case GARAGE -> {
                lintel(f, 2, w - 4, y + 4);
                condenser(f, w - 5, y + 6, 2);
            }
            case WAREHOUSE -> {
                lintel(f, 3, 6, y + 5);
                lintel(f, w - 7, w - 4, y + 5);
                // Sawtooth northlights, rising from the existing rows of roof glass.
                for (int u = 5; u < w - 4; u += 7) {
                    int end = f.depth() - 5;
                    f.fill(u - 1, y + 9, 4, u - 1, y + 9, end, B.stairs(Material.POLISHED_ANDESITE_STAIRS, BlockFace.EAST, false));
                    f.fill(u, y + 9, 4, u, y + 9, end, B.of(Material.LIGHT_GRAY_STAINED_GLASS));
                    f.fill(u + 1, y + 9, 4, u + 1, y + 9, end, B.slab(Material.STONE_SLAB, false));
                }
            }
            case GAS_STATION -> {
                // Painted lanes around the original pump columns, clear of the parked car.
                for (int u = 5; u <= 17; u += 4)
                    f.fill(u, y, 8, u, y, 14, B.of(Material.WHITE_CONCRETE));
                f.fill(4, y + 5, 3, 17, y + 5, 3, B.slab(Material.RED_WOOL_SLAB, true));
                f.fill(4, y + 5, 13, 17, y + 5, 13, B.of(Material.RED_CONCRETE));
                for (int u : new int[]{4, 17}) f.fill(u, y + 5, 4, u, y + 5, 13, B.of(Material.RED_CONCRETE));
            }
            case HOSPITAL -> {
                int top = Civic.extractionSite(p).y() - 1;
                // White vertical fins on either side of the emergency entrance and roof cross.
                for (int u : new int[]{1, 7, w - 8, w - 2}) {
                    f.fill(u, y + 3, -1, u, top, -1, B.of(Material.QUARTZ_PILLAR));
                    f.set(u, top + 1, -1, B.slab(Material.QUARTZ_SLAB, false));
                }
                f.fill(w / 2 - 5, y + 4, -1, w / 2 + 5, y + 4, -1, B.of(Material.RED_CONCRETE));
                for (int u : new int[]{3, w - 6}) condenser(f, u, top + 1, 3);
            }
            case POLICE -> {
                f.fill(w / 2 - 3, y + 3, 2, w / 2 + 3, y + 3, 2, B.slab(Material.BLUE_WOOL_SLAB, true));
                antenna(f, w - 4, y + 6, 6);
            }
            default -> { }
        }
    }

    private static void house(Frame f, int y, boolean tall, long seed) {
        int mid = f.width() / 2, top = y + (tall ? 8 : 4);
        boolean copper = (seed & 1) == 0;
        Material eave = copper ? Material.WAXED_WEATHERED_CUT_COPPER_STAIRS : Material.DARK_OAK_STAIRS;
        f.fill(mid - 1, y + 3, -1, mid + 1, y + 3, -1, B.stairs(eave, BlockFace.SOUTH, false));
        int chimney = (seed & 2) == 0 ? 1 : f.width() - 2, ridge = top + (f.depth() - 1) / 2;
        f.fill(chimney, ridge, f.depth() / 2, chimney, ridge + 2, f.depth() / 2, B.of(Material.BRICKS));
        f.set(chimney, ridge + 3, f.depth() / 2, B.of(Material.MUD_BRICK_WALL));
        if ((seed & 4) == 0) return;
        // A dormer sits entirely above the attic floor, even on the smallest 7×8 lots.
        for (int u : new int[]{mid - 1, mid + 1}) {
            f.fill(u, top + 1, 1, u, top + 2, 2, B.of(Material.STRIPPED_SPRUCE_LOG));
            f.fill(u, top + 3, 1, u, top + 3, 2, B.stairs(eave, u < mid ? BlockFace.EAST : BlockFace.WEST, false));
        }
        f.fill(mid, top + 1, 1, mid, top + 2, 1, B.pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, true));
        f.fill(mid, top + 3, 1, mid, top + 3, 2, B.of(Material.DARK_OAK_PLANKS));
    }

    private static void apartments(Frame f, int y, long seed, int revision) {
        int floors = Homes.storeys(seed), roof = y + floors * 4;
        BlockData bars = B.pane(Material.IRON_BARS, true);
        BlockData coping = B.slab(Material.SMOOTH_STONE_SLAB, true);
        BlockData pillar = B.of((seed & 1) == 0 ? Material.LIGHT_GRAY_CONCRETE : Material.BRICKS);
        for (int start : new int[]{1, f.width() - 6}) {
            f.fill(start, y + 3, -1, start, roof, -1, pillar);
            f.fill(start + 4, y + 3, -1, start + 4, roof, -1, pillar);
            for (int level = 1; level < floors; level++) {
                int fy = y + 4 * level;
                long h = CityLayout.mix(seed, start, level);
                f.fill(start + 1, fy, -1, start + 3, fy, -1, coping);
                f.fill(start + 1, fy + 1, -1, start + 3, fy + 1, -1, bars);
                if ((h & 7) == 0) f.set(start + 2, fy + 1, -1, B.AIR);
                if ((h & 7) == 1) f.set(start + 1, fy + 1, -1, B.leaves(Material.AZALEA_LEAVES));
            }
            f.fill(start + 1, roof, -1, start + 3, roof, -1, coping);
        }
        if (revision >= 10) ApartmentStyles.balconies(f, y, floors, seed, revision);
        if ((seed & 6) == 0) waterTower(f, roof);
        else if ((seed & 2) == 0) antenna(f, 4, roof + 1, 5);
        else condenser(f, 4, roof + 1, 5);
        if (f.width() == 15 && f.depth() == 15) TowerRuins.plan(seed).draw(f, roof);
    }

    private static void waterTower(Frame f, int roof) {
        // Chamfered wooden tank, metal bands and four legs. The rear ladder stays free.
        for (int u : new int[]{3, 7}) for (int v : new int[]{4, 8})
            f.fill(u, roof + 1, v, u, roof + 3, v, B.of(Material.DARK_OAK_FENCE));
        BlockData band = B.of(Material.POLISHED_DEEPSLATE);
        BlockData oak = B.of(Material.STRIPPED_SPRUCE_LOG);
        for (int u = 2; u <= 8; u++) {
            int half = Math.min(3, 4 - Math.abs(u - 5));
            for (int dy : new int[]{4, 8}) f.fill(u, roof + dy, 6 - half, u, roof + dy, 6 + half, band);
            f.fill(u, roof + 5, 6 - half, u, roof + 7, 6 + half, oak);
        }
        f.fill(3, roof + 9, 4, 7, roof + 9, 8, B.slab(Material.WAXED_WEATHERED_CUT_COPPER_SLAB, false));
    }

    private static void antenna(Frame f, int u, int y, int v) {
        f.set(u, y, v, B.of(Material.POLISHED_ANDESITE));
        f.fill(u, y + 1, v, u, y + 5, v, B.of(Material.IRON_BARS));
        for (int dy : new int[]{2, 4}) f.fill(u - 1, y + dy, v, u + 1, y + dy, v, B.pane(Material.IRON_BARS, true));
        f.set(u, y + 6, v, B.of(Material.RED_STAINED_GLASS));
    }

    private static void condenser(Frame f, int u, int y, int v) {
        f.fill(u, y, v, u + 2, y, v + 1, B.of(Material.POLISHED_ANDESITE));
        f.fill(u, y + 1, v, u + 2, y + 1, v + 1, B.of(Material.WAXED_EXPOSED_COPPER_GRATE));
        f.fill(u, y + 2, v, u + 2, y + 2, v + 1, B.slab(Material.SMOOTH_STONE_SLAB, false));
    }

    private static void awning(Frame f, int y, long seed) {
        Material stripe = switch (Math.floorMod(seed, 4)) {
            case 0 -> Material.CYAN_WOOL_STAIRS;
            case 1 -> Material.RED_WOOL_STAIRS;
            case 2 -> Material.YELLOW_WOOL_STAIRS;
            default -> Material.GREEN_WOOL_STAIRS;
        };
        BlockData cloth = B.stairs(stripe, BlockFace.SOUTH, false);
        BlockData canvas = B.stairs(Material.WHITE_WOOL_STAIRS, BlockFace.SOUTH, false);
        for (int u = 1; u < f.width() - 1; u++)
            f.set(u, y, -1, ((u - 1) / 2) % 2 == 0 ? cloth : canvas);
    }

    private static void lintel(Frame f, int left, int right, int y) {
        BlockData caution = B.of(Material.YELLOW_CONCRETE), black = B.of(Material.BLACK_CONCRETE);
        for (int u = left; u <= right; u++) f.set(u, y, -1, u % 2 == 0 ? caution : black);
        f.fill(left, y + 1, -1, right, y + 1, -1, B.slab(Material.STONE_SLAB, false));
    }

    /** Exercise actual rotated Paper block data, including small lots and full-width civic façades. */
    public static String selfTest(CityLayout layout) {
        record Sample(Kind kind, int width, int depth, Material detail) {}
        var samples = List.of(
                new Sample(Kind.HOUSE_SMALL, 7, 8, Material.MUD_BRICK_WALL),
                new Sample(Kind.HOUSE_SMALL, 12, 15, Material.MUD_BRICK_WALL),
                new Sample(Kind.HOUSE_LARGE, 12, 16, Material.MUD_BRICK_WALL),
                new Sample(Kind.APARTMENT, 15, 15, Material.SMOOTH_QUARTZ_SLAB),
                new Sample(Kind.SHOP, 12, 15, Material.WHITE_WOOL_STAIRS),
                new Sample(Kind.PHARMACY, 12, 15, Material.GREEN_STAINED_GLASS),
                new Sample(Kind.SUPERMARKET, 31, 25, Material.QUARTZ_SLAB),
                new Sample(Kind.GARAGE, 12, 13, Material.YELLOW_CONCRETE),
                new Sample(Kind.GAS_STATION, 35, 35, Material.RED_WOOL_SLAB),
                new Sample(Kind.WAREHOUSE, 31, 15, Material.LIGHT_GRAY_STAINED_GLASS),
                new Sample(Kind.HOSPITAL, 33, 29, Material.QUARTZ_PILLAR),
                new Sample(Kind.POLICE, 21, 17, Material.BLUE_WOOL_SLAB));
        for (var front : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (var sample : samples) {
                var p = new Placement(sample.kind(), -162, -162, sample.width(), sample.depth(), front, 4L, Terrain.CITY_Y);
                BlueprintCanvas plan = new BlueprintCanvas();
                Structures.render(p, plan, layout);
                var loot = Map.copyOf(plan.containers);
                var detail = new BlueprintCanvas();
                decorate(p, detail);
                if (detail.blocks.values().stream().noneMatch(data -> data.getMaterial() == sample.detail()))
                    throw new IllegalStateException("Façade manquante " + p.kind() + " " + front);
                for (var entry : detail.blocks.entrySet()) {
                    Pos at = entry.getKey();
                    if (!p.contains(at.x(), at.z()) || at.y() == p.floorY() + 1 || at.y() == p.floorY() + 2)
                        throw new IllegalStateException("Emprise de façade invalide " + at);
                    plan.set(at.x(), at.y(), at.z(), entry.getValue());
                }
                if (!loot.equals(plan.containers)) throw new IllegalStateException("Butin modifié " + p.kind());
                if (AccessKit.eligible(p.kind())) AccessAudit.verify(p, plan);
            }
        }
        var road = new BlueprintCanvas();
        for (int x = -128; x < -112; x++) for (int z = -128; z < -112; z++) StreetDetails.column(road, layout, x, z);
        for (var at : road.blocks.keySet()) {
            int side = Math.min(CityLayout.roadDistance(at.x()), CityLayout.roadDistance(at.z()));
            if ((at.x() >> 4) != -8 || (at.z() >> 4) != -8 || Metro.entrance(at.x(), at.z())
                    || (side <= CityLayout.ROAD_HALF && at.y() > Terrain.CITY_Y && at.y() <= Terrain.CITY_Y + 3))
                throw new IllegalStateException("Carrefour encombré " + at);
        }
        RoofRoutes.verify(layout);
        return samples.size() + " façades × 4 orientations, tours éventrées, caves et passerelles accessibles, voies dégagées";
    }
}
