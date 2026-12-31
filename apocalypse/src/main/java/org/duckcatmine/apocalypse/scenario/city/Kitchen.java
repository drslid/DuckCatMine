package org.duckcatmine.apocalypse.scenario.city;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.FoodProperties;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.perception.PersonalNoise;

/** Heat a single serving at its actual worktop, even without the optional visual models. */
final class Kitchen {
    private Kitchen() {}

    static boolean accepts(String model, Material food, String id) {
        return switch (model) {
            case "toaster" -> food == Material.BREAD && id == null;
            case "microwave" -> food == Material.COOKED_BEEF && ItemRegistry.RATION.equals(id);
            default -> false;
        };
    }

    static ItemStack heat(DuckCatApocalypse plugin, String model, ItemStack source) {
        if (!accepts(model,source.getType(),plugin.items().idOf(source))
                || source.getPersistentDataContainer().has(plugin.keys().heatedMeal)) return null;
        var food = source.getData(DataComponentTypes.FOOD);
        if (food == null) return null;
        var meal = source.asOne();
        meal.setData(DataComponentTypes.FOOD, FoodProperties.food().nutrition(food.nutrition() + 2)
                .saturation(food.saturation()).build());
        meal.setData(DataComponentTypes.ITEM_NAME, Component.text(
                model.equals("toaster") ? "Pain grillé" : "Ration chaude", NamedTextColor.GOLD));
        meal.editPersistentDataContainer(pdc -> pdc.set(plugin.keys().heatedMeal, PersistentDataType.BOOLEAN, true));
        return meal;
    }

    static boolean use(DuckCatApocalypse plugin, HomeFurniture furniture, PlayerInteractEvent event, Block block) {
        var player = event.getPlayer();
        var inventory = player.getInventory();
        var source = inventory.getItemInMainHand();
        if (source.getType() != Material.BREAD && source.getType() != Material.COOKED_BEEF) return false;
        if (!plugin.scenario().generatedCity() || !plugin.scenario().isScenarioWorld(block.getWorld())
                || !plugin.sessions().canAssist(player) || plugin.renovator().running()
                || player.getEyeLocation().distanceSquared(block.getLocation().add(.5,.8,.5)) > 25) return false;
        var piece = furniture.appliance(plugin,block);
        if (piece == null || !accepts(piece.decor().model(),source.getType(),plugin.items().idOf(source))) return false;
        event.setCancelled(true);
        if (!plugin.teams().mayAlterClaim(player,block)) return true;
        if (!plugin.generators().supplied(block,player.getUniqueId())) {
            Text.warn(player,"Appareil hors tension. Il faut un groupe électrogène.");
            return true;
        }
        var product = heat(plugin,piece.decor().model(),source);
        if (product == null) {
            Text.info(player,"Cette portion est déjà prête.");
            return true;
        }
        if (source.getAmount() == 1) inventory.setItemInMainHand(product);
        else {
            // Reserve a storage slot first. Never drop a portion or consume the stack on failure.
            int slot = inventory.firstEmpty();
            if (slot < 0 || slot >= inventory.getStorageContents().length) {
                Text.warn(player,"Libère une case pour la portion chaude.");
                return true;
            }
            inventory.setItem(slot,product);
            inventory.setItemInMainHand(source.asQuantity(source.getAmount()-1));
        }
        var at = block.getLocation().add(.5,1,.5);
        block.getWorld().playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, .55f, 1.65f);
        plugin.noise().emit(at,8,player,PersonalNoise.Kind.CRAFT);
        Text.good(player,"Portion prête · +2 points de nourriture à la consommation.");
        return true;
    }
}
