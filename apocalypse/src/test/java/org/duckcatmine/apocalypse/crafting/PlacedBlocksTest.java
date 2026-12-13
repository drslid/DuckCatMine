package org.duckcatmine.apocalypse.crafting;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Claim;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Placed;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.junit.jupiter.api.Test;

class PlacedBlocksTest {
    @Test void ownerAndStateSurviveAndMalformedEntriesAreIsolated() {
        var owner = UUID.randomUUID();
        for (String bad : new String[]{null, "", "generator;", "generator;x;0", "generator;" + owner + ";4294967296",
                "generator;" + owner + ";1;2", ";" + owner + ";1"}) assertNull(Placed.decode(bad));
        var generator = new Placed("generator", owner, 19_200_007);
        var board = new Placed("barricade", owner, -1);
        assertEquals(generator, Placed.decode(generator.encode()));
        assertEquals(board, Placed.decode(board.encode()));
    }

    @Test void wholeBuildingAcrossChunksWithoutTheStreetOrTunnels() {
        var site = new InteriorSite("shop", -35, -2, -11, 12, 64);
        var claim = new Claim("ground_zero", -31, 65, 1, UUID.randomUUID(), site, 70);
        assertTrue(claim.contains(-11, 70, 12));
        assertTrue(claim.contains(-35, 64, -2));
        assertFalse(claim.contains(-10, 65, 12));
        assertFalse(claim.contains(-34, 63, 2));
        assertFalse(claim.contains(-34, 71, 2));
        var beacon = new Claim("ground_zero", -31, 65, 1, claim.owner());
        assertTrue(beacon.contains(-43, -30, -11));
        assertFalse(beacon.contains(-44, 65, 1));
    }
}
