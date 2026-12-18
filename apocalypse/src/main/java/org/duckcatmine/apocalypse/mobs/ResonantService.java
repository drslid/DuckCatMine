package org.duckcatmine.apocalypse.mobs;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.persistence.Store;

/** One encounter per city. The cooldown survives the creature, a pause and a restart. */
public final class ResonantService implements AutoCloseable {
    private static final long INTERVAL = 20 * 60_000L;
    private static final long MAX_DELAY = 4_000;
    private record Echo(Location at, double radius, Awareness.Source source, long emitted) {}
    private final DuckCatApocalypse plugin;
    private int epoch;
    private long next;
    private Echo pending, loading;
    private Mob actor;
    private ResonantHunter hunter;
    private ApproachChunks.Lease lease;
    private int cx, cz;

    public ResonantService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    public void load() {
        close();
        epoch = plugin.scenario().epoch();
        String key = key(epoch);
        String saved = plugin.database().call(c -> Store.meta(c, key));
        next = saved == null ? 0 : Long.parseLong(saved);
    }

    private static String key(int epoch) { return "resonant_next:" + epoch; }
    static long deadline(long now) { return now + INTERVAL; }
    public long cooldownSeconds() { return Math.ceilDiv(Math.max(0, next - plugin.clock().now()), 1000L); }
    public boolean alive() { return actor != null && actor.isValid() && !actor.isDead(); }
    boolean isHunter(Mob mob) { return actor != null && actor.equals(mob); }
    boolean incoming() { return loading != null; }
    boolean striking(Mob mob, Player player) { return isHunter(mob) && hunter.striking(player); }

    /** Retain coordinates, never a reference to the player. A fresh sound can interrupt an investigation. */
    public void hear(Location at, double radius, Awareness.Source source) {
        if (!plugin.clock().running() || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(at.getWorld())
                || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null) return;
        long now = plugin.clock().now();
        if (alive()) {
            hunter.hear(actor, at, radius, source, now, now);
        } else if (source != null && now >= next && plugin.settings().spawning().enabled()
                && ResonantHunter.reach(radius) > plugin.settings().spawning().minDistance() + 1) {
            pending = new Echo(at.clone(), radius, source, now);
        }
    }

    private boolean valid(Echo echo) {
        if (echo == null || actor != null || epoch != plugin.scenario().epoch() || !plugin.clock().running()
                || !plugin.scenario().isEnabled() || !plugin.settings().spawning().enabled()
                || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null
                || !echo.at.isWorldLoaded() || !plugin.scenario().isScenarioWorld(echo.at.getWorld())
                || plugin.clock().now() < next || plugin.clock().now() - echo.emitted > MAX_DELAY) return false;
        Player owner = Bukkit.getPlayer(echo.source.player());
        return owner != null && plugin.threat().exposed(owner) && echo.source.equals(Awareness.Source.of(plugin, owner));
    }

    /** Only the one live hunter needs steering at physics frequency. */
    public void motion() {
        if (actor == null || !alive() || !plugin.clock().running() || !plugin.scenario().isEnabled()
                || !plugin.scenario().isScenarioWorld(actor.getWorld()) || plugin.throwables().stunned(actor)) return;
        hunter.motion(actor, plugin.clock().now());
    }

    public void tick() {
        if (epoch != plugin.scenario().epoch()) load();
        if (!plugin.clock().running() || !plugin.scenario().isEnabled()) return;
        if (actor == null) {
            if (!incoming() && pending != null) approach();
            return;
        }
        if (!alive() || !plugin.mobs().tracks(actor) || !plugin.scenario().isScenarioWorld(actor.getWorld())
                || plugin.settings().archetype(ApocalypseConfig.RESONANT) == null || !hunter.tick(actor, plugin.clock().now())) {
            close();
            return;
        }
        if (lease != null) follow(actor);
    }

