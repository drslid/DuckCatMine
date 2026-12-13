package org.duckcatmine.apocalypse.scenario.city;

/** Exact fuel time on the scenario clock. Only a loaded, running generator consumes it. */
record GeneratorState(int level, int remainingMs, boolean running) {
    static final int PER_LITRE = 120_000;
    static final int CAPACITY = 20 * PER_LITRE;
    static final GeneratorState EMPTY = new GeneratorState(0, 0, false);

    GeneratorState {
        if (level < 0 || level > 3 || remainingMs < 0 || remainingMs > CAPACITY || running && remainingMs == 0)
            throw new IllegalArgumentException("État du générateur invalide");
    }

    // PlacedBlocks persists one integer alongside the owner's UUID. Two bits for the tier, one for the switch.
    int encode() { return remainingMs * 8 + (running ? 4 : 0) + level; }

    static GeneratorState decode(int value) {
        return new GeneratorState(value & 3, value >>> 3, (value & 4) != 0);
    }

    GeneratorState burn(long elapsed) {
        if (!running || elapsed <= 0) return this;
        int left = (int) Math.max(0, remainingMs - elapsed);
        return new GeneratorState(level, left, left > 0);
    }

    GeneratorState fill(double litres) {
        if (!Double.isFinite(litres) || litres <= 0) return this;
        int received = (int) Math.min(CAPACITY - remainingMs, Math.floor(litres * PER_LITRE));
        return received == 0 ? this : new GeneratorState(level, remainingMs + received, true);
    }

    GeneratorState toggle() { return new GeneratorState(level, remainingMs, !running && remainingMs > 0); }

    GeneratorState upgrade(int to) {
        if (to != level + 1 || to > 3) throw new IllegalArgumentException("Palier suivant requis");
        return new GeneratorState(to, remainingMs, running);
    }
}
