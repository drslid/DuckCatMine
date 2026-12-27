package org.duckcatmine.apocalypse.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

public final class LootRules {
    private static final String SILENT_BOOTS = ItemRegistry.NAMESPACE + ":" + ItemRegistry.SILENT_BOOTS;

    private LootRules() {
    }

    static boolean cityMap(PlaceType place, Reserve reserve, int remaining, RandomGenerator random) {
        return (place == PlaceType.HOUSE || place == PlaceType.BEDROOM)
                && reserve != Reserve.CELLAR && remaining > 0 && random.nextBoolean();
    }

    private static final LootTable HOME_WEAPONS = new LootTable(List.of(
            new LootTable.Entry("apocalypse:pistol", 3, 1),
            new LootTable.Entry("apocalypse:shotgun", 2, 1),
            new LootTable.Entry("apocalypse:smg", 1, 1),
            new LootTable.Entry("apocalypse:blade", 1, 1),
            new LootTable.Entry("apocalypse:heavy_club", 1, 1)));

    /** One chest per house. Apartment buildings have several eligible bedrooms on each floor. */
    static String houseFind(RandomGenerator random, boolean apartment) {
        if (random.nextDouble() >= (apartment ? .40 : .80)) return null;
        return HOME_WEAPONS.pick(random.nextDouble()).item();
    }

    /** Reserve a slot before rolling, leaving at least one for the local specialty. */
    static List<LootTable.Entry> search(ApocalypseConfig.Place place, int fixedRolls, int freeSlots,
                                        RandomGenerator random, String find) {
        int capacity = Math.min(freeSlots, place.rollsMax());
        if (fixedRolls < 0 && find != null && HOME_WEAPONS.entries().stream().anyMatch(e -> e.item().equals(find))) {
            if (capacity < 2) return search(place, fixedRolls, freeSlots, random);
            var lot = search(place, fixedRolls, capacity - 1, random);
            if (lot.stream().noneMatch(entry -> find.equals(entry.item())))
                lot.add(new LootTable.Entry(find, 1, 1));
            return lot;
        }
        var lot = search(place, fixedRolls, freeSlots, random);
        if (fixedRolls < 0) ApartmentLoot.include(lot, place, freeSlots, find);
        return lot;
    }

    /** Preserve independent weighted finds. Reserve the final slot only when the lot still lacks a local item. */
    static List<LootTable.Entry> search(ApocalypseConfig.Place place, int fixedRolls, int freeSlots, RandomGenerator random) {
        int rolls = fixedRolls >= 0 ? fixedRolls : random.nextInt(place.rollsMin(), place.rollsMax() + 1);
        int count = Math.min(rolls, freeSlots);
        var lot = new ArrayList<LootTable.Entry>(count);
        var local = place.specialties();
        boolean needsLocal = !local.isEmpty();
        for (int i = 0; i < count; i++) {
            // A one-stack roll may still yield a bottle or a rare find. Allow a second stack within the same cap.
            boolean roomForExtra = count == 1 && fixedRolls < 0 && Math.min(place.rollsMax(), freeSlots) > 1;
            var pool = needsLocal && i == count - 1 && !roomForExtra ? local : place.loot();
            var entry = pool.pick(random.nextDouble());
            // Two buyers should have a choice. Do not inflate the odds of rare water in street containers.
            if (place.id().equals(PlaceType.SUBLEVEL.id()) && lot.contains(entry)) {
                var choices = new LootTable(pool.entries().stream().filter(e -> !lot.contains(e)).toList());
                if (!choices.isEmpty()) entry = choices.pick(random.nextDouble());
            } else if (fixedRolls < 0 && SILENT_BOOTS.equals(entry.item()) && hasSilentBoots(lot)) {
                var choices = new LootTable(pool.entries().stream().filter(e -> !SILENT_BOOTS.equals(e.item())).toList());
                if (choices.isEmpty()) break;
                entry = choices.pick(random.nextDouble());
            }
            lot.add(entry);
            if (local.entries().contains(entry)) needsLocal = false;
        }
        if (needsLocal && count > 0) lot.add(local.pick(random.nextDouble()));
        // A hunting bow can come with its own quiver. Never displace a find or recreate a removed stack.
        if (fixedRolls < 0 && place.id().equals(PlaceType.HUNTING.id())
                && lot.size() < Math.min(place.rollsMax(), freeSlots)
                && lot.stream().anyMatch(e -> e.item().equals("apocalypse:bow"))
                && lot.stream().noneMatch(e -> e.item().equals("apocalypse:arrow")))
            place.loot().entries().stream().filter(e -> e.item().equals("apocalypse:arrow")).findFirst().ifPresent(lot::add);
        return lot;
    }

