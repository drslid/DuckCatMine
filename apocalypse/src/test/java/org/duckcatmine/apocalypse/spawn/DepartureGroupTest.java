package org.duckcatmine.apocalypse.spawn;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DepartureGroupTest {
    @Test void oneCountdownFreezesTheWholeGroupAndFinishesAfterFiveSeconds() {
        var group = new DepartureGroup();
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        assertTrue(group.join(a)); assertTrue(group.join(b));
        long token = group.prepare();
        assertFalse(group.join(UUID.randomUUID()));
        assertTrue(group.countdown(token, 5));
        for (int second = 5; second > 0; second--) { assertEquals(second, group.seconds()); group.elapseSecond(); }
        assertEquals(0, group.seconds());
        assertEquals(java.util.List.of(a,b), group.members());
    }

    @Test void lateAsyncPreparationCannotLaunchACancelledOrDifferentGroup() {
        var group = new DepartureGroup();
        group.join(UUID.randomUUID());
        long old = group.prepare();
        group.cancel();
        group.join(UUID.randomUUID());
        long current = group.prepare();
        assertFalse(group.countdown(old,5));
        assertTrue(group.countdown(current,5));
        assertFalse(group.countdown(current,5));
    }

    @Test void aDisconnectDoesNotRestartTheOthersAndAnEmptyGroupCancels() {
        var group = new DepartureGroup();
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        group.join(a); group.join(b);
        group.countdown(group.prepare(),5); group.elapseSecond();
        group.remove(a);
        assertEquals(4,group.seconds()); assertEquals(java.util.List.of(b),group.members());
        group.remove(b);
        assertEquals(DepartureGroup.Phase.WAITING,group.phase()); assertEquals(0,group.seconds());
    }

    @Test void joiningTwiceDoesNotCauseASecondSpawn() {
        var group = new DepartureGroup();
        var a = UUID.randomUUID(); var b = UUID.randomUUID();
        group.join(a); group.join(b); group.join(a);
        assertEquals(2,group.members().size());
        group.cancel();
        assertThrows(IllegalStateException.class,group::prepare);
    }
}
