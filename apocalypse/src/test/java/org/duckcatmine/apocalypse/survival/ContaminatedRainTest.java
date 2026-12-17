package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.WeatherType;
import org.junit.jupiter.api.Test;

class ContaminatedRainTest {
    @Test
    void boardingAtTheDamageThresholdKeepsTheGaugeAndOnlyClearsTheRidersWeather() {
        var rider = new ContaminatedRain.State(null, 0);
        var outside = new ContaminatedRain.State(null, 0);
        for (var state : new ContaminatedRain.State[]{rider, outside}) {
            assertEquals(WeatherType.DOWNFALL, state.change(null, false));
            for (long now = 1000; now < 15000; now += 1000) state.exposure.sample(now, false);
        }
        assertEquals(WeatherType.CLEAR, rider.change(WeatherType.DOWNFALL, true));
        assertFalse(rider.exposure.sample(15000, true));
        assertEquals(80, rider.exposure.percent());
        assertTrue(outside.exposure.sample(15000, false));
        assertNull(rider.change(WeatherType.CLEAR, true));
        assertEquals(WeatherType.DOWNFALL, rider.change(WeatherType.CLEAR, false));
        assertFalse(rider.exposure.sample(16000, false));
        assertTrue(rider.exposure.sample(18000, false));
    }

    @Test
    void stormCanStartWhileSeatedAndRespectsAnotherWeatherOverride() {
        var rider = new ContaminatedRain.State(WeatherType.DOWNFALL, 0);
        assertEquals(WeatherType.CLEAR, rider.change(WeatherType.DOWNFALL, true));
        assertNull(rider.change(WeatherType.CLEAR, true));
        assertNull(rider.change(null, false));
        assertEquals(WeatherType.DOWNFALL, rider.previous);
    }

    @Test
    void firstHitAfterFifteenSecondsThenEveryFiveSeconds() {
        var exposure = new ContaminatedRain.Exposure(0);
        for (long now = 1000; now < 15000; now += 1000) assertFalse(exposure.sample(now, false));
        assertTrue(exposure.sample(15000, false));
        assertEquals(100, exposure.percent());
        assertFalse(exposure.sample(15000, false));
        assertFalse(exposure.sample(19999, false));
        assertTrue(exposure.sample(20000, false));
    }

    @Test
    void shelterImmediatelyPreventsHarmAndDriesTwiceAsFast() {
        var exposure = new ContaminatedRain.Exposure(0);
        for (long now = 5000; now <= 15000; now += 5000) exposure.sample(now, false);
        assertFalse(exposure.sample(20000, true));
        assertEquals(33, exposure.percent());
        assertFalse(exposure.sample(22500, true));
        assertEquals(0, exposure.percent());
        assertFalse(exposure.sample(23500, false));
        assertEquals(6, exposure.percent());
    }

    @Test
    void longServerStallCannotCauseInstantDamage() {
        var exposure = new ContaminatedRain.Exposure(0);
        assertFalse(exposure.sample(30000, false));
        assertEquals(33, exposure.percent());
    }
}
