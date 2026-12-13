package org.duckcatmine.apocalypse.scenario.city;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Java-edition NBT at import only. Bound compressed bytes, inflated bytes, nesting and object count. */
record StructureNbt(Map<String, Object> fields) {
    private static final int LIMIT = 4 * 1024 * 1024;

    static StructureNbt read(InputStream source) throws IOException {
        byte[] bytes = bounded(source);
        if (bytes.length > 1 && bytes[0] == (byte) 0x1f && bytes[1] == (byte) 0x8b) {
            try (var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                bytes = bounded(gzip);
            }
        }
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readUnsignedByte() != 10) throw new IOException("Racine NBT invalide");
        in.readUTF(); // Root name can be empty, or Schematic.
        StructureNbt root = (StructureNbt) new Reader(in).payload(10, 0);
        if (in.read() != -1) throw new IOException("Données après la racine NBT");
        return root;
    }

    private static byte[] bounded(InputStream in) throws IOException {
        byte[] bytes = in.readNBytes(LIMIT + 1);
        if (bytes.length > LIMIT) throw new IOException("Schéma de plus de 4 Mio");
        return bytes;
    }

    <T> T require(String key, Class<T> type) throws IOException {
        if (type.isInstance(fields.get(key))) return type.cast(fields.get(key));
        throw new IOException("Champ NBT absent ou invalide « " + key + " »");
    }

    int number(String key) throws IOException {
        return require(key, Integer.class);
    }

    int[] vector(String key) throws IOException {
        int[] values = require(key, int[].class);
        if (values.length != 3) throw new IOException("Vecteur invalide « " + key + " »");
        return values;
    }

    private static final class Reader {
        private final DataInputStream in;
        private int remaining = 400_000;

        Reader(DataInputStream in) {
            this.in = in;
        }

        private int count(int elementSize) throws IOException {
            int n = in.readInt();
            // The stream is over the bounded byte array, so available() is exact.
            if (n < 0 || n > in.available() / elementSize) throw new IOException("Longueur NBT invalide");
            return n;
        }

        private Object payload(int type, int depth) throws IOException {
            if (depth > 32 || --remaining < 0) throw new IOException("NBT trop complexe");
            return switch (type) {
                case 1 -> (int) in.readByte();
                case 2 -> (int) in.readShort();
                case 3 -> in.readInt();
                case 4 -> in.readLong();
                case 5 -> in.readFloat();
                case 6 -> in.readDouble();
                case 7 -> in.readNBytes(count(1));
                case 8 -> in.readUTF();
                case 9 -> {
                    int element = in.readUnsignedByte();
                    if (element == 3) yield integers();
                    int n = count(1);
                    if (n > remaining) throw new IOException("Liste NBT trop longue");
                    var values = new ArrayList<>(Math.min(n, 1024));
                    for (int i = 0; i < n; i++) values.add(payload(element, depth + 1));
                    yield values;
                }
                case 10 -> {
                    Map<String, Object> values = new HashMap<>();
                    for (int kind; (kind = in.readUnsignedByte()) != 0; ) {
                        String key = in.readUTF();
                        if (values.put(key, payload(kind, depth + 1)) != null)
                            throw new IOException("Champ NBT dupliqué");
                    }
                    yield new StructureNbt(values);
                }
                case 11 -> integers();
                case 12 -> {
                    in.skipNBytes(count(Long.BYTES) * (long) Long.BYTES);
                    yield Boolean.FALSE; // No fields in either structure format need long arrays.
                }
                default -> throw new IOException("Type NBT inconnu " + type);
            };
        }

        private int[] integers() throws IOException {
            int[] values = new int[count(Integer.BYTES)];
            for (int i = 0; i < values.length; i++) values[i] = in.readInt();
            return values;
        }
    }
}
