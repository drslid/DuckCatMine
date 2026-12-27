package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.Random;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.ResidentialBeds.Foot;
import org.junit.jupiter.api.Test;

class ResidentialBedsTest {
    @Test void drawCoversTownAndCountrysideWithoutChoosingShopsOrPublicBuildings() {
        var beds = new ResidentialBeds(CityLayout.fresh(4242), 0, 0, 1488);
        var random = new Random(9);
        var quadrants = new boolean[4];
        var kinds = EnumSet.noneOf(Kind.class);
        for (int i = 0; i < 2000; i++) {
            boolean city = i % 2 == 0;
            var p = beds.pick(random, city ? 1 : 0);
            assertNotNull(p);
            kinds.add(p.kind());
            assertEquals(city, CityLayout.urban(p.minX(), p.minZ()));
            assertTrue(p.minX() >= -1488 && p.maxX() <= 1488 && p.minZ() >= -1488 && p.maxZ() <= 1488);
            quadrants[(p.minX() < 0 ? 1 : 0) + (p.minZ() < 0 ? 2 : 0)] = true;
        }
        assertArrayEquals(new boolean[]{true, true, true, true}, quadrants);
        assertTrue(kinds.containsAll(EnumSet.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE, Kind.APARTMENT, Kind.FARM, Kind.CABIN)));
        assertTrue(EnumSet.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE, Kind.APARTMENT, Kind.FARMHOUSE, Kind.FARM, Kind.CABIN).containsAll(kinds));
    }

    @Test void firstArrivalsPreferTheOuterRingOfTheHistoricCity() {
        var beds = new ResidentialBeds(CityLayout.fresh(4242),0,0,1488);
        var random = new Random(421);
        var sides = EnumSet.noneOf(org.bukkit.block.BlockFace.class);
        for (int i=0; i<200; i++) {
            var house = beds.gate(random);
            assertNotNull(house);
            int x = (house.minX()+house.maxX())/2, z = (house.minZ()+house.maxZ())/2;
            assertTrue(Math.max(Math.abs(x),Math.abs(z)) >= CityLayout.CITY_EDGE-CityLayout.CELL);
            sides.add(Math.abs(x)>Math.abs(z)
                    ? x>0 ? org.bukkit.block.BlockFace.EAST : org.bukkit.block.BlockFace.WEST
                    : z>0 ? org.bukkit.block.BlockFace.SOUTH : org.bukkit.block.BlockFace.NORTH);
        }
        assertEquals(4,sides.size());
        assertNull(new ResidentialBeds(CityLayout.fresh(4242),0,0,120).gate(random));
    }

    @Test void narrowBorderFallsBackToTheAvailableResidentialPoolOnly() {
        var layout = CityLayout.fresh(-9);
        var random = new Random(42);
        var beds = new ResidentialBeds(layout, -50, 80, 146);
        for (int i = 0; i < 100; i++) {
            var p = beds.pick(random, 0);
            assertNotNull(p);
            assertTrue(p.minX() >= -196 && p.maxX() <= 96 && p.minZ() >= -66 && p.maxZ() <= 226);
        }
        assertNull(new ResidentialBeds(layout, 0, 0, 2).pick(random, 1));
    }

    @Test void existingCoordinatesStayReadableAndSeparationSpansChunkSeams() {
        var foot = new Foot(-16, 68, 0);
        assertEquals(foot, Foot.decode("-16,68,0"));
        assertEquals("-16,68,0", foot.encode());
        assertNull(Foot.decode(null));
        assertThrows(IllegalArgumentException.class, () -> Foot.decode("1,2"));
        assertThrows(IllegalArgumentException.class, () -> Foot.decode("1,2,3,4"));
        assertTrue(foot.near(new Foot(-17, 72, -1), 40));
        assertFalse(foot.near(new Foot(24, 68, 0), 40));
    }
}
