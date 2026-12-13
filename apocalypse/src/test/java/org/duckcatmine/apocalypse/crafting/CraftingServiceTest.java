package org.duckcatmine.apocalypse.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.config.ApocalypseConfig.Recipe;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.survival.JetpackService;
import org.junit.jupiter.api.Test;

class CraftingServiceTest {
    private ApocalypseConfig bundled() throws Exception {
        return ApocalypseConfig.parse(YamlConfiguration.loadConfiguration(
                new InputStreamReader(getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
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
