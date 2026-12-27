package org.duckcatmine.apocalypse.mobs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.persistence.Store.Resonant;

/** The city shares one arrival timer. Each hunter keeps its own identity, injuries and sound trail. */
public final class ResonantService implements AutoCloseable {
    private static final long INTERVAL = 10 * 60_000L;
    private static final long MAX_DELAY = 4_000;
    private record Echo(Location at, double range, Awareness.Source source, long emitted) {
        boolean reaches(Resonant row) {
            double dx = at.getX() - row.x(), dy = at.getY() - row.y(), dz = at.getZ() - row.z();
            return range > 0 && dx * dx + dy * dy + dz * dz <= range * range;
        }
    }

    private static final class Hunt {
        final Mob mob;
        final ResonantHunter brain;
        Resonant last;
        ApproachChunks.Lease lease;
        int cx, cz;

        Hunt(Mob mob, ResonantHunter brain, String id) {
            this.mob = mob;
            this.brain = brain;
            last = new Resonant(id, mob.getX(), mob.getY(), mob.getZ(), mob.getHealth());
        }

        Resonant snapshot() {
            if (mob.getHealth() > 0)
                last = new Resonant(last.id(), mob.getX(), mob.getY(), mob.getZ(), mob.getHealth());
            return last;
        }

        void release() {
            if (lease != null) lease.close();
            lease = null;
        }
    }

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Hunt> hunts = new HashMap<>();
    private final LinkedHashMap<String, Resonant> resting = new LinkedHashMap<>();
    private final Map<String, Echo> echoes = new HashMap<>();
    private int epoch;
    private long next, nextScan;
    private Echo pending;
    private record Arrival(Location edge, String returning) {}
    private Arrival loading;

    public ResonantService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    public void load() {
        close();
        resting.clear();
        epoch = plugin.scenario().epoch();
        String key = key(epoch);
        String saved = plugin.database().call(c -> Store.meta(c, key));
        next = saved == null ? 0 : Long.parseLong(saved);
        int generation = epoch;
        for (var row : plugin.database().call(c -> Store.resonants(c, generation))) resting.put(row.id(), row);
    }

    private static String key(int epoch) { return "resonant_next:" + epoch; }
    static long deadline(long now) { return now + INTERVAL; }
    public long cooldownSeconds() { return Math.ceilDiv(Math.max(0, next - plugin.clock().now()), 1000L); }
    public int active() { return hunts.size(); }
    public int count() { return active() + resting.size(); }
    public boolean alive() { return count() > 0; }
    boolean isHunter(Mob mob) { return hunts.containsKey(mob.getUniqueId()); }
    boolean incoming() { return loading != null; }
    int approaches() {
        int n = incoming() ? 1 : 0;
        for (Hunt hunt : hunts.values()) if (hunt.lease != null) n++;
        return n;
    }

    boolean striking(Mob mob, Player player) {
        Hunt hunt = hunts.get(mob.getUniqueId());
        return hunt != null && hunt.brain.striking(player);
    }

    private boolean canAdd(long now) {
        var type = plugin.settings().archetype(ApocalypseConfig.RESONANT);
        return type != null && ready(now, next, count(), type.maxAlive());
    }

    static boolean ready(long now, long next, int count, int limit) {
        return now >= next && (limit == 0 || count < limit);
    }

    /** Retain coordinates, never a reference to the player. A signal can attract several existing hunters
     * and also start a new arrival. The cooldown applies only to that last operation. */
    public void hear(Location at, double radius, Awareness.Source source) {
        signal(at, ResonantHunter.reach(radius), source, true);
    }

    public void step(Location at, double radius, Awareness.Source source) {
        signal(at, ResonantHunter.stepReach(radius), source, radius > 0);
    }

    private void signal(Location at, double range, Awareness.Source source, boolean canSummon) {
        if (!plugin.clock().running() || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(at.getWorld())
                || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null) return;
        long now = plugin.clock().now();
        for (Hunt hunt : hunts.values()) if (hunt.mob.isValid() && !hunt.mob.isDead())
            hunt.brain.hearWithin(hunt.mob, at, range, source, now, now);
        boolean candidate = canSummon && source != null && canAdd(now) && plugin.settings().spawning().enabled()
                && range > plugin.settings().spawning().minDistance() + 1;
        if (!candidate && resting.isEmpty()) return;
        var echo = new Echo(at.clone(), range, source, now);
        for (var row : resting.values()) if (echo.reaches(row)) echoes.put(row.id(), echo);
        if (candidate) pending = echo;
    }

