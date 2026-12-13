package org.duckcatmine.apocalypse.items;

import java.nio.ByteBuffer;

/** Validate a row-based inventory before decoding its item stacks from an entity's persistent data. */
public final class StoredInventory {
    private StoredInventory() {}

    /** Paper v1 writes a count and a length per stack. Check before Paper allocates from these lengths. */
    public static int checkedSlots(byte[] raw, int capacity) {
        ByteBuffer data = ByteBuffer.wrap(raw);
        if (data.remaining() < 5 || data.get() != 1) throw new IllegalArgumentException("Format d’inventaire inconnu");
        int count = data.getInt();
        if (count < 9 || count % 9 != 0 || count > capacity)
            throw new IllegalArgumentException("Capacité d’inventaire incohérente");
        for (int i = 0; i < count; i++) {
            if (data.remaining() < 4) throw new IllegalArgumentException("Inventaire tronqué");
            int size = data.getInt();
            if (size < 0 || size > data.remaining()) throw new IllegalArgumentException("Objet tronqué");
            data.position(data.position() + size);
        }
        if (data.hasRemaining()) throw new IllegalArgumentException("Données d’inventaire excédentaires");
        return count;
    }
}
