package org.duckcatmine.apocalypse.scenario;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Personal start-of-life protection and the guard against command-given effects. */
public final class ProtectionListener implements Listener {
    private final DuckCatApocalypse plugin;

    public ProtectionListener(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public static Player attacker(Entity damager) {
        if (damager instanceof Player player) return player;
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) return player;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && plugin.sessions().isSurvivor(victim)
                && plugin.mobs().isScenarioMob(event.getDamager()) && plugin.protection().isProtected(victim)) {
            event.setCancelled(true);
            return;
        }
        Player attacker = attacker(event.getDamager());
        if (attacker == null || !plugin.sessions().isSurvivor(attacker)) return;
        plugin.protection().endByAction(attacker);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent event) {
        if (event.getCause() == EntityPotionEffectEvent.Cause.COMMAND && event.getEntity() instanceof Player player
                && plugin.sessions().isSurvivor(player) && event.getNewEffect() != null) {
            event.setCancelled(true);
        }
    }
}
