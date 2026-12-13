package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;

import org.duckcatmine.apocalypse.survival.TreasureService.Site;
import org.junit.jupiter.api.Test;

class TreasureSiteTest {
    private final Site cache = new Site(-726, 64, 892);

    @Test void newCachesAcceptOnlyTheirOwnMarker() {
        assertTrue(cache.matches("my-map", "my-map", null, false));
        assertFalse(cache.matches("my-map", "other-map", cache, true));
        assertFalse(cache.matches(null, null, null, true));
        assertFalse(cache.matches("", "", cache, true));
    }

    @Test void anUnmarkedChestIsNotAValidShortcut() {
        assertFalse(cache.matches("map", null, null, true));
        assertFalse(cache.matches("map", null, cache, false));
        assertFalse(new Site(-725, 64, 892).matches("map", null, cache, true));
        assertFalse(new Site(-726, 63, 892).matches("map", null, cache, true));
        assertTrue(cache.matches("map", null, Site.decode(cache.encode()), true));
    }

    @Test void corruptedCoordinatesCannotCreateASecondCache() {
        assertThrows(IllegalArgumentException.class, () -> Site.decode("1,2"));
        assertThrows(IllegalArgumentException.class, () -> Site.decode("1,x,3"));
        assertThrows(IllegalArgumentException.class, () -> Site.decode("1,2,3,4"));
    }
}
