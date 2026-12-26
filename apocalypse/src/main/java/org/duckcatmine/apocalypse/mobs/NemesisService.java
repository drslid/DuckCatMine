package org.duckcatmine.apocalypse.mobs;

import com.destroystokyo.paper.entity.ai.GoalType;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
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
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.perception.Awareness;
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
    private long nextRoar, lastMovedAt, aloneSince, nextPath, nextUpdate;
    private Location lastPosition, stairGoal, stoopingGoal;
    private long nextStairProbe;

    public NemesisService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        this.adaptation = new NemesisAdaptation(plugin);
        this.breach = new NemesisBreach(plugin);
    }

    public NemesisAdaptation adaptation() { return adaptation; }
    public boolean presentOrIncoming() { return pending != null || boss != null; }
    boolean incoming() { return pending != null; }

    public int waves() {
        return plugin.threat().wave();
    }

    /** Waves left before the next Nemesis (0 while one is hunting). */
    public int nextIn() {
        if (presentOrIncoming()) return 0;
        int every = plugin.settings().play().survival().bossEveryWaves();
        return plugin.threat().untilBoss(every);
    }

    public Mob boss() {
        return boss != null && plugin.getServer().getEntity(boss) instanceof Mob mob && mob.isValid() && !mob.isDead() ? mob : null;
    }

    /** A horde peak or a night horde: every N waves, the Nemesis comes. */
    public boolean wave(List<Player> active) {
        var rules = plugin.settings().play().survival();
        if (!rules.boss() || nextIn() != 1 || active.isEmpty()) return false;
        List<Player> survivors = active.stream().filter(this::eligible).toList();
        return !survivors.isEmpty() && summon(survivors.get(random.nextInt(survivors.size())));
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
        CityLayout city = world.getGenerator() instanceof GroundZeroGenerator ? CityLayout.of(world) : null;
        Location center = player.getLocation();
        for (int i = 0; i < 24; i++) {
            Location candidate = NemesisRoute.candidate(center, random);
            int x = candidate.getBlockX(), z = candidate.getBlockZ();
            if (!world.getWorldBorder().isInside(candidate)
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
                        Location corner = NemesisRoute.district(request.wave(), city);
                        if (world.getWorldBorder().isInside(corner)) {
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

    /** Repeated five-tick tracking in the empty Paper arena, with no live player or siege target. */
    public Runnable trialStairs(Mob mob, Location landing) {
        if (plugin.nemesis().isBoss(mob) || !mob.getWorld().getPlayers().isEmpty() || !NEMESIS.equals(plugin.mobs().archetypeOf(mob)))
            throw new IllegalStateException("Test de traque réservé à une arène vide");
        var memory = new HuntMemory<Location>();
        long now = plugin.clock().now();
        memory.divert(landing, now, now + 12000);
        return () -> track(mob, memory, null, plugin.clock().now());
    }

    private void configure(Zombie mob) {
        set(mob, Attribute.JUMP_STRENGTH, 0);
        set(mob, Attribute.STEP_HEIGHT, 1.1);
        // Keep native melee, physics and pathfinding. Vanilla targeting would follow a hidden attacker.
        Bukkit.getMobGoals().removeAllGoals(mob, GoalType.TARGET);
        // Native idle walks can replace the sound path midway up the stairs. track() owns wandering.
        Bukkit.getMobGoals().removeGoal(mob, VanillaGoal.WATER_AVOIDING_RANDOM_STROLL);
        Bukkit.getMobGoals().removeGoal(mob, VanillaGoal.MOVE_THROUGH_VILLAGE);
        set(mob, Attribute.SAFE_FALL_DISTANCE, 12);
        mob.setRemoveWhenFarAway(false);
        mob.setPersistent(false);
    }

    private static void set(Mob mob, Attribute attribute, double value) {
        var instance = mob.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    private void announce(Location at) {
        String hint = adaptation.label().isEmpty() ? "" : " · " + adaptation.label();
        bar.name(Component.text("NÉMÉSIS" + hint, NamedTextColor.DARK_RED, TextDecoration.BOLD));
        plugin.events().add("boss", "Le Némésis est arrivé (vague " + waves() + ")" + hint);
        for (Player player : at.getWorld().getPlayers()) {
            if (!plugin.sessions().isSurvivor(player)) continue;
            player.showTitle(Title.title(Component.text("NÉMÉSIS", NamedTextColor.DARK_RED, TextDecoration.BOLD),
                    Component.text("Il suit les bruits. Perds-le de vue.", NamedTextColor.RED),
                    Title.Times.times(java.time.Duration.ofMillis(300), java.time.Duration.ofSeconds(4), java.time.Duration.ofSeconds(1))));
            roarSound(player, at);
        }
    }

    private void roarSound(Player listener, Location at) {
        InfectedAudio.ROAR.cue(plugin, listener, at, "nemesis_roar", Sound.ENTITY_RAVAGER_ROAR, 1f, .45f);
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
                || !plugin.mobs().tracks(mob)) {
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
            if (distance > best || !plugin.mobs().canSee(mob, player)) continue;
            visible = player;
            best = distance;
        }
        if (!present) {
            if (aloneSince == 0) aloneSince = now;
            if (now - aloneSince >= ABSENCE_MS) { close(); return; }
            if (mob.getTarget() != null) mob.setTarget(null);
            mob.getPathfinder().stopPathfinding();
            stairGoal = stoopingGoal = null;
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
            hunt.see(visible.getLocation(), now, memoryMs(), Awareness.Source.of(plugin, visible));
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
        if (goal != null && !mob.getWorld().equals(goal.getWorld())) {
            hunt.clear();
            goal = null;
        } else if (goal != null && visible == null && here.distanceSquared(goal) < (diverted ? 4 : .75)) {
            // Stay distracted at the device while it is still ringing, without requesting an idle path.
            if (!diverted) hunt.clear();
            goal = null;
        }
        if (climb(mob, goal, now)) {
            if (visible != null && now >= nextRoar) roar(mob, visible, now);
            return;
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
            if (nextPath > 0) {
                if (diverted) mob.getPathfinder().stopPathfinding();
                else plugin.mobs().wanderOff(mob, this::allowedStep);
            }
            nextPath = 0;
            return;
        }
        boolean stuck = now - lastMovedAt > 2000;
        if (now < nextPath || diverted && !stuck && mob.getPathfinder().hasPath()) return;
        nextPath = now + 1000;
        navigate(mob, goal, stuck);
    }

    /** Prefer a connected landing over a street waypoint or a charge against the wall below it. */
    private boolean climb(Mob mob, Location goal, long now) {
        var nav = mob.getPathfinder();
        if (stairGoal != null) {
            if (goal != null && stairGoal.distanceSquared(goal) <= 2.25 && nav.hasPath()
                    && now - lastMovedAt < 2000) return true;
            if (now - lastMovedAt >= 2000) nextStairProbe = now + 1500;
            stairGoal = null;
            nav.stopPathfinding();
            breach.standIfClear(mob);
            nextPath = 0;
        }
        // Paper refreshes the collision box on the next entity tick after a scale change.
        // Discard the old partial path and retry only if the same evidence is still current.
        if (stoopingGoal != null) {
            Location previous = stoopingGoal;
            stoopingGoal = null;
            nav.stopPathfinding();
            if (goal == null || previous.distanceSquared(goal) > 2.25 || !accessible(goal) || !stairsPath(mob, goal)) {
                breach.standIfClear(mob);
                nextStairProbe = now + 2500;
                return false;
            }
        } else {
            if (goal == null || now < nextStairProbe || !NemesisRoute.upstairs(mob.getLocation(), goal)
                    || !accessible(goal)) return false;
            nextStairProbe = now + 1000;
            if (!stairsPath(mob, goal)) {
                if (breach.charging() || !breach.stoop(mob, now)) return false;
                nav.stopPathfinding();
                stoopingGoal = goal.clone();
                return true;
            }
        }
        breach.cancelCharge();
        stairGoal = goal.clone();
        lastMovedAt = now;
        return true;
    }

    private boolean stairsPath(Mob mob, Location goal) {
        var nav = mob.getPathfinder();
        var path = nav.findPath(goal);
        return path != null && NemesisRoute.reachesLanding(path.getFinalPoint(), goal)
                && path.getPoints().stream().allMatch(this::accessible) && nav.moveTo(path, 1);
    }

    private boolean accessible(Location point) {
        return allowedStep(point) && point.isChunkLoaded() && point.getWorld().getWorldBorder().isInside(point);
    }

    /** At most three local probes per second. A blocked street permits a detour, never a teleport. */
    private void navigate(Mob mob, Location goal, boolean stuck) {
        Location here = mob.getLocation();
        World world = here.getWorld();
        for (double turn : stuck ? new double[]{.85, -.85, 0} : new double[]{0, .85, -.85}) {
            Location waypoint = NemesisRoute.step(here, goal, turn);
            if (!accessible(waypoint)) continue;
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
        return lease == null || lease.contains(step.getBlockX() >> 4, step.getBlockZ() >> 4);
    }

    private void roar(Mob mob, Player target, long now) {
        plugin.horrorModels().play(mob, HorrorRig.Action.ROAR);
        var archetype = plugin.settings().archetype(NEMESIS);
        double radius = archetype == null ? 96 : archetype.ability("roar-radius", 96);
        nextRoar = now + (long) ((archetype == null ? 25 : archetype.ability("roar-cooldown-seconds", 25)) * 1000);
        Location at = mob.getEyeLocation();
        for (Player player : mob.getWorld().getPlayers())
            roarSound(player, at);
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
        lastPosition = stairGoal = stoopingGoal = null;
        nextStairProbe = 0;
        nextPath = nextUpdate = aloneSince = 0;
    }

    /** Both ignore armour. Nemesis targets at least the current health before the intoxication reduction. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onStrike(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player) || !plugin.sessions().isSurvivor(player)) return;
        String kind = plugin.mobs().archetypeOf(event.getDamager());
        if (!NEMESIS.equals(kind) && !SMILER.equals(kind)) return;
        if (!(event.getDamager() instanceof Mob mob)) return;
        var attack = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attack == null) return;
        double blow = piercingBlow(NEMESIS.equals(kind), attack.getBaseValue(), player.getHealth());
        event.setDamage(EntityDamageEvent.DamageModifier.BASE, blow);
        for (var modifier : List.of(EntityDamageEvent.DamageModifier.ARMOR, EntityDamageEvent.DamageModifier.MAGIC, EntityDamageEvent.DamageModifier.RESISTANCE,
                EntityDamageEvent.DamageModifier.BLOCKING, EntityDamageEvent.DamageModifier.ABSORPTION))
            if (event.isApplicable(modifier)) event.setDamage(modifier, 0);
        if (NEMESIS.equals(kind)) InfectedAudio.ACTION.play(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.5f);
    }

    static double piercingBlow(boolean nemesis, double scaledDamage, double health) {
        return nemesis ? Math.max(scaledDamage, health) : scaledDamage;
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
        boolean night = !world.isDayTime();
        for (UUID id : plugin.mobs().trackedIds()) {
            if (!(plugin.getServer().getEntity(id) instanceof Mob mob) || mob.getWorld() != world
                    || !SMILER.equals(plugin.mobs().archetypeOf(mob))) continue;
            Location at = mob.getLocation();
            if (!plugin.horrorModels().active(mob)) {
                if (night || plugin.threat().eclipseAt(at))
                    mob.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 40, 0, false, false, false));
                else mob.removePotionEffect(PotionEffectType.INVISIBILITY);
            }
            if (random.nextInt(6) == 0)
                InfectedAudio.VOICE.cue(plugin, mob.getEyeLocation(), "smiler_laugh", Sound.ENTITY_WITCH_CELEBRATE, 1f, .55f);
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
