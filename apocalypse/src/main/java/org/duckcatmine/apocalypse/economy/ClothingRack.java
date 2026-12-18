package org.duckcatmine.apocalypse.economy;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.items.SpeedBoots;

/** Made to order at a tailor's loom. Keep the underlying equipment ID and all its slot-bound effects. */
record ClothingRack(int slot, String id, int price) {
    static List<ClothingRack> catalogue(int rank) {
        SpeedBoots boots = SpeedBoots.forRank(rank);
        return List.of(
                new ClothingRack(11, ItemRegistry.OUTFIT_SCOUT, 42),
                new ClothingRack(12, ItemRegistry.OUTFIT_RESCUER, 36),
                new ClothingRack(13, ItemRegistry.OUTFIT_PATROL, 54),
                new ClothingRack(14, ItemRegistry.OUTFIT_HANDLER, 48),
                new ClothingRack(15, FieldGear.MEDIC_HELMET.id(), 40),
                new ClothingRack(20, FieldGear.IMPACT_HELMET.id(), 46),
                new ClothingRack(21, FieldGear.PARKOUR_PANTS.id(), 44),
                new ClothingRack(22, FieldGear.COMBAT_PANTS.id(), 52),
                new ClothingRack(23, ItemRegistry.SILENT_BOOTS, 58),
                new ClothingRack(24, boots.id(), 40 + boots.ordinal() * 10));
    }

    private boolean boots() {
        return ItemRegistry.SILENT_BOOTS.equals(id) || SpeedBoots.byId(id) != null;
    }

    ItemStack tailor(ItemRegistry items) {
        ItemStack piece = items.create(id, 1);
        piece.setData(DataComponentTypes.ITEM_NAME, Component.text("Atelier · " + items.label(id), NamedTextColor.LIGHT_PURPLE));
        piece.addEnchantment(Enchantment.UNBREAKING, 3);
        piece.addEnchantment(Enchantment.PROTECTION, 3);
        if (boots()) piece.addEnchantment(Enchantment.FEATHER_FALLING, 4);
        return piece;
    }
}
