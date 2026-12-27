package org.duckcatmine.apocalypse.perception;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A short display of actual emissions, independent of the infected's search timers. */
public record PersonalNoise(Kind kind, double radius) {
    public static final PersonalNoise SILENT = new PersonalNoise(Kind.SILENCE, 0);

    public enum Kind {
        SILENCE("Silence"), WALK("Pas"), SPRINT("Course"), HOOVES("Sabots"), ENGINE("Moteur"), METRO("Métro", "METRO"),
        SHOT("Tir"), EXPLOSION("Explosion", "EXPLO"), COUGH("Toux"), GLASS("Verre"), BREAK("Casse"), PLACE("Pose"),
        EAT("Repas"), DRINK("Boire"), MELEE("Coup"), CONTAINER("Fouille"), CRAFT("Atelier"), RELOAD("Recharge", "RECH."), HORN("Klaxon"),
        JETPACK("Jetpack"), COLD("Froid"), IMPACT("Choc"), DOOR("Porte"), FUEL("Pompe"), TURRET("Tourelle", "CANON"), ACTION("Action");

        public final String label;
        public final String code;
        Kind(String label) { this(label, label.toUpperCase(java.util.Locale.ROOT)); }
        Kind(String label, String code) { this.label = label; this.code = code; }

        private boolean movement() {
            return this == WALK || this == SPRINT || this == HOOVES || this == ENGINE || this == METRO || this == JETPACK;
        }
    }

    /** Never display zero for a positive fractional reach. */
    public int metres() { return (int) Math.ceil(radius); }

    public int level() {
        if (radius <= 0) return 0;
        if (radius <= 5) return 1;
        if (radius <= 10) return 2;
        if (radius <= 20) return 3;
        return radius <= 40 ? 4 : 5;
    }

    /** One sample for movement and one per action, even under sustained fire. Times use the scenario clock. */
    static final class Meter {
        private record Pulse(PersonalNoise sound, long at, long until) {}
        private final Map<Awareness.Source, EnumMap<Kind, Pulse>> recent = new HashMap<>();

        void record(Awareness.Source source, Kind kind, double radius, long now) {
            if (source == null || !(radius > 0) || !Double.isFinite(radius)) return;
            // Keep a continuous source steady between one-second samples. Walking replaces sprinting immediately.
            boolean moving = kind.movement();
            recent.computeIfAbsent(source, ignored -> new EnumMap<>(Kind.class))
                    .put(moving ? Kind.WALK : kind, new Pulse(new PersonalNoise(kind, radius), now, now + (moving ? 1250 : 2000)));
        }

        PersonalNoise read(Awareness.Source viewer, long now) {
            var samples = recent.get(viewer);
            if (samples == null) return SILENT;
            Pulse peak = null;
            for (Pulse sample : samples.values()) {
                if (now >= sample.until) continue;
                if (peak == null || sample.sound.radius > peak.sound.radius
                        || sample.sound.radius == peak.sound.radius && sample.at > peak.at) peak = sample;
            }
            return peak == null ? SILENT : peak.sound;
        }

        void expire(long now) {
            recent.values().removeIf(samples -> {
                samples.values().removeIf(sample -> now >= sample.until);
                return samples.isEmpty();
            });
        }

        void forget(UUID id) { recent.keySet().removeIf(source -> source.player().equals(id)); }
        void clear() { recent.clear(); }
    }
}
