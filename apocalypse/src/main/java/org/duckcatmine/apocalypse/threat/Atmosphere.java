package org.duckcatmine.apocalypse.threat;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Locale;
import java.util.random.RandomGenerator;

/** One alert at a time. Deadlines are in scenario time, and settings only affect the next draw. */
final class Atmosphere {
    static final int NOTICE_SECONDS = 20;

    enum Event {
        ECLIPSE("Nuit d’éclipse", "Dehors, vise les Traqueurs et les Souriants avec ta lampe. Entre dans un bâtiment ou le métro pour échapper au brouillard."),
        RAIN("Pluie contaminée", "Cherche un toit ou monte dans un véhicule. Purifie l’eau suspecte au feu de camp."),
        MIGRATION("Horde migratoire", "Éteins ta lumière, accroupis-toi et laisse passer la colonne.");

        final String label, hint;
        Event(String label, String hint) { this.label = label; this.hint = hint; }
        String id() { return name().toLowerCase(Locale.ROOT); }
    }

    private final EnumSet<Event> played = EnumSet.noneOf(Event.class);
    private Event event, last;
    private boolean warning;
    private long deadline, duration;
    private int epoch;

    Event event() { return event; }
    boolean warning() { return warning; }
    boolean busy() { return event != null; }
    boolean stale(int generation) { return busy() && generation != epoch; }
    boolean active(Event kind) { return event == kind && !warning; }

    /** Prefer an eclipse at night and rain during a storm. Draw without replacement for variety. */
    Event draw(RandomGenerator random, boolean night, boolean storm, boolean canMarch) {
        var choices = EnumSet.allOf(Event.class);
        if (!canMarch) choices.remove(Event.MIGRATION);
        if (played.containsAll(choices)) {
            played.clear();
            if (choices.size() > 1) choices.remove(last);
        }
        choices.removeAll(played);
        var weighted = new ArrayList<>(choices);
        if (storm && choices.contains(Event.RAIN)) weighted.add(Event.RAIN);
        if (night && choices.contains(Event.ECLIPSE)) weighted.add(Event.ECLIPSE);
        return weighted.get(random.nextInt(weighted.size()));
    }

    boolean announce(Event kind, long now, int generation, int seconds) {
        if (busy()) return false;
        event = kind;
        epoch = generation;
        duration = seconds * 1000L;
        deadline = now + NOTICE_SECONDS * 1000L;
        warning = true;
        return true;
    }

    boolean begin(long now) {
        if (!warning || now < deadline) return false;
        warning = false;
        last = event;
        played.add(event);
        deadline = now + duration;
        return true;
    }

    boolean expired(long now) {
        return busy() && !warning && event != Event.MIGRATION && now >= deadline;
    }

    long secondsLeft(long now) { return Math.max(0, Math.ceilDiv(deadline - now, 1000)); }
    float remaining(long now) {
        long length = warning ? NOTICE_SECONDS * 1000L : duration;
        return length <= 0 ? 0 : Math.clamp((deadline - now) / (float) length, 0f, 1f);
    }

    void clear() {
        event = null;
        warning = false;
        deadline = duration = 0;
    }
}