    private void approach() {
        if (!valid(pending)) { pending = null; return; }
        var director = plugin.director();
        if (!director.roomForResonant()) return;
        Echo request = pending;
        Location edge = director.resonantCandidate(request.at, ResonantHunter.reach(request.radius));
        if (edge == null) return;
        int x = edge.getBlockX() >> 4, z = edge.getBlockZ() >> 4;
        if (director.approachLeases().acquire(edge.getWorld(), x, z, received -> {
            try {
                if (loading != request) return;
                loading = null;
                // Recheck the latest loud signal and its life after asynchronous chunk loading.
                if (received == null || !valid(pending) || !director.roomForResonant()) return;
                Location spot = director.resonantSpot(edge);
                if (spot == null || !spawn(spot, pending)) return;
                lease = received;
                cx = x;
                cz = z;
            } finally {
                if (received != null && received != lease) received.close();
            }
        })) loading = request;
    }

    private void follow(Mob current) {
        int x = current.getLocation().getBlockX() >> 4, z = current.getLocation().getBlockZ() >> 4;
        if (cx == x && cz == z) return;
        plugin.director().approachLeases().acquire(current.getWorld(), x, z, received -> {
            if (received == null) return;
            if (actor != current || !alive() || !received.contains(current.getLocation().getBlockX() >> 4,
                    current.getLocation().getBlockZ() >> 4)) {
                received.close();
                return;
            }
            lease.close();
            lease = received;
            cx = x;
            cz = z;
        });
    }

    String summon(Location spot) {
        if (actor != null || incoming() || cooldownSeconds() > 0)
            throw new IllegalArgumentException("Résonant déjà en approche ou indisponible pendant " + cooldownSeconds() + " s.");
        if (!spawn(spot, null)) throw new IllegalArgumentException("Apparition du Résonant impossible.");
        return "Le Résonant est à l’écoute. Provoque un bruit pour le faire charger.";
    }

    private boolean spawn(Location spot, Echo echo) {
        long now = plugin.clock().now();
        Mob mob = plugin.mobs().spawn(ApocalypseConfig.RESONANT, Appearance.RESONANT, spot);
        if (mob == null) return false;
        try {
            var memory = plugin.mobs().resonantMemory(mob);
            if (!mob.isValid() || memory == null) return false;
            var brain = new ResonantHunter(plugin, memory, now);
            if (echo != null && !brain.hear(mob, echo.at, echo.radius, echo.source, echo.emitted, now)) return false;
            String key = key(epoch);
            plugin.database().call(c -> {
                Store.putMeta(c, key, Long.toString(deadline(now)));
                Store.putMeta(c, "clock_ms", Long.toString(now));
                return null;
            });
            next = deadline(now);
            hunter = brain;
            actor = mob;
            pending = null;
            return true;
        } finally {
            if (actor != mob) {
                plugin.mobs().forget(mob.getUniqueId());
                mob.remove();
            }
        }
    }

    @Override public void close() {
        pending = loading = null;
        if (hunter != null) hunter.clear();
        if (actor != null) {
            plugin.mobs().forget(actor.getUniqueId());
            if (actor.isValid()) actor.remove();
        }
        if (lease != null) lease.close();
        lease = null;
        actor = null;
        hunter = null;
    }

    /** Isolated Paper trial. No natural spawn, lease or write to the real cooldown. */
    public String trial(Location where) {
        long now = plugin.clock().now();
        Mob mob = plugin.mobs().spawn(ApocalypseConfig.RESONANT, Appearance.RESONANT, where);
        if (mob == null) throw new IllegalStateException("Résonant indisponible");
        Cow cow = null;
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
            Location sound = where.clone().add(150, 0, 0);
            if (brain.hear(mob, sound, 8, owner, now, now) || !brain.hear(mob, sound, 30, owner, now, now))
                throw new IllegalStateException("portée incorrecte");
            sound.subtract(147, 0, 0);
            if (memory.goal(now).distanceSquared(where) != 150 * 150
                    || !brain.hear(mob, sound, 1, owner, now, now) || !sound.equals(memory.goal(now)))
                throw new IllegalStateException("dernier bruit perdu");
            brain.hear(mob, where, 1, owner, now, now);
            brain.tick(mob, now);
            if (!brain.tick(mob, now + 2100) || memory.goal(now + 2100) != null || brain.tick(mob, now + 10500))
                throw new IllegalStateException("oubli après inspection");
            brain.clear();
            return "aveugle, tir à 150 blocs, diversion, inspection et départ";
        } finally {
            if (cow != null) cow.remove();
            plugin.mobs().forget(mob.getUniqueId());
            mob.remove();
        }
    }
}
