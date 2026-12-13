package org.duckcatmine.apocalypse.survival;

/** Scenario time, in milliseconds. Automatic fronts wait for a crew, manual ones can run as a preview. */
final class ColdFront {
    enum Phase { IDLE, WARNING, ACTIVE }
    static final long WARNING_MS = 30_000;
    private Phase phase = Phase.IDLE;
    private long elapsed;
    private long duration;
    private boolean manual;

    Phase phase() { return phase; }

    boolean waiting(boolean automatic, boolean occupied) {
        return phase == Phase.IDLE ? !automatic || !occupied : !manual && !occupied;
    }

    long secondsLeft(boolean automatic, long interval) {
        if (phase == Phase.IDLE && !automatic) return 0;
        long total = switch (phase) {
            case IDLE -> interval;
            case WARNING -> WARNING_MS;
            case ACTIVE -> duration;
        };
        return Math.max(0, total - elapsed + 999) / 1000;
    }

    boolean start(long durationMs, boolean requested) {
        if (phase != Phase.IDLE) return false;
        elapsed = 0;
        duration = durationMs;
        manual = requested;
        phase = Phase.WARNING;
        return true;
    }

    void reset() {
        phase = Phase.IDLE;
        elapsed = 0;
        manual = false;
    }

    void advance(long delta, boolean occupied, boolean automatic, long interval, long durationMs) {
        if (phase == Phase.IDLE && !automatic) elapsed = 0;
        if (waiting(automatic, occupied)) return;
        elapsed += Math.max(0, delta);
        switch (phase) {
            case IDLE -> {
                // Even after a long server stall, always give the full warning.
                if (elapsed >= interval) start(durationMs, false);
            }
            case WARNING -> {
                if (elapsed >= WARNING_MS) {
                    phase = Phase.ACTIVE;
                    elapsed = 0;
                }
            }
            case ACTIVE -> {
                if (elapsed >= duration) reset();
            }
        }
    }

    /** At most one sound per 12 s. Protection immediately silences shivering, even at full exposure. */
    static final class Exposure {
        static final int LIMIT = 45;
        private int seconds;
        private long audibleAt;

        int percent() { return seconds * 100 / LIMIT; }

        boolean sample(long now, boolean sheltered) {
            seconds = Math.clamp(seconds + (sheltered ? -5 : 1), 0, LIMIT);
            if (sheltered || seconds < LIMIT || now < audibleAt) return false;
            audibleAt = now + 12_000;
            return true;
        }
    }
}
