package org.duckcatmine.apocalypse.scenario.city;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

/** Compiled vanilla structure or Sponge schematic. Never copy entities, inventories or block-entity NBT. */
record StructureTemplate(int width, int height, int depth, int floor, List<Row> rows) {
    private static final int MAX_PALETTE = 4096;
    record Row(int x, int end, int y, int z, BlockData block, boolean container, PlaceType loot) {}

    static List<StructureTemplate> read(InputStream source, Function<String, BlockData> resolve) throws IOException {
        var root = StructureNbt.read(source);
        if (root.fields().containsKey("Schematic")) root = root.require("Schematic", StructureNbt.class);
        if (root.fields().containsKey("Version")) return List.of(decode(root, null, resolve));
        if (!root.fields().containsKey("palettes"))
            return List.of(decode(root, root.require("palette", List.class), resolve));
        // Vanilla can reuse the same block indices across several material palettes.
        List<?> palettes = root.require("palettes", List.class);
        if (palettes.isEmpty() || palettes.size() > 8) throw new IOException("Nombre de palettes hors limites");
        var variants = new ArrayList<StructureTemplate>();
        for (Object palette : palettes) {
            if (!(palette instanceof List<?> states)) throw new IOException("Palette NBT invalide");
            variants.add(decode(root, states, resolve));
        }
        return List.copyOf(variants);
    }

