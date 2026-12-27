package org.duckcatmine.apocalypse.session;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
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

    private record Entry(long seq, String run, byte[] survivor, boolean inconsistent, boolean first) {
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
        if (isJoining(player)) return;
        // A normal return resumes the exact position, even when no house is available.
        record ReturnState(boolean saved, boolean first) {}
        ReturnState state;
        try {
            state = plugin.database().call(c -> new ReturnState(
                    Store.profile(c, id, SURVIVOR_KIND) != null, Store.firstArrival(c, id)));
        } catch (PersistenceException e) {
            Text.error(player, "Chargement de ta vie impossible. Ton inventaire reste intact.");
            return;
        }
        if (state.saved() && !needsBed(player)) {
            enter(player, null);
            return;
        }
        prepareBed(player, epoch(player) == scenario.epoch(), false, state.first());
    }

    /** Absent on pre-bed profiles. Migrate once without rerolling equipment or granting a free trip on reconnect. */
    private boolean needsBed(Player player) {
        if (epoch(player) != plugin.scenario().epoch()) return true;
        Boolean pending = player.getPersistentDataContainer().get(plugin.keys().wakePending, PersistentDataType.BOOLEAN);
        return pending != null ? pending : plugin.beds().marker(player.getUniqueId(), plugin.scenario().world()) == null;
    }

    public void pendingBed(Player player, boolean pending) {
        player.getPersistentDataContainer().set(plugin.keys().wakePending, PersistentDataType.BOOLEAN, pending);
    }

    /** The world, login and life must still match when the bedroom's chunks finish loading. */
    private void prepareBed(Player player, boolean useSaved, boolean inside, boolean newcomer) {
        UUID id = player.getUniqueId();
        ScenarioService scenario = plugin.scenario();
        var world = scenario.world();
        int generation = scenario.epoch();
        String run = runOf(player);
        long seq = appliedSeq(player);
        if (inside) player.sendActionBar(net.kyori.adventure.text.Component.text("Réveil…"));
        else Text.info(player, newcomer ? "Une radio grésille à l’entrée de la ville…" : "Tu entends du bruit derrière la porte…");
        boolean first = newcomer && plugin.intro().enabled() && scenario.generatedCity();
        if (!pendingJoins.add(id)) return;
        plugin.beds().find(id, world, useSaved, first).whenComplete((at, error) -> {
            if (!plugin.isEnabled()) return;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                Player current = plugin.getServer().getPlayer(id);
                if (current != player || !pendingJoins.remove(id) || !current.isOnline() || current.isDead()
                        || !scenario.isEnabled() || scenario.epoch() != generation || world != scenario.world()
                        || seq != appliedSeq(current) || !java.util.Objects.equals(run, runOf(current))
                        || inside != isSurvivor(current)) return;
                if (error != null || at == null || !plugin.beds().valid(id, at)) {
                    if (error != null) plugin.getLogger().log(Level.WARNING, "Recherche de logement interrompue", error);
                    Text.error(current, "Aucun lit accessible. Réessaie dans un instant.");
                    if (inside) leave(current, true, true);
                    return;
                }
                if (!inside) {
                    if (current.hasPermission("duckcat.apocalypse.play")) enter(current, at);
                } else if (teleport(current, at) && plugin.beds().commit(id, at)) {
                    stampEpoch(current);
                    pendingBed(current, false);
                    current.saveData();
                    plugin.protection().start(current);
                    plugin.intro().wake(current);
                } else {
                    Text.error(current, "Chambre inaccessible. Ta vie reste sauvegardée.");
                    leave(current, true, true);
                }
            });
        });
    }

    private void enter(Player player, Location bed) {
        ScenarioService scenario = plugin.scenario();
        if (!scenario.isEnabled() || scenario.world() == null || scenario.isScenarioWorld(player.getWorld())
                || profile(player) != Profile.CLASSIC || player.isDead() || !plugin.database().healthy()) return;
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
                boolean first = Store.firstArrival(c, id);
                Store.insertOp(c, id, seq, OpType.ENTER, null, now);
                Store.putProfile(c, id, CLASSIC_KIND, null, classic.encode(), now, seq);
                byte[] stored = Store.profile(c, id, SURVIVOR_KIND);
                Store.PlayerRow row = Store.player(c, id);
                Store.RunRow run = row.currentRun() == null ? null : Store.run(c, row.currentRun());
                if (stored != null && run != null && run.alive()) return new Entry(seq, run.id(), stored, false, false);
                if (stored != null) return new Entry(seq, null, null, true, false);
                String fresh = UUID.randomUUID().toString();
                Store.createRun(c, id, fresh, scenarioId, now);
                return new Entry(seq, fresh, null, false, first);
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
        Location target = bed != null ? bed : survivor == null ? null : ProfileCodec.location(survivor);
        if (target == null || !scenario.isScenarioWorld(target.getWorld()) || bed == null && needsBed(player)
                || bed != null && !plugin.beds().valid(id, bed) || !teleport(player, target)) {
            rollbackSwap(id, entry.seq(), CLASSIC_KIND);
            Text.error(player, "Impossible de rejoindre ce logement. Ton inventaire reste intact.");
            return;
        }
        if (bed != null && !plugin.beds().commit(id, bed)) {
            teleport(player, ProfileCodec.location(classic));
            rollbackSwap(id, entry.seq(), CLASSIC_KIND);
            Text.error(player, "Le lit a disparu. Réessaie dans un instant.");
            return;
        }
        stampEpoch(player);
        pendingBed(player, false);
        if (survivor == null) {
            ProfileCodec.resetForNewLife(player);
            plugin.drops().start(player, entry.run());
        } else ProfileCodec.apply(player, survivor);
        player.setGameMode(GameMode.SURVIVAL);
        markApplied(player, Profile.APOCALYPSE, entry.run(), entry.seq());
        long seq = entry.seq();
        plugin.database().submit(c -> {
            Store.setOpState(c, id, seq, OpState.DONE);
            Store.deleteProfileBefore(c, id, SURVIVOR_KIND, seq);
            return null;
        });
        plugin.events().add("join", player.getName() + (survivor == null ? " commence une nouvelle vie" : " revient dans Ground Zero"));
        if (survivor == null) plugin.progress().startLife(player);
        else plugin.progress().applyProfile(player, survivor.health());
        if (bed != null) {
            plugin.protection().start(player);
            plugin.intro().wake(player, entry.first());
        } else {
            Text.good(player, "Tu reprends ta route là où tu l’avais laissée.");
            Text.warn(player, scenario.rulesLine());
        }
        plugin.infections().show(player);
    }

    /** Leaving is possible anywhere after the quiet countdown, never during an active bite. */
    public void requestLeave(Player player) {
        UUID id = player.getUniqueId();
        if (isJoining(player)) return;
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
        if (seconds <= 0) {
            leave(player, false, true);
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
            leave(player, false, true);
        }
    }

    /** An administrator sends a survivor back to classic survival; the Ground Zero life is kept. */
    public boolean evacuate(Player player) {
        if (profile(player) != Profile.APOCALYPSE || player.isDead()) return false;
        return leave(player, true, true,
                "Un administrateur t'a ramené dans ta survie habituelle. Ta vie Ground Zero est sauvegardée pour ton retour.");
    }

    private boolean leave(Player player, boolean forced, boolean move) {
        return leave(player, forced, move, null);
    }

    /** Freeze only after the two minutes. Each passenger loads their own bedroom independently. */
    public CompletableFuture<Boolean> extract(Player player, String run, BooleanSupplier stillInZone) {
        UUID id = player.getUniqueId();
        if (!canAssist(player) || !run.equals(runOf(player))) return CompletableFuture.completedFuture(false);
        if (plugin.infections().isInfected(id)) {
            Text.error(player, "Extraction manquée. Tu étais encore infecté au départ.");
            return CompletableFuture.completedFuture(false);
        }
        player.closeInventory();
        if (player.isInsideVehicle()) player.leaveVehicle();
        var scenario = plugin.scenario();
        var world = scenario.world();
        int generation = scenario.epoch();
        long applied = appliedSeq(player);
        Location saved = plugin.beds().marker(id, world);
        pendingJoins.add(id);
        player.sendActionBar(net.kyori.adventure.text.Component.text("Retour au lit…"));
        return plugin.beds().find(id, world, true).handleAsync((bed, error) -> {
            Player current = plugin.getServer().getPlayer(id);
            if (current != player || !pendingJoins.remove(id) || !canAssist(current)
                    || world != scenario.world() || generation != scenario.epoch() || applied != appliedSeq(current)
                    || !run.equals(runOf(current)) || !stillInZone.getAsBoolean()) return false;
            if (error != null) plugin.getLogger().log(Level.WARNING, "Chambre d’extraction indisponible", error);
            if (bed == null || !plugin.beds().valid(id, bed)) {
                Text.error(current, "Aucun lit accessible. Tu restes sur place avec ton butin.");
                return false;
            }
            if (!plugin.deaths().finishPendingDeath(current) || !run.equals(runOf(current))
                    || plugin.infections().isInfected(id)) return false;
            return returnToBed(current, run, bed, saved == null || saved.distanceSquared(bed) > 0);
        }, plugin.getServer().getScheduler().getMainThreadExecutor(plugin));
    }

    private boolean returnToBed(Player player, String run, Location bed, boolean replacement) {
        UUID id = player.getUniqueId();
        Exit exit = prepareExit(player, true);
        if (exit == null) {
            Text.error(player, "Extraction impossible. Sauvegarde indisponible.");
            return false;
        }
        long seq = exit.seq();
        try {
            if (!teleport(player, bed) || player.getWorld() != bed.getWorld()
                    || player.getLocation().distanceSquared(bed) > .01 || !plugin.beds().commit(id, bed)) {
                if (!rollbackSwap(id, seq, SURVIVOR_KIND)) blockUnverifiedSurvivor(player);
                Text.error(player, "Retour au lit impossible. Tu conserves ton équipement.");
                return false;
            }
            stampEpoch(player);
            pendingBed(player, false);
            markApplied(player, Profile.APOCALYPSE, run, seq);
            int count = plugin.database().call(c -> Store.confirmExtraction(c, id, seq, run));
            plugin.progress().extracted(id);
            Text.good(player, replacement ? "Lit indisponible. Tu as été extrait vers une autre chambre."
                    : "Extraction réussie. Tu es de retour à ton lit avec ton butin.");
            if (count > 0) Text.good(player, "+" + Store.EXTRACTION_POINTS + " points de progression"
                    + (count == 1 ? " · Schéma débloqué — turbine de jetpack" : count == 2 ? " · Schéma débloqué — jetpack" : ""));
        } catch (RuntimeException error) {
            // No later exit or death may overwrite this flight's evidence before reconciliation.
            blockUnverifiedSurvivor(player);
            throw error;
        }
        plugin.protection().start(player);
        plugin.intro().wake(player);
        return true;
    }

    private boolean leave(Player player, boolean forced, boolean move, String farewell) {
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
        }
        player.closeInventory();
        if (player.isInsideVehicle()) player.leaveVehicle();
        Exit exit = prepareExit(player, false);
        if (exit == null) {
            if (!forced) Text.error(player, "Sortie impossible : sauvegarde indisponible. Rien n'a changé.");
            return false;
        }
        ProfileSnapshot classic = exit.classic() == null ? null : ProfileSnapshot.decode(exit.classic());
        if (move) {
            Location target = classic == null ? null : ProfileCodec.location(classic);
            if (target == null || plugin.scenario().isScenarioWorld(target.getWorld())) target = plugin.scenario().fallbackExit();
            if (!teleport(player, target)) {
                rollbackSwap(id, exit.seq(), SURVIVOR_KIND);
                if (!forced) Text.error(player, "Téléportation refusée : rien n'a changé.");
                return false;
            }
        }
        plugin.progress().clear(player);
        if (classic != null) {
            ProfileCodec.apply(player, classic);
        } else {
            plugin.getLogger().warning("Aucun profil classique enregistré pour " + player.getName() + " : inventaire classique vide.");
            ProfileCodec.clearCarried(player);
        }
        markApplied(player, Profile.CLASSIC, null, exit.seq());
        long seq = exit.seq();
        plugin.database().submit(c -> {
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

    /** Only an ordinary exit will consume the stored classic inventory. */
    private Exit prepareExit(Player player, boolean extracting) {
        UUID id = player.getUniqueId();
        ProfileSnapshot survivor = ProfileCodec.capture(player);
        long now = plugin.clock().now();
        long applied = appliedSeq(player);
        String run = runOf(player);
        String name = player.getName();
        try {
            return plugin.database().call(c -> {
                Store.ensurePlayer(c, id, name, applied);
                long seq = Store.nextSeq(c, id);
                Store.insertOp(c, id, seq, OpType.LEAVE, extracting ? Store.EXTRACTION : null, now);
                Store.putLivingSurvivorProfile(c, id, run, survivor.encode(), now, seq);
                return new Exit(seq, extracting ? null : Store.profile(c, id, CLASSIC_KIND));
            });
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Sortie de " + name + " impossible : écriture refusée", e);
            return null;
        }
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
                    case ENTER -> resolveSwap(player, op, confirmed, SURVIVOR_KIND, CLASSIC_KIND);
                    case LEAVE -> resolveSwap(player, op, confirmed, CLASSIC_KIND, SURVIVOR_KIND);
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

    private void resolveSwap(Player player, PlayerOp op, boolean confirmed, String consumedKind, String writtenKind) {
        if (confirmed && op.type() == OpType.LEAVE && Store.EXTRACTION.equals(op.payload())) {
            // Older flights restored CLASSIC. New flights keep the survivor in Ground Zero.
            String activeRun = profile(player) == Profile.APOCALYPSE ? runOf(player) : null;
            if (profile(player) == Profile.APOCALYPSE && activeRun == null)
                throw new PersistenceException("Vie du passager introuvable", null);
            plugin.database().call(c -> Store.confirmExtraction(c, op.player(), op.seq(), activeRun));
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
        if (player.getGameMode() != GameMode.SURVIVAL) player.setGameMode(GameMode.SURVIVAL);
        plugin.progress().apply(player);
        plugin.infections().show(player);
        if (needsBed(player) && !isJoining(player)) {
            prepareBed(player, epoch(player) == scenario.epoch(), true, false);
        }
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
