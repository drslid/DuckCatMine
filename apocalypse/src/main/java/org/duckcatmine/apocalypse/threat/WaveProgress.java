package org.duckcatmine.apocalypse.threat;

import java.sql.Connection;
import java.sql.SQLException;
import org.duckcatmine.apocalypse.persistence.Store;

/**
 * The integral part is the campaign difficulty. Pressure accumulates only within that rank.
 * Round zero is preparation. After the last wave, only the boss cadence keeps counting.
 */
record WaveProgress(long rounds, double level) {
    static final int LIMIT = 200;
    static final WaveProgress START = new WaveProgress(0, 1);

    WaveProgress {
        if (rounds < 0 || !Double.isFinite(level) || level < 1 || level > LIMIT
                || (int) level != Math.clamp(rounds, 1, LIMIT)) throw new IllegalArgumentException("Invalid wave");
    }

    int wave() { return (int) Math.min(rounds, LIMIT); }
    int rank() { return (int) level; }
    int tier() { return rank() / 20; }
    double healthMultiplier() { return 1 + .015 * (rank() - 1); }
    double damageMultiplier() { return 1 + .006 * (rank() - 1); }
    double rewardMultiplier() { return 1 + .005 * (rank() - 1); }

    /** Spread the available headroom across all waves, even for the Nemesis. */
    double health(double base) {
        return Math.min(base * healthMultiplier(), base + (1024 - base) * (rank() - 1) / (LIMIT - 1));
    }

    WaveProgress pressure(double gain) {
        return new WaveProgress(rounds, Math.min(Math.min(rank() + .99, LIMIT), level + gain));
    }

    WaveProgress next() {
        if (rounds == 0) return new WaveProgress(1, level);
        long next = rounds + 1;
        return new WaveProgress(next, Math.min(next, LIMIT));
    }

    static WaveProgress at(double value) {
        return new WaveProgress((long) value, value);
    }

    static WaveProgress read(Connection c) throws SQLException {
        String stored = Store.meta(c, "threat_level");
        String count = Store.meta(c, "waves");
        double level = 1;
        long rounds = 0;
        try {
            if (stored != null) level = Double.parseDouble(stored);
        } catch (NumberFormatException ignored) {}
        try {
            if (count != null) rounds = Long.parseLong(count);
        } catch (NumberFormatException ignored) {}
        level = Double.isFinite(level) ? Math.clamp(level, 1, LIMIT) : 1;
        // On legacy worlds the lifetime boss counter could already be in the thousands.
        // Honour the saved threat, never jump a world to the final wave on upgrade.
        if (rounds <= 0 && level < 2) return new WaveProgress(0, level);
        if (rounds <= 0 || rounds == Long.MAX_VALUE || Math.min(rounds, LIMIT) != (int) level) return at(level);
        return new WaveProgress(rounds, level);
    }

    Void save(Connection c) throws SQLException {
        Store.putMeta(c, "threat_level", Double.toString(level));
        Store.putMeta(c, "waves", Long.toString(rounds));
        return null;
    }
}
