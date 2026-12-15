package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;

/** Retire intact pre-existing traffic lights as survivors explore the generated city. */
final class LegacySignals {
    private final Set<Long> checked = new HashSet<>();

    void reset() { checked.clear(); }

    void visit(DuckCatApocalypse plugin, World world, CityLayout city) {
        if (city.modernStreets()) return;
        int step = CityLayout.CELL;
        var players = world.getPlayers();
        for (var player : players) {
            var at = player.getLocation();
            int x = at.getBlockX() - StreetDetails.offset(at.getBlockX());
            int z = at.getBlockZ() - StreetDetails.offset(at.getBlockZ());
            for (int cx = x - step; cx <= x + step; cx += step) {
                for (int cz = z - step; cz <= z + step; cz += step) {
                    if (!CityLayout.urban(cx, cz)) continue;
                    long key = Chunk.getChunkKey(cx >> 4, cz >> 4);
                    if (checked.contains(key) || !ready(world, players, cx, cz)) continue;
                    checked.add(key);
                    for (Signal s : former(city, cx, cz)) {
                        if (world.getBlockAt(s.x, Terrain.CITY_Y + 1, s.z).getType() == Material.POLISHED_DEEPSLATE)
                            remove(plugin, world, plan(s, Terrain.CITY_Y));
                    }
                }
            }
        }
    }

