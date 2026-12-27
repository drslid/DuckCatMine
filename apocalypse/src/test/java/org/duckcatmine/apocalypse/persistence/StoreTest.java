package org.duckcatmine.apocalypse.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.duckcatmine.apocalypse.persistence.Store.NemesisDamage.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.duckcatmine.apocalypse.death.SlotState;
import org.duckcatmine.apocalypse.journal.OpState;
import org.duckcatmine.apocalypse.journal.OpType;
import org.duckcatmine.apocalypse.journal.PlayerOp;
import org.duckcatmine.apocalypse.journal.RecoveryPlanner;
import org.duckcatmine.apocalypse.survival.RadioMission;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoreTest {
    private static final Logger LOG = Logger.getLogger("test");

    @TempDir
    Path dir;
    private Database db;
    private final UUID alex = UUID.randomUUID();

    @Test void onlyRolledBackFirstEntriesCanRetryTheStreetArrival() {
        db.call(c -> {
            Store.ensurePlayer(c, alex, "Alex", 0);
            for (int attempt = 1; attempt <= 3; attempt++) {
                assertTrue(Store.firstArrival(c, alex));
                long seq = Store.nextSeq(c, alex);
                Store.insertOp(c, alex, seq, OpType.ENTER, null, attempt);
                Store.createRun(c, alex, "attempt" + attempt, "ground_zero", attempt);
                assertFalse(Store.firstArrival(c, alex));
                Store.setOpState(c, alex, seq, attempt < 3 ? OpState.ROLLED_BACK : OpState.DONE);
            }
            assertFalse(Store.firstArrival(c, alex));
            return null;
        });
    }

    @Test void anInterruptedIntroNeverMovesASurvivorBackToTheStreet() {
        db.call(c -> {
            assertTrue(Store.firstArrival(c,alex));
            Store.ensurePlayer(c,alex,"Alex",0);
            assertTrue(Store.firstArrival(c,alex));
            Store.createRun(c,alex,"first","ground_zero",1);
            assertFalse(Store.introSeen(c,alex));
            assertFalse(Store.firstArrival(c,alex));
            Store.setIntroSeen(c,alex);
            assertFalse(Store.firstArrival(c,alex));
            return null;
        });
    }

    @BeforeEach
    void open() {
        db = Database.open(dir.resolve("apocalypse.db"), LOG);
    }

    @AfterEach
    void close() {
        db.close();
    }

    @Test void removingADestroyedBedIsScopedToTheExpectedAddressAndSurvivesRestart() {
        var other = UUID.randomUUID();
        db.call(c -> {
            Store.putMeta(c, "bed:" + alex, "-1,66,2");
            Store.putMeta(c, "bed:" + other, "-1,66,2");
            Store.forgetBed(c, alex, "7,64,3");
            assertEquals("-1,66,2", Store.meta(c, "bed:" + alex));
            Store.forgetBed(c, alex, "-1,66,2");
            return null;
        });
        db.close();
        open();
        assertNull(db.call(c -> Store.meta(c, "bed:" + alex)));
        assertEquals("-1,66,2", db.call(c -> Store.meta(c, "bed:" + other)));
    }

    @Test void terrainResetForgetsOnlyReferencesToTheArchivedDimension() {
        String run = life();
        db.call(c -> {
            var retired = List.of("site:bunker-0", "bed:" + alex, "treasure:test", "survivors");
            var kept = List.of("world_origin", "world_epoch", "clock_ms", "pvp", "radio:" + alex);
            for (var key : retired) Store.putMeta(c, key, "old");
            for (var key : kept) Store.putMeta(c, key, "keep");
            Store.clearTerrain(c);
            for (var key : retired) assertNull(Store.meta(c, key));
            for (var key : kept) assertEquals("keep", Store.meta(c, key));
            return null;
        });
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
    }

    private String life() {
        String run = UUID.randomUUID().toString();
        db.call(c -> {
            Store.ensurePlayer(c, alex, "Alex", 0);
            Store.createRun(c, alex, run, "ground_zero", 1_000);
            return null;
        });
        return run;
    }

    @Test void aRedeemedLegacyManualStaysIneligibleAfterRestartAndDeath() {
        String run = life();
        UUID book = UUID.randomUUID();
        var learned = new Store.StudiedRank("vitality", 1);
        assertTrue(db.call(Store::redeemedManuals).isEmpty());
        db.call(c -> {
            Store.addPoints(c, run, alex, 157);
            assertFalse(Store.study(c, UUID.randomUUID(), run, book, learned, "vitality=1"));
            assertTrue(Store.study(c, alex, run, book, learned, "vitality=1"));
            assertFalse(Store.study(c, alex, run, UUID.randomUUID(), learned, "vitality=2"));
            return null;
        });
        db.close();
        open();
        db.call(c -> {
            assertFalse(Store.study(c, alex, run, book, new Store.StudiedRank("vitality", 2), "vitality=2"));
            assertEquals("vitality=1", Store.progress(c, run).skills());
            assertEquals(157, Store.progress(c, run).points());
            assertEquals(157, Store.career(c, alex).careerPoints());
            assertEquals(List.of(learned), Store.studiedRanks(c, run));
            assertEquals(java.util.Set.of(book.toString()), Store.redeemedManuals(c));
            return null;
        });
        die(run, "manual-test");
        String next = life();
        db.call(c -> {
            assertFalse(Store.study(c, alex, run, UUID.randomUUID(), new Store.StudiedRank("breath", 1), "breath=1"));
            assertFalse(Store.study(c, alex, next, book, learned, "vitality=1"));
            assertTrue(Store.studiedRanks(c, next).isEmpty());
            assertTrue(Store.redeemedManuals(c).contains(book.toString()));
            assertTrue(Store.study(c, alex, next, UUID.randomUUID(), learned, "vitality=1"));
            return null;
        });
    }

    private void die(String run, String deathId) {
        db.call(c -> {
            Store.insertDeath(c, new Store.DeathRow(deathId, alex, run, "TEST", "ground_zero", 1, 65, 2, 5_000, null));
            Store.endRun(c, run, 5_000, deathId);
            return null;
        });
    }

    private long prepareRescue(String run) {
        return db.call(c -> {
            Store.putProfile(c, alex, "CLASSIC", null, new byte[]{8}, 100, Store.nextSeq(c, alex));
            long seq = Store.nextSeq(c, alex);
            Store.insertOp(c, alex, seq, OpType.LEAVE, Store.EXTRACTION, 200);
            Store.putLivingSurvivorProfile(c, alex, run, new byte[]{4}, 200, seq);
            return seq;
        });
    }

    @Test
    void confirmedRescueIsPaidOnceAcrossRestartsAndPlansSurviveDeath() {
        String run = life();
        long first = prepareRescue(run);
        db.close();
        open();
        db.call(c -> {
            var pending = Store.pendingOps(c, alex).getFirst();
            assertTrue(Store.pendingExtraction(c));
            assertEquals(RecoveryPlanner.Action.CONFIRM, RecoveryPlanner.decide(pending, first));
            assertEquals(1, Store.confirmExtraction(c, alex, first));
            assertFalse(Store.pendingExtraction(c));
            assertEquals(0, Store.confirmExtraction(c, alex, first));
            assertTrue(Store.pendingOps(c, alex).isEmpty());
            assertEquals(150, Store.progress(c, run).points());
            assertEquals(150, Store.career(c, alex).careerPoints());
            assertArrayEquals(new byte[]{4}, Store.profile(c, alex, "APOCALYPSE"));
            assertNull(Store.profile(c, alex, "CLASSIC"));
            return null;
        });
        long second = prepareRescue(run);
        assertEquals(2, db.<Integer>call(c -> Store.confirmExtraction(c, alex, second)));
        assertEquals(300, db.call(c -> Store.progress(c, run)).points());
        die(run, "after-rescue");
        String next = life();
        assertEquals(2, db.<Integer>call(c -> Store.extractionCount(c, alex)));
        assertEquals(0, db.call(c -> Store.progress(c, next)).points());
        assertEquals(300, db.call(c -> Store.career(c, alex)).careerPoints());
    }

    @Test
    void directFlightKeepsClassicInventoryAndPaysOnlyOnceAfterRecovery() {
        String run = life();
        long seq = prepareRescue(run);
        db.close();
        open();
        assertThrows(PersistenceException.class, () -> db.call(c -> Store.confirmExtraction(c, alex, seq, "other-life")));
        db.call(c -> {
            assertTrue(Store.pendingExtraction(c));
            assertEquals(RecoveryPlanner.Action.CONFIRM, RecoveryPlanner.decide(Store.pendingOps(c, alex).getFirst(), seq));
            assertEquals(1, Store.confirmExtraction(c, alex, seq, run));
            assertFalse(Store.pendingExtraction(c));
            assertNull(Store.profile(c, alex, "APOCALYPSE"));
            assertArrayEquals(new byte[]{8}, Store.profile(c, alex, "CLASSIC"));
            return null;
        });
        db.close();
        open();
        db.call(c -> {
            assertEquals(0, Store.confirmExtraction(c, alex, seq, run));
            assertEquals(0, Store.confirmExtraction(c, alex, seq));
            assertEquals(run, Store.player(c, alex).currentRun());
            assertEquals(1, Store.extractionCount(c, alex));
            assertEquals(150, Store.progress(c, run).points());
            assertEquals(150, Store.career(c, alex).careerPoints());
            assertArrayEquals(new byte[]{8}, Store.profile(c, alex, "CLASSIC"));
            return null;
        });
    }

    @Test
    void failedTeleportOrOrdinaryExitCannotAwardPoints() {
        String run = life();
        long seq = prepareRescue(run);
        db.call(c -> {
            var pending = Store.pendingOps(c, alex).getFirst();
            assertTrue(Store.pendingExtraction(c));
            assertEquals(RecoveryPlanner.Action.ROLL_BACK, RecoveryPlanner.decide(pending, seq - 1));
            Store.deleteProfileWrittenBy(c, alex, "APOCALYPSE", seq);
            Store.setOpState(c, alex, seq, OpState.ROLLED_BACK);
            assertEquals(0, Store.confirmExtraction(c, alex, seq, run));
            assertEquals(0, Store.confirmExtraction(c, alex, seq));
            Store.insertOp(c, alex, seq + 1, OpType.LEAVE, null, 300);
            assertEquals(0, Store.confirmExtraction(c, alex, seq + 1));
            assertEquals(0, Store.progress(c, run).points());
            assertEquals(0, Store.extractionCount(c, alex));
            assertArrayEquals(new byte[]{8}, Store.profile(c, alex, "CLASSIC"));
            return null;
        });
    }

    @Test
    void staleOpCannotConsumeANewerProfileOrCloseItsJournalEntry() {
        String run = life();
        long seq = prepareRescue(run);
        db.call(c -> {
            Store.putLivingSurvivorProfile(c, alex, run, new byte[]{9}, 300, seq + 1);
            return null;
        });
        assertThrows(PersistenceException.class, () -> db.call(c -> Store.confirmExtraction(c, alex, seq)));
        assertEquals(seq, db.call(c -> Store.pendingOps(c, alex)).getFirst().seq());
        assertEquals(0, db.call(c -> Store.progress(c, run)).points());
        assertArrayEquals(new byte[]{9}, db.call(c -> Store.profile(c, alex, "APOCALYPSE")));
    }

    @Test
    void existingCareersStartWithNoPlans() {
        String run = life();
        db.call(c -> {
            try (var s = c.createStatement()) { s.execute("ALTER TABLE players DROP COLUMN extractions"); }
            return null;
        });
        db.close();
        open();
        assertEquals(0, db.<Integer>call(c -> Store.extractionCount(c, alex)));
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
    }

    @Test
    void migrationRunsOnceAndReopens() {
        db.close();
        db = Database.open(dir.resolve("apocalypse.db"), LOG);
        assertEquals(Integer.toString(Schema.VERSION), db.call(c -> Store.meta(c, "schema_version")));
    }

    @Test
    void nemesisLearnsTheLargestTotalFromAnUpgradedCityAndRemembersAcrossRestart() {
        String run = life();
        db.call(c -> {
            try (var s = c.createStatement()) {
                s.execute("DROP TABLE nemesis_damage");
            }
            return null;
        });
        db.close();
        open();
        assertNull(db.call(c -> Store.nemesisResistance(c, 1)));
        UUID boss = UUID.randomUUID();
        db.submit(c -> {
            Store.addNemesisDamage(c, 1, boss, BULLET, 5.25);
            Store.addNemesisDamage(c, 1, boss, EXPLOSION, 10.4);
            Store.addNemesisDamage(c, 1, boss, FIRE, 10);
            Store.addNemesisDamage(c, 1, boss, BULLET, 5.25);
            return null;
        });
        assertEquals(BULLET, db.call(c -> Store.nemesisResistance(c, 1)));
        db.close();
        open();
        assertEquals(BULLET, db.call(c -> Store.nemesisResistance(c, 1)));
        assertNull(db.call(c -> Store.nemesisResistance(c, 2)));
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
    }

    @Test
    void bindingAnotherWorldInTheSameGenerationClearsOnlyTheBossHistory() {
        String run = life();
        db.call(c -> {
            Store.addNemesisDamage(c, 0, UUID.randomUUID(), FIRE, 15);
            Store.clearNemesisDamage(c);
            return null;
        });
        assertNull(db.call(c -> Store.nemesisResistance(c, 0)));
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
    }

    @Test
    void nemesisOnlyReplacesItsHistoryOnceTheNewEncounterTakesRealDamage() {
        UUID first = UUID.randomUUID(), next = UUID.randomUUID();
        db.call(c -> {
            Store.addNemesisDamage(c, 1, first, FIRE, 100);
            Store.addNemesisDamage(c, 1, next, EXPLOSION, 0);
            Store.addNemesisDamage(c, 1, next, EXPLOSION, -5);
            Store.addNemesisDamage(c, 1, next, EXPLOSION, Double.NaN);
            Store.addNemesisDamage(c, 1, next, null, 50);
            return null;
        });
        assertEquals(FIRE, db.call(c -> Store.nemesisResistance(c, 1)));
        db.call(c -> {
            Store.addNemesisDamage(c, 1, next, FIRE, 3.25);
            Store.addNemesisDamage(c, 1, next, EXPLOSION, 3.25);
            return null;
        });
        assertEquals(EXPLOSION, db.call(c -> Store.nemesisResistance(c, 1)));
    }

    @Test
    void resonantsKeepIndividualPositionsAndInjuriesAcrossUpgradeAndRestart() {
        String run = life();
        db.call(c -> {
            try (var s = c.createStatement()) {
                s.execute("DROP TABLE resonants");
            }
            return null;
        });
        db.close();
        open();
        assertTrue(db.call(c -> Store.resonants(c, 9)).isEmpty());
        var first = new Store.Resonant("alpha", -16.5, 65, 17.5, 110);
        var second = new Store.Resonant("beta", 50.25, 70, -34, 96.5);
        var wounded = new Store.Resonant(first.id(), -11, 45.5, 19.75, 4.25);
        db.call(c -> {
            Store.saveResonant(c, 9, first);
            Store.saveResonant(c, 9, second);
            Store.saveResonant(c, 9, wounded);
            return null;
        });
        db.close();
        open();
        assertEquals(List.of(wounded, second), db.call(c -> Store.resonants(c, 9)));
        assertTrue(db.call(c -> Store.resonants(c, 10)).isEmpty());
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
    }

    @Test
    void aRepeatedKillOnlyRemovesOneHunterFromItsOwnGeneration() {
        var first = new Store.Resonant("alpha", 1, 64, 2, 100);
        var second = new Store.Resonant("beta", 1, 64, 2, 100);
        db.call(c -> {
            Store.saveResonant(c, 7, first);
            Store.saveResonant(c, 8, first);
            Store.saveResonant(c, 8, second);
            Store.killResonant(c, 8, first.id());
            Store.killResonant(c, 8, first.id());
            return null;
        });
        db.close();
        open();
        assertEquals(List.of(first), db.call(c -> Store.resonants(c, 7)));
        assertEquals(List.of(second), db.call(c -> Store.resonants(c, 8)));
        db.call(c -> {
            Store.clearTerrain(c);
            return null;
        });
        assertTrue(db.call(c -> Store.resonants(c, 7)).isEmpty());
        assertTrue(db.call(c -> Store.resonants(c, 8)).isEmpty());
    }

    @Test
    void onlyLivingHuntersWithFiniteCoordinatesCanBeSaved() {
        for (double health : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> new Store.Resonant("alpha", 0, 64, 0, health));
        assertThrows(IllegalArgumentException.class, () -> new Store.Resonant("alpha", Double.NaN, 64, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new Store.Resonant("", 0, 64, 0, 1));
    }

    @Test
    void siegeDamageMigratesAnOlderCityAndPersistsTheLatestStage() {
        String run = life();
        db.call(c -> {
            try (var s = c.createStatement()) {
                s.execute("DROP TABLE siege_damage");
            }
            return null;
        });
        db.close();
        open();
        assertTrue(db.call(c -> Store.siegeDamage(c, "city", 1)).isEmpty());
        String original = "minecraft:quartz_pillar[axis=x]";
        var crack = new Store.SiegeDamage("city", 1, -57, 64, 13, original, "minecraft:cracked_stone_bricks", 5.25, 16.5);
        var breach = new Store.SiegeDamage("city", 1, -57, 64, 13, original, "minecraft:air", 16.5, 16.5);
        db.call(c -> {
            Store.putSiegeDamage(c, crack);
            return null;
        });
        assertEquals(List.of(crack), db.call(c -> Store.siegeDamage(c, "city", 1)));
        db.call(c -> {
            Store.putSiegeDamage(c, breach);
            return null;
        });
        db.close();
        open();
        assertEquals(List.of(breach), db.call(c -> Store.siegeDamage(c, "city", 1)));
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
    }

    @Test
    void siegeRepairsAreScopedToOneBlockInOneWorldGeneration() {
        var target = new Store.SiegeDamage("city", 2, 15, 70, -16, "minecraft:glass", "minecraft:air", 4, 4);
        var above = new Store.SiegeDamage("city", 2, 15, 71, -16, "minecraft:glass", "minecraft:air", 4, 4);
        var older = new Store.SiegeDamage("city", 1, 15, 70, -16, "minecraft:bricks", "minecraft:air", 8, 8);
        var other = new Store.SiegeDamage("other", 2, 15, 70, -16, "minecraft:bricks", "minecraft:air", 8, 8);
        db.call(c -> {
            for (var row : List.of(above, target, older, other)) Store.putSiegeDamage(c, row);
            return null;
        });
        assertEquals(List.of(target, above), db.call(c -> Store.siegeDamage(c, "city", 2)));
        db.call(c -> {
            Store.removeSiegeDamage(c, target);
            return null;
        });
        assertEquals(List.of(above), db.call(c -> Store.siegeDamage(c, "city", 2)));
        assertEquals(List.of(older), db.call(c -> Store.siegeDamage(c, "city", 1)));
        assertEquals(List.of(other), db.call(c -> Store.siegeDamage(c, "other", 2)));
        db.call(c -> {
            Store.clearSiegeDamage(c);
            return null;
        });
        assertTrue(db.call(c -> Store.siegeDamage(c, "city", 2)).isEmpty());
        assertTrue(db.call(c -> Store.siegeDamage(c, "city", 1)).isEmpty());
        assertTrue(db.call(c -> Store.siegeDamage(c, "other", 2)).isEmpty());
    }

    @Test
    void additiveColumnsMarkExistingPlayersAsIntroducedOnce() throws Exception {
        String run = life();
        db.close();
        try (java.sql.Connection c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("apocalypse.db"));
             java.sql.Statement s = c.createStatement()) {
            s.execute("ALTER TABLE players DROP COLUMN intro_seen");
            s.execute("ALTER TABLE runs DROP COLUMN points");
        }
        db = Database.open(dir.resolve("apocalypse.db"), LOG);
        boolean introduced = db.call(c -> Store.introSeen(c, alex));
        assertTrue(introduced, "a survivor who already played does not get the introduction");
        UUID newcomer = UUID.randomUUID();
        db.call(c -> {
            Store.ensurePlayer(c, newcomer, "Nouveau", 0);
            return null;
        });
        boolean newcomerIntroduced = db.call(c -> Store.introSeen(c, newcomer));
        assertFalse(newcomerIntroduced);
        assertEquals(0, db.call(c -> Store.progress(c, run)).points());
    }

    @Test
    void pointsAndSkillsBelongToALivingLife() {
        String run = life();
        db.call(c -> {
            Store.addPoints(c, run, alex, 40);
            Store.addPoints(c, run, alex, 25);
            return null;
        });
        boolean upgraded = db.call(c -> Store.setSkills(c, run, "melee=1"));
        assertTrue(upgraded);
        Store.Progress progress = db.call(c -> Store.progress(c, run));
        assertEquals(65, progress.points());
        assertEquals("melee=1", progress.skills());
        die(run, "death-points");
        db.call(c -> {
            Store.addPoints(c, run, alex, 100);
            return null;
        });
        boolean upgradedAfterDeath = db.call(c -> Store.setSkills(c, run, "melee=3"));
        assertFalse(upgradedAfterDeath, "a dead life cannot be upgraded");
        assertEquals(65, db.call(c -> Store.progress(c, run)).points(), "points never reach a dead life");
        assertEquals(65, db.call(c -> Store.career(c, alex)).careerPoints());
        String next = life();
        assertEquals(0, db.call(c -> Store.progress(c, next)).points(), "a new life starts from zero");
    }

    private boolean capture(String run, UUID player, int step) {
        return db.call(c -> RadioMission.record(c, player, run, step));
    }

    @Test
    void radioResumesAfterRestartAndRewardsTheRightSurvivorOnlyOnce() {
        String run = life();
        assertFalse(capture(run, UUID.randomUUID(), 0));
        assertFalse(capture(run, alex, 2));
        assertTrue(capture(run, alex, 0));
        assertFalse(capture(run, alex, 0));
        db.close();
        db = Database.open(dir.resolve("apocalypse.db"), LOG);
        assertEquals(1, db.<Integer>call(c -> RadioMission.read(c, run)));
        assertTrue(capture(run, alex, 1));
        assertTrue(capture(run, alex, 2));
        assertEquals(0, db.call(c -> Store.progress(c, run)).points());
        assertTrue(capture(run, alex, 3));
        assertFalse(capture(run, alex, 3));
        assertFalse(capture(run, alex, 4));
        assertEquals(RadioMission.REWARD, db.call(c -> Store.progress(c, run)).points());
        assertEquals(RadioMission.REWARD, db.call(c -> Store.career(c, alex)).careerPoints());
    }

    @Test
    void radioCannotCarryAnUnfinishedRecordingIntoANewLife() {
        String previous = life();
        assertTrue(capture(previous, alex, 0));
        die(previous, "radio-death");
        assertFalse(capture(previous, alex, 1));
        String next = life();
        assertFalse(capture(next, alex, 1));
        assertTrue(capture(next, alex, 0));
        assertEquals(0, db.call(c -> Store.career(c, alex)).careerPoints());
    }

    @Test
    void radioFinaleAndRewardAreCommittedTogether() {
        String run = life();
        for (int step = 0; step < 3; step++) assertTrue(capture(run, alex, step));
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            assertTrue(RadioMission.record(c, alex, run, 3));
            throw new SQLException("Simulated interruption");
        }));
        assertEquals(3, db.<Integer>call(c -> RadioMission.read(c, run)));
        assertEquals(0, db.call(c -> Store.progress(c, run)).points());
        assertEquals(0, db.call(c -> Store.career(c, alex)).careerPoints());
        assertTrue(capture(run, alex, 3));
        assertEquals(RadioMission.REWARD, db.call(c -> Store.career(c, alex)).careerPoints());
    }

    @Test
    void teamsKeepMembersByUuidAndOneTeamPerPlayer() {
        UUID sam = UUID.randomUUID();
        Store.TeamRow team = new Store.TeamRow("t1", "Corbeaux", alex, 1_000, true);
        db.call(c -> {
            Store.insertTeam(c, team);
            Store.addTeamMember(c, alex, "t1", 1_000);
            Store.addTeamMember(c, sam, "t1", 2_000);
            return null;
        });
        assertEquals(List.of(team), db.call(Store::teams));
        assertEquals(2, db.call(Store::teamMembers).size());
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.insertTeam(c, new Store.TeamRow("t2", "corbeaux", sam, 3_000, true));
            return null;
        }), "team names are unique whatever the case");
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.addTeamMember(c, sam, "t1", 3_000);
            return null;
        }), "a player belongs to one team at most");
        db.call(c -> {
            Store.setTeamLeader(c, "t1", sam);
            Store.setTeamBagAccess(c, "t1", false);
            Store.removeTeamMember(c, alex);
            return null;
        });
        Store.TeamRow updated = db.call(Store::teams).getFirst();
        assertEquals(sam, updated.leader());
        assertFalse(updated.bagAccess());
        db.call(c -> {
            Store.deleteTeam(c, "t1");
            return null;
        });
        assertTrue(db.call(Store::teams).isEmpty());
        assertTrue(db.call(Store::teamMembers).isEmpty());
    }

    @Test
    void sequencesNeverGoBackBelowThePlayerFile() {
        long first = db.call(c -> {
            Store.ensurePlayer(c, alex, "Alex", 0);
            return Store.nextSeq(c, alex);
        });
        assertEquals(1, first);
        long afterDatabaseLoss = db.call(c -> {
            Store.ensurePlayer(c, alex, "Alex", 57);
            return Store.nextSeq(c, alex);
        });
        assertEquals(58, afterDatabaseLoss);
    }

    @Test
    void replayingANewLifeIsIdempotent() {
        String run = "run-from-op-12";
        for (int i = 0; i < 2; i++) {
            db.call(c -> {
                Store.ensurePlayer(c, alex, "Alex", 0);
                Store.createRun(c, alex, run, "ground_zero", 1_000);
                return null;
            });
        }
        Store.PlayerRow row = db.call(c -> Store.player(c, alex));
        assertEquals(run, row.currentRun());
        assertEquals(1, row.lives());
    }

    @Test
    void aLifeEndsExactlyOnce() {
        String run = life();
        die(run, "death-1");
        assertThrows(PersistenceException.class, () -> die(run, "death-2"));
        assertNull(db.call(c -> Store.death(c, "death-2")), "the whole second transaction was rolled back");
        assertEquals("DEAD", db.call(c -> Store.run(c, run)).state());
    }

    @Test
    void aFailedTransactionLeavesNothingAndHealthRecovers() {
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.putMeta(c, "partial", "1");
            throw new SQLException("boom");
        }));
        assertFalse(db.healthy());
        assertNull(db.call(c -> Store.meta(c, "partial")));
        assertTrue(db.healthy());
    }

    @Test
    void anAbandonedCallNeverCommitsLater() throws Exception {
        db.close();
        db = Database.open(dir.resolve("apocalypse.db"), LOG, 100);
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.putMeta(c, "slow", "1");
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));
        Thread.sleep(600);
        assertNull(db.call(c -> Store.meta(c, "slow")));
    }

    @Test
    void oneActiveInfectionPerLife() {
        String run = life();
        db.call(c -> {
            Store.insertInfection(c, run, alex, 1_000, 61_000);
            return null;
        });
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.insertInfection(c, run, alex, 2_000, 62_000);
            return null;
        }));
        int cured = db.call(c -> Store.resolveInfection(c, run, "CURED", 30_000));
        int curedAgain = db.call(c -> Store.resolveInfection(c, run, "CURED", 31_000));
        assertEquals(1, cured);
        assertEquals(0, curedAgain, "a second dose finds nothing to cure");
        db.call(c -> {
            Store.insertInfection(c, run, alex, 40_000, 100_000);
            return null;
        });
        assertEquals(1, db.call(Store::activeInfections).size(), "a later bite starts a new countdown");
    }

    @Test
    void publicPacksKeepTheirAccessAndDeadlineAfterRestart() {
        String run = life();
        die(run, "packs");
        db.call(c -> {
            Store.insertBag(c, new Store.BagRow("lost", "packs", alex, "Alex", "ground_zero", 1, 65, 2,
                    5_000, 605_000, "ACTIVE", null, true), List.of(new byte[]{1}, new byte[]{2}));
            return null;
        });
        db.close();
        open();
        var bag = db.call(Store::activeBags).getFirst();
        assertTrue(bag.publicPacks());
        assertEquals(600_000L, bag.expiresAt() - bag.createdAt());
        db.call(c -> {
            assertTrue(Store.moveBagItem(c, "lost", 0, SlotState.PRESENT, SlotState.MOVING, 1L));
            assertFalse(Store.moveBagItem(c, "lost", 0, SlotState.PRESENT, SlotState.MOVING, 2L));
            Store.expireBag(c, "lost");
            assertFalse(Store.moveBagItem(c, "lost", 1, SlotState.PRESENT, SlotState.MOVING, 3L));
            return null;
        });
    }

    @Test
    void upgradingKeepsAnOrdinaryBagOpenAndDoesNotInventADeparture() {
        String run = life();
        die(run, "ordinary");
        db.call(c -> {
            Store.insertBag(c, new Store.BagRow("old", "ordinary", alex, "Alex", "ground_zero", 1, 65, 2,
                    5_000, 305_000, "ACTIVE"), List.of(new byte[]{1, 2}));
            try (var s = c.createStatement()) {
                s.execute("ALTER TABLE bags DROP COLUMN carrier");
                s.execute("ALTER TABLE bags DROP COLUMN public_packs");
                s.execute("ALTER TABLE infections DROP COLUMN departure");
                s.execute("ALTER TABLE infections DROP COLUMN visual");
            }
            return null;
        });
        db.close();
        open();
        db.call(c -> {
            assertFalse(Store.bag(c, "old").guarded());
            assertFalse(Store.bag(c, "old").publicPacks());
            assertTrue(Store.moveBagItem(c, "old", 0, SlotState.PRESENT, SlotState.MOVING, 1L));
            assertNull(Store.departure(c, alex, run));
            return null;
        });
    }

    @Test
    void interruptedSwapsDeferTheDeathUntilPlayerDataIdentifiesTheOnlyInventory() {
        String run = life();
        db.call(c -> {
            Store.putProfile(c, alex, "CLASSIC", null, new byte[]{8}, 100, 1);
            Store.putLivingSurvivorProfile(c, alex, run, new byte[]{4}, 200, 2);
            Store.insertOp(c, alex, 2, OpType.LEAVE, run, 200);
            assertNull(Store.offlineInventory(c, alex, run));
            Store.setOpState(c, alex, 2, OpState.DONE);
            assertArrayEquals(new byte[]{4}, Store.offlineInventory(c, alex, run).parked());
            Store.insertOp(c, alex, 3, OpType.ENTER, run, 300);
            assertNull(Store.offlineInventory(c, alex, run));
            Store.deleteProfileBefore(c, alex, "APOCALYPSE", 3);
            Store.setOpState(c, alex, 3, OpState.DONE);
            assertNull(Store.offlineInventory(c, alex, run).parked());
            assertArrayEquals(new byte[]{8}, Store.profile(c, alex, "CLASSIC"));
            Store.putProfile(c, alex, "APOCALYPSE", "old-run", new byte[]{5}, 400, 4);
            assertThrows(SQLException.class, () -> Store.offlineInventory(c, alex, run));
            return null;
        });
    }

    @Test
    void restartAndDepartureBelongToOneActiveInfectionOnly() {
        String run = life();
        var departure = new Store.Departure(new byte[]{5,6}, new byte[]{7});
        db.call(c -> {
            Store.insertInfection(c, run, alex, 1_000, 61_000);
            Store.restartInfection(c, run, 28_000, 88_000);
            Store.saveDeparture(c, alex, run, departure);
            return null;
        });
        db.close();
        open();
        assertEquals(new Store.InfectionRow(run, alex, 28_000, 88_000), db.call(Store::activeInfections).getFirst());
        db.call(c -> {
            assertNull(Store.departure(c, UUID.randomUUID(), run));
            assertNull(Store.departure(c, alex, "another-life"));
            assertArrayEquals(departure.profile(), Store.departure(c, alex, run).profile());
            assertArrayEquals(departure.visual(), Store.departure(c, alex, run).visual());
            Store.clearDeparture(c, alex);
            assertNull(Store.departure(c, alex, run));
            Store.saveDeparture(c, alex, run, departure);
            Store.resolveInfection(c, run, "CURED", 50_000);
            Store.restartInfection(c, run, 51_000, 111_000);
            assertTrue(Store.activeInfections(c).isEmpty());
            Store.insertInfection(c, run, alex, 55_000, 115_000);
            assertNull(Store.departure(c, alex, run));
            return null;
        });
    }

    @Test
    void guardedBagSurvivesRestartAndUnlocksOnlyOnceWithoutCopyingContents() {
        String run = life();
        die(run, "fatal");
        db.call(c -> {
            Store.insertBag(c, new Store.BagRow("b", "fatal", alex, "Alex", "ground_zero", 1, 65, 2,
                    5_000, 305_000, "ACTIVE", new byte[]{5, 6}), List.of(new byte[]{1, 2, 3}));
            Store.attachBag(c, "fatal", "b");
            return null;
        });
        db.close();
        open();
        assertArrayEquals(new byte[]{5, 6}, db.call(Store::activeBags).getFirst().carrier());
        db.call(c -> {
            assertEquals("b", Store.death(c, "fatal").bagId());
            assertFalse(Store.moveBagItem(c, "b", 0, SlotState.PRESENT, SlotState.MOVING, 1L));
            assertNull(Store.bagItems(c, "b").getFirst().opSeq());
            assertFalse(Store.releaseCarrier(c, "b", 305_000, 0, 0, 0));
            assertTrue(Store.releaseCarrier(c, "b", 56_000, 4, 67, -3));
            assertFalse(Store.releaseCarrier(c, "b", 56_001, 15, 72, 10));
            return null;
        });
        db.close();
        open();
        db.call(c -> {
            var bag = Store.bag(c, "b");
            assertFalse(bag.guarded());
            assertEquals(4, bag.x());
            assertEquals(67, bag.y());
            assertEquals(-3, bag.z());
            assertEquals(305_000, bag.expiresAt());
            assertEquals(1, Store.bagItems(c, "b").size());
            assertArrayEquals(new byte[]{1, 2, 3}, Store.bagItems(c, "b").getFirst().item());
            assertTrue(Store.moveBagItem(c, "b", 0, SlotState.PRESENT, SlotState.MOVING, 2L));
            assertFalse(Store.moveBagItem(c, "b", 0, SlotState.PRESENT, SlotState.MOVING, 3L));
            return null;
        });
    }

    @Test
    void rollbackAndExpiryCannotUnlockARevenant() {
        die(life(), "d");
        db.call(c -> {
            Store.insertBag(c, new Store.BagRow("b", "d", alex, "Alex", "ground_zero", 0, 64, 0,
                    1, 600, "ACTIVE", new byte[0]), List.of(new byte[]{2}));
            return null;
        });
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            assertTrue(Store.releaseCarrier(c, "b", 500, 5, 64, 0));
            throw new SQLException("rollback");
        }));
        db.call(c -> {
            assertTrue(Store.bag(c, "b").guarded());
            Store.expireBag(c, "b");
            assertFalse(Store.releaseCarrier(c, "b", 550, 5, 64, 0));
            assertNull(Store.bag(c, "b").carrier());
            assertEquals(SlotState.PURGED, Store.bagItems(c, "b").getFirst().state());
            return null;
        });
    }

    @Test
    void bagWithdrawalsAreGuardedAndExpiryKeepsInFlightItems() {
        String run = life();
        die(run, "death-1");
        Store.BagRow bag = new Store.BagRow("bag-1", "death-1", alex, "Alex", "ground_zero", 1, 65, 2, 5_000, 305_000, "ACTIVE");
        db.call(c -> {
            Store.insertBag(c, bag, List.of(new byte[]{1}, new byte[]{2}, new byte[]{3}));
            return null;
        });
        boolean first = db.call(c -> Store.moveBagItem(c, "bag-1", 0, SlotState.PRESENT, SlotState.MOVING, 4L));
        boolean doubleClick = db.call(c -> Store.moveBagItem(c, "bag-1", 0, SlotState.PRESENT, SlotState.MOVING, 5L));
        assertTrue(first);
        assertFalse(doubleClick);
        db.call(c -> {
            Store.expireBag(c, "bag-1");
            Store.settleBag(c, "bag-1");
            return null;
        });
        List<Store.BagItemRow> items = db.call(c -> Store.bagItems(c, "bag-1"));
        assertEquals(SlotState.MOVING, items.get(0).state());
        assertEquals(SlotState.PURGED, items.get(1).state());
        assertEquals(SlotState.PURGED, items.get(2).state());
        assertEquals("EXPIRED", db.call(c -> Store.bag(c, "bag-1")).state());
        assertTrue(db.call(Store::activeBags).isEmpty());
    }

    @Test
    void anEmptiedBagIsSettled() {
        String run = life();
        die(run, "death-1");
        db.call(c -> {
            Store.insertBag(c, new Store.BagRow("bag-1", "death-1", alex, "Alex", "ground_zero", 1, 65, 2, 5_000, 305_000, "ACTIVE"),
                    List.of(new byte[]{1}));
            Store.moveBagItem(c, "bag-1", 0, SlotState.PRESENT, SlotState.MOVING, 3L);
            Store.settleBag(c, "bag-1");
            return null;
        });
        assertEquals("ACTIVE", db.call(c -> Store.bag(c, "bag-1")).state(), "an in-flight item keeps the bag open");
        db.call(c -> {
            Store.moveBagItem(c, "bag-1", 0, SlotState.MOVING, SlotState.TAKEN, 3L);
            Store.settleBag(c, "bag-1");
            return null;
        });
        assertEquals("EMPTY", db.call(c -> Store.bag(c, "bag-1")).state());
    }

    @Test
    void profileCleanupNeverDropsANewerCopy() {
        db.call(c -> {
            Store.putProfile(c, alex, "CLASSIC", null, new byte[]{1}, 1_000, 3);
            Store.deleteProfileBefore(c, alex, "CLASSIC", 3);
            return null;
        });
        assertTrue(db.call(c -> Store.profile(c, alex, "CLASSIC")) != null, "written by the operation being confirmed");
        db.call(c -> {
            Store.deleteProfileBefore(c, alex, "CLASSIC", 4);
            Store.putProfile(c, alex, "APOCALYPSE", "run", new byte[]{2}, 2_000, 5);
            Store.deleteProfileWrittenBy(c, alex, "APOCALYPSE", 4);
            return null;
        });
        assertNull(db.call(c -> Store.profile(c, alex, "CLASSIC")));
        assertTrue(db.call(c -> Store.profile(c, alex, "APOCALYPSE")) != null);
    }

    @Test
    void aLivingCurrentLifeCanBeSavedForReturn() {
        String run = life();
        db.call(c -> {
            Store.putLivingSurvivorProfile(c, alex, run, new byte[]{2, 3}, 2_000, 4);
            return null;
        });
        org.junit.jupiter.api.Assertions.assertArrayEquals(new byte[]{2, 3}, db.call(c -> Store.profile(c, alex, "APOCALYPSE")));
    }

    @Test
    void aPendingDeathCannotBeSavedByALaterLeave() {
        String run = life();
        db.call(c -> {
            Store.putProfile(c, alex, "CLASSIC", null, new byte[]{7, 8, 9}, 1_000, 20);
            Store.insertOp(c, alex, 21, OpType.DEATH, "death-before-respawn", 5_000);
            return null;
        });
        die(run, "death-before-respawn");
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.insertOp(c, alex, 22, OpType.LEAVE, null, 6_000);
            Store.putLivingSurvivorProfile(c, alex, run, new byte[]{1}, 6_000, 22);
            Store.deleteProfileBefore(c, alex, "CLASSIC", 22);
            return null;
        }));
        assertNull(db.call(c -> Store.profile(c, alex, "APOCALYPSE")), "the dead inventory cannot block the next entry");
        org.junit.jupiter.api.Assertions.assertArrayEquals(new byte[]{7, 8, 9}, db.call(c -> Store.profile(c, alex, "CLASSIC")),
                "the classic inventory remains safe when the whole leave transaction is refused");
        assertEquals(List.of(21L), db.call(c -> Store.pendingOps(c, alex)).stream().map(PlayerOp::seq).toList());
    }

    @Test
    void survivorSnapshotsMustMatchTheOwnerAndCurrentLife() {
        String previous = life();
        String current = life();
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.putLivingSurvivorProfile(c, alex, previous, new byte[]{1}, 2_000, 2);
            return null;
        }));
        UUID other = UUID.randomUUID();
        db.call(c -> {
            Store.ensurePlayer(c, other, "Sam", 0);
            return null;
        });
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.putLivingSurvivorProfile(c, other, current, new byte[]{1}, 2_000, 2);
            return null;
        }));
        assertThrows(PersistenceException.class, () -> db.call(c -> {
            Store.putLivingSurvivorProfile(c, alex, null, new byte[]{1}, 2_000, 2);
            return null;
        }));
        assertNull(db.call(c -> Store.profile(c, alex, "APOCALYPSE")));
        assertNull(db.call(c -> Store.profile(c, other, "APOCALYPSE")));
    }

    @Test
    void onlySaveAllWritesASnapshotAndAFailurePreservesThePreviousCopySeparately() throws Exception {
        Path snapshot = Database.snapshotPath(dir.resolve("apocalypse.db"));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        BackupListener listener = new BackupListener(db, snapshot, logger);
        listener.handle("save-off");
        listener.handle("say save-all");
        listener.handle("save-all-other");
        assertFalse(Files.exists(snapshot));
        listener.handle("/minecraft:save-all flush");
        byte[] previous = Files.readAllBytes(snapshot);
        Path temporary = snapshot.resolveSibling(snapshot.getFileName() + ".tmp");
        Files.createDirectory(temporary);
        Files.createFile(temporary.resolve("block-write"));
        listener.handle("save-all");
        assertFalse(Files.exists(snapshot));
        assertArrayEquals(previous, Files.readAllBytes(snapshot.resolveSibling(snapshot.getFileName() + ".previous")));
        Files.delete(temporary.resolve("block-write"));
        Files.delete(temporary);
        listener.handle("save-all");
        assertTrue(Files.isRegularFile(snapshot));
    }

    @Test
    void snapshotIsConsistentAndPromotedWhenTheLiveBaseIsMissing() throws Exception {
        String run = life();
        Path live = dir.resolve("apocalypse.db");
        Path snapshot = Database.snapshotPath(live);
        db.snapshotTo(snapshot);
        db.call(c -> {
            Store.putMeta(c, "after_snapshot", "1");
            return null;
        });
        db.close();
        for (String suffix : new String[]{"", "-wal", "-shm"}) java.nio.file.Files.deleteIfExists(dir.resolve("apocalypse.db" + suffix));
        db = Database.open(live, LOG);
        assertEquals(run, db.call(c -> Store.player(c, alex)).currentRun());
        assertNull(db.call(c -> Store.meta(c, "after_snapshot")), "the restored base matches the archived instant");
    }

    @Test
    void pendingOperationsComeBackInOrder() {
        db.call(c -> {
            Store.ensurePlayer(c, alex, "Alex", 0);
            Store.insertOp(c, alex, 2, OpType.BAG_TAKE, "bag:1", 10);
            Store.insertOp(c, alex, 1, OpType.ENTER, null, 5);
            Store.insertOp(c, alex, 3, OpType.LEAVE, null, 20);
            Store.setOpState(c, alex, 3, OpState.DONE);
            return null;
        });
        List<PlayerOp> pending = db.call(c -> Store.pendingOps(c, alex));
        assertEquals(List.of(1L, 2L), pending.stream().map(PlayerOp::seq).toList());
        assertEquals(OpType.BAG_TAKE, pending.get(1).type());
        assertEquals("bag:1", pending.get(1).payload());
    }
}
