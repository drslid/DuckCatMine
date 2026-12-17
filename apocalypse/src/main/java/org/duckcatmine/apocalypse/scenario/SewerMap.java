package org.duckcatmine.apocalypse.scenario;

import java.awt.image.BufferedImage;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;

/** Maintenance cut at foot level. Use actual blocks, even when a chunk predates the new network. */
final class SewerMap {
    static final int LEVEL = CityLayout.SUBLEVEL_Y + 1;
    private static final int ROCK = 0x09131C, WALL = 0x1C3340, LADDER = 0xFFF9B2, LOCKER = 0xFF52BE;
    private SewerMap() {}

    static int colour(Material feet, Material floor) {
        if (feet == Material.LADDER) return LADDER;
        if (feet == Material.BARREL || feet == Material.CHEST) return LOCKER;
        if (feet == Material.WATER) return 0x318EFF;
        if (feet == Material.DEEPSLATE_TILE_STAIRS) return 0xE2E9F0;
        if (feet != Material.AIR && feet != Material.CAVE_AIR && feet != Material.VOID_AIR)
            return feet == Material.DEEPSLATE_BRICKS ? WALL : ROCK;
        return switch (floor) {
            case WATER -> 0x318EFF;
            case POLISHED_DEEPSLATE -> 0x86A4AD;
            case DEEPSLATE_TILES -> 0x485F70;
            case WAXED_WEATHERED_COPPER_GRATE -> 0x489F91;
            case WAXED_CUT_COPPER -> 0xAF8164;
            case YELLOW_TERRACOTTA -> 0xFFC943;
            case ORANGE_CONCRETE -> MetroNetwork.color("M1");
            case CYAN_CONCRETE -> MetroNetwork.color("M2");
            case LIME_CONCRETE -> MetroNetwork.color("M3");
            case PURPLE_CONCRETE -> MetroNetwork.color("M4");
            case PINK_CONCRETE -> MetroNetwork.color("M5");
            default -> WALL;
        };
    }

    /** At full-city zoom a ladder is a fraction of a screen pixel. Outline it on the finished image off-thread. */
    static void markExits(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {
            int centre = image.getRGB(x, z) & 0xFFFFFF;
            if (centre != LADDER && centre != LOCKER) continue;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) != 2 || x+dx < 0 || x+dx >= w || z+dz < 0 || z+dz >= h) continue;
                int at = image.getRGB(x+dx, z+dz) & 0xFFFFFF;
                if (at != LADDER && at != LOCKER)
                    image.setRGB(x+dx, z+dz, centre == LADDER ? 0xFFE377 : 0xFF87CC);
            }
        }
    }
}
