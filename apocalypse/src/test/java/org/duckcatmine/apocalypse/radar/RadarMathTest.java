package org.duckcatmine.apocalypse.radar;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RadarMathTest {
    @Test void arrowsTurnWithMinecraftYawAndHaveNoRangeLimit() {
        assertEquals(0, RadarMath.bearing(0, 100, 0));
        assertEquals(16, RadarMath.bearing(-100, 0, 0));
        assertEquals(0, RadarMath.bearing(-100, 0, 90));
        assertEquals(16, RadarMath.bearing(100, 0, 180));
        assertEquals(32, RadarMath.bearing(0, 100, -180));
        assertEquals(48, RadarMath.bearing(100, 0, 360));
        assertEquals(8, RadarMath.bearing(-25000, 25000, 0));
        assertEquals(RadarMath.bearing(3, 4, -40), RadarMath.bearing(3000, 4000, -40));
        assertEquals(RadarMath.HERE, RadarMath.bearing(0, 0, 180));
        assertEquals(RadarMath.HERE, RadarMath.bearing(.6, .7, 30));
        assertEquals(0, RadarMath.bearing(0, 1, 0));
    }

    @Test void plainArrowsAndPackGlyphsAgreeForAllSixtyFourSteps() {
        for (int step = 0; step < 64; step++) {
            double angle = step * 2 * Math.PI / 64;
            int bearing = RadarMath.bearing(-10 * Math.sin(angle), 10 * Math.cos(angle), 0);
            assertEquals(step, bearing);
            assertEquals(new String[]{"↑","↑→","→","↓→","↓","↓←","←","↑←"}[(step + 4) / 8 % 8],
                    RadarMath.symbol(bearing));
        }
        assertEquals("•", RadarMath.symbol(RadarMath.HERE));
    }

    @Test void everyArrowFitsTheDisplayAndTheBedRemainsVisibleUnderALinedUpPlayer() {
        for (int step = -1; step < 64; step++) {
            assertFalse(pixels(step, 28, 18).isEmpty());
            Set<Integer> player = pixels(step, 64, 55);
            assertFalse(player.isEmpty());
            if (step != RadarMath.HERE)
                assertTrue(java.util.Collections.disjoint(player, pixels(step, 64, 36)));
        }
        assertTrue(pixels(0, 28, 18).contains(6 * 128 + 28));
        assertTrue(pixels(16, 28, 18).contains(28 * 128 + 50));
    }

    private static Set<Integer> pixels(int step, int center, int radius) {
        Set<Integer> points = new HashSet<>();
        RadarMath.draw(step, center, radius, (x, y) -> {
            assertTrue(x >= 0 && x <= center * 2);
            assertTrue(y >= 0 && y <= center * 2);
            points.add(y * 128 + x);
        });
        return points;
    }
}
