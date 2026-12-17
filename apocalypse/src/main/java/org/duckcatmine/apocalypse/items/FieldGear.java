package org.duckcatmine.apocalypse.items;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import java.util.List;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.ItemStack;

/** Native gear bonuses only apply while worn, independently of the chest outfit and speed boots. */
public enum FieldGear {
    IMPACT_HELMET("impact_helmet", "Casque antiémeute", Material.LEATHER_HELMET, NamedTextColor.BLUE, 0x38486A,
            List.of("Tête · +3 d’armure.", "+25 % de résistance au recul.")),
    MEDIC_HELMET("medic_helmet", "Casque de secouriste", Material.LEATHER_HELMET, NamedTextColor.RED, 0xCA3947,
            List.of("Tête · +1 d’armure.", "+2 PV maximum (1 cœur).")),
    PARKOUR_PANTS("parkour_pants", "Jambières de voltige", Material.LEATHER_LEGGINGS, NamedTextColor.AQUA, 0x198D88,
            List.of("Jambes · Franchis une marche d’un bloc sans sauter.",
                    "+3 blocs de chute sans dégâts.", "Aucune protection d’armure.")),
    COMBAT_PANTS("combat_pants", "Jambières d’assaut", Material.LEATHER_LEGGINGS, NamedTextColor.GOLD, 0x78623F,
            List.of("Jambes · +4 d’armure.", "+12 % de vitesse d’attaque en mêlée.")),
    NEXUS_HELMET("nexus_helmet", "Casque NEXUS · Bastion", Material.LEATHER_HELMET, NamedTextColor.GOLD, 0xF5C345,
            List.of("Série limitée · Distributeur or", "Tête · +4 d’armure et +4 PV maximum.",
                    "+25 % de résistance au recul.")),
    NEXUS_PANTS("nexus_pants", "Jambières NEXUS · Percée", Material.LEATHER_LEGGINGS, NamedTextColor.GOLD, 0xD99124,
            List.of("Série limitée · Distributeur or", "Jambes · +5 d’armure et +15 % de vitesse d’attaque.",
                    "Franchis un bloc sans sauter.", "+3 blocs de chute sans dégâts."));

    private final String id;
    final String label;
    final Material material;
    final NamedTextColor color;
    final int dye;
    final List<String> lore;

    FieldGear(String id, String label, Material material, NamedTextColor color, int dye, List<String> lore) {
        this.id = id;
        this.label = label;
        this.material = material;
        this.color = color;
        this.dye = dye;
        this.lore = lore;
    }

    public String id() { return id; }

    public boolean exclusive() { return this == NEXUS_HELMET || this == NEXUS_PANTS; }

    public static FieldGear byId(String id) {
        for (FieldGear gear : values()) if (gear.id.equals(id)) return gear;
        return null;
    }

    record Bonus(Attribute attribute, double amount, AttributeModifier.Operation operation) {
        Bonus(Attribute attribute, double amount) {
            this(attribute, amount, AttributeModifier.Operation.ADD_NUMBER);
        }
    }

    // Resolve Paper's attribute registry only when building the actual item.
    List<Bonus> bonuses() {
        return switch (this) {
            case IMPACT_HELMET -> List.of(new Bonus(Attribute.ARMOR, 3), new Bonus(Attribute.KNOCKBACK_RESISTANCE, .25));
            case MEDIC_HELMET -> List.of(new Bonus(Attribute.ARMOR, 1), new Bonus(Attribute.MAX_HEALTH, 2));
            case PARKOUR_PANTS -> List.of(new Bonus(Attribute.STEP_HEIGHT, .5), new Bonus(Attribute.SAFE_FALL_DISTANCE, 3));
            case COMBAT_PANTS -> List.of(new Bonus(Attribute.ARMOR, 4),
                    new Bonus(Attribute.ATTACK_SPEED, .12, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            case NEXUS_HELMET -> List.of(new Bonus(Attribute.ARMOR, 4), new Bonus(Attribute.MAX_HEALTH, 4),
                    new Bonus(Attribute.KNOCKBACK_RESISTANCE, .25));
            case NEXUS_PANTS -> List.of(new Bonus(Attribute.ARMOR, 5),
                    new Bonus(Attribute.ATTACK_SPEED, .15, AttributeModifier.Operation.MULTIPLY_SCALAR_1),
                    new Bonus(Attribute.STEP_HEIGHT, .5), new Bonus(Attribute.SAFE_FALL_DISTANCE, 3));
        };
    }

    void apply(ItemStack stack) {
        stack.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(dye)));
        var attributes = ItemAttributeModifiers.itemAttributes();
        for (Bonus bonus : bonuses()) {
            var key = NamespacedKey.fromString(ItemRegistry.NAMESPACE + ":" + id + "_" + bonus.attribute().key().value());
            attributes.addModifier(bonus.attribute(), new AttributeModifier(key, bonus.amount(), bonus.operation()),
                    material.getEquipmentSlot().getGroup());
        }
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, attributes.build());
    }
}
