package org.duckcatmine.apocalypse.fauna;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.util.UUID;
import org.duckcatmine.apocalypse.items.StoredInventory;
import org.junit.jupiter.api.Test;

class SaddlebagsTest {
    @Test
    void onlyTheOwnerWithinReachMayTransferEvenAfterAnotherRiderUsesTheHorse() {
        UUID owner = UUID.randomUUID();
        assertTrue(Saddlebags.withinReach(owner, owner, 4.5 * 4.5));
        assertFalse(Saddlebags.withinReach(owner, owner, 4.5 * 4.5 + .01));
        assertFalse(Saddlebags.withinReach(owner, UUID.randomUUID(), 1));
        assertFalse(Saddlebags.withinReach(null, owner, 1));
        assertFalse(Saddlebags.withinReach(owner, owner, Double.NaN));
    }

    @Test
    void aPackHasExactlyOneRowAndRefusesTruncatedOrOversizedPayloads() {
        assertEquals(9, Saddlebags.CAPACITY);
        byte[] empty = ByteBuffer.allocate(5 + 9 * 4).put((byte) 1).putInt(9).array();
        assertEquals(9, StoredInventory.checkedSlots(empty, Saddlebags.CAPACITY));
        for (int count : new int[]{0, 8, 10, 18, 27}) {
            byte[] wrong = ByteBuffer.allocate(5 + count * 4).put((byte) 1).putInt(count).array();
            assertThrows(IllegalArgumentException.class, () -> StoredInventory.checkedSlots(wrong, Saddlebags.CAPACITY));
        }
        ByteBuffer.wrap(empty).putInt(5, Integer.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> StoredInventory.checkedSlots(empty, Saddlebags.CAPACITY));
    }
}
