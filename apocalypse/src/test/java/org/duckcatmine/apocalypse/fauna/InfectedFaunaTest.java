package org.duckcatmine.apocalypse.fauna;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class InfectedFaunaTest {
    @Test
    void allThreeKindsAndIncubationsShareTheAnimalBudget() {
        var counts = Map.of(FaunaService.WOLF, 2, FaunaService.BLACK_WOLF, 4,
                FaunaService.LIVESTOCK, 11, "walker", 15);
        assertEquals(20, FaunaService.infectedCount(counts, 3));
        assertEquals(0, FaunaService.infectedCount(Map.of("runner", 4), 0));
        assertTrue(FaunaService.isAnimalKind(FaunaService.BLACK_WOLF));
        assertFalse(FaunaService.isAnimalKind("walker"));
        assertFalse(FaunaService.isAnimalKind(null));
    }
}
