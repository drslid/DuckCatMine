package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.*;

import net.kyori.adventure.bossbar.BossBar;
import org.junit.jupiter.api.Test;

class JetpackServiceTest {
    private static JetpackService.Reserve reserve(double... amounts) {
        var reserve = new JetpackService.Reserve();
        for (double amount : amounts) reserve.add(amount);
        return reserve;
    }

    @Test void unusableResiduesCannotCombineIntoThrust() {
        var dust = reserve(0, .006, .006, .005);
        assertEquals(new JetpackService.Gauge(true, false, 0), dust.gauge(true));
        assertEquals(0, dust.reading(20).seconds());
        assertEquals(.005, JetpackService.afterThrust(.005));
        // A centilitre now buys one full tick, with a remainder too small for another one.
        assertTrue(JetpackService.usable(.01));
        assertFalse(JetpackService.usable(JetpackService.afterThrust(.01)));
    }

    @Test void reportsTheSameUsableReserveAtRestAndUnderThrust() {
        var cans = reserve(.005, 2.291, 1.662, .5);
        assertEquals(new JetpackService.Gauge(true, false, 4.45), cans.gauge(false));
        assertEquals(new JetpackService.Gauge(true, true, 4.45), cans.gauge(true));
    }

    @Test void aFullCanLastsExactly150SecondsAndShortBurstsAreChargedImmediately() {
        double left = 20;
        for (int tick = 0; tick < 3000; tick++) {
            assertTrue(JetpackService.usable(left));
            left = JetpackService.afterThrust(left);
            if (tick == 2) assertEquals(19.98, left, 1e-10);
        }
        assertEquals(0, left);
        assertFalse(JetpackService.usable(left));
    }

    @Test void barIncludesEmptyCansAndAdaptsToConfiguredCapacity() {
        var full = reserve(20).reading(20);
        assertEquals("Jetpack · 20 / 20 L · 02:30", full.title());
        assertEquals(1f, full.fraction());
        assertEquals(BossBar.Color.GREEN, full.color());
        var half = reserve(0, 7.5, 7.5).reading(10);
        assertEquals("Jetpack · 15 / 30 L · 01:53", half.title());
        assertEquals(.5f, half.fraction());
        assertEquals(BossBar.Color.YELLOW, reserve(4).reading(20).color());
        assertEquals(BossBar.Color.RED, reserve(1).reading(20).color());
        assertEquals("Jetpack · <0,1 / 20 L · 00:01", reserve(.01).reading(20).title());
        assertEquals("Jetpack · 0 / 20 L · À sec", reserve(0).reading(20).title());
        assertEquals("Jetpack · 0 L · Aucun jerrican", reserve().reading(20).title());
        assertEquals(0f, reserve().reading(20).fraction());
    }
}
