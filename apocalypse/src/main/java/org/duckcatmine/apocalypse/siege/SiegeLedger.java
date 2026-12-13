package org.duckcatmine.apocalypse.siege;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.persistence.Store.SiegeDamage;

/** Main-thread index for the bound world. Neither Block nor Chunk instances survive unload. */
final class SiegeLedger {
    private record Pos(int x, int y, int z) {}
    private record Region(int x, int z) {}

    private final DuckCatApocalypse plugin;
    private final Map<Region, Map<Pos, SiegeDamage>> chunks = new HashMap<>();
    private String worldId;
    private int epoch;
    private int size;

    SiegeLedger(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    List<SiegeDamage> load() {
        chunks.clear();
        size = 0;
        World world = plugin.scenario().world();
        epoch = plugin.scenario().epoch();
        worldId = world == null ? null : world.getPersistentDataContainer().get(plugin.keys().worldId, PersistentDataType.STRING);
        if (worldId == null) return List.of();
        var rows = plugin.database().call(c -> Store.siegeDamage(c, worldId, epoch));
        rows.forEach(this::index);
        return rows;
    }

    int size() {
        return size;
    }

    Collection<SiegeDamage> inChunk(int x, int z) {
        var chunk = chunks.get(new Region(x, z));
        return chunk == null ? List.of() : chunk.values();
    }

    SiegeDamage get(Block block) {
        if (size == 0 || !plugin.scenario().isScenarioWorld(block.getWorld())) return null;
        var chunk = chunks.get(new Region(block.getX() >> 4, block.getZ() >> 4));
        return chunk == null ? null : chunk.get(new Pos(block.getX(), block.getY(), block.getZ()));
    }

    SiegeDamage change(Block block, double points, double resistance) {
        var previous = get(block);
        String data = block.getBlockData().getAsString();
        return new SiegeDamage(worldId, epoch, block.getX(), block.getY(), block.getZ(),
                previous == null ? data : previous.original(), points >= resistance ? "minecraft:air" : data,
                Math.min(points, resistance), resistance);
    }

    private void index(SiegeDamage row) {
        var region = new Region(row.x() >> 4, row.z() >> 4);
        var chunk = chunks.computeIfAbsent(region, unused -> new HashMap<>());
        if (chunk.put(new Pos(row.x(), row.y(), row.z()), row) == null) size++;
    }

    /** One transaction per impact, before breaking any block or consuming repair supplies. */
    void save(List<SiegeDamage> rows) {
        if (rows.isEmpty()) return;
        plugin.database().call(c -> {
            for (var row : rows) Store.putSiegeDamage(c, row);
            return null;
        });
        rows.forEach(this::index);
    }

    void repaired(Block block) {
        var row = get(block);
        if (row == null) return;
        plugin.database().call(c -> {
            Store.removeSiegeDamage(c, row);
            return null;
        });
        var region = new Region(row.x() >> 4, row.z() >> 4);
        var chunk = chunks.get(region);
        chunk.remove(new Pos(row.x(), row.y(), row.z()));
        if (chunk.isEmpty()) chunks.remove(region);
        size--;
    }
}
