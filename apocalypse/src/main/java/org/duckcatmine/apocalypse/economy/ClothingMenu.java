package org.duckcatmine.apocalypse.economy;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.ClothingSites.Site;

/** The display window never holds real merchandise, player items or a cash stack. */
final class ClothingMenu implements InventoryHolder {
    static final int CANCEL = 30, CONFIRM = 32;
    final Site site;
    final UUID owner, world;
    final int epoch;
    final String run;
    private final Inventory inventory;
    private final List<ClothingRack> catalogue;
    private ClothingRack choice;

    ClothingMenu(Site site, UUID owner, UUID world, int epoch, String run, ItemRegistry items, int rank, int balance) {
        this.site = site;
        this.owner = owner;
        this.world = world;
        this.epoch = epoch;
        this.run = run;
        catalogue = ClothingRack.catalogue(rank);
        inventory = Bukkit.createInventory(this, 36, Component.text(site.name() + " · Atelier", NamedTextColor.DARK_PURPLE));
        var trim = button(Material.PURPLE_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, trim);
        for (var offer : catalogue) inventory.setItem(offer.slot(), preview(items, offer));
        reset(balance, "Clic gauche · Choisis une pièce");
    }

    @Override public Inventory getInventory() { return inventory; }

    private static ItemStack preview(ItemRegistry items, ClothingRack offer) {
        var gear = offer.tailor(items);
        var icon = button(gear.getType(), items.label(offer.id()) + " · " + offer.price() + " $", NamedTextColor.LIGHT_PURPLE);
        icon.unsetData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        icon.setData(DataComponentTypes.DYED_COLOR, gear.getData(DataComponentTypes.DYED_COLOR));
        icon.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        var lore = new ArrayList<>(gear.getData(DataComponentTypes.LORE).lines());
        for (var entry : gear.getEnchantments().entrySet())
            lore.add(entry.getKey().displayName(entry.getValue()).color(NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("Clic gauche · Voir le prix avant de payer", NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
        icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        return icon;
    }

    void reset(int balance, String hint) {
        choice = null;
        inventory.setItem(4, button(Material.PAPER, "Ton argent · " + balance + " $", NamedTextColor.GOLD));
        inventory.clear(CANCEL);
        inventory.clear(CONFIRM);
        inventory.setItem(31, button(Material.WRITABLE_BOOK, hint, NamedTextColor.AQUA));
    }

    void select(int slot, ItemRegistry items, int balance) {
        reset(balance, "Clic gauche · Choisis une pièce");
        for (var offer : catalogue) if (offer.slot() == slot) {
            inventory.setItem(CANCEL, button(Material.RED_STAINED_GLASS_PANE, "Annuler", NamedTextColor.RED));
            inventory.setItem(31, button(Material.NAME_TAG, items.label(offer.id()) + " · " + offer.price() + " $", NamedTextColor.WHITE));
            int left = balance - offer.price();
            if (left < 0) {
                inventory.setItem(CONFIRM, button(Material.BARRIER, "Il manque " + -left + " $", NamedTextColor.RED));
                return;
            }
            choice = offer;
            inventory.setItem(CONFIRM, button(Material.EMERALD_BLOCK,
                    "Payer " + offer.price() + " $ · Reste " + left + " $", NamedTextColor.GREEN));
            return;
        }
    }

    ClothingRack takeChoice() {
        var result = choice;
        choice = null;
        return result;
    }

    private static ItemStack button(Material type, String label, NamedTextColor color) {
        var button = ItemStack.of(type);
        button.setData(DataComponentTypes.ITEM_NAME, Component.text(label, color));
        return button;
    }
}
