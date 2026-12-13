package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class StreetVergeTest {
    @Test
    void rootBedsKeepTheTrafficLanesDrainageLightsAndStationEntrancesFree() {
        int shrubs = 0, asphalt = 0;
        for (boolean alongX : new boolean[]{true, false}) {
            for (int line : new int[]{Metro.Z, -24, 24, 72}) {
                for (int along = -600; along <= 600; along++) {
                    for (int lane = -5; lane <= 5; lane++) {
                        int x = alongX ? along : line + lane, z = alongX ? line + lane : along;
                        var verge = StreetVerge.at(417, x, z);
                        int distance = CityLayout.roadDistance(along);
                        if (Math.abs(lane) < 3 || Math.abs(lane) > 4 || distance < 12 || Metro.entrance(x, z)
                                || Math.max(Math.abs(x), Math.abs(z)) <= 40
                                || Math.abs(lane) == 3 && (distance == 12 || distance == 23)) {
                            assertNull(verge);
                        } else if (verge != null) {
                            assertEquals(verge, StreetVerge.at(417, x, z));
                            assertEquals(alongX, verge.alongX());
                            if (verge.patch() == null) continue;
                            Material plant = verge.patch().plant();
                            if (Math.abs(lane) == 3) {
                                assertEquals(0, verge.wireHeight());
                                assertTrue(plant == null || plant == Material.SHORT_GRASS);
                                asphalt++;
                            } else if (distance == 24) {
                                assertNull(plant);
                            } else if (plant == Material.AZALEA_LEAVES || plant == Material.DARK_OAK_LEAVES) {
                                shrubs++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(shrubs > 0 && asphalt > 0);
    }

    @Test
    void completeSpansCrossChunkSeamsWithTwoSupportsAndOneSagOnOnlyOneSide() {
        int spans = 0;
        for (boolean alongX : new boolean[]{true, false}) {
            for (int line : new int[]{Metro.Z, -24, 72}) {
                for (int mid = -576; mid <= 576; mid += 48) {
                    int sides = 0;
                    for (int side : new int[]{-4, 4}) {
                        int wires = 0;
                        for (int offset = -10; offset <= 10; offset++) {
                            int x = alongX ? mid + offset : line + side;
                            int z = alongX ? line + side : mid + offset;
                            var verge = StreetVerge.at(-144, x, z);
                            if (verge == null || verge.wireHeight() == 0) continue;
                            assertEquals(Math.abs(offset) > 7 ? 10 : Math.abs(offset) > 3 ? 9 : 8, verge.wireHeight());
                            if (Math.abs(offset) == 10) assertEquals(14, verge.distance());
                            wires++;
                        }
                        if (wires > 0) {
                            assertEquals(21, wires);
                            sides++;
                        }
                    }
                    assertTrue(sides <= 1);
                    spans += sides;
                }
            }
        }
        assertTrue(spans > 0);
    }
}
