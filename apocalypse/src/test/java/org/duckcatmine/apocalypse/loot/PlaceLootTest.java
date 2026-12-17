package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.junit.jupiter.api.Test;

class PlaceLootTest {
    private static ApocalypseConfig config() throws Exception {
        try (var reader = new InputStreamReader(PlaceLootTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)) {
            return ApocalypseConfig.parse(YamlConfiguration.loadConfiguration(reader));
        }
    }

    @Test void stockAlwaysReflectsTheRoomWithoutExceedingItsSizeOrInventingItems() throws Exception {
        var config = config();
        var rng = new Random(4217);
        for (var type : PlaceType.values()) {
            if (type == PlaceType.AIRDROP || type == PlaceType.CACHE) continue;
            var place = config.place(type.id());
            var local = place.specialties().entries();
            assertFalse(local.isEmpty(), type.id());
            assertTrue(place.loot().entries().containsAll(local));
            assertTrue(LootRules.search(place, -1, 0, rng).isEmpty());
            for (int i = 0; i < 250; i++) {
                int free = 1 + i % 27;
                var lot = LootRules.search(place, -1, free, rng);
                assertTrue(lot.size() >= Math.min(free, place.rollsMin()), type.id());
                assertTrue(lot.size() <= Math.min(free, place.rollsMax()), type.id());
                assertTrue(place.loot().entries().containsAll(lot), type.id());
                assertTrue(lot.stream().anyMatch(local::contains), type.id());
                if (type == PlaceType.SUBLEVEL) {
                    assertTrue(lot.stream().allMatch(item -> ApocalypseConfig.RARE_ITEMS.contains(item.item())));
                    assertEquals(lot.size(), lot.stream().map(LootTable.Entry::item).distinct().count());
                }
            }
        }
    }

    @Test void bankGarageSchoolAndArmoryDeliverTheirOwnSupplies() throws Exception {
        var config = config();
        var rng = new Random(73);
        for (int i = 0; i < 100; i++) {
            assertTrue(LootRules.search(config.place("bank"), -1, 27, rng).stream()
                    .anyMatch(e -> e.item().equals("apocalypse:cash") && e.amount() == MetroDispenser.PRICE));
            assertTrue(LootRules.search(config.place("garage"), -1, 27, rng).stream()
                    .anyMatch(e -> List.of("apocalypse:repair_kit", "apocalypse:jerrycan", "apocalypse:spring").contains(e.item())));
            assertTrue(LootRules.search(config.place("school"), -1, 27, rng).stream()
                    .anyMatch(e -> List.of("minecraft:paper", "minecraft:book", "minecraft:compass").contains(e.item())));
            assertTrue(LootRules.search(config.place("armory"), -1, 27, rng).stream()
                    .anyMatch(e -> List.of("apocalypse:pistol", "apocalypse:shotgun", "apocalypse:smg").contains(e.item())));
        }
    }

    @Test void singleRollCanStillFindWaterButNeverAddsItAsASpecialty() throws Exception {
        var rng = new Random(25);
        var config = config();
        var kitchen = config.place("kitchen");
        assertTrue(config.places().values().stream().flatMap(p -> p.specialties().entries().stream())
                .noneMatch(e -> "apocalypse:water".equals(e.item())));
        int bottles = 0;
        for (int i = 0; i < 5000; i++)
            if (LootRules.search(kitchen, -1, 27, rng).stream().anyMatch(e -> "apocalypse:water".equals(e.item()))) bottles++;
        assertTrue(bottles > 0 && bottles < 500);
        assertEquals(1, LootRules.search(kitchen, 1, 27, rng).size());
        assertTrue(LootRules.search(kitchen, 0, 27, rng).isEmpty());
    }
}
