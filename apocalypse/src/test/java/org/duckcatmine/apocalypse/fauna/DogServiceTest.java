package org.duckcatmine.apocalypse.fauna;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DogServiceTest {
    @Test
    void sensesStalkersAndOnlyCamouflagedSmilersInsideTwentyBlocks() {
        assertTrue(DogService.warning("stalker", 399.999, false, false));
        assertFalse(DogService.warning("stalker", 400, true, true));
        assertFalse(DogService.warning("smiler", 20, false, false));
        assertTrue(DogService.warning("smiler", 20, true, false));
        assertTrue(DogService.warning("smiler", 20, false, true));
        assertFalse(DogService.warning("smiler", 401, true, true));
        assertFalse(DogService.warning("walker", 5, true, true));
    }

    @Test
    void dogLetsOwnerCatchUpBeforeTheVanillaTeleportThreshold() {
        assertFalse(DogTrail.shouldWait(false, 36));
        assertTrue(DogTrail.shouldWait(false, 49));
        assertTrue(DogTrail.shouldWait(true, 36));
        assertFalse(DogTrail.shouldWait(true, 16));
        assertTrue(DogTrail.arrived(4));
        assertFalse(DogTrail.arrived(6));
    }
}
