package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class BuildingPowerTest {
    @Test void upgradesExtendEveryFloorWithoutCrossingWallsOrBasements() {
        for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (Kind kind : List.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE, Kind.FARMHOUSE, Kind.APARTMENT, Kind.SHOP,
                    Kind.SUPERMARKET, Kind.PHARMACY, Kind.POLICE, Kind.GARAGE, Kind.WAREHOUSE, Kind.CABIN, Kind.LAB)) {
                Placement p = new Placement(kind, -62, -36, kind == Kind.LAB ? 64 : 11,
                        kind == Kind.LAB ? 64 : 15, face, 81, 69);
                var low = BuildingPower.ceilings(p, 0);
                assertEquals(low, BuildingPower.ceilings(p, 1));
                var high = BuildingPower.ceilings(p, 2);
                assertEquals(high, BuildingPower.ceilings(p, 3));
                assertTrue(high.containsAll(low));
                assertEquals(low.size() * 5, high.size());
                assertEquals(kind == Kind.HOUSE_LARGE || kind == Kind.LAB ? 2 : kind == Kind.APARTMENT
                        ? 3 + new java.util.Random(p.seed()).nextInt(3) : 1, low.size());
                for (var lamp : high) {
                    assertTrue(lamp.y() > p.floorY() + 2);
                    assertTrue(lamp.x() > p.minX() && lamp.x() < p.maxX());
                    assertTrue(lamp.z() > p.minZ() && lamp.z() < p.maxZ());
                }
            }
        }
    }

    @Test void nestedPlotsUseTheBuildingRatherThanItsYard() {
        var cabin = new Placement(Kind.CABIN, 0, 0, 11, 11, BlockFace.NORTH, 87, 71);
        var lab = new Placement(Kind.LAB, -200, -58, 64, 64, BlockFace.NORTH, 99, 75);
        for (var p : List.of(cabin, lab)) {
            var face = BuildingPower.envelope(p);
            assertFalse(face.column(0, 2));
            assertTrue(face.column(face.left(), face.front() + 2));
            assertFalse(face.column(face.entry(), face.front()));
            for (var lamp : BuildingPower.ceilings(p, 2)) {
                assertTrue(lamp.x() > p.minX() + face.left() && lamp.x() < p.minX() + face.right());
                assertTrue(lamp.z() > p.minZ() + face.front() && lamp.z() < p.minZ() + face.back());
            }
        }
    }

    @Test void theActualPoliceFacadeStartsThreeBlocksBehindTheCourtyardInEachRotation() {
        for (var front : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            var p = new Placement(Kind.POLICE, -78, 52, 23, 19, front, 92, 81);
            var footprint = BuildingPower.frontage(p);
            assertEquals(p.minX() + (front == BlockFace.WEST ? 3 : 0), footprint.minX());
            assertEquals(p.minZ() + (front == BlockFace.NORTH ? 3 : 0), footprint.minZ());
            assertEquals(p.maxX() - (front == BlockFace.EAST ? 3 : 0), footprint.maxX());
            assertEquals(p.maxZ() - (front == BlockFace.SOUTH ? 3 : 0), footprint.maxZ());
            assertEquals(p.floorY(), footprint.floorY());
        }
    }
}
