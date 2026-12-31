package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class ResidentialTapsTest {
    private static final List<BlockFace> FACES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private static boolean tap(Placement p, int u, int h, int v, boolean hook) {
        var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        return ResidentialTaps.matches(p, f.worldX(u, v), p.floorY() + h, f.worldZ(u, v), hook, false);
    }

    @Test void kitchensAndBathroomsOnBothSidesStopBelowTheRoof() {
        for (var front : FACES) {
            var p = new Placement(Kind.APARTMENT, -17, -34, 15, 15, front, 81, 64);
            int roof = 4 * Homes.storeys(p.seed());
            for (int u : new int[]{3, 12}) {
                for (int h = 1; h < roof; h += 4) {
                    assertTrue(tap(p, u, h, 1, true));
                    assertTrue(tap(p, u, h, 12, true));
                    assertFalse(tap(p, u, h, 12, false));
                    assertFalse(tap(p, u, h, 7, false)); // mechanic's tub
                    assertFalse(tap(p, u, h + 1, 1, true));
                }
                assertFalse(tap(p, u, -3, 1, true));
                assertFalse(tap(p, u, roof + 1, 1, true));
            }
        }
    }

    @Test void washbasinsWithoutHooksAreRestrictedToTheSmallHouseAndFarmWashrooms() {
        for (var front : FACES) {
            var small = new Placement(Kind.HOUSE_SMALL, 40, -20, 12, 16, front, 1, 64);
            var tall = new Placement(Kind.HOUSE_LARGE, 40, -20, 12, 16, front, 1, 64);
            var farm = new Placement(Kind.FARM, -960, -784, 44, 44, front, 42, 71);
            assertTrue(tap(small, 10, 1, 1, false));
            assertFalse(tap(small, 10, 1, 1, true));
            assertTrue(tap(tall, 1, 5, 1, true));
            assertFalse(tap(tall, 1, 5, 1, false));
            assertFalse(tap(tall, 7, 1, 4, true)); // coat rack
            assertTrue(tap(farm, 10, 1, 5, false));
            assertFalse(tap(farm, 10, 1, 6, false));
            assertTrue(tap(farm, 4, 1, 7, true));
            assertTrue(tap(tall, 1, 1, 3, true));
            assertTrue(tap(small, 1, 1, 3, true));
            assertFalse(tap(small, 1, 1, 3, false));
            var cabin = new Placement(Kind.CABIN, -2, 15, 11, 11, front, 6, 74);
            assertTrue(tap(cabin, 3, 1, 4, true));
            assertTrue(tap(cabin, 7, 1, 5, true));
            assertFalse(tap(cabin, 3, 2, 4, true));
            assertFalse(tap(new Placement(Kind.SHOP, 40, -20, 12, 16, front, 1, 64), 1, 5, 1, true));
        }
    }

    @Test void previousBathroomPlotsAreOnlyUsedOnTheOldStreetGrid() {
        var old = CityLayout.of(4242, false);
        var modern = CityLayout.of(4242, true);
        for (int i = -10; i <= 10; i++) for (int j = -10; j <= 10; j++) {
            for (var p : old.previousUrbanPlots(i * CityLayout.CELL, j * CityLayout.CELL)) {
                if (p.kind() != Kind.HOUSE_LARGE || p.width() >= 12) continue;
                var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                int x = f.worldX(1, 1), y = p.floorY() + 5, z = f.worldZ(1, 1);
                if (ResidentialTaps.planned(modern, x, y, z, true)) continue;
                assertTrue(ResidentialTaps.planned(old, x, y, z, true));
                assertTrue(modern.previousUrbanPlots(x, z).isEmpty());
                return;
            }
        }
        fail("Aucune salle de bains sur une parcelle V2–V3");
    }
}
