package org.duckcatmine.apocalypse.scenario.city;

import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;
import static org.duckcatmine.apocalypse.scenario.city.SewerGrid.WATER_EDGE;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.SewerGrid.Hub;
import org.duckcatmine.apocalypse.scenario.city.SewerGrid.Run;

/** Five walkable lanes under a ribbed vault. Water never crosses the main path, a ladder or a junction. */
final class SewerWorks {
    private static final int Y = SUBLEVEL_Y;

    private SewerWorks() {}

    static void run(Canvas out, Run r) {
        int start = r.start(), end = r.end();
        if (out instanceof ChunkCanvas c) {
            int min = r.east() ? c.minX() - r.x() : c.minZ() - r.z();
            start = Math.max(start, min);
            end = Math.min(end, min + 15);
        }
        var lining = B.of(Material.DEEPSLATE_BRICKS);
        var tiles = B.of(Material.DEEPSLATE_TILES);
        var path = B.of(Material.POLISHED_DEEPSLATE);
        var moss = B.of(Material.MOSSY_STONE_BRICKS);
        var pipe = B.of(Material.WAXED_WEATHERED_CUT_COPPER);
        var grate = B.of(Material.WAXED_WEATHERED_COPPER_GRATE);
        var bridge = B.of(Material.WAXED_CUT_COPPER);
        var stripe = B.of(Material.YELLOW_TERRACOTTA);
        var light = B.lit(Material.WAXED_WEATHERED_COPPER_BULB);
        var archA = B.stairs(Material.DEEPSLATE_BRICK_STAIRS, r.east() ? BlockFace.NORTH : BlockFace.WEST, true);
        var archB = B.stairs(Material.DEEPSLATE_BRICK_STAIRS, r.east() ? BlockFace.SOUTH : BlockFace.EAST, true);
        boolean dark = (r.seed() & 4) != 0;
        for (int a = start; a <= end; a++) {
            if (r.crossing() && Math.abs(a) <= 2) {
                // Leave the old banks intact. Cut through both retaining walls on a dry bridge.
                out.fill(r.wx(a,-1), Y, r.wz(a,-1), r.wx(a,1), Y, r.wz(a,1), path);
                out.fill(r.wx(a,-1), Y+1, r.wz(a,-1), r.wx(a,1), Y+3, r.wz(a,1), B.AIR);
                continue;
            }
            int phase = ((int) (r.seed() >> 8) + a) & 31;
            boolean rib = phase % 8 == 0;
            out.fill(r.wx(a,-3), Y, r.wz(a,-3), r.wx(a,3), Y+4, r.wz(a,3), lining);
            out.fill(r.wx(a,-2), Y+1, r.wz(a,-2), r.wx(a,2), Y+3, r.wz(a,2), B.AIR);
            out.fill(r.wx(a,-2), Y, r.wz(a,-2), r.wx(a,1), Y, r.wz(a,1), tiles);
            out.set(r.wx(a,0), Y, r.wz(a,0), path);
            out.set(r.wx(a,2), Y, r.wz(a,2), grate);
            if (r.wet(a)) {
                out.fill(r.wx(a,WATER_EDGE), Y-1, r.wz(a,WATER_EDGE), r.wx(a,-1), Y-1, r.wz(a,-1), moss);
                out.fill(r.wx(a,WATER_EDGE), Y, r.wz(a,WATER_EDGE), r.wx(a,-1), Y, r.wz(a,-1), B.WATER);
            } else {
                out.set(r.wx(a,-1), Y, r.wz(a,-1), bridge);
                if (r.exit(a) && (!r.exit(a - 1) || !r.exit(a + 1)))
                    out.fill(r.wx(a,-2), Y, r.wz(a,-2), r.wx(a,2), Y, r.wz(a,2), stripe);
            }
            out.set(r.wx(a,-3), Y+2, r.wz(a,-3), rib ? grate : pipe);
            out.set(r.wx(a,3), Y+1, r.wz(a,3), rib ? bridge : pipe);
            out.set(r.wx(a,-2), Y+3, r.wz(a,-2), archA);
            out.set(r.wx(a,2), Y+3, r.wz(a,2), archB);
            if (rib) {
                out.set(r.wx(a,-1), Y+3, r.wz(a,-1), archA);
                out.set(r.wx(a,1), Y+3, r.wz(a,1), archB);
                if (phase == 0 && !dark) out.set(r.wx(a,3), Y+2, r.wz(a,3), light);
            } else if (phase == 3 || phase == 12) {
                out.set(r.wx(a,-3), Y+1, r.wz(a,-3), moss);
                out.set(r.wx(a,-1), Y+3, r.wz(a,-1), B.of(Material.HANGING_ROOTS));
            } else if (phase == 21 && dark) {
                out.set(r.wx(a,1), Y+3, r.wz(a,1), B.COBWEB);
            }
        }
        if (r.shaft() != null) r.shaft().render(out);
    }

