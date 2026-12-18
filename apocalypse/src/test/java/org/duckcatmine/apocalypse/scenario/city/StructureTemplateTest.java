package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPOutputStream;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.structure.StructureRotation;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.junit.jupiter.api.Test;

class StructureTemplateTest {
    // Record the actual Paper rotation requested by Frame, without a running Bukkit registry.
    private static BlockData block(String state) {
        String id = state.split("\\[", 2)[0].replace("minecraft:", "");
        var material = Material.valueOf(id.toUpperCase(Locale.ROOT));
        var rotation = new StructureRotation[]{StructureRotation.NONE};
        return (BlockData) Proxy.newProxyInstance(BlockData.class.getClassLoader(), new Class<?>[]{BlockData.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getMaterial" -> material;
                    case "clone" -> block(state);
                    case "rotate" -> rotation[0] = (StructureRotation) args[0];
                    case "getAsString" -> state + "/" + rotation[0];
                    default -> throw new AssertionError(method.getName());
                });
    }

    private static StructureTemplate parse(byte[] bytes) throws IOException {
        return StructureTemplate.read(new ByteArrayInputStream(bytes), StructureTemplateTest::block).getFirst();
    }

    private static final List<String> HOMES = Pavilions.FAMILIES.stream().flatMap(List::stream).toList();

