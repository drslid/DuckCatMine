package org.duckcatmine.apocalypse.siege;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Claim;
import org.junit.jupiter.api.Test;

class SiegeAlertsTest {
    @Test void aContinuousSiegeDoesNotAlertAgainUntilOneMinuteOfQuiet() {
        var alerts = new SiegeAlerts();
        UUID owner = UUID.randomUUID(), ally = UUID.randomUUID();
        var base = List.of(new Claim("zero", 17, 66, 25, owner));
        assertEquals(Set.of(owner, ally), alerts.contact(base, 0, id -> Set.of(owner, ally)));
        for (int i = 1; i <= 4; i++) {
            long now = i * 59_999L;
            alerts.expire(now);
            assertTrue(alerts.contact(base, now, id -> fail("Already alerted")).isEmpty());
        }
        // The teammate left between two distinct sieges.
        assertEquals(Set.of(owner), alerts.contact(base, 4 * 59_999L + 60_000, id -> Set.of()));
    }

    @Test void overlappingClaimsShareOneAlertAndSeparateBasesRemainIndependent() {
        var alerts = new SiegeAlerts();
        UUID owner = UUID.randomUUID(), ally = UUID.randomUUID();
        var first = new Claim("zero", 9, 65, 16, owner);
        var next = new Claim("zero", 9, 65, 2, ally);
        var second = new Claim("zero", 9, 65, 180, owner);
        assertTrue(alerts.contact(List.of(), 0, id -> fail("Unclaimed street")).isEmpty());
        assertEquals(Set.of(owner, ally), alerts.contact(List.of(first, next), 0, id -> Set.of(owner, ally)));
        assertTrue(alerts.contact(List.of(next), 1, id -> fail("Same outpost")).isEmpty());
        assertEquals(Set.of(owner), alerts.contact(List.of(second), 2, id -> Set.of()));
        alerts.clear();
        assertEquals(Set.of(owner), alerts.contact(List.of(first), 3, id -> Set.of()));
    }
}
