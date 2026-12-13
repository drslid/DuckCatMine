package org.duckcatmine.apocalypse.panel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/** Recent notable events of Ground Zero for the web panel journal (memory only, newest first). */
public final class EventLog {
    /** Radio data is frozen when the event happens, never recomputed on a panel refresh. */
    public record Event(long at, String kind, String text, UUID id, String signal,
                        List<UUID> recipients, List<String> recipientNames) {}

    private static final int SIZE = 60;
    private final Deque<Event> events = new ArrayDeque<>();

    public void add(String kind, String text) {
        append(new Event(System.currentTimeMillis(), kind, text, null, null, null, null));
    }

    /** The journal kind groups related messages. Only actual transitions carry a radio signal. */
    public void radio(String signal, String kind, String text) {
        append(new Event(System.currentTimeMillis(), kind, text, UUID.randomUUID(), signal, List.of(), List.of()));
    }

    public void siege(String text, Collection<UUID> members, List<String> names) {
        if (members.isEmpty()) return;
        append(new Event(System.currentTimeMillis(), "siege", text, UUID.randomUUID(), "siege",
                List.copyOf(members), List.copyOf(names)));
    }

    private synchronized void append(Event event) {
        events.addFirst(event);
        while (events.size() > SIZE) events.removeLast();
    }

    public synchronized List<Event> entries() {
        return new ArrayList<>(events);
    }
}
