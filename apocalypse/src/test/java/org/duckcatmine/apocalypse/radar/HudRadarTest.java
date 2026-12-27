package org.duckcatmine.apocalypse.radar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.duckcatmine.apocalypse.config.ApocalypseConfig.Progression;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.junit.jupiter.api.Test;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.perception.PersonalNoise;
import org.duckcatmine.apocalypse.perception.PersonalNoise.Kind;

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

    @Test void manualsShowOnlyActiveTotalsAndLeaveTheGpsInPlace() {
        var rules = new Progression(List.of(150), .03, .08, 1, 4, .20, 10);
        var ranks = Map.of(Skill.VITALITY, 2, Skill.STRENGTH, 3, Skill.ENDURANCE, 1, Skill.MELEE, 2, Skill.BREATH, 1);
        assertEquals(List.of(new ManualHud.Line("PV", "+8"), new ManualHud.Line("INF", "+60%"),
                new ManualHud.Line("VIT", "+3%"), new ManualHud.Line("MELEE", "+16%"),
                new ManualHud.Line("AIR", "+1")), ManualHud.lines(ranks, rules));
        var hud = new ManualHud();
        hud.update(ranks, rules);
        var panel = hud.panel();
        assertEquals(4, panel.children().size());
        int cursor = 0;
        for (char c : flatten(panel).toCharArray()) {
            if (c >= 0xE200 && c < 0xE200 + HudRadarService.ROWS)
                assertTrue(cursor >= -70 && cursor < -14);
            cursor += advance(String.valueOf(c));
        }
        assertEquals(0, cursor);
        hud.update(ranks, rules);
        assertSame(panel, hud.panel());
        hud.update(Map.of(Skill.ENDURANCE, 1), rules);
        assertNotEquals(panel, hud.panel());
        hud.update(Map.of(), rules);
        assertNull(hud.panel());
    }

    @Test void manualPanelTracksLiveTuningAndSkipsDisabledEffects() {
        var hud = new ManualHud();
        var ranks = Map.of(Skill.STRENGTH, 37);
        var rules = new Progression(List.of(150), 0, 0, 0, 0, .315, 10);
        assertEquals("+1165,5%", ManualHud.lines(ranks, rules).getFirst().value());
        hud.update(ranks, rules);
        assertNotNull(hud.panel());
        hud.update(ranks, new Progression(List.of(150), 0, 0, 0, 0, 0, 10));
        assertNull(hud.panel());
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
        var plain = HudRadarService.dial(gps, false, 0, null, Awareness.CALM, PersonalNoise.SILENT);
        var beat = HudRadarService.dial(gps, true, 60, null, Awareness.CALM, PersonalNoise.SILENT);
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
        var empty = HudRadarService.dial(new Gps(null, List.of()), false, 0, null, Awareness.CALM, PersonalNoise.SILENT);
        assertFalse(hasColor(empty, Gps.ORANGE));
        assertFalse(hasColor(empty, Gps.BLUE));
    }

    private static boolean hasColor(Component c, int color) {
        return c.children().stream().anyMatch(child -> child.color() != null && child.color().value() == color);
    }

    @Test void withoutPackShowLabelsAndUseTheSameBeatAndCamouflageTimer() {
        Gps gps = new Gps(0, List.of(new Gps.Contact("Alex", 16), new Gps.Contact("Sam", 48)));
        assertEquals("Silence  Calme  GPS  ↑ Lit  → Alex  ← Sam", flatten(HudRadarService.fallback(gps, false, 0, Awareness.CALM, PersonalNoise.SILENT)));
        assertEquals("♥  Silence  Calme  GPS  ↑ Lit  → Alex  ← Sam  60 s", flatten(HudRadarService.fallback(gps, true, 60, Awareness.CALM, PersonalNoise.SILENT)));
        assertEquals("GPS  • Lit", flatten(new Gps(RadarMath.HERE, List.of()).text(true)));
        assertEquals("GPS", flatten(new Gps(null, List.of()).text(true)));
    }

    @Test void crowdedHudGroupsBearingsButTheCommandStillNamesEveryone() {
        Gps gps = new Gps(32, List.of(new Gps.Contact("Alice", 0), new Gps.Contact("Bob", 0),
                new Gps.Contact("Charlie", 32), new Gps.Contact("Dani", 24)));
        assertEquals("GPS  ↓ Lit ↑ ↓ ↓→", flatten(gps.text(true)));
        assertEquals("GPS  ↓ Lit  ↑ Alice  ↑ Bob  ↓ Charlie  ↓→ Dani", flatten(gps.text(false)));
    }

    /** Decode the actual font advances sent to the client. A tinted sprite alone is not a map cell. */
    private static java.util.Set<Integer> redCells(Component title) {
        int cursor = -2 * HudRadarService.OFFSET;
        var cells = new java.util.HashSet<Integer>();
        for (var child : title.children()) {
            String text = flatten(child);
            if (child.color() != null && child.color().value() == Gps.Icon.INFECTE.color) {
                for (char c : text.toCharArray()) {
                    int y = c - HudRadarService.row(0);
                    if (y >= 0 && y < HudRadarService.DIAMETER) cells.add(y * HudRadarService.DIAMETER + cursor);
                    cursor += advance(String.valueOf(c));
                }
            } else cursor += advance(text);
        }
        assertEquals(0, cursor);
        return cells;
    }

    @Test void brightContactsSurviveOverlapWithTheViewerAndRimAndVanishOnTheNextScan() {
        var chart = new GpsChart(57, 2, 180);
        var pins = List.of(new Gps.Pin(Gps.Icon.INFECTE, "runner", 0, -.5),
                new Gps.Pin(Gps.Icon.INFECTE, "walker", 0, -48));
        var gps = new Gps(null, List.of(), pins, null, 180);
        chart.draw(gps, 0, 0, (x,z) -> GpsTerrain.UNKNOWN);
        var red = redCells(HudRadarService.dial(gps, false, 0, chart, Awareness.CALM, PersonalNoise.SILENT));
        int centre = 28 * 57 + 28;
        assertFalse(red.contains(centre)); // the player's pixel stays white
        assertEquals(17, red.size());
        for (int offset : new int[]{-57, -1, 1, 57}) assertTrue(red.contains(centre + offset));
        assertTrue(red.contains(3 * 57 + 28)); // contact overlaps a graduation
        var clear = new Gps(null, List.of());
        chart.draw(clear, 0, 0, (x,z) -> GpsTerrain.STREET);
        assertTrue(redCells(HudRadarService.dial(clear, false, 0, chart, Awareness.CALM, PersonalNoise.SILENT)).isEmpty());
    }

    @Test void routeNorthAndPersonalSightingsFitThePackAndTextFallback() {
        Gps.Pin target = new Gps.Pin(Gps.Icon.ESSENCE, "Station", 0, -150);
        Gps gps = new Gps(null, List.of(), List.of(target,
                new Gps.Pin(Gps.Icon.INFECTE, "runner", 4, 0),
                new Gps.Pin(Gps.Icon.INFECTE, "stalker", -18, -36)), target, 180);
        var chart = new GpsChart(57, 2, 180);
        chart.draw(gps, 0, 0, (x, z) -> 0x435566);
        var compass = HudRadarService.dial(gps, false, 60, chart, new Awareness(Awareness.State.SEARCHING, 3125, .5, true), new PersonalNoise(Kind.SHOT, 48));
        assertEquals(2 * HudRadarService.OFFSET, advance(flatten(compass)));
        assertTrue(flatten(compass).contains("\uE540"));
        var red = redCells(compass);
        assertEquals(18, red.size());
        assertTrue(red.contains(28 * 57 + 30)); // nearby runner
        assertTrue(red.contains(10 * 57 + 19)); // stalker eighteen rows above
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
            var screen = HudRadarService.dial(gps, false, 0, chart, Awareness.CALM, PersonalNoise.SILENT);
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
            String text = flatten(HudRadarService.dial(gps, false, 0, null, Awareness.CALM, PersonalNoise.SILENT));
            assertEquals(step == 0 ? 1 : 0, text.chars().filter(c -> c >= 0xE500 && c < 0xE540).count());
            assertFalse(text.contains("\uE6F0"));
        }
    }

    @Test void roadToBedKeepsTheOrangeBearingAndAddsYellowOnlyWhenHeadingDiffers() {
        var target = new Gps.Pin(Gps.Icon.LIT, "Lit", 0, -80);
        var base = new Gps(0, List.of(), List.of(target), target, 180);
        for (int east : new int[]{0, 9}) {
            var gps = base.following(new RoadGuide.Leg(List.of(), 0, east, east == 0 ? -9 : 0, 112));
            var screen = flatten(HudRadarService.dial(gps, false, 0, null, Awareness.CALM, PersonalNoise.SILENT));
            assertEquals(east == 0 ? 1 : 2, screen.chars().filter(c -> c >= 0xE500 && c < 0xE540).count());
            assertEquals("GPS  ↑ Lit  " + (east == 0 ? "↑" : "→") + " Route · Lit 112 m", flatten(gps.text(false)));
        }
    }

    @Test void gaugeFitsBetweenTheCompassAndGuidanceAndUsesTheSameTimeWithoutPack() {
        var gps = new Gps(null, List.of());
        for (var state : Awareness.State.values()) {
            var reading = new Awareness(state, state == Awareness.State.SEARCHING || state == Awareness.State.HEARD
                    ? 100_001 : 0, state == Awareness.State.CALM ? 0 : .5, true);
            Component packed = HudRadarService.dial(gps, true, 60, null, reading, PersonalNoise.SILENT);
            assertEquals(2 * HudRadarService.OFFSET, advance(flatten(packed)));
            assertTrue(flatten(packed).contains(String.valueOf(HudRadarService.row(72))));
            assertTrue(hasColor(packed, DetectionGauge.AMBER));
            String fallback = flatten(HudRadarService.fallback(gps, false, 0, reading, PersonalNoise.SILENT));
            assertTrue(fallback.contains("!"));
            assertEquals(reading.remainingMs() > 0, fallback.contains("101 s"));
        }
        assertEquals(73, HudRadarService.ROWS);
    }

    @Test void lastFractionOfASecondStaysVisibleUntilTheHuntReallyEnds() {
        Integer[][] pixels = new Integer[HudRadarService.ROWS][DetectionGauge.WIDTH];
        DetectionGauge.paint(pixels, new Awareness(Awareness.State.SEARCHING, 1, .0001, false), PersonalNoise.SILENT);
        assertEquals(DetectionGauge.YELLOW, pixels[70][DetectionGauge.LEFT]);
        assertNotEquals(DetectionGauge.YELLOW, pixels[70][DetectionGauge.LEFT + 1]);
        DetectionGauge.paint(pixels, Awareness.CALM, PersonalNoise.SILENT);
        assertNotEquals(DetectionGauge.YELLOW, pixels[70][DetectionGauge.LEFT]);
        for (int i = 0; i < DetectionGauge.TOP; i++) assertNull(pixels[i][DetectionGauge.LEFT]);
    }

    @Test void noiseAndPursuitAreIndependentEvenWithTheLongestLabelsAndThreeDigits() {
        var gps = new Gps(null, List.of());
        var hunt = new Awareness(Awareness.State.SEARCHING, 102_000, .35, true);
        String quiet = flatten(HudRadarService.fallback(gps, false, 0, hunt, PersonalNoise.SILENT));
        assertEquals("Silence  Recherche 102 s !  GPS", quiet);
        var shot = new PersonalNoise(Kind.SHOT, 48);
        assertEquals("Tir 48 m  Calme  GPS", flatten(HudRadarService.fallback(gps, false, 0, Awareness.CALM, shot)));
        Integer[][] reference = new Integer[HudRadarService.ROWS][];
        DetectionGauge.paint(reference, hunt, PersonalNoise.SILENT);
        for (Kind kind : Kind.values()) {
            var sound = kind == Kind.SILENCE ? PersonalNoise.SILENT : new PersonalNoise(kind, 160);
            var pixels = new Integer[HudRadarService.ROWS][];
            DetectionGauge.paint(pixels, hunt, sound);
            for (int y = DetectionGauge.TOP; y < HudRadarService.ROWS; y++) {
                assertTrue(kind.code.length() <= 7);
                assertEquals(DetectionGauge.WIDTH, pixels[y].length);
                for (int x = 62; x < DetectionGauge.WIDTH; x++) assertEquals(reference[y][x], pixels[y][x]);
            }
            var packed = HudRadarService.dial(gps, true, 60, null, hunt, sound);
            assertEquals(2 * HudRadarService.OFFSET, advance(flatten(packed)));
        }
        assertTrue(HudRadarService.OFFSET + (DetectionGauge.WIDTH + HudRadarService.DIAMETER) / 2 <= 160);
    }

    @Test void crowdedTextKeepsNoiseSearchAndAllDirectionsButLeavesLongNamesInTheGuide() {
        var station = new Gps.Pin(Gps.Icon.METRO, "Correspondance de la République", 0, -180);
        var gps = new Gps(0, List.of(new Gps.Contact("Charlie", 16)), List.of(station), station, 180);
        var hunt = new Awareness(Awareness.State.SEARCHING, 7650, .4, true);
        assertEquals("♥  Course 32 m  Recherche 8 s !  GPS  ↑ Lit →  ↑ 180 m  60 s",
                flatten(HudRadarService.fallback(gps, true, 60, hunt, new PersonalNoise(Kind.SPRINT, 32))));
        assertTrue(flatten(gps.text(false)).contains(station.name()));
    }

    @Test void meterLightsOneMoreBarAtEachLevelWithoutModifyingTheCountdown() {
        for (int radius : new int[]{0, 5, 8, 16, 32, 48}) {
            var sound = radius == 0 ? PersonalNoise.SILENT : new PersonalNoise(Kind.ACTION, radius);
            Integer[][] pixels = new Integer[HudRadarService.ROWS][];
            DetectionGauge.paint(pixels, Awareness.CALM, sound);
            for (int i = 0; i < 5; i++)
                assertEquals(i < sound.level(), pixels[72][29 + 3*i] != 0x344953);
        }
    }
}
