package org.duckcatmine.apocalypse.mobs;

import org.duckcatmine.apocalypse.scenario.city.Terrain;

/** A scaled guardian overlaps adjacent columns. Require room for the whole body under the surface. */
enum MarineHabitat {
    SHALLOWS, DEEP;

    private static final int MIN_DEPTH = 3;
    private static final int DEEP_DEPTH = 8;
    static final int SPAWN_Y = Terrain.WATER_Y - MIN_DEPTH + 1;

    @FunctionalInterface
    interface Column {
        boolean clear(int x, int z, int depth);
    }

    /** Reject a clipped body. A shallow or obstructed bottom only rules out the abyss species. */
    static MarineHabitat pick(int x, int z, boolean abyssRoll, Column water) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (!water.clear(x + dx, z + dz, MIN_DEPTH)) return null;
        return abyssRoll && water.clear(x, z, DEEP_DEPTH) ? DEEP : SHALLOWS;
    }
}
