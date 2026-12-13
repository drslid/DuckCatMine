package org.duckcatmine.apocalypse.infection;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;

/** NEXUS-13 infection: one countdown per life, measured on the scenario clock, never on server ticks. */
public final class InfectionService implements Listener {
    private static final class Active {
        final UUID player;
        final String run;
        final long startedAt;
        final long deadline;
        final InfectionSymptoms.State symptoms = new InfectionSymptoms.State();
        long lastRemaining = Long.MAX_VALUE;
        long shownSecond = -1;
        int shownPercent = -1;
        long retryAt;
        final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);

        Active(UUID player, String run, long startedAt, long deadline) {
            this.player = player;
            this.run = run;
            this.startedAt = startedAt;
            this.deadline = deadline;
        }
    }

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Active> active = new HashMap<>();
    private final Random random = new Random();
    private final InfectionSymptoms symptoms;

    public InfectionService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        symptoms = new InfectionSymptoms(plugin, random);
    }

    public void load() {
        for (Store.InfectionRow row : plugin.database().call(Store::activeInfections)) {
            active.put(row.player(), new Active(row.player(), row.runId(), row.startedAt(), row.deadline()));
        }
    }

    public int count() {
        return active.size();
    }

    public boolean isInfected(UUID id) {
        return active.containsKey(id);
    }

    public Long remaining(UUID id) {
        Active infection = active.get(id);
        return infection == null ? null : Math.max(0, infection.deadline - plugin.clock().now());
    }

    public int percent(UUID id) {
        Active infection = active.get(id);
        return infection == null ? 0 : InfectionRules.percent(infection.startedAt, infection.deadline, plugin.clock().now());
    }

    /** Mirror the displayed symptoms of this life, never a hidden or suspended timer. */
    public InfectionRules.Stage visibleStage(Player player) {
        Active infection = active.get(player.getUniqueId());
        if (infection == null || !infection.run.equals(plugin.sessions().runOf(player)))
            return InfectionRules.Stage.INCUBATION;
        return InfectionRules.visibleStage(infection.shownPercent, infection.deadline, plugin.clock().now());
    }

    /** A lethal hit can land between the deadline and the next quarter-second pulse. */
    public boolean terminal(UUID id, String run, long now) {
        Active infection = active.get(id);
        return infection != null && infection.run.equals(run) && now >= infection.deadline;
    }

    public String symptomsTest(Location base) { return symptoms.test(base); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        ApocalypseConfig.Archetype archetype = plugin.settings().archetype(plugin.mobs().archetypeOf(event.getDamager()));
        if (archetype == null || plugin.mobs().slamming() || !plugin.threat().exposed(player)) return;
        double absorbed = event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)
                ? -event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION) : 0;
        if (!InfectionRules.reachedPlayer(event.getFinalDamage(), absorbed)) return;
        if (!InfectionRules.bites(Math.min(1, archetype.biteChance() * plugin.settings().infection().biteMultiplier()), random.nextDouble())) return;
        infect(player, false);
    }

    /** A tainted drink may start an infection, never extend the current life by resetting its timer. */
    public void drinkContaminated(Player player) {
        if (!plugin.threat().exposed(player) || isInfected(player.getUniqueId())) return;
        if (InfectionRules.contaminatedDrink(plugin.settings().infection().biteMultiplier(), random.nextDouble()))
            infect(player, true);
    }

    private void infect(Player player, boolean water) {
        UUID id = player.getUniqueId();
        String run = plugin.sessions().runOf(player);
        if (run == null) return;
        long now = plugin.clock().now();
        long duration = plugin.settings().infection().durationMs();
        Active current = active.get(id);
        boolean restart = current != null && current.run.equals(run);
        if (restart && (!plugin.settings().infection().repeatedBitesResetTimer()
                || !InfectionRules.curable(now, current.deadline))) return;
        if (current != null) hide(player);
        Active infection = new Active(id, run, now, now + duration);
        active.put(id, infection);
        long deadline = infection.deadline;
        plugin.database().submit(c -> {
            if (restart) Store.restartInfection(c, run, now, deadline);
            else Store.insertInfection(c, run, id, now, deadline);
            return null;
        });
        display(player, infection, now);
        if (restart) {
            Text.warn(player, "Nouvelle morsure · L’infection repart à 0 %. Tu dois toujours prendre un antidote.");
            return;
        }
        plugin.events().add(water ? "infection" : "bite", player.getName() + (water ? " a bu de l’eau contaminée" : " a été mordu"));
        player.sendActionBar(Component.text("Infection · Trouve un antidote avant la fin du compte à rebours.", NamedTextColor.RED));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 0.7f, 0.8f);
        Text.warn(player, (water ? "L’eau t’a infecté. " : "Tu as été mordu. ")
                + "Termine un antidote NEXUS avant 100 % pour éviter la zombification.");
        Text.info(player, "Antidotes : pharmacies, hôpital, laboratoire, ou poste médical (sérum + inhibiteur + seringue)."
                + " /apocalypse guide indique la pharmacie la plus proche.");
    }

    public void tick() {
        if (!plugin.clock().running()) {
            for (Active infection : active.values()) {
                if (infection.shownPercent < 0) continue;
                Player player = plugin.getServer().getPlayer(infection.player);
                if (player != null) hide(player);
            }
            return;
        }
        long now = plugin.clock().now();
        for (Active infection : List.copyOf(active.values())) {
            long remaining = infection.deadline - now;
            Player player = plugin.getServer().getPlayer(infection.player);
            boolean held = player != null && plugin.sessions().isSurvivor(player);
            if (held && !infection.run.equals(plugin.sessions().runOf(player))) {
                end(infection.player);
                continue;
            }
            if (remaining <= 0) {
                expire(infection, player, held);
                continue;
            }
            if (held && playing(player)) display(player, infection, now);
            else if (player != null && infection.shownPercent >= 0) hide(player);
        }
    }

    private boolean playing(Player player) {
        return !player.isDead() && player.getGameMode() == GameMode.SURVIVAL
                && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player);
    }

    private void expire(Active infection, Player player, boolean held) {
        if (held) {
            if (!player.isDead()) plugin.deaths().killByInfection(player);
            return;
        }
        long now = plugin.clock().now();
        if (now < infection.retryAt) return;
        infection.retryAt = now + 5_000;
        try {
            if (plugin.deaths().offlineInfectionDeath(infection.player, infection.run, infection.deadline))
                end(infection.player);
        } catch (PersistenceException | IllegalStateException e) {
            plugin.getLogger().log(Level.WARNING, "Échéance hors jeu reportée", e);
        }
    }

    private void display(Player player, Active infection, long now) {
        long remaining = infection.deadline - now;
        int percent = InfectionRules.percent(infection.startedAt, infection.deadline, now);
        long second = Math.ceilDiv(remaining, 1000L);
        boolean first = infection.shownPercent < 0;
        var stage = InfectionRules.stage(percent);
        boolean refresh = first || stage != InfectionRules.stage(infection.shownPercent);
        if (second != infection.shownSecond || percent != infection.shownPercent) {
            infection.shownSecond = second;
            infection.shownPercent = percent;
            infection.bar.name(Component.text("Infection " + percent + " % · " + InfectionRules.stageLabel(percent)
                    + " · Antidote " + Durations.clock(remaining), NamedTextColor.RED));
            infection.bar.progress(percent / 100f);
            if (first) player.showBossBar(infection.bar);
        }
        symptoms.update(player, infection.symptoms, stage, now);
        if (refresh) plugin.handLight().refreshEffects(player);
        int warning = InfectionRules.crossedWarning(infection.lastRemaining, remaining);
        infection.lastRemaining = remaining;
        if (warning == 0) return;
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.45f, warning == 30 ? 0.8f : 1.4f);
        player.sendActionBar(Component.text("Infection · Antidote dans " + Durations.clock(remaining) + " au plus tard", NamedTextColor.RED));
    }

    /** One dose, consumed only when the cure is validated before the deadline. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (!ItemRegistry.ANTIDOTE.equals(plugin.items().idOf(event.getItem()))) return;
        Player player = event.getPlayer();
        if (!plugin.sessions().isSurvivor(player)) {
            event.setCancelled(true);
            return;
        }
        Active infection = active.get(player.getUniqueId());
        if (infection == null || !infection.run.equals(plugin.sessions().runOf(player))) {
            event.setCancelled(true);
            Text.info(player, "Tu n'es pas infecté : la dose est conservée. L'antidote ne protège pas à l'avance.");
            return;
        }
        if (!cure(player)) {
            event.setCancelled(true);
            return;
        }
        Text.good(player, "Antidote administré à temps : l'infection est stoppée. Tes blessures, elles, restent à soigner.");
    }

    /** Validated cure of the current life's infection, before its deadline; false when there is nothing (left) to cure. */
    public boolean cure(Player player) {
        Active infection = active.get(player.getUniqueId());
        if (infection == null || !infection.run.equals(plugin.sessions().runOf(player))) return false;
        long now = plugin.clock().now();
        if (!InfectionRules.curable(now, infection.deadline)) return false;
        end(player.getUniqueId());
        String run = infection.run;
        plugin.database().submit(c -> {
            Store.resolveInfection(c, run, "CURED", now);
            return null;
        });
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
        plugin.events().add("cure", "L’infection de " + player.getName() + " a été soignée à temps");
        return true;
    }

    public void show(Player player) {
        Active infection = active.get(player.getUniqueId());
        if (infection == null || !plugin.sessions().isSurvivor(player) || !infection.run.equals(plugin.sessions().runOf(player))
                || !plugin.clock().running() || !playing(player)) return;
        long now = plugin.clock().now();
        if (now < infection.deadline) display(player, infection, now);
    }

    public void hide(Player player) {
        Active infection = active.get(player.getUniqueId());
        if (infection == null) return;
        symptoms.clear(player, infection.symptoms);
        player.hideBossBar(infection.bar);
        infection.shownPercent = -1;
        plugin.handLight().refreshEffects(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangeWorld(PlayerChangedWorldEvent event) {
        if (!plugin.scenario().isScenarioWorld(event.getPlayer().getWorld())) hide(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) { hide(event.getPlayer()); }

    public void hideAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) hide(player);
    }

    /** The life ended: the infection ends with it and the next life starts healthy. */
    public void end(UUID id) {
        Player player = plugin.getServer().getPlayer(id);
        if (player != null) hide(player);
        active.remove(id);
    }

    /** New game: the lives ended in the database, the timers stop here. */
    public void clearAll() {
        for (UUID id : java.util.List.copyOf(active.keySet())) end(id);
    }

    /** Remaining seconds of every running bite, by player. */
    public Map<UUID, Long> remainingAll() {
        Map<UUID, Long> result = new HashMap<>();
        long now = plugin.clock().now();
        active.forEach((id, infection) -> result.put(id, Math.ceilDiv(Math.max(0, infection.deadline - now), 1000)));
        return result;
    }
}
