package org.duckcatmine.apocalypse.economy;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Set;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.junit.jupiter.api.Test;

class StreetMarketTest {
    private static ApocalypseConfig.Economy economy(int water) {
        return new ApocalypseConfig.Economy(true, 2, 6, water, 25, 5, true, 30, 5, 5, 60);
    }

    @Test void differentAddressesOfferEveryPriceIncludingOnTheSameStreet() {
        Set<Integer> water = new HashSet<>(), food = new HashSet<>();
        var counts = new EnumMap<StreetMarket, Integer>(StreetMarket.class);
        for (int x = -2048; x < 2048; x++) {
            counts.merge(StreetMarket.at(42, x, -123), 1, Integer::sum);
            var red = StreetMarket.RED.offers(42, x, -123, 0, economy(3));
            assertEquals(red, StreetMarket.RED.offers(42, x, -123, 17, economy(3)));
            food.add(red.getFirst().price());
            water.add(red.getLast().price());
        }
        assertEquals(Set.of(2, 3, 4), water);
        assertEquals(Set.of(4, 5, 6, 7, 8), food);
        assertEquals(4, counts.size());
        assertTrue(counts.get(StreetMarket.GOLD) < counts.get(StreetMarket.PURPLE));
        assertTrue(counts.get(StreetMarket.RED) > 2048);
    }

    @Test void zeroStaysFreeAndCustomPricesStayWithinThePanelLimits() {
        assertEquals("0 $", StreetMarket.range(0));
        assertEquals("2–4 $", StreetMarket.range(3));
        assertEquals("4–8 $", StreetMarket.range(6));
        for (int base : new int[]{0, 1, 2, 101, 1000}) {
            for (int x = -50; x <= 50; x++) {
                var price = StreetMarket.RED.offers(2, x, 29, 0, economy(base)).getLast().price();
                if (base == 0) assertEquals(0, price);
                else assertTrue(price >= 1 && price <= 1000);
            }
        }
    }

    @Test void rareProductsRotateButKeepTheirQuoteAndHaveOnlyOneCopy() {
        var items = new HashSet<String>();
        var gold = new HashSet<String>();
        for (int cycle = 0; cycle < 20; cycle++) {
            var purple = StreetMarket.PURPLE.offers(377, -60, 151, cycle, economy(3));
            for (var offer : purple) {
                assertEquals(1, offer.capacity());
                assertTrue(offer.price() >= 18 && offer.price() <= 40);
                items.add(offer.id());
            }
            assertEquals(purple, StreetMarket.PURPLE.offers(377, -60, 151, cycle + 20, economy(3)));
            var nexus = StreetMarket.GOLD.offers(377, -60, 151, cycle, economy(3)).getLast();
            assertEquals(1, nexus.capacity());
            assertTrue(nexus.price() >= 72 && nexus.price() <= 126);
            assertTrue(FieldGear.byId(nexus.id()).exclusive());
            gold.add(nexus.id());
        }
        assertEquals(9, items.size());
        assertEquals(Set.of("nexus_helmet", "nexus_pants"), gold);
        assertTrue(java.util.Collections.disjoint(items, gold));
    }
}
