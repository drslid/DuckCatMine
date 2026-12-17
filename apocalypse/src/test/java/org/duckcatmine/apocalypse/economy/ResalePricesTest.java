package org.duckcatmine.apocalypse.economy;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.economy.ResalePrices.Price;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResalePricesTest {
    private YamlConfiguration defaults() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
    }

    @Test void foodAndEquipmentSellIndividuallyAndOnlyCompleteLotsOfRubbleAreTaken() {
        assertEquals(new Price(1, 1), ResalePrices.vanilla("BREAD", false, 64));
        for (String material : List.of("LEATHER_BOOTS", "CHAINMAIL_BOOTS", "IRON_BOOTS", "GOLDEN_BOOTS",
                "DIAMOND_BOOTS", "NETHERITE_BOOTS", "ENCHANTED_BOOK", "WOODEN_SHOVEL")) {
            assertEquals(1, ResalePrices.vanilla(material, false, 1).lot(), material);
        }
        for (String material : List.of("IRON_BLOCK", "GOLD_BLOCK", "DIAMOND_BLOCK", "TNT")) {
            assertTrue(ResalePrices.vanilla(material, true, 64).payout(1) > 1, material);
        }
        var rubble = ResalePrices.vanilla("COBBLESTONE", true, 64);
        assertEquals(0, rubble.payout(-1));
        assertEquals(0, rubble.payout(63));
        assertEquals(64, rubble.saleAmount(127));
        assertEquals(1, rubble.payout(127));
        assertEquals(2, rubble.payout(128));
        assertNull(ResalePrices.vanilla("COMMAND_BLOCK", true, 64));
    }

    @Test void fourMetalsKeepTheirValueWhenCompacted() {
        var prices = Map.of("COPPER", 2, "IRON", 4, "GOLD", 18, "NETHERITE", 96);
        prices.forEach((metal, unit) -> {
            var ingot = ResalePrices.vanilla(metal + "_INGOT", false, 64);
            var block = ResalePrices.vanilla(metal + "_BLOCK", true, 64);
            assertEquals(new Price(1, unit), ingot, metal);
            assertEquals(ingot.payout(9), block.payout(1), metal);
            assertEquals(64 * 9 * unit, block.payout(64), metal);
            if (!metal.equals("NETHERITE")) {
                var nugget = ResalePrices.vanilla(metal + "_NUGGET", false, 64);
                assertEquals(unit, nugget.payout(9), metal);
            }
        });
        assertEquals(18, ResalePrices.vanilla("WAXED_COPPER_BLOCK", true, 64).payout(1));
        int gold = ResalePrices.vanilla("GOLD_INGOT", false, 64).payout(4);
        int scraps = ResalePrices.vanilla("NETHERITE_SCRAP", false, 64).payout(4);
        assertEquals(gold + scraps, ResalePrices.vanilla("NETHERITE_INGOT", false, 64).payout(1));
    }

    @Test void goldNuggetsFromOneBankDrawSellImmediately() {
        var gold = ResalePrices.vanilla("GOLD_NUGGET", false, 64);
        assertEquals(2, gold.payout(1));
        assertEquals(5, gold.saleAmount(5));
        assertEquals(10, gold.payout(5));
        for (String metal : List.of("COPPER", "IRON")) {
            var nuggets = ResalePrices.vanilla(metal + "_NUGGET", false, 64);
            assertEquals(0, nuggets.payout(8));
            assertEquals(18, nuggets.saleAmount(19));
        }
    }

    @Test void scenarioEquipmentKeepsItsTierAndLosesValueWithWear() throws Exception {
        var config = ApocalypseConfig.parse(defaults());
        assertNull(ResalePrices.scenario(config, "cash", 64));
        assertNull(ResalePrices.scenario(config, "radar", 1));
        assertNull(ResalePrices.scenario(config, "unknown", 0));
        assertEquals(4, ResalePrices.scenario(config, "silent_boots", 1).payout(1));
        assertEquals(4, ResalePrices.scenario(config, "speed_boots", 1).payout(1));
        assertEquals(12, ResalePrices.scenario(config, "speed_boots_5", 1).payout(1));
        var launcher = ResalePrices.scenario(config, "rocket_launcher", 1);
        assertEquals(28, launcher.payout(1));
        assertEquals(14, launcher.worn(50, 100).payout(1));
        assertEquals(1, launcher.worn(99, 100).payout(1));
        assertEquals(1, launcher.worn(110, 100).payout(1));
    }

    @Test void noProfitFromStreetOrStationOffers() throws Exception {
        var config = ApocalypseConfig.parse(defaults());
        for (var market : StreetMarket.values()) for (int cycle = 0; cycle < 10; cycle++) {
            for (int x = -12; x <= 12; x++) for (var offer : market.offers(42, x, -10, cycle, config.economy())) {
                var rate = ResalePrices.scenario(config, offer.id(), 64);
                assertTrue(rate.price() < rate.lot() * offer.price(), offer.id());
            }
        }
        for (var market : MetroMarket.values()) {
            for (String id : List.of("water", "ration", "bandage", "stimulant", "smoke_flare")) {
                var rate = ResalePrices.scenario(config, id, 64);
                if (market.price(id) > 0) assertTrue(rate.price() < rate.lot() * market.price(id), id);
            }
        }
        for (var entry : config.place("sublevel").loot().entries()) {
            String id = entry.item().substring("apocalypse:".length());
            var rate = ResalePrices.scenario(config, id, 64);
            assertTrue(rate.price() * entry.amount() < rate.lot() * MetroMarket.RARE.price(id), id);
        }
    }

    @Test void freeProductsCannotBeResoldAndOneDollarOffersNeedPairs() throws Exception {
        var raw = defaults();
        for (int base : List.of(0, 1, 2)) {
            raw.set("economy.water-price", base);
            raw.set("economy.ration-price", base);
            var config = ApocalypseConfig.parse(raw);
            for (String id : List.of("water", "ration")) {
                var rate = ResalePrices.scenario(config, id, 8);
                if (base == 0) assertNull(rate);
                else {
                    assertEquals(2, rate.saleAmount(3));
                    assertEquals(1, rate.payout(3));
                }
            }
        }
    }

    @Test void rarePriceAppliesToTheLargestRealStackEvenAcrossSeveralPurchases() throws Exception {
        var raw = defaults();
        raw.set("places.sublevel.loot", List.of(
                Map.of("item", "apocalypse:ammo", "weight", 1, "amount", 64),
                Map.of("item", "apocalypse:ammo", "weight", 1, "amount", 8),
                Map.of("item", "apocalypse:rocket_launcher", "weight", 1, "amount", 64),
                Map.of("item", "apocalypse:antidote", "weight", 1, "amount", 4)));
        var config = ApocalypseConfig.parse(raw);
        var ammo = ResalePrices.scenario(config, "ammo", 64);
        assertEquals(new Price(9, 1), ammo);
        assertTrue(ammo.payout(64 * 10) < 8 * 10);
        assertEquals(new Price(1, 7), ResalePrices.scenario(config, "rocket_launcher", 1));
        assertEquals(new Price(1, 1), ResalePrices.scenario(config, "antidote", 4));
    }
}