    private static StructureTemplate decode(StructureNbt root, List<?> states, Function<String, BlockData> resolve)
            throws IOException {
        boolean sponge = states == null;
        int[] size = sponge ? new int[]{root.number("Width"), root.number("Height"), root.number("Length")}
                : root.vector("size");
        int width = size[0], height = size[1], depth = size[2];
        int floor = root.fields().containsKey("city_floor") ? root.number("city_floor") : 0;
        if (width < 1 || width > 35 || depth < 1 || depth > 35 || height < 1 || height > 32
                || floor < 0 || floor >= height || floor > 5)
            throw new IOException("Dimensions du schéma ou niveau du sol hors limites");

        BlockData[] blocks = new BlockData[width * height * depth];
        Map<Integer, PlaceType> loot = new HashMap<>();
        if (sponge) readSponge(root, blocks, resolve);
        else readVanilla(root, states, size, blocks, loot, resolve);

        // X runs, ordered bottom up. Keep pumps as individual writes for CityLayout.pumps.
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < blocks.length; i++) {
            BlockData block = blocks[i];
            if (block == null || block.getMaterial() == Material.STRUCTURE_VOID) continue;
            int x = i % width, y = i / (width * depth), z = i / width % depth;
            boolean container = switch (block.getMaterial()) {
                case CHEST, BARREL, DISPENSER, DROPPER -> true;
                default -> false;
            };
            PlaceType place = loot.get(i);
            if (place != null && !container) throw new IOException("Butin sans conteneur");
            if (!container && block.getMaterial() != Material.IRON_BLOCK && block.getMaterial() != Material.ANDESITE_WALL)
                while (i % width < width - 1 && blocks[i + 1] == block && !loot.containsKey(i + 1)) i++;
            rows.add(new Row(x, i % width, y - floor, z, block, container, place));
        }
        if (rows.isEmpty()) throw new IOException("Schéma vide");
        return new StructureTemplate(width, height, depth, floor, List.copyOf(rows));
    }

    private static BlockData resolve(String name, Function<String, BlockData> resolver) throws IOException {
        if (name.length() > 1024) throw new IOException("État de bloc trop long");
        // A trapped chest is a storage prop here. Never wire imported storage to neighbouring redstone.
        if (name.startsWith("minecraft:trapped_chest") || name.startsWith("trapped_chest"))
            name = name.replace("trapped_chest", "chest");
        BlockData data = resolver.apply(name);
        switch (data.getMaterial()) {
            case COMMAND_BLOCK, CHAIN_COMMAND_BLOCK, REPEATING_COMMAND_BLOCK, STRUCTURE_BLOCK, JIGSAW,
                 SPAWNER, TRIAL_SPAWNER, VAULT, BARRIER, TNT, RESPAWN_ANCHOR, NETHER_PORTAL, END_PORTAL,
                 END_PORTAL_FRAME, END_GATEWAY ->
                    throw new IOException("Bloc technique interdit « " + name + " »");
            default -> { return data; }
        }
    }

    private static void readVanilla(StructureNbt root, List<?> states, int[] size, BlockData[] blocks,
                                    Map<Integer, PlaceType> loot, Function<String, BlockData> resolver) throws IOException {
        if (states.isEmpty() || states.size() > MAX_PALETTE) throw new IOException("Palette invalide");
        var palette = new ArrayList<BlockData>(states.size());
        for (Object entry : states) {
            if (!(entry instanceof StructureNbt state)) throw new IOException("État NBT invalide");
            String name = state.require("Name", String.class);
            if (state.fields().containsKey("Properties")) {
                var props = state.require("Properties", StructureNbt.class);
                var suffix = new StringJoiner(",", "[", "]").setEmptyValue("");
                for (String key : props.fields().keySet()) suffix.add(key + "=" + props.require(key, String.class));
                name += suffix;
            }
            palette.add(resolve(name, resolver));
        }
        for (Object entry : root.require("blocks", List.class)) {
            if (!(entry instanceof StructureNbt block)) throw new IOException("Bloc NBT invalide");
            int[] p = block.vector("pos");
            for (int j = 0; j < 3; j++) if (p[j] < 0 || p[j] >= size[j]) throw new IOException("Bloc hors schéma");
            int index = (p[1] * size[2] + p[2]) * size[0] + p[0], id = block.number("state");
            if (blocks[index] != null || id < 0 || id >= palette.size()) throw new IOException("Bloc dupliqué ou état inconnu");
            blocks[index] = palette.get(id);
            if (block.fields().containsKey("city_loot")) {
                String key = block.require("city_loot", String.class);
                PlaceType place = PlaceType.byId(key);
                if (place == null) throw new IOException("Table de butin inconnue « " + key + " »");
                loot.put(index, place);
            }
        }
    }

    private static void readSponge(StructureNbt root, BlockData[] blocks, Function<String, BlockData> resolver)
            throws IOException {
        int version = root.number("Version");
        if (version != 2 && version != 3) throw new IOException("Version Sponge non prise en charge " + version);
        var section = version == 3 ? root.require("Blocks", StructureNbt.class) : root;
        var entries = section.require("Palette", StructureNbt.class);
        var palette = new HashMap<Integer, BlockData>();
        for (String name : entries.fields().keySet()) {
            int id = entries.number(name);
            if (id < 0 || id >= MAX_PALETTE || palette.containsKey(id)) throw new IOException("Indice de palette invalide");
            palette.put(id, resolve(name, resolver));
        }
        byte[] bytes = section.require(version == 3 ? "Data" : "BlockData", byte[].class);
        int cursor = 0;
        for (int i = 0; i < blocks.length; i++) {
            // An unsigned VarInt below MAX_PALETTE can take at most two bytes.
            if (cursor >= bytes.length) throw new IOException("Données Sponge tronquées");
            int id = Byte.toUnsignedInt(bytes[cursor++]);
            if (id >= 128) {
                if (cursor >= bytes.length || bytes[cursor] <= 0) throw new IOException("VarInt Sponge invalide");
                id = (id & 127) | bytes[cursor++] << 7;
            }
            blocks[i] = palette.get(id);
            if (blocks[i] == null) throw new IOException("État Sponge inconnu");
        }
        if (cursor != bytes.length) throw new IOException("Trop de blocs Sponge");
    }

    void draw(Frame frame, int floorY, PlaceType defaultPlace) {
        int offset = frame.width() / 2 - width / 2;
        for (Row row : rows) {
            int x = offset + row.x(), y = floorY + row.y(), z = row.z();
            if (row.container()) frame.container(x, y, z, row.block(), (row.loot() == null ? defaultPlace : row.loot()).inModule());
            else if (row.end() == row.x()) frame.set(x, y, z, row.block());
            else frame.fill(x, y, z, offset + row.end(), y, z, row.block());
        }
    }
}