    private boolean valid(Echo echo) {
        if (echo == null || epoch != plugin.scenario().epoch() || !plugin.clock().running()
                || !plugin.scenario().isEnabled() || !plugin.settings().spawning().enabled()
                || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null
                || !echo.at.isWorldLoaded() || !plugin.scenario().isScenarioWorld(echo.at.getWorld())
                || plugin.clock().now() - echo.emitted > MAX_DELAY) return false;
        if (echo.source == null) return true;
        Player owner = Bukkit.getPlayer(echo.source.player());
        return owner != null && plugin.threat().exposed(owner) && echo.source.equals(Awareness.Source.of(plugin, owner));
    }

    boolean listening(UUID id,long now) {
        Hunt hunt=hunts.get(id);
        return hunt!=null && hunt.brain.listening(now);
    }

    public void motion() {
        if (!plugin.clock().running() || !plugin.scenario().isEnabled()) return;
        long now = plugin.clock().now();
        for (Hunt hunt : hunts.values()) {
            Mob mob = hunt.mob;
            if (mob.isValid() && !mob.isDead() && plugin.scenario().isScenarioWorld(mob.getWorld())
                    && !plugin.throwables().stunned(mob)) hunt.brain.motion(mob, now);
        }
    }

    public void tick() {
        if (epoch != plugin.scenario().epoch()) load();
        if (!plugin.clock().running() || !plugin.scenario().isEnabled()) return;
        long now = plugin.clock().now();
        World world = plugin.scenario().world();
        if (world == null) return;
        boolean scan = now >= nextScan && alive();
        if (scan) nextScan = now + 1_000;
        var players = scan ? world.getPlayers().stream().filter(plugin.sessions()::canAssist).toList() : List.<Player>of();
        // An attack can synchronously kill its attacker (Thorns). Never share an iterator with the death event.
        for (Hunt hunt : List.copyOf(hunts.values())) {
            Mob mob = hunt.mob;
            if (!mob.isValid() || mob.isDead() || !plugin.mobs().tracks(mob) || mob.getWorld() != world
                    || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null
                    || scan && (!near(players, mob.getX(), mob.getZ()) || hunt.lease == null && !mob.isTicking())) {
                rest(hunt);
                continue;
            }
            boolean pursuing = hunt.brain.tick(mob, now);
            if (!isHunter(mob)) continue;
            if (!pursuing) hunt.release();
            else if (hunt.lease != null) follow(hunt);
        }
        if (pending != null && !incoming()) approach();
        if (scan && !players.isEmpty()) wake(world, players);
    }

    private boolean near(List<Player> players, double x, double z) {
        int radius = Math.min(SpawnDistance.MAXIMUM, plugin.settings().spawning().despawnDistance());
        for (var player : players)
            if (!SpawnDistance.outside(x, z, player.getX(), player.getZ(), radius)) return true;
        return false;
    }

    private void approach() {
        if (!valid(pending) || !canAdd(plugin.clock().now())) { pending = null; return; }
        var director = plugin.director();
        if (!director.roomForResonant()) return;
        Location edge = director.resonantCandidate(pending.at, pending.range);
        if (edge != null) acquire(new Arrival(edge, null));
    }

    /** Rotate through a bounded number of saved positions. Only an audible signal can request distant chunks. */
    private void wake(World world, List<Player> players) {
        if (!plugin.settings().spawning().enabled() || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null) return;
        var director = plugin.director();
        int limit = Math.min(16, resting.size());
        for (int i = 0; i < limit && director.availableSlots() > 0; i++) {
            var row = resting.pollFirstEntry().getValue();
            resting.put(row.id(), row);
            if (loading != null && row.id().equals(loading.returning)) continue;
            Echo echo = echoes.get(row.id());
            if (echo != null && !valid(echo)) {
                echoes.remove(row.id());
                echo = null;
            }
            if (!near(players, row.x(), row.z())) continue;
            var here = new Location(world, row.x(), row.y(), row.z());
            if (here.isChunkLoaded() && here.getChunk().getLoadLevel() == org.bukkit.Chunk.LoadLevel.ENTITY_TICKING) {
                Location spot = director.resonantReturn(here);
                if (spot != null) spawn(spot, echo, row);
            } else if (echo != null && !incoming() && director.roomForResonant()) {
                acquire(new Arrival(here, row.id()));
            }
        }
    }

    private void acquire(Arrival request) {
        var director = plugin.director();
        var edge = request.edge;
        int x = edge.getBlockX() >> 4, z = edge.getBlockZ() >> 4;
        if (director.approachLeases().acquire(edge.getWorld(), x, z, received -> {
            // A newly forced chunk may still be BORDER. Keep the ticket until Paper simulates entities.
            if (request.returning != null && received != null)
                Bukkit.getScheduler().runTaskLater(plugin, () -> arrive(request, received), 1L);
            else arrive(request, received);
        })) loading = request;
    }

