package org.duckcatmine.apocalypse.radar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.junit.jupiter.api.Test;
import org.duckcatmine.apocalypse.perception.Awareness;

class HudRadarTest {
    /** Advances of the pack font, including vanilla's extra pixel of spacing. */
    private static int advance(String text) {
        int total = 0;
        for (char c : text.toCharArray()) {
            if (c >= 0xE300 && c <= 0xE307) total -= 1 << (c - 0xE300);
            else if (c >= 0xE310 && c <= 0xE317) total += 1 << (c - 0xE310);
            else if (c >= 0xE200 && c < 0xE200 + HudRadarService.ROWS) total += 2;
            else if (c >= 0xE420 && c <= 0xE429 || c == 0xE42D) total += 4;
            else if (c >= 0xE400 && c <= 0xE409 || c == 0xE40B) total += 4;
            else if (c >= 0xE500 && c < 0xE580) total += HudRadarService.RING_ADVANCE;
            else if (c >= 0xE600 && c < 0xE64A) total += 4;
            else fail("Unexpected glyph " + Integer.toHexString(c));
        }
        return total;
    }

    private static String flatten(Component title) {
        StringBuilder text = new StringBuilder(((TextComponent) title).content());
        for (Component child : title.children()) text.append(flatten(child));
        return text.toString();
    }

    @Test void spacesAddUpExactly() {
        for (int n : new int[] {-255, -57, -1, 1, 37, 300}) assertEquals(n, advance(HudRadarService.space(n)));
    }

    @Test void pixelsTouchAndRowsReturnSoTheTitleWidthIsConstant() {
        Integer[][] pixels = new Integer[HudRadarService.ROWS][HudRadarService.DIAMETER];
        pixels[3][4] = pixels[3][5] = HudRadarService.RED;
        pixels[10][20] = Gps.BLUE;
        String plain = flatten(HudRadarService.compose(pixels, List.of(), 0));
        assertEquals(2 * HudRadarService.OFFSET, advance(plain));
        assertEquals(3, plain.chars().filter(c -> c >= 0xE200 && c < 0xE200 + HudRadarService.ROWS).count());
    }

    @Test void dialKeepsPlayerArrowsBedNorthAndPersonalEffects() {
        Gps gps = new Gps(0, List.of(new Gps.Contact("Alex", 0), new Gps.Contact("Jo", 0), new Gps.Contact("Sam", 63)));
        var plain = HudRadarService.dial(gps, false, 0, null, Awareness.CALM);
        var beat = HudRadarService.dial(gps, true, 60, null, Awareness.CALM);
        for (var dial : List.of(plain, beat)) {
            String glyphs = flatten(dial);
            assertEquals(2 * HudRadarService.OFFSET, advance(glyphs));
            assertEquals(3, glyphs.chars().filter(c -> c >= 0xE500 && c < 0xE540).count());
            assertEquals(2, glyphs.chars().filter(c -> c == 0xE500).count()); // bed + two aligned survivors grouped
            assertTrue(glyphs.contains("\uE53F"));
            assertTrue(hasColor(dial, Gps.ORANGE));
            assertTrue(hasColor(dial, Gps.BLUE));
        }
        assertFalse(hasColor(plain, HudRadarService.RED));
        assertTrue(hasColor(beat, HudRadarService.RED));
        assertTrue(flatten(beat).contains("\uE426\uE420\uE42D"));
        var empty = HudRadarService.dial(new Gps(null, List.of()), false, 0, null, Awareness.CALM);
        assertFalse(hasColor(empty, Gps.ORANGE));
        assertFalse(hasColor(empty, Gps.BLUE));
    }

    private static boolean hasColor(Component c, int color) {
        return c.children().stream().anyMatch(child -> child.color() != null && child.color().value() == color);
    }

    @Test void withoutPackShowLabelsAndUseTheSameBeatAndCamouflageTimer() {
        Gps gps = new Gps(0, List.of(new Gps.Contact("Alex", 16), new Gps.Contact("Sam", 48)));
        assertEquals("Calme  GPS  ↑ Lit  → Alex  ← Sam", flatten(HudRadarService.fallback(gps, false, 0, Awareness.CALM)));
        assertEquals("♥  Calme  GPS  ↑ Lit  → Alex  ← Sam  60 s", flatten(HudRadarService.fallback(gps, true, 60, Awareness.CALM)));
        assertEquals("GPS  • Lit", flatten(new Gps(RadarMath.HERE, List.of()).text(true)));
        assertEquals("GPS", flatten(new Gps(null, List.of()).text(true)));
    }

    @Test void crowdedHudGroupsBearingsButTheCommandStillNamesEveryone() {
        Gps gps = new Gps(32, List.of(new Gps.Contact("Alice", 0), new Gps.Contact("Bob", 0),
                new Gps.Contact("Charlie", 32), new Gps.Contact("Dani", 24)));
        assertEquals("GPS  ↓ Lit ↑ ↓ ↓→", flatten(gps.text(true)));
        assertEquals("GPS  ↓ Lit  ↑ Alice  ↑ Bob  ↓ Charlie  ↓→ Dani", flatten(gps.text(false)));
    }

