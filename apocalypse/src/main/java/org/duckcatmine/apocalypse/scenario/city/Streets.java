package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

/** Street surfaces and furniture: road markings, lamps, trees, parked cars, barricades and rubble. */
public final class Streets {
    private static final Material[] CAR_COLORS = {Material.WHITE_CONCRETE, Material.BLACK_CONCRETE, Material.RED_CONCRETE,
            Material.BLUE_CONCRETE, Material.LIGHT_GRAY_CONCRETE, Material.GREEN_CONCRETE, Material.YELLOW_CONCRETE,
            Material.CYAN_CONCRETE, Material.GRAY_CONCRETE, Material.BROWN_CONCRETE};
    private static final BlockData ASPHALT = B.of(Material.GRAY_CONCRETE);
    private static final BlockData LINE = B.of(Material.YELLOW_CONCRETE);
    private static final BlockData STRIPE = B.of(Material.WHITE_CONCRETE);
    private static final BlockData POST = B.of(Material.POLISHED_DEEPSLATE_WALL);
    private static final BlockData LAMP = B.lantern(false);

    private Streets() {
    }

    /** A whole avenue, indexed in the direction of travel from 0 to 1200, with lanes around the centre line. */
    public record Axis(boolean alongX, int line, int direction) {
        public static final int LENGTH = 2 * CityLayout.CITY_EDGE;

        public int x(int travelled, int lane) {
            return alongX ? direction * (travelled - CityLayout.CITY_EDGE) : line + lane;
        }

        public int z(int travelled, int lane) {
            return alongX ? line + lane : direction * (travelled - CityLayout.CITY_EDGE);
        }

        public int travelled(int x, int z) {
            return CityLayout.CITY_EDGE + direction * (alongX ? x : z);
        }

        public int lateral(int x, int z) {
            return Math.abs(line - (alongX ? z : x));
        }

        public String label() {
            if (alongX) return (direction > 0 ? "Ouest → Est" : "Est → Ouest") + " · Z " + line;
            return (direction > 0 ? "Nord → Sud" : "Sud → Nord") + " · X " + line;
        }

        /** All avenues are eligible, including the two bordering the central square on each axis. */
        public static List<Axis> avenues() {
            List<Axis> result = new ArrayList<>();
            for (int line = -CityLayout.CITY_EDGE + CityLayout.CELL; line < CityLayout.CITY_EDGE; line += CityLayout.CELL)
                for (boolean alongX : new boolean[]{true, false})
                    for (int direction : new int[]{1, -1}) result.add(new Axis(alongX, line, direction));
            return List.copyOf(result);
        }
    }

    static BlockData road(int x, int z, int rx, int rz, int noise) {
        boolean crossing = rx <= CityLayout.ROAD_HALF && rz <= CityLayout.ROAD_HALF;
        if (!crossing) {
            boolean alongX = rz <= CityLayout.ROAD_HALF;
            int across = alongX ? rz : rx;
            int toCrossing = alongX ? rx : rz;
            int along = alongX ? x : z;
            int side = alongX ? z : x;
            if (toCrossing >= CityLayout.ROAD_HALF + 2 && toCrossing <= CityLayout.ROAD_HALF + 4) {
                if (Math.floorMod(side, 2) == 0 && noise > 120) return STRIPE;
            } else if (across == 0 && Math.floorMod(along, 6) < 3 && noise > 90) {
                return LINE;
            }
        }
        return asphalt(noise);
    }

    static BlockData asphalt(int noise) {
        if (noise < 40) return B.of(Material.ANDESITE);
        if (noise < 58) return B.of(Material.COBBLESTONE);
        if (noise < 66) return B.of(Material.GRAVEL);
        if (noise < 72) return B.of(Material.COARSE_DIRT);
        return ASPHALT;
    }

    static BlockData sidewalk(int noise) {
        if (noise < 90) return B.of(Material.STONE_BRICKS);
        if (noise < 130) return B.of(Material.CRACKED_STONE_BRICKS);
        if (noise < 145) return B.of(Material.MOSSY_STONE_BRICKS);
        return B.of(Material.SMOOTH_STONE);
    }

