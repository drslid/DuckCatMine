package org.duckcatmine.apocalypse.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Random;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.loot.LootTable;
import org.junit.jupiter.api.Test;

class EconomyTest {
    private static ApocalypseConfig shipped() throws Exception {
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(EconomyTest.class.getResourceAsStream("/config.yml")), StandardCharsets.UTF_8)) {
            return ApocalypseConfig.parse(YamlConfiguration.loadConfiguration(reader));
        }
    }

    @Test
    void fuelRoomCountsWholeLitres() {
        assertEquals(3, Prices.room(45, 42));
        assertEquals(2, Prices.room(20, 18));
        assertEquals(0, Prices.room(45, 45));
        assertEquals(0, Prices.room(20, 20.4));
        assertEquals(3, Prices.litres(10, 3));
        assertEquals(0, Prices.litres(-4, 3));
        assertEquals(6, Prices.fuelCost(3, 2));
        assertEquals(4, Prices.affordable(9, 2, 10));
    }

    @Test
    void pumpBudgetNeverOverspendsOrOverfillsAfterPartialUse() {
        int room = Prices.room(20, 16.25);
        assertEquals(3, room);
        assertEquals(0, Prices.affordable(1, 2, room));
        assertEquals(2, Prices.affordable(5, 2, room));
        assertEquals(3, Prices.affordable(9, 2, room));
        assertEquals(3, Prices.affordable(0, 0, room));
    }

    @Test
    void mechanicsCanFindBothItemsOrMakeThemAtTheWorkshop() throws Exception {
        ApocalypseConfig config = shipped();
        for (String id : new String[] {"jerrycan", "repair_kit"}) {
            var recipe = config.play().recipes().get(id);
            assertEquals("workshop", recipe.station());
            assertEquals("apocalypse:" + id, recipe.result().item());
            for (String place : new String[] {"garage", "gas_station"})
                assertTrue(config.place(place).loot().entries().stream().anyMatch(entry -> entry.item().equals(recipe.result().item()) && entry.weight() > 0));
        }
        assertEquals(java.util.Map.of("apocalypse:scrap", 2, "apocalypse:tape", 1, "apocalypse:spring", 1),
                config.play().recipes().get("repair_kit").ingredients());
    }

    @Test
    void outageStaysInItsDistrict() {
        PowerGrid grid = new PowerGrid();
        long district = PowerGrid.district(130, -150);
        grid.cut(district, 10_000);
        assertTrue(grid.isOff(131, -149, 5_000));
        assertFalse(grid.isOff(131 + 48, -149, 5_000));
        assertFalse(grid.isOff(131, -149, 10_000));
        assertEquals(java.util.List.of(district), grid.expired(10_000));
    }

    @Test
    void endingAnEclipseOnlyRelightsPoweredDistricts() {
        PowerGrid grid = new PowerGrid();
        long district = PowerGrid.district(130, -150);
        grid.cut(district, 10_000);
        var eclipse = new FixtureService.StreetLighting(5_000, true, true);
        assertTrue(eclipse.off(grid, 131, -149, false));
        assertTrue(eclipse.off(grid, 179, -149, false));
        assertFalse(eclipse.off(grid, 179, -149, true));
        var daylight = new FixtureService.StreetLighting(6_000, false, true);
        assertTrue(daylight.off(grid, 131, -149, false));
        assertFalse(daylight.off(grid, 179, -149, false));
        grid.restore(district);
        assertFalse(daylight.off(grid, 131, -149, false));
        assertTrue(eclipse.off(grid, 131, -149, false));
    }

    /** Reference trip: four houses of two containers each, searched in the first quarter of an hour. */
    @Test
    void referenceTripPaysARationOrTheWayBack() throws Exception {
        ApocalypseConfig config = shipped();
        var house = config.place("house");
        int ration = config.economy().rationPrice();
        int wayBack = (int) Math.ceil(500 * config.play().vehicles().fuelPerBlock() * 0.5) * config.economy().fuelPrice();
        Random random = new Random(2026);
        int trips = 4000, ration_ok = 0, way_ok = 0;
        double sum = 0;
        for (int trip = 0; trip < trips; trip++) {
            int cash = 0;
            for (int container = 0; container < 8; container++) {
                int rolls = house.rollsMin() + random.nextInt(house.rollsMax() - house.rollsMin() + 1);
                for (int roll = 0; roll < rolls; roll++) {
                    LootTable.Entry entry = house.loot().pick(random.nextDouble());
                    if ("apocalypse:cash".equals(entry.item())) cash += entry.amount();
                }
            }
            sum += cash;
            if (cash >= ration) ration_ok++;
            if (cash >= wayBack) way_ok++;
        }
        String report = "gain moyen " + sum / trips + " $, ration " + ration + " $ (" + 100.0 * ration_ok / trips + " % des sorties), retour " + wayBack
                + " $ (" + 100.0 * way_ok / trips + " % des sorties)";
        assertTrue(ration_ok >= trips * 0.95, report);
        assertTrue(way_ok >= trips * 0.90, report);
        assertTrue(sum / trips >= ration + wayBack, report);
    }

    @Test
    void everyPlaceTableCarriesMoneyAndItsPricesAreSane() throws Exception {
        ApocalypseConfig config = shipped();
        for (String id : new String[] {"house", "shop", "supermarket", "pharmacy", "hospital", "police", "garage", "warehouse", "gas_station", "farm", "lab", "military", "armory", "airdrop"})
            assertTrue(config.place(id).loot().entries().stream().anyMatch(entry -> "apocalypse:cash".equals(entry.item())), id);
        assertTrue(config.economy().rationPrice() > config.economy().waterPrice());
        assertTrue(config.economy().fuelPrice() >= 1 && config.economy().rescueBounty() > config.economy().rationPrice());
    }
}