    /** A single source per container. HOUSE can be an old flat, a cellar or an ordinary home. */
    enum Reserve {
        NONE, CELLAR,
        MANSARD("minecraft:bread", "apocalypse:cloth", "minecraft:oak_planks"),
        GARDEN("minecraft:apple", "minecraft:mushroom_stew", "minecraft:leather_boots", "apocalypse:bandage"),
        LOFT("minecraft:baked_potato", "minecraft:leather_helmet", "apocalypse:alcohol", "apocalypse:scrap"),
        MODERN("apocalypse:ration", "minecraft:leather_chestplate", "apocalypse:bandage", "apocalypse:tape"),
        RIALTO("minecraft:apple", "apocalypse:cloth", "apocalypse:alcohol", "apocalypse:tape"),
        ARCADES("minecraft:bread", "minecraft:leather_boots", "apocalypse:bandage"),
        GABLES("minecraft:mushroom_stew", "apocalypse:cloth", "minecraft:oak_planks"),
        BEACON("apocalypse:ration", "minecraft:leather_chestplate", "apocalypse:alcohol", "apocalypse:bandage"),
        RELAY("minecraft:baked_potato", "minecraft:leather_helmet", "apocalypse:bandage", "apocalypse:scrap");

        private final List<String> preferred;

        Reserve(String... preferred) {
            this.preferred = List.of(preferred);
        }

        static Reserve apartment(PlaceType place, String style) {
            if (place != PlaceType.BEDROOM && place != PlaceType.KITCHEN
                    && place != PlaceType.BATHROOM && place != PlaceType.HOUSE) return NONE;
            return switch (style) {
                case "mansard" -> MANSARD;
                case "garden" -> GARDEN;
                case "loft" -> LOFT;
                case "modern" -> MODERN;
                case "rialto" -> RIALTO;
                case "arcades" -> ARCADES;
                case "gables" -> GABLES;
                case "beacon" -> BEACON;
                case "relay" -> RELAY;
                case null, default -> NONE;
            };
        }
    }

    /** Never displace normal finds. Prefer missing items, giving the building style first choice.
     * Even duplicate table entries give only one extra stack per item. */
    static List<LootTable.Entry> supplies(ApocalypseConfig.Place table, List<LootTable.Entry> base,
                                          int available, Reserve reserve, RandomGenerator random) {
        if (reserve == Reserve.NONE || available <= 0 || base.isEmpty()) return List.of();
        boolean cellar = reserve == Reserve.CELLAR;
        int count = Math.min(available, cellar ? table.cellarExtra() : table.apartmentExtra());
        var pool = cellar ? table.cellarSupplies() : table.apartmentSupplies();
        if (count <= 0 || pool.isEmpty()) return List.of();
        var choices = new ArrayList<>(pool.entries());
        var extra = new ArrayList<LootTable.Entry>(count);
        while (extra.size() < count && !choices.isEmpty()) {
            var fresh = choices.stream().filter(e -> base.stream().noneMatch(b -> e.item().equals(b.item()))).toList();
            var candidates = fresh.isEmpty() ? choices : fresh;
            if (extra.isEmpty() && !reserve.preferred.isEmpty()) {
                var matching = candidates.stream().filter(e -> reserve.preferred.contains(e.item())).toList();
                if (!matching.isEmpty()) candidates = matching;
            }
            var picked = new LootTable(candidates).pick(random.nextDouble());
            extra.add(picked);
            choices.removeIf(e -> e.item().equals(picked.item()));
        }
        return extra;
    }

    /** An independent draw keeps the guaranteed and bonus tables intact. */
    static boolean veil(String archetype, double chance, double roll) {
        return ("walker".equals(archetype) || "crawler".equals(archetype)) && roll < chance;
    }

