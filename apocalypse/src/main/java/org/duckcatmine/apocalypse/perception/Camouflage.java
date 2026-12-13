package org.duckcatmine.apocalypse.perception;

/** One posture or one veil, bound to the life and the city in which it was started. */
final class Camouflage {
    static final long PREPARE_MS = 5_000;
    static final long DURATION_MS = 60_000;
    private static final double CONTACT_SQUARED = 3 * 3;

    private final String run;
    private final int epoch;
    private final long since;
    private long until;
    private long nextHint;

    Camouflage(String run, int epoch, long now) {
        this.run = run;
        this.epoch = epoch;
        since = nextHint = now;
    }

    boolean matches(String currentRun, int currentEpoch) {
        return epoch == currentEpoch && run.equals(currentRun);
    }

    boolean preparing() { return until == 0; }

    /** The caller discards the preparation on the first invalid sample or movement event. */
    boolean ready(long now) { return preparing() && now - since >= PREPARE_MS; }

    int hint(long now) {
        if (!preparing() || now < nextHint) return 0;
        nextHint = now + 1000;
        return (int) Math.ceilDiv(since + PREPARE_MS - now, 1000);
    }

    boolean activate(long now) {
        if (!preparing()) return false;
        until = now + DURATION_MS;
        return true;
    }

    long remaining(long now) { return Math.max(0, until - now); }

    static boolean hidesFrom(String kind, double distanceSquared) {
        return ("walker".equals(kind) || "crawler".equals(kind)) && distanceSquared > CONTACT_SQUARED;
    }
}
