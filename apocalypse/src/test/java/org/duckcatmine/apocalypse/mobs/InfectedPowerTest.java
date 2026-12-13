package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class InfectedPowerTest {
    @Test
    void woundedCreaturesKeepTheirFractionAcrossWavesAndAdminRollbacks() {
        double hp = 5, max = 20;
        for (int step = 1; step <= 199; step++) {
            double next = 20 * (1 + step * .015);
            hp = (float) MobService.remainingHealth(hp, max, next);
            max = next;
            assertEquals(.25, hp / max, .00001);
        }
        assertEquals(5, MobService.remainingHealth(hp, max, 20), .0001);
        assertEquals(512, MobService.remainingHealth(190, 380, 1024));
    }

    @Test
    void migratingAnOldWolfNeverResurrectsOrOverhealsIt() {
        assertEquals(0, MobService.remainingHealth(0, 8, 24));
        assertEquals(12, MobService.remainingHealth(4, 8, 24));
        assertEquals(24, MobService.remainingHealth(12, 8, 24));
    }

    @Test
    void extraHeartsHelpAgainstSmilersButNemesisRemainsLethal() {
        assertEquals(11, NemesisService.piercingBlow(false, 11, 40));
        assertEquals(24.134, NemesisService.piercingBlow(false, 11 * 2.194, 40), .00001);
        assertEquals(40, NemesisService.piercingBlow(true, 11, 40));
        assertEquals(100, NemesisService.piercingBlow(true, 100, 40));
    }
}
