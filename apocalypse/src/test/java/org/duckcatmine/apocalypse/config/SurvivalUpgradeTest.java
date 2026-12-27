package org.duckcatmine.apocalypse.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.duckcatmine.apocalypse.progress.ProgressService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurvivalUpgradeTest {
    @Test void parachuteRecipeIsAddedOnceWithoutResettingCustomSettings() throws ConfigException {
        var old = defaults();
        old.set("survival-content-version", 35);
        old.set("recipes.parachute", null);
        old.set("death.bag-access-radius", 3.0);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertTrue(old.isSet("recipes.parachute.result.item"));
        assertEquals(3.0, ApocalypseConfig.parse(old).death().bagAccessRadius());
        assertFalse(SurvivalUpgrade.migrate(old, defaults()));
    }
    @Test void previousHardModeGetsTenMinutesWithoutChangingAccessRadius() throws ConfigException {
        var old = defaults();
        old.set("survival-content-version", 34);
        old.set("death.bag-lifetime-seconds", 180);
        old.set("death.bag-access-radius", 3.0);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(600_000, ApocalypseConfig.parse(old).death().bagLifetimeMs());
        assertEquals(3.0, ApocalypseConfig.parse(old).death().bagAccessRadius());
        assertFalse(SurvivalUpgrade.migrate(old, defaults()));
    }

    private static Set<String> trainingItems() {
        var ids = new HashSet<String>();
        for (var skill : ProgressService.Skill.values()) ids.add("apocalypse:" + skill.manualId());
        for (var gear : FieldGear.values()) if (!gear.exclusive()) ids.add("apocalypse:" + gear.id());
        return ids;
    }

    private YamlConfiguration defaults() { return YamlConfiguration.loadConfiguration(new InputStreamReader(getClass().getResourceAsStream("/config.yml"),StandardCharsets.UTF_8)); }

    private YamlConfiguration oldClothing(int version) {
        var old = defaults();
        old.set("survival-content-version", version);
        old.set("places.clothing.rolls-min", 2);
        old.set("places.clothing.rolls-max", 4);
        old.set("places.clothing.specialties", version < 19 ? null : List.of("minecraft:leather_boots",
                "minecraft:leather_leggings", "minecraft:leather_chestplate", "apocalypse:outfit_scout", "apocalypse:outfit_rescuer"));
        var stock = new ArrayList<Map<?, ?>>();
        for (var item : old.getMapList("places.clothing.loot")) {
            switch (item.get("item").toString()) {
                case "apocalypse:cloth", "minecraft:leather_boots", "minecraft:leather_leggings",
                        "minecraft:leather_chestplate", "minecraft:string" -> stock.add(item);
                case "minecraft:leather_helmet" -> {
                    stock.add(Map.of("item", "apocalypse:outfit_scout", "weight", 1));
                    stock.add(Map.of("item", "apocalypse:outfit_rescuer", "weight", 1));
                }
                case "apocalypse:parkour_pants", "apocalypse:combat_pants" -> { if (version >= 20) stock.add(item); }
                case "apocalypse:silent_boots" -> { if (version >= 24) stock.add(item); }
            }
        }
        old.set("places.clothing.loot", stock);
        return old;
    }

    @Test void clothingUpgradeReachesTheSameFreeStockFromEachGenerationOnce() throws Exception {
        var reference = defaults();
        for (int version : List.of(18, 19, 23, 30)) {
            var old = oldClothing(version);
            if (version == 30) old.set("archetypes.resonant", null);
            old.set("search.refill-minutes", 39);
            assertTrue(SurvivalUpgrade.migrate(old, reference));
            var saved = new YamlConfiguration();
            saved.loadFromString(old.saveToString());
            assertEquals(ApocalypseConfig.parse(reference).places(), ApocalypseConfig.parse(saved).places(), "v" + version);
            assertEquals(39, saved.getInt("search.refill-minutes"));
            if (version == 30) assertFalse(saved.isSet("archetypes.resonant"));
            assertFalse(SurvivalUpgrade.migrate(saved, reference));
        }
    }

    @Test void clothingUpgradeRespectsCustomTablesSpecialtiesAndPartialRollLimits() throws Exception {
        var old = oldClothing(30);
        var stock = new ArrayList<>(old.getMapList("places.clothing.loot"));
        stock.removeLast(); // The owner removed silent boots.
        old.set("places.clothing.loot", stock);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(stock, old.getMapList("places.clothing.loot"));
        assertEquals(2, old.getInt("places.clothing.rolls-min"));
        assertEquals(4, old.getInt("places.clothing.rolls-max"));

        old = oldClothing(30);
        old.set("places.clothing.loot", null);
        old.set("places.clothing.specialties", List.of("apocalypse:outfit_rescuer"));
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals("apocalypse:outfit_rescuer", ApocalypseConfig.parse(old).place("clothing").specialties().entries().getFirst().item());

        old = oldClothing(30);
        old.set("places.clothing.rolls-min", null);
        old.set("places.clothing.rolls-max", 3);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var table = ApocalypseConfig.parse(saved).place("clothing");
        assertEquals(2, table.rollsMin());
        assertEquals(3, table.rollsMax());
        assertEquals(ApocalypseConfig.parse(defaults()).place("clothing").loot(), table.loot());
    }

    @Test void v31RemovesOnlyTheFactoryLimitOfOneResonant() throws Exception {
        for (int cap : List.of(0, 1, 4)) {
            var raw = defaults();
            raw.set("survival-content-version", 31);
            raw.set("archetypes.resonant.max-alive", cap);
            raw.set("archetypes.resonant.damage", 17);
            assertTrue(SurvivalUpgrade.migrate(raw, defaults()));
            var hunter = ApocalypseConfig.parse(raw).archetype(ApocalypseConfig.RESONANT);
            assertEquals(cap == 1 ? 0 : cap, hunter.maxAlive());
            assertEquals(17, hunter.damage());
            assertFalse(SurvivalUpgrade.migrate(raw, defaults()));
        }
    }

    @Test void v29AddsTheResonantWithoutReplacingWolfTuning() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 29);
        old.set("archetypes.resonant", null);
        old.set("archetypes.infected_black_wolf.speed", .39);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var settings = ApocalypseConfig.parse(saved);
        var hunter = settings.archetype(ApocalypseConfig.RESONANT);
        assertEquals(0, hunter.maxAlive());
        assertEquals(0, hunter.ability("spawn-weight", 1));
        assertEquals(.39, settings.archetype(ApocalypseConfig.INFECTED_BLACK_WOLF).speed());
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
    }

    @Test void leftClickInstructionsPersistWithoutChangingCustomRecipesOrRestoringOldStock() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 28);
        old.set("recipes.pistol.usage", "Clic droit pour tirer, F pour recharger avec des balles. Répare avant la fin de la barre d’usure.");
        old.set("recipes.smg.usage", "Maintiens le clic droit pour tirer en automatique. Une balle par tir.");
        old.set("recipes.shotgun.usage", "Réservé aux patrouilles.");
        old.set("recipes.rocket_launcher", null);
        old.set("places.library", null);
        var reference = defaults();
        assertTrue(SurvivalUpgrade.migrate(old, reference));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        for (String id : List.of("pistol", "shotgun", "smg", "rocket_launcher"))
            assertTrue(reference.getString("recipes." + id + ".usage").contains("Clic gauche"));
        assertEquals(reference.getString("recipes.pistol.usage"), saved.getString("recipes.pistol.usage"));
        assertEquals(reference.getString("recipes.smg.usage"), saved.getString("recipes.smg.usage"));
        assertEquals("Réservé aux patrouilles.", saved.getString("recipes.shotgun.usage"));
        assertFalse(saved.isSet("recipes.rocket_launcher"));
        assertFalse(saved.isSet("places.library"));
        assertFalse(SurvivalUpgrade.migrate(saved, reference));
    }

    private YamlConfiguration beforeNewVenues() {
        var old = defaults();
        old.set("survival-content-version", 27);
        for (String id : List.of("hunting", "library", "greenhouse", "factory", "raider_camp", "bunker"))
            old.set("places." + id, null);
        var additions = Set.of("apocalypse:fire_axe", "apocalypse:bandage", "apocalypse:blade", "apocalypse:stimulant");
        for (String id : List.of("firestation", "restaurant", "lab")) {
            String path = "places." + id + ".loot";
            old.set(path, old.getMapList(path).stream()
                    .filter(e -> !additions.contains(e.get("item")) || id.equals("lab") && e.get("item").equals("apocalypse:bandage"))
                    .toList());
        }
        return old;
    }

    @Test void newVenuesAndExtraStockPersistWithoutReapplyingTheLaserRecipes() throws Exception {
        var old = beforeNewVenues();
        old.set("recipes.laser_turret", null);
        old.set("search.refill-minutes", 39);
        var reference = defaults();
        assertTrue(SurvivalUpgrade.migrate(old, reference));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(reference.getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(ApocalypseConfig.parse(reference).places(), ApocalypseConfig.parse(saved).places());
        assertFalse(saved.isSet("recipes.laser_turret"));
        assertEquals(39, saved.getInt("search.refill-minutes"));
        assertFalse(SurvivalUpgrade.migrate(saved, reference));
    }

    @Test void customLootSurvivesVenueMigrationEvenWhenOneWeightOrTheOrderChanged() throws Exception {
        var old = beforeNewVenues();
        var replacement = List.of(Map.of("item", "minecraft:book", "weight", 19, "amount", 4));
        old.set("places.library.loot", replacement);
        old.set("places.library.specialties", List.of());
        old.set("places.library.rolls-min", 1);
        old.set("places.library.rolls-max", 2);
        var axes = new ArrayList<>(old.getMapList("places.firestation.loot"));
        axes.set(0, Map.of("item", "minecraft:iron_axe", "weight", 27));
        old.set("places.firestation.loot", axes);
        var kitchen = old.getMapList("places.restaurant.loot").reversed();
        old.set("places.restaurant.loot", kitchen);
        var lab = old.getMapList("places.lab.loot").stream().skip(1).toList();
        old.set("places.lab.loot", lab);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(replacement, saved.getMapList("places.library.loot"));
        assertTrue(ApocalypseConfig.parse(saved).place("library").specialties().isEmpty());
        assertEquals(axes, saved.getMapList("places.firestation.loot"));
        assertEquals(kitchen, saved.getMapList("places.restaurant.loot"));
        assertEquals(lab, saved.getMapList("places.lab.loot"));
    }

    @Test void upgradesOldContentOnceWithoutReplacingCustomRules() throws Exception {
        var c = defaults(); c.set("survival-content-version",null); c.set("recipes.shotgun",null); c.set("recipes.smg",null);
        c.set("places.house.rolls-min",1); c.set("places.house.rolls-max",3);
        c.set("places.shop.rolls-min",11); c.set("places.shop.rolls-max",14);
        c.set("infection.duration-seconds",77);
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));
        assertEquals(5,c.getInt("places.house.rolls-min")); assertEquals(11,c.getInt("places.shop.rolls-min"));
        assertEquals(77,c.getInt("infection.duration-seconds")); assertTrue(c.isSet("recipes.smg.result.item"));
        String first=c.saveToString(); assertFalse(SurvivalUpgrade.migrate(c,defaults())); assertEquals(first,c.saveToString());
        ApocalypseConfig.parse(c);
    }
    @Test void customWeaponRecipeIsPreserved() {
        var c=defaults(); c.set("survival-content-version",null); c.set("recipes.shotgun.usage","Mon réglage");
        SurvivalUpgrade.migrate(c,defaults()); assertEquals("Mon réglage",c.getString("recipes.shotgun.usage"));
    }

    @Test void versionTwentySixAddsBothLaserRecipesOnceWithoutReplayingResidentialWater() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 26);
        old.set("recipes.laser_turret", null);
        old.set("recipes.laser_turret_gold", null);
        old.set("infection.duration-seconds", 60);
        var kitchen = old.getMapList("places.kitchen.loot").stream()
                .filter(row -> !"minecraft:glass_bottle".equals(row.get("item"))).toList();
        old.set("places.kitchen.loot", kitchen);
        var reference = defaults();
        assertTrue(SurvivalUpgrade.migrate(old, reference));
        String migrated = old.saveToString();
        var saved = new YamlConfiguration();
        saved.loadFromString(migrated);
        assertEquals(reference.getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(60, saved.getInt("infection.duration-seconds"));
        assertEquals(kitchen, saved.getMapList("places.kitchen.loot"));
        assertEquals(ApocalypseConfig.parse(reference).play().recipes(), ApocalypseConfig.parse(saved).play().recipes());
        assertFalse(SurvivalUpgrade.migrate(saved, reference));
        assertEquals(migrated, saved.saveToString());
    }

    @Test void laserUpgradePreservesCustomRecipeAndCanAddJustTheOtherModel() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 26);
        old.set("recipes.laser_turret", null);
        old.set("recipes.laser_turret_gold.ingredients.apocalypse:spring", 5);
        old.set("recipes.laser_turret_gold.usage", "Mon atelier");
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var recipes = ApocalypseConfig.parse(old).play().recipes();
        assertEquals("workbench", recipes.get("laser_turret").station());
        assertEquals("Mon atelier", recipes.get("laser_turret_gold").usage());
        assertEquals(5, recipes.get("laser_turret_gold").ingredients().get("apocalypse:spring"));
    }
    @Test void partialProductionConfigKeepsDefaultsAndExplicitOverrides() throws Exception {
        var c=new YamlConfiguration(); c.set("config-version",2); c.set("spawning.global-cap",42);
        c.set("infection.duration-seconds", 60);
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));
        assertEquals(42,c.getInt("spawning.global-cap"));
        assertTrue(c.getMapList("places.police.loot").size() > 3);
        assertTrue(c.isSet("recipes.shotgun.result.item"));
        assertEquals(180_000, ApocalypseConfig.parse(c).infection().durationMs());
    }

    @Test void versionTwentyFourOnlyExtendsTheFormerPlayerIncubationPresetsOnce() throws Exception {
        var reference = defaults();
        for (var pair : Map.of(45, 135, 60, 180, 120, 360, 77, 77, 135, 135).entrySet()) {
            var old = defaults();
            old.set("survival-content-version", 24);
            old.set("infection.duration-seconds", pair.getKey());
            old.set("fauna.incubation-min-seconds", 45);
            old.set("fauna.incubation-max-seconds", 120);
            old.set("places.clothing.loot", old.getMapList("places.clothing.loot").stream()
                    .filter(e -> !"apocalypse:silent_boots".equals(e.get("item"))).toList());
            var expected = new YamlConfiguration();
            expected.loadFromString(old.saveToString());
            expected.set("survival-content-version", reference.getInt("survival-content-version"));
            expected.set("infection.duration-seconds", pair.getValue());
            assertTrue(SurvivalUpgrade.migrate(old, reference));
            assertEquals(expected.saveToString(), old.saveToString());
            assertEquals(pair.getValue() * 1000L, ApocalypseConfig.parse(old).infection().durationMs());
            old.set("infection.duration-seconds", 60);
            assertFalse(SurvivalUpgrade.migrate(old, reference));
            assertEquals(60, old.getInt("infection.duration-seconds"));
        }
    }
    @Test void versionTwoOnlyAddsTurretRecipeAndKeepsLootAndCustomRecipes() throws Exception {
        var c=defaults(); c.set("survival-content-version",2); c.set("recipes.auto_turret",null);
        c.set("places.house.rolls-min",2); c.set("places.house.rolls-max",4);
        c.set("recipes.pistol.usage","Ma recette conservée");
        String loot=c.getMapList("places.police.loot").toString();
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));
        assertEquals(defaults().getInt("survival-content-version"), c.getInt("survival-content-version"));
        assertEquals(2,c.getInt("places.house.rolls-min"));
        assertTrue(c.getMapList("places.police.loot").toString().startsWith(loot.substring(0,loot.length()-1)));
        assertEquals("Ma recette conservée",c.getString("recipes.pistol.usage"));
        assertEquals("apocalypse:auto_turret",c.getString("recipes.auto_turret.result.item"));
        ApocalypseConfig.parse(c);
    }
    @Test void versionThreeOnlyUpgradesStealthDefaultsAndPreservesCustomRules() throws Exception {
        var c=defaults(); c.set("survival-content-version",3); c.set("perception.investigate-seconds",20);
        c.set("noise.walk",null); c.set("noise.block-break",7); c.set("spawning.global-cap",42);
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));
        assertEquals(30,c.getDouble("perception.investigate-seconds"));
        assertEquals(8,c.getDouble("noise.walk")); assertEquals(7,c.getDouble("noise.block-break"));
        assertEquals(42,c.getInt("spawning.global-cap"));
        c.set("survival-content-version",3); c.set("perception.investigate-seconds",45);
        SurvivalUpgrade.migrate(c,defaults()); assertEquals(45,c.getDouble("perception.investigate-seconds"));
        ApocalypseConfig.parse(c);
    }
    @Test void distantSpawnsAndHorrorAreMigratedOnceWithoutChangingOtherRules() throws Exception {
        var c=defaults();c.set("survival-content-version",4);c.set("spawning.min-distance",20);
        c.set("spawning.max-distance",40);c.set("spawning.despawn-distance",72);c.set("archetypes.breaker.siege-power",14);
        c.set("archetypes.spitter",null);c.set("sectors.residential.mix.spitter",null);
        c.set("sectors.lab.mix.jumper",0);c.set("spawning.global-cap",42);
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));
        var parsed=ApocalypseConfig.parse(c);
        assertEquals(110,parsed.spawning().minDistance());assertEquals(190,parsed.spawning().maxDistance());
        assertEquals(200,parsed.spawning().despawnDistance());assertEquals(28,parsed.archetype("breaker").siegePower());
        assertEquals(42,parsed.spawning().globalCap());assertFalse(parsed.sector("lab").mix().containsKey("jumper"));
        assertNotNull(parsed.archetype("spitter"));assertFalse(SurvivalUpgrade.migrate(c,defaults()));
        assertEquals(28,c.getDouble("archetypes.breaker.siege-power"));
    }
    @Test void versionFiveAddsLauncherWithoutRetuningTheGame() throws Exception {
        var c=defaults();c.set("survival-content-version",5);c.set("archetypes.breaker.siege-power",28);
        c.set("perception.investigate-seconds",20);c.set("spawning.global-cap",150);c.set("recipes.rocket_launcher",null);
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));var parsed=ApocalypseConfig.parse(c);
        assertEquals(28,parsed.archetype("breaker").siegePower());assertEquals(30,parsed.play().perception().investigateSeconds());
        assertEquals(150,parsed.spawning().globalCap());assertEquals("apocalypse:rocket_launcher",parsed.play().recipes().get("rocket_launcher").result().item());
        assertTrue(ApocalypseConfig.RARE_ITEMS.contains("apocalypse:rocket_launcher"));assertFalse(SurvivalUpgrade.migrate(c,defaults()));
    }
    @Test void versionSevenAddsSurvivalContentOnce() throws Exception {
        var c=defaults();c.set("survival-content-version",7);c.set("spawning.density",2.5);c.set("spawning.global-cap",120);
        c.set("perception.investigate-seconds",30);c.set("noise.sprint",10);c.set("pistol.range",40);
        c.set("archetypes.nemesis",null);c.set("archetypes.smiler",null);c.set("places.airdrop",null);c.set("recipes.rocket",null);
        c.set("sectors.downtown.mix.smiler",null);c.set("recipes.smg.usage","Sans munitions, 360 tirs.");c.set("recipes.pistol.usage","Ma recette");
        c.set("places.police.loot",java.util.List.of(java.util.Map.of("item","apocalypse:pistol","weight",5)));
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));var parsed=ApocalypseConfig.parse(c);
        assertEquals(3.5,parsed.spawning().density());assertEquals(200,parsed.spawning().globalCap());
        assertEquals(30,parsed.play().perception().investigateSeconds());assertEquals(32,parsed.play().noise().sprint());
        assertEquals(80,parsed.play().pistol().range());assertNotNull(parsed.archetype("nemesis"));assertNotNull(parsed.archetype("smiler"));
        assertNotNull(parsed.place("airdrop"));assertTrue(parsed.play().recipes().containsKey("rocket"));
        assertTrue(parsed.sector("downtown").mix().containsKey("smiler"));assertEquals("Ma recette",c.getString("recipes.pistol.usage"));
        assertFalse(c.getString("recipes.smg.usage").contains("ans munitions"));
        assertTrue(c.getMapList("places.police.loot").stream().anyMatch(e->"apocalypse:ammo".equals(e.get("item"))));
        assertTrue(c.getStringList("archetypes.walker.appearances").contains("engineer"));
        String first=c.saveToString();assertFalse(SurvivalUpgrade.migrate(c,defaults()));assertEquals(first,c.saveToString());
    }
    @Test void versionTenReceivesRestockArsenalOutfitsAndFoodFreeCachesOnce() throws Exception {
        var c=defaults();c.set("survival-content-version",10);c.set("search.refill-minutes",30);
        var stripped=new java.util.ArrayList<java.util.Map<?,?>>(c.getMapList("places.house.loot"));
        stripped.removeIf(e->String.valueOf(e.get("item")).contains("arsenal_fragment")||String.valueOf(e.get("item")).contains("outfit"));
        c.set("places.house.loot",stripped);
        var cache=new java.util.ArrayList<java.util.Map<?,?>>(c.getMapList("places.cache.loot"));
        cache.add(java.util.Map.of("item","minecraft:golden_apple","weight",4,"amount",2));
        c.set("places.cache.loot",cache);
        c.set("places.police.loot",c.getMapList("places.police.loot").stream().filter(e->!String.valueOf(e.get("item")).contains("outfit")).toList());
        assertTrue(SurvivalUpgrade.migrate(c,defaults()));
        assertEquals(25,c.getInt("search.refill-minutes"));
        assertTrue(c.getMapList("places.house.loot").stream().anyMatch(e->"apocalypse:arsenal_fragment".equals(e.get("item"))));
        assertTrue(c.getMapList("places.police.loot").stream().anyMatch(e->"apocalypse:outfit_patrol".equals(e.get("item"))));
        assertTrue(c.getMapList("places.cache.loot").stream().noneMatch(e->"minecraft:golden_apple".equals(e.get("item"))));
        assertEquals(defaults().getInt("survival-content-version"), c.getInt("survival-content-version"));
        String first=c.saveToString();assertFalse(SurvivalUpgrade.migrate(c,defaults()));assertEquals(first,c.saveToString());
        var custom=defaults();custom.set("survival-content-version",10);custom.set("search.refill-minutes",90);
        assertTrue(SurvivalUpgrade.migrate(custom,defaults()));assertEquals(90,custom.getInt("search.refill-minutes"));
    }

    @Test void vehicleKitsReachExistingWorkshopsAndLootTablesExactlyOnce() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 11);
        old.set("recipes.repair_kit", null);
        old.set("recipes.jerrycan.usage", "Ma consigne");
        old.set("vehicles.jerrycan-litres", 7);
        old.set("places.garage.loot", java.util.List.of(java.util.Map.of("item", "apocalypse:scrap", "weight", 12)));
        old.set("places.gas_station.loot", java.util.List.of(java.util.Map.of("item", "apocalypse:repair_kit", "weight", 2)));
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(defaults().getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
        var config = ApocalypseConfig.parse(saved);
        var recipe = config.play().recipes().get("repair_kit");
        assertEquals("workshop", recipe.station());
        assertEquals("apocalypse:repair_kit", recipe.result().item());
        assertEquals("Ma consigne", config.play().recipes().get("jerrycan").usage());
        assertEquals(7, config.play().vehicles().jerrycanLitres());
        assertEquals(2, config.place("garage").loot().entries().size());
        assertEquals("apocalypse:scrap", config.place("garage").loot().entries().getFirst().item());
        assertEquals("apocalypse:repair_kit", config.place("garage").loot().entries().getLast().item());
        assertEquals(1, config.place("gas_station").loot().entries().size());
        assertEquals(2, config.place("gas_station").loot().entries().getFirst().weight());
    }

    @Test void vehicleMigrationDoesNotReplaceACustomKitRecipe() throws Exception {
        var config = defaults();
        config.set("survival-content-version", 11);
        config.set("recipes.repair_kit.ingredients.apocalypse:scrap", 7);
        assertTrue(SurvivalUpgrade.migrate(config, defaults()));
        assertEquals(7, ApocalypseConfig.parse(config).play().recipes().get("repair_kit").ingredients().get("apocalypse:scrap"));
    }

    @Test void tacticalRecipesMigrateOnceWithoutOverwritingCustomRecipesOrNoise() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 12);
        old.set("recipes.sonic_decoy", null);
        old.set("recipes.smoke_flare", null);
        old.set("recipes.snare", null);
        old.set("recipes.decoy.usage", "Mon leurre");
        old.set("noise.decoy", 42);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(defaults().getInt("survival-content-version"), saved.getInt("survival-content-version"));
        var play = ApocalypseConfig.parse(saved).play();
        for (String id : java.util.List.of("sonic_decoy", "smoke_flare", "snare"))
            assertEquals("apocalypse:" + id, play.recipes().get(id).result().item());
        assertEquals("Mon leurre", play.recipes().get("decoy").usage());
        assertEquals(42, play.noise().decoy());
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));

        var custom = defaults();
        custom.set("survival-content-version", 12);
        custom.set("recipes.snare.ingredients.minecraft:string", null);
        custom.set("recipes.snare.ingredients.minecraft:redstone", 5);
        assertTrue(SurvivalUpgrade.migrate(custom, defaults()));
        var ingredients = ApocalypseConfig.parse(custom).play().recipes().get("snare").ingredients();
        assertEquals(java.util.Map.of("minecraft:redstone", 5), ingredients);
    }

    @Test void buildingRecipesMigrateOnceWithoutReplacingExistingEntries() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 13);
        for (String id : java.util.List.of("generator", "fortify_kit", "power_kit", "vault_kit"))
            old.set("recipes." + id, null);
        old.set("recipes.jerrycan.usage", "Mon carburant");
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(defaults().getInt("survival-content-version"), saved.getInt("survival-content-version"));
        var recipes = ApocalypseConfig.parse(saved).play().recipes();
        var current = ApocalypseConfig.parse(defaults()).play().recipes();
        for (String id : java.util.List.of("generator", "fortify_kit", "power_kit", "vault_kit"))
            assertEquals(current.get(id), recipes.get(id));
        assertEquals("Mon carburant", recipes.get("jerrycan").usage());
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));

        var custom = defaults();
        custom.set("survival-content-version", 13);
        custom.createSection("recipes.generator.ingredients", java.util.Map.of("apocalypse:scrap", 7));
        custom.set("recipes.vault_kit.usage", "Mon coffre");
        assertTrue(SurvivalUpgrade.migrate(custom, defaults()));
        var result = ApocalypseConfig.parse(custom).play().recipes();
        assertEquals(java.util.Map.of("apocalypse:scrap", 7), result.get("generator").ingredients());
        assertEquals("Mon coffre", result.get("vault_kit").usage());
    }

    @Test void existingCitiesInheritCellarSuppliesWithoutRewritingCustomLimitsOrRestoringRemovedItems() throws Exception {
        var old = defaults();
        for (var id : List.of("cellar", "stockpile", "triage", "survivor")) {
            old.set("places." + id + ".cellar-extra", null);
            old.set("places." + id + ".cellar-supplies", null);
        }
        old.set("places.triage.rolls-max", 2);
        old.set("places.stockpile.loot", List.of(Map.of("item", "apocalypse:cloth", "amount", 5, "weight", 2)));
        var before = old.saveToString();
        assertFalse(SurvivalUpgrade.migrate(old, defaults()));
        var parsed = ApocalypseConfig.parse(old);
        assertEquals(before, old.saveToString());
        assertEquals(4, parsed.place("cellar").cellarExtra());
        assertEquals(3, parsed.place("survivor").cellarExtra());
        assertEquals(0, parsed.place("triage").cellarExtra());
        var supplies = parsed.place("stockpile").cellarSupplies().entries();
        assertEquals(1, supplies.size());
        assertEquals("apocalypse:cloth", supplies.getFirst().item());
        assertEquals(5, supplies.getFirst().amount());
        old.set("places.cellar.cellar-extra", 0);
        old.set("places.survivor.cellar-supplies", List.of("apocalypse:water", "apocalypse:ammo", "apocalypse:ration"));
        old.set("places.house.cellar-supplies", List.of("apocalypse:cash"));
        parsed = ApocalypseConfig.parse(old);
        assertEquals(0, parsed.place("cellar").cellarExtra());
        assertTrue(parsed.place("house").cellarSupplies().isEmpty());
        assertEquals(1, parsed.place("survivor").cellarSupplies().entries().size());
        old.set("places.cellar.cellar-extra", 28);
        assertThrows(ConfigException.class, () -> ApocalypseConfig.parse(old));
    }

    @Test void existingFlatsInheritOnlySuppliesAllowedByTheirTablesAndLimits() throws Exception {
        var old = defaults();
        for (String id : List.of("kitchen", "bedroom", "bathroom", "house")) {
            old.set("places." + id + ".apartment-extra", null);
            old.set("places." + id + ".apartment-supplies", null);
        }
        old.set("places.bedroom.rolls-min", 0);
        old.set("places.bathroom.rolls-max", 1);
        old.set("places.kitchen.loot", List.of(Map.of("item", "minecraft:apple", "weight", 4, "amount", 3)));
        var before = old.saveToString();
        assertFalse(SurvivalUpgrade.migrate(old, defaults()));
        var parsed = ApocalypseConfig.parse(old);
        assertEquals(before, old.saveToString());
        assertEquals(2, parsed.place("house").apartmentExtra());
        assertEquals(2, parsed.place("house").cellarExtra());
        assertEquals(0, parsed.place("bedroom").apartmentExtra());
        assertEquals(0, parsed.place("bathroom").apartmentExtra());
        assertEquals(2, parsed.place("kitchen").apartmentExtra());
        var kitchen = parsed.place("kitchen").apartmentSupplies().entries();
        assertEquals(1, kitchen.size());
        assertEquals("minecraft:apple", kitchen.getFirst().item());
        assertEquals(3, kitchen.getFirst().amount());
        old.set("places.kitchen.apartment-extra", 0);
        old.set("places.bedroom.apartment-extra", 1);
        old.set("places.house.apartment-supplies", List.of("apocalypse:cash", "apocalypse:ammo",
                "apocalypse:water", "minecraft:glass_bottle", "apocalypse:manual_endurance", "apocalypse:tape"));
        parsed = ApocalypseConfig.parse(old);
        assertEquals(0, parsed.place("kitchen").apartmentExtra());
        assertEquals(1, parsed.place("bedroom").apartmentExtra());
        var house = parsed.place("house").apartmentSupplies().entries();
        assertEquals(1, house.size());
        assertEquals("apocalypse:tape", house.getFirst().item());
        old.set("places.house.apartment-extra", 28);
        assertThrows(ConfigException.class, () -> ApocalypseConfig.parse(old));
    }

    @Test void cityLootPreservesExistingTablesAndAddsMissingRoomRules() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 15);
        old.set("places.kitchen", null);
        old.set("places.police.rolls-max", 12);
        old.set("places.cellar.rolls-min", 0);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var settings = ApocalypseConfig.parse(saved);
        assertEquals(12, settings.place("police").rollsMax());
        assertEquals(0, settings.place("cellar").rollsMin());
        assertTrue(settings.place("kitchen").loot().entries().stream().anyMatch(e -> e.item().equals("apocalypse:water")));
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
    }

    @Test void extractionSchematicsMigrateOnceAndKeepCustomRecipes() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 14);
        old.set("recipes.jetpack_turbine", null);
        old.set("recipes.jetpack", null);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(defaults().getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(ApocalypseConfig.parse(defaults()).play().recipes(), ApocalypseConfig.parse(saved).play().recipes());
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));

        var custom = defaults();
        custom.set("survival-content-version", 14);
        custom.set("recipes.jetpack_turbine.usage", "Ma turbine");
        custom.createSection("recipes.jetpack.ingredients", java.util.Map.of("apocalypse:jetpack_turbine", 3));
        assertTrue(SurvivalUpgrade.migrate(custom, defaults()));
        var recipes = ApocalypseConfig.parse(custom).play().recipes();
        assertEquals("Ma turbine", recipes.get("jetpack_turbine").usage());
        assertEquals(java.util.Map.of("apocalypse:jetpack_turbine", 3), recipes.get("jetpack").ingredients());
    }

    @Test void waterMigrationUpdatesOnlyStandardEntriesAndPreservesCustomPrices() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 16);
        old.set("economy.water-price", 8);
        old.set("thirst.minutes", 20);
        var training = trainingItems();
        for (String id : List.of("market", "bedroom", "airdrop")) {
            String path = "places." + id + ".loot";
            var entries = new ArrayList<>(old.getMapList(path));
            entries.removeIf(e -> training.contains(e.get("item")) || "apocalypse:silent_boots".equals(e.get("item"))
                    || !id.equals("airdrop") && "apocalypse:cash".equals(e.get("item")));
            entries.replaceAll(e -> !"apocalypse:water".equals(e.get("item")) ? e
                    : id.equals("market") ? Map.of("item", "apocalypse:water", "weight", 11)
                    : Map.of("item", "apocalypse:water", "weight", 14, "amount", 3));
            old.set(path, entries);
        }
        var custom = List.of(Map.of("item", "apocalypse:water", "weight", 10, "amount", 4));
        old.set("places.kitchen.loot", custom);
        old.set("places.house.loot", List.of(Map.of("item", "minecraft:apple", "weight", 1)));
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var settings = ApocalypseConfig.parse(saved);
        assertEquals(8, settings.economy().waterPrice());
        assertEquals(20, settings.play().survival().thirstMinutes());
        assertEquals(custom, saved.getMapList("places.kitchen.loot"));
        assertEquals("minecraft:apple", settings.place("house").loot().entries().getFirst().item());
        for (String id : List.of("market", "bedroom", "airdrop")) {
            String path = "places." + id + ".loot";
            assertEquals(defaults().getMapList(path), saved.getMapList(path));
        }
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
    }

    private static void beforeResidentialWater(YamlConfiguration old) {
        var rooms = List.of("kitchen", "bathroom", "house", "farm");
        for (String id : rooms) {
            String path = "places." + id + ".loot";
            var stock = new ArrayList<>(old.getMapList(path));
            if (!id.equals("house")) stock.removeIf(e -> "minecraft:glass_bottle".equals(e.get("item")));
            stock.replaceAll(e -> switch (e.get("item").toString()) {
                case "apocalypse:water" -> id.equals("farm") ? Map.of("item", e.get("item"), "weight", 1)
                        : Map.of("item", e.get("item"), "weight", 0.5);
                case "minecraft:glass_bottle" -> Map.of("item", e.get("item"), "weight", 2);
                default -> e;
            });
            old.set(path, stock);
        }
    }

    @Test void versionTwentyFiveUpdatesResidentialWaterOnceWithoutReplayingIncubation() throws Exception {
        var old = defaults();
        beforeResidentialWater(old);
        old.set("survival-content-version", 25);
        old.set("infection.duration-seconds", 60);
        var reference = defaults();
        assertTrue(SurvivalUpgrade.migrate(old, reference));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var actual = ApocalypseConfig.parse(saved);
        assertEquals(60_000, actual.infection().durationMs());
        assertEquals(ApocalypseConfig.parse(reference).places(), actual.places());
        assertFalse(SurvivalUpgrade.migrate(saved, reference));
    }

    @Test void residentialWaterKeepsLocalWeightsAmountsAndRemovedEntries() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 25);
        var house = new ArrayList<>(old.getMapList("places.house.loot"));
        house.removeIf(e -> "apocalypse:water".equals(e.get("item")));
        house.add(Map.of("item", "minecraft:glass_bottle", "weight", 2, "amount", 3));
        old.set("places.house.loot", house);
        var kitchen = new ArrayList<>(old.getMapList("places.kitchen.loot"));
        kitchen.removeIf(e -> "minecraft:glass_bottle".equals(e.get("item")));
        kitchen.set(0, Map.of("item", "apocalypse:water", "weight", 0.25));
        old.set("places.kitchen.loot", kitchen);
        var replacement = List.of(Map.of("item", "minecraft:iron_ingot", "weight", 5));
        old.set("places.farm.loot", replacement);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(house, old.getMapList("places.house.loot"));
        assertEquals(replacement, old.getMapList("places.farm.loot"));
        var migrated = old.getMapList("places.kitchen.loot");
        assertEquals(kitchen, migrated.subList(0, kitchen.size()));
        assertEquals(Map.of("item", "minecraft:glass_bottle", "weight", 8), migrated.getLast());
    }

    @Test void waterIsScarcePerContainerAndRoomCashPaysForOneBottle() throws ConfigException {
        var config = ApocalypseConfig.parse(defaults());
        for (var place : config.places().values()) {
            for (var entry : place.loot().entries()) {
                if (!"apocalypse:water".equals(entry.item())) continue;
                assertEquals(1, entry.amount(), place.id());
                double perRoll = place.loot().chance(entry);
                double perSearch = 0;
                for (int n = place.rollsMin(); n <= place.rollsMax(); n++)
                    perSearch += 1 - Math.pow(1 - perRoll, n);
                perSearch /= place.rollsMax() - place.rollsMin() + 1;
                assertTrue(perSearch > 0 && perSearch < (place.id().equals("airdrop") ? .20 : .10), place.id());
            }
        }
        for (String id : List.of("market", "bedroom")) {
            var cash = config.place(id).loot().entries().stream().filter(e -> "apocalypse:cash".equals(e.item())).toList();
            assertEquals(1, cash.size());
            assertEquals(config.economy().waterPrice(), cash.getFirst().amount());
        }
    }

    @Test void neighbourhoodTablesAreAddedOnceAndRespectLocalLoot() throws Exception {
        var config = defaults();
        config.set("survival-content-version", 17);
        var added = List.of("bar", "salon", "repair_shop", "clothing", "restaurant", "school", "town_hall", "bank", "church", "stockpile");
        for (String id : added) config.set("places." + id, null);
        config.set("places.cafe.rolls-min", 1);
        config.set("places.shop.loot", List.of(Map.of("item", "apocalypse:water", "weight", 6)));
        assertTrue(SurvivalUpgrade.migrate(config, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(config.saveToString());
        assertEquals(defaults().getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(1, saved.getInt("places.cafe.rolls-min"));
        assertEquals(6, saved.getMapList("places.shop.loot").getFirst().get("weight"));
        for (String id : added) {
            var loot = saved.getMapList("places." + id + ".loot");
            assertFalse(loot.isEmpty(), id);
            assertTrue(loot.stream().noneMatch(entry -> "apocalypse:water".equals(entry.get("item"))), id);
        }
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
        ApocalypseConfig.parse(saved);
    }

    @Test void existingCityGetsTwentyFiveMinutesAndKeepsLocalTables() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 18);
        old.set("search.refill-minutes", 60);
        old.set("places.sublevel", null);
        old.set("places.bank.specialties", null);
        old.set("places.cafe.specialties", List.of());
        old.set("places.garage.specialties", null);
        var custom = List.of(Map.of("item", "minecraft:coal", "weight", 5, "amount", 4));
        old.set("places.garage.loot", custom);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var settings = ApocalypseConfig.parse(saved);
        assertEquals(25 * 60_000L, settings.search().refillMs());
        assertFalse(settings.place("sublevel").loot().isEmpty());
        assertEquals(List.of("apocalypse:cash"), saved.getStringList("places.bank.specialties"));
        assertTrue(settings.place("cafe").specialties().isEmpty());
        assertTrue(settings.place("garage").specialties().isEmpty());
        assertEquals(custom, saved.getMapList("places.garage.loot"));
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
    }

    @Test void versionNineteenReceivesTheSameTrainingLootAsANewCityOnce() throws Exception {
        var old = defaults();
        beforeResidentialWater(old);
        old.set("survival-content-version", 19);
        old.set("search.refill-minutes", 60); // Explicit local tuning after the v19 migration.
        var items = trainingItems();
        var places = old.getConfigurationSection("places").getKeys(false);
        for (String id : places) {
            String path = "places." + id + ".loot";
            old.set(path, old.getMapList(path).stream().filter(e -> !items.contains(e.get("item"))
                    && !"apocalypse:silent_boots".equals(e.get("item"))).toList());
        }
        var defaults = defaults();
        assertTrue(SurvivalUpgrade.migrate(old, defaults));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(defaults.getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(60, saved.getInt("search.refill-minutes"));
        for (String id : places) {
            String path = "places." + id + ".loot";
            assertEquals(defaults.getMapList(path), saved.getMapList(path), id);
        }
        var config = ApocalypseConfig.parse(saved);
        for (String id : List.of("sublevel", "cache", "airdrop")) {
            var upgrades = config.place(id).loot().entries().stream().filter(e -> items.contains(e.item())).toList();
            assertEquals(items.size(), upgrades.size(), id);
            assertEquals(items, upgrades.stream().map(e -> e.item()).collect(java.util.stream.Collectors.toSet()), id);
            assertTrue(upgrades.stream().allMatch(e -> e.amount() == 1 && ApocalypseConfig.RARE_ITEMS.contains(e.item())), id);
        }
        String first = saved.saveToString();
        assertFalse(SurvivalUpgrade.migrate(saved, defaults));
        assertEquals(first, saved.saveToString());
    }

    @Test void versionTwentyHalvesBothWolfAttacksWithoutChangingOtherRules() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 20);
        old.set("archetypes.infected_wolf.damage", 4);
        old.set("archetypes.infected_black_wolf.damage", 4.0);
        old.set("archetypes.infected_livestock.damage", 4.0);
        // An operator removed the manuals after the v20 migration.
        old.set("places.cache.loot", old.getMapList("places.cache.loot").stream()
                .filter(row -> !row.get("item").toString().startsWith("apocalypse:manual_")).toList());
        var expected = new YamlConfiguration();
        expected.loadFromString(old.saveToString());
        expected.set("survival-content-version", defaults().getInt("survival-content-version"));
        expected.set("archetypes.infected_wolf.damage", 2.0);
        expected.set("archetypes.infected_black_wolf.damage", 2.0);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(expected.saveToString(), old.saveToString());
        var parsed = ApocalypseConfig.parse(old);
        assertEquals(2, parsed.archetype(ApocalypseConfig.INFECTED_WOLF).damage());
        assertEquals(2, parsed.archetype(ApocalypseConfig.INFECTED_BLACK_WOLF).damage());
        old.set("archetypes.infected_wolf.damage", 4.0);
        assertFalse(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(4, old.getDouble("archetypes.infected_wolf.damage"));
    }

    @Test void customWolfDamageSurvivesWhileMissingBlackWolfInheritsTheNewDefault() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 20);
        old.set("archetypes.infected_wolf.damage", 1.25);
        old.set("archetypes.infected_black_wolf", null);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var parsed = ApocalypseConfig.parse(old);
        assertEquals(1.25, parsed.archetype(ApocalypseConfig.INFECTED_WOLF).damage());
        assertEquals(2, parsed.archetype(ApocalypseConfig.INFECTED_BLACK_WOLF).damage());
        assertFalse(old.isSet("archetypes.infected_black_wolf.damage"));
    }

    @Test void constructionMigratesWithoutReplayingWolfTuningOrReplacingCustomRecipesAndLoot() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 21);
        old.set("archetypes.infected_wolf.damage", 4.0);
        old.set("recipes.construction_outil_marteau.usage", "Version locale");
        old.set("recipes.construction_outil_metre", null);
        var custom = List.of(Map.of("item", "minecraft:coal", "weight", 19));
        old.set("places.repair_shop.loot", custom);
        old.set("places.repair_shop.specialties", List.of());
        var hardware = new ArrayList<>(old.getMapList("places.hardware.loot"));
        hardware.removeIf(e -> Set.of("apocalypse:tape_measure", "apocalypse:tool_belt", "apocalypse:build_hammer",
                "minecraft:scaffolding", "minecraft:iron_shovel").contains(e.get("item")));
        hardware.add(Map.of("item", "apocalypse:build_hammer", "weight", 42));
        old.set("places.hardware.loot", hardware);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var settings = ApocalypseConfig.parse(saved);
        assertEquals(4, settings.archetype(ApocalypseConfig.INFECTED_WOLF).damage());
        assertEquals("Version locale", settings.play().recipes().get("construction_outil_marteau").usage());
        assertEquals("apocalypse:tape_measure", settings.play().recipes().get("construction_outil_metre").result().item());
        var result = saved.getMapList("places.hardware.loot");
        assertEquals(hardware, result.subList(0, hardware.size()));
        assertEquals(1, result.stream().filter(e -> e.get("item").equals("apocalypse:build_hammer")).count());
        assertEquals(hardware.size() + 4, result.size());
        assertEquals(custom, saved.getMapList("places.repair_shop.loot"));
        assertFalse(SurvivalUpgrade.migrate(saved, defaults()));
    }

    private YamlConfiguration beforeRefreshments() {
        var old = defaults();
        old.set("survival-content-version", 22);
        old.set("places.bar.specialties", List.of("apocalypse:alcohol", "minecraft:glass_bottle"));
        for (String id : List.of("bar", "restaurant")) {
            String path = "places." + id;
            old.set(path + ".rolls-min", 2);
            old.set(path + ".rolls-max", 4);
            old.set(path + ".loot", old.getMapList(path + ".loot").stream()
                    .filter(e -> !Set.of("apocalypse:beer", "apocalypse:vodka", "apocalypse:whisky").contains(e.get("item")))
                    .filter(e -> !id.equals("bar") || !Set.of("minecraft:bread", "minecraft:baked_potato").contains(e.get("item")))
                    .toList());
        }
        return old;
    }

    @Test void existingBarsAndRestaurantsReceiveCurrentSuppliesExactlyOnce() throws Exception {
        var old = beforeRefreshments();
        var reference = defaults();
        old.set("search.refill-minutes", 31);
        old.set("recipes.construction_outil_metre", null);
        old.set("places.cafe.rolls-min", 1);
        assertTrue(SurvivalUpgrade.migrate(old, reference));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        var settings = ApocalypseConfig.parse(saved);
        var current = ApocalypseConfig.parse(reference);
        assertEquals(reference.getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(current.place("bar"), settings.place("bar"));
        assertEquals(current.place("restaurant"), settings.place("restaurant"));
        assertEquals(1, settings.place("cafe").rollsMin());
        assertEquals(31 * 60_000L, settings.search().refillMs());
        assertFalse(saved.isSet("recipes.construction_outil_metre"));
        assertFalse(SurvivalUpgrade.migrate(saved, reference));
    }

    @Test void refreshmentsPreserveCustomWeightsSpecialtiesAndReplacementTables() throws Exception {
        var old = beforeRefreshments();
        var bar = new ArrayList<>(old.getMapList("places.bar.loot"));
        bar.set(0, Map.of("item", "apocalypse:alcohol", "weight", 19, "amount", 2));
        bar.add(Map.of("item", "apocalypse:beer", "weight", 3));
        old.set("places.bar.loot", bar);
        old.set("places.bar.specialties", List.of());
        old.set("places.bar.rolls-min", null);
        old.set("places.bar.rolls-max", 3);
        var replacement = List.of(Map.of("item", "minecraft:bread", "weight", 1));
        old.set("places.restaurant.loot", replacement);
        old.set("places.restaurant.specialties", List.of("minecraft:bread"));
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        var stock = old.getMapList("places.bar.loot");
        assertEquals(bar, stock.subList(0, bar.size()));
        assertEquals(1, stock.stream().filter(e -> "apocalypse:beer".equals(e.get("item"))).count());
        assertEquals(bar.size() + 4, stock.size());
        var settings = ApocalypseConfig.parse(old);
        assertTrue(settings.place("bar").specialties().isEmpty());
        assertEquals(2, settings.place("bar").rollsMin());
        assertEquals(3, settings.place("bar").rollsMax());
        assertEquals(replacement, old.getMapList("places.restaurant.loot"));
        assertEquals(List.of("minecraft:bread"), old.getStringList("places.restaurant.specialties"));
        assertEquals(2, settings.place("restaurant").rollsMin());
        assertEquals(4, settings.place("restaurant").rollsMax());
    }

    @Test void versionTwentyThreeAddsSilentBootsOnceWithoutReplayingRefreshments() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 23);
        old.set("places.bar.rolls-min", 2);
        old.set("places.bar.rolls-max", 4);
        for (String id : List.of("clothing", "bedroom", "patrol")) {
            String path = "places." + id + ".loot";
            old.set(path, old.getMapList(path).stream().filter(e -> !"apocalypse:silent_boots".equals(e.get("item"))).toList());
        }
        var reference = defaults();
        assertTrue(SurvivalUpgrade.migrate(old, reference));
        var saved = new YamlConfiguration();
        saved.loadFromString(old.saveToString());
        assertEquals(reference.getInt("survival-content-version"), saved.getInt("survival-content-version"));
        assertEquals(2, saved.getInt("places.bar.rolls-min"));
        assertEquals(4, saved.getInt("places.bar.rolls-max"));
        for (String id : reference.getConfigurationSection("places").getKeys(false)) {
            String path = "places." + id + ".loot";
            assertEquals(reference.getMapList(path), saved.getMapList(path), id);
        }
        ApocalypseConfig.parse(saved);
        assertFalse(SurvivalUpgrade.migrate(saved, reference));
    }

    @Test void silentBootsMigrationKeepsLocalWeightsAndCustomTables() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 23);
        var custom = List.of(Map.of("item", "minecraft:iron_boots", "weight", 7));
        old.set("places.patrol.loot", custom);
        var clothing = new ArrayList<>(old.getMapList("places.clothing.loot"));
        clothing.removeIf(e -> "apocalypse:silent_boots".equals(e.get("item")));
        clothing.addFirst(Map.of("item", "apocalypse:silent_boots", "weight", 0.5));
        old.set("places.clothing.loot", clothing);
        var bedroom = new ArrayList<>(old.getMapList("places.bedroom.loot"));
        bedroom.removeIf(e -> Set.of("apocalypse:manual_endurance", "apocalypse:silent_boots").contains(e.get("item")));
        bedroom.set(0, Map.of("item", "apocalypse:cash", "weight", 11, "amount", 7));
        old.set("places.bedroom.loot", bedroom);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(custom, old.getMapList("places.patrol.loot"));
        assertEquals(clothing, old.getMapList("places.clothing.loot"));
        var result = old.getMapList("places.bedroom.loot");
        assertEquals(bedroom, result.subList(0, bedroom.size()));
        assertEquals(bedroom.size() + 1, result.size());
        assertEquals("apocalypse:silent_boots", result.getLast().get("item"));
        ApocalypseConfig.parse(old);
    }

    @Test void trainingLootKeepsLocalWeightsAndLeavesReplacementTablesAlone() throws Exception {
        var old = defaults();
        old.set("survival-content-version", 19);
        var custom = List.of(Map.of("item", "minecraft:coal", "weight", 19, "amount", 4));
        old.set("places.hospital.loot", custom);
        old.set("places.hospital.specialties", List.of());
        var school = new ArrayList<>(old.getMapList("places.school.loot"));
        var items = trainingItems();
        school.removeIf(e -> items.contains(e.get("item")) || "minecraft:compass".equals(e.get("item")));
        school.set(0, Map.of("item", "minecraft:book", "weight", 88, "amount", 5));
        school.add(Map.of("item", "apocalypse:manual_endurance", "weight", 31));
        old.set("places.school.loot", school);
        assertTrue(SurvivalUpgrade.migrate(old, defaults()));
        assertEquals(custom, old.getMapList("places.hospital.loot"));
        assertTrue(old.getStringList("places.hospital.specialties").isEmpty());
        var result = old.getMapList("places.school.loot");
        assertEquals(school, result.subList(0, school.size()));
        assertEquals(school.size() + 4, result.size());
        assertEquals(1, result.stream().filter(e -> "apocalypse:manual_endurance".equals(e.get("item"))).count());
        assertFalse(result.stream().anyMatch(e -> "minecraft:compass".equals(e.get("item"))));
        ApocalypseConfig.parse(old);
    }
}
