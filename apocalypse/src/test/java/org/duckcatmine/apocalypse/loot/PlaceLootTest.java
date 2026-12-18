package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.duckcatmine.apocalypse.loot.LootRules.Reserve;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.junit.jupiter.api.Test;

class PlaceLootTest {
    private static final Map<String, Double> HOUSE_ODDS = Map.of(
            "apocalypse:pistol", .30, "apocalypse:shotgun", .20, "apocalypse:smg", .10,
            "apocalypse:blade", .10, "apocalypse:heavy_club", .10);

    @Test void residentialWeaponOddsKeepThePistolRateAndScaleDownInApartments() {
        var rng = new Random(91);
        for (boolean apartment : List.of(false, true)) {
            var counts = new java.util.HashMap<String, Integer>();
            int armed = 0;
            for (int i = 0; i < 50_000; i++) {
                String find = LootRules.houseFind(rng, apartment);
                if (find == null) continue;
                armed++;
                counts.merge(find, 1, Integer::sum);
            }
            assertEquals(HOUSE_ODDS.keySet(), counts.keySet());
            assertEquals(apartment ? .40 : .80, armed / 50_000.0, .01);
            HOUSE_ODDS.forEach((item, rate) ->
                    assertEquals(apartment ? rate / 2 : rate, counts.get(item) / 50_000.0, .01, item));
        }
    }

    @Test void residentialWeaponsUseOneSharedDrawAndKeepTheRoomSpecialty() throws Exception {
        var config = config();
        var rng = new Random(85);
        for (String id : List.of("bedroom", "house")) {
            var table = config.place(id);
            for (int i = 0; i < 2_000; i++) {
                String find = LootRules.houseFind(rng, false);
                // A refill may retry the other items. It must keep the original weapon decision.
                for (int attempt = 0; attempt < 2; attempt++) {
                    int free = 2 + i % 26;
                    var lot = LootRules.search(table, -1, free, rng, find);
                    var weapons = lot.stream().filter(e -> HOUSE_ODDS.containsKey(e.item())).toList();
                    assertEquals(find == null ? List.of() : List.of(new LootTable.Entry(find, 1, 1)), weapons);
                    assertTrue(lot.stream().anyMatch(table.specialties().entries()::contains));
                    assertTrue(lot.size() <= Math.min(free, table.rollsMax()));
                }
            }
            for (String find : HOUSE_ODDS.keySet()) {
                for (int free : List.of(0, 1)) {
                    var lot = LootRules.search(table, -1, free, rng, find);
                    assertEquals(free, lot.size());
                    assertTrue(table.specialties().entries().containsAll(lot));
                }
                assertFalse(LootRules.search(table, 3, 27, rng, find).stream()
                        .anyMatch(e -> e.item().equals(find)));
            }
        }
    }

    @Test void apartmentWeaponsRequireABedroomChestAndYieldToTheFloorBonus() {
        var rng = new Random(491);
        int weapons = 0;
        for (int i = 0; i < 10_000; i++) {
            assertNull(ApartmentLoot.roomFind(PlaceType.KITCHEN, 1, 0, true, rng));
            assertNull(ApartmentLoot.roomFind(PlaceType.BEDROOM, -1, 0, true, rng));
            assertNull(ApartmentLoot.roomFind(PlaceType.BEDROOM, 0, 0, false, rng));
            String rare = ApartmentLoot.roomFind(PlaceType.BEDROOM, 7, 1, true, rng);
            assertNotNull(rare);
            assertFalse(HOUSE_ODDS.containsKey(rare));
            String find = ApartmentLoot.roomFind(PlaceType.BEDROOM, 0, 0, true, rng);
            if (find != null && HOUSE_ODDS.containsKey(find)) weapons++;
        }
        assertEquals(.40, weapons / 10_000.0, .015);
    }

    @Test void apartmentChancesRiseWithTheFloorAndTheCellarHasTheBestOdds() throws Exception {
        double base = config().loot().bonusRollChance();
        assertEquals(.03, ApartmentLoot.chance(0, base), 1e-10);
        assertEquals(.135, ApartmentLoot.chance(7, base), 1e-10);
        assertEquals(.24, ApartmentLoot.chance(-1, base), 1e-10);
        assertEquals(1, ApartmentLoot.chance(-1, 1));
        var rng = new Random(73);
        int previous = 0;
        for (int level : new int[]{0, 1, 2, 3, 4, 5, 6, 7, -1}) {
            int finds = 0;
            for (int i = 0; i < 25000; i++)
                if (ApartmentLoot.find(PlaceType.BEDROOM, level, base, rng) != null) finds++;
            assertTrue(finds > previous);
            assertEquals(ApartmentLoot.chance(level, base), finds / 25000.0, .01);
            previous = finds;
        }
        assertNull(ApartmentLoot.find(PlaceType.STOCKPILE, -1, 0, rng));
        assertNull(ApartmentLoot.find(PlaceType.SUBLEVEL, -1, 1, rng));
    }

