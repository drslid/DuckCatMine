package org.duckcatmine.apocalypse.economy;

import java.util.List;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;

/** A street address fixes the colour and the price of each product. Only the selection rotates. */
public enum StreetMarket {
    RED("Vivres", Material.RED_CONCRETE, NamedTextColor.RED),
    CYAN("Infirmerie", Material.CYAN_CONCRETE, NamedTextColor.AQUA),
    PURPLE("Équipement", Material.PURPLE_CONCRETE, NamedTextColor.LIGHT_PURPLE),
    GOLD("NEXUS · Série limitée", Material.YELLOW_CONCRETE, NamedTextColor.GOLD);

    final String title;
    final Material block;
    final NamedTextColor color;

    StreetMarket(String title, Material block, NamedTextColor color) {
        this.title = title;
        this.block = block;
        this.color = color;
    }

    static StreetMarket at(long seed, int x, int z) {
        int roll = sample(seed, x, z, "vendor", 100);
        return roll < 55 ? RED : roll < 75 ? CYAN : roll < 92 ? PURPLE : GOLD;
    }

    /** Floor-mod and independent salts keep prices varied on parallel streets, including negative coordinates. */
    private static int sample(long seed, int x, int z, String salt, int bound) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xD1B54A32D192ED03L) ^ salt.hashCode();
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return Math.floorMod(h ^ h >>> 31, bound);
    }

    record Offer(String id, String label, int price, int capacity) {}

    private static int low(int base) {
        return base == 0 ? 0 : Math.max(1, base - Math.max(1, base / 3));
    }

    private static int high(int base) {
        return base == 0 ? 0 : Math.min(1000, base + Math.max(1, base / 3));
    }

    public static String range(int base) {
        return (low(base) == high(base) ? Integer.toString(base) : low(base) + "–" + high(base)) + " $";
    }

    private static final List<FieldGear> GEAR = List.of(FieldGear.IMPACT_HELMET, FieldGear.MEDIC_HELMET,
            FieldGear.COMBAT_PANTS, FieldGear.PARKOUR_PANTS);

    List<Offer> offers(long seed, int x, int z, int cycle, ApocalypseConfig.Economy economy) {
        return switch (this) {
            case RED -> List.of(
                    quote(seed, x, z, ItemRegistry.RATION, "Ration", low(economy.rationPrice()), high(economy.rationPrice()), economy.vendingStock()),
                    quote(seed, x, z, ItemRegistry.WATER, "Eau", low(economy.waterPrice()), high(economy.waterPrice()), economy.vendingStock()));
            case CYAN -> List.of(
                    quote(seed, x, z, ItemRegistry.BANDAGE, "Bandage", 5, 9, 3),
                    quote(seed, x, z, ItemRegistry.STIMULANT, "Adrénaline", 9, 15, 2),
                    quote(seed, x, z, ItemRegistry.ANTIDOTE, "Antidote", 30, 46, 1));
            case PURPLE -> {
                Skill[] skills = Skill.values();
                var manual = skills[Math.floorMod(sample(seed, x, z, "skill", skills.length) + cycle, skills.length)];
                var gear = GEAR.get(Math.floorMod(sample(seed, x, z, "gear", GEAR.size()) + cycle, GEAR.size()));
                yield List.of(quote(seed, x, z, manual.manualId(), manual.manualName(), 18, 30, 1),
                        quote(seed, x, z, gear.id(), null, 24, 40, 1));
            }
            case GOLD -> List.of(quote(seed, x, z, ItemRegistry.LASER_TURRET_GOLD, "Tourelle laser or", 54, 82, 1),
                    (sample(seed, x, z, "nexus", 2) + cycle) % 2 == 0
                            ? quote(seed, x, z, FieldGear.NEXUS_HELMET.id(), "Casque NEXUS", 72, 108, 1)
                            : quote(seed, x, z, FieldGear.NEXUS_PANTS.id(), "Jambières NEXUS", 84, 126, 1));
        };
    }

    private static Offer quote(long seed, int x, int z, String product, String name, int min, int max, int stock) {
        return new Offer(product, name, min + sample(seed, x, z, product, max - min + 1), stock);
    }
}
