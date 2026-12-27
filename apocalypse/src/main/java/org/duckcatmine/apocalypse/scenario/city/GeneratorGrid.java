package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import org.duckcatmine.apocalypse.economy.PowerGrid;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Claim;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** The world's directory keeps an unloaded building protected. Only the core chunk owns its actual fuel and level. */
final class GeneratorGrid {
    private static final String PREFIX = "building_generator_";
    private final DuckCatApocalypse plugin;
    private World world;
    private final Map<Long, List<Base>> circuits = new HashMap<>();
    private final Map<Long, List<Base>> byChunk = new HashMap<>();
    private final Map<Position, Base> bases = new HashMap<>();

    record Position(int x, int y, int z) {
        static Position of(Block b) { return new Position(b.getX(), b.getY(), b.getZ()); }
        String id() { return PREFIX + x + "_" + y + "_" + z; }
    }

    static final class Base {
        final Claim claim;
        final Placement building;
        final InteriorSite site;
        GeneratorState state;
        long checked;
        TextDisplay label, sign;

        Base(World world, Position pos, UUID owner, Placement building, InteriorSite site) {
            this.claim = new Claim(world.getName(), pos.x, pos.y, pos.z, owner, BuildingPower.frontage(building),
                    building.floorY() + BuildingPower.envelope(building).height() + 2);
            this.building = building;
            this.site = site;
        }

        boolean loaded() { return state != null; }
    }

    GeneratorGrid(DuckCatApocalypse plugin) { this.plugin = plugin; }

    void bind(World next) {
        circuits.clear();
        byChunk.clear();
        bases.clear();
        world = next;
        if (world == null || !(world.getGenerator() instanceof GroundZeroGenerator)) return;
        var data = world.getPersistentDataContainer();
        String namespace = new NamespacedKey(plugin, "generator").getNamespace();
        for (var key : data.getKeys()) {
            if (!key.getNamespace().equals(namespace) || !key.getKey().startsWith(PREFIX)) continue;
            try {
                String[] xyz = key.getKey().substring(PREFIX.length()).split("_");
                if (xyz.length != 3 || !data.has(key, PersistentDataType.STRING)) throw new IllegalArgumentException();
                Position pos = new Position(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
                var owner = UUID.fromString(data.get(key, PersistentDataType.STRING));
                if (remember(pos, owner) == null) throw new IllegalArgumentException();
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Index de bâtiment illisible ou plan absent · " + key);
            }
        }
    }

    static Placement building(World w, Position pos) {
        if (!(w.getGenerator() instanceof GroundZeroGenerator)) return null;
        CityLayout layout = CityLayout.of(w);
        InteriorSite site = layout.interiorAt(pos.x, pos.z);
        if (site == null || !site.atLevel(pos.y)) return null;
        for (Placement p : layout.placementsAt(pos.x, pos.z)) {
            if (p.minX() == site.minX() && p.minZ() == site.minZ() && p.maxX() == site.maxX() && p.maxZ() == site.maxZ()
                    && pos.y <= p.floorY() + BuildingPower.envelope(p).height()) {
                var face = BuildingPower.frontage(p);
                if (pos.x > face.minX() && pos.x < face.maxX() && pos.z > face.minZ() && pos.z < face.maxZ()) return p;
            }
        }
        return null;
    }

    private Base remember(Position pos, UUID owner) {
        Placement p = building(world, pos);
        if (p == null) return null;
        Base previous = bases.get(pos);
        if (previous != null && previous.claim.owner().equals(owner)) return previous;
        if (previous != null) unindex(previous);
        Base base = new Base(world, pos, owner, p, CityLayout.of(world).interiorAt(pos.x, pos.z));
        bases.put(pos, base);
        circuits.computeIfAbsent(PowerGrid.district(pos.x, pos.z), k -> new ArrayList<>()).add(base);
        for (int x = p.minX() >> 4; x <= p.maxX() >> 4; x++)
            for (int z = p.minZ() >> 4; z <= p.maxZ() >> 4; z++)
                byChunk.computeIfAbsent(Chunk.getChunkKey(x, z), ignored -> new ArrayList<>()).add(base);
        return base;
    }

    Base register(Block block, UUID owner) {
        if (block.getWorld() != world) return null;
        Position pos = Position.of(block);
        Base base = remember(pos, owner);
        if (base != null) {
            var key = new NamespacedKey(plugin, pos.id());
            var data = world.getPersistentDataContainer();
            if (!owner.toString().equals(data.get(key, PersistentDataType.STRING)))
                data.set(key, PersistentDataType.STRING, owner.toString());
        }
        return base;
    }

    List<Base> circuit(Block device) {
        return circuits.getOrDefault(PowerGrid.district(device.getX(), device.getZ()), List.of());
    }

    private void unindex(Base base) {
        long district = PowerGrid.district(base.claim.x(), base.claim.z());
        var circuit = circuits.get(district);
        circuit.remove(base);
        if (circuit.isEmpty()) circuits.remove(district);
        Placement p = base.building;
        for (int x = p.minX() >> 4; x <= p.maxX() >> 4; x++)
            for (int z = p.minZ() >> 4; z <= p.maxZ() >> 4; z++) {
                long key = Chunk.getChunkKey(x, z);
                List<Base> bucket = byChunk.get(key);
                bucket.remove(base);
                if (bucket.isEmpty()) byChunk.remove(key);
            }
    }

    void forget(Block block) {
        if (block.getWorld() != world) return;
        Position pos = Position.of(block);
        Base base = bases.remove(pos);
        if (base != null) unindex(base);
        world.getPersistentDataContainer().remove(new NamespacedKey(plugin, pos.id()));
    }

    Base core(Block block) { return block.getWorld() == world ? bases.get(Position.of(block)) : null; }

    Base at(Location where) {
        if (where.getWorld() != world) return null;
        long key = Chunk.getChunkKey(where.getBlockX() >> 4, where.getBlockZ() >> 4);
        for (var base : byChunk.getOrDefault(key, List.of())) if (base.claim.covers(where)) return base;
        return null;
    }

    List<Base> in(Chunk chunk) {
        if (chunk.getWorld() != world) return List.of();
        return byChunk.getOrDefault(chunk.getChunkKey(), List.of()).stream()
                .filter(b -> (b.claim.x() >> 4) == chunk.getX() && (b.claim.z() >> 4) == chunk.getZ()).toList();
    }

    List<Claim> claims() { return bases.values().stream().map(b -> b.claim).toList(); }

    boolean overlapsBeacon(Block beacon) {
        if (beacon.getWorld() != world) return false;
        return bases.values().stream().anyMatch(b -> intersects(b.building, beacon.getX(), beacon.getZ(), PlacedBlocks.CLAIM_RADIUS));
    }

    static boolean intersects(Placement p, int x, int z, int radius) {
        return p.minX() <= x + radius && p.maxX() >= x - radius && p.minZ() <= z + radius && p.maxZ() >= z - radius;
    }
}
