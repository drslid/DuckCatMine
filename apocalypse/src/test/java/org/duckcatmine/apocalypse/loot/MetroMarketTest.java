package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.junit.jupiter.api.Test;

class MetroMarketTest {
    @Test void faresMatchSignsAndOnlyApplyToTheRightProduct() {
        assertEquals(4, MetroMarket.WATER.price(ItemRegistry.WATER));
        assertEquals(7, MetroMarket.FOOD.price(ItemRegistry.RATION));
        assertEquals(7, MetroMarket.AID.price(ItemRegistry.BANDAGE));
        assertEquals(10, MetroMarket.AID.price(ItemRegistry.SMOKE_FLARE));
        assertEquals(12, MetroMarket.AID.price(ItemRegistry.STIMULANT));
        assertEquals("4 $", MetroMarket.WATER.priceLabel());
        assertEquals("7 $", MetroMarket.FOOD.priceLabel());
        assertEquals("7–12 $", MetroMarket.AID.priceLabel());
        assertEquals("8 $ / lot", MetroMarket.RARE.priceLabel());
        assertEquals(8, MetroMarket.RARE.price(ItemRegistry.ANTIDOTE));
        assertEquals(0, MetroMarket.AID.price(ItemRegistry.ANTIDOTE));
        assertEquals(0, MetroMarket.WATER.price(ItemRegistry.RATION));
        assertEquals(0, MetroMarket.RARE.price(ItemRegistry.WATER));
    }

    @Test void eachCabinetFitsInNineSlotsAndUsesDistinctProductsAndMapColors() {
        var items = new HashSet<String>();
        var colors = new HashSet<Integer>();
        for (var market : MetroMarket.values()) {
            assertTrue(colors.add(market.rgb()));
            assertEquals(0, market.price(null));
            assertEquals(0, market.price(ItemRegistry.CASH));
            if (market == MetroMarket.RARE) continue;
            int units = 0;
            for (var product : market.products()) {
                assertTrue(items.add(product.item()));
                assertTrue(product.capacity() > 0);
                assertEquals(0, MetroMarket.RARE.price(product.item()));
                units += product.capacity();
            }
            assertTrue(units > 0 && units <= 9);
        }
    }
}
