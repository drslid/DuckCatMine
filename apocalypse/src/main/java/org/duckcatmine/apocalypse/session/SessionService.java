package org.duckcatmine.apocalypse.session;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.survival.SurvivalJournal;
import org.duckcatmine.apocalypse.journal.OpState;
import org.duckcatmine.apocalypse.journal.OpType;
import org.duckcatmine.apocalypse.journal.PlayerOp;
import org.duckcatmine.apocalypse.journal.RecoveryPlanner;
import org.duckcatmine.apocalypse.persistence.Database;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.ScenarioService;

/**
 * Owns the profile swap between classic survival and Ground Zero. A player always holds exactly one
 * profile in game; the other one lives in the database. Every swap is journaled (see RecoveryPlanner).
 */
public final class SessionService {
    public enum Profile { CLASSIC, APOCALYPSE }

    public static final String BYPASS = "duckcat.apocalypse.bypass";
    static final String CLASSIC_KIND = "CLASSIC";
    static final String SURVIVOR_KIND = "APOCALYPSE";

    private record Entry(long seq, String run, byte[] survivor, boolean inconsistent) {
    }

    private record Exit(long seq, byte[] classic) {
    }

    private record Leaving(Location from, long deadline) {
    }

    private final DuckCatApocalypse plugin;
    private final Set<UUID> transitioning = new HashSet<>();
    private final Set<UUID> pendingJoins = new HashSet<>();
    private final java.util.Map<UUID, Leaving> leaving = new java.util.HashMap<>();

    public SessionService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public Profile profile(Player player) {
        String value = player.getPersistentDataContainer().get(plugin.keys().profile, PersistentDataType.STRING);
        return Profile.APOCALYPSE.name().equals(value) ? Profile.APOCALYPSE : Profile.CLASSIC;
    }

    public String runOf(Player player) {
        return player.getPersistentDataContainer().get(plugin.keys().run, PersistentDataType.STRING);
    }

    public long appliedSeq(Player player) {
        Long value = player.getPersistentDataContainer().get(plugin.keys().appliedSeq, PersistentDataType.LONG);
        return value == null ? 0 : value;
    }

    /** Ground Zero generation of the player's survivor position (1 for players from before rebuilds existed). */
    private int epoch(Player player) {
        Integer value = player.getPersistentDataContainer().get(plugin.keys().worldEpoch, PersistentDataType.INTEGER);
        return value == null ? 1 : value;
    }

    public void stampEpoch(Player player) {
        player.getPersistentDataContainer().set(plugin.keys().worldEpoch, PersistentDataType.INTEGER, plugin.scenario().epoch());
    }

    /** Holds the survivor profile and stands in Ground Zero. */
    public boolean isSurvivor(Player player) {
        return profile(player) == Profile.APOCALYPSE && plugin.scenario().isScenarioWorld(player.getWorld());
    }

    /** Shared by the panel snapshot and its admin actions. Recheck on the main thread at dispatch. */
    public boolean canAssist(Player player) {
        return player != null && player.isOnline() && !player.isDead() && plugin.scenario().isEnabled()
                && plugin.clock().running() && plugin.database().healthy() && isSurvivor(player)
                && !isTransitioning(player) && !isJoining(player) && !plugin.intro().playing(player)
                && runOf(player) != null;
    }

    public boolean isTransitioning(Player player) {
        return transitioning.contains(player.getUniqueId());
    }

    public boolean isJoining(Player player) { return pendingJoins.contains(player.getUniqueId()); }

