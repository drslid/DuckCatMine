package org.duckcatmine.apocalypse.spawn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.duckcatmine.apocalypse.spawn.DropService.Pocket.*;

import java.util.EnumMap;
import org.junit.jupiter.api.Test;

class DropServiceTest {
    @Test void pocketsAreEmptyHalfTheTimeAndEachToolHasEqualOdds() {
        var counts = new EnumMap<DropService.Pocket, Integer>(DropService.Pocket.class);
        for (int i = 0; i < 800; i++) counts.merge(DropService.pocket(.5, i / 800.0), 1, Integer::sum);
        assertEquals(java.util.Map.of(EMPTY, 400, SHOVEL, 100, PICKAXE, 100, AXE, 100, KNIFE, 100), counts);
    }

    @Test void disabledAndGuaranteedToolsRespectTheProbabilityBoundaries() {
        assertEquals(EMPTY, DropService.pocket(0, 0));
        assertEquals(EMPTY, DropService.pocket(.25, .25));
        assertEquals(SHOVEL, DropService.pocket(1, 0));
        assertEquals(KNIFE, DropService.pocket(1, Math.nextDown(1.0)));
    }
}
