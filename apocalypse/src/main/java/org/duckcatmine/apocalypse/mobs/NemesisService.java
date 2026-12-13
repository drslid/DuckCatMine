package org.duckcatmine.apocalypse.mobs;

import com.destroystokyo.paper.entity.ai.GoalType;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/** One hunting boss per scenario. Sight grants a target, sound grants only a place to investigate. */
public final class NemesisService implements Listener, AutoCloseable {
    public static final String NEMESIS = "nemesis", SMILER = "smiler";
    private static final int SIGHT = 24;
    private static final long ABSENCE_MS = 300_000;
    private record Arrival(UUID survivor, Location wave, int epoch, long deadline) {}
    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final NemesisAdaptation adaptation;
    private final NemesisBreach breach;
    private ApproachChunks.Lease lease;
    private int chunkX, chunkZ;
    private Arrival pending;
    private boolean loading;
    private int attempts;
    private final BossBar bar = BossBar.bossBar(Component.text("NÉMÉSIS", NamedTextColor.DARK_RED, TextDecoration.BOLD), 1f,
            BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
    private final Set<UUID> viewers = new HashSet<>();
    private UUID boss;
    private int waves;
    private long nextRoar, lastMovedAt, aloneSince, nextPath, nextUpdate;
    private Location lastPosition;

    public NemesisService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        this.adaptation = new NemesisAdaptation(plugin);
        this.breach = new NemesisBreach(plugin);
    }

    public NemesisAdaptation adaptation() { return adaptation; }
    public boolean presentOrIncoming() { return pending != null || boss != null; }
    boolean incoming() { return pending != null; }

    public void load() {
        try {
            String stored = plugin.database().call(c -> Store.meta(c, "waves"));
            waves = stored == null ? 0 : Integer.parseInt(stored);
        } catch (Exception e) {
            waves = 0;
        }
    }

    public int waves() {
        return waves;
    }

    /** Waves left before the next Nemesis (0 while one is hunting). */
    public int nextIn() {
        if (presentOrIncoming()) return 0;
        int every = plugin.settings().play().survival().bossEveryWaves();
        return every - Math.floorMod(waves, every);
    }

    public Mob boss() {
        return boss != null && plugin.getServer().getEntity(boss) instanceof Mob mob && mob.isValid() && !mob.isDead() ? mob : null;
    }

    /** A horde peak or a night horde: every N waves, the Nemesis comes. */
    public void wave(List<Player> active) {
        waves++;
        int snapshot = waves;
        plugin.database().submit(c -> {
            Store.putMeta(c, "waves", Integer.toString(snapshot));
            return null;
        });
        var rules = plugin.settings().play().survival();
        if (!rules.boss() || waves % rules.bossEveryWaves() != 0 || active.isEmpty()) return;
        List<Player> survivors = active.stream().filter(this::eligible).toList();
        if (!survivors.isEmpty()) summon(survivors.get(random.nextInt(survivors.size())));
    }

