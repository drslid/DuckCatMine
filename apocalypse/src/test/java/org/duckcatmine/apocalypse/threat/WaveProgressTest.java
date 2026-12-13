package org.duckcatmine.apocalypse.threat;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.logging.Logger;
import org.duckcatmine.apocalypse.persistence.Database;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WaveProgressTest {
    @Test
    void allTwoHundredWavesGrowEvenForBossesAndMaxPressureNeverSkipsOne() {
        var wave = WaveProgress.START;
        assertEquals(0, wave.wave());
        assertEquals(1, wave.rank());
        for (int i = 1; i <= 200; i++) {
            var tense = wave.pressure(125);
            assertEquals(wave.rank(), tense.rank());
            assertEquals(wave.wave(), tense.wave());
            assertEquals(wave.health(380), tense.health(380));
            var next = tense.next();
            assertEquals(i, next.wave());
            assertEquals(i, next.rank());
            assertEquals(i / 20, next.tier());
            if (i > 1) {
                for (double base : new double[]{14, 20, 200, 380}) {
                    assertTrue(next.health(base) > wave.health(base), "health at wave " + i);
                    assertTrue(next.health(base) <= 1024);
                }
                assertTrue(next.damageMultiplier() > wave.damageMultiplier());
                assertTrue(next.rewardMultiplier() > wave.rewardMultiplier());
            } else {
                assertEquals(20, next.health(20));
                assertEquals(1, next.damageMultiplier());
            }
            wave = next;
        }
        assertEquals(79.7, wave.health(20), .00001);
        assertEquals(1024, wave.health(380), .00001);
        assertEquals(2.194, wave.damageMultiplier(), .00001);
        assertEquals(1.995, wave.rewardMultiplier(), .00001);
        assertEquals(200, wave.next().wave());
        assertEquals(200, wave.next().level());
        assertEquals(201, wave.next().rounds());
        assertEquals(1024, wave.next().health(1024));
    }

    @Test
    void adminChangesAlignBossClockWithoutSkippingFractionalLevels() {
        var wave = WaveProgress.at(49.9);
        assertEquals(49, wave.wave());
        assertEquals(49.99, wave.pressure(5).level(), .00001);
        assertEquals(50, wave.next().rank());
        assertEquals(50, wave.next().rounds());
        assertEquals(200, WaveProgress.at(199.9).next().rank());
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, .9, 200.01})
            assertThrows(IllegalArgumentException.class, () -> WaveProgress.at(invalid));
    }

    @Test
    void oldBossTotalsCannotFastForwardWorldAndRoundSurvivesReopen(@TempDir Path temp) {
        var file = temp.resolve("apocalypse.db");
        try (var db = Database.open(file, Logger.getAnonymousLogger())) {
            assertEquals(WaveProgress.START, db.call(WaveProgress::read));
            db.call(c -> {
                Store.putMeta(c, "threat_level", "NaN");
                Store.putMeta(c, "waves", "broken");
                return null;
            });
            assertEquals(WaveProgress.START, db.call(WaveProgress::read));
            db.call(c -> {
                Store.putMeta(c, "threat_level", "50.0");
                Store.putMeta(c, "waves", "1821");
                return null;
            });
            assertEquals(WaveProgress.at(50), db.call(WaveProgress::read));
            db.call(WaveProgress.at(200).next()::save);
        }
        try (var db = Database.open(file, Logger.getAnonymousLogger())) {
            assertEquals(201, db.call(WaveProgress::read).rounds());
            db.call(c -> { ThreatDirector.resetSaved(c); return null; });
            assertEquals(WaveProgress.START, db.call(WaveProgress::read));
        }
    }

    @Test
    void resetRollsBackTogetherWithLivesOnFailure(@TempDir Path temp) {
        var file = temp.resolve("apocalypse.db");
        try (var db = Database.open(file, Logger.getAnonymousLogger())) {
            db.call(WaveProgress.at(133.2)::save);
            assertThrows(PersistenceException.class, () -> db.call(c -> {
                ThreatDirector.resetSaved(c);
                throw new SQLException("Simulated rollback");
            }));
        }
        try (var db = Database.open(file, Logger.getAnonymousLogger())) {
            assertEquals(WaveProgress.at(133.2), db.call(WaveProgress::read));
        }
    }
}