    @Test void apartmentFindsRespectRoomLimitsDepositsAndGoldMachineExclusives() throws Exception {
        var config = config();
        var rng = new Random(730);
        for (var type : List.of(PlaceType.KITCHEN, PlaceType.BATHROOM, PlaceType.BEDROOM, PlaceType.HOUSE,
                PlaceType.CELLAR, PlaceType.STOCKPILE, PlaceType.MOTORPOOL, PlaceType.TRIAGE, PlaceType.HARDWARE)) {
            var table = config.place(type.id());
            int hits = 0;
            for (int i = 0; i < 600; i++) {
                var find = ApartmentLoot.find(type, -1, 1, rng);
                assertTrue(ApocalypseConfig.RARE_ITEMS.contains(find), find);
                assertFalse(find.startsWith("apocalypse:nexus_"));
                int free = i % 8;
                var lot = LootRules.search(table, -1, free, rng);
                var keep = lot.stream().filter(e -> e.item().equals("apocalypse:cash") || e.item().equals("apocalypse:water")
                        || ApocalypseConfig.RARE_ITEMS.contains(e.item())).toList();
                ApartmentLoot.include(lot, table, free, find);
                assertTrue(lot.containsAll(keep));
                assertTrue(lot.size() <= Math.min(free, table.rollsMax()));
                if (free > 0) assertTrue(lot.stream().anyMatch(table.specialties().entries()::contains));
                if (lot.stream().anyMatch(e -> e.item().equals(find))) hits++;
                var snapshot = List.copyOf(lot);
                ApartmentLoot.include(lot, table, free, find);
                assertEquals(snapshot, lot);
            }
            assertTrue(hits > 250, type::id);
        }
    }

    private static boolean upgrade(String id) {
        return Skill.fromManual(id) != null || FieldGear.byId(id) != null;
    }

    @Test void upgradesAreWorthSearchingForAtSpecialistsAndRarerAtHome() throws Exception {
        var config = config();
        var rng = new Random(710);
        for (String id : List.of("bedroom", "school", "hospital", "clothing", "armory", "sublevel", "cache", "airdrop")) {
            var place = config.place(id);
            int hits = 0;
            for (int i = 0; i < 5000; i++) {
                var lot = LootRules.search(place, -1, 27, rng);
                if (lot.stream().anyMatch(e -> upgrade(e.item().substring(e.item().indexOf(':') + 1)))) hits++;
            }
            int percent = hits / 50;
            int expected = switch (id) {
                case "bedroom" -> 8;
                case "clothing" -> 39;
                case "sublevel", "cache", "airdrop" -> 51;
                default -> 32;
            };
            assertEquals(expected, percent, 7, id);
        }
    }

    @Test void clothingSearchGuaranteesLeatherAndKeepsPaidOutfitsOffTheFreeShelf() throws Exception {
        var table = config().place("clothing");
        assertEquals(5, table.rollsMin());
        assertEquals(8, table.rollsMax());
        assertTrue(table.loot().entries().stream().noneMatch(entry -> entry.item().startsWith("apocalypse:outfit_")
                || entry.item().startsWith("apocalypse:nexus_")));
        var found = new java.util.HashSet<String>();
        var rng = new Random(31);
        for (int i = 0; i < 500; i++) {
            int free = 1 + i % 27;
            var lot = LootRules.search(table, -1, free, rng);
            assertTrue(lot.size() >= Math.min(free, 5) && lot.size() <= Math.min(free, 8));
            assertTrue(lot.stream().anyMatch(entry -> entry.item().startsWith("minecraft:leather_")));
            lot.forEach(entry -> found.add(entry.item()));
        }
        assertTrue(found.containsAll(List.of("minecraft:leather_helmet", "minecraft:leather", "minecraft:shears",
                "minecraft:white_wool", "apocalypse:bandage", "apocalypse:tape", "apocalypse:cash")));
    }

