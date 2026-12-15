package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.duckcatmine.apocalypse.scenario.city.StreetPlan.Surface;
import org.junit.jupiter.api.Test;

class RoadblockTest {
    @Test void postsFitBothRoadPlansAndLeaveTheApproachesToBothMetroLinesAlone() {
        for (boolean modern : new boolean[]{true, false}) {
            var city = CityLayout.of(4242, modern);
            Set<Integer> widths = new HashSet<>();
            int eastWest = 0, northSouth = 0;
            for (int line = -552; line <= 552; line += CityLayout.CELL) {
                for (int middle = -576; middle <= 576; middle += CityLayout.CELL) {
                    for (boolean east : new boolean[]{true, false}) {
                        int mx = east ? middle : line, mz = east ? line : middle;
                        var post = Roadblock.at(city, mx, mz, east, Sector.MEDICAL, 0);
                        assertEquals(post, Roadblock.at(city, mx, mz, east, Sector.MEDICAL, 0));
                        if (post == null) continue;
                        assertEquals(Roadblock.Style.TRIAGE, post.style());
                        widths.add(post.half());
                        if (east) eastWest++;
                        else northSouth++;
                        for (int v = -2; v <= 2; v++) for (int u = -post.half()-1; u <= post.half()+1; u++) {
                            int x = post.x() + (east ? v : u), z = post.z() + (east ? u : v);
                            assertFalse(Metro.entrance(x, z));
                            assertFalse(StreetDetails.lampSocket(city, x, z));
                            if (!modern) {
                                assertEquals(Math.abs(u), CityLayout.roadDistance(east ? z : x));
                                continue;
                            }
                            Surface surface = city.streets().at(x, z);
                            if (Math.abs(u) > post.half()) assertEquals(Surface.WALK, surface);
                            else if (Math.abs(u) == post.half()) assertEquals(Surface.CURB, surface);
                            else assertTrue(surface.drive() && surface != Surface.ZEBRA);
                        }
                    }
                }
            }
            assertEquals(modern ? Set.of(3, 4) : Set.of(4), widths);
            assertTrue(eastWest > 50 && northSouth > 50);
            assertNull(Roadblock.at(city, -96, Metro.Z, true, Sector.MEDICAL, 0)); // Halles, M1
            assertNull(Roadblock.at(city, 96, 24, true, Sector.MEDICAL, 0)); // Archives, M2
            assertNull(Roadblock.at(city, 264, 144, false, Sector.MEDICAL, 0)); // Jardin Est, M2
            assertNull(Roadblock.at(city, 0, 24, true, Sector.MEDICAL, 0));
        }
    }

    @Test void stylesAndAbsenceAreSeededByTheWholeSegment() {
        var city = CityLayout.of(4242, true);
        assertEquals(Roadblock.Style.WORKS, Roadblock.at(city, 96, -360, true, Sector.INDUSTRIAL, 0).style());
        assertEquals(Roadblock.Style.BREACH, Roadblock.at(city, 96, -360, true, Sector.INDUSTRIAL, 0x1000).style());
        assertNull(Roadblock.at(city, 96, -360, true, Sector.INDUSTRIAL, 99L << 40));
    }
}
