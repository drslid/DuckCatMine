package org.duckcatmine.apocalypse.economy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** Outages by district (one city cell): pumps, vending machines and street power stay off until the generator runs again. */
public final class PowerGrid {
    private final Map<Long, Long> offUntil = new HashMap<>();

    public static long district(int x, int z) {
        return ((long) Math.floorDiv(x + CityLayout.CELL / 2, CityLayout.CELL) << 32)
                ^ (Math.floorDiv(z + CityLayout.CELL / 2, CityLayout.CELL) & 0xFFFFFFFFL);
    }

    public boolean isOff(int x, int z, long now) {
        Long until = offUntil.get(district(x, z));
        return until != null && until > now;
    }

    public void cut(long district, long until) {
        offUntil.put(district, until);
    }

    public boolean restore(long district) {
        return offUntil.remove(district) != null;
    }

    /** Districts whose outage ended by itself. */
    public List<Long> expired(long now) {
        List<Long> done = new ArrayList<>();
        offUntil.entrySet().removeIf(entry -> {
            if (entry.getValue() > now) return false;
            done.add(entry.getKey());
            return true;
        });
        return done;
    }

    public int active(long now) {
        return (int) offUntil.values().stream().filter(until -> until > now).count();
    }
}