    @Test void silentBootsGetOneOpportunityAfterSpeedBootsOnTopOfTheBaseRolls() throws Exception {
        var config = config();
        var rng = new Random(2481);
        var original = Map.of("clothing", .093, "patrol", .0334, "bedroom", .0106);
        var expected = Map.of("clothing", .3301, "patrol", .1892, "bedroom", .0553);
        double bonus = config.loot().bonusRollChance();
        assertTrue(ApocalypseConfig.RARE_ITEMS.contains("apocalypse:silent_boots"));
        for (var type : PlaceType.values()) {
            var place = config.place(type.id());
            var boots = place.loot().entries().stream().filter(e -> e.item().equals("apocalypse:silent_boots")).toList();
            if (!expected.containsKey(place.id())) {
                assertTrue(boots.isEmpty(), place.id());
                continue;
            }
            assertEquals(1, boots.size());
            var pair = boots.getFirst();
            assertEquals(1, pair.amount());
            assertFalse(place.specialties().entries().contains(pair));
            int baseHits = 0, hits = 0;
            for (int i = 0; i < 20_000; i++) {
                var lot = LootRules.search(place, -1, 27, rng);
                int speed = rng.nextDouble() < LootRules.bootsFromSearch(type, bonus, -1, lot.size(), place.rollsMax(), 27) ? 1 : 0;
                int silent = java.util.Collections.frequency(lot, pair);
                baseHits += silent;
                if (LootRules.silentBootsFromSearch(place, lot, -1, lot.size() + speed, 27, bonus, rng)) {
                    silent++;
                    assertTrue(lot.size() + speed < place.rollsMax());
                }
                assertTrue(silent <= 1);
                hits += silent;
            }
            assertEquals(original.get(place.id()), baseHits / 20_000.0, .006, place.id());
            assertEquals(expected.get(place.id()), hits / 20_000.0, .01, place.id());
        }
    }

    @Test void silentBootsKeepDepositsFixedStockAndCustomExclusions() throws Exception {
        var table = config().place("clothing");
        var lot = table.specialties().entries().subList(0, 2);
        var rng = new Random(110);
        assertTrue(LootRules.silentBootsFromSearch(table, lot, -1, 2, 3, 1, rng));
        assertFalse(LootRules.silentBootsFromSearch(table, lot, -1, 2, 2, 1, rng));
        assertFalse(LootRules.silentBootsFromSearch(table, lot, -1, table.rollsMax(), 27, 1, rng));
        assertFalse(LootRules.silentBootsFromSearch(table, lot, 2, 2, 27, 1, rng));
        assertFalse(LootRules.silentBootsFromSearch(table, lot, -1, 2, 27, 0, rng));
        var custom = new ApocalypseConfig.Place(table.id(), 2, 4, table.specialties(), table.specialties(),
                0, table.cellarSupplies(), 0, table.apartmentSupplies());
        assertFalse(LootRules.silentBootsFromSearch(custom, lot, -1, 2, 27, 1, rng));
    }

    @Test void creditedResonantDropsOnePairAlongsideNormalRewards() throws Exception {
        var config = config();
        var mob = config.archetype(ApocalypseConfig.RESONANT);
        double bonus = config.loot().bonusRollChance();
        var rng = new Random(110);
        int boots = 0, ammunition = 0;
        for (int i = 0; i < 20_000; i++) {
            var lot = LootRules.killLoot(mob, bonus, rng);
            assertTrue(mob.guaranteed().entries().contains(lot.getFirst()));
            long pairs = lot.stream().filter(e -> e.item().equals("apocalypse:silent_boots")).count();
            assertTrue(pairs <= 1);
            boots += pairs;
            if (lot.stream().anyMatch(e -> e.item().equals("apocalypse:ammo"))) ammunition++;
        }
        assertEquals(.38688, boots / 20_000.0, .01);
        assertEquals(.078, ammunition / 20_000.0, .006);
        assertEquals(1, LootRules.killLoot(mob, 0, rng).size());
    }

    @Test void eligibleSpecialInfectedCanDropTheNineUpgradesAndNoOtherItem() {
        var rng = new Random(71);
        var found = new java.util.HashSet<String>();
        for (String mob : List.of("runner", "crawler", "jumper", "stalker", "spitter", "howler", "smiler", "breaker",
                "bloated", "nemesis", "abomination")) {
            assertNull(LootRules.trainingDrop(mob, 0, rng));
            for (int i = 0; i < 500; i++) {
                String drop = LootRules.trainingDrop(mob, .12, rng);
                if (mob.equals("nemesis")) assertNotNull(drop);
                if (drop == null) continue;
                assertTrue(upgrade(drop));
                assertTrue(ApocalypseConfig.RARE_ITEMS.contains("apocalypse:" + drop));
                found.add(drop);
            }
        }
        assertEquals(9, found.size());
        assertNull(LootRules.trainingDrop("walker", 1, rng));
        assertNull(LootRules.trainingDrop("unknown", 1, rng));
    }

