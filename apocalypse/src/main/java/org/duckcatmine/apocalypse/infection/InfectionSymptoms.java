package org.duckcatmine.apocalypse.infection;

import java.util.random.RandomGenerator;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.infection.InfectionRules.Stage;
import org.duckcatmine.apocalypse.perception.PersonalNoise;

/** Transient effects. A real cough is audible in the world. The imagined Stalker only exists on one client. */
final class InfectionSymptoms {
    private static final int COUGH_RADIUS = 24;
    private static final double SPEED = .15;
    private final DuckCatApocalypse plugin;
    private final NamespacedKey adrenaline;
    private final RandomGenerator random;

    InfectionSymptoms(DuckCatApocalypse plugin, RandomGenerator random) {
        this.plugin = plugin;
        this.random = random;
        adrenaline = new NamespacedKey(plugin, "infection_adrenaline");
    }

    /** Per life. No stored player, location or delayed task can survive a cure or a world change. */
    static final class State {
        private Stage stage;
        private long nextCough, nextStep, nextDarkness;
        private int steps;
        private double angle;
        private boolean masked;

        boolean coughDue(long now, boolean exposed, RandomGenerator random) {
            if (!exposed) {
                nextCough = 0;
                return false;
            }
            if (nextCough == 0) nextCough = now + random.nextInt(1_000, 3_001);
            if (now < nextCough) return false;
            nextCough = now + random.nextInt(4_000, 8_001);
            return true;
        }
    }

    void update(Player player, State state, Stage stage, long now) {
        if (state.stage != stage) {
            state.stage = stage;
            switch (stage) {
                case FEVER -> {
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_BREATH, .65f, .65f);
                    Text.warn(player, plugin.settings().play().survival().thirst()
                            ? "Stade 1 · Fièvre. Tu consommes deux fois plus d’eau." : "Stade 1 · La fièvre monte.");
                }
                case COUGH -> Text.warn(player, "Stade 2 · Ta toux s’entend à " + COUGH_RADIUS + " blocs, même accroupi.");
                case HALLUCINATIONS -> Text.warn(player, "Stade 3 · Hallucinations. Méfie-toi des pas derrière toi. Adrénaline +15 % de vitesse.");
                default -> { }
            }
        }
        if (stage != Stage.COUGH && stage != Stage.HALLUCINATIONS) return;
        boolean exposed = plugin.threat().exposed(player);
        if (state.coughDue(now, exposed, random)) cough(player.getLocation(), player);
        if (stage != Stage.HALLUCINATIONS) return;
        speed(player, true);
        // Only the outdoor fog takes precedence over hallucinations.
        if (plugin.threat().eclipseFor(player)) unmask(player, state);
        else if (now >= state.nextDarkness) {
            if (!player.hasPotionEffect(PotionEffectType.DARKNESS)) {
                player.sendPotionEffectChange(player, new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, false, false));
                state.masked = true;
            }
            state.nextDarkness = now + 1_000;
        }
        if (now >= state.nextStep) footsteps(player, state, now);
    }

    private void cough(Location at, Player source) {
        at.getWorld().playSound(at, Sound.ENTITY_PLAYER_BREATH, SoundCategory.PLAYERS, 1.5f, .68f);
        at.getWorld().playSound(at, Sound.ENTITY_ZOMBIE_VILLAGER_HURT, SoundCategory.PLAYERS, .45f, 1.55f);
        plugin.noise().emit(at, COUGH_RADIUS, source, PersonalNoise.Kind.COUGH);
    }

    private void footsteps(Player player, State state, long now) {
        Location at = player.getLocation();
        if (state.steps == 0) {
            state.steps = 3;
            state.angle = Math.toRadians(at.getYaw() + 180 + random.nextInt(-50, 51));
        }
        double range = state.steps * 2 + 1;
        at.add(-Math.sin(state.angle) * range, 0, Math.cos(state.angle) * range);
        player.playSound(at, Sound.ENTITY_ZOMBIE_STEP, SoundCategory.HOSTILE, .85f, .65f);
        state.steps--;
        if (state.steps == 0 && plugin.horrorModels().ready(player.getUniqueId()))
            player.playSound(at, "duckcatmine:horror.breath", SoundCategory.HOSTILE, .5f, 1f);
        state.nextStep = now + (state.steps == 0 ? random.nextInt(2_000, 4_001) : 500);
    }

    private void speed(LivingEntity entity, boolean enabled) {
        var movement = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (movement == null) return;
        if (!enabled) movement.removeModifier(adrenaline);
        else if (movement.getModifier(adrenaline) == null)
            movement.addTransientModifier(new AttributeModifier(adrenaline, SPEED, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private static void unmask(Player player, State state) {
        if (!state.masked) return;
        state.masked = false;
        // Never erase darkness genuinely applied by another source, e.g. Némésis.
        var effect = player.getPotionEffect(PotionEffectType.DARKNESS);
        if (effect == null) player.sendPotionEffectChangeRemove(player, PotionEffectType.DARKNESS);
        else player.sendPotionEffectChange(player, effect);
    }

    void clear(Player player, State state) {
        if (state.stage == Stage.HALLUCINATIONS) speed(player, false);
        unmask(player, state);
        state.stage = null;
        state.steps = 0;
        state.nextDarkness = state.nextStep = 0;
    }

    /** Exercise the native transient attribute and have two real infected listen to an isolated cough. */
    String test(Location base) {
        var here = base.getBlock().getLocation().add(.5, 0, .5);
        var near = plugin.mobs().spawnWalker(here.clone().subtract(0, COUGH_RADIUS - 1, 0));
        if (near == null) throw new IllegalStateException("Errant témoin absent");
        try {
            var movement = near.getAttribute(Attribute.MOVEMENT_SPEED);
            double before = movement.getValue();
            speed(near, true);
            speed(near, true);
            if (Math.abs(movement.getValue() - before * (1 + SPEED)) > 1e-6)
                throw new IllegalStateException("Adrénaline absente ou cumulée");
            speed(near, false);
            if (Math.abs(movement.getValue() - before) > 1e-6 || movement.getModifier(adrenaline) != null)
                throw new IllegalStateException("Adrénaline résiduelle");
            var far = plugin.mobs().spawnWalker(here.clone().subtract(0, COUGH_RADIUS + 1, 0));
            if (far == null) throw new IllegalStateException("Errant distant absent");
            try {
                long emitted = plugin.noise().emitted();
                cough(here, null);
                if (plugin.noise().emitted() != emitted + 1 || !here.equals(plugin.mobs().searchGoal(near))
                        || plugin.mobs().searchGoal(far) != null || near.getTarget() != null)
                    throw new IllegalStateException("Portée de la toux ou piste incorrecte");
            } finally {
                plugin.mobs().forget(far.getUniqueId());
                far.remove();
            }
        } finally {
            plugin.mobs().forget(near.getUniqueId());
            near.remove();
        }
        return "Adrénaline de 15 % sans cumul puis retrait, toux entendue à 23 blocs et ignorée à 25";
    }
}
