package org.duckcatmine.apocalypse.loot;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.junit.jupiter.api.Test;

class SewerLootTest {
    private static final Set<String> GEAR = Set.of("silent_boots", "outfit_scout", "outfit_rescuer",
            "outfit_patrol", "combat_pants", "parkour_pants");

    @Test void eachFullBarrelHasDistinctRarePrizesAndSupplies() {
        var random = new Random(108);
        var sizes = new HashSet<Integer>();
        var gear = new HashSet<String>();
        var skills = new HashSet<Skill>();
        for (int i = 0; i < 1000; i++) {
            boolean bonus = i % 2 == 0;
            var lot = SewerLoot.draw(27, bonus, random);
            sizes.add(lot.size());
            assertEquals(bonus, lot.size() == 13);
            assertTrue(lot.stream().filter(e -> ApocalypseConfig.RARE_ITEMS.contains(e.item())).count() >= 7);
            var ids = new HashSet<String>();
            for (var entry : lot) {
                assertTrue(entry.item().startsWith("apocalypse:"));
                String id = entry.item().substring("apocalypse:".length());
                assertTrue(ids.add(id), id);
                assertTrue(entry.amount() > 0);
                assertFalse(id.startsWith("nexus_") || id.startsWith("speed_boots") || id.contains("turret")
                        || id.startsWith("jetpack"));
                if (Skill.fromManual(id) != null) {
                    skills.add(Skill.fromManual(id));
                    assertEquals(1, entry.amount());
                }
                if (GEAR.contains(id)) gear.add(id);
                if (id.equals("ammo")) assertTrue(entry.amount() >= 32 && entry.amount() <= 48);
            }
            assertEquals(bonus ? 2 : 1, ids.stream().filter(id -> Skill.fromManual(id) != null).count());
            assertEquals(1, ids.stream().filter(GEAR::contains).count());
            assertTrue(ids.contains("shotgun") ^ ids.contains("smg"));
            assertTrue(ids.contains("ammo") && ids.contains("gun_parts"));
            assertTrue(ids.contains("arsenal_fragment") ^ ids.contains("treasure_fragment"));
            assertTrue(ids.stream().anyMatch(Set.of("antidote", "serum", "inhibitor")::contains));
            assertTrue(ids.stream().anyMatch(Set.of("smoke_flare", "snare", "sonic_decoy")::contains));
        }
        assertEquals(Set.of(9, 10, 11, 12, 13), sizes);
        assertEquals(Set.of(Skill.values()), skills);
        assertEquals(GEAR, gear);
    }

    @Test void depositsLimitStockToFreeSlotsWithManualAndGearFirst() {
        for (int seed = 0; seed < 100; seed++) {
            boolean bonus = seed % 2 == 0;
            var full = SewerLoot.draw(27, bonus, new Random(seed));
            assertTrue(full.getFirst().item().startsWith("apocalypse:manual_"));
            assertTrue(GEAR.contains(full.get(1).item().substring("apocalypse:".length())));
            for (int free = 0; free <= 27; free++) {
                assertEquals(full.subList(0, Math.min(full.size(), free)),
                        SewerLoot.draw(free, bonus, new Random(seed)));
            }
        }
    }
}