    private static ApocalypseConfig config() throws Exception {
        try (var reader = new InputStreamReader(PlaceLootTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)) {
            return ApocalypseConfig.parse(YamlConfiguration.loadConfiguration(reader));
        }
    }

    @Test void cellarsAddDistinctLocalSuppliesWithoutDisplacingNormalLootOrRareFinds() throws Exception {
        var config = config();
        var rng = new Random(94);
        var extras = Map.of("cellar", 4, "stockpile", 2, "survivor", 3, "triage", 3,
                "motorpool", 3, "hardware", 3, "house", 2, "garage", 3);
        for (var type : PlaceType.values()) {
            var table = config.place(type.id());
            assertEquals(extras.getOrDefault(type.id(), 0), table.cellarExtra());
            if (table.cellarExtra() == 0) continue;
            for (int i = 0; i < 250; i++) {
                int slots = i % 28;
                var find = ApartmentLoot.find(type, -1, .12, rng);
                var lot = LootRules.search(table, -1, slots, rng, find);
                var original = List.copyOf(lot);
                var extra = LootRules.supplies(table, lot, slots - lot.size(), Reserve.CELLAR, rng);
                assertEquals(original, lot);
                assertEquals(Math.min(table.cellarExtra(), slots - lot.size()), extra.size());
                assertEquals(extra.size(), extra.stream().map(LootTable.Entry::item).distinct().count());
                assertTrue(table.loot().entries().containsAll(extra));
                assertTrue(extra.stream().noneMatch(entry -> ApocalypseConfig.RARE_ITEMS.contains(entry.item())
                        || List.of("apocalypse:cash", "apocalypse:water").contains(entry.item())));
                if (type == PlaceType.CELLAR)
                    assertTrue(extra.stream().noneMatch(e -> lot.stream().anyMatch(x -> x.item().equals(e.item()))));
            }
        }
    }

    @Test void smallCustomSupplyPoolCannotInventOrRepeatAnItemEvenWithDuplicateEntries() throws Exception {
        var ordinary = config().place("cellar");
        var torch = new LootTable.Entry("minecraft:torch", 1, 4);
        var table = new ApocalypseConfig.Place(ordinary.id(), 1, 2, ordinary.loot(), ordinary.specialties(), 4,
                new LootTable(List.of(torch, torch)), 0, ordinary.apartmentSupplies());
        assertTrue(LootRules.supplies(table, List.of(), 27, Reserve.CELLAR, new Random(5)).isEmpty());
        assertEquals(List.of(torch), LootRules.supplies(table, List.of(torch), 25, Reserve.CELLAR, new Random(9)));
    }

    @Test void apartmentSuppliesLeaveBaseWeaponsRaritiesAndDepositsUntouched() throws Exception {
        var config = config();
        var rng = new Random(95);
        var extras = Map.of("kitchen", 2, "bathroom", 1, "bedroom", 2, "house", 2);
        for (var type : PlaceType.values()) {
            var table = config.place(type.id());
            assertEquals(extras.getOrDefault(type.id(), 0), table.apartmentExtra());
            assertEquals(Reserve.NONE, Reserve.apartment(type, null));
            assertEquals(Reserve.NONE, Reserve.apartment(type, "unknown"));
            for (var style : List.of("mansard", "garden", "loft", "modern")) {
                var reserve = Reserve.apartment(type, style);
                if (table.apartmentExtra() == 0) {
                    assertEquals(Reserve.NONE, reserve);
                    continue;
                }
                for (int i = 0; i < 112; i++) {
                    int slots = i % 28;
                    var find = ApartmentLoot.roomFind(type, i % 8, .12, type == PlaceType.BEDROOM || type == PlaceType.HOUSE, rng);
                    var lot = LootRules.search(table, -1, slots, rng, find);
                    var original = List.copyOf(lot);
                    var extra = LootRules.supplies(table, lot, slots - lot.size(), reserve, rng);
                    assertEquals(original, lot);
                    assertEquals(Math.min(table.apartmentExtra(), slots - lot.size()), extra.size());
                    assertEquals(extra.size(), extra.stream().map(LootTable.Entry::item).distinct().count());
                    assertTrue(table.loot().entries().containsAll(extra));
                    assertTrue(extra.stream().noneMatch(entry -> ApocalypseConfig.RARE_ITEMS.contains(entry.item())
                            || HOUSE_ODDS.containsKey(entry.item())
                            || List.of("apocalypse:cash", "apocalypse:water", "minecraft:glass_bottle").contains(entry.item())));
                    assertTrue(LootRules.supplies(table, lot, 27, Reserve.NONE, rng).isEmpty());
                }
            }
        }
    }

