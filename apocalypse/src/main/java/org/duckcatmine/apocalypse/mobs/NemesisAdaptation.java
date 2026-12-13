package org.duckcatmine.apocalypse.mobs;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.persistence.Store.NemesisDamage;

/** One resistance per encounter. The next one learns from actual health lost, including the killing hit. */
public final class NemesisAdaptation implements Listener {
    public static final double DAMAGE_MULTIPLIER = .70;
    private final DuckCatApocalypse plugin;
    private NemesisDamage resistance;
    private long nextCue;
    private UUID trial;

    public NemesisAdaptation(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public void spawn(Mob mob) {
        int epoch = plugin.scenario().epoch();
        // The serialized read runs after any final hit submitted by the last boss.
        clear();
        try {
            resistance = plugin.database().call(c -> Store.nemesisResistance(c, epoch));
        } catch (PersistenceException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Némésis apparaît sans résistance, historique indisponible.", e);
        }
        tick(mob, plugin.clock().now());
    }

    public void clear() {
        resistance = null;
        nextCue = 0;
    }

    public NemesisDamage resistance() { return resistance; }

    public String label() {
        return switch (resistance) {
            case BULLET -> "Balles −30 %";
            case EXPLOSION -> "Explosions −30 %";
            case FIRE -> "Feu −30 %";
            case null -> "";
        };
    }

    /** Repeat near the boss so that survivors who missed the arrival can identify its adaptation. */
    public void tick(Mob mob, long now) {
        if (resistance == null || now < nextCue) return;
        nextCue = now + 8000;
        Location chest = mob.getLocation().add(0, mob.getHeight() * .7, 0);
        switch (resistance) {
            case BULLET -> cue(chest, Particle.ELECTRIC_SPARK, Sound.BLOCK_ANVIL_HIT);
            case EXPLOSION -> cue(chest, Particle.LARGE_SMOKE, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE);
            case FIRE -> cue(chest, Particle.SOUL_FIRE_FLAME, Sound.BLOCK_FIRE_EXTINGUISH);
        }
    }

    private static void cue(Location at, Particle particle, Sound sound) {
        at.getWorld().spawnParticle(particle, at, 16, .6, .45, .6, .03);
        at.getWorld().playSound(at, sound, SoundCategory.HOSTILE, 1.4f, .55f);
    }

    static NemesisDamage classify(String type, boolean bullet) {
        return switch (type) {
            case "minecraft:player_attack" -> bullet ? NemesisDamage.BULLET : null;
            case "minecraft:explosion", "minecraft:player_explosion" -> NemesisDamage.EXPLOSION;
            case "minecraft:in_fire", "minecraft:on_fire", "minecraft:campfire", "minecraft:lava",
                    "minecraft:hot_floor" -> NemesisDamage.FIRE;
            default -> null;
        };
    }

    private NemesisDamage kind(EntityDamageEvent event) {
        return classify(event.getDamageSource().getDamageType().key().asString(),
                plugin.firearms().isBulletHit(event.getEntity().getUniqueId()));
    }

    private boolean active(Entity entity) {
        return plugin.nemesis().isBoss(entity) && plugin.scenario().isEnabled()
                && plugin.scenario().isScenarioWorld(entity.getWorld());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResist(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        NemesisDamage profile = trial != null && trial.equals(entity.getUniqueId()) ? NemesisDamage.EXPLOSION
                : active(entity) ? resistance : null;
        if (profile != null && profile == kind(event)) event.setDamage(event.getDamage() * DAMAGE_MULTIPLIER);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLearn(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !active(mob)) return;
        NemesisDamage kind = kind(event);
        double damage = Math.min(mob.getHealth(), event.getFinalDamage());
        if (kind == null || damage <= 0 || !Double.isFinite(damage)) return;
        UUID encounter = mob.getUniqueId();
        int epoch = plugin.scenario().epoch();
        plugin.database().submit(c -> {
            Store.addNemesisDamage(c, epoch, encounter, kind, damage);
            return null;
        });
    }

    /** Only the disposable test mob receives the trial profile. No learned damage is persisted. */
    public String selfTest(Mob mob) {
        if (plugin.nemesis().isBoss(mob) || !NemesisService.NEMESIS.equals(plugin.mobs().archetypeOf(mob)))
            throw new IllegalArgumentException("Un Némésis d'essai est requis.");
        DamageSource source = DamageSource.builder(DamageType.EXPLOSION).withDamageLocation(mob.getLocation()).build();
        double health = mob.getHealth();
        try {
            mob.setNoDamageTicks(0);
            // Compare equal raw inputs to armour, whose absorption is nonlinear.
            mob.damage(7, source);
            double expected = health - mob.getHealth();
            mob.setHealth(health);
            mob.setNoDamageTicks(0);
            trial = mob.getUniqueId();
            mob.damage(10, source);
            double reduced = health - mob.getHealth();
            if (expected <= 0 || Math.abs(reduced - expected) > .01)
                throw new IllegalStateException("Résistance incorrecte : " + reduced + " au lieu de " + expected);
            return "résistance aux explosions vérifiée";
        } finally {
            trial = null;
            mob.setNoDamageTicks(0);
            mob.setHealth(health);
        }
    }
}
