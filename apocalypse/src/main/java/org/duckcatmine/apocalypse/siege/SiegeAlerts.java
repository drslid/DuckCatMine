package org.duckcatmine.apocalypse.siege;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Claim;

/** One opening alert per claimed outpost. Consecutive hits, including on adjacent walls, extend the same siege. */
final class SiegeAlerts {
    private static final long QUIET_MS = 60_000;
    private final Map<Claim, Long> lastHit = new HashMap<>();

    Set<UUID> contact(List<Claim> claims, long now, Function<UUID, Set<UUID>> team) {
        Set<UUID> recipients = new LinkedHashSet<>();
        for (Claim claim : claims) {
            Long previous = lastHit.put(claim, now);
            if (previous != null && now - previous < QUIET_MS) continue;
            recipients.add(claim.owner());
            recipients.addAll(team.apply(claim.owner()));
        }
        return recipients;
    }

    void expire(long now) { lastHit.values().removeIf(at -> now - at >= QUIET_MS); }

    void clear() { lastHit.clear(); }
}
