package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class HandLightTest {
    @Test
    void eclipseAlwaysShowsNewMoonAtMidnightEvenAcrossWorldDayChanges() {
        for (long day = 0; day < 16; day++) {
            for (long tick : new long[]{0, 6_000, 18_000, 23_999}) {
                long worldTime = day * 24_000 + tick;
                long offset = HandLight.eclipseOffset(worldTime);
                long personalTime = worldTime - worldTime % 24_000 + offset;
                assertEquals(18_000, personalTime % 24_000);
                assertEquals(4, personalTime / 24_000 % 8);
            }
        }
    }

    @Test
    void rangeFollowsTheHeldLight() {
        assertEquals(12, HandLight.range(HandLight.level(Material.TORCH)));
        assertEquals(12, HandLight.range(HandLight.level(Material.LANTERN)));
        assertEquals(8, HandLight.range(HandLight.level(Material.SOUL_LANTERN)));
        assertEquals(5, HandLight.range(HandLight.level(Material.REDSTONE_TORCH)));
        assertEquals(0, HandLight.range(HandLight.level(Material.STICK)));
    }

    @Test
    void onlyTargetsInsideTheFrontConeAndWithinReachAreLit() {
        Vector direction = new Vector(0, 0, 1);
        assertTrue(HandLight.inBeam(direction, new Vector(0, 0, 12), 14));
        assertFalse(HandLight.inBeam(direction, new Vector(0, 0, 12.01), 14));
        assertFalse(HandLight.inBeam(direction, new Vector(0, 0, 8.1), 10));
        assertFalse(HandLight.inBeam(direction, new Vector(0, 0, .1), 0));
        assertFalse(HandLight.inBeam(direction, new Vector(0, 0, -1), 14));
        assertFalse(HandLight.inBeam(direction, new Vector(), 14));
        assertTrue(HandLight.inBeam(direction, new Vector(0, 0, 9).rotateAroundY(Math.toRadians(24.9)), 14));
        assertFalse(HandLight.inBeam(direction, new Vector(0, 0, 9).rotateAroundY(Math.toRadians(25.1)), 14));
    }

    @Test
    void lookingUpOrDownMattersAcrossFloors() {
        Vector below = new Vector(0, -4, 1);
        assertFalse(HandLight.inBeam(new Vector(0, 0, 1), below, 14));
        assertTrue(HandLight.inBeam(new Vector(0, -1, 0), below, 14));
        assertFalse(HandLight.inBeam(new Vector(0, 1, 0), below, 14));
    }
}
