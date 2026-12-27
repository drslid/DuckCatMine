package org.duckcatmine.apocalypse.mobs;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Replaces the automatic, fixed-range voice and steps only for temporary infected. */
final class InfectedVoice {
    private final boolean nativeMuted;
    private double x, z, stride;
    private long nextVoice;

    InfectedVoice(Mob mob, long now) {
        nativeMuted = !mob.isPersistent() && !mob.isSilent()
                && (mob instanceof Zombie || mob instanceof Wolf wolf && !wolf.isTamed());
        if (nativeMuted) mob.setSilent(true);
        Location at = mob.getLocation();
        x = at.getX();
        z = at.getZ();
        // Scatter the first groans of a group across several seconds.
        nextVoice = now + ThreadLocalRandom.current().nextLong(750, 5500);
    }

    boolean replacesNative() {
        return nativeMuted;
    }

    void tick(DuckCatApocalypse plugin, Mob mob, String kind, long now) {
        if (nativeMuted) steps(mob);
        if (now < nextVoice) return;
        nextVoice = now + ThreadLocalRandom.current().nextLong(3800, 7800);
        var species=EstuarySpecies.of(mob);
        if (species!=null) {
            InfectedAudio.VOICE.play(mob.getEyeLocation(),species.cry,.75f,mob.getTarget()==null?.63f:1.14f);
        } else if ("stalker".equals(kind)) {
            // Stalkers already move silently. Only the pack adds their breathing.
            InfectedAudio.VOICE.cue(plugin, mob.getEyeLocation(), "breath", null, .82f, 1f);
            nextVoice += 4500;
        } else if (nativeMuted) {
            Sound sound = mob instanceof Wolf ? Sound.ENTITY_WOLF_GROWL : mob.getAmbientSound();
            if ("breaker".equals(kind))
                InfectedAudio.VOICE.cue(plugin, mob.getEyeLocation(), "growl", sound, 1f, mob.getSoundPitch());
            else if (sound != null)
                InfectedAudio.VOICE.play(mob.getEyeLocation(), sound, 1f, mob.getSoundPitch());
        }
    }

    private void steps(Mob mob) {
        Location at = mob.getLocation();
        double distance = Math.hypot(at.getX() - x, at.getZ() - z);
        x = at.getX();
        z = at.getZ();
        if (mob.isInsideVehicle() || !mob.isOnGround() || distance > 6) {
            stride = 0;
            return;
        }
        stride += distance;
        if (stride < 1.35) return;
        stride %= 1.35;
        Sound step = mob instanceof Wolf ? Sound.ENTITY_WOLF_STEP
                : mob instanceof Husk ? Sound.ENTITY_HUSK_STEP : Sound.ENTITY_ZOMBIE_STEP;
        InfectedAudio.STEP.play(at, step, .48f, mob.getSoundPitch());
    }
}
