package org.duckcatmine.apocalypse.perception;

/** One last-known point, never a live reference to a hidden player. Time comes from the scenario clock. */
public final class HuntMemory<P> {
    public enum State { PATROL, ALERT, PURSUIT }
    private static final long STARTLE_MS = 1_600;
    private P point;
    private long until;
    private long alertUntil;
    private boolean confirmed;

    public void see(P point, long now, long durationMs) {
        this.point = point;
        until = now + durationMs;
        alertUntil = 0;
        confirmed = true;
    }

    /** Infected pounding and screaming may attract idle neighbours, but cannot perpetuate an existing hunt. */
    public boolean hear(P point, long now, long durationMs, boolean refreshActive) {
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
        this.point = point;
        until = now + durationMs;
        alertUntil = heard ? now + STARTLE_MS : 0;
        confirmed = false;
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

    public void clear() { point = null; until = 0; alertUntil = 0; confirmed = false; }
}
