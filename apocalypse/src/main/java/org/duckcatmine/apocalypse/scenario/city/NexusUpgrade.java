package org.duckcatmine.apocalypse.scenario.city;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;

/** One console operation on a single existing room. Accept only complete, unmodified generator layouts. */
final class NexusUpgrade {
    private static final Set<Material> ORIGINAL = Set.of(Material.AIR, Material.COBWEB,
            Material.WHITE_CONCRETE, Material.POLISHED_DIORITE);

    private NexusUpgrade() {}

    static String run(DuckCatApocalypse plugin, World world, boolean apply) {
        CityLayout layout = CityLayout.of(world.getSeed());
        var lab = layout.placementsAt(CityLayout.LAB_X, CityLayout.LAB_Z).stream()
                .filter(p -> p.kind() == Kind.LAB).findFirst().orElseThrow();
        BlueprintCanvas original = new BlueprintCanvas(), legacy = new BlueprintCanvas(), target = new BlueprintCanvas();
        Structures.render(lab, original, layout);
        Frame frame = new Frame(legacy, lab.minX(), lab.minZ(), lab.width(), lab.depth(), lab.front());
        int u = RuralDetails.ROOM_U, v = RuralDetails.ROOM_V;
        int y = lab.floorY();
        RuralDetails.coldRoom(frame.sub(u, v, 8, 9), y, true);
        RuralDetails.decorate(lab, target);
        int x0 = Math.min(frame.worldX(u, v), frame.worldX(u + 7, v + 8));
        int z0 = Math.min(frame.worldZ(u, v), frame.worldZ(u + 7, v + 8));
        BoundingBox bounds = new BoundingBox(x0, y, z0, x0 + 8, y + 6, z0 + 9);
        if (target.blocks.isEmpty() || !legacy.blocks.keySet().equals(target.blocks.keySet())
                || target.blocks.keySet().stream().anyMatch(pos -> !bounds.contains(pos.x(), pos.y(), pos.z())))
            throw new IllegalStateException("NEXUS : plan de la salle invalide.");
        if (plugin.placed().claims().stream().anyMatch(c -> c.world().equals(world.getName())
                && c.x() >= x0 - 12 && c.x() < x0 + 20 && c.z() >= z0 - 12 && c.z() < z0 + 21))
            throw new IllegalStateException("NEXUS : base à proximité.");
        for (int cx = x0 >> 4; cx <= (x0 + 7) >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= (z0 + 8) >> 4; cz++) {
                if (!world.isChunkGenerated(cx, cz) || (!world.isChunkLoaded(cx, cz) && !world.loadChunk(cx, cz, false)))
                    throw new IllegalStateException("NEXUS : salle absente ou incomplète.");
            }
        }
        if (!world.getNearbyEntities(bounds).isEmpty()) throw new IllegalStateException("NEXUS : salle occupée.");

        Map<Block, BlockData> before = new LinkedHashMap<>(), after = new LinkedHashMap<>();
        boolean pristine = true, previous = true, current = true;
        for (int x = x0; x < x0 + 8; x++) for (int z = z0; z < z0 + 9; z++) {
            if (plugin.renovator().protectedArea(world, x, z)) throw new IllegalStateException("NEXUS : zone protégée.");
            for (int h = 0; h <= 5; h++) {
                Pos pos = new Pos(x, y + h, z);
                Block block = world.getBlockAt(x, y + h, z);
                BlockData actual = block.getBlockData();
                BlockData empty = original.blocks.getOrDefault(pos, B.AIR);
                BlockData wanted = target.blocks.getOrDefault(pos, empty);
                pristine &= actual.equals(empty);
                previous &= actual.equals(legacy.blocks.getOrDefault(pos, empty));
                current &= actual.equals(wanted);
                if ((!pristine && !previous && !current) || !ORIGINAL.contains(empty.getMaterial())
                        || block.getState(false) instanceof TileState || plugin.placed().get(block) != null)
                    throw new IllegalStateException("NEXUS_PROTECTED : salle modifiée ou protégée en " + pos);
                if (!actual.equals(wanted)) {
                    before.put(block, actual);
                    after.put(block, wanted);
                }
            }
        }
        if (current) return "NEXUS_CURRENT · Chambre froide déjà installée.";
        String report = " · " + after.size() + " blocs à NEXUS, Y=" + y;
        if (!apply) return "NEXUS_READY" + report;
        try {
            after.forEach((block, data) -> block.setBlockData(data, false));
            if (!after.entrySet().stream().allMatch(e -> e.getKey().getBlockData().equals(e.getValue())))
                throw new IllegalStateException("NEXUS : écriture incomplète.");
        } catch (RuntimeException error) {
            before.forEach((block, data) -> block.setBlockData(data, false));
            throw error;
        }
        return "NEXUS_APPLIED" + report;
    }
}
