package org.duckcatmine.apocalypse.economy;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.items.SpeedBoots;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/** Reclaim whole lots only. A partial lot stays in the seller's inventory. */
public final class ResalePrices {
    private ResalePrices() {}

    // Keep storage and crafting conversions neutral, including the five-nugget bank roll.
    static final int COPPER = 2, IRON = 4;
    static final int GOLD_NUGGET = 2, GOLD = 9 * GOLD_NUGGET;
    private static final int NETHERITE_SCRAP = 6;
    static final int NETHERITE = 4 * (GOLD + NETHERITE_SCRAP);

    public record Price(int lot, int price) {
        public Price {
            if (lot < 1 || price < 1) throw new IllegalArgumentException("Invalid resale price");
        }

        public int saleAmount(int available) {
            return Math.max(0, available) / lot * lot;
        }

        public int payout(int available) {
            return Math.multiplyExact(saleAmount(available) / lot, price);
        }

        /** Compare rates before rounding so that combining several purchases cannot turn a profit. */
        Price below(int cost, int units) {
            if (cost <= 0) return null;
            if ((long) price * units < (long) cost * lot) return this;
            return cost > units ? each((cost - 1) / units) : new Price(units / cost + 1, 1);
        }

        Price worn(int damage, int maximum) {
            if (damage <= 0 || maximum <= 0 || price == 1) return this;
            int remaining = Math.max(0, maximum - damage);
            return new Price(lot, Math.max(1, (int) ((long) price * remaining / maximum)));
        }
    }

    /** A null quote means that the counter cannot buy this item. Recompute on confirmation. */
    public static Price quote(ApocalypseConfig config, ItemRegistry items, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String id = items.idOf(stack);
        Price rate = id == null
                ? vanilla(stack.getType().name(), stack.getType().isBlock(), stack.getMaxStackSize())
                : scenario(config, id, items.maxStack(id));
        if (rate == null) return null;
        Integer damage = stack.getData(DataComponentTypes.DAMAGE);
        Integer maximum = stack.getData(DataComponentTypes.MAX_DAMAGE);
        return damage == null || maximum == null ? rate : rate.worn(damage, maximum);
    }

    private static Price each(int bills) { return new Price(1, bills); }

    static Price scenario(ApocalypseConfig config, String id, int stackLimit) {
        if (stackLimit <= 0 || ItemRegistry.CASH.equals(id) || ItemRegistry.RADAR.equals(id)) return null;
        Price rate = base(id);
        var economy = config.economy();
        if (ItemRegistry.WATER.equals(id)) rate = rate.below(StreetMarket.low(economy.waterPrice()), 1);
        if (ItemRegistry.RATION.equals(id)) rate = rate.below(StreetMarket.low(economy.rationPrice()), 1);
        if (rate == null) return null;
        for (var market : MetroMarket.values()) {
            int cost = market.price(id);
            if (cost == 0) continue;
            if (market != MetroMarket.RARE) {
                rate = rate.below(cost, 1);
                continue;
            }
            // MetroDispenser sells one slot per purchase. SearchService never merges separate draws.
            var table = config.place(PlaceType.SUBLEVEL.id());
            if (table == null) continue;
            String name = ItemRegistry.NAMESPACE + ":" + id;
            for (var entry : table.loot().entries()) {
                if (name.equals(entry.item())) rate = rate.below(cost, Math.min(stackLimit, entry.amount()));
            }
        }
        return rate;
    }

    private static Price base(String id) {
        var boots = SpeedBoots.byId(id);
        if (boots != null) return each(4 + 2 * boots.ordinal());
        return switch (id) {
            case "scrap", "cloth", "casings", "arrow" -> new Price(4, 1);
            case "barricade" -> new Price(8, 1);
            case "ammo" -> new Price(6, 1);
            case "note", "beer", "alcohol", "tape", "decoy", "club" -> each(1);
            case "water", "vodka", "whisky", "syringe", "propellant", "spring", "blade" -> each(2);
            case "gun_parts", "rocket", "serum", "inhibitor", "smoke_flare", "pipe_bomb", "silent_boots" -> each(4);
            case "stimulant", "repair_kit", "fire_axe", "radio", "sonic_decoy" -> each(5);
            case "pistol", "antidote", "generator", "workshop", "medical_station" -> each(7);
            case "shotgun", "auto_turret", "jetpack_turbine" -> each(14);
            case "smg", "treasure_map", "arsenal_map" -> each(16);
            case "laser_turret" -> each(22);
            case "nexus_helmet" -> each(24);
            case "rocket_launcher", "nexus_pants" -> each(28);
            case "jetpack", "laser_turret_gold" -> each(32);
            default -> each(id.startsWith("manual_") || ItemRegistry.OUTFITS.contains(id)
                    || FieldGear.byId(id) != null ? 6 : 3);
        };
    }

