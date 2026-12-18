package org.duckcatmine.apocalypse.survival;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent.Action;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.items.ItemRegistry;

/** The native nausea is the only timer. Its origin is specific to one survivor life. */
public final class Intoxication implements Listener {
    private final DuckCatApocalypse plugin;
    private record Sip(int tick, boolean beer) {}
    private final Map<UUID, Sip> pending = new HashMap<>();

    public Intoxication(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Paper fires this before applying the consumable's effects, even for the last bottle. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        var player = event.getPlayer();
        var item = event.getItem();
        if (plugin.items().isAlcoholicDrink(item) && plugin.sessions().canAssist(player))
            pending.put(player.getUniqueId(), new Sip(Bukkit.getCurrentTick(), plugin.items().is(item, ItemRegistry.BEER)));
    }

    static boolean fromBottle(Cause cause, int elapsed, int duration, int amplifier) {
        return (cause == Cause.FOOD || cause == Cause.POTION_DRINK) && elapsed == 0
                && duration == ItemRegistry.DRUNK_TICKS && amplifier == 0;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getModifiedType() != PotionEffectType.NAUSEA) return;
        var sip = pending.remove(player.getUniqueId());
        // ProfileCodec swaps effects while the survivor's remaining duration is stored separately.
        if (!plugin.sessions().isSurvivor(player) || plugin.sessions().isTransitioning(player)) return;
        if (event.getAction() == Action.CHANGED && !event.isOverride()) return;
        var data = player.getPersistentDataContainer();
        var effect = event.getNewEffect();
        if (effect == null || sip == null || !fromBottle(event.getCause(), Bukkit.getCurrentTick() - sip.tick(),
                effect.getDuration(), effect.getAmplifier()) || !plugin.sessions().canAssist(player)) {
            data.remove(plugin.keys().drunkRun);
            return;
        }
        data.set(plugin.keys().drunkRun, PersistentDataType.STRING, plugin.sessions().runOf(player));
        String message = "Ivresse · 60 s · Dégâts reçus −50 %";
        if (plugin.settings().play().survival().thirst())
            message += sip.beer() ? " · Hydratation · " + Math.round(plugin.thirst().level(player) * 100) + " %"
                    : " · Ne désaltère pas";
        player.sendActionBar(Component.text(message, NamedTextColor.GOLD));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { pending.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        var player = event.getEntity();
        pending.remove(player.getUniqueId());
        if (plugin.sessions().isSurvivor(player)) player.getPersistentDataContainer().remove(plugin.keys().drunkRun);
    }

    static boolean active(String markedRun, String currentRun, int remaining) {
        return markedRun != null && markedRun.equals(currentRun) && remaining > 0 && remaining <= ItemRegistry.DRUNK_TICKS;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getCause() == DamageCause.KILL
                || event.getCause() == DamageCause.SUICIDE) return;
        var effect = player.getPotionEffect(PotionEffectType.NAUSEA);
        if (effect == null || !plugin.sessions().canAssist(player)
                || !active(player.getPersistentDataContainer().get(plugin.keys().drunkRun, PersistentDataType.STRING),
                        plugin.sessions().runOf(player), effect.getDuration())) return;
        halve(event);
    }

    /** Preserve armour calculations and the original hit for the vanilla invulnerability window. */
    @SuppressWarnings("deprecation")
    static void halve(EntityDamageEvent event) {
        double absorbed = event.isApplicable(DamageModifier.ABSORPTION)
                ? Math.max(0, -event.getDamage(DamageModifier.ABSORPTION)) : 0;
        double reduction = (event.getFinalDamage() + absorbed) / 2;
        if (reduction <= 0) return;
        var modifier = event.isApplicable(DamageModifier.MAGIC) ? DamageModifier.MAGIC : DamageModifier.BASE;
        event.setDamage(modifier, event.getDamage(modifier) - reduction);
        if (absorbed > 0) event.setDamage(DamageModifier.ABSORPTION, -absorbed / 2);
    }
}
