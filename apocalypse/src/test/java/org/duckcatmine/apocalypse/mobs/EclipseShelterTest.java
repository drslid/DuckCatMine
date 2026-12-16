package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.BiPredicate;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.Terrain;
import org.junit.jupiter.api.Test;

class EclipseShelterTest {
    private static final BiPredicate<Integer, Integer> SKY = (x, z) -> false;

    @Test void platformsTrainsAndTransferAreShelteredEvenBelowAnOpening() {
        var city = CityLayout.of(482131, true);
        for (var stop : MetroNetwork.STOPS) {
            assertTrue(IndoorSpawns.eclipseShelter(city, stop.x(), Metro.FLOOR + 1, stop.z(), SKY), stop.name());
            assertFalse(IndoorSpawns.eclipseShelter(city, stop.x(), Terrain.CITY_Y + 1, stop.z(), SKY), stop.name());
        }
        for (var line : MetroNetwork.ROUTES) for (var rail : line.tracks())
            assertTrue(IndoorSpawns.eclipseShelter(city, rail.x(), Metro.FLOOR + 1, rail.z(), SKY));
        assertTrue(IndoorSpawns.eclipseShelter(city, 3, Metro.FLOOR + 1, Metro.Z + 12, SKY));
        assertFalse(IndoorSpawns.eclipseShelter(null, 3, Metro.FLOOR + 1, Metro.Z + 12, SKY));
    }

    @Test void narrowBreachInsideARoomDoesNotExposeTheOccupantButAnOpenRoofDoes() {
        var city = CityLayout.of(482131);
        int x = 144, z = -144, y = Terrain.CITY_Y + 1;
        assertEquals("hospital", city.interiorAt(x, y, z).kind());
        assertTrue(IndoorSpawns.eclipseShelter(city, x, y, z, (i, j) -> i != x));
        assertTrue(IndoorSpawns.eclipseShelter(city, x, y + 4, z, (i, j) -> j != z));
        assertFalse(IndoorSpawns.eclipseShelter(city, x, y + 15, z, SKY));
        assertTrue(IndoorSpawns.eclipseShelter(city, x, CityLayout.SUBLEVEL_Y + 1, z, SKY));
    }

    @Test void playerBuiltRoofCanChangeWithoutMovingOrRegeneratingTheStreet() {
        var city = CityLayout.of(482131);
        int x = 24, z = -24, y = Terrain.CITY_Y + 1;
        assertTrue(city.isStreet(x, z));
        assertFalse(IndoorSpawns.eclipseShelter(city, x, y, z, (i, j) -> i != x));
        BiPredicate<Integer, Integer> roof = (i, j) -> i == x && j == z;
        assertTrue(IndoorSpawns.eclipseShelter(city, x, y, z, roof));
        assertTrue(IndoorSpawns.eclipseShelter(null, x, y, z, roof));
        assertFalse(IndoorSpawns.eclipseShelter(city, x + 1, y, z, roof));
        assertFalse(IndoorSpawns.eclipseShelter(city, x, y, z, SKY));
    }
}
