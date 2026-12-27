package org.duckcatmine.apocalypse.mobs;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

public final class MobListener implements Listener {
    private final DuckCatApocalypse plugin;

    public MobListener(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Only the director spawns hostile creatures in Ground Zero; administrators keep commands and eggs. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!(event.getEntity() instanceof Enemy) || !plugin.scenario().isScenarioWorld(event.getLocation().getWorld())) return;
        switch (event.getSpawnReason()) {
            case CUSTOM, COMMAND, SPAWNER_EGG -> {
            }
            default -> event.setCancelled(true);
        }
    }

    /** Includes both powder-snow and underwater conversions of the native cold variant. */
    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (plugin.mobs().isScenarioMob(event.getEntity())) event.setCancelled(true);
    }

    /** Cold walkers keep the melee role. */
    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Entity source && plugin.mobs().isFrostbite(source))
            event.setCancelled(true);
    }

    private boolean protectedFromCold(Entity target) {
        if (!plugin.cold().active() || !plugin.scenario().isScenarioWorld(target.getWorld())) return true;
        return target instanceof Player player && (!plugin.horror().eligible(player)
                || plugin.sessions().isTransitioning(player) || plugin.intro().playing(player));
    }

    @EventHandler(ignoreCancelled = true)
    public void onColdHit(EntityDamageByEntityEvent event) {
        if (plugin.mobs().isFrostbite(event.getDamager()) && protectedFromCold(event.getEntity()))
            event.setCancelled(true);
    }

    /** Paper 26.3 ignores Zombie#setShouldBurnInDay; sunlight ignites through a plain EntityCombustEvent. */
    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (event instanceof EntityCombustByBlockEvent || event instanceof EntityCombustByEntityEvent) return;
        if (plugin.mobs().isScenarioMob(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        LivingEntity target = event.getTarget();
        if (target == null) return;
        if (plugin.threat().marching(event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getEntity() instanceof Mob mob) || !plugin.mobs().isScenarioMob(mob)) return;
        if (!(target instanceof Player player)) {
            if (plugin.mobs().distracted(mob) || plugin.mobs().obscured(mob, target)) event.setCancelled(true);
            return;
        }
        // Retaliation and scripted targeting obey the same line of sight as ordinary acquisition.
        if (!plugin.sessions().isSurvivor(player)
                || plugin.protection().isProtected(player) || !plugin.mobs().canSee(mob, player)) {
            event.setCancelled(true);
        }
    }

    /** A native swing can land before the next perception tick. Already launched projectiles remain physical. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || plugin.mobs().slamming()
                || !(event.getDamager() instanceof Mob mob) || !(event.getEntity() instanceof LivingEntity target)
                || !plugin.mobs().isScenarioMob(mob)) return;
        if (target instanceof Player player && plugin.resonant().striking(mob, player)) return;
        if (target instanceof Player player && plugin.metro().sheltered(player)
                || !plugin.mobs().canSee(mob, target)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent event) {
        if (event.getFinalDamage() <= 0 || !plugin.mobs().isScenarioMob(event.getEntity())) return;
        plugin.mobs().damaged(event.getEntity());
        if (event.getEntity() instanceof Mob mob && plugin.mobs().voices(mob) && event.getFinalDamage() < mob.getHealth()) {
            if (plugin.mobs().windingUp(mob) && "howler".equals(plugin.mobs().archetypeOf(mob))) return;
            var sound = mob.getHurtSound(event.getDamageSource());
            if (sound != null) InfectedAudio.VOICE.play(mob.getEyeLocation(), sound, .9f, mob.getSoundPitch());
        }
    }

    /** A cold walker may freeze an eligible target. A cosmetic husk never inflicts hunger. */
    @EventHandler(ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent event) {
        if (event.getNewEffect() != null && plugin.mobs().isFrostbite(event.getSource()) && protectedFromCold(event.getEntity()))
            event.setCancelled(true);
        if (event.getCause() == EntityPotionEffectEvent.Cause.ATTACK && event.getModifiedType() == PotionEffectType.HUNGER
                && plugin.scenario().isScenarioWorld(event.getEntity().getWorld())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!plugin.mobs().isScenarioMob(event.getEntity())) return;
        LivingEntity mob = event.getEntity();
        if (plugin.mobs().voices(mob)) {
            event.setShouldPlayDeathSound(false);
            var sound = mob.getDeathSound();
            if (sound != null && !"bloated".equals(plugin.mobs().archetypeOf(mob)))
                InfectedAudio.VOICE.play(mob.getEyeLocation(), sound, 1f, mob.getSoundPitch());
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        // The revenant only releases its existing bag. It has no ordinary loot or repeatable kill reward.
        if (plugin.bags().isCarrier(event.getEntity())) return;
        plugin.loot().reward(event);
        var species=EstuarySpecies.of(mob);
        if(species!=null && mob.getKiller()!=null && plugin.sessions().isSurvivor(mob.getKiller())
                && java.util.concurrent.ThreadLocalRandom.current().nextInt(5)==0)
            event.getDrops().add(plugin.items().create(species.reward,1));
        plugin.progress().onKill(event.getEntity(), plugin.settings().archetype(plugin.mobs().archetypeOf(event.getEntity())));
        plugin.mobs().forget(event.getEntity().getUniqueId());
    }

    /** Unloading a district or pausing a run never counts as a kill. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResonantDeath(EntityDeathEvent event) {
        plugin.resonant().death(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onRemove(EntityRemoveFromWorldEvent event) {
        plugin.mobs().forget(event.getEntity().getUniqueId());
        plugin.loot().forget(event.getEntity().getUniqueId());
        plugin.progress().forget(event.getEntity().getUniqueId());
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void mutation(EntityDamageByEntityEvent event) {
        if(event.getFinalDamage()<=0 || !(event.getEntity() instanceof Player p)
                || !plugin.sessions().isSurvivor(p) || !(event.getDamager() instanceof Mob m)) return;
        var species=EstuarySpecies.of(m);
        if(species!=null) species.attack(p);
    }
}
