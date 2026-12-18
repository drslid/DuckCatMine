package org.duckcatmine.apocalypse.economy;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.FieldGear;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.items.SpeedBoots;
import org.junit.jupiter.api.Test;

class ClothingRackTest {
    @Test void tenIndividualOffersRespectThreatResaleAndVendingExclusives() throws Exception {
        var config = ApocalypseConfig.parse(YamlConfiguration.loadConfiguration(new InputStreamReader(
                getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
        for (int rank : new int[]{1, 49, 50, 99, 100, 149, 150, 199, 200}) {
            var slots = new HashSet<Integer>();
            var ids = new HashSet<String>();
            for (var offer : ClothingRack.catalogue(rank)) {
                assertTrue(offer.slot() >= 9 && offer.slot() < 27 && slots.add(offer.slot()));
                assertTrue(ids.add(offer.id()));
                var gear = FieldGear.byId(offer.id());
                assertTrue(gear == null || !gear.exclusive());
                assertTrue(ResalePrices.scenario(config, offer.id(), 1).payout(1) < offer.price());
            }
            assertEquals(10, ids.size());
            assertTrue(ids.containsAll(ItemRegistry.OUTFITS));
            assertTrue(ids.contains(ItemRegistry.SILENT_BOOTS));
            assertTrue(ids.contains(SpeedBoots.forRank(rank).id()));
        }
        var preview = ClothingRack.catalogue(49);
        var next = ClothingRack.catalogue(50);
        assertEquals(9, preview.stream().filter(next::contains).count());
    }
}
