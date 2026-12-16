package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.TrapDoor;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;

/** Side exits from a collector. The public strip ends five blocks from the historical street axis. */
final class Manholes {
    private static final int WALL = 3;
    private static final int FLOOR = CityLayout.SUBLEVEL_Y;
    private static final int STREET = Terrain.CITY_Y;
    static final Material COVER = Material.WAXED_OXIDIZED_COPPER_TRAPDOOR;

    private Manholes() {}

    /** Prefer pavement, then paths and verges. Keep both junctions and the middle service connection clear. */
    static Shaft along(CityLayout city, int mx, int mz, boolean east) {
        long hash = CityLayout.mix(city.seed() ^ 0xD12A1L, mx, mz);
        Shaft best = null;
        int bestScore = 0;
        for (int i = 0; i < 32; i++) {
            int pick = (int) (hash + i) & 31;
            int offset = (7 + (pick >> 2)) * ((pick & 2) == 0 ? 1 : -1);
            int side = (pick & 1) == 0 ? 1 : -1;
            for (int depth = 5; depth > WALL; depth--) {
                Shaft shaft = new Shaft(east ? mx + offset : mx, east ? mz : mz + offset, east, side, depth);
                int score = shaft.score(city);
                if (score > bestScore) {
                    if (score == 4) return shaft;
                    best = shaft;
                    bestScore = score;
                }
            }
        }
        return best;
    }

    private static boolean approach(CityLayout city, int x, int z) {
        for (var p : city.cell(CityLayout.cellOf(x), CityLayout.cellOf(z)).placements()) {
            if (x >= p.minX() && x <= p.maxX() && z >= p.minZ() && z <= p.maxZ()) return true;
            if (p.kind() == CityLayout.Kind.YARD || p.kind() == CityLayout.Kind.PARK) continue;
            Frame f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            int u = AccessKit.entry(p);
            int dx = x - f.worldX(u, 0), dz = z - f.worldZ(u, 0);
            int nx = p.front().getModX(), nz = p.front().getModZ();
            int step = dx * nx + dz * nz;
            if (step > 0 && step <= AccessKit.MARGIN && Math.abs(dx * nz - dz * nx) <= 1) return true;
        }
        return false;
    }

    record Shaft(int axisX, int axisZ, boolean east, int side, int depth) {
        int x() { return x(depth); }
        int z() { return z(depth); }
        private int x(int distance) { return axisX + (east ? 0 : side * distance); }
        private int z(int distance) { return axisZ + (east ? side * distance : 0); }

        private int score(CityLayout city) {
            if (!city.modernStreets() && depth != 5) return 0;
            int score = 4;
            for (int i = -1; i <= 1; i++) {
                int dx = east ? i : 0, dz = east ? 0 : i;
                int x = x() + dx, z = z() + dz;
                if (!CityLayout.urban(x, z) || StreetDetails.lampSocket(city, x, z)) return 0;
                if (city.modernStreets()) {
                    int surface = switch (city.streets().at(x, z)) {
                        case WALK -> 4;
                        case PATH -> 3;
                        case VERGE -> 2;
                        case LOT -> 1;
                        default -> 0;
                    };
                    if (surface == 0) return 0;
                    score = Math.min(score, surface);
                }
                for (int d = WALL; d <= depth; d++)
                    if (Metro.entrance(x(d) + dx, z(d) + dz)) return 0;
                if (approach(city, x, z)) return 0;
            }
            return score;
        }

        /** In the local frame v=0 is the mouth in the wall and u=1 runs out to the ladder. */
        void render(Canvas out) {
            int ax = Math.min(x(WALL), x()) - (east ? 1 : 0);
            int az = Math.min(z(WALL), z()) - (east ? 0 : 1);
            int end = depth - WALL;
            BlockFace front = east ? (side > 0 ? BlockFace.NORTH : BlockFace.SOUTH)
                                   : (side > 0 ? BlockFace.WEST : BlockFace.EAST);
            if (out instanceof ChunkCanvas c && !c.touches(ax, az, ax + (east ? 2 : end), az + (east ? end : 2))) return;
            Frame f = new Frame(out, ax, az, 3, end + 1, front);
            var masonry = B.of(Material.DEEPSLATE_BRICKS);
            var stripe = B.of(Material.YELLOW_TERRACOTTA);
            var light = B.lit(Material.WAXED_OXIDIZED_COPPER_BULB);
            f.fill(0, FLOOR, 0, 2, FLOOR + 4, end, masonry);
            f.fill(1, FLOOR + 1, 0, 1, FLOOR + 3, end, B.AIR);
            f.fill(1, FLOOR, 0, 1, FLOOR, end, stripe);
            f.set(0, FLOOR + 2, 0, light);
            f.set(2, FLOOR + 2, 0, stripe);
            f.fill(0, FLOOR + 4, end, 2, STREET - 1, end, masonry);
            // A hand-operated copper cover, flush with the pavement. With matching facings its
            // open leaf continues the ladder through the last block, leaving the opposite side free.
            f.fill(1, FLOOR + 1, end, 1, STREET - 1, end, B.facing(Material.LADDER, BlockFace.EAST));
            TrapDoor hatch = (TrapDoor) B.facing(COVER, BlockFace.EAST);
            hatch.setHalf(Bisected.Half.TOP);
            hatch.setOpen(false);
            f.set(0, STREET, end, stripe);
            f.set(1, STREET, end, hatch);
            f.set(2, STREET, end, light);
            f.fill(0, STREET + 1, end, 2, STREET + 2, end, B.AIR);
        }

        void verify(BlueprintCanvas plan) {
            if (!(at(plan, x(), STREET, z()) instanceof TrapDoor hatch) || hatch.getMaterial() != COVER
                    || hatch.isOpen() || hatch.isWaterlogged() || hatch.getHalf() != Bisected.Half.TOP)
                throw new IllegalStateException("Missing flush manhole cover " + this);
            BlockFace face = hatch.getFacing();
            int dx = face.getModX(), dz = face.getModZ();
            if ((dx != 0) != east) throw new IllegalStateException("Ladder facing the tunnel " + this);
            for (int i = -1; i <= 1; i++) {
                int x = x() + i * dx, z = z() + i * dz;
                if (i != 0 && !at(plan, x, STREET, z).getMaterial().isSolid()
                        || !at(plan, x, STREET + 1, z).getMaterial().isAir()
                        || !at(plan, x, STREET + 2, z).getMaterial().isAir())
                    throw new IllegalStateException("Blocked landing " + this);
            }
            for (int y = FLOOR + 1; y < STREET; y++) {
                BlockData rung = at(plan, x(), y, z());
                if (rung.getMaterial() != Material.LADDER || ((Directional) rung).getFacing() != face
                        || !at(plan, x() - dx, y, z() - dz).getMaterial().isSolid())
                    throw new IllegalStateException("Broken ladder at " + y + " in " + this);
            }
            for (int d = WALL; d <= depth; d++)
                if (!at(plan, x(d), FLOOR, z(d)).getMaterial().isSolid()
                        || d < depth && (!at(plan, x(d), FLOOR + 1, z(d)).getMaterial().isAir()
                        || !at(plan, x(d), FLOOR + 2, z(d)).getMaterial().isAir()))
                    throw new IllegalStateException("Blocked sewer exit " + this);
        }

        private static BlockData at(BlueprintCanvas plan, int x, int y, int z) {
            return plan.blocks.getOrDefault(new Pos(x, y, z), B.AIR);
        }
    }
}
