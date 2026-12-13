package org.duckcatmine.apocalypse.perception;

/** One last-known point, never a live reference to a hidden player. Time comes from the scenario clock. */
public final class HuntMemory<P> {
    public enum State { PATROL, ALERT, PURSUIT }
    private static final long STARTLE_MS = 1_600;
    private P point;
    private long until;
    private long alertUntil;
    private long divertedUntil;
    private boolean confirmed;
    // Kept after reaching a point so the same echo cannot restart a search.
    private long evidenceAt = Long.MIN_VALUE;

    public void see(P point, long now, long durationMs) {
        if (diverted(now)) return;
        this.point = point;
        evidenceAt = now;
        until = now + durationMs;
        alertUntil = 0;
        confirmed = true;
    }

    /** A later device wins. Repeated pulses reach newcomers without extending the original deadline. */
    public boolean divert(P point, long now, long expiresAt) {
        if (expiresAt <= now || expiresAt <= divertedUntil) return false;
        this.point = point;
        until = divertedUntil = expiresAt;
        alertUntil = now + STARTLE_MS;
        confirmed = false;
        // After the last beep, do not replay evidence heard before or during this diversion.
        evidenceAt = expiresAt - 1;
        return true;
    }

    public boolean diverted(long now) { return now < divertedUntil; }

    public void cancelDiversion(long now) {
        if (!diverted(now)) return;
        evidenceAt = now - 1;
        clear();
    }

    /** A historical sound expires relative to its emission. Only fresh evidence can redirect this hunt. */
    public boolean followTrace(P point, long emittedAt, long expiresAt, long now) {
        if (emittedAt <= evidenceAt || emittedAt > now || expiresAt <= now) return false;
        // A running engine updates the destination without replaying the startle every second.
        if (now >= until || alertUntil == 0) alertUntil = now + STARTLE_MS;
        this.point = point;
        evidenceAt = emittedAt;
        until = expiresAt;
        confirmed = false;
        return true;
    }

    /** Infected pounding and screaming may attract idle neighbours, but cannot perpetuate an existing hunt. */
    public boolean hear(P point, long now, long durationMs, boolean refreshActive) {
        if (diverted(now)) return false;
        boolean active = goal(now) != null;
        if (active && !refreshActive) return false;
        this.point = point;
        until = now + durationMs;
        alertUntil = now + STARTLE_MS;
        if (!active) confirmed = false;
        return true;
    }

    /** A reported position or a lure is a lead, never visual evidence for a siege. */
    public void investigate(P point, long now, long durationMs, boolean heard) {
        if (diverted(now)) return;
        this.point = point;
        until = now + durationMs;
        alertUntil = heard ? now + STARTLE_MS : 0;
        confirmed = false;
    }

    /** Reaching an empty lead starts one short inspection. Repeated checks cannot postpone departure. */
    public void searched(long now) {
        if (!diverted(now) && goal(now) != null) until = Math.min(until, now + 2_000);
    }

    public State state(long now) {
        if (goal(now) == null) return State.PATROL;
        return now < alertUntil ? State.ALERT : State.PURSUIT;
    }

    public P goal(long now) {
        if (point != null && now >= until) clear();
        return point;
    }

    public boolean confirmed(long now) { return goal(now) != null && confirmed; }

    public void clear() { point = null; until = 0; alertUntil = 0; divertedUntil = 0; confirmed = false; }
}