    private static boolean ready(World world, List<Player> players, int cx, int cz) {
        // The entire mast fits in one chunk. Adjacent chunks must be indexed for claims in reach.
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++)
            if (!world.isChunkLoaded((cx >> 4) + i, (cz >> 4) + j)) return false;
        // Defer the whole crossing if somebody could be standing on a mast.
        for (var p : players)
            if (Math.abs(p.getX() - cx) <= 7 && Math.abs(p.getZ() - cz) <= 7) return false;
        return true;
    }

    record Signal(int x, int z, int dx, int dz, long hash) {}

    static List<Signal> former(CityLayout city, int cx, int cz) {
        long h = CityLayout.mix(city.seed() ^ 0x517AL, cx, cz);
        if (StreetDetails.offset(cx) != 0 || StreetDetails.offset(cz) != 0 || (h & 3) == 0
                || !CityLayout.urban(cx, cz) || city.sectorAt(cx, cz) == Sector.OUTSKIRTS) return List.of();
        List<Signal> signals = new ArrayList<>(4);
        int curb = CityLayout.ROAD_HALF + 1;
        for (int dx : new int[]{-curb, curb}) for (int dz : new int[]{-curb, curb}) {
            int x = cx + dx, z = cz + dz;
            int radius = Math.max(Math.abs(x), Math.abs(z));
            if (radius > 40 && radius < CityLayout.CITY_EDGE && !Metro.entrance(x, z))
                signals.add(new Signal(x, z, dx, dz, h));
        }
        return signals;
    }

    private static BlueprintCanvas plan(Signal s, int y) {
        var canvas = new BlueprintCanvas();
        int x = s.x, z = s.z, dx = s.dx, dz = s.dz;
        long h = s.hash;
        boolean alongX = dx * dz < 0;
        int sx = alongX ? x : x - Integer.signum(dx) * 2;
        int sz = alongX ? z - Integer.signum(dz) * 2 : z;
        BlockData mast = B.of(Material.POLISHED_DEEPSLATE_WALL);
        canvas.set(x, y + 1, z, B.of(Material.POLISHED_DEEPSLATE));
        canvas.fill(x, y + 2, z, x, y + 6, z, mast);
        canvas.fill(x, y + 7, z, sx, y + 7, sz, B.slab(Material.POLISHED_DEEPSLATE_SLAB, false));
        canvas.fill(sx, y + 4, sz, sx, y + 6, sz, B.of(Material.BLACK_CONCRETE));
        int fx = alongX ? sx + Integer.signum(dx) : sx, fz = alongX ? sz : sz + Integer.signum(dz);
        boolean dead = (h & 12) == 0;
        boolean stop = alongX == ((h & 16) == 0);
        canvas.set(fx, y + 6, fz, B.pane(dead || !stop ? Material.BLACK_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE, !alongX));
        canvas.set(fx, y + 5, fz, B.pane(Material.GRAY_STAINED_GLASS_PANE, !alongX));
        canvas.set(fx, y + 4, fz, B.pane(dead || stop ? Material.BLACK_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE, !alongX));
        canvas.set(fx, y + 7, fz, B.slab(Material.BLACKSTONE_SLAB, false));
        return canvas;
    }

    private static boolean remove(DuckCatApocalypse plugin, World world, BlueprintCanvas plan) {
        List<Block> blocks = new ArrayList<>(plan.blocks.size());
        for (var entry : plan.blocks.entrySet()) {
            var p = entry.getKey();
            var block = world.getBlockAt(p.x(), p.y(), p.z());
            if (!block.getBlockData().equals(entry.getValue()) || plugin.renovator().protectedArea(world, p.x(), p.z())
                    || !plugin.placed().claimsAt(block.getLocation()).isEmpty()
                    || plugin.placed().get(block) != null || plugin.placed().unreadable(block)) return false;
            blocks.add(block);
        }
        for (Block block : blocks) block.setType(Material.AIR, false);
        return true;
    }

    /** Paper self-test in the empty sky of the disposable world. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        World world = at.getWorld();
        if (!plugin.scenario().isScenarioWorld(world)) throw new IllegalStateException("Test hors scénario");
        var city = CityLayout.of(0L);
        var crossing = new BlueprintCanvas();
        for (Signal s : former(city, 120, 72)) StreetDetails.column(crossing, city, s.x, s.z);
        if (crossing.blocks.size() != 4 || crossing.blocks.keySet().stream().anyMatch(p -> p.y() != Terrain.CITY_Y))
            throw new IllegalStateException("Feux encore générés au carrefour");
        int x = (at.getBlockX() & ~15) + 12, z = (at.getBlockZ() & ~15) + 4, y = at.getBlockY();
        var plan = plan(new Signal(x, z, 4, -4, 5), y);
        List<Block> blocks = plan.blocks.keySet().stream().map(p -> world.getBlockAt(p.x(), p.y(), p.z())).toList();
        if (blocks.size() != 16 || blocks.stream().anyMatch(b -> b.getType() != Material.AIR
                || plugin.renovator().protectedArea(world, b.getX(), b.getZ()) || !plugin.placed().claimsAt(b.getLocation()).isEmpty()
                || plugin.placed().get(b) != null || plugin.placed().unreadable(b)))
            throw new IllegalStateException("Zone de test du carrefour indisponible");
        Block cap = blocks.getLast();
        try {
            plan.blocks.forEach((p, data) -> world.getBlockAt(p.x(), p.y(), p.z()).setBlockData(data, false));
            var original = cap.getBlockData();
            cap.setType(Material.STONE, false);
            if (remove(plugin, world, plan) || blocks.stream().anyMatch(Block::isEmpty))
                throw new IllegalStateException("Feu modifié retiré");
            cap.setBlockData(original, false);
            plugin.placed().put(cap, new PlacedBlocks.Placed("test", UUID.randomUUID(), 0));
            if (remove(plugin, world, plan) || blocks.stream().anyMatch(Block::isEmpty))
                throw new IllegalStateException("Construction joueur retirée");
            plugin.placed().remove(cap);
            if (!remove(plugin, world, plan) || !blocks.stream().allMatch(Block::isEmpty))
                throw new IllegalStateException("Feu intact encore présent");
            return "mât intact supprimé, bloc modifié et marqueur joueur préservés";
        } finally {
            plugin.placed().remove(cap);
            for (Block block : blocks) block.setType(Material.AIR, false);
        }
    }
}
