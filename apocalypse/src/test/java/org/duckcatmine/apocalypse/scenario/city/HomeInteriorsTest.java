package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class HomeInteriorsTest {
    @Test
    void sameRoomAcrossChunksDifferentNeighboursOnEveryLanding() {
        var seen = new HashSet<HomeInteriors.Room>();
        for (long seed = -100; seed < 100; seed++) {
            for (int level = 0; level < 8; level++) {
                var left = HomeInteriors.room(seed, level, false);
                var right = HomeInteriors.room(seed, level, true);
                assertNotEquals(left.resident(), right.resident());
                assertEquals(left, HomeInteriors.room(seed, level, false));
                assertEquals(right, HomeInteriors.room(seed, level, true));
                seen.add(left);
                seen.add(right);
            }
        }
        assertEquals(HomeInteriors.Resident.values().length * HomeInteriors.State.values().length * 4, seen.size());
    }

    @Test
    void anAddressVariesByStoreyWithoutChangingWithVisitOrder() {
        var seen = new HashSet<HomeInteriors.Room>();
        for (int level = 7; level >= 0; level--) seen.add(HomeInteriors.room(-31415, level, true));
        assertTrue(seen.size() >= 5);
    }

    @Test
    void onlyFullSizeProceduralHomesGetTheFurnitureLayer() {
        assertTrue(supported(Kind.HOUSE_SMALL, 12, 15));
        assertTrue(supported(Kind.HOUSE_LARGE, 13, 16));
        assertTrue(supported(Kind.APARTMENT, 15, 15));
        assertFalse(supported(Kind.HOUSE_LARGE, 15, 14)); // authored or local NBT
        assertFalse(supported(Kind.HOUSE_SMALL, 9, 10));
        assertFalse(supported(Kind.FARMHOUSE, 9, 9));
        assertFalse(supported(Kind.SHOP, 12, 15));
    }

    private static boolean supported(Kind kind, int width, int depth) {
        return HomeInteriors.supports(new Placement(kind, -31, -15, width, depth, BlockFace.EAST, -3, 70));
    }
}
