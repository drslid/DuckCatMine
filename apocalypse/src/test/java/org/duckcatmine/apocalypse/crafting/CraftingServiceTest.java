package org.duckcatmine.apocalypse.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.config.ApocalypseConfig.Recipe;
import org.duckcatmine.apocalypse.crafting.CraftingService.Pages;
import org.duckcatmine.apocalypse.crafting.CraftingService.Station;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.survival.JetpackService;
import org.junit.jupiter.api.Test;

class CraftingServiceTest {
    private ApocalypseConfig bundled() throws Exception {
        return ApocalypseConfig.parse(YamlConfiguration.loadConfiguration(
                new InputStreamReader(getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
    }

    private static Recipe recipe(String station, String id) {
        return new Recipe(id, station, new ApocalypseConfig.Stack("minecraft:ladder", 2),
                Map.of("minecraft:stick", 5), "low", "");
    }

    @Test void movingItemsOrDroppingThemDoesNotOrderARecipe() {
        for (var click : ClickType.values()) {
            boolean intentional = List.of(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT).contains(click);
            assertEquals(intentional, CraftingService.menuClick(click), click.name());
        }
    }

    @Test void everyStationCanBrowsePast45WithoutSkippingOrRepeatingRecipes() {
        for (var station : Station.values()) {
            var recipes = new ArrayList<Recipe>();
            String id = station == Station.CATALOG ? "workbench" : station.name().toLowerCase(java.util.Locale.ROOT);
            for (int i = 0; i < 91; i++) recipes.add(recipe(id, "r_" + (100 + i)));
            var pages = new Pages(station, null, recipes.reversed());
            assertEquals(3, pages.count());
            assertFalse(pages.navigate(CraftingService.PREVIOUS_SLOT));
            assertEquals(recipes.subList(0, 45), pages.visible());
            assertTrue(pages.navigate(CraftingService.NEXT_SLOT));
            assertEquals(recipes.subList(45, 90), pages.visible());
            assertTrue(pages.navigate(CraftingService.NEXT_SLOT));
            assertEquals(recipes.subList(90, 91), pages.visible());
            assertFalse(pages.navigate(CraftingService.NEXT_SLOT));
            assertFalse(pages.navigate(CraftingService.CENTER_SLOT));
            assertTrue(pages.navigate(CraftingService.PREVIOUS_SLOT));
            assertEquals(recipes.subList(45, 90), pages.visible());
            assertEquals(2, new Pages(station, null, recipes.subList(0, 90)).count());
        }
    }

    @Test void constructionIsAWorkbenchTabWithToolsFirstAndAnIndependentReturnPage() {
        var tool = recipe("workbench", "construction_outil_pelle");
        var workshop = recipe("workshop", "construction_custom");
        var recipes = new ArrayList<>(List.of(tool, workshop));
        for (int i = 0; i < 46; i++) {
            recipes.add(recipe("workbench", "construction_acces_" + (100 + i)));
            recipes.add(recipe("workbench", "other_" + (100 + i)));
        }
        var bench = new Pages(Station.WORKBENCH, null, recipes);
        assertTrue(bench.navigate(CraftingService.NEXT_SLOT));
        assertEquals(List.of(recipes.getLast()), bench.visible());
        assertTrue(bench.navigate(CraftingService.CENTER_SLOT));
        assertEquals(tool, bench.visible().getFirst());
        assertTrue(bench.navigate(CraftingService.NEXT_SLOT));
        assertEquals(2, bench.visible().size());
        assertTrue(bench.navigate(CraftingService.CENTER_SLOT));
        assertEquals(List.of(recipes.getLast()), bench.visible());
        var mechanical = new Pages(Station.WORKSHOP, null, recipes);
        assertEquals(List.of(workshop), mechanical.visible());
        assertFalse(mechanical.navigate(CraftingService.CENTER_SLOT));
    }

    @Test void catalogueIncludesConstructionInTheFullListShortcutAndFilteredResults() {
        var build = recipe("workbench", "construction_acces_echelle");
        var medical = recipe("medical", "bandage");
        var recipes = List.of(build, medical);
        var pages = new Pages(Station.CATALOG, "Construction", recipes);
        assertEquals(List.of(build), pages.visible());
        assertTrue(pages.navigate(CraftingService.CENTER_SLOT));
        assertEquals(List.of(medical, build), pages.visible());
        assertTrue(pages.navigate(CraftingService.CENTER_SLOT));
        assertEquals(List.of(build), pages.visible());
        assertEquals(List.of(build), new Pages(Station.CATALOG, "Échelle", recipes).visible());
        assertEquals(2, new Pages(Station.CATALOG, "LADDER", recipes).visible().size());
        var empty = new Pages(Station.CATALOG, "unknown", recipes);
        assertTrue(empty.visible().isEmpty());
        assertFalse(empty.navigate(CraftingService.NEXT_SLOT));
    }

    @Test void allBundledToolsAreOnTheFirstRowAtTheBenchAndInTheConstructionGuide() throws Exception {
        var all = bundled().play().recipes().values();
        var catalogue = new Pages(Station.CATALOG, null, all);
        var listed = new HashSet<Recipe>();
        do {
            for (Recipe recipe : catalogue.visible()) assertTrue(listed.add(recipe), recipe.id());
        } while (catalogue.navigate(CraftingService.NEXT_SLOT));
        assertEquals(new HashSet<>(all), listed);
        var bench = new Pages(Station.WORKBENCH, null, all);
        assertTrue(bench.navigate(CraftingService.CENTER_SLOT));
        assertEquals(bench.visible(), new Pages(Station.CATALOG, "construction", all).visible());
        assertEquals(9, bench.visible().stream().takeWhile(r -> r.id().startsWith("construction_outil_")).count());
        assertEquals(all.stream().filter(r -> r.id().startsWith("construction_")).count(), bench.visible().size());
        assertEquals(List.of("apocalypse:build_hammer", "apocalypse:tape_measure", "apocalypse:tool_belt",
                        "minecraft:bucket", "minecraft:iron_axe", "minecraft:iron_hoe", "minecraft:iron_pickaxe",
                        "minecraft:iron_shovel", "minecraft:shears"),
                bench.visible().stream().limit(9).map(r -> r.result().item()).sorted().toList());
    }

    @Test void laserModelsAreDiscoverableAndOnlyUseTheirOwnStation() throws Exception {
        var config = bundled();
        var recipes = config.play().recipes();
        var white = recipes.get(ItemRegistry.LASER_TURRET);
        var violet = recipes.get(ItemRegistry.LASER_TURRET_GOLD);
        for (String query : List.of("LASER", "canon", "canons"))
            assertEquals(List.of(recipes.get("laser_red"), white, violet), new Pages(Station.CATALOG, query, recipes.values()).visible());
        for (String query : List.of("blanc", "Aurore"))
            assertEquals(List.of(white), new Pages(Station.CATALOG, query, recipes.values()).visible());
        for (String query : List.of("violet", "Pulsar"))
            assertEquals(List.of(violet), new Pages(Station.CATALOG, query, recipes.values()).visible());
        assertTrue(new Pages(Station.CATALOG, "tourelle", recipes.values()).visible().containsAll(List.of(white, violet)));
        assertEquals(List.of(white), new Pages(Station.WORKBENCH, "laser", recipes.values()).visible());
        assertEquals(List.of(recipes.get("laser_red"), violet), new Pages(Station.WORKSHOP, "laser", recipes.values()).visible());
        assertTrue(new Pages(Station.MEDICAL, "laser", recipes.values()).visible().isEmpty());
        assertEquals(0, CraftingService.requiredExtractions(white));
        assertEquals(0, CraftingService.requiredExtractions(violet));
        var stale = new Recipe(violet.id(), violet.station(), violet.result(), Map.of("minecraft:iron_block", 1),
                violet.noise(), violet.usage());
        assertNotNull(CraftingService.unavailable(stale, recipes, 2));
    }

    @Test void aSingleAuthenticWhiteCannonAndRarePartsUpgradeToOneVioletCannon() throws Exception {
        var config = bundled();
        var recipes = config.play().recipes();
        var white = recipes.get(ItemRegistry.LASER_TURRET);
        var violet = recipes.get(ItemRegistry.LASER_TURRET_GOLD);
        assertEquals(new ApocalypseConfig.Stack("apocalypse:laser_turret", 1), white.result());
        assertEquals(new ApocalypseConfig.Stack("apocalypse:laser_turret_gold", 1), violet.result());
        assertEquals(Map.of("apocalypse:scrap", 4, "minecraft:iron_ingot", 2, "apocalypse:tape", 1, "minecraft:torch", 1),
                white.ingredients());
        assertEquals(Map.of(white.result().item(), 1, "apocalypse:gun_parts", 2, "apocalypse:spring", 2, "minecraft:redstone", 4),
                violet.ingredients());
        assertEquals(1, recipes.values().stream().filter(r -> r.result().equals(violet.result())).count());
        for (var item : white.ingredients().keySet()) assertFalse(ApocalypseConfig.RARE_ITEMS.contains(item));
        var materials = new HashSet<>(white.ingredients().keySet());
        materials.addAll(violet.ingredients().keySet());
        materials.remove(white.result().item());
        for (var item : materials) {
            long sources = config.places().values().stream()
                    .filter(place -> place.loot().entries().stream().anyMatch(e -> e.item().equals(item))).count();
            assertTrue(sources >= 2, item);
        }
    }

    @Test void bothSchematicsUseCityLootAndTheJetpackConsumesTwoTurbines() throws Exception {
        var config = bundled();
        var recipes = config.play().recipes();
        var available = new HashSet<String>();
        for (String place : List.of("garage", "warehouse", "house"))
            config.place(place).loot().entries().forEach(entry -> available.add(entry.item()));
        for (String id : List.of(ItemRegistry.JETPACK_TURBINE, JetpackService.ID)) {
            Recipe recipe = recipes.get(id);
            assertEquals("workshop", recipe.station());
            assertEquals("apocalypse:" + id, recipe.result().item());
            assertEquals(1, recipe.result().amount());
            assertTrue(available.containsAll(recipe.ingredients().keySet()), id);
            available.add(recipe.result().item());
        }
        assertEquals(2, recipes.get(JetpackService.ID).ingredients().get("apocalypse:jetpack_turbine"));
    }

    @Test void lockedRecipesShowPersonalProgressAndUnlockInOrder() throws Exception {
        var recipes = bundled().play().recipes();
        Recipe turbine = recipes.get(ItemRegistry.JETPACK_TURBINE);
        Recipe jetpack = recipes.get(JetpackService.ID);
        assertNull(CraftingService.unavailable(recipes.get("jerrycan"), recipes, 0));
        assertTrue(CraftingService.unavailable(turbine, recipes, 0).contains("0/1"));
        assertTrue(CraftingService.unavailable(jetpack, recipes, 0).contains("0/2"));
        assertNull(CraftingService.unavailable(turbine, recipes, 1));
        assertTrue(CraftingService.unavailable(jetpack, recipes, 1).contains("1/2"));
        assertNull(CraftingService.unavailable(jetpack, recipes, 2));
        assertNull(CraftingService.unavailable(turbine, recipes, 42));
    }

    @Test void aRenamedRecipeCannotBypassTheLockAndOldMenusCannotApplyObsoleteCosts() throws Exception {
        Recipe jetpack = bundled().play().recipes().get(JetpackService.ID);
        Recipe custom = new Recipe("custom", "workshop", jetpack.result(), Map.of("apocalypse:scrap", 3), "low", "");
        var current = Map.of("custom", custom);
        assertEquals(2, CraftingService.requiredExtractions(custom));
        assertNotNull(CraftingService.unavailable(custom, current, 1));
        assertNull(CraftingService.unavailable(custom, current, 2));
        assertNotNull(CraftingService.unavailable(jetpack, current, 2));
        Recipe stale = new Recipe("custom", "workshop", jetpack.result(), Map.of("apocalypse:scrap", 1), "low", "");
        assertNotNull(CraftingService.unavailable(stale, current, 2));
    }
}