    @Test
    void workshopsMatchTheirHistoricalLotsInEveryRotation() throws IOException {
        var houses = Path.of("src/main/resources/structures/houses");
        for (var family : Pavilions.FAMILIES) {
            var original = parse(Files.readAllBytes(houses.resolve(family.getFirst() + ".nbt")));
            for (var name : family.subList(1, family.size())) {
                var next = parse(Files.readAllBytes(houses.resolve(name + ".nbt")));
                assertEquals(StructureLibrary.Garage.of(original), StructureLibrary.Garage.of(next), name);
                assertEquals(15, next.width());
                assertEquals(14, next.depth());
                assertEquals(5, next.floor());
                for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                    var before = new BlueprintCanvas();
                    var after = new BlueprintCanvas();
                    original.draw(new Frame(before, -19, 13, 15, 14, face), 64, PlaceType.HOUSE);
                    next.draw(new Frame(after, -19, 13, 15, 14, face), 64, PlaceType.HOUSE);
                    assertEquals(before.containers, after.containers, name);
                    before.blocks.forEach((at, block) -> {
                        var type = block.getMaterial();
                        if (before.containers.containsKey(at) || type.name().endsWith("_BED") || type.name().endsWith("_DOOR")
                                || type == Material.LADDER || type == Material.CAULDRON || type == Material.TRIPWIRE_HOOK)
                            assertEquals(block.getAsString(), after.blocks.get(at).getAsString(), name + " " + at);
                    });
                }
            }
        }
    }

    @Test
    void atticAddsExactlyOneThemedCacheAboveTheOldHouseWithoutMovingItsBedsOrStorage() throws IOException {
        var resources = Path.of("src/main/resources");
        var themes = java.util.Map.of("heath", PlaceType.CELLAR, "hill", PlaceType.HARDWARE,
                "lockdown", PlaceType.SURVIVOR, "orchard", PlaceType.STOCKPILE);
        for (var entry : themes.entrySet()) {
            String file = "houses/" + entry.getKey() + ".nbt";
            var old = parse(Files.readAllBytes(resources.resolve("history/v8").resolve(file)));
            var house = parse(Files.readAllBytes(resources.resolve("structures").resolve(file)));
            var garage = StructureLibrary.Garage.of(house);
            assertEquals(StructureLibrary.Garage.of(old), garage);
            for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                var p = new CityLayout.Placement(CityLayout.Kind.HOUSE_LARGE, -31, -8, 15, 14, face, 0, 64);
                var before = new BlueprintCanvas();
                var after = new BlueprintCanvas();
                var f = new Frame(after, p.minX(), p.minZ(), 15, 14, face);
                old.draw(new Frame(before, p.minX(), p.minZ(), 15, 14, face), 64, PlaceType.HOUSE);
                house.draw(f, 64, PlaceType.HOUSE);
                int cache = garage.mirrored() ? 11 : 3, ladder = garage.mirrored() ? 6 : 8;
                var pos = new Pos(f.worldX(cache, 6), 75, f.worldZ(cache, 6));
                assertEquals(entry.getValue(), after.containers.remove(pos));
                assertEquals(before.containers, after.containers);
                before.blocks.forEach((at, block) -> {
                    if (block.getMaterial().name().endsWith("_BED") || before.containers.containsKey(at))
                        assertEquals(block.getAsString(), after.blocks.get(at).getAsString());
                });
                for (int h = 6; h <= 10; h++)
                    assertEquals(Material.LADDER, after.blocks.get(new Pos(f.worldX(ladder, 10), 64 + h, f.worldZ(ladder, 10))).getMaterial());
                assertEquals(EclipseRoom.INSIDE, EclipseRoom.at(p, pos.x(), pos.y(), pos.z(), garage));
                assertEquals(EclipseRoom.INSIDE, EclipseRoom.at(p, f.worldX(ladder, 10), 75, f.worldZ(ladder, 10), garage));
                assertEquals(EclipseRoom.OUTSIDE, EclipseRoom.at(p, f.worldX(14 - cache, 6), 75, f.worldZ(14 - cache, 6), garage));
            }
        }
    }

    @Test
    void eclipseStartsOutsideTheActualFacadeOfEveryMirroredAndRotatedHouse() throws IOException {
        for (String name : HOMES) {
            var template = parse(Files.readAllBytes(Path.of("src/main/resources/structures/houses", name + ".nbt")));
            var garage = StructureLibrary.Garage.of(template);
            boolean mirror = List.of("hill", "painter", "lockdown", "clockmaker").contains(name);
            boolean upper = List.of("heath", "hill", "mariner", "potter", "painter").contains(name);
            assertEquals(new StructureLibrary.Garage(mirror, upper ? 4 : 1), garage);
            for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                var p = new CityLayout.Placement(CityLayout.Kind.HOUSE_SMALL, -23, -7, 15, 14, face, 0, 64);
                var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), face);
                int wing = mirror ? 3 : 11;
                for (int v : List.of(0, 1, 2, 3, 5, 11, 12, 13))
                    assertEquals(v > 2 && v < 12 ? EclipseRoom.INSIDE : EclipseRoom.OUTSIDE,
                            EclipseRoom.at(p, f.worldX(7, v), 65, f.worldZ(7, v), garage), name);
                for (int v : List.of(1, 2, 3, 4, 5, 8, 11)) {
                    int x = f.worldX(wing, v), z = f.worldZ(wing, v);
                    assertEquals(v > garage.front() ? EclipseRoom.INSIDE : EclipseRoom.OUTSIDE,
                            EclipseRoom.at(p, x, 65, z, garage), name);
                    assertEquals(upper && v > 5 && v < 10 ? EclipseRoom.INSIDE : EclipseRoom.OUTSIDE,
                            EclipseRoom.at(p, x, 70, z, garage), name);
                }
            }
        }
    }

    @Test
    void repairsMatchOnlyTheSevenBundledWallBlocksEvenAcrossChunkSeams() throws IOException {
        for (String name : HOMES) {
            var template = parse(Files.readAllBytes(Path.of("src/main/resources/structures/houses", name + ".nbt")));
            for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                var p = new CityLayout.Placement(CityLayout.Kind.HOUSE_SMALL, -23, -7, 15, 14, face, 0, 64);
                var canvas = new BlueprintCanvas();
                var f = new Frame(canvas, p.minX(), p.minZ(), 15, 14, face);
                template.draw(f, p.floorY(), PlaceType.HOUSE);
                var slots = HomeRepairs.masonry(p);
                assertEquals(7, slots.size());
                var wall = canvas.blocks.get(new Pos(f.worldX(7, 2), 68, f.worldZ(7, 2))).getMaterial();
                for (int u = 6; u <= 8; u++) for (int y = 65; y <= 67; y++) {
                    var pos = new Pos(f.worldX(u, 2), y, f.worldZ(u, 2));
                    boolean door = u == 7 && y < 67;
                    assertEquals(!door, slots.contains(pos));
                    assertEquals(door ? Material.DARK_OAK_DOOR : wall, canvas.blocks.get(pos).getMaterial());
                }
            }
        }
    }

    @Test
    void allBundledTemplatesUseRecognisedMaterialsAndRoomTables() throws IOException {
        try (var files = Files.walk(Path.of("src/main/resources/structures"))) {
            var models = files.filter(path -> path.toString().endsWith(".nbt") || path.toString().endsWith(".schem")).toList();
            assertTrue(models.size() >= 9);
            for (var file : models) try (var source = Files.newInputStream(file)) {
                var variants = StructureTemplate.read(source, StructureTemplateTest::block);
                if (file.endsWith("houses/heath.nbt")) {
                    assertEquals(5, variants.getFirst().floor());
                    assertTrue(variants.getFirst().rows().stream().anyMatch(row -> row.loot() == PlaceType.KITCHEN));
                }
            }
        }
    }

    @Test
    void multiplePalettesKeepContainerRolesAndValidateEveryVariant() throws IOException {
        var variants = StructureTemplate.read(new ByteArrayInputStream(vanilla("chest", "kitchen", 0, true)),
                StructureTemplateTest::block);
        assertEquals(2, variants.size());
        assertEquals(Material.CHEST, variants.getFirst().rows().getFirst().block().getMaterial());
        assertEquals(Material.DROPPER, variants.getLast().rows().getFirst().block().getMaterial());
        assertTrue(variants.stream().allMatch(t -> t.rows().getFirst().loot() == PlaceType.KITCHEN));
    }

    @Test
    void rotateCoordinatesAndStatesWithoutMutatingThePalette() throws IOException {
        var template = parse(vanilla("chest", "kitchen", 0));
        var faces = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH);
        var corners = List.of(new Pos(-16, 69, -8), new Pos(-16, 69, -9),
                new Pos(-13, 69, -9), new Pos(-15, 69, -6), new Pos(-16, 69, -8));
        var turns = List.of("NONE", "CLOCKWISE_90", "CLOCKWISE_180", "COUNTERCLOCKWISE_90", "NONE");
        for (int i = 0; i < faces.size(); i++) {
            var canvas = new BlueprintCanvas();
            template.draw(new Frame(canvas, -16, -9, 4, 2, faces.get(i)), 70, PlaceType.HOUSE);
            assertEquals(PlaceType.KITCHEN, canvas.containers.get(corners.get(i)));
            assertEquals("minecraft:chest[facing=north]/" + turns.get(i), canvas.blocks.get(corners.get(i)).getAsString());
            assertTrue(canvas.containers.containsValue(PlaceType.HOUSE));
            assertEquals(2, canvas.containers.size());
        }
    }

    @Test
    void spongeV2GzipAndReferenceFixtureUseXThenZThenY() throws IOException {
        // The isolated Docker build only copies the plugin directory. Always test a gzip V2 export there too.
        var bytes = new ByteArrayOutputStream();
        try (var gzip = new GZIPOutputStream(bytes)) {
            gzip.write(sponge(2, new byte[]{0, 0, 0, 1, 0, 1, 0, 1}));
        }
        var canvas = new BlueprintCanvas();
        parse(bytes.toByteArray()).draw(new Frame(canvas, 0, 0, 2, 2, BlockFace.NORTH), 64, PlaceType.GARAGE);
        assertEquals(3, canvas.containers.size());
        for (var point : List.of(new Pos(1, 64, 1), new Pos(1, 65, 0), new Pos(1, 65, 1)))
            assertEquals(PlaceType.MOTORPOOL, canvas.containers.get(point));

        Path fixture = Path.of("../tests/fixtures/sample.schem");
        if (Files.isRegularFile(fixture)) {
            var sample = parse(Files.readAllBytes(fixture));
            var blocks = new BlueprintCanvas();
            sample.draw(new Frame(blocks, 0, 0, 3, 3, BlockFace.WEST), 64, PlaceType.HOUSE);
            assertEquals(27, blocks.blocks.size());
            assertTrue(blocks.blocks.values().stream().allMatch(b -> b.getMaterial() == Material.STONE_BRICKS));
            assertEquals(9, sample.rows().size());
        }
    }

    @Test
    void spongeV3NestedCompoundUsesVarIntsAndCentresTheEntrance() throws IOException {
        var template = parse(sponge(3, new byte[]{0, 0, 0, 0, 0, 0, 0, (byte) 128, 1}));
        var canvas = new BlueprintCanvas();
        template.draw(new Frame(canvas, 0, 0, 7, 4, BlockFace.SOUTH), 61, PlaceType.POLICE);
        assertEquals(PlaceType.PATROL, canvas.containers.get(new Pos(3, 62, 2)));
        assertEquals(1, canvas.containers.size());
        assertEquals("minecraft:dispenser[facing=east]/CLOCKWISE_180",
                canvas.blocks.get(new Pos(3, 62, 2)).getAsString());
    }

    @Test
    void failClosedOnInvalidCoordinatesTablesOrBlockData() throws IOException {
        assertThrows(IOException.class, () -> parse(vanilla("chest", "kitchen", 4)));
        assertThrows(IOException.class, () -> parse(vanilla("chest", "unknown", 0)));
        assertThrows(IOException.class, () -> parse(vanilla("command_block", "kitchen", 0)));
        assertThrows(IOException.class, () -> parse(sponge(2, new byte[]{1, 1})));
        assertThrows(IOException.class, () -> parse(sponge(3, new byte[]{(byte) 128})));
        assertThrows(IOException.class, () -> parse(sponge(2, new byte[]{7, 0, 0, 0, 0, 0, 0, 0})));
        assertThrows(IOException.class, () -> parse(sponge(3, new byte[9])));
        // A declared array length cannot trigger allocation before the remaining input is checked.
        assertThrows(IOException.class, () -> parse(new byte[]{10, 0, 0, 11, 0, 0, 127, -1, -1, -1}));
    }

    private static void tag(DataOutputStream out, int type, String key) throws IOException {
        out.writeByte(type);
        out.writeUTF(key);
    }

    private static void vector(DataOutputStream out, String key, int x, int y, int z) throws IOException {
        tag(out, 9, key);
        out.writeByte(3);
        out.writeInt(3);
        out.writeInt(x);
        out.writeInt(y);
        out.writeInt(z);
    }

    private static byte[] vanilla(String material, String loot, int x) throws IOException {
        return vanilla(material, loot, x, false);
    }

    private static byte[] vanilla(String material, String loot, int x, boolean multiple) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        tag(out, 10, "");
        vector(out, "size", 4, 3, 2);
        tag(out, 3, "city_floor"); out.writeInt(1);
        tag(out, 9, multiple ? "palettes" : "palette");
        if (multiple) { out.writeByte(9); out.writeInt(2); }
        for (String id : multiple ? List.of(material, "dropper") : List.of(material)) {
            out.writeByte(10); out.writeInt(2);
            tag(out, 8, "Name"); out.writeUTF("minecraft:" + id);
            tag(out, 10, "Properties");
            tag(out, 8, "facing"); out.writeUTF("north");
            out.writeByte(0); out.writeByte(0);
            tag(out, 8, "Name"); out.writeUTF("minecraft:barrel");
            out.writeByte(0);
        }
        tag(out, 9, "blocks"); out.writeByte(10); out.writeInt(2);
        vector(out, "pos", x, 0, 1);
        tag(out, 3, "state"); out.writeInt(0);
        tag(out, 8, "city_loot"); out.writeUTF(loot);
        out.writeByte(0);
        vector(out, "pos", 3, 2, 0);
        tag(out, 3, "state"); out.writeInt(1);
        out.writeByte(0); out.writeByte(0);
        return bytes.toByteArray();
    }

    private static byte[] sponge(int version, byte[] data) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        tag(out, 10, version == 2 ? "Schematic" : "");
        if (version == 3) tag(out, 10, "Schematic");
        tag(out, 3, "Version"); out.writeInt(version);
        for (String size : List.of("Width", "Height", "Length")) {
            tag(out, 2, size); out.writeShort(2);
        }
        if (version == 3) tag(out, 10, "Blocks");
        tag(out, 10, "Palette");
        tag(out, 3, "minecraft:air"); out.writeInt(0);
        tag(out, 3, "minecraft:dispenser[facing=east]"); out.writeInt(version == 2 ? 1 : 128);
        out.writeByte(0);
        tag(out, 7, version == 2 ? "BlockData" : "Data");
        out.writeInt(data.length); out.write(data);
        out.writeByte(0);
        if (version == 3) { out.writeByte(0); out.writeByte(0); }
        return bytes.toByteArray();
    }
}
