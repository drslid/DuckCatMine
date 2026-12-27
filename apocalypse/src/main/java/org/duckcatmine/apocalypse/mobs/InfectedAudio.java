package org.duckcatmine.apocalypse.mobs;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.perception.LoadedRay;

/** Listener-side mix only. AI hearing, alarms and horde recruitment use NoiseService independently. */
public enum InfectedAudio {
    STEP(12, 3),
    VOICE(16, 1),
    ACTION(24, 5), // Allow time to react to attacks, including spitting from 20 blocks away.
    CRY(48, 2.5),
    ROAR(160, 5),
    COLUMN(320, 38);

    private final double range;
    private final double halfDistance;

    InfectedAudio(double range, double halfDistance) {
        this.range = range;
        this.halfDistance = halfDistance;
    }

    /** Full level within three blocks, half after another halfDistance, smooth cutoff at the edge. */
    float gain(double distance) {
        if (!Double.isFinite(distance) || distance < 0 || distance >= range) return 0;
        double falloff = Math.max(0, distance - 3) / halfDistance;
        return (float) (Math.min(1, 4 * (1 - distance / range)) / (1 + falloff * falloff));
    }

    // Keep special attacks readable. No long-range raycasts for district warnings or a moving horde.
    float transmission(boolean blocked) {
        if (!blocked) return 1f;
        return switch (this) {
            case STEP, VOICE -> .30f;
            case ACTION -> .65f;
            case CRY -> .80f;
            case ROAR, COLUMN -> 1f;
        };
    }

    private boolean blocked(Location ear, Location source, double distance) {
        if (transmission(true) == 1 || distance < .001 || ear.getWorld() == null) return false;
        if (!LoadedRay.between(ear, source)) return true;
        var direction = source.toVector().subtract(ear.toVector()).normalize();
        return ear.getWorld().rayTraceBlocks(ear, direction, distance, FluidCollisionMode.NEVER, true) != null;
    }

    /** Reuse the radar's temporary stone and glass walls on the empty Paper copy. */
    public static void verifyBarrier(Location ear, Location source, boolean blocked) {
        Mix sound = VOICE.mix(ear, source, 1);
        float expected = VOICE.gain(ear.distance(source)) * VOICE.transmission(blocked);
        if (sound == null || Math.abs(sound.volume() - expected) > .00001)
            throw new IllegalStateException("Atténuation de la voix incorrecte selon la cloison");
    }

    record Mix(Location at, float volume) {}

    Mix mix(Location listener, Location origin, float peak) {
        if (listener.getWorld() != origin.getWorld() || !(peak > 0)) return null;
        double dx = origin.getX() - listener.getX();
        double dy = origin.getY() - listener.getY();
        double dz = origin.getZ() - listener.getZ();
        double squared = dx * dx + dy * dy + dz * dz;
        if (squared >= range * range) return null;
        double distance = Math.sqrt(squared);
        float volume = Math.min(1, peak) * gain(distance);
        if (!(volume > 0)) return null;
        volume *= transmission(blocked(listener, origin, distance));
        // Local voices stay at the mob, so moving away also quiets a sound already playing.
        // Keep distant warnings directional even on clients with a short sound range.
        Location source = this == VOICE || distance <= 8 ? origin : listener.clone().add(
                dx * 8 / distance, dy * 8 / distance, dz * 8 / distance);
        return new Mix(source, volume);
    }

    public void play(Location origin, Sound sound, float peak, float pitch) {
        for (Player listener : origin.getWorld().getPlayers()) play(listener, origin, sound, peak, pitch);
    }

    public void play(Player listener, Location origin, Sound sound, float peak, float pitch) {
        play(listener, origin, sound, SoundCategory.HOSTILE, peak, pitch);
    }

    public void play(Player listener, Location origin, Sound sound, SoundCategory category, float peak, float pitch) {
        Mix mix = mix(listener.getEyeLocation(), origin, peak);
        if (mix != null) listener.playSound(mix.at(), sound, category, mix.volume(), pitch);
    }

    /** Use one cue per listener even when some players declined the optional resource pack. */
    void cue(DuckCatApocalypse plugin, Location origin, String name, Sound fallback, float peak, float pitch) {
        for (Player listener : origin.getWorld().getPlayers()) cue(plugin, listener, origin, name, fallback, peak, pitch);
    }

    void cue(DuckCatApocalypse plugin, Player listener, Location origin, String name, Sound fallback, float peak, float pitch) {
        Mix mix = mix(listener.getEyeLocation(), origin, peak);
        if (mix == null) return;
        if (plugin.horrorModels().ready(listener.getUniqueId()))
            listener.playSound(mix.at(), "duckcatmine:horror." + name, SoundCategory.HOSTILE, mix.volume(), 1f);
        else if (fallback != null)
            listener.playSound(mix.at(), fallback, SoundCategory.HOSTILE, mix.volume(), pitch);
    }
}
