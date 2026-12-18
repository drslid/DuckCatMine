package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.*;

import org.duckcatmine.apocalypse.mobs.SpawnDirector.Slots;
import org.duckcatmine.apocalypse.threat.Migration;
import org.junit.jupiter.api.Test;

class MigrationBudgetTest {
    @Test void onlyTheColumnCanConsumeItsReservation() {
        var warning = new Slots(200, 168, 0, Migration.SIZE, false);
        assertEquals(0, warning.free());
        assertEquals(0, warning.forBoss());
        assertEquals(32, warning.forColumn());
        assertEquals(0, new Slots(200, 200, 0, 0, false).free());
        // Six killed, two more have broken off to hunt and are still alive.
        var virtual = new Slots(200, 170, 0, 24, false);
        assertEquals(6, virtual.free());
        assertEquals(virtual.free(), new Slots(200, 194, 0, 0, false).free());
    }

    @Test void accountForPendingGroupsAndBossBeforeAndAfterAsyncHandoff() {
        var preparing = new Slots(200, 160, 7, Migration.SIZE, true);
        assertEquals(0, preparing.free());
        assertEquals(1, preparing.forBoss());
        assertEquals(32, preparing.forColumn());
        var loaded = new Slots(200, 168, 0, Migration.SIZE, false);
        assertEquals(preparing.free(), loaded.free());
        assertEquals(preparing.forColumn(), loaded.forColumn());
        var loweredCap = new Slots(160, 168, 0, Migration.SIZE, false);
        assertEquals(0, loweredCap.free());
        assertEquals(0, loweredCap.forColumn());
        assertEquals(0, loweredCap.forBoss());
    }

    @Test void howlerAndOrdinaryWalkersShareTheArchetypeLimit() {
        var warning = new Slots(200, 60, 0, Migration.SIZE, false);
        assertTrue(warning.walkersFit(40, 8, Migration.SIZE));
        assertFalse(warning.extraWalkerFits(40, 8));
        assertTrue(warning.extraWalkerFits(40, 7));
        assertTrue(warning.extraWalkerFits(0, 60));
        assertFalse(warning.walkersFit(30, 0, Migration.SIZE));
    }

    @Test void eachDistantResonantReservesOneApproachUntilItsRetreat() {
        assertEquals(2, SpawnDirector.groupLimit(false, false, 1));
        assertEquals(1, SpawnDirector.groupLimit(false, false, 2));
        assertEquals(0, SpawnDirector.groupLimit(true, false, 2));
        // Even an empty list of groups must not grant an extra lease to a pending migration.
        assertTrue(SpawnDirector.groupLimit(true, true, 2) < 0);
    }

    @Test void olderApproachesMayFinishButNoNewOneMayConsumeTheHandoffLease() {
        assertEquals(3, SpawnDirector.groupLimit(false, false));
        assertEquals(2, SpawnDirector.groupLimit(false, true));
        assertEquals(2, SpawnDirector.groupLimit(true, false));
        assertEquals(1, SpawnDirector.groupLimit(true, true));
    }
}
