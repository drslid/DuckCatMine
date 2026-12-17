package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.duckcatmine.apocalypse.scenario.city.StructureLibrary.Garage;

/** Thin opaque surfaces behind the exterior walls. A broken window still looks into the dark.
 * The room footprint, rather than the glass material, distinguishes a façade from an indoor partition. */
final class EclipseFacade {
    private static final double EDGE = 1.0 / 128;
    private EclipseFacade() {}

    static Placement building(CityLayout city, int x, int y, int z) {
        for (var p : city.placementsAt(x, z)) {
            if (EclipseRoom.at(p, x, y, z, garage(p)) == EclipseRoom.INSIDE) return p;
        }
        return null;
    }

    static Garage garage(Placement p) {
        return HomeRepairs.porch(p) ? StructureLibrary.garage(p.seed()) : null;
    }

    static List<BoundingBox> panels(Placement p, Garage garage) {
        var result = new ArrayList<BoundingBox>();
        int base = p.floorY(), roof = base + BuildingPower.envelope(p).height() + 2;
        // Include dormers and the high stained glass of the church, even above the walkable floors.
        if (p.kind() == Kind.SHOP) roof = Math.max(roof, base + 14);
        if (garage != null) roof = base + 19;
        if (RowAttics.supports(p)) roof = RowAttics.floorY(p) + 10;
        int split = garage != null ? 6 : p.kind() == Kind.FIRE_STATION ? 8 : 0;
        outline(result, p, garage, 1, base - 4, split == 0 ? roof : base + split);
        if (split != 0) outline(result, p, garage, split, base + split, garage == null ? roof : base + 10);
        if (garage != null) outline(result, p, garage, 11, base + 10, roof);
        if (RowAttics.supports(p) && (p.seed() & 4) != 0) {
            // The central dormer is recessed by one block. Mask the sill immediately behind its glass.
            var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            int mid = p.width() / 2, low = RowAttics.floorY(p) + 1;
            int x = f.worldX(mid, 1) + Math.max(0, p.front().getModX());
            int z = f.worldZ(mid, 1) + Math.max(0, p.front().getModZ());
            result.add(wall(x, z, x + Math.abs(p.front().getModZ()), z + Math.abs(p.front().getModX()), low, low + 2));
        }
        result.add(new BoundingBox(p.minX(), roof, p.minZ(), p.maxX() + 1, roof + EDGE, p.maxZ() + 1));
        return result;
    }

    /** Expand the walkable area by one wall course, then merge collinear edges. No chunk reads.
     * This keeps the garage recess, balcony and the space between the two station shops outside. */
    private static void outline(List<BoundingBox> out, Placement p, Garage garage, int level, int low, int high) {
        int width = p.maxX() - p.minX() + 1, depth = p.maxZ() - p.minZ() + 1;
        boolean[][] footprint = new boolean[width][depth];
        for (int x = 1; x < width - 1; x++) for (int z = 1; z < depth - 1; z++) {
            if (EclipseRoom.at(p, p.minX() + x, p.floorY() + level, p.minZ() + z, garage) != EclipseRoom.INSIDE)
                continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                footprint[x + dx][z + dz] = true;
        }
        edges(out, p, footprint, low, high, true);
        edges(out, p, footprint, low, high, false);
    }

    /** Scan both axes, including the empty strip just beyond the last row. */
    private static void edges(List<BoundingBox> out, Placement p, boolean[][] cells, int low, int high, boolean alongX) {
        int rows = alongX ? cells[0].length : cells.length;
        int length = alongX ? cells.length : cells[0].length;
        for (int row = 0; row <= rows; row++) {
            int start = -1;
            for (int i = 0; i <= length; i++) {
                boolean before = i < length && row > 0 && (alongX ? cells[i][row - 1] : cells[row - 1][i]);
                boolean after = i < length && row < rows && (alongX ? cells[i][row] : cells[row][i]);
                if (before != after) {
                    if (start < 0) start = i;
                } else if (start >= 0) {
                    int x = p.minX(), z = p.minZ();
                    out.add(alongX ? wall(x + start, z + row, x + i, z + row, low, high)
                                   : wall(x + row, z + start, x + row, z + i, low, high));
                    start = -1;
                }
            }
        }
    }

    private static BoundingBox wall(int x, int z, int endX, int endZ, int low, int high) {
        return new BoundingBox(x - EDGE, low - EDGE, z - EDGE, endX + EDGE, high + EDGE, endZ + EDGE);
    }

    /** Unmapped shelters such as a player-built cabin. Stop at open sky or at the loaded edge.
     * Ignore single gaps in the roof, and never put a screen across a long covered hallway. */
    static List<BoundingBox> shelter(int x, int y, int z, BiPredicate<Integer, Integer> covered) {
        int west = reach(x, z, -1, 0, covered), east = reach(x, z, 1, 0, covered);
        int north = reach(x, z, 0, -1, covered), south = reach(x, z, 0, 1, covered);
        int x0 = x - west + 1, x1 = x + east, z0 = z - north + 1, z1 = z + south;
        var out = new ArrayList<BoundingBox>();
        if (west <= 10) out.add(wall(x0, z0, x0, z1, y - 4, y + 10));
        if (east <= 10) out.add(wall(x1, z0, x1, z1, y - 4, y + 10));
        if (north <= 10) out.add(wall(x0, z0, x1, z0, y - 4, y + 10));
        if (south <= 10) out.add(wall(x0, z1, x1, z1, y - 4, y + 10));
        return out;
    }

    private static int reach(int x, int z, int dx, int dz, BiPredicate<Integer, Integer> covered) {
        for (int i = 2; i <= 10; i++) {
            if (!covered.test(x + i * dx, z + i * dz) && !covered.test(x + (i + 1) * dx, z + (i + 1) * dz))
                return i;
        }
        return 11;
    }
}
