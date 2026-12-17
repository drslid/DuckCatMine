package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.ApartmentCellar.Theme;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class ApartmentCellarTest {
    @Test
    void onlyFullSizeApartmentShellsReceiveTheNewFurniture() {
        for (var kind : Kind.values()) {
            assertEquals(kind == Kind.APARTMENT, ApartmentCellar.supports(
                    new Placement(kind, -1, 0, 15, 15, BlockFace.WEST, 0, Terrain.CITY_Y)));
        }
        assertFalse(ApartmentCellar.supports(new Placement(Kind.APARTMENT, 0, 0, 14, 15, BlockFace.NORTH, 0, 64)));
        assertFalse(ApartmentCellar.supports(new Placement(Kind.APARTMENT, 0, 0, 15, 14, BlockFace.NORTH, 0, 64)));
    }

    @Test
    void rotationDoesNotRerollTheProfessionOrTheOccasionalHiddenStash() {
        var counts = new EnumMap<Theme, Integer>(Theme.class);
        var stashes = new EnumMap<Theme, Integer>(Theme.class);
        for (long seed = -3000; seed < 3000; seed++) {
            var p = new Placement(Kind.APARTMENT, -17, -17, 15, 15, BlockFace.NORTH, seed, 64);
            var theme = ApartmentCellar.theme(p);
            counts.merge(theme, 1, Integer::sum);
            if (ApartmentCellar.extra(p)) stashes.merge(theme, 1, Integer::sum);
            for (var face : List.of(BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST)) {
                var other = new Placement(Kind.APARTMENT, 27, -31, 15, 15, face, seed, 70);
                assertEquals(theme, ApartmentCellar.theme(other));
                assertEquals(ApartmentCellar.extra(p), ApartmentCellar.extra(other));
            }
        }
        for (var theme : Theme.values()) {
            int total = counts.getOrDefault(theme, 0), rare = stashes.getOrDefault(theme, 0);
            assertTrue(total > 1800 && total < 2200, counts::toString);
            assertTrue(rare > total * .16 && rare < total * .24, stashes::toString);
        }
    }

    @Test
    void bothStreetPlansCoverAllVariantsInThePaperAuditIncludingTheSewerExit() {
        for (boolean modern : List.of(false, true)) {
            var city = CityLayout.of(4242, modern);
            var stocks = EnumSet.noneOf(PlaceType.class);
            boolean extra = false;
            assertTrue(ApartmentCellar.supports(city.cell(-3, 0).placements().get(1)));
            for (var cell : List.of(city.cell(-3, 0), city.cell(-2, 2))) {
                for (var p : cell.placements()) if (ApartmentCellar.supports(p)) {
                    stocks.add(ApartmentCellar.theme(p).stock);
                    extra |= ApartmentCellar.extra(p);
                }
            }
            assertEquals(EnumSet.of(PlaceType.HARDWARE, PlaceType.MOTORPOOL, PlaceType.TRIAGE), stocks);
            assertTrue(extra);
        }
    }
}