    @Test void apartmentStyleFavoursMatchingSuppliesUnlessAlreadyFound() throws Exception {
        var room = config().place("bedroom");
        var expected = Map.of("mansard", "apocalypse:cloth", "garden", "minecraft:leather_boots",
                "loft", "minecraft:leather_helmet", "modern", "minecraft:leather_chestplate",
                "rialto", "apocalypse:cloth", "arcades", "minecraft:leather_boots", "gables", "apocalypse:cloth",
                "beacon", "minecraft:leather_chestplate", "relay", "minecraft:leather_helmet");
        var find = new LootTable.Entry("apocalypse:pistol", 1, 1);
        for (var style : expected.keySet()) {
            var reserve = Reserve.apartment(PlaceType.BEDROOM, style);
            var first = LootRules.supplies(room, List.of(find), 1, reserve, new Random(15));
            assertEquals(expected.get(style), first.getFirst().item());
            var other = LootRules.supplies(room, first, 2, reserve, new Random(15));
            assertFalse(other.contains(first.getFirst()));
            assertTrue(LootRules.supplies(room, List.of(), 27, reserve, new Random(15)).isEmpty());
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

    @Test void newStoresGuaranteeTheirOwnSuppliesAndKeepRareFindsOptional() throws Exception {
        var config = config();
        var rng = new Random(28);
        var expected = Map.of(
                "hunting", List.of("apocalypse:bow", "apocalypse:arrow", "apocalypse:snare", "apocalypse:blade"),
                "library", List.of("minecraft:book", "apocalypse:note", "minecraft:map"),
                "greenhouse", List.of("minecraft:carrot", "minecraft:potato", "minecraft:sweet_berries", "minecraft:melon_slice"),
                "factory", List.of("apocalypse:scrap", "minecraft:iron_ingot", "minecraft:redstone", "apocalypse:spring"),
                "raider_camp", List.of("apocalypse:heavy_club", "apocalypse:spear", "apocalypse:spike_trap", "apocalypse:casings"),
                "bunker", List.of("apocalypse:ration", "apocalypse:bandage", "apocalypse:radio", "apocalypse:smoke_flare"));
        for (String id : expected.keySet()) {
            var table = config.place(id);
            assertEquals(expected.get(id), table.specialties().entries().stream().map(LootTable.Entry::item).toList());
            assertTrue(table.loot().entries().stream().noneMatch(e -> e.item().startsWith("apocalypse:nexus_")
                    || e.item().startsWith("apocalypse:laser_turret")));
            int armed = 0, training = 0, bullets = 0;
            for (int i = 0; i < 4000; i++) {
                var ids = LootRules.search(table, -1, 27, rng).stream().map(LootTable.Entry::item).toList();
                if (ids.contains("apocalypse:pistol") || ids.contains("apocalypse:shotgun")) armed++;
                if (ids.stream().anyMatch(item -> item.startsWith("apocalypse:manual_"))) training++;
                if (ids.contains("apocalypse:ammo")) bullets++;
            }
            assertTrue(armed < 400 && bullets < 800, id);
            if (id.equals("library")) assertTrue(training > 1300 && training < 2000, "Manuals per search: " + training);
        }
    }

    @Test void huntingArrowsFillOnlySpareSpaceOnFreshStockAndRespectLocalTables() throws Exception {
        var hunting = config().place("hunting");
        var bow = new LootTable.Entry("apocalypse:bow", 1, 1);
        var arrows = new LootTable.Entry("apocalypse:arrow", 1, 3);
        var bows = new LootTable(List.of(bow));
        var empty = new LootTable(List.of());
        var rng = new Random(402);
        for (var pool : List.of(bows, new LootTable(List.of(bow, arrows)))) {
            var local = new ApocalypseConfig.Place(hunting.id(), 1, 2, pool, bows, 0, empty, 0, empty);
            assertEquals(List.of(bow), LootRules.search(local, 1, 27, rng));
            assertEquals(List.of(bow), LootRules.search(local, -1, 1, rng));
            for (int i = 0; i < 300; i++) {
                var lot = LootRules.search(local, -1, 27, rng);
                assertTrue(pool.entries().containsAll(lot));
                assertTrue(lot.contains(bow));
                assertTrue(lot.size() <= 2);
                if (pool != bows) assertEquals(2, lot.size());
            }
        }
        int paired = 0;
        for (int i = 0; i < 1000; i++) {
            var lot = LootRules.search(hunting, -1, 27, rng);
            if (lot.stream().noneMatch(e -> e.item().equals("apocalypse:bow"))) continue;
            if (lot.stream().anyMatch(e -> e.item().equals("apocalypse:arrow") && e.amount() == 6)) paired++;
            else assertEquals(hunting.rollsMax(), lot.size());
        }
        assertTrue(paired > 100);
    }

    @Test void barGuaranteesADrinkAndRestaurantAHotDishOnEveryRefill() throws Exception {
        var config = config();
        var drinks = List.of("apocalypse:beer", "apocalypse:vodka", "apocalypse:whisky");
        var dishes = List.of("minecraft:cooked_chicken", "minecraft:cooked_cod", "minecraft:baked_potato", "minecraft:mushroom_stew");
        var snacks = List.of("minecraft:bread", "minecraft:dried_kelp", "apocalypse:ration");
        var rng = new Random(2317);
        for (String id : List.of("bar", "restaurant")) {
            var place = config.place(id);
            boolean bar = id.equals("bar");
            assertEquals(bar ? 4 : 5, place.rollsMin());
            assertEquals(bar ? 6 : 7, place.rollsMax());
            assertEquals(bar ? drinks : dishes, place.specialties().entries().stream().map(LootTable.Entry::item).toList());
            var counts = new java.util.HashMap<String, Integer>();
            int food = 0;
            for (int i = 0; i < 2000; i++) {
                var lot = LootRules.search(place, -1, i % 27 + 1, rng);
                assertTrue(lot.stream().anyMatch(e -> (bar ? drinks : dishes).contains(e.item())));
                for (var entry : lot) {
                    counts.merge(entry.item(), 1, Integer::sum);
                    if (dishes.contains(entry.item()) || snacks.contains(entry.item())) food++;
                }
            }
            assertTrue(counts.keySet().containsAll(drinks));
            assertTrue(food > 0);
            int bottles = drinks.stream().mapToInt(counts::get).sum();
            assertTrue(bar ? bottles > 2 * food : food > 2 * bottles);
            assertTrue(counts.get("apocalypse:beer") > counts.get("apocalypse:vodka") + counts.get("apocalypse:whisky"));
            assertFalse(counts.containsKey("apocalypse:water"));
        }
        assertTrue(config.place("cafe").loot().entries().stream().noneMatch(entry -> drinks.contains(entry.item())));
    }

    @Test void homeSearchesOfferRefillableBottlesAndSometimesSealedWaterAlongsideLocalGoods() throws Exception {
        var config = config();
        var rng = new Random(89);
        for (var room : List.of(PlaceType.KITCHEN, PlaceType.BATHROOM, PlaceType.HOUSE, PlaceType.FARM)) {
            var table = config.place(room.id());
            int empty = 0, sealed = 0, both = 0;
            for (int i = 0; i < 10_000; i++) {
                String find = (room == PlaceType.KITCHEN || room == PlaceType.BATHROOM) && i % 2 == 0
                        ? ApartmentLoot.find(room, 7, config.loot().bonusRollChance(), rng) : null;
                var lot = LootRules.search(table, -1, 27, rng, find);
                assertTrue(lot.size() <= table.rollsMax());
                assertTrue(lot.stream().anyMatch(table.specialties().entries()::contains));
                boolean bottle = lot.stream().anyMatch(e -> e.item().equals("minecraft:glass_bottle"));
                boolean water = lot.stream().anyMatch(e -> e.item().equals("apocalypse:water"));
                if (bottle) empty++;
                if (water) sealed++;
                if (bottle && water) both++;
            }
            assertTrue(empty >= (room == PlaceType.FARM ? 1000 : 1800) && empty < 5000, room.name());
            if (room == PlaceType.BATHROOM) assertEquals(0, sealed);
            else {
                assertTrue(sealed >= 300 && sealed < 1000, room.name());
                assertTrue(both > 0, room.name());
            }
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
