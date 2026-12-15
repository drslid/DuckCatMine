package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Surface finish for new streets only. The original ground remains the baseline for old renovation plans. */
final class StreetDetails {
    private static final int CURB = CityLayout.ROAD_HALF + 1;

    private StreetDetails() {
    }

    /** Signed distance from the nearest avenue, including the negative quadrants. */
    static int offset(int coordinate) {
        return Math.floorMod(coordinate, CityLayout.CELL) - CityLayout.CELL / 2;
    }

    /** null leaves the worn asphalt and the original zebra markings visible. */
    static Material paving(int dx, int dz) {
        boolean alongX = Math.abs(dx) > Math.abs(dz);
        int along = alongX ? dx : dz, lane = alongX ? dz : dx;
        int distance = Math.abs(along), side = Math.abs(lane);
        if (side == CURB) {
            if (distance >= 5 && distance <= 7) return Material.YELLOW_TERRACOTTA;
            return distance % 6 == 0 ? Material.STONE_BRICKS : Material.POLISHED_ANDESITE;
        }
        if (side > CityLayout.ROAD_HALF || distance <= CityLayout.ROAD_HALF) return null;
        // Right-hand traffic. Only the half of the carriageway arriving at a crossing gets a stop bar.
        if (distance == 8 && (alongX ? along * lane < 0 : along * lane > 0)) return Material.WHITE_CONCRETE;
        if (side == CityLayout.ROAD_HALF && (distance == 12 || distance == 23))
            return Material.WAXED_WEATHERED_COPPER_GRATE;
        if (lane == -1 && along == 16) return Material.CHISELED_POLISHED_BLACKSTONE;
        return null;
    }

    static void column(Canvas canvas, CityLayout layout, int x, int z) {
        int dx = offset(x), dz = offset(z);
        int rx = Math.abs(dx), rz = Math.abs(dz);
        if (Math.min(rx, rz) > CURB || Metro.entrance(x, z)) return;
        int y = Terrain.CITY_Y;
        Material paving = paving(dx, dz);
        if (paving != null) canvas.set(x, y, z, B.of(paving));
        int radius = Math.max(Math.abs(x), Math.abs(z));
        if (radius <= 40 || radius >= CityLayout.CITY_EDGE) return;
        // Keep the inner sidewalk open. Avoid zebra landings, lamp posts and the street trees.
        if (Math.min(rx, rz) != CURB || Math.max(rx, rz) < 8 || Math.max(rx, rz) > 10) return;
        boolean alongX = rz == CURB;
        int distance = alongX ? rx : rz;
        int mx = alongX ? x - dx + Integer.signum(dx) * 9 : x;
        int mz = alongX ? z : z - dz + Integer.signum(dz) * 9;
        long h = CityLayout.mix(layout.seed() ^ 0xB34CL, mx, mz);
        if ((h & 7) == 0) {
            BlockFace back = alongX ? dz < 0 ? BlockFace.NORTH : BlockFace.SOUTH : dx < 0 ? BlockFace.WEST : BlockFace.EAST;
            canvas.set(x, y + 1, z, B.stairs(Material.SPRUCE_STAIRS, back, false));
        } else if ((h & 7) == 1 && distance == 9) {
            canvas.set(x, y + 1, z, B.of(Material.RED_NETHER_BRICK_WALL));
            canvas.set(x, y + 2, z, B.slab(Material.WAXED_CUT_COPPER_SLAB, false));
        }
    }

    /** Historical sockets used by FixtureService. Every candidate is 11 or 13 blocks from a crossing. */
    static boolean lampSocket(CityLayout layout, int x, int z) {
        int rx = Math.abs(offset(x)), rz = Math.abs(offset(z));
        if (Math.min(rx, rz) != CityLayout.ROAD_HALF + 2 || Math.floorMod(rx > rz ? x : z, 24) != 11
                || !CityLayout.urban(x, z) || Metro.entrance(x, z)) return false;
        if (!layout.modernStreets()) return true;
        var type = layout.streets().at(x, z);
        return (type == StreetPlan.Surface.WALK || type == StreetPlan.Surface.CURB)
                && Math.max(Math.abs(x), Math.abs(z)) < CityLayout.CITY_EDGE - 6;
    }

