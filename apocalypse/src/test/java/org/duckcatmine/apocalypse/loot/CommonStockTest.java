package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Random;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.junit.jupiter.api.Test;

class CommonStockTest {
    @Test void depositsAndSmallContainersBoundTheTarget() {
        assertEquals(14, CommonStock.target(27,27));
        assertEquals(27, CommonStock.target(54,48));
        assertEquals(3, CommonStock.target(27,3));
        assertEquals(0, CommonStock.target(27,0));
    }

    @Test void commonRollsRespectTheRoomAndNeverProduceAnEmptySlot() {
        var random = new Random(379);
        for (var place : PlaceType.values()) for (int i=0;i<1000;i++) {
            var supply = CommonStock.draw(place, random);
            assertNotEquals(Material.AIR, supply);
            if (place == PlaceType.BANK) assertNotEquals(Material.POTATO, supply);
            if (place == PlaceType.KITCHEN) assertNotEquals(Material.IRON_NUGGET, supply);
        }
    }
}
