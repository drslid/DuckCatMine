package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GeneratorStateTest {
    @Test void jerrycanTransfersOnlyWhatFitsIncludingFractions() {
        var tank = GeneratorState.EMPTY.fill(19.75);
        var full = tank.fill(2);
        assertEquals(30_000, full.remainingMs() - tank.remainingMs());
        assertEquals(2_400_000, full.remainingMs());
        assertEquals(full, full.fill(1));
        assertEquals(full, full.burn(-1));
        assertEquals(GeneratorState.EMPTY, GeneratorState.EMPTY.fill(Double.NaN).fill(-1).fill(Double.POSITIVE_INFINITY));
    }

    @Test void respectsManualSwitchAndExactDeadline() {
        var tank = GeneratorState.EMPTY.fill(.5);
        assertTrue(tank.running());
        var paused = tank.burn(59_999).toggle().burn(12_000);
        assertFalse(paused.running());
        assertEquals(1, paused.remainingMs());
        var expired = paused.toggle().burn(1);
        assertEquals(GeneratorState.EMPTY, expired);
        assertEquals(expired, expired.toggle());
        assertEquals(expired, tank.burn(Long.MAX_VALUE));
    }

    @Test void placedDataKeepsLevelsAndSwitchAcrossReload() {
        var tank = GeneratorState.EMPTY.fill(20);
        for (int i = 0; i <= 3; i++) {
            if (i > 0) tank = tank.upgrade(i);
            assertEquals(tank, GeneratorState.decode(tank.encode()));
            assertEquals(tank.toggle(), GeneratorState.decode(tank.toggle().encode()));
            assertEquals(i, tank.burn(GeneratorState.CAPACITY).level());
        }
        assertThrows(IllegalArgumentException.class, () -> GeneratorState.decode(-1));
        assertThrows(IllegalArgumentException.class, () -> GeneratorState.decode(4));
        assertThrows(IllegalArgumentException.class, () -> GeneratorState.EMPTY.upgrade(2));
        assertThrows(IllegalArgumentException.class, () -> GeneratorState.EMPTY.upgrade(1).upgrade(1));
    }
}
