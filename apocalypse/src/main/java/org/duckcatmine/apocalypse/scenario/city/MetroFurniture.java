package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.sign.Side;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.loot.MetroDispenser;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

import static org.duckcatmine.apocalypse.scenario.city.Metro.FLOOR;

/** Station-local coordinates. The north hall keeps the historical M1 search position, even inside a wreck. */
public final class MetroFurniture {
    static final int MACHINE_U = 10, MACHINE_V = -6;
    private static final String PRICE_LABEL = MetroDispenser.PRICE + " $ / lot";
    record Bench(int centre, int v, int depth) {
        BlockFace back() { return v < 0 ? BlockFace.NORTH : BlockFace.SOUTH; }
        int row(int distance) { return v - distance * Integer.signum(v); }
        int aisle() { return row(1); }
        boolean contains(int u, int side) { return v == side && Math.abs(u - centre) <= 1; }
    }

    // At u=-9 the third row is the down staircase. The former ticket booth opens onto three full rows.
    static final List<Bench> BENCHES = List.of(new Bench(-9, -7, 2), new Bench(-3, -7, 3), new Bench(-3, 7, 2));

    private MetroFurniture() {}

    static Material wood(Stop stop) {
        return stop.line().equals("M1") ? Material.DARK_OAK_STAIRS : Material.WARPED_STAIRS;
    }

    static String[] label(Stop stop) {
        return new String[]{stop.line() + " • SECOURS", "BUTIN RARE", "Clic droit", PRICE_LABEL};
    }

    static boolean legacyLabel(Stop stop, List<Component> lines) {
        return lines.equals(List.of(Component.text(stop.line() + " • SECOURS"), Component.text("BUTIN RARE"),
                Component.text("Clic droit"), Component.text("↓ Retirer ↓")));
    }

    /** Upgrade only the original waxed notice on approach. Never touch the outlet or its stock. */
    static void updatePrice(DuckCatApocalypse plugin, World world, Stop stop) {
        var frame = Metro.frame(null, stop);
        int x = frame.worldX(MACHINE_U, MACHINE_V + 1), z = frame.worldZ(MACHINE_U, MACHINE_V + 1);
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
        var block = world.getBlockAt(x, FLOOR + 2, z);
        if (block.getType() != Material.WARPED_WALL_SIGN || !(block.getState() instanceof Sign sign)
                || !sign.isWaxed() || !sign.getPersistentDataContainer().isEmpty()) return;
        var front = sign.getSide(Side.FRONT);
        if (!front.isGlowingText() || front.getColor() != DyeColor.WHITE || !legacyLabel(stop, front.lines())
                || dispenserAt(block) == null || plugin.renovator().protectedArea(world, x, z)
                || plugin.placed().get(block) != null || plugin.placed().unreadable(block)
                || !plugin.placed().claimsAt(block.getLocation()).isEmpty() || plugin.siege().hasDamage(block)) return;
        front.line(3, Component.text(PRICE_LABEL));
        sign.update(false, false);
    }

    static String[] benchLabel() {
        return new String[]{"↓ 3 PLACES ↓", "Pour t’asseoir", "Clic droit", "à main vide"};
    }

