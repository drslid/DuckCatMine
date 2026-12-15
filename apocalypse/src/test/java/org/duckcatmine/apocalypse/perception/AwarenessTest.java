package org.duckcatmine.apocalypse.perception;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.duckcatmine.apocalypse.perception.Awareness.Source;
import org.duckcatmine.apocalypse.perception.Awareness.State;
import org.junit.jupiter.api.Test;

class AwarenessTest {
    private final Source a = new Source(UUID.randomUUID(), "run-1", 1);
    private final Source b = new Source(UUID.randomUUID(), "run-2", 1);
    private final HuntMemory<String> walker = new HuntMemory<>();
    private final HuntMemory<String> runner = new HuntMemory<>();

    private Awareness read(Source source, long now) {
        var scan = new Awareness.Scan(source);
        walker.report(scan, now);
        runner.report(scan, now);
        return scan.result(false, false);
    }

    @Test void silenceCountsDownThroughInspectionAndEndsWithoutChangingNavigation() {
        walker.hear("street", 0, 6_000, true, a);
        assertEquals(State.HEARD, read(a, 0).state());
        assertEquals(State.SEARCHING, read(a, 1_600).state());
        assertEquals(.5, read(a, 3_000).fraction());
        walker.searched(3_000);
        walker.searched(4_000);
        assertEquals(1, read(a, 4_999).seconds());
        assertEquals(Awareness.CALM, read(a, 5_000));
        assertEquals("street", walker.goal(4_999));
        assertNull(walker.goal(5_000));
    }

    @Test void soundBelongsToOneLifeAndAnIgnoredEchoCannotReassignIt() {
        walker.hear("same spot", 100, 6_000, true, a);
        assertFalse(walker.hear("same spot", 300, 30_000, false, b));
        assertEquals(Awareness.CALM, read(b, 401));
        assertEquals(Awareness.CALM, read(new Source(a.player(), "new", 1), 401));
        assertEquals(Awareness.CALM, read(new Source(a.player(), a.run(), 2), 401));
        assertEquals(5_699, read(a, 401).remainingMs());
        walker.hear("window", 500, 30_000, true, b);
        assertEquals(Awareness.CALM, read(a, 500));
        assertEquals(30, read(b, 500).seconds());
    }

    @Test void longSearchOutlastsBriefNoiseAndDiversionCancelsItImmediately() {
        walker.see("door", 0, 15_000, a);
        runner.hear("step", 1_000, 6_000, true, a);
        assertEquals(State.HEARD, read(a, 1_500).state());
        assertEquals(14, read(a, 1_500).seconds());
        assertEquals(8, read(a, 7_000).seconds());
        walker.divert("decoy", 8_000, 20_000);
        assertEquals(Awareness.CALM, read(a, 8_000));
        walker.see("ignored", 9_000, 10_000, a);
        assertEquals(Awareness.CALM, read(a, 9_000));
    }

    @Test void sharedAndHistoricalSignalsExpireAtTheirRealDeadlines() {
        runner.investigate("howler", 100, 30_000, true, a);
        assertEquals(30, read(a, 100).seconds());
        runner.investigate("alarm", 500, 30_000, true);
        assertEquals(Awareness.CALM, read(a, 500));
        assertTrue(walker.followTrace("motor", 1_000, 61_000, 55_000, a));
        assertEquals(6, read(a, 55_000).seconds());
        assertEquals(.1, read(a, 55_000).fraction());
        walker.clear();
        assertEquals(Awareness.CALM, read(a, 55_001));
    }

    @Test void directSightDoesNotRequireMemoryAndStepRiskIsNotDetection() {
        walker.see("player", 0, 0, a);
        var scan = new Awareness.Scan(a);
        walker.report(scan, 0);
        assertEquals(State.SEEN, scan.result(true, false).state());
        assertEquals(1, scan.result(true, false).fraction());
        assertEquals(State.CALM, scan.result(false, true).state());
        assertTrue(scan.result(false, true).footsteps());
        assertEquals(0, scan.result(false, true).fraction());
    }
}
