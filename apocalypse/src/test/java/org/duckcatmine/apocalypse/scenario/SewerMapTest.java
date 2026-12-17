package org.duckcatmine.apocalypse.scenario;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class SewerMapTest {
    @Test void undergroundColoursFollowTheBlocksRatherThanThePlannedRoute() {
        assertEquals(56, SewerMap.LEVEL);
        var colours = Set.of(SewerMap.colour(Material.AIR, Material.ORANGE_CONCRETE),
                SewerMap.colour(Material.AIR, Material.CYAN_CONCRETE),
                SewerMap.colour(Material.AIR, Material.LIME_CONCRETE),
                SewerMap.colour(Material.AIR, Material.PURPLE_CONCRETE),
                SewerMap.colour(Material.AIR, Material.PINK_CONCRETE),
                SewerMap.colour(Material.AIR, Material.WATER),
                SewerMap.colour(Material.AIR, Material.YELLOW_TERRACOTTA),
                SewerMap.colour(Material.BARREL, Material.DEEPSLATE_TILES),
                SewerMap.colour(Material.LADDER, Material.YELLOW_TERRACOTTA));
        assertEquals(9, colours.size());
        assertEquals(SewerMap.colour(Material.STONE, Material.STONE), SewerMap.colour(Material.STONE, Material.WATER));
    }

    @Test void outlinesDoNotSpreadOrOverwriteADifferentMarkerAtTheEdge() {
        var image = new BufferedImage(12, 12, BufferedImage.TYPE_INT_RGB);
        int ladder = SewerMap.colour(Material.LADDER, Material.AIR);
        int locker = SewerMap.colour(Material.CHEST, Material.AIR);
        image.setRGB(0, 0, ladder);
        image.setRGB(2, 0, locker);
        SewerMap.markExits(image);
        assertEquals(ladder, image.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(locker, image.getRGB(2, 0) & 0xFFFFFF);
        assertNotEquals(0, image.getRGB(0, 2) & 0xFFFFFF);
        assertEquals(0, image.getRGB(0, 4) & 0xFFFFFF);
    }
}
