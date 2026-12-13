package org.duckcatmine.apocalypse.mobs;

import static org.duckcatmine.apocalypse.mobs.NemesisAdaptation.classify;
import static org.duckcatmine.apocalypse.persistence.Store.NemesisDamage.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class NemesisAdaptationTest {
    @Test
    void onlyAnExplicitShotCountsAsBulletDamage() {
        assertEquals(BULLET, classify("minecraft:player_attack", true));
        assertNull(classify("minecraft:player_attack", false));
        assertNull(classify("minecraft:arrow", false));
        assertNull(classify("minecraft:fall", false));
        assertNull(classify("custom:player_attack", true));
    }

    @Test
    void explosionAndFireDamageKeepTheirOwnTypeEvenDuringNestedEvents() {
        assertEquals(EXPLOSION, classify("minecraft:player_explosion", true));
        assertEquals(EXPLOSION, classify("minecraft:explosion", false));
        assertEquals(FIRE, classify("minecraft:in_fire", false));
        assertEquals(FIRE, classify("minecraft:on_fire", true));
    }
}
