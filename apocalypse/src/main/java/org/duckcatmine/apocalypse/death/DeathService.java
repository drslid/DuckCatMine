package org.duckcatmine.apocalypse.death;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.journal.OpState;
import org.duckcatmine.apocalypse.journal.OpType;
import org.duckcatmine.apocalypse.journal.PlayerOp;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.session.ProfileCodec;
import org.duckcatmine.apocalypse.session.ProfileSnapshot;
import org.duckcatmine.apocalypse.session.SessionService;

/**
 * Ends a life exactly once. Only expedition backpacks and their embedded pockets are recoverable.
 * If the death cannot be recorded, vanilla drops are kept so nothing is lost or duplicated.
 */
public final class DeathService implements Listener {
    private record Outcome(long seq, String deathId, Store.BagRow bag) {
    }

    private record Place(String world, double x, double y, double z) {
        static Place of(Location location) {
            return new Place(location.getWorld().getName(), location.getX(), location.getY(), location.getZ());
        }
    }

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Long> awaitingRespawn = new HashMap<>();
    private final Map<UUID, CompletableFuture<Location>> drops = new HashMap<>();
    private final Map<UUID, Location> bedrooms = new HashMap<>();

    public DeathService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Deadline reached in game: no heal, shield, resistance or totem can change it. */
    public void killByInfection(Player player) {
        if (player.isDead()) return;
        player.setHealth(0.0);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (event.getEntity() instanceof Player player && plugin.sessions().isSurvivor(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        SessionService sessions = plugin.sessions();
        if (!sessions.isSurvivor(player)) return;
        String run = sessions.runOf(player);
        if (run == null) {
            plugin.getLogger().warning("Mort de " + player.getName() + " sans vie enregistrée : comportement vanilla conservé.");
            return;
        }
        UUID id = player.getUniqueId();
        long now = plugin.clock().now();
        long applied = sessions.appliedSeq(player);
        String name = player.getName();
        // A lethal hit between two infection ticks is terminal too. Never classify an earlier death by the last hit.
        boolean infection = plugin.infections().terminal(id, run, now);
        Place place = Place.of(bagLocation(player.getLocation(), plugin.safePositions().last(id), infection));
        // Expedition closes an open pocket at LOWEST. Paper may already have copied the old
        // pocket into event drops, so take the committed inventory, never both sources.
        List<ItemStack> items = backpacks(carried(player));
        List<byte[]> serialized = items.stream().map(ItemStack::serializeAsBytes).toList();
        byte[] visual = infection ? CarrierAppearance.capture(player, id, items) : null;
        String cause = infection ? "INFECTION" : causeOf(player);
        Outcome outcome;
        try {
            long expires = now + plugin.settings().death().bagLifetimeMs();
            outcome = plugin.database().call(c -> record(c, id, name, applied, run, cause, place, now, expires, serialized, visual, OpType.DEATH));
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Mort de " + name + " non enregistrée : objets laissés au sol", e);
            Text.error(player, "Sauvegarde indisponible : tes objets sont restés au sol, sans sac.");
            return;
        }
        event.getDrops().clear();
        event.getItemsToKeep().clear();
        player.setItemOnCursor(null);
        event.setKeepInventory(false);
        event.setKeepLevel(false);
        event.setShouldDropExperience(false);
        event.setDroppedExp(0);
        event.setNewExp(0);
        event.setNewLevel(0);
        event.setNewTotalExp(0);
        if (outcome.bag() != null) plugin.bags().register(outcome.bag(), items);
        awaitingRespawn.put(id, outcome.seq());
        var world = player.getWorld();
        drops.put(id, plugin.beds().find(id, world, true));
        plugin.infections().end(id);
        plugin.protection().clear(id);
        plugin.progress().endLife(player);
        plugin.safePositions().forget(id);
        plugin.events().add("death", infection ? name + " a succombé à NEXUS-13" : name + " est mort (" + cause.toLowerCase(java.util.Locale.ROOT) + ")");
        if (infection) event.deathMessage(Component.text(name + " a succombé à NEXUS-13.", NamedTextColor.DARK_RED));
    }

    private static Outcome record(Connection c, UUID id, String name, long applied, String run, String cause, Place place, long now, long expires,
                           List<byte[]> items, byte[] visual, OpType type) throws SQLException {
        Store.ensurePlayer(c, id, name, applied);
        long seq = Store.nextSeq(c, id);
        String deathId = UUID.randomUUID().toString();
        Store.RunRow life = Store.run(c, run);
        Store.insertDeath(c, new Store.DeathRow(deathId, id, run, cause, place.world(), place.x(), place.y(), place.z(), now, null));
        Store.endRun(c, run, now, deathId);
        if (life != null) Store.recordSurvival(c, id, now - life.startedAt());
        Store.resolveInfection(c, run, "INFECTION".equals(cause) ? "FATAL" : "ENDED", now);
        Store.BagRow bag = null;
        if (!items.isEmpty() || visual != null) {
            bag = new Store.BagRow(UUID.randomUUID().toString(), deathId, id, name, place.world(), place.x(), place.y(), place.z(),
                    now, expires, "ACTIVE", visual, true);
            Store.insertBag(c, bag, items);
            Store.attachBag(c, deathId, bag.id());
        }
        Store.insertOp(c, id, seq, type, deathId, now);
        return new Outcome(seq, deathId, bag);
    }

    /** Paper may respawn before all neighbouring chunks arrive. Stop the old search before
     * choosing a fallback so its late callbacks cannot reserve another bedroom or retry. */
    static Location takeReadyBed(CompletableFuture<Location> lookup) {
        if (lookup == null) return null;
        if (!lookup.isDone()) lookup.complete(null);
        return lookup.isCompletedExceptionally() ? null : lookup.getNow(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (plugin.sessions().profile(player) == SessionService.Profile.APOCALYPSE) {
            if (!plugin.scenario().isEnabled()) return;
            UUID id = player.getUniqueId();
            var world = plugin.scenario().world();
            Location at = takeReadyBed(drops.remove(id));
            if (!plugin.beds().valid(id, at)) {
                // A saved bed in an unloaded chunk has priority over an unrelated room nearby.
                var last = plugin.beds().marker(id, world);
                at = last != null && !last.isChunkLoaded() ? null : plugin.beds().emergency(id, world);
            }
            if (at != null) {
                bedrooms.put(id, at);
                event.setRespawnLocation(at);
            } else {
                // Paper requires an immediate location. Keep the profile inside its own world, still
                // asleep, until enforce() has verified a real bed. Never use a shared point or classic bed.
                event.setRespawnLocation(player.getLocation());
            }
        } else if (plugin.scenario().isScenarioWorld(event.getRespawnLocation().getWorld())) {
            event.setRespawnLocation(plugin.scenario().fallbackExit());
        }
    }

    @EventHandler
    public void onPostRespawn(PlayerPostRespawnEvent event) {
        Player player = event.getPlayer();
        if (plugin.sessions().profile(player) != SessionService.Profile.APOCALYPSE) return;
        Long seq = awaitingRespawn.remove(player.getUniqueId());
        if (seq == null) seq = pendingDeath(player.getUniqueId());
        if (seq != null) startNewLife(player, seq);
        plugin.sessions().enforce(player);
    }

    private Long pendingDeath(UUID id) {
        try {
            for (PlayerOp op : plugin.database().call(c -> Store.pendingOps(c, id))) {
                if (op.type() == OpType.DEATH || op.type() == OpType.OFFLINE_DEATH) return op.seq();
            }
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Lecture des morts en attente impossible", e);
        }
        return null;
    }

    /**
     * Respawn/world-change callbacks may run before the normal post-respawn handler. Do not let
     * their boundary correction save the already dead life and consume the classic inventory.
     */
    public boolean finishPendingDeath(Player player) {
        if (player.isDead()) return false;
        if (plugin.sessions().profile(player) != SessionService.Profile.APOCALYPSE) return true;
        UUID id = player.getUniqueId();
        try {
            for (PlayerOp op : plugin.database().call(c -> Store.pendingOps(c, id))) {
                if (op.type() != OpType.DEATH && op.type() != OpType.OFFLINE_DEATH) continue;
                if (plugin.sessions().appliedSeq(player) < op.seq()) reapply(player, op);
                if (plugin.sessions().appliedSeq(player) < op.seq()) return false;
                plugin.database().call(c -> {
                    Store.setOpState(c, id, op.seq(), OpState.DONE);
                    return null;
                });
                awaitingRespawn.remove(id);
            }
            return true;
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Finalisation de la mort de " + player.getName() + " différée avant changement de profil", e);
            return false;
        }
    }

    /** A new life with the same identity; the run id is derived from the death operation, so a replay is idempotent. */
    private void startNewLife(Player player, long seq) {
        UUID id = player.getUniqueId();
        // A boundary correction may already have completed this death earlier in the same respawn.
        // A later callback must not clear the new inventory or give a second starting kit.
        if (plugin.sessions().appliedSeq(player) >= seq) {
            plugin.database().call(c -> {
                Store.setOpState(c, id, seq, OpState.DONE);
                return null;
            });
            return;
        }
        long now = plugin.clock().now();
        long applied = plugin.sessions().appliedSeq(player);
        String name = player.getName();
        String scenarioId = plugin.settings().scenario().id();
        String run = UUID.nameUUIDFromBytes((id + ":" + seq).getBytes(StandardCharsets.UTF_8)).toString();
        String previousRun = plugin.sessions().runOf(player);
        try {
            plugin.database().call(c -> {
                Store.ensurePlayer(c, id, name, applied);
                Store.createRun(c, id, run, scenarioId, now);
                return null;
            });
        } catch (PersistenceException e) {
            plugin.getLogger().log(Level.SEVERE, "Nouvelle vie de " + name + " différée", e);
            Text.error(player, "Sauvegarde indisponible : ta nouvelle vie sera finalisée à ta prochaine connexion.");
            return;
        }
        ProfileCodec.resetForNewLife(player);
        Location room = bedrooms.remove(id);
        boolean awake = room != null && player.getWorld() == room.getWorld()
                && player.getLocation().distanceSquared(room) < 1 && plugin.beds().commit(id, room);
        if (awake) plugin.sessions().stampEpoch(player);
        plugin.sessions().pendingBed(player, !awake);
        if (!run.equals(previousRun)) plugin.drops().start(player, run);
        plugin.sessions().markApplied(player, SessionService.Profile.APOCALYPSE, run, seq);
        plugin.progress().startLife(player);
        plugin.database().submit(c -> {
            Store.setOpState(c, id, seq, OpState.DONE);
            return null;
        });
        if (awake) {
            plugin.protection().start(player);
            plugin.intro().wake(player);
        }
    }

    @EventHandler
    public void forget(org.bukkit.event.player.PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        drops.remove(id);
        bedrooms.remove(id);
        awaitingRespawn.remove(id); // pendingDeath retrieves the durable operation on reconnect.
    }

    /** Replays a death whose in-game half never reached the player file. */
    public void reapply(Player player, PlayerOp op) {
        UUID id = player.getUniqueId();
        Store.DeathRow death = plugin.database().call(c -> Store.death(c, op.payload()));
        if (death == null || !death.player().equals(id) || plugin.sessions().profile(player) != SessionService.Profile.APOCALYPSE
                || !death.runId().equals(plugin.sessions().runOf(player))) {
            plugin.getLogger().warning("Mort " + op.payload() + " sans profil de survie correspondant. Inventaire préservé.");
            plugin.database().call(c -> {
                Store.setOpState(c, id, op.seq(), OpState.ROLLED_BACK);
                return null;
            });
            return;
        }
        boolean reset = "RESET".equals(death.cause());
        if (op.type() == OpType.OFFLINE_DEATH && death.bagId() == null && !reset) {
            List<ItemStack> items = backpacks(carried(player));
            long now = plugin.clock().now();
            long expires = death.at() + plugin.settings().death().bagLifetimeMs();
            boolean terminal = "INFECTION".equals(death.cause());
            if ((terminal || !items.isEmpty()) && now < expires) {
                List<byte[]> serialized = items.stream().map(ItemStack::serializeAsBytes).toList();
                Store.BagRow bag = new Store.BagRow(UUID.randomUUID().toString(), death.id(), id, player.getName(), death.world(),
                        death.x(), death.y(), death.z(), death.at(), expires, "ACTIVE",
                        terminal ? CarrierAppearance.capture(player, id, items) : null, true);
                plugin.database().call(c -> {
                    Store.insertBag(c, bag, serialized);
                    Store.attachBag(c, death.id(), bag.id());
                    return null;
                });
                plugin.bags().register(bag, items);
            } else if (!items.isEmpty()) {
                plugin.database().call(c -> {
                    Store.audit(c, now, "system", "bag_expired_offline", death.id() + " items=" + items.size());
                    return null;
                });
            }
        }
        ProfileCodec.clearCarried(player);
        Text.error(player, reset ? "Nouvelle partie : tout le monde repart de zéro, sans rien de la partie précédente."
                : op.type() == OpType.OFFLINE_DEATH ? "Tu as succombé à NEXUS-13 pendant ton absence."
                : "Ta mort a été finalisée après un incident du serveur.");
        startNewLife(player, op.seq());
    }

    /** A disconnected survivor still owns a player file. The pending death clears it exactly once at login. */
    public Store.Departure departure(Player player) {
        if (player.isDead() || !plugin.infections().isInfected(player.getUniqueId())
                || plugin.sessions().isTransitioning(player) || !player.getItemOnCursor().isEmpty()) return null;
        return new Store.Departure(ProfileCodec.capture(player).encode(),
                CarrierAppearance.capture(player, player.getUniqueId(), List.of()));
    }

    /** Infection deadline reached while the survivor profile is not held in game. */
    public boolean offlineInfectionDeath(UUID id, String run, long at) {
        var source = plugin.database().call(c -> Store.offlineInventory(c, id, run));
        if (source == null) return false; // Pending profile switch. Reconcile at login first.
        Store.PlayerRow row = source.player();
        String name = row.name();
        byte[] stored = source.parked();
        Store.Departure departed = source.departure();
        byte[] data = stored != null ? stored : departed == null ? null : departed.profile();
        List<ItemStack> items = new ArrayList<>();
        Location position = null;
        if (data != null) {
            try {
                ProfileSnapshot profile = ProfileSnapshot.decode(data);
                for (ItemStack item : ProfileCodec.items(profile)) if (item != null && !item.isEmpty()) items.add(item);
                position = ProfileCodec.location(profile);
            } catch (RuntimeException e) {
                if (stored != null) throw new IllegalStateException("Profil sauvegardé illisible, inventaire conservé", e);
                plugin.getLogger().log(Level.WARNING, "Relevé de départ illisible, récupération à la reconnexion", e);
                items.clear();
                data = null;
            }
        }
        Place place = Place.of(bagLocation(position, SafePositions.decode(row.lastSafe()), true));
        List<ItemStack> recoverable = backpacks(items);
        List<byte[]> serialized = recoverable.stream().map(ItemStack::serializeAsBytes).toList();
        // Without a trustworthy snapshot (e.g. crash) defer the bag to reapply(), never guess its contents.
        byte[] visual = data == null ? null : departed != null && departed.visual() != null
                ? departed.visual() : CarrierAppearance.capture(null, id, items);
        long expires = at + plugin.settings().death().bagLifetimeMs();
        Outcome outcome = plugin.database().call(c -> {
            Outcome result = record(c, id, name, row.opSeq(), run, "INFECTION", place, at, expires, serialized, visual, OpType.OFFLINE_DEATH);
            if (stored != null) {
                Store.deleteProfile(c, id, "APOCALYPSE");
                Store.setOpState(c, id, result.seq(), OpState.DONE);
            }
            return result;
        });
        if (outcome.bag() != null) plugin.bags().register(outcome.bag(), recoverable);
        plugin.getLogger().info("Infection mortelle hors jeu enregistrée pour " + name + ".");
        return true;
    }

    private Location bagLocation(Location death, Location lastSafe, boolean guarded) {
        for (Location point : new Location[]{death, lastSafe}) {
            if (point == null || !plugin.scenario().isScenarioWorld(point.getWorld())) continue;
            // Keep the anchor of a disconnected survivor. The loaded chunk is checked before spawning.
            if (guarded && !point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                    && point.getY() >= point.getWorld().getMinHeight() && point.getY() < point.getWorld().getMaxHeight() - 1
                    && point.getWorld().getWorldBorder().isInside(point)) return SafePositions.centered(point);
            if (plugin.safePositions().usable(point)) return SafePositions.centered(point);
        }
        return plugin.scenario().bagFallback();
    }

    private List<ItemStack> backpacks(List<ItemStack> inventory) {
        return inventory.stream().filter(item -> plugin.items().is(item, "backpack")).toList();
    }

    public String verifyBackpacks() {
        var items = plugin.items();
        ItemStack full = items.create("backpack", 1);
        var key = java.util.Objects.requireNonNull(org.bukkit.NamespacedKey.fromString("duckcatmine:pocket_1"));
        var bytes = org.bukkit.persistence.PersistentDataType.BYTE_ARRAY;
        full.editPersistentDataContainer(data -> data.set(key, bytes,
                ItemStack.serializeItemsAsBytes(List.of(ItemStack.of(org.bukkit.Material.BREAD, 3)))));
        var empty = items.create("backpack", 1);
        var loose = List.of(items.create("cart", 1), ItemStack.of(org.bukkit.Material.BUNDLE),
                ItemStack.of(org.bukkit.Material.IRON_CHESTPLATE), ItemStack.of(org.bukkit.Material.BREAD));
        if (!backpacks(loose).isEmpty()) throw new IllegalStateException("Objet hors sac récupérable");
        var inventory = new ArrayList<>(loose);
        inventory.add(empty);
        inventory.add(full);
        var kept = backpacks(inventory);
        if (!kept.equals(List.of(empty, full))) throw new IllegalStateException("Filtrage des sacs incorrect");
        var copy = ItemStack.deserializeBytes(kept.getLast().serializeAsBytes());
        var pocket = ItemStack.deserializeItemsFromBytes(copy.getPersistentDataContainer().get(key, bytes));
        if (pocket.length != 1 || pocket[0].getType() != org.bukkit.Material.BREAD || pocket[0].getAmount() != 3)
            throw new IllegalStateException("Poche altérée");
        return "deux sacs récupérables, poche intacte, chariot et objets en vrac exclus";
    }

    private static List<ItemStack> carried(Player player) {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) if (item != null && !item.isEmpty()) items.add(item.clone());
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.isEmpty()) items.add(cursor.clone());
        return items;
    }

    private static String causeOf(Player player) {
        EntityDamageEvent last = player.getLastDamageCause();
        return last == null ? "UNKNOWN" : last.getCause().name();
    }
}
