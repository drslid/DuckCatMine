package org.duckcatmine.apocalypse.items;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class FieldGearTest {
    @Test void storageIdsSelectDistinctEquipmentAndLeaveTheChestAndBootSlotsFree() {
        var expected = Map.of("impact_helmet", Material.LEATHER_HELMET, "medic_helmet", Material.LEATHER_HELMET,
                "parkour_pants", Material.LEATHER_LEGGINGS, "combat_pants", Material.LEATHER_LEGGINGS,
                "nexus_helmet", Material.LEATHER_HELMET, "nexus_pants", Material.LEATHER_LEGGINGS);
        var colors = new HashSet<Integer>();
        assertEquals(expected.size(), FieldGear.values().length);
        for (FieldGear gear : FieldGear.values()) {
            assertSame(gear, FieldGear.byId(gear.id()));
            assertSame(expected.get(gear.id()), gear.material);
            assertNull(SpeedBoots.byId(gear.id()));
            assertTrue(colors.add(gear.dye));
        }
    }

    @Test void ordinaryLeatherAndLookalikeLabelsDoNotGrantAbilities() {
        assertNull(FieldGear.byId(null));
        assertNull(FieldGear.byId("minecraft:leather_helmet"));
        assertNull(FieldGear.byId("minecraft:leather_leggings"));
        assertNull(FieldGear.byId("Casque de secouriste"));
        assertNull(FieldGear.byId("speed_boots"));
    }
}
