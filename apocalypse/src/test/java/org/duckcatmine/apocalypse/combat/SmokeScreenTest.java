package org.duckcatmine.apocalypse.combat;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SmokeScreenTest {
    private static Location at(double x, double y, double z) {
        return new Location(null, x, y, z);
    }

    @Test void screensTheWholeEyeSegmentEvenWithBothCreaturesOutside() {
        var a = at(-40, -8, 25);
        var b = at(0, 2, 45);
        var center = at(-20, -3, 35);
        assertTrue(SmokeScreen.intersects(a, b, center));
        assertTrue(SmokeScreen.intersects(b, a, center));
        assertFalse(SmokeScreen.intersects(a, b, at(-20, 6, 35)));
    }

    @Test void includesEightBlocksButNeitherAnotherFloorNorTheContinuationOfTheRay() {
        var a = at(-10, 64, 0);
        var b = at(10, 64, 0);
        assertTrue(SmokeScreen.intersects(a, b, at(0, 64, -8)));
        assertFalse(SmokeScreen.intersects(a, b, at(0, 64, -8.001)));
        assertFalse(SmokeScreen.intersects(a, b, at(0, 55, 0)));
        assertTrue(SmokeScreen.intersects(a, b, at(-18, 64, 0)));
        assertFalse(SmokeScreen.intersects(a, b, at(-19, 64, 0)));
        assertFalse(SmokeScreen.intersects(a, b, at(19, 64, 0)));
    }

    @Test void worksAtContactAndForOneHiddenEndpoint() {
        var eye = at(-4, 70, 5);
        var beyond = at(-4, 70, 14);
        assertTrue(SmokeScreen.intersects(eye, eye, eye));
        assertFalse(SmokeScreen.intersects(eye, eye, beyond));
        assertTrue(SmokeScreen.intersects(eye, beyond, eye));
        assertTrue(SmokeScreen.intersects(eye, beyond, beyond));
    }
}
