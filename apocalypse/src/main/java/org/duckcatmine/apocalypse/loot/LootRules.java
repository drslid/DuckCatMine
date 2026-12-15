package org.duckcatmine.apocalypse.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

public final class LootRules {
    private LootRules() {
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

    /** One guaranteed entry for every eligible kill, plus an independent bonus roll. */
    public static List<LootTable.Entry> roll(LootTable guaranteed, LootTable bonus, double bonusChance, RandomGenerator random) {
        List<LootTable.Entry> drops = new ArrayList<>(2);
        drops.add(guaranteed.pick(random.nextDouble()));
        if (!bonus.isEmpty() && random.nextDouble() < bonusChance) drops.add(bonus.pick(random.nextDouble()));
        return drops;
    }
}
