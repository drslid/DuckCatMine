package org.duckcatmine.apocalypse.scenario.city;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

/** One existing surface entrance per console operation. No network redraw or generation of missing chunks. */
final class MetroUpgrade {
    private MetroUpgrade() {}

    static Stop entrance(int x, int z) {
        return MetroNetwork.STOPS.stream().filter(Metro::streetAccess)
                .filter(s -> s.entryX() == x && s.entryZ() == z).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Coordonnées de bouche de métro inconnues."));
    }

    private static BlueprintCanvas plan(Stop stop, boolean legacy) {
        var plan = new BlueprintCanvas();
        Metro.stairs(Metro.frame(plan, stop), stop.line().equals("M1"), legacy);
        return plan;
    }

    /** Beacon claims are indexed on chunk load. Include the surrounding claim radius before inspecting blocks. */
    static void loadExisting(World world, Stop stop, int minU, int minV, int maxU, int maxV) {
        var frame = Metro.frame(null, stop);
        int ax = frame.worldX(minU, minV), az = frame.worldZ(minU, minV);
        int bx = frame.worldX(maxU, maxV), bz = frame.worldZ(maxU, maxV);
        int margin = PlacedBlocks.CLAIM_RADIUS;
        int x0 = Math.min(ax, bx), x1 = Math.max(ax, bx), z0 = Math.min(az, bz), z1 = Math.max(az, bz);
        for (int cx = (x0 - margin) >> 4; cx <= (x1 + margin) >> 4; cx++) {
            for (int cz = (z0 - margin) >> 4; cz <= (z1 + margin) >> 4; cz++) {
                if (world.isChunkLoaded(cx, cz)) continue;
                if (world.isChunkGenerated(cx, cz)) {
                    if (!world.loadChunk(cx, cz, false)) throw new IllegalStateException("Secteur indisponible.");
                } else if (cx >= (x0 >> 4) && cx <= (x1 >> 4) && cz >= (z0 >> 4) && cz <= (z1 >> 4)) {
                    throw new IllegalStateException("Entrée encore inexplorée.");
                }
            }
        }
    }

    static String run(DuckCatApocalypse plugin, World world, Stop stop, boolean apply) {
        loadExisting(world, stop, -12, 4, 9, 5);
        var city = CityLayout.of(world);
        var previous = plan(stop, true);
        var target = plan(stop, false);
        Metro.shopSigns(target, Metro.frame(null, stop), city);
        Map<Block, BlockData> before = new LinkedHashMap<>(), after = new LinkedHashMap<>();
        for (var entry : target.blocks.entrySet()) {
            var pos = entry.getKey();
            int x = pos.x(), y = pos.y(), z = pos.z();
            if (!world.isChunkLoaded(x >> 4, z >> 4) || plugin.renovator().protectedArea(world, x, z))
                throw new IllegalStateException("Accès protégé ou indisponible " + pos);
            Block block = world.getBlockAt(x, y, z);
            BlockData original = previous.blocks.get(pos);
            if (original == null) {
                // Only the pavement, its three dirt layers and the air above it were previously unwritten.
                if (y < Terrain.CITY_Y - 3 || !city.isStreet(x, z))
                    throw new IllegalStateException("Ancien trottoir inconnu " + pos);
                original = city.approachTerrain(x, y, z);
            }
            BlockData actual = block.getBlockData(), desired = entry.getValue();
            if ((!actual.equals(original) && !actual.equals(desired))
                    || plugin.placed().get(block) != null || plugin.placed().unreadable(block)
                    || !plugin.placed().claimsAt(block.getLocation()).isEmpty() || plugin.siege().hasDamage(block))
                throw new IllegalStateException("Accès modifié ou revendiqué " + pos + " · " + actual.getMaterial());
            // Older chunks may lack the shop sign. Never create an empty tile or replace its text.
            if (actual.equals(desired) || desired.getMaterial() == Material.DARK_OAK_WALL_SIGN) continue;
            if (block.getState(false) instanceof TileState || !world.getNearbyEntities(BoundingBox.of(block)).isEmpty())
                throw new IllegalStateException("Emplacement occupé " + pos);
            before.put(block, actual);
            after.put(block, desired);
        }
        String report = " · " + stop.accessLabel() + " · " + after.size() + " blocs";
        if (after.isEmpty()) return "METRO_CURRENT" + report;
        if (!apply) return "METRO_READY" + report;
        try {
            after.forEach((block, data) -> block.setBlockData(data, false));
            for (var change : after.entrySet()) if (!change.getKey().getBlockData().equals(change.getValue()))
                throw new IllegalStateException("Écriture incomplète à " + stop.name());
        } catch (RuntimeException error) {
            before.forEach((block, data) -> block.setBlockData(data, false));
            throw error;
        }
        return "METRO_APPLIED" + report;
    }
}
