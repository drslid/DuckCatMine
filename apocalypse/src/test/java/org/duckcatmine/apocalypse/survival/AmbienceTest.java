package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AmbienceTest {
    @Test
    void cryDelaysAreIrregularAndNeverUnderTwentyFiveSeconds() {
        Random random = new Random(7);
        Set<Long> distinct = new HashSet<>();
        long longest = 0, shortest = Long.MAX_VALUE, sum = 0;
        for (int n = 0; n < 5000; n++) {
            long delay = AmbienceService.interval(random);
            distinct.add(delay);
            longest = Math.max(longest, delay);
            shortest = Math.min(shortest, delay);
            sum += delay;
        }
        assertTrue(shortest >= 25_000 && longest <= 175_000, "bornes " + shortest + " - " + longest);
        assertTrue(distinct.size() > 4000, "délais variés : " + distinct.size());
        assertTrue(sum / 5000 > 30_000 && sum / 5000 < 70_000, "silences longs en moyenne : " + sum / 5000);
    }
}
