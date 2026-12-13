package org.duckcatmine.apocalypse.threat;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.World;
import org.duckcatmine.apocalypse.perception.HuntMemory;

/** One two-minute alert. A stalled server resumes with the current wave, never a backlog. */
final class ExtractionPressure {
    private record Wave(int second, List<String> kinds) {}
    private static final List<Wave> WAVES = List.of(
            new Wave(0, List.of("runner", "runner")),
            new Wave(30, List.of("spitter", "runner")),
            new Wave(55, List.of("spitter", "runner", "runner")),
            new Wave(75, List.of("breaker", "runner", "spitter")),
            new Wave(90, List.of("breaker", "runner", "spitter", "runner")),
            new Wave(105, List.of("breaker", "runner", "spitter", "runner")));

    private final Location beacon;
    private int next;

    ExtractionPressure(Location center) {
        beacon = center.clone();
    }

    List<String> advance(int elapsedSeconds) {
        if (elapsedSeconds >= 120) return List.of();
        List<String> result = List.of();
        while (next < WAVES.size() && WAVES.get(next).second() <= elapsedSeconds) {
            result = WAVES.get(next++).kinds();
        }
        return result;
    }

    /** A siren is evidence of a location only. Diversions and direct sight take precedence. */
    boolean guide(World world, HuntMemory<Location> hunt, long now) {
        if (world != beacon.getWorld() || hunt.diverted(now)) return false;
        hunt.followTrace(beacon.clone(), now, now + 1000, now);
        return true;
    }
}