    private boolean eligible(Player player) {
        return player != null && plugin.scenario().isScenarioWorld(player.getWorld()) && plugin.horror().eligible(player)
                && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player);
    }

    public boolean summon(Player target) {
        if (presentOrIncoming() || !plugin.scenario().isEnabled() || !eligible(target)) return false;
        // A horde may be acquiring chunks in the same tick. Retry on the main loop, with a deadline.
        // Existing approach groups expire within 120 s. Never evict them to make room.
        pending = new Arrival(target.getUniqueId(), target.getLocation(), plugin.scenario().epoch(), plugin.clock().now() + 150_000);
        attempts = 0;
        return true;
    }

    private boolean valid(Arrival request, Player player) {
        return pending == request && plugin.scenario().isEnabled() && request.epoch() == plugin.scenario().epoch()
                && plugin.clock().now() < request.deadline() && eligible(player) && player.getWorld().equals(request.wave().getWorld());
    }

    private boolean clearOfPlayers(Location spot) {
        for (Player p : spot.getWorld().getPlayers())
            if (!SpawnDistance.outside(spot.getX(), spot.getZ(), p.getX(), p.getZ(), NemesisRoute.MIN)) return false;
        return true;
    }

    private void attempt(Arrival request) {
        Player player = plugin.getServer().getPlayer(request.survivor());
        if (!valid(request, player) || attempts >= 10) {
            pending = null;
            plugin.events().add("boss", "Arrivée de Némésis annulée, aucun point sûr ou survivant disponible.");
            return;
        }
        ApproachChunks chunks = plugin.director().approachLeases();
        if (!plugin.director().roomForNemesis()) return;
        World world = player.getWorld();
        CityLayout city = world.getGenerator() instanceof GroundZeroGenerator ? CityLayout.of(world.getSeed()) : null;
        Location center = player.getLocation();
        for (int i = 0; i < 24; i++) {
            Location candidate = NemesisRoute.candidate(center, random);
            int x = candidate.getBlockX(), z = candidate.getBlockZ();
            if (!world.getWorldBorder().isInside(candidate) || plugin.scenario().refugeArea().near(x, z, 8)
                    || city != null && !city.openGround(x, z) || !clearOfPlayers(candidate)) continue;
            loading = chunks.acquire(world, x >> 4, z >> 4, acquired -> {
                if (pending != request) {
                    if (acquired != null) acquired.close();
                    return;
                }
                loading = false;
                if (acquired == null) return;
                try {
                    Player current = plugin.getServer().getPlayer(request.survivor());
                    if (!valid(request, current) || !plugin.director().roomForNemesis()) return;
                    Location spot = plugin.director().outdoorSpot(world, x, z);
                    if (spot == null || !NemesisRoute.inRing(spot, current.getLocation()) || !clearOfPlayers(spot)) return;
                    int height = (int) Math.ceil(1.95 * plugin.settings().archetype(NEMESIS).scale());
                    for (int dy = 1; dy < height; dy++) {
                        var block = spot.getBlock().getRelative(0, dy, 0);
                        if (!block.isPassable() || block.isLiquid()) return;
                    }
                    Zombie mob = plugin.mobs().spawn(NEMESIS, Appearance.NEMESIS, spot);
                    if (mob == null || !mob.isValid()) return;
                    configure(mob);
                    boss = mob.getUniqueId();
                    pending = null;
                    lease = acquired;
                    chunkX = x >> 4;
                    chunkZ = z >> 4;
                    long now = plugin.clock().now();
                    lastMovedAt = now;
                    nextRoar = now + 8000;
                    HuntMemory<Location> hunt = plugin.mobs().nemesisMemory(mob);
                    if (!plugin.noise().followNemesisTrail(spot, hunt)) {
                        Location corner = NemesisRoute.district(request.wave());
                        if (world.getWorldBorder().isInside(corner) && !plugin.scenario().inRefuge(corner)) {
                            corner.setY(city == null ? spot.getY() : city.groundY(corner.getBlockX(), corner.getBlockZ()) + 1);
                            hunt.investigate(corner, now, memoryMs(), false);
                        }
                    }
                    adaptation.spawn(mob);
                    announce(spot);
                } finally {
                    if (lease != acquired) acquired.close();
                }
            });
            if (loading) attempts++;
            return;
        }
        attempts++;
    }

    private long memoryMs() {
        return (long) (plugin.settings().archetype(NEMESIS).memorySeconds() * 1000);
    }

    /** Self-test only: a configured Nemesis that is not the hunting boss. */
    public Mob trial(Location at) {
        Zombie mob = plugin.mobs().spawn(NEMESIS, Appearance.NEMESIS, at);
        if (mob != null) configure(mob);
        return mob;
    }

    /** Exercise the real navigator on the isolated arena without touching a live encounter. */
    public void verifyTrail(Mob mob, HuntMemory<Location> hunt, Location signal, boolean alarm) {
        if (plugin.nemesis().isBoss(mob) || !mob.getWorld().getPlayers().isEmpty() || !NEMESIS.equals(plugin.mobs().archetypeOf(mob)))
            throw new IllegalStateException("Test de traque réservé à une arène vide");
        Location snapshot = signal.clone();
        if (alarm) plugin.noise().alarm(signal, 32);
        else plugin.noise().vehicle(signal, 24, null);
        signal.add(50, 0, 0);
        track(mob, hunt, null, plugin.clock().now());
        plugin.noise().emitInfected(mob.getLocation(), 96);
        long now = plugin.clock().now();
        if (hunt.goal(now) == null || snapshot.distanceSquared(hunt.goal(now)) > 1e-6
                || hunt.confirmed(now) || hunt.state(now) != HuntMemory.State.ALERT
                || plugin.noise().followNemesisTrail(mob.getLocation(), hunt) || !mob.getPathfinder().hasPath())
            throw new IllegalStateException("Piste de Némésis, état d’alerte ou navigation incorrects");
    }

    /** Give the detached trial boss the real decoy signal, then let Paper run the resulting path. */
    public void verifyDecoy(Mob mob, Location impact) {
        if (plugin.nemesis().isBoss(mob) || !mob.getWorld().getPlayers().isEmpty() || !NEMESIS.equals(plugin.mobs().archetypeOf(mob)))
            throw new IllegalStateException("Test de traque réservé à une arène vide");
        plugin.mobs().adopt(mob, NEMESIS);
        try {
            long now = plugin.clock().now();
            HuntMemory<Location> memory = plugin.mobs().nemesisMemory(mob);
            plugin.noise().decoy(impact, now + 12_000);
            track(mob, memory, null, now);
            if (!impact.equals(memory.goal(now)) || memory.confirmed(now) || !mob.getPathfinder().hasPath())
                throw new IllegalStateException("Némésis sans trajet vers le leurre");
        } finally {
            // The empty-world director would otherwise remove this fixture before the next physics step.
            plugin.mobs().forget(mob.getUniqueId());
        }
    }

    private void configure(Mob mob) {
        set(mob, Attribute.JUMP_STRENGTH, 0);
        set(mob, Attribute.STEP_HEIGHT, 1.1);
        // Keep native melee, physics and pathfinding. Vanilla targeting would follow a hidden attacker.
        Bukkit.getMobGoals().removeAllGoals(mob, GoalType.TARGET);
        set(mob, Attribute.SAFE_FALL_DISTANCE, 12);
        mob.setRemoveWhenFarAway(false);
        mob.setPersistent(false);
        mob.setSilent(false);
    }

    private static void set(Mob mob, Attribute attribute, double value) {
        var instance = mob.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    private void announce(Location at) {
        String hint = adaptation.label().isEmpty() ? "" : " · " + adaptation.label();
        bar.name(Component.text("NÉMÉSIS" + hint, NamedTextColor.DARK_RED, TextDecoration.BOLD));
        plugin.events().add("boss", "Le Némésis est arrivé (vague " + waves + ")" + hint);
        for (Player player : at.getWorld().getPlayers()) {
            if (!plugin.sessions().isSurvivor(player)) continue;
            player.showTitle(Title.title(Component.text("NÉMÉSIS", NamedTextColor.DARK_RED, TextDecoration.BOLD),
                    Component.text("Il suit les bruits. Perds-le de vue.", NamedTextColor.RED),
                    Title.Times.times(java.time.Duration.ofMillis(300), java.time.Duration.ofSeconds(4), java.time.Duration.ofSeconds(1))));
            Vector toward = at.toVector().subtract(player.getLocation().toVector()).setY(0);
            Location from = player.getLocation().add(toward.lengthSquared() > 1 ? toward.normalize().multiply(12) : new Vector());
            roarSound(player, from);
        }
    }

    private void roarSound(Player listener, Location from) {
        listener.playSound(from, Sound.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 2f, 0.45f);
        listener.playSound(from, Sound.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 2f, 0.55f);
        listener.playSound(from, Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 1.2f, 0.5f);
        listener.playSound(from, "duckcatmine:horror.nemesis_roar", SoundCategory.HOSTILE, 2f, 1f);
    }

    /** Every five ticks. Navigation, chunk changes and player cues have independent lower rates. */
    public void tick() {
        if (pending != null) {
            if (!loading) attempt(pending);
            return;
        }
        if (boss == null) return;
        Mob mob = boss();
        if (mob == null || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(mob.getWorld())
                || plugin.scenario().inRefuge(mob.getLocation()) || !plugin.mobs().tracks(mob)) {
            close();
            return;
        }
        long now = plugin.clock().now();
        Location here = mob.getLocation();
        if (now >= nextUpdate) {
            nextUpdate = now + 1000;
            hold(mob);
            updateBar(mob);
            adaptation.tick(mob, now);
        }
        HuntMemory<Location> hunt = plugin.mobs().nemesisMemory(mob);
        Player visible = null;
        double best = SIGHT * SIGHT;
        boolean present = false;
        for (Player player : mob.getWorld().getPlayers()) {
            if (!eligible(player)) continue;
            present = true;
            if (hunt.diverted(now)) break;
            double distance = player.getLocation().distanceSquared(here);
            if (distance > best || plugin.noise().concealed(player, mob) || !plugin.mobs().canSee(mob, player)) continue;
            visible = player;
            best = distance;
        }
        if (!present) {
            if (aloneSince == 0) aloneSince = now;
            if (now - aloneSince >= ABSENCE_MS) { close(); return; }
            if (mob.getTarget() != null) mob.setTarget(null);
            mob.getPathfinder().stopPathfinding();
            breach.tick(mob, null, lastMovedAt, now);
            return;
        }
        aloneSince = 0;
        track(mob, hunt, visible, now);
    }

    private void track(Mob mob, HuntMemory<Location> hunt, Player visible, long now) {
        Location here = mob.getLocation();
        boolean diverted = hunt.diverted(now);
        if (diverted) visible = null;
        if (lastPosition == null || lastPosition.distanceSquared(here) > .25) {
            lastPosition = here;
            lastMovedAt = now;
        }
        if (visible != null) {
            hunt.see(visible.getLocation(), now, memoryMs());
            if (mob.getTarget() != visible) mob.setTarget(visible);
        } else {
            if (mob.getTarget() != null) {
                mob.setTarget(null);
                mob.getPathfinder().stopPathfinding();
                nextPath = 0;
            }
            if (!diverted) {
                boolean siren = isBoss(mob) && plugin.threat().guideNemesis(mob.getWorld(), hunt, now);
                if (!siren) plugin.noise().followNemesisTrail(here, hunt);
            }
        }
        Location goal = hunt.goal(now);
        if (goal != null && (plugin.scenario().inRefuge(goal) || !mob.getWorld().equals(goal.getWorld()))) {
            hunt.clear();
            goal = null;
        } else if (goal != null && visible == null && here.distanceSquared(goal) < (diverted ? 4 : .75)) {
            // Stay distracted at the device while it is still ringing, without requesting an idle path.
            if (!diverted) hunt.clear();
            goal = null;
        }
        if (breach.tick(mob, hunt.confirmed(now) ? goal : null, lastMovedAt, now)) {
            if (!breach.charging()) {
                lastMovedAt = now;
                nextPath = 0;
            }
            return;
        }
        if (visible != null) {
            if (now >= nextRoar) roar(mob, visible, now);
            return;
        }
        if (goal == null) {
            if (nextPath > 0) mob.getPathfinder().stopPathfinding();
            nextPath = 0;
            return;
        }
        boolean stuck = now - lastMovedAt > 2000;
        if (now < nextPath || diverted && !stuck && mob.getPathfinder().hasPath()) return;
        nextPath = now + 1000;
        navigate(mob, goal, stuck);
    }

    /** At most three local probes per second. A blocked street permits a detour, never a teleport. */
    private void navigate(Mob mob, Location goal, boolean stuck) {
        Location here = mob.getLocation();
        World world = here.getWorld();
        for (double turn : stuck ? new double[]{.85, -.85, 0} : new double[]{0, .85, -.85}) {
            Location waypoint = NemesisRoute.step(here, goal, turn);
            if (!allowedStep(waypoint) || !world.isChunkLoaded(waypoint.getBlockX() >> 4, waypoint.getBlockZ() >> 4)
                    || !world.getWorldBorder().isInside(waypoint)) continue;
            if (!waypoint.equals(goal)) {
                int top = world.getHighestBlockYAt(waypoint, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
                if (Math.abs(top - here.getY()) < 6) waypoint.setY(top);
            }
            var path = mob.getPathfinder().findPath(waypoint);
            if (path == null || path.getFinalPoint() == null || path.getFinalPoint().distanceSquared(here) < .5
                    || !path.getPoints().stream().allMatch(this::allowedStep)) continue;
            if (mob.getPathfinder().moveTo(path, 1.0)) return;
        }
    }

    private boolean allowedStep(Location step) {
        return !plugin.scenario().inRefuge(step)
                && (lease == null || lease.contains(step.getBlockX() >> 4, step.getBlockZ() >> 4));
    }

    private void roar(Mob mob, Player target, long now) {
        plugin.horrorModels().play(mob, HorrorRig.Action.ROAR);
        var archetype = plugin.settings().archetype(NEMESIS);
        double radius = archetype == null ? 96 : archetype.ability("roar-radius", 96);
        nextRoar = now + (long) ((archetype == null ? 25 : archetype.ability("roar-cooldown-seconds", 25)) * 1000);
        Location at = mob.getEyeLocation();
        for (Player player : mob.getWorld().getPlayers())
            if (player.getLocation().distanceSquared(at) < 160 * 160) roarSound(player, at);
        mob.getWorld().spawnParticle(Particle.SONIC_BOOM, at, 3, 0.5, 0.3, 0.5, 0);
        mob.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 20, 0.6, 0.4, 0.6, 0.02);
        plugin.noise().emitInfected(mob.getLocation(), radius);
        int reinforcements = archetype == null ? 6 : (int) archetype.ability("reinforcements", 6);
        if (reinforcements > 0) plugin.director().reinforce(target, reinforcements);
        for (Player player : mob.getWorld().getPlayers())
            if (plugin.sessions().isSurvivor(player) && player.getLocation().distanceSquared(at) < 24 * 24)
                player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, false, true));
    }

    private void updateBar(Mob mob) {
        var max = mob.getAttribute(Attribute.MAX_HEALTH);
        bar.progress((float) Math.max(0, Math.min(1, mob.getHealth() / (max == null ? 400 : max.getValue()))));
        Set<UUID> now = new HashSet<>();
        for (Player player : mob.getWorld().getPlayers())
            if (player.getLocation().distanceSquared(mob.getLocation()) < 128 * 128) { now.add(player.getUniqueId()); player.showBossBar(bar); }
        for (UUID id : viewers) if (!now.contains(id)) { Player p = plugin.getServer().getPlayer(id); if (p != null) p.hideBossBar(bar); }
        viewers.clear();
        viewers.addAll(now);
    }

    /** Transfer the shared entity-ticking lease only once the next neighbourhood is ready. */
    private void hold(Mob mob) {
        int x = mob.getLocation().getBlockX() >> 4, z = mob.getLocation().getBlockZ() >> 4;
        if (loading || x == chunkX && z == chunkZ) return;
        UUID id = boss;
        loading = plugin.director().approachLeases().acquire(mob.getWorld(), x, z, next -> {
            if (!id.equals(boss)) {
                if (next != null) next.close();
                return;
            }
            loading = false;
            if (next == null) return;
            Location current = mob.getLocation();
            if (!mob.isValid() || !next.contains(current.getBlockX() >> 4, current.getBlockZ() >> 4)) {
                next.close();
                return;
            }
            lease.close();
            lease = next;
            chunkX = x;
            chunkZ = z;
        });
    }

    private void clear() {
        boss = null;
        pending = null;
        loading = false;
        if (lease != null) lease.close();
        lease = null;
        breach.clear();
        adaptation.clear();
        bar.name(Component.text("NÉMÉSIS", NamedTextColor.DARK_RED, TextDecoration.BOLD));
        for (UUID id : viewers) { Player p = plugin.getServer().getPlayer(id); if (p != null) p.hideBossBar(bar); }
        viewers.clear();
        lastPosition = null;
        nextPath = nextUpdate = aloneSince = 0;
    }

    /** One blow from the Nemesis kills; the Souriant needs two. Armour does not save you. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onStrike(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player) || !plugin.sessions().isSurvivor(player)) return;
        String kind = plugin.mobs().archetypeOf(event.getDamager());
        if (!NEMESIS.equals(kind) && !SMILER.equals(kind)) return;
        var max = player.getAttribute(Attribute.MAX_HEALTH);
        double full = max == null ? 20 : max.getValue();
        double blow = NEMESIS.equals(kind) ? full * 10 : full / 2 + 0.5;
        event.setDamage(EntityDamageEvent.DamageModifier.BASE, blow);
        for (var modifier : List.of(EntityDamageEvent.DamageModifier.ARMOR, EntityDamageEvent.DamageModifier.MAGIC, EntityDamageEvent.DamageModifier.RESISTANCE,
                EntityDamageEvent.DamageModifier.BLOCKING, EntityDamageEvent.DamageModifier.ABSORPTION))
            if (event.isApplicable(modifier)) event.setDamage(modifier, 0);
        if (NEMESIS.equals(kind)) player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.5f, 0.5f);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!event.getEntity().getUniqueId().equals(boss)) return;
        Location at = event.getEntity().getLocation();
        clear();
        plugin.events().add("boss", "Le Némésis est tombé");
        for (Player player : at.getWorld().getPlayers()) {
            if (!plugin.sessions().isSurvivor(player)) continue;
            player.showTitle(Title.title(Component.text("Le Némésis est tombé", NamedTextColor.GOLD),
                    Component.text("Pour cette fois.", NamedTextColor.GRAY)));
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 0.8f);
        }
    }

    /** Every second: the Souriant laughs near survivors; at night only its grin shows when the pack is missing. */
    public void smilers() {
        World world = plugin.scenario().world();
        if (world == null) return;
        boolean night = !world.isDayTime() || plugin.threat().eclipse();
        for (UUID id : plugin.mobs().trackedIds()) {
            if (!(plugin.getServer().getEntity(id) instanceof Mob mob) || !SMILER.equals(plugin.mobs().archetypeOf(mob))) continue;
            if (!plugin.horrorModels().active(mob)) {
                if (night) mob.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 40, 0, false, false, false));
                else mob.removePotionEffect(PotionEffectType.INVISIBILITY);
            }
            if (random.nextInt(6) == 0)
                for (Player player : world.getPlayers())
                    if (player.getLocation().distanceSquared(mob.getLocation()) < 20 * 20) {
                        world.playSound(mob.getLocation(), Sound.ENTITY_WITCH_CELEBRATE, SoundCategory.HOSTILE, 1f, 0.55f);
                        break;
                    }
        }
    }

    public boolean isBoss(Entity entity) {
        return entity != null && entity.getUniqueId().equals(boss);
    }

    @Override
    public void close() {
        Mob mob = boss();
        if (mob != null) mob.remove();
        if (boss != null) plugin.mobs().forget(boss);
        clear();
    }
}
