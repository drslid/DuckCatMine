package org.duckcatmine.apocalypse.spawn;

import static org.junit.jupiter.api.Assertions.*;

import org.duckcatmine.apocalypse.scenario.city.ExtractionSites.Site;
import org.junit.jupiter.api.Test;

class ExtractionWindowTest {
    private final Site roof = new Site("Héliport", 142, 80, -142);
    private final ExtractionWindow flight = new ExtractionWindow(roof, 3, 10_000);

    @Test
    void exactTwoMinuteWindowDoesNotDependOnTickRate() {
        assertEquals(120_000L, flight.remaining(10_000));
        assertEquals(90_000L, flight.remaining(40_000));
        assertEquals(1L, flight.remaining(129_999));
        assertEquals(0L, flight.remaining(130_000));
        assertEquals(0L, flight.remaining(134_000));
    }

    @Test
    void holdTheCircleOnTheRoofNotOnTheFloorBelow() {
        assertTrue(flight.contains(142.5, 80, -141.5));
        assertTrue(flight.contains(135.5, 81.5, -141.5));
        assertFalse(flight.contains(135.49, 80, -141.5));
        assertFalse(flight.contains(147.5, 80, -146.5));
        assertFalse(flight.contains(142.5, 76, -141.5));
        assertFalse(flight.contains(142.5, 84, -141.5));
    }

    @Test
    void teamConsentExpiresAndCannotBeReusedOnAnotherLifeOrPad() {
        var consent = new ExtractionWindow.Consent(roof, "a", 1000 + ExtractionWindow.READY_MS);
        assertTrue(consent.valid(roof, "a", 45999));
        assertFalse(consent.valid(roof, "a", 46000));
        assertFalse(consent.valid(new Site("Place", 0, 65, 0), "a", 2000));
        assertFalse(consent.valid(roof, "b", 2000));
        assertFalse(consent.valid(roof, null, 2000));
    }
}