    static boolean doorstep(CityLayout layout, int x, int z) {
        for (var p : layout.placementsAt(x, z)) {
            if (!AccessKit.eligible(p.kind())) continue;
            Frame f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            int u = AccessKit.entry(p);
            if (f.worldX(u, -1) == x && f.worldZ(u, -1) == z) return true;
        }
        return false;
    }

    static void lamp(Canvas canvas, CityLayout layout, int x, int z, boolean decorate) {
        int y = Terrain.CITY_Y + 1;
        boolean alongX = Math.abs(offset(x)) > Math.abs(offset(z));
        long h = CityLayout.mix(layout.seed() ^ 0x7A11L, x, z);
        canvas.fill(x, y, z, x, y + 2, z, B.of(Material.POLISHED_DEEPSLATE_WALL));
        if ((h & 7) > 2) {
            canvas.set(x, y + 3, z, B.lantern(false));
            if (decorate) shade(canvas, x, z, alongX);
        } else if (!layout.modernStreets() && (h & 7) == 1) {
            // Folded arm above pedestrian head height, within its owning chunk.
            int tx = alongX ? x + ((x & 15) > 8 ? -1 : 1) : x;
            int tz = alongX ? z : z + ((z & 15) > 8 ? -1 : 1);
            // A folded arm may be above the neighbouring doorway even when its post is clear.
            if (canvas instanceof ChunkCanvas && doorstep(layout, tx, tz)) return;
            canvas.set(tx, y + 2, tz, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
            canvas.set(tx, y + 3, tz, B.of(Material.BLACK_STAINED_GLASS));
        }
    }

    /** Reproduce the entire original post before proposing removal, including the overwritten eave. */
    static BuildingUpgrade.Batch blockedLamp(World world, CityLayout layout, Placement p) {
        if (!HomeInteriors.supports(p) || p.kind() == CityLayout.Kind.APARTMENT) return null;
        Frame f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        int u = AccessKit.entry(p), x = f.worldX(u, -1), z = f.worldZ(u, -1);
        if (!lampSocket(layout, x, z) || !layout.placementsAt(x, z).contains(p)) return null;
        int dx = f.worldX(u, 0), dz = f.worldZ(u, 0);
        if (!world.isChunkLoaded(dx >> 4, dz >> 4)) return null;
        for (int h = 1; h <= 2; h++) {
            var data = world.getBlockAt(dx, p.floorY() + h, dz).getBlockData();
            if (!(data instanceof Door door) || door.getMaterial() != Material.OAK_DOOR || door.getFacing() != p.front()
                    || door.getHalf() != (h == 1 ? Bisected.Half.BOTTOM : Bisected.Half.TOP)) return null;
        }
        var post = new BlueprintCanvas();
        lamp(post, layout, x, z, true);
        var house = new BlueprintCanvas();
        UrbanDetails.decorate(p, house);
        var edits = new ArrayList<BuildingUpgrade.Edit>();
        for (var entry : post.blocks.entrySet()) {
            var at = entry.getKey();
            if (!world.isChunkLoaded(at.x() >> 4, at.z() >> 4)) return null;
            var actual = world.getBlockAt(at.x(), at.y(), at.z()).getBlockData();
            if (!actual.equals(entry.getValue())) return null;
            edits.add(new BuildingUpgrade.Edit(at, actual, house.blocks.getOrDefault(at, B.AIR), null));
        }
        return new BuildingUpgrade.Batch(List.copyOf(edits));
    }

    /** A rusted hood with an amber lens. The only light is the original lamp managed by FixtureService. */
    static void shade(Canvas out, int x, int z, boolean alongX) {
        int radius = Math.max(Math.abs(x), Math.abs(z));
        if (radius <= 40 || radius >= CityLayout.CITY_EDGE - 6) return;
        int sx = alongX ? x : x - Integer.signum(offset(x));
        int sz = alongX ? z - Integer.signum(offset(z)) : z;
        if (Metro.entrance(sx, sz)) return;
        int y = Terrain.CITY_Y + 4;
        out.fill(x, y + 1, z, sx, y + 1, sz, B.slab(Material.WAXED_EXPOSED_CUT_COPPER_SLAB, false));
        out.set(sx, y, sz, B.pane(Material.ORANGE_STAINED_GLASS_PANE, alongX));
    }
}
