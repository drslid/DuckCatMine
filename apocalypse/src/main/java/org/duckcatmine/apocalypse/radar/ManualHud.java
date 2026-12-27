package org.duckcatmine.apocalypse.radar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.config.ApocalypseConfig.Progression;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;

/** Per-viewer manual bonuses. Rebuild only when the inventory or the tuning changes. */
final class ManualHud {
    private static final int PAPER = 0xC5DADA, MINT = 0x87E5BD, GOLD = 0xEDC887;
    private static final int WIDTH = 56, GAP = 14;
    private Map<Skill, Integer> ranks = Map.of();
    private Progression rules;
    private Component panel, text;
    private BossBar strip;

    record Line(String label, String value) {}

    static List<Line> lines(Map<Skill, Integer> ranks, Progression rules) {
        List<Line> lines = new ArrayList<>();
        for (Skill skill : Skill.values()) {
            int n = ranks.getOrDefault(skill, 0);
            if (n <= 0) continue;
            Line line = switch (skill) {
                case VITALITY -> bonus("PV", n * rules.vitalityPerRank(), false);
                case STRENGTH -> bonus("INF", n * rules.strengthPerRank(), true);
                case ENDURANCE -> bonus("VIT", n * rules.endurancePerRank(), true);
                case MELEE -> bonus("MELEE", n * rules.meleePerRank(), true);
                case BREATH -> bonus("AIR", n * rules.breathPerRank(), false);
            };
            if (line != null) lines.add(line);
        }
        return lines;
    }

    private static Line bonus(String label, double value, boolean percent) {
        if (value <= 0) return null;
        long tenths = Math.round(value * (percent ? 1000 : 10));
        String amount = tenths == 0 ? "<0,1" : "+" + tenths / 10 + (tenths % 10 == 0 ? "" : "," + tenths % 10);
        return new Line(label, amount + (percent ? "%" : ""));
    }

    void update(Map<Skill, Integer> current, Progression tuning) {
        if (ranks.equals(current) && tuning.equals(rules)) return;
        ranks = current;
        rules = tuning;
        List<Line> lines = lines(ranks, rules);
        if (lines.isEmpty()) {
            panel = text = null;
            return;
        }
        panel = render(pixels(lines));
        var plain = Component.text().append(Component.text("Livres", TextColor.color(GOLD)));
        for (Line line : lines) {
            plain.append(Component.text(" " + line.label(), TextColor.color(PAPER)));
            plain.append(Component.text(line.value(), TextColor.color(MINT)));
        }
        text = plain.build();
    }

    Component panel() { return panel; }

    void fallback(Player player, boolean pack) {
        if (pack || text == null) hide(player);
        else if (strip == null) {
            strip = BossBar.bossBar(text, 0, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
            player.showBossBar(strip);
        } else if (strip.name() != text) strip.name(text);
    }

    void hide(Player player) {
        if (strip != null) player.hideBossBar(strip);
        strip = null;
    }

    // Batch the runs by colour. Each returns to the dial origin without shifting GPS markers.
    private static Component render(Integer[][] pixels) {
        Map<Integer, StringBuilder> layers = new LinkedHashMap<>();
        for (int y = 0; y < pixels.length; y++) {
            String glyph = HudRadarService.row(y) + HudRadarService.space(-1);
            for (int x = 0; x < WIDTH;) {
                int start = x;
                Integer color = pixels[y][x++];
                if (color == null) continue;
                while (x < WIDTH && color.equals(pixels[y][x])) x++;
                layers.computeIfAbsent(color, ignored -> new StringBuilder())
                        .append(HudRadarService.space(start - WIDTH - GAP))
                        .append(glyph.repeat(x - start))
                        .append(HudRadarService.space(WIDTH + GAP - x));
            }
        }
        var image = Component.text();
        layers.forEach((color, run) -> image.append(Component.text(run.toString(), TextColor.color(color))));
        return image.build();
    }

    static Integer[][] pixels(List<Line> lines) {
        Integer[][] pixels = new Integer[12 + 8 * lines.size()][WIDTH];
        for (int y = 1; y < pixels.length; y++) Arrays.fill(pixels[y], 0x12262D);
        print(pixels, 3, 3, "LIVRES", GOLD);
        int y = 12;
        for (Line line : lines) {
            print(pixels, 3, y, line.label(), PAPER);
            print(pixels, WIDTH - 2 - 4 * line.value().length(), y, line.value(), MINT);
            y += 8;
        }
        return pixels;
    }

    // Five octal digits per glyph, one three-bit row each. Uses the existing GPS pixel font.
    private static final String LETTERS = "0123456789+,<%LIVRESPFNTMA";
    private static final int[] MASKS = {
        075557, 026227, 071747, 071717, 055711, 074717, 074757, 071222, 075757, 075717,
        002720, 000024, 012421, 051245, 044447, 072227, 055552, 065654, 074647, 074217,
        065644, 074644, 065555, 072222, 057555, 025755
    };

    private static void print(Integer[][] pixels, int x, int y, String word, int color) {
        for (char c : word.toCharArray()) {
            int mask = MASKS[LETTERS.indexOf(c)];
            for (int bit = 0; bit < 15; bit++)
                if ((mask & (1 << (14 - bit))) != 0) pixels[y + bit / 3][x + bit % 3] = color;
            x += 4;
        }
    }
}
