package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class VeilDropTest {
    @Test void veilUsesTheServerBonusChanceAndOnlyTheTwoMatchingInfected() {
        assertTrue(LootRules.veil("walker", .12, .11999));
        assertTrue(LootRules.veil("crawler", 1, .99999));
        assertFalse(LootRules.veil("walker", .12, .12));
        assertFalse(LootRules.veil("crawler", 0, 0));
        assertFalse(LootRules.veil("runner", 1, 0));
        assertFalse(LootRules.veil(null, 1, 0));
    }
}
