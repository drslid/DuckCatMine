package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SiegePositionsTest {
    @Test void countsOnlyLiveAttackersInTheCurrentContactWindow() {
        UUID gone = UUID.randomUUID();
        var hits = Map.of(UUID.randomUUID(), 7_000L, UUID.randomUUID(), 6_999L, gone, 9_000L,
                UUID.randomUUID(), 10_000L, UUID.randomUUID(), 10_001L);
        assertEquals(2, SiegeManager.activeAttackers(hits, 10_000, id -> !id.equals(gone)));
        assertEquals(0, SiegeManager.activeAttackers(hits, 13_002, id -> true));
        assertEquals(0, SiegeManager.activeAttackers(Map.of(), 10_000, id -> true));
    }
}
