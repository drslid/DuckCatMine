package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.duckcatmine.apocalypse.scenario.city.StructureLibrary.Garage;
import org.junit.jupiter.api.Test;

class EclipseFacadeTest {
    private static final List<BlockFace> FACES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private static Location at(Placement p, int u, int h, int v) {
        var frame = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        return new Location(null, frame.worldX(u, v) + .5, p.floorY() + h + .5, frame.worldZ(u, v) + .5);
    }

    @Test void allFloorsShareTheSameFacadeAndInteriorSightLinesStayClear() {
        for (var face : FACES) {
            var p = new Placement(Kind.APARTMENT, -19, 9, 15, 15, face, 1, 64);
            var panels = EclipseFacade.panels(p, null);
            assertEquals(5, panels.size());
            for (int h = 2; h < Homes.storeys(p.seed()) * 4; h += 4) {
                var eye = at(p, 7, h, 7);
                assertFalse(EclipseWindows.intersects(panels, eye, eye));
                assertFalse(EclipseWindows.intersects(panels, eye, at(p, 1, h, 13)));
                for (int i = -1; i <= 15; i++) {
                    assertTrue(EclipseWindows.intersects(panels, eye, at(p, i, h, -1)));
                    assertTrue(EclipseWindows.intersects(panels, eye, at(p, i, h, 15)));
                    assertTrue(EclipseWindows.intersects(panels, eye, at(p, -1, h, i)));
                    assertTrue(EclipseWindows.intersects(panels, eye, at(p, 15, h, i)));
                }
            }
        }
    }

    @Test void mirroredGaragesAndBalconiesFollowTheActualSetbacks() {
        for (var face : FACES) for (boolean mirror : List.of(true, false)) for (int front : List.of(1, 4)) {
            var p = new Placement(Kind.HOUSE_LARGE, -33, -17, 15, 14, face, 0, 64);
            var panels = EclipseFacade.panels(p, new Garage(mirror, front));
            int wing = mirror ? 3 : 11;
            var garage = at(p, wing, 2, 8);
            assertTrue(EclipseWindows.intersects(panels, garage, at(p, wing, 2, front - 1)));
            assertFalse(EclipseWindows.intersects(panels, garage, at(p, wing, 2, front)));
            assertFalse(EclipseWindows.intersects(panels, garage, at(p, 7, 2, 8)));
            var upstairs = at(p, 7, 7, 8);
            assertEquals(front == 1, EclipseWindows.intersects(panels, upstairs, at(p, wing, 7, 8)));
            assertTrue(EclipseWindows.intersects(panels, upstairs, at(p, wing, 7, 11)));
            assertTrue(EclipseWindows.intersects(panels, upstairs, at(p, 7, 20, 8)));
        }
    }

    @Test void courtyardBetweenShopsIsDarkEvenWhenBothSidesAreIndoors() {
        for (var face : FACES) {
            var p = new Placement(Kind.GAS_STATION, -11, 0, 35, 35, face, 0, 64);
            var panels = EclipseFacade.panels(p, null);
            var eye = at(p, 9, 2, 24);
            assertTrue(EclipseWindows.intersects(panels, eye, at(p, 25, 2, 24)));
            assertFalse(EclipseWindows.intersects(panels, eye, at(p, 11, 2, 32)));
        }
    }

    @Test void customSheltersIgnoreAGapAndLeaveCoveredCorridorsOpen() {
        var panels = EclipseFacade.shelter(0, 70, 0, (x, z) -> Math.abs(x) < 6 && x != 2);
        assertEquals(2, panels.size());
        var eye = new Location(null, .5, 71.5, .5);
        assertFalse(EclipseWindows.intersects(panels, eye, eye.clone().add(4, 0, 0)));
        assertFalse(EclipseWindows.intersects(panels, eye, eye.clone().add(0, 0, 20)));
        assertTrue(EclipseWindows.intersects(panels, eye, eye.clone().add(6, 0, 0)));
    }
}
