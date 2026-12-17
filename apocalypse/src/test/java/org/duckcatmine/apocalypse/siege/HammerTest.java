package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.duckcatmine.apocalypse.siege.SiegeManager.MaterialCost;
import org.junit.jupiter.api.Test;

class HammerTest {
    @Test void repairsUseTheSameSuppliesAsManualPatching() {
        assertEquals(MaterialCost.WOOD, MaterialCost.of("wood"));
        assertEquals(MaterialCost.WOOD, MaterialCost.of("barricade"));
        assertEquals(MaterialCost.WOOD, MaterialCost.of("soft"));
        assertEquals(MaterialCost.METAL, MaterialCost.of("metal"));
        assertEquals(MaterialCost.METAL, MaterialCost.of("reinforced"));
        assertEquals(MaterialCost.GLASS, MaterialCost.of("glass"));
        assertEquals(MaterialCost.STONE, MaterialCost.of("stone"));
        assertNull(MaterialCost.of("station"));
    }

    @Test void chargesOnlyWhatIsNeededIncludingTheLastPartialPatch() {
        assertEquals(0, MaterialCost.WOOD.needed(0));
        assertEquals(1, MaterialCost.GLASS.needed(.1));
        assertEquals(1, MaterialCost.WOOD.needed(12));
        assertEquals(2, MaterialCost.WOOD.needed(12.1));
        assertEquals(2, MaterialCost.GLASS.needed(24));
        assertEquals(4, MaterialCost.STONE.needed(120));
        assertEquals(1, MaterialCost.METAL.needed(60));
        assertEquals(5, MaterialCost.METAL.needed(249));
    }
}
