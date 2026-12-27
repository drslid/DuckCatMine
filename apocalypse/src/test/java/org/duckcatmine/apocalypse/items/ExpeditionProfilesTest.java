package org.duckcatmine.apocalypse.items;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class ExpeditionProfilesTest {
    @Test void onlyThirtyMatchingQuartetsUnlockThirtyDistinctProfiles() {
        var profiles = new HashSet<String>();
        for (int i = 0; i < 30; i++) {
            var ids = new String[4];
            for (int j = 0; j < 4; j++) ids[j] = Expedition.id(i,j);
            assertEquals(i, Expedition.complete(ids));
            assertTrue(profiles.add(Expedition.POWERS.get(i%6) + SuitTrait.of(i)));
            for (int j = 0; j < 4; j++) {
                ids[j] = Expedition.id((i+1)%30,j);
                assertEquals(-1, Expedition.complete(ids));
                ids[j] = null;
                assertEquals(-1, Expedition.complete(ids));
                ids[j] = Expedition.id(i,j);
            }
        }
        assertEquals(-1, Expedition.complete(new String[4]));
    }

    @Test void thermalCycleCannotBeResetBySwappingTheHelmet() {
        assertTrue(ThermalSight.active(0));
        assertTrue(ThermalSight.active(17999));
        assertFalse(ThermalSight.active(18000));
        assertFalse(ThermalSight.active(23999));
        assertTrue(ThermalSight.active(24000));
        assertEquals(1, ThermalSight.energy(0));
        assertEquals(0, ThermalSight.energy(18000));
        assertEquals(.5, ThermalSight.energy(21000));
        assertEquals(.5, ThermalSight.energy(33000));
    }
}
