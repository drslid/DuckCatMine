package org.duckcatmine.apocalypse.vehicles;

import java.util.Locale;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** Short, overlapping samples. Each vehicle owns its cadence, never a global stopSound by model. */
public final class VehicleAudio {
    private VehicleAudio() {}

    static final Clip START = new Clip("start", .85f, 1f);
    static final Clip RECORDED_START = recorded("start", .85f, 24);
    static final Clip STOP = new Clip("stop", .58f, 1f);
    static final Clip HORN = new Clip("horn", 1f, 1f);

    record Clip(String action, float volume, float pitch, int ticks) {
        // The original synthetic loops crossfade for 120 ms beyond a 600 ms step.
        Clip(String action, float volume, float pitch) {
            this(action, volume, pitch, Math.round(12 / pitch));
        }
        String id(String model) { return "duckcatmine:vehicle." + model + "." + action; }
        int range() { return switch (action) { case "idle" -> 24; case "horn" -> 64; default -> 40; }; }
    }

    // Recorded road engines have 1.20 s of sound plus a 160 ms crossfade. Choose the integer
    // tick interval first so the client plays exactly one step before the next fade starts.
    private static Clip recorded(String action, float volume, int ticks) {
        return new Clip(action, volume, 24f / ticks, ticks);
    }

    static Clip recordedEngine(double speed, double roadLimit, boolean accelerating) {
        if (Math.abs(speed) < .014) return recorded("idle", .49f, 24);
        boolean reverse = speed < 0;
        double limit = reverse ? VehiclePhysics.MAX_REVERSE : roadLimit;
        float pace = (float) Math.clamp(Math.abs(speed) / limit, 0, 1);
        if (accelerating && !reverse) {
            // The recording already contains a rise in RPM. Only shift its pitch between gears.
            float load = Math.clamp((pace - .35f) / .35f, 0f, 1f);
            return recorded("rev", .80f + .07f * load, 26 - Math.round(4 * load));
        }
        float cruise = reverse ? pace * .5f : pace;
        return recorded("drive", .59f + .15f * cruise, 28 - Math.round(8 * cruise));
    }

    static Clip engine(double speed, double roadLimit, boolean accelerating) {
        if (Math.abs(speed) < .014) return new Clip("idle", .49f, 1f);
        boolean reverse = speed < 0;
        double limit = reverse ? VehiclePhysics.MAX_REVERSE : roadLimit;
        float pace = (float) Math.clamp(Math.abs(speed) / limit, 0, 1);
        // Revs fall on each upshift. Coasting and reversing use the lower-load recording.
        if (accelerating && !reverse) {
            float rpm = pace < .35f ? pace * 2.85f : pace < .7f ? .3f + 2 * (pace - .35f) : .4f + 2 * (pace - .7f);
            return new Clip("rev", .74f + .2f * pace, .74f + .53f * rpm);
        }
        return new Clip("drive", .55f + .22f * pace, .77f + (reverse ? .34f : .52f) * pace);
    }

    static void road(DuckCatApocalypse plugin, Vehicle car, Location hood, Clip clip) {
        road(plugin, car, hood, clip, clip);
    }

    /** Each listener hears exactly one bank. A null clip means its next tick hasn't arrived. */
    static void road(DuckCatApocalypse plugin, Vehicle car, Location hood, Clip clip, Clip fallback) {
        if (!car.model.drivable() || !plugin.scenario().isEnabled()) return;
        Entity body = car.body == null ? null : car.world.getEntity(car.body);
        Set<Player> tracking = body != null && body.isValid() && !body.isSilent() ? body.getTrackedBy() : Set.of();
        String key = clip == null ? null : clip.id(car.model.name().toLowerCase(Locale.ROOT));
        int radius = (clip == null ? fallback : clip).range();
        for (Player listener : car.world.getPlayers()) {
            if (listener.getLocation().distanceSquared(hood) > radius * radius) continue;
            if (!plugin.horrorModels().vehicleSoundsReady(listener.getUniqueId())) {
                if (fallback != null) vanilla(listener, hood, car.model, fallback);
            } else if (clip == null) {
                continue;
            } else if (tracking.contains(listener)) {
                listener.playSound(body, key, SoundCategory.NEUTRAL, clip.volume, clip.pitch);
            } else {
                listener.playSound(hood, key, SoundCategory.NEUTRAL, clip.volume, clip.pitch);
            }
        }
    }

    private static void vanilla(Player listener, Location hood, VehicleModel model, Clip clip) {
        float tone = switch (model) {
            case MOTORBIKE -> 1.38f;
            case VAN -> .82f;
            case JEEP -> .7f;
            default -> 1f;
        };
        Sound sound = switch (clip.action) {
            case "start" -> Sound.BLOCK_PISTON_EXTEND;
            case "stop" -> Sound.BLOCK_PISTON_CONTRACT;
            case "horn" -> Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO;
            case "idle" -> Sound.BLOCK_FURNACE_FIRE_CRACKLE;
            default -> Sound.ENTITY_MINECART_RIDING;
        };
        boolean horn = clip == HORN;
        listener.playSound(hood, sound, SoundCategory.NEUTRAL, horn ? 3f : clip.volume * .52f,
                Math.clamp(tone * clip.pitch * (horn ? 1.25f : .84f), .5f, 2f));
    }

    /** One source per train. The sewers have their own distant, muffled train cue. */
    public static void metro(DuckCatApocalypse plugin, Location at, String action) {
        var clip = new Clip(action, action.equals("idle") ? .38f : .76f, 1f);
        for (Player listener : at.getWorld().getPlayers()) {
            if (listener.getY() >= CityLayout.SUBLEVEL_Y || listener.getLocation().distanceSquared(at) > 24 * 24
                    || !plugin.horrorModels().vehicleSoundsReady(listener.getUniqueId())) continue;
            listener.playSound(at, clip.id("metro"), SoundCategory.NEUTRAL, clip.volume, clip.pitch);
        }
    }
}