    static void furnish(Canvas canvas, CityLayout layout, int x0, int z0) {
        int y = Terrain.CITY_Y + 1;
        long seed = layout.seed();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                if (!CityLayout.urban(x, z) || Metro.entrance(x, z)) continue;
                if (layout.modernStreets()) {
                    if (canvas instanceof ChunkCanvas) StreetFinish.column(canvas, layout, x, z);
                    continue;
                }
                if (canvas instanceof ChunkCanvas) {
                    StreetDetails.column(canvas, layout, x, z);
                    boulevard(canvas, layout, x, z);
                }
                int rx = CityLayout.roadDistance(x), rz = CityLayout.roadDistance(z);
                long h = CityLayout.mix(seed ^ 0x7A11L, x, z);
                boolean sidewalkX = rz == CityLayout.ROAD_HALF + 2 && rx > CityLayout.ROAD_HALF + 6;
                boolean sidewalkZ = rx == CityLayout.ROAD_HALF + 2 && rz > CityLayout.ROAD_HALF + 6;
                if ((sidewalkX && Math.floorMod(x, 24) == 11) || (sidewalkZ && Math.floorMod(z, 24) == 11)) {
                    canvas.fill(x, y, z, x, y + 2, z, POST);
                    if ((h & 7) > 2) {
                        canvas.set(x, y + 3, z, LAMP);
                        if (canvas instanceof ChunkCanvas) StreetDetails.shade(canvas, x, z, sidewalkX);
                    } else if ((h & 7) == 1) {
                        // Folded arm above pedestrian head height, within its owning chunk.
                        int tx = sidewalkX ? x + ((x & 15) > 8 ? -1 : 1) : x;
                        int tz = sidewalkZ ? z + ((z & 15) > 8 ? -1 : 1) : z;
                        canvas.set(tx, y + 2, tz, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
                        canvas.set(tx, y + 3, tz, B.of(Material.BLACK_STAINED_GLASS));
                    }
                    continue;
                }
                boolean onRoad = rx <= CityLayout.ROAD_HALF || rz <= CityLayout.ROAD_HALF;
                if (onRoad && (h & 1023) < 4) canvas.set(x, y, z, B.slab(Material.COBBLESTONE_SLAB, false));
            }
        }
        for (List<TreeBlock> tree : streetTrees(layout, x0, z0)) {
            for (TreeBlock block : tree) canvas.set(block.x(), block.y(), block.z(), block.data());
        }
        int half = CityLayout.CELL / 2;
        for (int line = Math.floorDiv(z0 - 4 - half, CityLayout.CELL); line <= Math.floorDiv(z0 + 19 - half, CityLayout.CELL); line++) {
            int zc = line * CityLayout.CELL + half;
            for (int seg = Math.floorDiv(x0 - 40 - half, CityLayout.CELL); seg <= Math.floorDiv(x0 + 40 - half, CityLayout.CELL); seg++)
                segment(canvas, layout, seg * CityLayout.CELL + half, zc, true, y);
        }
        for (int line = Math.floorDiv(x0 - 4 - half, CityLayout.CELL); line <= Math.floorDiv(x0 + 19 - half, CityLayout.CELL); line++) {
            int xc = line * CityLayout.CELL + half;
            for (int seg = Math.floorDiv(z0 - 40 - half, CityLayout.CELL); seg <= Math.floorDiv(z0 + 40 - half, CityLayout.CELL); seg++)
                segment(canvas, layout, xc, seg * CityLayout.CELL + half, false, y);
        }
    }

    /** Half-height curbs stop before zebra landings. Keep both traffic lanes and M1 clear. */
    private static void boulevard(Canvas out, CityLayout layout, int x, int z) {
        int dx = StreetDetails.offset(x), dz = StreetDetails.offset(z);
        int radius = Math.max(Math.abs(x), Math.abs(z));
        if (radius < 40 || radius >= CityLayout.CITY_EDGE - 6) return;
        int y = Terrain.CITY_Y;
        if (dx == 0 && dz == 0) {
            // The 48-block grid centres every intersection at local chunk (8,8).
            // Leave a two-block route on each axis, even around a burned-out vehicle.
            long seed = CityLayout.mix(layout.seed() ^ 0x9135L, x, z);
            int roll = Math.floorMod(seed, 100);
            if (roll < 16) {
                BlockFace front = switch ((int) (seed >>> 12) & 3) {
                    case 1 -> BlockFace.EAST;
                    case 2 -> BlockFace.SOUTH;
                    case 3 -> BlockFace.WEST;
                    default -> BlockFace.NORTH;
                };
                var p = new CityLayout.Placement(CityLayout.Kind.RUIN, x - 3, z - 3, 4, 3, front, seed, y + 1);
                StructureLibrary.render("wrecks", p, new Frame(out, p.minX(), p.minZ(), 4, 3, front), PlaceType.GARAGE);
                out.set(x + 1, y, z - 2, B.of(Material.BLACKSTONE));
                out.set(x + 2, y + 1, z - 2, B.slab(Material.COBBLED_DEEPSLATE_SLAB, false));
            } else if (roll < 23) {
                // A shallow sinkhole with a broken rim and an open ramp on every side.
                for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
                    int d = i * i + j * j;
                    if (d <= 2) {
                        out.set(x + i, y, z + j, B.AIR);
                        out.set(x + i, y - 1, z + j, B.of(d == 0 ? Material.MUD : Material.ROOTED_DIRT));
                    } else if (d <= 5) out.set(x + i, y, z + j, B.slab(Material.ANDESITE_SLAB, false));
                }
                out.set(x, y, z, B.of(Material.SHORT_GRASS));
            }
            return;
        }
        boolean alongX = Math.abs(dx) > Math.abs(dz);
        int line = alongX ? z - dz : x - dx;
        int lane = Math.abs(alongX ? dz : dx);
        int distance = Math.abs(alongX ? dx : dz);
        if (lane == CityLayout.ROAD_HALF + 1 && distance >= 12 && distance <= 23) {
            out.set(x, y + 1, z, B.slab(Material.SMOOTH_STONE_SLAB, false));
        }
        if (lane == CityLayout.ROAD_HALF || lane == CityLayout.ROAD_HALF + 1) {
            StreetVerge verge = StreetVerge.at(layout.seed(), x, z);
            if (verge != null) verge.draw(out, layout.seed(), x, z);
        }
        if (lane != 0 || distance < 10 || distance > 21 || Math.floorMod(line - 24, 144) != 0) return;
        long seed = CityLayout.mix(layout.seed(), x, z);
        if (distance == 10 || distance == 21 || (seed & 7) > 3) {
            out.set(x, y + 1, z, B.slab(Material.STONE_BRICK_SLAB, false));
        } else {
            out.set(x, y, z, B.of(Material.ROOTED_DIRT));
            out.set(x, y + 1, z, (seed & 3) == 0 ? B.leaves(Material.AZALEA_LEAVES) : B.of(Material.SHORT_GRASS));
        }
    }

    /** One road stretch from a crossing at (sx, sz) to the next one along x or z. */
    private static void segment(Canvas canvas, CityLayout layout, int sx, int sz, boolean alongX, int y) {
        int mx = alongX ? sx + CityLayout.CELL / 2 : sx, mz = alongX ? sz : sz + CityLayout.CELL / 2;
        if (!CityLayout.urban(mx, mz) || Math.max(Math.abs(mx), Math.abs(mz)) > CityLayout.CITY_EDGE - 4) return;
        long h = CityLayout.mix(layout.seed() ^ (alongX ? 0xCA5L : 0xCA6L), sx, sz);
        // Parked cars must retain the placement probabilities of their original street plans.
        Sector sector = layout.cell(CityLayout.cellOf(mx), CityLayout.cellOf(mz)).sector();
        int chance = switch (sector) {
            case DOWNTOWN, MEDICAL -> 55;
            case INDUSTRIAL, STARTER -> 35;
            case OUTSKIRTS -> 15;
            default -> 28;
        };
        int roll = (int) Math.floorMod(h, 100L);
        if (layout.modernStreets()) {
            if (roll < chance + 12) StreetFinish.park(canvas, layout.streets(), sx, sz, alongX, h, y);
            return;
        }
        if (roll < chance) {
            int offset = 8 + (int) Math.floorMod(h >>> 8, 28L);
            int lane = ((h >>> 16) & 1) == 0 ? -2 : 1;
            int cx = alongX ? sx + offset : sx + lane, cz = alongX ? sz + lane : sz + offset;
            car(canvas, cx, cz, alongX, h, y);
            if (roll < chance / 3) {
                int second = 8 + (int) Math.floorMod(h >>> 24, 28L);
                if (Math.abs(second - offset) > 5) {
                    int cx2 = alongX ? sx + second : sx - lane - 1, cz2 = alongX ? sz - lane - 1 : sz + second;
                    car(canvas, cx2, cz2, alongX, h >>> 3, y);
                }
            }
        }
        if ((sector == Sector.DOWNTOWN || sector == Sector.MEDICAL) && Math.floorMod(h >>> 40, 100L) < 9) barricade(canvas, sx, sz, alongX, h, y);
    }

    static void car(Canvas canvas, int x, int z, boolean alongX, long h, int y) {
        canvas.vehicle(x, y, z, alongX, h);
    }

    /** Paint of a parked car, from the seed the generator gives it (block cars of older chunks used the same rule). */
    public static Material carPaint(long seed) {
        return CAR_COLORS[(int) Math.floorMod(seed >>> 20, (long) CAR_COLORS.length)];
    }

    public static boolean carBurnt(long seed) {
        return Math.floorMod(seed >>> 30, 7L) == 0;
    }

    /** Blocks the generator used for cars before they became entities, so a loaded old chunk can swap them. */
    public static boolean legacyCarBlock(Material material) {
        if (material == Material.COAL_BLOCK || material == Material.BLACKSTONE || material == Material.GLASS || material == Material.TINTED_GLASS)
            return true;
        for (Material paint : CAR_COLORS) if (paint == material) return true;
        return false;
    }

    /** One block of a street tree, in world coordinates. */
    public record TreeBlock(int x, int y, int z, BlockData data) {
    }

    /**
     * Street trees on the curb side of sidewalks, between lamps and away from crossings, as lists of blocks. Every tree
     * whose canopy reaches the area [x0 - 2, x0 + 17] x [z0 - 2, z0 + 17] is returned.
     */
    public static List<List<TreeBlock>> streetTrees(CityLayout layout, int x0, int z0) {
        List<List<TreeBlock>> trees = new ArrayList<>();
        int half = CityLayout.CELL / 2;
        for (int line = Math.floorDiv(z0 - 8 - half, CityLayout.CELL); line <= Math.floorDiv(z0 + 23 - half, CityLayout.CELL); line++) {
            int zc = line * CityLayout.CELL + half;
            for (int side = -1; side <= 1; side += 2) {
                int tz = zc + side * (CityLayout.ROAD_HALF + 1);
                if (tz < z0 - 4 || tz > z0 + 19) continue;
                for (int tx = x0 - 4; tx <= x0 + 19; tx++) {
                    if (Math.floorMod(tx, 12) == 5) tree(trees, layout, tx, tz, 1, 0, 0, -side);
                }
            }
        }
        for (int line = Math.floorDiv(x0 - 8 - half, CityLayout.CELL); line <= Math.floorDiv(x0 + 23 - half, CityLayout.CELL); line++) {
            int xc = line * CityLayout.CELL + half;
            for (int side = -1; side <= 1; side += 2) {
                int tx = xc + side * (CityLayout.ROAD_HALF + 1);
                if (tx < x0 - 4 || tx > x0 + 19) continue;
                for (int tz = z0 - 4; tz <= z0 + 19; tz++) {
                    if (Math.floorMod(tz, 12) == 5) tree(trees, layout, tx, tz, 0, 1, -side, 0);
                }
            }
        }
        return trees;
    }

    /** {@code (ax, az)} runs along the street, {@code (rx, rz)} points from the trunk towards the road. */
    private static void tree(List<List<TreeBlock>> trees, CityLayout layout, int tx, int tz, int ax, int az, int rx, int rz) {
        int along = ax != 0 ? tx : tz;
        if (CityLayout.roadDistance(along) <= CityLayout.ROAD_HALF + 6 || !CityLayout.urban(tx, tz)) return;
        if (Math.max(Math.abs(tx), Math.abs(tz)) > CityLayout.CITY_EDGE - 2 || Math.max(Math.abs(tx), Math.abs(tz)) <= 40) return;
        if (layout.modernStreets() && layout.streets().at(tx, tz) != StreetPlan.Surface.CURB) return;
        // The entire crown must clear the platform canopy, even when generated by the next chunk.
        for (int a = -2; a <= 2; a++) {
            for (int b = -1; b <= 2; b++) {
                if (Metro.entrance(tx + a * ax + b * rx, tz + a * az + b * rz)) return;
            }
        }
        long h = CityLayout.mix(layout.seed() ^ 0x7EE5L, tx, tz);
        int keep = switch (layout.sectorAt(tx, tz)) {
            case DOWNTOWN, MEDICAL -> 55;
            case INDUSTRIAL -> 25;
            default -> 80;
        };
        if (Math.floorMod(h, 100L) >= keep) return;
        int species = (int) Math.floorMod(h >>> 8, 20L);
        Material log = species < 10 ? Material.OAK_LOG : species < 15 ? Material.BIRCH_LOG : species < 18 ? Material.DARK_OAK_LOG : Material.SPRUCE_LOG;
        Material leaves = species < 10 ? Material.OAK_LEAVES : species < 15 ? Material.BIRCH_LEAVES : species < 18 ? Material.DARK_OAK_LEAVES : Material.SPRUCE_LEAVES;
        boolean dead = Math.floorMod(h >>> 16, 100L) < 15;
        int height = 4 + (int) Math.floorMod(h >>> 24, 2L);
        int y0 = Terrain.CITY_Y + 1;
        List<TreeBlock> blocks = new ArrayList<>();
        blocks.add(new TreeBlock(tx, Terrain.CITY_Y, tz, B.of(Material.ROOTED_DIRT)));
        BlockData trunk = B.log(log, org.bukkit.Axis.Y);
        for (int y = y0; y < y0 + height; y++) blocks.add(new TreeBlock(tx, y, tz, trunk));
        if (dead) {
            BlockData branch = B.log(log, ax != 0 ? org.bukkit.Axis.X : org.bukkit.Axis.Z);
            blocks.add(new TreeBlock(tx + ax, y0 + height - 2, tz + az, branch));
            blocks.add(new TreeBlock(tx + rx, y0 + height - 1, tz + rz, B.log(log, rx != 0 ? org.bukkit.Axis.X : org.bukkit.Axis.Z)));
            trees.add(blocks);
            return;
        }
        BlockData leaf = B.leaves(leaves);
        for (int layer = 0; layer < 2; layer++) {
            int y = y0 + height - 2 + layer;
            for (int a = -2; a <= 2; a++) {
                for (int b = -1; b <= 2; b++) {
                    if (a == 0 && b == 0) continue;
                    if (Math.abs(a) == 2 && (b == -1 || b == 2)) continue;
                    if (Math.floorMod(CityLayout.mix(h, a * 7 + layer, b), 7L) == 0) continue;
                    blocks.add(new TreeBlock(tx + a * ax + b * rx, y, tz + a * az + b * rz, leaf));
                }
            }
        }
        int top = y0 + height;
        int[][] crown = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}};
        for (int[] c : crown) blocks.add(new TreeBlock(tx + c[0] * ax + c[1] * rx, top, tz + c[0] * az + c[1] * rz, leaf));
        trees.add(blocks);
    }

    private static void barricade(Canvas canvas, int sx, int sz, boolean alongX, long h, int y) {
        int offset = 14 + (int) Math.floorMod(h >>> 45, 18L);
        int gap = (int) Math.floorMod(h >>> 50, 5L) - 2;
        BlockData wall = B.of(Material.COBBLESTONE_WALL);
        BlockData bars = B.pane(Material.IRON_BARS, !alongX);
        BlockData bags = B.of(Material.SANDSTONE_WALL);
        for (int k = -CityLayout.ROAD_HALF; k <= CityLayout.ROAD_HALF; k++) {
            if (k == gap || k == gap + 1) continue;
            int x = alongX ? sx + offset : sx + k, z = alongX ? sz + k : sz + offset;
            canvas.set(x, y, z, Math.floorMod(k, 3) == 0 ? bags : wall);
            if (Math.floorMod(k + offset, 2) == 0) canvas.set(x, y + 1, z, bars);
        }
    }
}
