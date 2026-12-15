package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class PublicBuildingsTest {
    @Test
    void civicLootNeverReclassifiesAnOldShopContainerOrBlocksItsEntrance() {
        record Spot(int u, int v) {}
        for (int[] size : new int[][]{{12, 12}, {12, 15}, {12, 16}, {13, 15}, {13, 16}}) {
            int w = size[0], d = size[1];
            // The original rear room has two guaranteed containers and one optional barrel.
            var old = new HashSet<>(List.of(new Spot(1, d - 2), new Spot(w - 2, d - 2), new Spot(w - 2, d - 4)));
            for (int v = 6; v < d - 6; v += 3)
                for (int u = 2; u < w - 2; u++) if (u != w / 2) old.add(new Spot(u, v));
            for (var type : List.of(PlaceType.SCHOOL, PlaceType.TOWN_HALL, PlaceType.BANK, PlaceType.CHURCH)) {
                var stock = PublicBuildings.stock(type, w, d);
                var occupied = new HashSet<Spot>();
                assertTrue(stock.stream().anyMatch(s -> s.material() == Material.CHEST));
                assertTrue(stock.stream().anyMatch(s -> s.material() == Material.BARREL));
                for (var s : stock) {
                    var at = new Spot(s.u(), s.v());
                    String location = type + " " + w + "×" + d + " " + at;
                    assertTrue(s.u() > 0 && s.u() < w - 1 && s.v() > 0 && s.v() < d - 1, location);
                    assertFalse(s.u() == w / 2 && s.v() <= 2, location);
                    assertFalse(old.contains(at), location);
                    assertTrue(occupied.add(at), location);
                }
            }
        }
    }
}
