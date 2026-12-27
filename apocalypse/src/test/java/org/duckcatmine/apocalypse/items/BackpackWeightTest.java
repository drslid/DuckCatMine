package org.duckcatmine.apocalypse.items;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class BackpackWeightTest {
    @Test void eachBagReducesRemainingSpeedWithoutACap() {
        assertEquals(1, Expedition.speedFactor(0));
        assertEquals(.8, Expedition.speedFactor(1));
        assertEquals(.64, Expedition.speedFactor(2), 1e-12);
        assertEquals(.512, Expedition.speedFactor(3), 1e-12);
        double remaining = 1;
        for (int n = 1; n <= 38; n++) {
            remaining *= .8;
            assertEquals(remaining, Expedition.speedFactor(n), 1e-12);
        }
    }
}