    static void render(Frame f, Stop stop, boolean wreck) {
        var colour = B.of(stop.line().equals("M1") ? Material.ORANGE_CONCRETE : Material.CYAN_CONCRETE);
        var steel = B.of(Material.POLISHED_BLACKSTONE_BRICKS);
        var lamp = B.of(Material.SEA_LANTERN);
        for (var bench : BENCHES) {
            int u = bench.centre(), v = bench.v(), wall = Integer.signum(v) * 8;
            // Keep the entire aisle in front clear, including the route from the stairs to the underpass.
            f.fill(u - 1, FLOOR, v, u + 1, FLOOR, v, steel);
            f.fill(u - 1, FLOOR + 1, v, u + 1, FLOOR + 1, v, B.stairs(wood(stop), bench.back(), false));
            f.set(u - 2, FLOOR + 1, v, B.open(Material.IRON_TRAPDOOR, BlockFace.WEST, true));
            f.set(u + 2, FLOOR + 1, v, B.open(Material.IRON_TRAPDOOR, BlockFace.EAST, true));
            f.fill(u - 2, FLOOR + 1, wall, u + 2, FLOOR + 1, wall, steel);
            f.fill(u - 1, FLOOR + 2, wall, u + 1, FLOOR + 2, wall, colour);
            f.fill(u - 2, FLOOR + 4, v, u + 2, FLOOR + 4, v, B.slab(Material.POLISHED_DEEPSLATE_SLAB, true));
            f.set(u, FLOOR + 4, v, lamp);
            f.set(u, FLOOR + 4, bench.aisle(), B.facing(Material.WARPED_WALL_SIGN, bench.back().getOppositeFace()));
        }

        // Recessed illuminated outlet inside a wreck, full-width cabinet in the open hall.
        int u = MACHINE_U, v = MACHINE_V;
        if (wreck) f.set(u, FLOOR + 4, v, B.of(Material.DEEPSLATE_BRICKS));
        else {
            for (int end : new int[]{u - 1, u + 1}) {
                f.set(end, FLOOR + 1, v, steel);
                f.set(end, FLOOR + 2, v, B.of(Material.TINTED_GLASS));
                f.set(end, FLOOR + 3, v, colour);
            }
            f.fill(u - 1, FLOOR + 4, v, u + 1, FLOOR + 4, v, B.of(Material.DEEPSLATE_BRICKS));
        }
        f.set(u, FLOOR, v, B.of(Material.POLISHED_DEEPSLATE));
        f.container(u, FLOOR + 1, v, B.facing(Material.DISPENSER, BlockFace.SOUTH), PlaceType.SUBLEVEL);
        f.set(u, FLOOR + 2, v, lamp);
        f.set(u, FLOOR + 3, v, colour);
        f.set(u, FLOOR + 2, v + 1, B.facing(Material.WARPED_WALL_SIGN, BlockFace.SOUTH));
    }

    static boolean seatAt(Stop stop, int x, int z) {
        return benchAt(stop, x, z) != null;
    }

    static Bench benchAt(Stop stop, int x, int z) {
        int u = stop.vertical() ? z - stop.z() : x - stop.x();
        int v = stop.vertical() ? stop.x() - x : z - stop.z();
        for (var bench : BENCHES)
            if (bench.contains(u, v)) return bench;
        return null;
    }

    public static boolean isSeat(Block block) {
        return seat(block) != null;
    }

    static Bench seat(Block block) {
        if (block.getY() != FLOOR + 1 || !(block.getBlockData() instanceof Stairs step)
                || step.getHalf() != Bisected.Half.BOTTOM || step.getShape() != Stairs.Shape.STRAIGHT
                || block.getRelative(0, -1, 0).getType() != Material.POLISHED_BLACKSTONE_BRICKS) return null;
        for (var stop : MetroNetwork.STOPS) {
            if (block.getType() != wood(stop)) continue;
            Bench bench = benchAt(stop, block.getX(), block.getZ());
            if (bench == null) continue;
            int alongV = stop.vertical() ? -step.getFacing().getModX() : step.getFacing().getModZ();
            return alongV == Integer.signum(bench.v()) ? bench : null;
        }
        return null;
    }

    /** Resolve the outlet, lit screen, colour band or sign without loading a neighbouring chunk. */
    public static Block dispenserAt(Block target) {
        int h = target.getY() - FLOOR;
        if (h < 1 || h > 3 || h == 1 && target.getType() != Material.DISPENSER
                || h == 2 && target.getType() != Material.SEA_LANTERN && target.getType() != Material.WARPED_WALL_SIGN
                || h == 3 && target.getType() != Material.ORANGE_CONCRETE && target.getType() != Material.CYAN_CONCRETE)
            return null;
        int x = target.getX(), z = target.getZ();
        if (h == 2 && target.getType() == Material.WARPED_WALL_SIGN && target.getBlockData() instanceof Directional sign) {
            x -= sign.getFacing().getModX();
            z -= sign.getFacing().getModZ();
        }
        if (!Metro.cache(x, z) || !target.getWorld().isChunkLoaded(x >> 4, z >> 4)) return null;
        Block outlet = target.getWorld().getBlockAt(x, FLOOR + 1, z);
        return outlet.getType() == Material.DISPENSER ? outlet : null;
    }
}
