package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TowerRuinsTest {
    @Test void actualTowersVaryWithoutCuttingTheLobbyOrCrossingABridge() {
        var city = CityLayout.of(482131);
        Set<Integer> tiers = new HashSet<>(), losses = new HashSet<>(), edges = new HashSet<>();
        for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) {
            for (var p : city.cell(i, j).placements()) {
                if (p.kind() != CityLayout.Kind.APARTMENT) continue;
                assertEquals(15, p.width());
                assertEquals(15, p.depth());
                var ruin = TowerRuins.plan(p.seed());
                assertEquals(ruin, TowerRuins.plan(p.seed()));
                tiers.add(ruin.tiers());
                losses.add(ruin.breachedFloors());
                edges.add(ruin.u(0));
                assertTrue(RoofRoutes.roof(p) - 4 * ruin.breachedFloors() >= p.floorY() + 4);
                for (int tier = 0; tier < ruin.tiers(); tier++) {
                    int span = ruin.span(tier);
                    if (tier > 0) assertTrue(span < ruin.span(tier - 1));
                    assertTrue(Set.of(0, 5, 9, 14).contains(ruin.u(span)));
                    assertTrue(Math.abs(ruin.u(span) - 7) > 1);
                }
            }
        }
        assertEquals(Set.of(0, 14), edges);
        assertEquals(Set.of(0, 1, 2, 3), tiers);
        assertEquals(Set.of(0, 1, 2, 3), losses);
    }
}
