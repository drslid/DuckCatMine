package org.duckcatmine.apocalypse.radar;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.perception.PersonalNoise;

/** The existing pack reserves five pixel rows between the outer arrows and the route distance. */
final class DetectionGauge {
    static final int TOP = 68, HEIGHT = 5;
    // Two independent readings. Only the last five rows extend beyond the dial.
    private static final int DETECTION = 64;
    static final int WIDTH = DETECTION + 57, LEFT = DETECTION + 21;
    static final int GREEN = 0x53EAA0, AMBER = 0xFF962F, YELLOW = 0xFFE370, RED = 0xFF504C;
    private static final int BACK = 0x111C24;
    private DetectionGauge() {}

    static BossBar.Color bar(Awareness detection) {
        return switch (detection.state()) {
            case SEEN -> BossBar.Color.RED;
            case CALM -> BossBar.Color.GREEN;
            case HEARD, SEARCHING -> BossBar.Color.YELLOW;
        };
    }

    private static int color(Awareness detection) {
        return switch (detection.state()) {
            case SEEN -> RED;
            case HEARD -> AMBER;
            case SEARCHING -> YELLOW;
            case CALM -> GREEN;
        };
    }

    private static int noiseColor(PersonalNoise sound) {
        return switch (sound.level()) {
            case 0 -> 0x9CC8D0;
            case 1 -> GREEN;
            case 2 -> 0x57DDE9;
            case 3 -> YELLOW;
            case 4 -> AMBER;
            default -> RED;
        };
    }

    static Component text(Awareness detection, PersonalNoise sound) {
        String label = switch (detection.state()) {
            case SEEN -> "En vue";
            case HEARD -> "Entendu " + detection.seconds() + " s";
            case SEARCHING -> "Recherche " + detection.seconds() + " s";
            case CALM -> "Calme";
        };
        String reach = sound.metres() == 0 ? "" : " " + sound.metres() + " m";
        Component status = Component.text(sound.kind().label + reach, TextColor.color(noiseColor(sound)))
                .append(Component.text("  " + label, TextColor.color(color(detection))));
        return detection.footsteps() ? status.append(Component.text(" !", TextColor.color(AMBER))) : status;
    }

    static void paint(Integer[][] pixels, Awareness detection, PersonalNoise sound) {
        String label = switch (detection.state()) {
            case SEEN -> "VU";
            case HEARD -> "BRUIT";
            case SEARCHING -> "PISTE";
            case CALM -> "OK";
        };
        int color = color(detection);
        for (int i = 0; i < HEIGHT; i++) {
            pixels[TOP + i] = new Integer[WIDTH];
            java.util.Arrays.fill(pixels[TOP + i], BACK);
            pixels[TOP + i][62] = 0x375261;
        }
        int tint = noiseColor(sound);
        word(pixels, 1, sound.kind().code, tint);
        for (int i = 0; i < 5; i++) {
            int x = 29 + i * 3;
            for (int y = HEIGHT - 1 - i; y < HEIGHT; y++)
                pixels[TOP + y][x] = pixels[TOP + y][x + 1] = i < sound.level() ? tint : 0x344953;
        }
        String metres = Integer.toString(Math.min(999, sound.metres()));
        word(pixels, 56 - metres.length() * 4, metres, 0xF5FAFC);
        // The small m needs five columns to distinguish it from n.
        for (int x = 56; x <= 60; x++) {
            pixels[TOP + 2][x] = 0xB0CAD1;
            if (x % 2 == 0) pixels[TOP + 3][x] = pixels[TOP + 4][x] = 0xB0CAD1;
        }
        word(pixels, DETECTION + 1, label, color);
        if (detection.footsteps()) word(pixels, DETECTION + 53, "!", AMBER);
        int right = DETECTION + 39;
        if (detection.seconds() > 0) {
            String time = Long.toString(Math.min(999, detection.seconds()));
            if (time.length() == 3) right -= 4;
            word(pixels, DETECTION + 48 - time.length() * 4, time, 0xF5FAFC);
            word(pixels, DETECTION + 49, "s", 0xB0CAD1);
        }
        int width = right - LEFT;
        int filled = (int) Math.ceil(width * detection.fraction());
        for (int x = LEFT; x < right; x++) {
            pixels[TOP][x] = pixels[TOP + HEIGHT - 1][x] = 0x344953;
            for (int row = 1; row < HEIGHT - 1; row++)
                pixels[TOP + row][x] = x - LEFT < filled ? color : 0x21313D;
        }
    }

    // One octal digit per row of three pixels. No second font or client update required.
    private static void word(Integer[][] pixels, int start, String word, int color) {
        for (int i = 0; i < word.length(); i++) {
            int bits = switch (word.charAt(i)) {
                case 'A' -> 025755;
                case 'C' -> 074447;
                case 'D' -> 065556;
                case 'F' -> 074644;
                case 'H' -> 055755;
                case 'J' -> 071152;
                case 'L' -> 044447;
                case 'M' -> 057555;
                case 'N' -> 065555;
                case 'X' -> 055255;
                case '.' -> 000002;
                case 'O', '0' -> 075557;
                case 'K' -> 055655;
                case 'B' -> 065656;
                case 'R' -> 065655;
                case 'U' -> 055557;
                case 'I' -> 072227;
                case 'T' -> 072222;
                case 'P' -> 065644;
                case '5' -> 074717;
                case 'S' -> 034216;
                case 's' -> 003616;
                case 'E' -> 074647;
                case 'V' -> 055552;
                case '!' -> 022202;
                case '1' -> 026227;
                case '2' -> 071747;
                case '3' -> 071717;
                case '4' -> 055711;
                case '6' -> 074757;
                case '7' -> 071222;
                case '8' -> 075757;
                case '9' -> 075717;
                default -> throw new IllegalArgumentException(word);
            };
            for (int j = 0; j < HEIGHT * 3; j++)
                if ((bits & (1 << (14 - j))) != 0) pixels[TOP + j / 3][start + i * 4 + j % 3] = color;
        }
    }
}
