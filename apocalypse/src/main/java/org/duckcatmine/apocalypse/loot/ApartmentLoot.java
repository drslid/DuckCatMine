package org.duckcatmine.apocalypse.loot;

import java.util.List;
import java.util.random.RandomGenerator;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/** One opportunity per shared lot, including when a refill has to retry an identical draw. */
final class ApartmentLoot {
    private ApartmentLoot() {}

    static double chance(int level, double base) {
        return Math.min(1, base * (level == -1 ? 2 : (2 + level) / 8.0));
    }

    /** A rare floor find always takes priority over a bedroom weapon, even in a two-slot lot. */
    static String roomFind(PlaceType place, int level, double base, boolean chest, RandomGenerator random) {
        String bonus = find(place, level, base, random);
        if (bonus != null || !chest || level < 0 || (place != PlaceType.BEDROOM && place != PlaceType.HOUSE))
            return bonus;
        return LootRules.houseFind(random, true);
    }

    static String find(PlaceType place, int level, double base, RandomGenerator random) {
        if (base <= 0 || random.nextDouble() >= chance(level, base)) return null;
        var choices = switch (place) {
            case KITCHEN -> List.of("treasure_fragment", "manual_endurance");
            case BATHROOM, TRIAGE -> List.of("serum", "antidote", "manual_vitality", "medic_helmet");
            case HOUSE, BEDROOM -> List.of("manual_breath", "manual_endurance", "parkour_pants", "arsenal_fragment");
            case MOTORPOOL, HARDWARE -> List.of("gun_parts", "impact_helmet", "manual_strength");
            case CELLAR, STOCKPILE -> List.of("manual_melee", "manual_strength", "combat_pants", "arsenal_fragment");
            default -> List.<String>of();
        };
        return choices.isEmpty() ? null : "apocalypse:" + choices.get(random.nextInt(choices.size()));
    }

    /** Keep the local guarantee, scarce water and cash, other rare finds and the configured stack limit. */
    static void include(List<LootTable.Entry> lot, ApocalypseConfig.Place table, int freeSlots, String find) {
        if (find == null || lot.isEmpty() || lot.stream().anyMatch(e -> e.item().equals(find))) return;
        var rare = new LootTable.Entry(find, 1, 1);
        if (lot.size() < Math.min(freeSlots, table.rollsMax())) {
            lot.add(rare);
            return;
        }
        var local = table.specialties().entries();
        long specialties = lot.stream().filter(local::contains).count();
        for (int i = lot.size() - 1; i >= 0; i--) {
            var old = lot.get(i);
            if (specialties == 1 && local.contains(old)) continue;
            if (old.item().equals("apocalypse:water") || old.item().equals("apocalypse:cash")
                    || ApocalypseConfig.RARE_ITEMS.contains(old.item())) continue;
            lot.set(i, rare);
            return;
        }
    }
}