    /** Two entrances, a blind corner and an inspection window. The machinery breaks the line of sight. */
    static void bypass(Canvas out, Run r) {
        var f = new Frame(out, r.wx(-7, 3), r.wz(-7, 3), 15, 7, r.east() ? BlockFace.NORTH : BlockFace.WEST);
        var brick = B.of(Material.DEEPSLATE_BRICKS);
        var copper = B.of(Material.WAXED_WEATHERED_CUT_COPPER);
        var tiles = B.of(Material.DEEPSLATE_TILES);
        boolean failed = (r.seed() & 8) != 0;
        f.fill(0, Y, 0, 14, Y+3, 6, brick);
        f.fill(1, Y, 3, 13, Y, 5, tiles);
        f.fill(1, Y+1, 3, 13, Y+3, 5, B.AIR);
        for (int u : new int[]{3, 11}) {
            f.fill(u-1, Y, 0, u+1, Y, 2, tiles);
            f.fill(u-1, Y+1, 0, u+1, Y+3, 2, B.AIR);
            f.fill(u-1, Y+3, 0, u+1, Y+3, 0, copper);
            f.set(u, Y+2, 6, failed ? B.of(Material.MOSSY_STONE_BRICKS) : B.lit(Material.WAXED_OXIDIZED_COPPER_BULB));
        }
        f.fill(5, Y+1, 0, 9, Y+1, 2, copper);
        f.fill(5, Y+3, 0, 9, Y+3, 2, copper);
        f.fill(6, Y+2, 0, 8, Y+2, 2, B.of(Material.WAXED_WEATHERED_COPPER_GRATE));
        f.fill(5, Y+2, 6, 9, Y+2, 6, copper);
        for (int u : new int[]{5, 9}) {
            f.set(u, Y+1, 3, B.of(failed ? Material.MOSSY_COBBLESTONE : Material.CAULDRON));
            f.set(u, Y+2, 3, B.facing(Material.TRIPWIRE_HOOK, BlockFace.SOUTH));
        }
        if (failed) f.set(7, Y+3, 4, B.COBWEB);
        else f.set(7, Y+3, 4, B.of(Material.SEA_LANTERN));
    }

    /** Dry distribution chambers with paired pumps, corroded sumps and occasional maintenance supplies. */
    static void chamber(Canvas out, Hub h) {
        int x = h.x(), z = h.z();
        var brick = B.of(Material.DEEPSLATE_BRICKS);
        var pipe = B.of(h.style() % 2 == 0 ? Material.WAXED_WEATHERED_CUT_COPPER : Material.WAXED_CUT_COPPER);
        var grate = B.of(Material.WAXED_WEATHERED_COPPER_GRATE);
        out.fill(x-4, Y, z-4, x+4, Y+4, z+4, brick);
        out.fill(x-4, Y, z-4, x+4, Y, z+4, B.of(Material.DEEPSLATE_TILES));
        out.fill(x-3, Y+1, z-3, x+3, Y+3, z+3, B.AIR);
        for (int side : new int[]{-1,1}) {
            if (side*x < SewerGrid.EDGE) out.fill(x+side*4, Y+1, z-2, x+side*4, Y+3, z+2, B.AIR);
            if (side*z < SewerGrid.EDGE) out.fill(x-2, Y+1, z+side*4, x+2, Y+3, z+side*4, B.AIR);
            for (int t : new int[]{-1,1}) {
                int px = x+side*3, pz = z+t*3;
                out.fill(px, Y+1, pz, px, Y+3, pz, pipe);
                if (side > 0 || t > 0) out.set(px, Y+2, pz, grate); // NW pillar supports the wayfinding sign.
                if (h.style() <= 2 && side == -t) {
                    out.set(px-side, Y+1, pz, B.of(Material.BLAST_FURNACE));
                    out.set(px-side, Y+2, pz, B.of(Material.GRINDSTONE));
                } else if (h.style() >= 4) {
                    out.set(px-side, Y, pz, grate);
                    out.set(px, Y+3, pz-t, B.of(Material.HANGING_ROOTS));
                }
            }
        }
        if (h.style() < 4) out.set(x, Y+4, z, B.of(Material.SEA_LANTERN));
        else out.set(x-3, Y+2, z+3, B.lit(Material.WAXED_OXIDIZED_COPPER_BULB));
        if (h.locker()) out.container(x+2, Y+1, z+2, B.facing(Material.BARREL, BlockFace.NORTH), PlaceType.SUBLEVEL);
    }

    /** Stop short of the cellars' floor at Y 59. The coloured line turns into the collector. */
    static void branches(Canvas out) {
        for (var link : SewerTransfers.LINKS) {
            int x = link.x(), z = link.z(), end = SewerGrid.junction(link);
            if (out instanceof ChunkCanvas c && !c.touches(x-2, z, x+2, end)) continue;
            var colour = B.of(MetroNetwork.concrete(link.stop().line()));
            var brick = B.of(Material.DEEPSLATE_BRICKS);
            out.fill(x-2, Y, z, x+2, Y+3, end-3, brick);
            out.fill(x-1, Y+1, z, x+1, Y+3, end-2, B.AIR);
            out.fill(x-1, Y, z, x+1, Y, end-3, B.of(Material.DEEPSLATE_TILES));
            out.fill(x, Y, z, x, Y, end, colour);
            for (int i = z; i <= end-3; i++) {
                out.set(x-2, Y+1, i, colour);
                if ((i-z) % 10 == 0) out.set(x+2, Y+2, i, B.of(Material.SEA_LANTERN));
            }
        }
    }
}
