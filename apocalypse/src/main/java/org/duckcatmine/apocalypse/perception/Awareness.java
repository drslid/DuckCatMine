package org.duckcatmine.apocalypse.perception;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Private, non-directional feedback. No entity, location or identity goes to the HUD. */
public record Awareness(State state, long remainingMs, double fraction, boolean footsteps) {
    public enum State { CALM, HEARD, SEARCHING, SEEN }
    public static final Awareness CALM = new Awareness(State.CALM, 0, 0, false);
    public long seconds() { return Math.ceilDiv(remainingMs, 1000L); }

    /** Attribution only. Navigation must continue to use the original fixed point. */
    public record Source(UUID player, String run, int epoch) {
        public static Source of(DuckCatApocalypse plugin, Player player) {
            if (player == null || !plugin.sessions().isSurvivor(player)) return null;
            String life = plugin.sessions().runOf(player);
            return life == null ? null : new Source(player.getUniqueId(), life, plugin.scenario().epoch());
        }
    }

    /** The last active investigation controls the countdown, even if a closer mob has given up. */
    public static final class Scan {
        private final Source viewer;
        private long remaining;
        private double fraction;
        private boolean heard;

        public Scan(Source viewer) { this.viewer = java.util.Objects.requireNonNull(viewer); }

        void observe(Source source, long left, long lifetime, boolean freshSound) {
            if (left <= 0 || !viewer.equals(source)) return;
            heard |= freshSound;
            remaining = Math.max(remaining, left);
            fraction = Math.max(fraction, Math.min(1, (double) left / Math.max(1, lifetime)));
        }

        public Awareness result(boolean seen, boolean footsteps) {
            if (seen) return new Awareness(State.SEEN, 0, 1, footsteps);
            if (remaining == 0) return footsteps ? new Awareness(State.CALM, 0, 0, true) : CALM;
            return new Awareness(heard ? State.HEARD : State.SEARCHING, remaining, fraction, footsteps);
        }
    }
}
