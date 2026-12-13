package org.duckcatmine.apocalypse.panel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventLogTest {
    @Test void onlyTheRadioTransitionCarriesASignalAndAnId() {
        var log = new EventLog();
        log.add("drop", "En vol");
        log.radio("drop", "drop", "Au sol");
        log.add("drop", "Récupéré");
        var snapshot = new Gson().toJsonTree(log.entries()).getAsJsonArray();
        assertFalse(snapshot.get(0).getAsJsonObject().has("signal"));
        assertFalse(snapshot.get(2).getAsJsonObject().has("signal"));
        var landed = snapshot.get(1).getAsJsonObject();
        assertEquals("Au sol", landed.get("text").getAsString());
        assertEquals("drop", landed.get("signal").getAsString());
        assertTrue(landed.getAsJsonArray("recipients").isEmpty());
        assertTrue(landed.getAsJsonArray("recipientNames").isEmpty());
        var id = UUID.fromString(landed.get("id").getAsString());
        assertEquals(id, log.entries().get(1).id());
        log.radio("drop", "drop", "Au sol");
        assertNotEquals(id, log.entries().getFirst().id());
        assertEquals(id, log.entries().get(2).id());
    }

    @Test void audienceIsAnImmutableSnapshotOfTheAttackedOutpost() {
        var log = new EventLog();
        var owner = UUID.randomUUID();
        var ids = new ArrayList<>(List.of(owner));
        var names = new ArrayList<>(List.of("Alex"));
        log.siege("Siège", ids, names);
        ids.clear();
        names.clear();
        log.siege("Sans propriétaire", ids, names);
        var events = log.entries();
        assertEquals(1, events.size());
        var event = events.getFirst();
        assertEquals("siege", event.signal());
        assertEquals(List.of(owner), event.recipients());
        assertEquals(List.of("Alex"), event.recipientNames());
        assertThrows(UnsupportedOperationException.class, () -> event.recipients().clear());
        assertEquals(owner.toString(), new Gson().toJsonTree(event).getAsJsonObject()
                .getAsJsonArray("recipients").get(0).getAsString());
    }

    @Test void journalRemainsBoundedAndNewestFirst() {
        var log = new EventLog();
        for (int i = 0; i <= 60; i++) log.radio("broadcast", "radio", Integer.toString(i));
        assertEquals(60, log.entries().size());
        assertEquals("60", log.entries().getFirst().text());
        assertEquals("1", log.entries().getLast().text());
        log.entries().clear();
        assertEquals(60, log.entries().size());
    }
}
