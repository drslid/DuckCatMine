package org.duckcatmine.apocalypse.radar;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class HeartbeatTest {
    @Test void onlyUnseenCloseHuntersAffectThePulse() {
        var scan = new Heartbeat.Scan();
        assertFalse(scan.needed("walker", null));
        assertFalse(scan.needed("crawler", null));
        assertTrue(scan.needed("nemesis", null));
        assertTrue(scan.needed("stalker", null));
        scan.observe("walker", null, 1, false);
        scan.observe("stalker", null, 4, true);
        scan.observe("nemesis", null, 15 * 15, false);
        assertEquals(Heartbeat.LIMIT, scan.nearest());
        scan.observe("nemesis", null, 224.99, false);
        assertEquals(224.99, scan.nearest());
        scan.observe("stalker", null, 9, false);
        assertEquals(9, scan.nearest());
    }

    @Test void groupsAreDetectedIndependentlyAndSeeingOneMemberRevealsItsGroup() {
        var scan = new Heartbeat.Scan();
        assertTrue(scan.needed("walker", "a"));
        assertTrue(scan.needed("walker", "migration"));
        scan.observe("walker", "a", 81, false);
        scan.observe("runner", "a", 64, false);
        scan.observe("walker", "migration", 100, false);
        assertEquals(64, scan.nearest());
        scan.observe("walker", "a", 4, true);
        assertEquals(100, scan.nearest());
        assertFalse(scan.needed("walker", "a"));
        scan.observe("walker", "b", 25, false);
        assertEquals(25, scan.nearest());
        scan.observe("walker", "b", 16, true);
        assertEquals(100, scan.nearest());
        scan.observe("walker", "migration", 64, true);
        assertEquals(Heartbeat.LIMIT, scan.nearest());
        assertTrue(scan.needed("stalker", "a"));
        scan.observe("stalker", "a", 36, false);
        assertEquals(36, scan.nearest());
    }

    @Test void verticalAndHorizontalAnglesBothMatter() {
        var ahead = new Vector(0, 0, 1);
        assertTrue(Heartbeat.inView(ahead, new Vector(0, 0, 10)));
        assertTrue(Heartbeat.inView(ahead, new Vector(-.8, .8, 1)));
        assertFalse(Heartbeat.inView(ahead, new Vector(0, 0, -1)));
        assertFalse(Heartbeat.inView(ahead, new Vector(2, 0, 1)));
        assertFalse(Heartbeat.inView(ahead, new Vector(0, 2, 1)));
        assertTrue(Heartbeat.inView(new Vector(0, 1, 0), new Vector(0, 2, 1)));
    }

    @Test void personalCadenceTightensWithDistanceAndDoesNotStackDuringLag() {
        var heart = new Heartbeat();
        var alex = UUID.randomUUID();
        var sam = UUID.randomUUID();
        assertFalse(heart.beat(alex, Heartbeat.LIMIT, 0));
        assertTrue(heart.beat(alex, 196, 0));
        assertTrue(heart.beat(sam, 4, 0));
        assertFalse(heart.beat(alex, 196, 1499));
        assertTrue(heart.beat(alex, 196, 1500));
        assertFalse(heart.beat(alex, 196, 1500));
        assertTrue(heart.beat(alex, 49, 2500));
        assertFalse(heart.beat(alex, 4, 2999));
        assertTrue(heart.beat(alex, 4, 3000));
        assertTrue(heart.beat(alex, 1, 30_000));
        assertFalse(heart.beat(alex, 1, 30_001));
        heart.clear();
        assertTrue(heart.beat(alex, 1, 30_001));
    }
}
