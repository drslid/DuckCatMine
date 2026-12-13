package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Random;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class UrbanDetailsTest {
    @Test
    void everyAvenueKeepsItsLanesAndCrossingsInNegativeChunks() {
        for (int x = -CityLayout.CITY_EDGE; x <= CityLayout.CITY_EDGE; x++) {
            int dx = StreetDetails.offset(x);
            assertEquals(CityLayout.roadDistance(x), Math.abs(dx));
            assertEquals(dx, StreetDetails.offset(x + CityLayout.CELL));
        }
        for (int sign : new int[]{-1, 1}) {
            for (int lane = 1; lane <= CityLayout.ROAD_HALF; lane++) {
                assertEquals(Material.WHITE_CONCRETE, StreetDetails.paving(-8 * sign, lane * sign));
                assertEquals(Material.WHITE_CONCRETE, StreetDetails.paving(lane * sign, 8 * sign));
                assertNull(StreetDetails.paving(8 * sign, lane * sign));
                assertNull(StreetDetails.paving(lane * sign, -8 * sign));
            }
            for (int d = 5; d <= 7; d++) {
                assertEquals(Material.YELLOW_TERRACOTTA, StreetDetails.paving(d * sign, 4));
                assertEquals(Material.YELLOW_TERRACOTTA, StreetDetails.paving(-4, d * sign));
                for (int lane = -3; lane <= 3; lane++) {
                    assertNull(StreetDetails.paving(lane, d * sign));
                    assertNull(StreetDetails.paving(d * sign, lane));
                }
            }
        }
        assertEquals(Material.WAXED_WEATHERED_COPPER_GRATE, StreetDetails.paving(12, -3));
        assertEquals(Material.CHISELED_POLISHED_BLACKSTONE, StreetDetails.paving(-1, 16));
    }

    @Test
    void theRoofAndTheOriginalLootGeneratorUseTheSameHeightAndDrawSequence() {
        for (long seed = -128; seed < 128; seed++) {
            assertEquals(new Random(seed).nextInt(7) == 5, LegacyHomes.flat(seed));
            Random original = new Random(seed), actual = new Random(seed);
            assertEquals(3 + original.nextInt(3), LegacyHomes.storeys(actual));
            assertEquals(original.nextLong(), actual.nextLong());
        }
    }
}