    static double bootsFromKill(String archetype, double bonus) {
        return switch (archetype) {
            case "runner", "jumper" -> bonus;
            case "nemesis" -> Math.min(1, bonus * 5);
            default -> 0;
        };
    }

    /** One shared training drop for a credited kill. The configured bonus rate also controls these drops. */
    static String trainingDrop(String archetype, double bonus, RandomGenerator random) {
        double chance = switch (archetype) {
            case "runner", "crawler" -> bonus / 4;
            case "jumper", "stalker", "spitter", "howler", "smiler" -> bonus / 2;
            case "breaker", "bloated" -> bonus;
            case "abomination" -> bonus * 3;
            case "nemesis" -> bonus * 10;
            default -> 0;
        };
        if (chance <= 0 || random.nextDouble() >= chance) return null;
        return switch (archetype) {
            case "runner" -> "manual_endurance";
            case "crawler" -> "manual_breath";
            case "jumper" -> "parkour_pants";
            case "stalker" -> "manual_melee";
            case "spitter", "bloated" -> random.nextBoolean() ? "medic_helmet" : "manual_vitality";
            case "howler", "breaker" -> random.nextBoolean() ? "impact_helmet" : "manual_strength";
            case "smiler" -> "combat_pants";
            case "abomination", "nemesis" -> switch (random.nextInt(4)) {
                case 0 -> "combat_pants";
                case 1 -> "manual_strength";
                case 2 -> "manual_vitality";
                default -> "manual_melee";
            };
            default -> null;
        };
    }

    /** A possible extra pair only on a fresh lot. Never replace a table drop or exceed the configured size. */
    static double bootsFromSearch(PlaceType place, double bonus, int fixedRolls, int filled, int maxRolls, int freeSlots) {
        if (fixedRolls >= 0 || filled <= 0 || filled >= Math.min(maxRolls, freeSlots)) return 0;
        return switch (place) {
            case POLICE, MILITARY -> bonus;
            case CLOTHING -> bonus;
            case SHOP, WAREHOUSE, REPAIR_SHOP, STOCKPILE -> bonus / 2;
            default -> 0;
        };
    }

    private static boolean hasSilentBoots(List<LootTable.Entry> entries) {
        return entries.stream().anyMatch(e -> SILENT_BOOTS.equals(e.item()));
    }

    /** Extra chance only where the local table still offers this pair. Keep every regular find and speed roll. */
    static boolean silentBootsFromSearch(ApocalypseConfig.Place table, List<LootTable.Entry> lot, int fixedRolls,
                                         int filled, int freeSlots, double bonus, RandomGenerator random) {
        if (fixedRolls >= 0 || filled <= 0 || filled >= Math.min(table.rollsMax(), freeSlots)) return false;
        double chance = switch (table.id()) {
            case "clothing" -> bonus * 3;
            case "patrol" -> bonus * 2;
            case "bedroom" -> bonus;
            default -> 0;
        };
        return chance > 0 && hasSilentBoots(table.loot().entries()) && !hasSilentBoots(lot) && random.nextDouble() < chance;
    }

    /** The blind hunter can leave a pair alongside its existing rewards, even when the bonus was ammunition. */
    static List<LootTable.Entry> killLoot(ApocalypseConfig.Archetype mob, double bonus, RandomGenerator random) {
        var lot = roll(mob.guaranteed(), mob.bonus(), bonus, random);
        if (ApocalypseConfig.RESONANT.equals(mob.id()) && bonus > 0 && !hasSilentBoots(lot)
                && hasSilentBoots(mob.bonus().entries()) && random.nextDouble() < bonus * 3)
            lot.add(new LootTable.Entry(SILENT_BOOTS, 1, 1));
        return lot;
    }

    /** One guaranteed entry for every eligible kill, plus an independent bonus roll. */
    public static List<LootTable.Entry> roll(LootTable guaranteed, LootTable bonus, double bonusChance, RandomGenerator random) {
        List<LootTable.Entry> drops = new ArrayList<>(2);
        drops.add(guaranteed.pick(random.nextDouble()));
        if (!bonus.isEmpty() && random.nextDouble() < bonusChance) drops.add(bonus.pick(random.nextDouble()));
        return drops;
    }
}