    /** Teleport performed by the scenario itself; the boundary guard lets it through. */
    public boolean teleport(Player player, Location target) {
        transitioning.add(player.getUniqueId());
        try {
            return player.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN);
        } finally {
            transitioning.remove(player.getUniqueId());
        }
    }

    /** Writes the in-game half of an operation to the player file, which then proves it happened. */
    public void markApplied(Player player, Profile profile, String run, long seq) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        data.set(plugin.keys().profile, PersistentDataType.STRING, profile.name());
        if (run == null) data.remove(plugin.keys().run);
        else data.set(plugin.keys().run, PersistentDataType.STRING, run);
        data.set(plugin.keys().appliedSeq, PersistentDataType.LONG, Math.max(seq, appliedSeq(player)));
        player.saveData();
    }

    public void join(Player player) {
        ScenarioService scenario = plugin.scenario();
        if (!scenario.isEnabled() || scenario.world() == null) {
            Text.error(player, "Ground Zero est fermé pour le moment.");
            return;
        }
        if (scenario.isScenarioWorld(player.getWorld())) {
            Text.info(player, "Tu es déjà dans Ground Zero.");
            return;
        }
        if (profile(player) == Profile.APOCALYPSE) {
            enforce(player);
            return;
        }
        if (player.isDead()) return;
        if (!plugin.database().healthy()) {
            Text.error(player, "Sauvegarde du scénario indisponible : entrée refusée pour protéger tes objets.");
            return;
        }
        UUID id = player.getUniqueId();
        if (!pendingJoins.add(id)) return;
        Text.info(player, "Préparation de Ground Zero…");
        plugin.drops().pick(scenario.world()).whenComplete((drop, error) -> {
            if (!plugin.isEnabled()) return;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!pendingJoins.remove(id) || !player.isOnline()) return;
                if (error != null) Text.error(player, "Emplacement de départ indisponible : réessaie.");
                else enter(player, drop, false);
            });
        });
    }

    /** Explicit group choice relocates a saved life too, preserving its inventory and progression. */
    public void joinTogether(Player player, Location drop) {
        if (!player.isOnline() || isJoining(player) || !plugin.database().healthy()) return;
        enter(player, drop, true);
    }

    private void enter(Player player, Location drop, boolean together) {
        ScenarioService scenario = plugin.scenario();
        if (!scenario.isEnabled() || scenario.world() == null || scenario.isScenarioWorld(player.getWorld())
                || profile(player) != Profile.CLASSIC || player.isDead()) return;
        UUID id = player.getUniqueId();
        player.closeInventory();
        if (player.isInsideVehicle()) player.leaveVehicle();
        ProfileSnapshot classic = ProfileCodec.capture(player);
        long now = plugin.clock().now();
        long applied = appliedSeq(player);
        String name = player.getName();
        String scenarioId = plugin.settings().scenario().id();
        Entry entry;
        try {
            entry = plugin.database().call(c -> {
                Store.ensurePlayer(c, id, name, applied);
                long seq = Store.nextSeq(c, id);
                // Never overwrite the proof of a rescue whose acknowledgement is still pending.
                for (PlayerOp op : Store.pendingOps(c, id)) {
                    if (op.type() == OpType.LEAVE && Store.EXTRACTION.equals(op.payload())) {
                        if (op.seq() > applied) throw new java.sql.SQLException("Extraction non résolue, reconnexion requise");
                        Store.confirmExtraction(c, id, op.seq());
                    }
                }
                Store.insertOp(c, id, seq, OpType.ENTER, null, now);
                Store.putProfile(c, id, CLASSIC_KIND, null, classic.encode(), now, seq);
                byte[] stored = Store.profile(c, id, SURVIVOR_KIND);
                Store.PlayerRow row = Store.player(c, id);
                Store.RunRow run = row.currentRun() == null ? null : Store.run(c, row.currentRun());
                if (stored != null && run != null && run.alive()) return new Entry(seq, run.id(), stored, false);
                if (stored != null) return new Entry(seq, null, null, true);
                String fresh = UUID.randomUUID().toString();
                Store.createRun(c, id, fresh, scenarioId, now);
                return new Entry(seq, fresh, null, false);
            });
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Entrée de " + name + " refusée : écriture impossible", e);
            Text.error(player, "Entrée impossible : sauvegarde indisponible. Rien n'a changé.");
            return;
        }
        if (entry.inconsistent()) {
            plugin.getLogger().severe("Profil de survie de " + name + " rattaché à une vie terminée : entrée bloquée pour examen.");
            rollbackSwap(id, entry.seq(), CLASSIC_KIND);
            Text.error(player, "Ta sauvegarde de survie demande une vérification : préviens un administrateur.");
            return;
        }
        ProfileSnapshot survivor = entry.survivor() == null ? null : ProfileSnapshot.decode(entry.survivor());
        boolean intro = !together && survivor == null && plugin.intro().enabled() && !plugin.intro().seen(id);
        Location target = survivor == null ? null : ProfileCodec.location(survivor);
        if (survivor == null && drop != null && scenario.isScenarioWorld(drop.getWorld())) target = drop;
        else if (target == null || !scenario.isScenarioWorld(target.getWorld()) || epoch(player) != scenario.epoch()) target = scenario.refugeSpawn();
        if (intro) target = scenario.refugeSpawn();
        if (together && drop != null && scenario.isScenarioWorld(drop.getWorld())) target = drop;
        if (!teleport(player, target)) {
            rollbackSwap(id, entry.seq(), CLASSIC_KIND);
            Text.error(player, "Téléportation refusée : rien n'a changé.");
            return;
        }
        stampEpoch(player);
        if (survivor == null) ProfileCodec.resetForNewLife(player);
        else ProfileCodec.apply(player, survivor);
        player.setGameMode(GameMode.SURVIVAL);
        markApplied(player, Profile.APOCALYPSE, entry.run(), entry.seq());
        long seq = entry.seq();
        plugin.database().submit(c -> {
            Store.setOpState(c, id, seq, OpState.DONE);
            Store.deleteProfileBefore(c, id, SURVIVOR_KIND, seq);
            return null;
        });
        plugin.drops().giveKit(player, null);
        if (survivor == null) {
            if (intro) {
                Location after = drop;
                plugin.intro().play(player, () -> afterIntro(player, after));
            } else {
                announceDrop(player);
                plugin.protection().start(player);
            }
        } else {
            Text.good(player, "Retour dans Ground Zero : ta survie reprend où tu l'avais laissée.");
            Text.warn(player, scenario.rulesLine());
            player.sendMessage(SurvivalJournal.link());
            plugin.protection().start(player);
        }
        plugin.events().add("join", player.getName() + (survivor == null ? " commence une nouvelle vie" : " revient dans Ground Zero"));
        if (survivor == null) plugin.progress().startLife(player);
        else plugin.progress().applyProfile(player, survivor.health());
        Text.info(player, plugin.threat().waveSummary());
        Text.info(player, plugin.progress().waveBonus());
        plugin.infections().show(player);
        plugin.bags().remind(player);
    }

    private void announceDrop(Player player) {
        Text.warn(player, "Nouvelle vie dans Ground Zero. Avance accroupi pour fouiller les environs en silence.");
        Text.info(player, "Pour mettre ton butin à l’abri en fin de sortie, repère la balise avec /apoc extraction.");
        Text.info(player, "En cas d’infection, tu as " + Durations.clock(plugin.settings().infection().durationMs())
                + " pour finir un antidote. Après ta mort, ton sac reste sur place pendant "
                + Durations.clock(plugin.settings().death().bagLifetimeMs()) + ".");
        Text.warn(player, plugin.scenario().rulesLine());
        player.sendMessage(SurvivalJournal.link());
    }

    /** End of the first introduction: the survivor wakes up at the drop point (if still waiting in the refuge). */
    private void afterIntro(Player player, Location drop) {
        if (!player.isOnline() || player.isDead() || !isSurvivor(player)) return;
        if (drop != null && plugin.scenario().isScenarioWorld(drop.getWorld()) && plugin.scenario().inRefuge(player.getLocation())) teleport(player, drop);
        announceDrop(player);
        plugin.protection().start(player);
    }

    /** Introduction interrupted by a disconnection: it plays again, then the drop. */
    private void resumeIntro(Player player) {
        ScenarioService scenario = plugin.scenario();
        if (!plugin.intro().enabled() || plugin.intro().playing(player) || !scenario.inRefuge(player.getLocation())
                || plugin.intro().seen(player.getUniqueId())) return;
        plugin.intro().play(player, () -> plugin.drops().pick(scenario.world()).whenComplete((at, error) ->
                plugin.getServer().getScheduler().runTask(plugin, () -> afterIntro(player, error == null ? at : null))));
    }

    /**
     * Leaving on request: at once in the refuge, elsewhere after a few seconds standing still without fighting. Never
     * with a running bite. The life and the position are kept for the return.
     */
    public void requestLeave(Player player) {
        UUID id = player.getUniqueId();
        if (plugin.extraction().participating(id)) {
            Text.warn(player, "Pour renoncer à l’extraction, utilise /apoc extraction annuler.");
            return;
        }
        if (profile(player) != Profile.APOCALYPSE) {
            Text.info(player, "Tu n'es pas dans Ground Zero.");
            return;
        }
        if (player.isDead() || !plugin.scenario().isScenarioWorld(player.getWorld())) return;
        if (plugin.infections().isInfected(id)) {
            Text.error(player, "Soigne ton infection avec un antidote avant de partir.");
            return;
        }
        int seconds = plugin.settings().play().leaveSeconds();
        if (seconds <= 0 || plugin.scenario().inRefuge(player.getLocation())) {
            leave(player, false, true, true, null);
            return;
        }
        if (leaving.containsKey(id)) {
            Text.info(player, "Départ déjà en cours : reste immobile.");
            return;
        }
        leaving.put(id, new Leaving(player.getLocation().clone(), System.currentTimeMillis() + seconds * 1000L));
        Text.warn(player, "Départ dans " + seconds + " s : reste immobile et ne te bats pas. Ta vie et ta position sont gardées pour ton retour.");
    }

    /** Moving, fighting or getting hurt cancels a departure in progress. */
    public void cancelLeave(Player player, String reason) {
        if (leaving.remove(player.getUniqueId()) != null) Text.warn(player, "Départ annulé : " + reason + ".");
    }

    /** Every 5 ticks: countdowns of departures. */
    public void tickLeaves() {
        if (leaving.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (java.util.Map.Entry<UUID, Leaving> entry : java.util.Map.copyOf(leaving).entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            Leaving pending = entry.getValue();
            if (player == null || player.isDead() || !isSurvivor(player)) {
                leaving.remove(entry.getKey());
                continue;
            }
            if (!player.getWorld().equals(pending.from().getWorld()) || player.getLocation().distanceSquared(pending.from()) > 4) {
                cancelLeave(player, "tu as bougé");
                continue;
            }
            if (plugin.infections().isInfected(player.getUniqueId())) {
                cancelLeave(player, "tu es infecté");
                continue;
            }
            long left = pending.deadline() - now;
            if (left > 0) {
                player.sendActionBar(net.kyori.adventure.text.Component.text("Départ dans " + Math.ceilDiv(left, 1000L) + " s…",
                        net.kyori.adventure.text.format.NamedTextColor.YELLOW));
                continue;
            }
            leaving.remove(entry.getKey());
            leave(player, false, true, true, null);
        }
    }

    /** An administrator sends a survivor back to classic survival; the Ground Zero life is kept. */
    public boolean evacuate(Player player) {
        if (profile(player) != Profile.APOCALYPSE || player.isDead()) return false;
        return leave(player, true, true, true,
                "Un administrateur t'a ramené dans ta survie habituelle. Ta vie Ground Zero est sauvegardée pour ton retour.");
    }

    /** Voluntary exits are only possible from the refuge and never with an active bite. */
    public boolean leave(Player player, boolean forced, boolean move) {
        return leave(player, forced, move, false, null);
    }

    private boolean leave(Player player, boolean forced, boolean move, boolean anywhere, String farewell) {
        return leave(player, forced, move, anywhere, farewell, null);
    }

    /** A successful extraction saves the same living profile at the Refuge, with no transfer into classic survival. */
    public boolean extract(Player player, String expectedRun) {
        if (expectedRun == null || !expectedRun.equals(runOf(player)) || !isSurvivor(player)
                || isTransitioning(player) || !player.isOnline() || !plugin.scenario().isEnabled()) return false;
        return leave(player, false, true, true, "Extraction réussie. Ton butin t’attend au Refuge dans Ground Zero.", expectedRun);
    }

    private boolean leave(Player player, boolean forced, boolean move, boolean anywhere, String farewell, String extractionRun) {
        UUID id = player.getUniqueId();
        leaving.remove(id);
        if (profile(player) != Profile.APOCALYPSE) {
            if (!forced) Text.info(player, "Tu n'es pas dans Ground Zero.");
            return false;
        }
        if (player.isDead()) return false;
        // A world change can happen during respawn, before PlayerPostRespawnEvent. Finish the
        // recorded death first, while the classic inventory is still safely held in the database.
        if (!plugin.deaths().finishPendingDeath(player)) {
            Text.error(player, "Ta mort doit encore être finalisée : sortie différée pour protéger tes inventaires.");
            return false;
        }
        if (!forced) {
            if (!plugin.scenario().isScenarioWorld(player.getWorld())) return false;
            if (plugin.infections().isInfected(id)) {
                Text.error(player, "Soigne ton infection avec un antidote avant de partir.");
                return false;
            }
            if (!anywhere && !plugin.scenario().inRefuge(player.getLocation())) {
                Text.error(player, "Rejoins le refuge pour quitter Ground Zero, ou utilise /apocalypse leave.");
                return false;
            }
        }
        player.closeInventory();
        if (player.isInsideVehicle()) player.leaveVehicle();
        boolean extracting = extractionRun != null;
        if (extracting && !extractionRun.equals(runOf(player))) return false;
        ProfileSnapshot survivor = extracting ? ProfileCodec.capture(player, plugin.scenario().refugeSpawn()) : ProfileCodec.capture(player);
        long now = plugin.clock().now();
        long applied = appliedSeq(player);
        String run = runOf(player);
        String name = player.getName();
        Exit exit;
        try {
            exit = plugin.database().call(c -> {
                Store.ensurePlayer(c, id, name, applied);
                long seq = Store.nextSeq(c, id);
                Store.insertOp(c, id, seq, OpType.LEAVE, extracting ? Store.EXTRACTION : null, now);
                Store.putLivingSurvivorProfile(c, id, run, survivor.encode(), now, seq);
                return new Exit(seq, Store.profile(c, id, CLASSIC_KIND));
            });
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Sortie de " + name + " impossible : écriture refusée", e);
            if (!forced) Text.error(player, "Sortie impossible : sauvegarde indisponible. Rien n'a changé.");
            return false;
        }
        ProfileSnapshot classic = exit.classic() == null ? null : ProfileSnapshot.decode(exit.classic());
        if (move) {
            Location target = classic == null ? null : ProfileCodec.location(classic);
            if (target == null || plugin.scenario().isScenarioWorld(target.getWorld())) target = plugin.scenario().fallbackExit();
            if (!teleport(player, target)) {
                if (!rollbackSwap(id, exit.seq(), SURVIVOR_KIND) && extracting) {
                    blockUnverifiedSurvivor(player);
                    return false;
                }
                if (!forced) Text.error(player, "Téléportation refusée : rien n'a changé.");
                return false;
            }
        }
        plugin.progress().clear(player);
        if (classic != null) {
            ProfileCodec.apply(player, classic);
        } else {
            plugin.getLogger().warning("Aucun profil classique enregistré pour " + name + " : inventaire classique vide.");
            ProfileCodec.clearCarried(player);
        }
        markApplied(player, Profile.CLASSIC, null, exit.seq());
        long seq = exit.seq();
        if (extracting) {
            plugin.progress().extracted(id);
            try {
                int count = plugin.database().call(c -> Store.confirmExtraction(c, id, seq));
                if (count > 0) Text.good(player, "+" + Store.EXTRACTION_POINTS + " points de progression"
                        + (count == 1 ? " · Schéma débloqué — turbine de jetpack" : count == 2 ? " · Schéma débloqué — jetpack" : ""));
            } catch (PersistenceException e) {
                plugin.getLogger().log(Level.SEVERE, "Confirmation différée de l’extraction " + seq + " de " + name, e);
                Text.warn(player, "Ton butin est sauvegardé. La récompense sera vérifiée à la reconnexion.");
            }
        } else plugin.database().submit(c -> {
            Store.setOpState(c, id, seq, OpState.DONE);
            Store.deleteProfileBefore(c, id, CLASSIC_KIND, seq);
            return null;
        });
        plugin.infections().hide(player);
        plugin.protection().clear(id);
        plugin.events().add("leave", player.getName() + " a quitté Ground Zero");
        Text.good(player, farewell != null ? farewell
                : forced ? "Ground Zero est fermé : tu as retrouvé ta survie habituelle. Ta vie Apocalypse est sauvegardée."
                : "Tu as quitté Ground Zero. Ta vie y reste sauvegardée.");
        return true;
    }

    /**
     * New game: every life still running ends (cause RESET) and nobody keeps Ground Zero items. Stored survivor
     * profiles are dropped; players who logged out inside Ground Zero get a pending death applied at their next
     * connection, without a bag. Classic inventories held for survivors stay untouched. Refused while a survivor is online.
     */
    public String resetAllLives(String actor) {
        for (Player online : plugin.getServer().getOnlinePlayers()) {
            if (profile(online) == Profile.APOCALYPSE)
                return online.getName() + " est dans Ground Zero : attends que tous les survivants soient déconnectés ou sortis.";
        }
        long now = plugin.clock().now();
        String world = plugin.scenario().world() == null ? "ground_zero" : plugin.scenario().world().getName();
        int ended = plugin.database().call(c -> {
            if (Store.pendingExtraction(c)) return -1;
            int count = 0;
            for (Store.RunRow run : Store.aliveRuns(c)) {
                UUID player = run.player();
                String deathId = UUID.randomUUID().toString();
                Store.insertDeath(c, new Store.DeathRow(deathId, player, run.id(), "RESET", world, 0, 0, 0, now, null));
                Store.endRun(c, run.id(), now, deathId);
                Store.resolveInfection(c, run.id(), "ENDED", now);
                if (Store.profile(c, player, SURVIVOR_KIND) != null) {
                    Store.deleteProfile(c, player, SURVIVOR_KIND);
                } else {
                    long seq = Store.nextSeq(c, player);
                    Store.insertOp(c, player, seq, OpType.OFFLINE_DEATH, deathId, now);
                }
                count++;
            }
            org.duckcatmine.apocalypse.threat.ThreatDirector.resetSaved(c);
            Store.audit(c, now, actor, "lives_reset", count + " vie(s) terminée(s)");
            return count;
        });
        if (ended < 0) return "Extraction à vérifier. Le survivant concerné doit se reconnecter avant la réinitialisation.";
        plugin.threat().resetAfterCommit();
        plugin.bags().expireAll();
        plugin.infections().clearAll();
        plugin.events().add("admin", "Nouvelle partie : " + ended + " vie(s) terminée(s) par " + actor);
        plugin.getLogger().info("Nouvelle partie (" + actor + ") : " + ended + " vie(s) terminée(s).");
        return null;
    }

    private boolean rollbackSwap(UUID id, long seq, String writtenKind) {
        try {
            plugin.database().call(c -> {
                Store.deleteProfileWrittenBy(c, id, writtenKind, seq);
                Store.setOpState(c, id, seq, OpState.ROLLED_BACK);
                return null;
            });
            return true;
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Annulation différée à la prochaine connexion (opération " + seq + ")", e);
            return false;
        }
    }

    /** Runs before anything else when a player connects: resolves interrupted operations, then the invariants. */
    public void reconcile(Player player) {
        UUID id = player.getUniqueId();
        long applied = appliedSeq(player);
        List<PlayerOp> pending;
        try {
            boolean infected = plugin.infections().isInfected(id);
            pending = plugin.database().call(c -> {
                if (infected) Store.clearDeparture(c, id);
                return Store.pendingOps(c, id);
            });
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Vérification de " + player.getName() + " impossible", e);
            blockUnverifiedSurvivor(player);
            return;
        }
        for (PlayerOp op : pending) {
            boolean confirmed = RecoveryPlanner.decide(op, applied) == RecoveryPlanner.Action.CONFIRM;
            try {
                switch (op.type()) {
                    case ENTER -> resolveSwap(op, confirmed, SURVIVOR_KIND, CLASSIC_KIND);
                    case LEAVE -> resolveSwap(op, confirmed, CLASSIC_KIND, SURVIVOR_KIND);
                    case BAG_TAKE -> plugin.bags().resolveTake(op, confirmed);
                    case DEATH, OFFLINE_DEATH -> {
                        if (confirmed) plugin.database().call(c -> {
                            Store.setOpState(c, id, op.seq(), OpState.DONE);
                            return null;
                        });
                        else if (!player.isDead()) plugin.deaths().reapply(player, op);
                    }
                }
                plugin.getLogger().info("Reprise de l'opération " + op.type() + " #" + op.seq() + " de " + player.getName()
                        + (confirmed ? " : confirmée." : " : rejouée ou annulée."));
            } catch (PersistenceException e) {
                plugin.getLogger().log(Level.SEVERE, "Reprise de l'opération " + op.seq() + " de " + player.getName() + " impossible", e);
                blockUnverifiedSurvivor(player);
                return;
            }
        }
        enforce(player);
    }

    /** An offline death may already have handed this inventory to a team. Never expose a second copy. */
    private void blockUnverifiedSurvivor(Player player) {
        if (profile(player) == Profile.APOCALYPSE)
            player.kick(net.kyori.adventure.text.Component.text("Vérification du sac impossible. Reconnecte-toi dans un instant."));
    }

    private void resolveSwap(PlayerOp op, boolean confirmed, String consumedKind, String writtenKind) {
        if (confirmed && op.type() == OpType.LEAVE && Store.EXTRACTION.equals(op.payload())) {
            plugin.database().call(c -> Store.confirmExtraction(c, op.player(), op.seq()));
            plugin.progress().extracted(op.player());
            return;
        }
        plugin.database().call(c -> {
            if (confirmed) Store.deleteProfileBefore(c, op.player(), consumedKind, op.seq());
            else Store.deleteProfileWrittenBy(c, op.player(), writtenKind, op.seq());
            Store.setOpState(c, op.player(), op.seq(), confirmed ? OpState.DONE : OpState.ROLLED_BACK);
            return null;
        });
    }

    /** A classic profile never stays in Ground Zero, and a survivor profile never leaves it. */
    public void enforce(Player player) {
        if (player.isDead() || isTransitioning(player)) return;
        ScenarioService scenario = plugin.scenario();
        boolean inside = scenario.isScenarioWorld(player.getWorld());
        if (profile(player) == Profile.CLASSIC) {
            if (inside && !player.hasPermission(BYPASS)) {
                teleport(player, scenario.fallbackExit());
                Text.info(player, "Tu as été raccompagné hors de Ground Zero. Utilise /apocalypse join pour y entrer.");
            }
            return;
        }
        if (!plugin.deaths().finishPendingDeath(player)) return;
        if (!inside) {
            leave(player, true, false);
            return;
        }
        if (!scenario.isEnabled()) {
            leave(player, true, true);
            return;
        }
        if (epoch(player) != scenario.epoch() && teleport(player, scenario.refugeSpawn())) {
            stampEpoch(player);
            Text.warn(player, "Ground Zero a été reconstruit depuis ta dernière visite : tu reprends au refuge avec ce que tu portais.");
        }
        if (player.getGameMode() != GameMode.SURVIVAL) player.setGameMode(GameMode.SURVIVAL);
        plugin.progress().apply(player);
        plugin.infections().show(player);
        plugin.bags().remind(player);
        plugin.drops().giveKit(player, null);
        resumeIntro(player);
    }

    public void evacuateAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (profile(player) == Profile.APOCALYPSE && !player.isDead()) leave(player, true, true);
        }
    }

    /** Last safe position, used for a bag when a death happens away from the game. */
    public void persistPresence(Player player, boolean blocking) {
        if (!isSurvivor(player)) return;
        UUID id = player.getUniqueId();
        String encoded = plugin.safePositions().encoded(id);
        Store.Departure departed = plugin.deaths().departure(player);
        if (encoded == null && departed == null) return;
        String run = runOf(player);
        Database.Work<Void> work = c -> {
            if (encoded != null) Store.setLastSafe(c, id, encoded);
            if (departed != null) Store.saveDeparture(c, id, run, departed);
            return null;
        };
        if (blocking) plugin.database().call(work);
        else plugin.database().submit(work);
    }

    public void forget(Player player) {
        pendingJoins.remove(player.getUniqueId());
        transitioning.remove(player.getUniqueId());
        leaving.remove(player.getUniqueId());
    }
}