    @Test void routeNorthAndPersonalSightingsFitThePackAndTextFallback() {
        Gps.Pin target = new Gps.Pin(Gps.Icon.ESSENCE, "Station", 0, -150);
        Gps gps = new Gps(null, List.of(), List.of(target,
                new Gps.Pin(Gps.Icon.INFECTE, "runner", 4, 0),
                new Gps.Pin(Gps.Icon.INFECTE, "stalker", -18, -36)), target, 180);
        var chart = new GpsChart(57, 2, 180);
        chart.draw(gps, 0, 0, (x, z) -> 0x435566);
        var compass = HudRadarService.dial(gps, false, 60, chart, new Awareness(Awareness.State.SEARCHING, 3125, .5, true));
        assertEquals(2 * HudRadarService.OFFSET, advance(flatten(compass)));
        assertTrue(flatten(compass).contains("\uE540"));
        assertEquals(2, flatten(compass).chars().filter(c -> c == 0xE61E).count()); // survivor + nearby runner
        assertTrue(flatten(compass).contains("\uE60C")); // stalker eighteen rows above
        for (int rgb : new int[]{0x435566, Gps.GUIDE, Gps.Icon.INFECTE.color})
            assertTrue(hasColor(compass, rgb));
        assertEquals("GPS  ↑ Station 150 m  → 2 vus", flatten(gps.text(true)));
    }

    @Test void alignedBearingsAlwaysUseSeparateOuterGlyphsAndNeverPaintTheTerrain() {
        for (int step = 0; step < 64; step++) {
            float yaw = 180 - step * 360f / 64;
            var target = new Gps.Pin(Gps.Icon.METRO, "Station", 0, -180);
            var gps = new Gps(step, List.of(new Gps.Contact("Alex", step)), List.of(target), target, yaw);
            var chart = new GpsChart(57, 2, yaw);
            chart.draw(gps, 0, 0, (x, z) -> 0x425361);
            var screen = HudRadarService.dial(gps, false, 0, chart, Awareness.CALM);
            int cursor = -2 * HudRadarService.OFFSET;
            var offsets = new java.util.HashSet<Integer>();
            for (Component child : screen.children()) {
                String text = flatten(child);
                if (text.length() == 1 && text.charAt(0) >= 0xE500 && text.charAt(0) < 0xE580) {
                    assertEquals(step, text.charAt(0) % 64);
                    assertTrue(offsets.add(cursor));
                    assertTrue(cursor + HudRadarService.OFFSET + 78 <= 160);
                    double x = 34.5 * Math.sin(step * Math.PI / 32);
                    assertTrue(Math.abs(x + cursor - HudRadarService.RING_X) >= Math.abs(x) - 1e-8);
                } else if (child.color() != null) {
                    assertFalse(List.of(Gps.BLUE, Gps.ORANGE, Gps.GUIDE).contains(child.color().value())
                            && text.chars().anyMatch(c -> c >= 0xE200 && c <= 0xE238));
                }
                cursor += advance(text);
            }
            assertEquals(4, offsets.size());
            assertEquals(0, cursor);
        }
    }

    @Test void guidingToBedDoesNotDoubleItsBearingAndArrivalHasNoDirectionalArrow() {
        for (int step : new int[]{0, RadarMath.HERE}) {
            var bed = new Gps.Pin(Gps.Icon.LIT, "Lit", 0, step == 0 ? -10 : 0);
            var gps = new Gps(step, List.of(), List.of(bed), bed, 180);
            String text = flatten(HudRadarService.dial(gps, false, 0, null, Awareness.CALM));
            assertEquals(step == 0 ? 1 : 0, text.chars().filter(c -> c >= 0xE500 && c < 0xE540).count());
            assertFalse(text.contains("\uE6F0"));
        }
    }

    @Test void gaugeFitsBetweenTheCompassAndGuidanceAndUsesTheSameTimeWithoutPack() {
        var gps = new Gps(null, List.of());
        for (var state : Awareness.State.values()) {
            var reading = new Awareness(state, state == Awareness.State.SEARCHING || state == Awareness.State.HEARD
                    ? 100_001 : 0, state == Awareness.State.CALM ? 0 : .5, true);
            Component packed = HudRadarService.dial(gps, true, 60, null, reading);
            assertEquals(2 * HudRadarService.OFFSET, advance(flatten(packed)));
            assertTrue(flatten(packed).contains(String.valueOf(HudRadarService.row(72))));
            assertTrue(hasColor(packed, DetectionGauge.AMBER));
            String fallback = flatten(HudRadarService.fallback(gps, false, 0, reading));
            assertTrue(fallback.contains("!"));
            assertEquals(reading.remainingMs() > 0, fallback.contains("101 s"));
        }
        assertEquals(73, HudRadarService.ROWS);
    }

    @Test void lastFractionOfASecondStaysVisibleUntilTheHuntReallyEnds() {
        Integer[][] pixels = new Integer[HudRadarService.ROWS][HudRadarService.DIAMETER];
        DetectionGauge.paint(pixels, new Awareness(Awareness.State.SEARCHING, 1, .0001, false));
        assertEquals(DetectionGauge.YELLOW, pixels[70][DetectionGauge.LEFT]);
        assertNotEquals(DetectionGauge.YELLOW, pixels[70][DetectionGauge.LEFT + 1]);
        DetectionGauge.paint(pixels, Awareness.CALM);
        assertNotEquals(DetectionGauge.YELLOW, pixels[70][DetectionGauge.LEFT]);
        for (int i = 0; i < DetectionGauge.TOP; i++) assertNull(pixels[i][DetectionGauge.LEFT]);
    }
}
