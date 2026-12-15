package org.duckcatmine.apocalypse.scenario;

import static org.junit.jupiter.api.Assertions.*;

import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.junit.jupiter.api.Test;

class BlueMapHookTest {
    @Test
    void updatesOnlyTheManagedGroups() {
        var layout = CityLayout.of(4242);
        String manual = "marker-sets: { custom: {} }\n";
        String result = BlueMapHook.markers(manual, layout);
        assertTrue(result.startsWith(manual));
        assertFalse(result.contains("Refuge"));
        assertEquals(result, BlueMapHook.markers(result, layout));
        for (var place : layout.landmarks()) assertTrue(result.contains(place.label()));
        for (var district : layout.districts()) assertTrue(result.contains(district.label()));
        for (var station : Metro.STATIONS) assertTrue(result.contains("M1 · " + station.name()));
        assertThrows(IllegalArgumentException.class, () -> BlueMapHook.markers(result + "# DuckCatMine markers begin", layout));
    }
}
