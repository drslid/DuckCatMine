package org.duckcatmine.apocalypse.items;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class SpeedBootsTest {
    @Test void newPairsImproveAtEachFiftyLevelsAndCapAtTwoHundred() {
        int[] speed = {6, 10, 14, 18, 22};
        for (int level = 1; level <= 200; level++) {
            SpeedBoots tier = SpeedBoots.forRank(level);
            assertEquals(speed[level / 50], tier.percent, "level " + level);
        }
        assertSame(SpeedBoots.I, SpeedBoots.forRank(0));
        assertSame(SpeedBoots.V, SpeedBoots.forRank(201));
    }

    @Test void persistentItemIdsAndColoursStayDistinctAcrossTheCampaign() {
        var colors = new HashSet<Integer>();
        String[] ids = {"speed_boots", "speed_boots_2", "speed_boots_3", "speed_boots_4", "speed_boots_5"};
        for (SpeedBoots tier : SpeedBoots.values()) {
            assertEquals(ids[tier.ordinal()], tier.id());
            assertSame(tier, SpeedBoots.byId(tier.id()));
            assertTrue(colors.add(tier.dye));
        }
        assertNull(SpeedBoots.byId(null));
        assertNull(SpeedBoots.byId("minecraft:leather_boots"));
        assertNull(SpeedBoots.byId("speed_boots_6"));
    }
}
