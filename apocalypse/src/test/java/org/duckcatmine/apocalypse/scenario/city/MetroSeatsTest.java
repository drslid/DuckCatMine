package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class MetroSeatsTest {
    @Test void seatFacesTheAisleAndKeepsThePlayersBackOffTheHighHalf() {
        for (var front : List.of(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST)) {
            var origin = new Location(null, -16, 45, 31);
            var at = MetroSeats.anchor(origin, front);
            assertEquals(1, at.getDirection().dot(front.getDirection()), 1e-6);
            assertEquals(.3, at.toVector().subtract(origin.toVector()).subtract(new org.bukkit.util.Vector(.5, 0, .5))
                    .dot(front.getDirection()), 1e-6);
            assertEquals(45.6, at.getY(), 1e-6);
            assertEquals(new Location(null, -16, 45, 31), origin);
        }
    }

    @Test void playersMustApproachFromTheAisleOnTheSameLevel() {
        var step = new Location(null, -168, 45, 31);
        for (var front : List.of(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST)) {
            var centre = step.clone().add(.5, 0, .5);
            var aisle = centre.clone().add(front.getDirection());
            assertTrue(MetroSeats.withinReach(aisle, step, front, 2));
            assertFalse(MetroSeats.withinReach(centre, step, front, 2));
            assertFalse(MetroSeats.withinReach(aisle, step, front.getOppositeFace(), 2));
            assertFalse(MetroSeats.withinReach(aisle.clone().add(0, 1, 0), step, front, 2));
            var thirdRow = aisle.clone().add(front.getDirection().multiply(2));
            assertFalse(MetroSeats.withinReach(thirdRow, step, front, 2));
            assertTrue(MetroSeats.withinReach(thirdRow, step, front, 3));
            assertFalse(MetroSeats.withinReach(thirdRow.add(front.getDirection()), step, front, 3));
        }
    }
}
