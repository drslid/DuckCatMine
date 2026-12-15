package org.duckcatmine.apocalypse.threat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.bukkit.Location;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.Streets.Axis;
import org.junit.jupiter.api.Test;

class MigrationTest {
    @Test void historicalCitiesKeepAllAvenuesIncludingTheCityCentre() {
        var city = CityLayout.of(40122, false);
        var routes = Migration.avenues(city);
        assertEquals(4 * (Axis.LENGTH / CityLayout.CELL - 1), routes.size());
        assertEquals(routes, Axis.avenues());
        assertTrue(routes.contains(new Axis(true, -24, 1)));
        assertTrue(routes.contains(new Axis(false, 24, 1)));
        verifyCrossings(city);
    }

    @Test void rebuiltCitiesKeepTheColumnOnContinuousArteriesInBothDirections() {
        var city = CityLayout.of(40122, true);
        var routes = Migration.avenues(city);
        assertTrue(routes.size() < Axis.avenues().size());
        assertTrue(routes.contains(new Axis(true, Metro.Z, 1)));
        assertTrue(routes.contains(new Axis(true, 24, 1)));
        assertTrue(routes.contains(new Axis(false, 24, 1)));
        assertNotSame(routes.getFirst(), Migration.avenues(city).getFirst());
        verifyCrossings(city);
    }

    private void verifyCrossings(CityLayout city) {
        var routes = Migration.avenues(city);
        for (Axis axis : routes) {
            assertTrue(routes.contains(new Axis(axis.alongX(), axis.line(), -axis.direction())));
            assertEquals(2 * CityLayout.CITY_EDGE, Axis.LENGTH);
            for (int step = 0; step <= Axis.LENGTH; step++) {
                for (int lane = -3; lane <= 3; lane++) {
                    int x = axis.x(step, lane), z = axis.z(step, lane);
                    assertEquals(step, axis.travelled(x, z));
                    assertEquals(Math.abs(lane), axis.lateral(x, z));
                    assertTrue(city.isStreet(x, z), () -> "No street at " + x + ", " + z + " on " + axis);
                }
            }
        }
    }

    @Test void choosesNearestRoadWithEnoughApproachDistance() {
        var east = new Axis(true, -24, 1);
        var west = new Axis(true, -24, -1);
        var parallel = new Axis(true, 24, 1);
        assertTrue(Migration.score(east, -100, -23, 110) < Migration.score(parallel, -100, -23, 110));
        assertTrue(Migration.score(east, -100, -23, 110) < Migration.score(west, -100, -23, 110));
        assertEquals(Long.MAX_VALUE, Migration.score(east, -490, -23, 110));
        assertNotEquals(Long.MAX_VALUE, Migration.score(west, -490, -23, 110));
        assertEquals(Long.MAX_VALUE, Migration.score(west, 0, 100, 110));
        assertEquals(Long.MAX_VALUE, Migration.score(east, 700, -23, 110));
    }

    @Test void allWalkersFitInTheRoadAndTheMovingChunkLease() {
        assertEquals(32, Migration.SIZE);
        var occupied = new HashSet<String>();
        for (int i = 0; i < Migration.SIZE; i++) {
            int row = Migration.rankOffset(i), lane = Migration.lane(i);
            assertTrue(Math.abs(row) <= 7 && Math.abs(lane) <= 2);
            assertTrue(occupied.add(row + "/" + lane));
        }
    }

    @Test void faintSoundsCannotAlertOtherRanksOrAnotherFloor() {
        var source = new Location(null, -20.5, 65, 24.5);
        assertTrue(Migration.within(source.clone().add(3, 0, -4), source, 5));
        assertFalse(Migration.within(source.clone().add(3, 1, -4), source, 5));
        assertFalse(Migration.within(source.clone().add(0, -9, 0), source, 5));
        assertFalse(Migration.within(source, source, Double.NaN));
        assertFalse(Migration.within(source, source, 0));
    }
}
