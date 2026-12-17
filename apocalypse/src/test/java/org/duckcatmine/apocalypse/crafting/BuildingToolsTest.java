package org.duckcatmine.apocalypse.crafting;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.duckcatmine.apocalypse.crafting.BuildingTools.Corner;
import org.duckcatmine.apocalypse.crafting.BuildingTools.Survey;
import org.junit.jupiter.api.Test;

class BuildingToolsTest {
    private final Corner origin = new Corner(-3, 64, 4, "run", 9, 120_000);

    @Test void dimensionsIncludeBothCornersAndEachWallBlockOnlyOnce() {
        var room = Survey.between(origin, 3, 66, 0);
        assertEquals(new Survey(7, 5, 3), room);
        assertEquals(35, room.floor());
        assertEquals(60, room.walls());
        assertEquals(room, Survey.between(new Corner(3, 66, 0, "run", 9, 0), -3, 64, 4));
        for (int x = 1; x <= 8; x++) for (int z = 1; z <= 8; z++) {
            var perimeter = new HashSet<String>();
            for (int i = 0; i < x; i++) {
                perimeter.add(i + ",0");
                perimeter.add(i + "," + (z - 1));
            }
            for (int i = 0; i < z; i++) {
                perimeter.add("0," + i);
                perimeter.add((x - 1) + "," + i);
            }
            assertEquals(3 * perimeter.size(), new Survey(x, z, 3).walls());
        }
    }

    @Test void noMeasureAcrossLivesRebuildsOrOversizedSelections() {
        assertTrue(origin.valid("run", 9, 119_999));
        assertFalse(origin.valid("run", 9, 120_000));
        assertFalse(origin.valid("new", 9, 0));
        assertFalse(origin.valid("run", 10, 0));
        assertTrue(Survey.between(origin, 60, 127, -59).inRange());
        assertFalse(Survey.between(origin, 61, 64, 4).inRange());
        assertFalse(Survey.between(origin, -3, 128, 4).inRange());
        assertFalse(Survey.between(origin, -3, 64, -60).inRange());
    }
}
