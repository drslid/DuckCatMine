package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.duckcatmine.apocalypse.scenario.city.StreetPlan.Surface;

/** Street finishes for the new plan. Nothing here is applied as a retrofit to an existing city. */
final class StreetFinish {
    private StreetFinish() {}

    static BlockData paving(Surface type, int noise) {
        return switch (type) {
            case LOT -> null;
            case ISLAND, VERGE, CENTRE -> noise < 170 ? B.of(Material.ROOTED_DIRT) : noise < 320 ? B.of(Material.MOSS_BLOCK) : B.GRASS;
            case RIM -> B.of(Material.MOSSY_STONE_BRICKS);
            case CURB -> B.of(noise < 70 ? Material.WAXED_WEATHERED_COPPER_GRATE : Material.POLISHED_ANDESITE);
            case WALK -> Streets.sidewalk(noise);
            case PATH -> B.of(noise < 125 ? Material.COARSE_DIRT : noise < 325 ? Material.GRAVEL : Material.DIRT_PATH);
            case LINE -> noise > 90 ? B.of(Material.YELLOW_CONCRETE) : B.of(Material.ANDESITE);
            case ZEBRA -> noise > 80 ? B.of(Material.WHITE_CONCRETE) : B.of(Material.GRAY_CONCRETE);
            case LOCAL -> B.of(noise < 60 ? Material.MOSSY_COBBLESTONE : noise < 200 ? Material.COBBLESTONE
                    : noise < 315 ? Material.ANDESITE : Material.GRAY_CONCRETE);
            case AVENUE -> Streets.asphalt(noise);
        };
    }

    /** All writes use the owning column. A roundabout can straddle four independently generated chunks. */
    static void column(Canvas canvas, CityLayout layout, int x, int z) {
        StreetPlan plan = layout.streets();
        Surface type = plan.at(x, z);
        if (type == Surface.LOT || Metro.entrance(x, z)) return;
        int y = Terrain.CITY_Y + 1;
        long h = CityLayout.mix(layout.seed() ^ 0x7A11L, x, z);
        switch (type) {
            case CENTRE -> {
                // A weathered bronze monument on a granite plinth, distinct from traffic signals.
                canvas.set(x, y, z, B.of(Material.POLISHED_GRANITE));
                canvas.fill(x, y + 1, z, x, y + 3, z, B.of(Material.CHISELED_STONE_BRICKS));
                canvas.set(x, y + 4, z, B.of(Material.WAXED_OXIDIZED_CUT_COPPER));
                canvas.set(x, y + 5, z, B.slab(Material.WAXED_OXIDIZED_CUT_COPPER_SLAB, false));
            }
            case RIM -> canvas.set(x, y, z, B.slab(Material.STONE_BRICK_SLAB, false));
            case ISLAND, VERGE -> {
                if (type == Surface.ISLAND && (h & 3) == 0) canvas.set(x, y, z, B.leaves(Material.AZALEA_LEAVES));
                else if ((h & 7) == 0) canvas.set(x, y, z, B.of((h & 8) == 0 ? Material.FERN : Material.SHORT_GRASS));
            }
            case WALK, CURB -> {
                int dx = StreetDetails.offset(x), dz = StreetDetails.offset(z);
                boolean east = Math.abs(dx) > Math.abs(dz);
                int lane = east ? dz : dx, along = east ? x : z, distance = Math.abs(east ? dx : dz);
                if (distance < 10 || Math.max(Math.abs(x), Math.abs(z)) >= CityLayout.CITY_EDGE - 6) return;
                // Same lamp sockets as FixtureService, but only on the remaining pavements.
                if (Math.abs(lane) == 5 && Math.floorMod(along, 24) == 11) {
                    canvas.fill(x, y, z, x, y + 2, z, B.of(Material.POLISHED_DEEPSLATE_WALL));
                    if ((h & 7) > 2) {
                        canvas.set(x, y + 3, z, B.lantern(false));
                        StreetDetails.shade(canvas, x, z, east);
                    }
                } else if (type == Surface.CURB && distance >= 12) {
                    StreetVerge verge = Math.abs(lane) == 4 ? StreetVerge.at(layout.seed(), x, z) : null;
                    if (verge != null) {
                        // A diagonal can cut across an old alignment. A cable needs both poles and every span.
                        if (verge.wireHeight() != 0 && !continuousCurb(plan, x, z, east))
                            verge = new StreetVerge(east, distance, verge.patch(), 0);
                        verge.draw(canvas, layout.seed(), x, z);
                    } else canvas.set(x, y, z, B.slab(Material.SMOOTH_STONE_SLAB, false));
                } else if (distance == 10 && Math.abs(lane) == 4 && (h & 15) == 0) {
                    BlockFace face = east ? lane < 0 ? BlockFace.NORTH : BlockFace.SOUTH
                            : lane < 0 ? BlockFace.WEST : BlockFace.EAST;
                    canvas.set(x, y, z, B.stairs(Material.SPRUCE_STAIRS, face, false));
                }
            }
            default -> { } // No bollards, vehicles or rubble added on a pedestrian path or a crossing.
        }
    }

    private static boolean continuousCurb(StreetPlan plan, int x, int z, boolean east) {
        int middle = CityLayout.cellOf(east ? x : z) * CityLayout.CELL;
        for (int a = middle - 10; a <= middle + 10; a++)
            if (plan.at(east ? a : x, east ? z : a) != Surface.CURB) return false;
        return true;
    }

    /** One parallel parking bay, on the outside of a real lane. The replay for entities uses this same check. */
    static void park(Canvas canvas, StreetPlan plan, int sx, int sz, boolean east, long key, int y) {
        int along = 15 + Math.floorMod(key >>> 8, 17);
        int side = (key & 1) == 0 ? -1 : 1;
        // A bay needs a clear strip of asphalt, away from pedestrian crossings and curved junctions.
        for (int shift = 3; shift >= 1; shift--) {
            int lane = side > 0 ? shift - 1 : -shift;
            int x = sx + (east ? along : lane), z = sz + (east ? lane : along);
            if (bayFits(plan, x, z, east, side)) {
                Streets.car(canvas, x, z, east, key, y);
                return;
            }
        }
    }

    /** Two blocks along the kerb for the car, three clear blocks beside it, with room at both ends. */
    static boolean bayFits(StreetPlan plan, int x, int z, boolean east, int side) {
        int outer = side > 0 ? 1 : 0;
        for (int along = -1; along <= 4; along++) {
            for (int step = -1; step <= 4; step++) {
                int across = outer - side * step;
                Surface surface = plan.at(x + (east ? along : across), z + (east ? across : along));
                if (step < 0) {
                    if (surface != Surface.CURB) return false;
                } else if (step < 2) {
                    if (surface != Surface.LOCAL && surface != Surface.AVENUE) return false;
                } else if (!surface.drive()) return false;
            }
        }
        return true;
    }
}
