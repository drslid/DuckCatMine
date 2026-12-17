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
            assertTrue(IndoorSpawns.eclipseShelter(city, stop.x(), Metro.FLOOR + 1, stop.z(), SKY, SKY), stop.name());
            assertFalse(IndoorSpawns.eclipseShelter(city, stop.x(), Terrain.CITY_Y + 1, stop.z(), SKY, SKY), stop.name());
        }
        for (var line : MetroNetwork.ROUTES) for (var rail : line.tracks())
            assertTrue(IndoorSpawns.eclipseShelter(city, rail.x(), Metro.FLOOR + 1, rail.z(), SKY, SKY));
        assertTrue(IndoorSpawns.eclipseShelter(city, 3, Metro.FLOOR + 1, Metro.Z + 12, SKY, SKY));
        assertFalse(IndoorSpawns.eclipseShelter(null, 3, Metro.FLOOR + 1, Metro.Z + 12, SKY, SKY));
    }

    @Test void narrowBreachInsideARoomDoesNotExposeTheOccupantButAnOpenRoofDoes() {
        var city = CityLayout.of(482131);
        int x = 144, z = -144, y = Terrain.CITY_Y + 1;
        assertEquals("hospital", city.interiorAt(x, y, z).kind());
        assertTrue(IndoorSpawns.eclipseShelter(city, x, y, z, (i, j) -> i != x, SKY));
        assertTrue(IndoorSpawns.eclipseShelter(city, x, y + 4, z, (i, j) -> j != z, SKY));
        assertFalse(IndoorSpawns.eclipseShelter(city, x, y + 15, z, SKY, SKY));
        assertTrue(IndoorSpawns.eclipseShelter(city, x, CityLayout.SUBLEVEL_Y + 1, z, SKY, SKY));
    }

    @Test void aRoofAgainstOneWallIsOutsideButAPlayerBuiltRoomSheltersWithAnOpenDoor() {
        var city = CityLayout.of(482131);
        int x = 24, z = -24, y = Terrain.CITY_Y + 1;
        assertTrue(city.isStreet(x, z));
        BiPredicate<Integer, Integer> roof = (i, j) -> Math.abs(i-x) <= 2 && Math.abs(j-z) <= 2;
        BiPredicate<Integer, Integer> walls = (i, j) -> Math.abs(i-x) == 2 || j == z+2;
        assertFalse(IndoorSpawns.eclipseShelter(city, x, y, z, roof, (i, j) -> i == x-1));
        assertFalse(IndoorSpawns.eclipseShelter(null, x, y, z, roof, SKY));
        assertTrue(IndoorSpawns.eclipseShelter(city, x, y, z, roof, walls));
        assertTrue(IndoorSpawns.eclipseShelter(null, x, y, z, roof, walls));
        assertFalse(IndoorSpawns.eclipseShelter(city, x+3, y, z, roof, walls));
        assertFalse(IndoorSpawns.eclipseShelter(city, x, y, z, SKY, walls));
    }

    @Test void glassOverTheMetroNeverMasksTheStreetAndFirstOpenSteps() {
        var city = CityLayout.of(482131, true);
        var stop = MetroNetwork.M1.getFirst();
        BiPredicate<Integer, Integer> glass = (x, z) -> true;
        for (int step = 0; step < 20; step++) {
            int x = stop.entryX() + step, y = Terrain.CITY_Y - step, z = stop.entryZ();
            for (int feet = y; feet <= y + 1; feet++) {
                assertEquals(step >= 4, IndoorSpawns.eclipseShelter(city, x, feet, z, glass, glass));
                assertEquals(step >= 4, IndoorSpawns.eclipseShelter(city, x, feet, z, SKY, SKY));
            }
        }
    }
}
