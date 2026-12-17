package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import java.util.stream.Stream;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Stairs;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

/** Dry stairs between the south concourse and the collectors. The island is reached via the underpass. */
final class SewerTransfers {
    private SewerTransfers() {}

    // Only on a row with a collector one cell south. Keep the dense service basements clear.
    static final List<Link> LINKS = MetroNetwork.STOPS.stream()
            .filter(s -> !s.vertical() && switch (s.line()) {
                case "M1" -> Math.abs(s.x()) >= 288;
                case "M2" -> s.z() > 0;
                case "M3" -> s.z() == -504;
                case "M4" -> s.z() == 504;
                case "M5" -> s.z() == 360 || s.z() == 504;
                default -> false;
            })
            .map(Link::new).toList();

    /** x,z mark the first flat tile of the upper gallery, outside the two lintels. */
    record Link(Stop stop) {
        int x() { return stop.x() + 9; }
        int z() { return stop.z() + 22; }
        int bottom() { return stop.z() + 7; }

        int floor(int z) {
            return Math.clamp(CityLayout.SUBLEVEL_Y - (z() - 2 - z), Metro.FLOOR, CityLayout.SUBLEVEL_Y);
        }

        boolean tread(int z) {
            return z <= z() - 2 && floor(z) > Metro.FLOOR;
        }
    }

    record Sign(int x, int y, int z, BlockFace face, String... lines) {}
    private static final List<Sign> SIGNS = LINKS.stream().flatMap(link -> Stream.of(
            new Sign(link.x(), Metro.FLOOR + 3, link.bottom(), BlockFace.NORTH,
                    "↑ ÉGOUTS ↑", "Accès service", "Eau impropre"),
            new Sign(link.x(), CityLayout.SUBLEVEL_Y + 3, link.z(), BlockFace.SOUTH,
                    "↓ MÉTRO ↓", link.stop().line(), link.stop().name(), "Vers les quais")
    )).toList();

    static List<Sign> signs() { return SIGNS; }

    /** Includes the two side walls and both signs for the real chunk comparison. */
    static boolean footprint(int x, int z) {
        for (var link : LINKS)
            if (Math.abs(x - link.x()) <= 2 && z >= link.bottom() && z <= link.z()) return true;
        return false;
    }

    static boolean contains(int x, int feetY, int z) {
        if (feetY <= Metro.FLOOR || feetY > CityLayout.SUBLEVEL_Y + 3) return false;
        for (var link : LINKS) {
            if (Math.abs(x - link.x()) > 1 || z < link.bottom() || z > link.z()) continue;
            int y = link.floor(z);
            // Block coordinates round down while the player stands on the lower half of a step.
            return link.tread(z) ? feetY >= y && feetY <= y + 3 : feetY > y && feetY <= y + 2;
        }
        return false;
    }

    /** Render after metro and collectors. The top cuts through the end wall, never a basement floor at Y 59. */
    static void render(Canvas out) {
        for (var link : LINKS) {
            int x = link.x();
            if (out instanceof ChunkCanvas c && !c.touches(x - 2, link.bottom(), x + 2, link.z())) continue;
            var shell = B.of(Material.DEEPSLATE_BRICKS);
            var step = B.stairs(Material.DEEPSLATE_TILE_STAIRS, BlockFace.SOUTH, false);
            var colour = B.of(MetroNetwork.concrete(link.stop().line()));
            var duct = B.of(Material.WAXED_WEATHERED_CUT_COPPER);
            var light = B.of(Material.SEA_LANTERN);
            for (int z = link.bottom() + 1; z < link.z(); z++) {
                int y = link.floor(z);
                boolean portal = z == link.bottom() + 1 || z == link.z() - 1;
                int roof = Math.min(y + 4, CityLayout.SUBLEVEL_Y + 3);
                out.fill(x - 2, Math.max(Metro.FLOOR, y - 1), z, x + 2, roof, z, shell);
                out.fill(x - 1, y + 1, z, x + 1, y + 3, z, B.AIR);
                out.fill(x - 1, y, z, x + 1, y, z, link.tread(z) ? step : colour);
                // The colour band follows the slope. A recessed guide light marks every fourth riser.
                out.set(x - 2, y + 1, z, colour);
                out.set(x + 2, y + 2, z, duct);
                if (portal) {
                    out.fill(x - 1, y + 3, z, x + 1, y + 3, z, colour);
                    for (int side : new int[]{-2, 2}) out.set(x + side, y + 2, z, light);
                } else if ((z - link.bottom()) % 4 == 0) {
                    out.set(x - 2, y + 2, z, light);
                    out.set(x + 2, y + 2, z, B.of(Material.WAXED_WEATHERED_CHISELED_COPPER));
                }
            }
        }
        for (var sign : SIGNS) {
            if (out instanceof ChunkCanvas c && !c.touches(sign.x, sign.z, sign.x, sign.z)) continue;
            out.set(sign.x, sign.y, sign.z, B.facing(Material.WARPED_WALL_SIGN, sign.face));
        }
    }

    /** Check all three lanes in the joined plan, including the walk to the station's underpass. */
    static void verify(BlueprintCanvas plan) {
        for (var link : LINKS) {
            int concourse = link.stop().z() + 6;
            for (int x = link.stop().x() - 5; x < link.x() - 1; x++)
                checkStep(plan, new Pos(x, Metro.FLOOR, concourse), false);
            for (int x = link.x() - 1; x <= link.x() + 1; x++) {
                for (int z = concourse; z <= link.z(); z++)
                    checkStep(plan, new Pos(x, link.floor(z), z), link.tread(z));
            }
        }
        for (var sign : SIGNS) {
            var pos = new Pos(sign.x, sign.y, sign.z);
            var support = new Pos(sign.x, sign.y, sign.z - sign.face.getModZ());
            if (!(plan.blocks.get(pos) instanceof Directional wall)
                    || wall.getMaterial() != Material.WARPED_WALL_SIGN || wall.getFacing() != sign.face
                    || !plan.blocks.getOrDefault(support, B.AIR).getMaterial().isSolid())
                throw new IllegalStateException("Signalétique égouts et métro absente " + pos);
        }
    }

    private static void checkStep(BlueprintCanvas plan, Pos pos, boolean tread) {
        var floor = plan.blocks.get(pos);
        if (tread ? !(floor instanceof Stairs stairs) || stairs.getFacing() != BlockFace.SOUTH
                || stairs.getHalf() != Bisected.Half.BOTTOM || stairs.getShape() != Stairs.Shape.STRAIGHT
                : floor == null || !floor.getMaterial().isSolid() || floor instanceof Stairs)
            throw new IllegalStateException("Liaison égouts et métro interrompue " + pos);
        for (int h = 1; h <= (tread ? 3 : 2); h++) {
            var head = plan.blocks.get(new Pos(pos.x(), pos.y() + h, pos.z()));
            if (head == null || !head.getMaterial().isAir())
                throw new IllegalStateException("Liaison égouts et métro obstruée " + pos);
        }
    }
}
