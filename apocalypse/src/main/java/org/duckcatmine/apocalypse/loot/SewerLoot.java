package org.duckcatmine.apocalypse.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.LootTable.Entry;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;

/** Recovery supplies for verified sewer barrels. Other underground caches keep their own tables. */
final class SewerLoot {
    private static final List<Entry> GEAR = List.of(
            stack("silent_boots", 1), stack("outfit_scout", 1), stack("outfit_rescuer", 1),
            stack("outfit_patrol", 1), stack("combat_pants", 1), stack("parkour_pants", 1));
    private static final List<Entry> MEDICINE = List.of(stack("antidote", 1), stack("serum", 2), stack("inhibitor", 2));
    private static final List<Entry> TACTICS = List.of(stack("sonic_decoy", 1), stack("smoke_flare", 2), stack("snare", 2));
    private static final List<Entry> EXTRAS = List.of(
            stack("rocket", 2), stack("pipe_bomb", 2), stack("ration", 3), stack("syringe", 2),
            stack("spring", 4), stack("propellant", 4), stack("casings", 12), stack("repair_kit", 1));

    private SewerLoot() {}

    static List<Entry> draw(int freeSlots, boolean bonus, RandomGenerator random) {
        if (freeSlots <= 0) return List.of();
        int size = Math.min(freeSlots, bonus ? 13 : random.nextInt(9, 13));
        var skills = new ArrayList<>(List.of(Skill.values()));
        // Keep the most valuable rewards first when player deposits leave only a few slots.
        var lot = List.of(
                stack(skills.remove(random.nextInt(skills.size())).manualId(), 1),
                GEAR.get(random.nextInt(GEAR.size())),
                stack(random.nextBoolean() ? "smg" : "shotgun", 1),
                stack("ammo", random.nextInt(32, 49)),
                stack(random.nextBoolean() ? "arsenal_fragment" : "treasure_fragment", 1),
                MEDICINE.get(random.nextInt(MEDICINE.size())),
                TACTICS.get(random.nextInt(TACTICS.size())),
                stack("gun_parts", random.nextInt(2, 5)),
                stack(random.nextBoolean() ? "bandage" : "stimulant", 2));
        if (size <= lot.size()) return lot.subList(0, size);
        var full = new ArrayList<>(lot);
        var extras = new ArrayList<>(EXTRAS);
        while (full.size() < Math.min(size, 12)) full.add(extras.remove(random.nextInt(extras.size())));
        if (size == 13) full.add(stack(skills.get(random.nextInt(skills.size())).manualId(), 1));
        return full;
    }

    private static Entry stack(String id, int amount) {
        return new Entry(ItemRegistry.NAMESPACE + ":" + id, 1, amount);
    }
}
