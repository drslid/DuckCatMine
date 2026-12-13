package org.duckcatmine.apocalypse.spawn;

import org.duckcatmine.apocalypse.scenario.city.ExtractionSites;
import org.duckcatmine.apocalypse.scenario.city.ExtractionSites.Site;

/** A single flight, measured in scenario time. The circle excludes lower floors and overflight. */
record ExtractionWindow(Site site, int epoch, long start) {
    static final int DURATION_MS = 120_000;
    static final int READY_MS = 45_000;

    record Consent(Site site, String run, long until) {
        boolean valid(Site here, String currentRun, long now) {
            return site.equals(here) && run.equals(currentRun) && now < until;
        }
    }

    long remaining(long now) {
        return Math.clamp(start + DURATION_MS - now, 0, DURATION_MS);
    }

    boolean contains(double x, double y, double z) {
        double dx = x - site.x() - 0.5, dz = z - site.z() - 0.5;
        return y >= site.y() - 1 && y <= site.y() + 3
                && dx * dx + dz * dz <= ExtractionSites.RADIUS * ExtractionSites.RADIUS;
    }
}
