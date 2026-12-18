package org.duckcatmine.apocalypse.survival;

import static org.bukkit.event.entity.EntityDamageEvent.DamageModifier.*;
import static org.junit.jupiter.api.Assertions.*;

import com.google.common.base.Function;
import java.util.EnumMap;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.junit.jupiter.api.Test;

@SuppressWarnings("deprecation")
class IntoxicationTest {
    @Test void onlyTheNativeBarEffectInTheConsumptionTickQualifies() {
        assertTrue(Intoxication.fromBottle(Cause.FOOD, 0, 1200, 0));
        assertTrue(Intoxication.fromBottle(Cause.POTION_DRINK, 0, 1200, 0));
        assertFalse(Intoxication.fromBottle(Cause.PLUGIN, 0, 1200, 0));
        assertFalse(Intoxication.fromBottle(Cause.FOOD, 1, 1200, 0));
        assertFalse(Intoxication.fromBottle(Cause.FOOD, 0, 100, 0));
        assertFalse(Intoxication.fromBottle(Cause.FOOD, 0, 1200, 1));
    }

    @Test void repeatedDrinksShareOneNativeTimerAndCannotProtectAnotherLife() {
        assertTrue(Intoxication.active("a", "a", 1200));
        assertTrue(Intoxication.active("a", "a", 1));
        assertFalse(Intoxication.active("a", "a", 0));
        assertFalse(Intoxication.active("a", "a", -1));
        assertFalse(Intoxication.active("a", "a", 1201));
        assertFalse(Intoxication.active("a", "b", 20));
        assertFalse(Intoxication.active(null, "a", 20));
    }

    private static EntityDamageEvent hit(EnumMap<DamageModifier, Double> amounts) {
        var functions = new EnumMap<DamageModifier, Function<Double, Double>>(DamageModifier.class);
        amounts.forEach((key, value) -> functions.put(key, d -> fail("Recalculated " + key)));
        // No server here. The calibration uses only Paper's damage modifiers.
        return new EntityDamageEvent(null, EntityDamageEvent.DamageCause.ENTITY_ATTACK, null, amounts, functions);
    }

    @Test void halvesHealthAndGoldenHeartLossesAfterArmourWithoutRecalculatingTheHit() {
        for (double absorbed : new double[]{0, 2, 5}) {
            var amounts = new EnumMap<DamageModifier, Double>(DamageModifier.class);
            amounts.put(BASE, 12d);
            amounts.put(ARMOR, -6d);
            amounts.put(MAGIC, -1d);
            amounts.put(ABSORPTION, -absorbed);
            var hit = hit(amounts);
            Intoxication.halve(hit);
            assertEquals((5 - absorbed) / 2, hit.getFinalDamage(), 1e-8);
            assertEquals(-absorbed / 2, hit.getDamage(ABSORPTION), 1e-8);
            assertEquals(12, hit.getDamage());
            assertEquals(-6, hit.getDamage(ARMOR));
        }
    }

    @Test void simpleDamageSourcesNeedNoArmourAndBlockedHitsStayBlocked() {
        for (double amount : new double[]{0, .5, 6, 25}) {
            var amounts = new EnumMap<DamageModifier, Double>(DamageModifier.class);
            amounts.put(BASE, amount);
            var hit = hit(amounts);
            Intoxication.halve(hit);
            assertEquals(amount / 2, hit.getFinalDamage());
        }
    }
}