    private void arrive(Arrival request, ApproachChunks.Lease received) {
        var director = plugin.director();
        var edge = request.edge;
        boolean kept = false;
        try {
            if (loading != request) return;
            loading = null;
            boolean fresh = request.returning == null;
            Echo echo = fresh ? pending : echoes.get(request.returning);
            Resonant row = fresh ? null : resting.get(request.returning);
            if (received == null || !valid(echo) || !director.roomForResonant()) return;
            if (fresh ? !canAdd(plugin.clock().now()) : row == null) return;
            Location spot = fresh ? director.resonantSpot(edge) : director.resonantReturn(edge);
            if (spot == null) return;
            Hunt hunt = spawn(spot, echo, row);
            if (hunt == null) return;
            hunt.lease = received;
            hunt.cx = edge.getBlockX() >> 4;
            hunt.cz = edge.getBlockZ() >> 4;
            kept = true;
        } finally {
            if (received != null && !kept) received.close();
        }
    }

    private void follow(Hunt hunt) {
        Mob mob = hunt.mob;
        int x = mob.getLocation().getBlockX() >> 4, z = mob.getLocation().getBlockZ() >> 4;
        if (hunt.cx == x && hunt.cz == z) return;
        var previous = hunt.lease;
        plugin.director().approachLeases().acquire(mob.getWorld(), x, z, received -> {
            if (received == null) return;
            if (hunt.lease != previous || !isHunter(mob) || !mob.isValid() || !received.contains(
                    mob.getLocation().getBlockX() >> 4, mob.getLocation().getBlockZ() >> 4)) {
                received.close();
                return;
            }
            previous.close();
            hunt.lease = received;
            hunt.cx = x;
            hunt.cz = z;
        });
    }

    String summon(Location spot) {
        if (loading != null && loading.returning == null || cooldownSeconds() > 0)
            throw new IllegalArgumentException("Arrivée en cours ou prochaine apparition dans " + cooldownSeconds() + " s.");
        if (!canAdd(plugin.clock().now())) throw new IllegalArgumentException("Plafond des Résonants atteint.");
        if (spawn(spot, null, null) == null) throw new IllegalArgumentException("Apparition du Résonant impossible.");
        return "Un Résonant est à l’écoute. Provoque un bruit pour le faire charger.";
    }

    private Hunt spawn(Location spot, Echo echo, Resonant returning) {
        long now = plugin.clock().now();
        Mob mob = plugin.mobs().spawn(ApocalypseConfig.RESONANT, Appearance.RESONANT, spot);
        if (mob == null) return null;
        try {
            var memory = plugin.mobs().resonantMemory(mob);
            if (!mob.isValid() || mob.isDead() || memory == null) return null;
            var brain = new ResonantHunter(plugin, memory, now);
            if (echo != null && !brain.hearWithin(mob, echo.at, echo.range, echo.source, echo.emitted, now)) return null;
            if (returning != null)
                mob.setHealth(Math.min(returning.health(), mob.getAttribute(Attribute.MAX_HEALTH).getValue()));
            var hunt = new Hunt(mob, brain, returning == null ? mob.getUniqueId().toString() : returning.id());
            if (returning == null) {
                int generation = epoch;
                var row = hunt.last;
                plugin.database().call(c -> {
                    Store.saveResonant(c, generation, row);
                    Store.putMeta(c, key(generation), Long.toString(deadline(now)));
                    Store.putMeta(c, "clock_ms", Long.toString(now));
                    return null;
                });
                next = deadline(now);
                pending = null;
            } else {
                resting.remove(returning.id());
                echoes.remove(returning.id());
            }
            hunts.put(mob.getUniqueId(), hunt);
            return hunt;
        } finally {
            if (!isHunter(mob)) {
                plugin.mobs().forget(mob.getUniqueId());
                mob.remove();
            }
        }
    }

    /** Snapshot Bukkit state on the main thread. The database executor orders writes before subsequent deaths. */
    public List<Resonant> snapshots() {
        var rows = new ArrayList<Resonant>(hunts.size());
        for (var hunt : hunts.values()) rows.add(hunt.snapshot());
        return rows;
    }

    void death(UUID entity) {
        Hunt hunt = hunts.remove(entity);
        if (hunt == null) return;
        hunt.release();
        hunt.brain.clear();
        int generation = epoch;
        String id = hunt.last.id();
        plugin.database().call(c -> {
            Store.killResonant(c, generation, id);
            return null;
        });
    }

