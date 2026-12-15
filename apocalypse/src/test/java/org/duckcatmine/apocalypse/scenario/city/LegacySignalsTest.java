package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LegacySignalsTest {
    @Test
    void onlyFormerCrossingsOfTheSameSeedQualify() {
        CityLayout city = CityLayout.of(0L);
        assertEquals(4, LegacySignals.former(city, 120, 72).size());
        assertTrue(LegacySignals.former(CityLayout.of(22L), 120, 72).isEmpty());
        assertEquals(4, LegacySignals.former(city, -72, 72).size());
        assertTrue(LegacySignals.former(city, 120, 120).isEmpty()); // no lights for this seed
        assertTrue(LegacySignals.former(city, 121, 72).isEmpty()); // off-grid
        assertTrue(LegacySignals.former(city, 24, 24).isEmpty()); // original plaza
        assertTrue(LegacySignals.former(city, 648, 72).isEmpty()); // countryside
    }

    @Test
    void everyCandidateFitsItsOwnChunkAndAvoidsMetroEntrances() {
        CityLayout city = CityLayout.of(0L);
        for (int x = -CityLayout.CITY_EDGE; x <= CityLayout.CITY_EDGE; x += CityLayout.CELL)
            for (int z = -CityLayout.CITY_EDGE; z <= CityLayout.CITY_EDGE; z += CityLayout.CELL)
                for (var mast : LegacySignals.former(city, x, z)) {
                    assertEquals(8, x & 15);
                    assertEquals(8, z & 15);
                    assertEquals(4, Math.abs(x - mast.x()));
                    assertEquals(4, Math.abs(z - mast.z()));
                    assertTrue(Math.abs(mast.x()) < CityLayout.CITY_EDGE && Math.abs(mast.z()) < CityLayout.CITY_EDGE);
                    assertFalse(Metro.entrance(mast.x(), mast.z()));
                }
    }
}