    /** Use the vanilla stack limit for small stacks and singleton tools. Bulk rubble pays very little. */
    static Price vanilla(String material, boolean block, int stackLimit) {
        if (stackLimit < 1) return null;
        return switch (material) {
            case "AIR", "CAVE_AIR", "VOID_AIR", "BARRIER", "LIGHT", "STRUCTURE_VOID", "STRUCTURE_BLOCK",
                    "JIGSAW", "DEBUG_STICK", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
                    "COMMAND_BLOCK_MINECART", "KNOWLEDGE_BOOK", "TEST_BLOCK", "TEST_INSTANCE_BLOCK" -> null;
            case "BREAD", "COOKED_CHICKEN", "COOKED_COD", "COOKED_SALMON", "COOKED_MUTTON", "BAKED_POTATO",
                    "MUSHROOM_STEW", "PUMPKIN_PIE", "HONEY_BOTTLE", "LEATHER", "BOOK", "LANTERN",
                    "FLINT_AND_STEEL", "IRON_SHOVEL", "IRON_HOE" -> each(1);
            case "COOKED_BEEF", "COOKED_PORKCHOP", "BUCKET", "SHEARS", "SHIELD", "BOW",
                    "STONECUTTER" -> each(2);
            case "CROSSBOW", "COMPASS", "CLOCK", "COAL_BLOCK" -> each(3);
            case "EMERALD", "GOLDEN_APPLE", "TNT", "ENCHANTED_BOOK" -> each(5);
            case "DIAMOND" -> each(8);
            case "TOTEM_OF_UNDYING", "ENCHANTED_GOLDEN_APPLE" -> each(14);
            case "COPPER_NUGGET" -> new Price(9, COPPER);
            case "IRON_NUGGET" -> new Price(9, IRON);
            case "GOLD_NUGGET" -> each(GOLD_NUGGET);
            case "COPPER_INGOT" -> each(COPPER);
            case "IRON_INGOT" -> each(IRON);
            case "GOLD_INGOT" -> each(GOLD);
            case "NETHERITE_SCRAP" -> each(NETHERITE_SCRAP);
            case "NETHERITE_INGOT" -> each(NETHERITE);
            case "COPPER_BLOCK", "WAXED_COPPER_BLOCK" -> each(9 * COPPER);
            case "IRON_BLOCK" -> each(9 * IRON);
            case "GOLD_BLOCK" -> each(9 * GOLD);
            case "NETHERITE_BLOCK" -> each(9 * NETHERITE);
            case "EMERALD_BLOCK" -> each(45);
            case "DIAMOND_BLOCK" -> each(72);
            case "APPLE", "POTATO", "CARROT", "BEETROOT", "COAL", "FLINT", "WHEAT", "BONE" -> new Price(3, 1);
            case "COOKIE", "DRIED_KELP", "ARROW", "TORCH" -> new Price(6, 1);
            case "CHEST", "BARREL", "CRAFTING_TABLE", "FURNACE" -> new Price(8, 1);
            default -> {
                if (stackLimit == 1) {
                    if (material.startsWith("NETHERITE_")) yield each(20);
                    if (material.startsWith("DIAMOND_")) yield each(12);
                    if (material.startsWith("IRON_") || material.startsWith("GOLDEN_")) yield each(4);
                    if (material.startsWith("CHAINMAIL_") || material.startsWith("LEATHER_")) yield each(3);
                }
                yield new Price(Math.min(stackLimit, block ? 64 : 16), 1);
            }
        };
    }
}
