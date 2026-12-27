package org.duckcatmine.apocalypse.scenario;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.logging.Logger;
import org.duckcatmine.apocalypse.persistence.Database;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StreetPlanPersistenceTest {
    @Test void estuaryRevisionsAreExplicit() {
        assertEquals(0, ScenarioService.estuary(null));
        assertEquals(1, ScenarioService.estuary("1"));
        assertEquals(2, ScenarioService.estuary("2"));
        assertEquals(3, ScenarioService.estuary("3"));
        assertEquals(4, ScenarioService.estuary("4"));
        assertEquals(5, ScenarioService.estuary("5"));
        assertEquals(6, ScenarioService.estuary("6"));
        assertThrows(IllegalArgumentException.class, () -> ScenarioService.estuary("7"));
    }
    @Test void onlyACommittedNewCitySwitchesThePlanAcrossRestarts(@TempDir Path dir) {
        Path file = dir.resolve("apocalypse.db");
        Logger logger = Logger.getLogger("test");
        try (Database db = Database.open(file, logger)) {
            db.call(c -> {
                Store.putMeta(c, "world_id", "legacy");
                Store.putMeta(c, "world_origin", "generated");
                Store.putMeta(c, "world_epoch", "7");
                return null;
            });
            assertThrows(PersistenceException.class, () -> db.call(c -> {
                ScenarioService.writeIdentity(c, "aborted", true);
                throw new SQLException("interrupted rebuild");
            }));
        }
        try (Database db = Database.open(file, logger)) {
            assertEquals("legacy", db.call(c -> Store.meta(c, "world_id")));
            assertFalse(ScenarioService.modernStreets(db.call(c -> Store.meta(c, "street_plan"))));
            assertFalse(ScenarioService.expandedVenues(db.call(c -> Store.meta(c, "venue_plan"))));
            db.call(c -> {
                Store.clearTerrain(c);
                ScenarioService.writeIdentity(c, "new", true);
                return null;
            });
        }
        try (Database db = Database.open(file, logger)) {
            assertEquals("new", db.call(c -> Store.meta(c, "world_id")));
            String revision = db.call(c -> Store.meta(c, "street_plan"));
            assertEquals("1", revision);
            assertTrue(ScenarioService.modernStreets(revision));
            assertTrue(ScenarioService.expandedVenues(db.call(c -> Store.meta(c, "venue_plan"))));
        }
    }

    @Test void externalWorldReceivesNoRoadRevisionAndUnknownPlansAreRejected(@TempDir Path dir) {
        try (Database db = Database.open(dir.resolve("apocalypse.db"), Logger.getLogger("test"))) {
            db.call(c -> {
                ScenarioService.writeIdentity(c, "external", false);
                return null;
            });
            assertEquals("bound", db.call(c -> Store.meta(c, "world_origin")));
            assertNull(db.call(c -> Store.meta(c, "street_plan")));
            assertNull(db.call(c -> Store.meta(c, "venue_plan")));
        }
        assertThrows(IllegalArgumentException.class, () -> ScenarioService.modernStreets("2"));
        assertThrows(IllegalArgumentException.class, () -> ScenarioService.expandedVenues("2"));
    }
}
