package org.duckcatmine.apocalypse.items;

import java.util.function.Supplier;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;

/** The six existing powers are paired with five different specialisations each.
 * Lazy attributes keep the catalogue independent of Paper registry startup. */
enum SuitTrait {
    ANCHOR("Recul −15 %", () -> Attribute.KNOCKBACK_RESISTANCE, .15),
    CURRENT("Mobilité dans l’eau +35 %", () -> Attribute.WATER_MOVEMENT_EFFICIENCY, .35),
    SCOUT("Accroupi · +10 points de vitesse", () -> Attribute.SNEAKING_SPEED, .10),
    LANDING("Chute sûre +2 blocs", () -> Attribute.SAFE_FALL_DISTANCE, 2),
    REACH("Portée des outils +0,5 bloc", () -> Attribute.BLOCK_INTERACTION_RANGE, .5),
    DEFENCE("Armure +2", () -> Attribute.ARMOR, 2);

    private static final NamespacedKey KEY = new NamespacedKey("duckcatmine", "suit_speciality");
    // Rows follow the persistent suit order. Each column has five different traits.
    private static final SuitTrait[] TABLE = {
        ANCHOR, CURRENT, SCOUT, LANDING, REACH, DEFENCE,
        LANDING, DEFENCE, REACH, SCOUT, ANCHOR, CURRENT,
        DEFENCE, ANCHOR, LANDING, REACH, CURRENT, SCOUT,
        REACH, SCOUT, CURRENT, DEFENCE, LANDING, ANCHOR,
        SCOUT, REACH, DEFENCE, CURRENT, SCOUT, LANDING
    };

    final String label;
    private final Supplier<Attribute> attribute;
    private final double amount;

    SuitTrait(String label, Supplier<Attribute> attribute, double amount) {
        this.label = label;
        this.attribute = attribute;
        this.amount = amount;
    }

    static SuitTrait of(int id) { return TABLE[id]; }

    void apply(LivingEntity wearer, boolean active) {
        var stat = wearer.getAttribute(attribute.get());
        if (stat == null) return;
        var existing = stat.getModifier(KEY);
        if (!active && existing != null) stat.removeModifier(KEY);
        if (active && existing == null) stat.addTransientModifier(
                new AttributeModifier(KEY, amount, AttributeModifier.Operation.ADD_NUMBER));
    }
}