    private void rest(Hunt hunt) {
        if (!hunts.remove(hunt.mob.getUniqueId(), hunt)) return;
        int generation = epoch;
        if (generation == plugin.scenario().epoch()) {
            var row = hunt.snapshot();
            resting.put(row.id(), row);
            plugin.database().submit(c -> {
                Store.saveResonant(c, generation, row);
                return null;
            });
        }
        hunt.release();
        hunt.brain.clear();
        plugin.mobs().forget(hunt.mob.getUniqueId());
        if (hunt.mob.isValid()) hunt.mob.remove();
    }

    @Override public void close() {
        pending = null;
        loading = null;
        echoes.clear();
        for (var hunt : List.copyOf(hunts.values())) rest(hunt);
        nextScan = 0;
    }

    /** Isolated Paper trial. No natural spawn, lease or write to the real cooldown. */
    public String trial(Location where) {
        long now = plugin.clock().now();
        Mob mob = plugin.mobs().spawn(ApocalypseConfig.RESONANT, Appearance.RESONANT, where);
        if (mob == null) throw new IllegalStateException("Résonant indisponible");
        Cow cow = null;
        Mob second = null;
        try {
            cow = where.getWorld().spawn(where.clone().add(1, 0, 0), Cow.class);
            var memory = plugin.mobs().resonantMemory(mob);
            var brain = new ResonantHunter(plugin, memory, now);
            if (plugin.mobs().canSee(mob, cow) || new EntityTargetLivingEntityEvent(mob, cow,
                    EntityTargetLivingEntityEvent.TargetReason.CLOSEST_ENTITY).callEvent())
                throw new IllegalStateException("acquisition visuelle autorisée");
            // Direct API assignments can bypass the event. They must not leave a trail either.
            mob.setTarget(cow);
            brain.tick(mob, now);
            if (mob.getTarget() != null || memory.goal(now) != null)
                throw new IllegalStateException("cible imposée conservée");
            var owner = new Awareness.Source(UUID.randomUUID(), "test", epoch);
            double quiet = ResonantHunter.stepReach(0);
            if (brain.hearWithin(mob, where.clone().add(10, 0, 0), quiet, owner, now, now)
                    || !brain.hearWithin(mob, where.clone().add(9.9, 0, 0), quiet, owner, now, now))
                throw new IllegalStateException("Pas accroupi hors portée");
            Location sound = where.clone().add(150, 0, 0);
            if (brain.hear(mob, sound, 8, owner, now, now) || !brain.hear(mob, sound, 30, owner, now, now))
                throw new IllegalStateException("portée incorrecte");
            sound.subtract(147, 0, 0);
            if (memory.goal(now).distanceSquared(where) != 150 * 150
                    || !brain.hear(mob, sound, 1, owner, now, now) || !sound.equals(memory.goal(now)))
                throw new IllegalStateException("dernier bruit perdu");
            brain.hear(mob, where, 1, owner, now, now);
            brain.tick(mob, now);
            if (!brain.tick(mob, now + 2100) || memory.goal(now + 2100) != null || !brain.listening(now+9999)
                    || brain.listening(now+10000) || !brain.tick(mob,now+10000) || brain.tick(mob, now + 18500))
                throw new IllegalStateException("oubli après inspection");
            second = plugin.mobs().spawn(ApocalypseConfig.RESONANT, Appearance.RESONANT, where.clone().add(2, 0, 0));
            if (second == null) throw new IllegalStateException("Second Résonant absent");
            var otherMemory = plugin.mobs().resonantMemory(second);
            var other = new ResonantHunter(plugin, otherMemory, now);
            long later = now + 19_000;
            if (!brain.hear(mob, sound, 8, owner, later, later)
                    || !other.hear(second, sound, 8, owner, later, later)
                    || !sound.equals(memory.goal(later)) || !sound.equals(otherMemory.goal(later)))
                throw new IllegalStateException("Poursuite simultanée refusée après le silence");
            brain.clear();
            if (!sound.equals(otherMemory.goal(later))) throw new IllegalStateException("Pistes confondues");
            other.clear();
            return "aveugle, pas accroupi à moins de 10 blocs, tir à 150 blocs, diversion, départ, reprise et deux pistes indépendantes";
        } finally {
            if (second != null) {
                plugin.mobs().forget(second.getUniqueId());
                second.remove();
            }
            if (cow != null) cow.remove();
            plugin.mobs().forget(mob.getUniqueId());
            mob.remove();
        }
    }
}
