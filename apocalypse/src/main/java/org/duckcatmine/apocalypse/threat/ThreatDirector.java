package org.duckcatmine.apocalypse.threat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.threat.Atmosphere.Event;

/**
 * Persistent threat and tension cycle (spec §16). The level only rises while survivors actually play
 * (never during absences, never reset by a death); it raises the local cap and the share of special infected.
 * The cycle alternates calm, signs, pressure, a peak with a horde, then relief; nightfall and loud noises add pressure.
 */
public final class ThreatDirector {
    public enum Phase {
        CALM("calm", "calme"), SIGNS("signs", "indices"), PRESSURE("pressure", "pression"), PEAK("peak", "pic"), RELIEF("relief", "répit");

        final String key;
        final String label;

        Phase(String key, String label) {
            this.key = key;
            this.label = label;
        }

        public String label() {
            return label;
        }

        Phase next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private static final double START_LEVEL = 1.0;
    public static final int MAX_LEVEL = WaveProgress.LIMIT;
    private static final long PERSIST_MS = 30_000;
    private static final long NOISE_PEAK_DELAY_MS = 15_000;

    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private WaveProgress progress = WaveProgress.START;
    private Phase phase = Phase.CALM;
    private long phaseEnds;
    private long lastTick;
    private long lastPersist;
    private boolean wasNight;
    private int hordes;
    private final Atmosphere sky = new Atmosphere();
    private final Migration migration;
    private ExtractionPressure extraction;
    private final Set<UUID> viewers = new HashSet<>();
    private final BossBar bar = BossBar.bossBar(Component.empty(), 1, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);

    public ThreatDirector(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        migration = new Migration(plugin);
    }

    public void load() throws PersistenceException {
        progress = plugin.database().call(WaveProgress::read);
        restartCycle();
    }

    private void restartCycle() {
        long now = plugin.clock().now();
        phase = Phase.CALM;
        phaseEnds = now + seconds(Phase.CALM);
        lastTick = lastPersist = now;
        World world = plugin.scenario().world();
        wasNight = world != null && !world.isDayTime();
        hordes = 0;
    }

    public double level() { return progress.level(); }
    public int rank() { return progress.rank(); }
    public int wave() { return progress.wave(); }
    public int tier() { return progress.tier(); }
    public double healthMultiplier() { return progress.healthMultiplier(); }
    public double health(double base) { return progress.health(base); }
    public double damageMultiplier() { return progress.damageMultiplier(); }
    public double rewardMultiplier() { return progress.rewardMultiplier(); }

    public int untilBoss(int every) {
        return every - Math.floorMod(progress.rounds(), every);
    }

    public String waveSummary() {
        String stage = wave() == 0 ? "Préparation · vague 1" : "Vague " + wave();
        return String.format(Locale.FRANCE, "%s/%d · Infectés ×%.3f PV · ×%.3f dégâts",
                stage, MAX_LEVEL, healthMultiplier(), damageMultiplier());
    }

    public Phase phase() {
        return phase;
    }

    public long secondsLeft() {
        return Math.max(0, (phaseEnds - plugin.clock().now()) / 1000);
    }

    public int hordes() {
        return hordes;
    }

    public boolean busy() { return sky.busy(); }
    public boolean eclipse() { return sky.active(Event.ECLIPSE); }

    /** Local effect of the event. Never use shelter to suppress infection, noise or migration. */
    public boolean eclipseAt(Location feet) {
        return eclipse() && plugin.scenario().isScenarioWorld(feet.getWorld()) && feet.isChunkLoaded()
                && !IndoorSpawns.eclipseShelter(feet, plugin.scenario().generatedCity());
    }

    public boolean eclipseFor(Player player) {
        return eclipse() && exposed(player) && !plugin.metro().aboard(player) && eclipseAt(player.getLocation());
    }

    public boolean raining() { return sky.active(Event.RAIN); }
    /** Reserve capacity as early as the warning, before the next approach request. */
    public boolean migrating() { return sky.event() == Event.MIGRATION; }
    /** After materialization the same walkers already count towards the global and archetype caps. */
    public int reservedWalkers() {
        if (!migrating()) return 0;
        return migration.active() ? migration.reservedWalkers() : Migration.SIZE;
    }
    public boolean marching(Entity entity) { return migration.marching(entity); }
    public void hear(Location at, double radius) {
        if (sky.active(Event.MIGRATION)) migration.hear(at, radius);
    }

    public boolean exposed(Player player) {
        return plugin.scenario().isEnabled() && plugin.clock().running() && player.isOnline() && !player.isDead()
                && player.getGameMode() == GameMode.SURVIVAL && plugin.sessions().isSurvivor(player)
                && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player) && !plugin.protection().isProtected(player);
    }

    public record Forecast(String phase, String kind, String label, String hint, long secondsLeft,
                           boolean automatic, boolean canMarch, String route, int count, int progress) {}

    private boolean canMarch() {
        World world = plugin.scenario().world();
        return extraction == null && world != null && migration.eligible(world, world.getPlayers());
    }

    public Forecast forecast() {
        Event kind = sky.event();
        boolean column = sky.active(Event.MIGRATION);
        return new Forecast(kind == null ? "idle" : sky.warning() ? "warning" : "active",
                kind == null ? "" : kind.id(), kind == null ? "" : kind.label, kind == null ? "" : kind.hint,
                column ? migration.secondsLeft() : sky.secondsLeft(plugin.clock().now()),
                rules().atmosphericEvents(), !busy() && !plugin.cold().busy() && canMarch(),
                column ? migration.route() : "", column ? migration.count() : 0, column ? migration.progress() : 0);
    }

    public String summary() {
        Forecast f = forecast();
        if (!busy()) return f.automatic() ? "Météo calme · Surveillance automatique" : "Météo calme · Déclenchement manuel";
        if (sky.active(Event.MIGRATION))
            return f.label() + " · " + f.route() + " · " + f.count() + " en marche · " + f.progress() + " %";
        return f.label() + (sky.warning() ? " dans " : " · encore ") + Durations.clock(f.secondsLeft() * 1000);
    }

    /** Same checks for commands and web controls, including requests from old snapshots. */
    public String control(String action) {
        if (action.equals("stop")) {
            if (!busy()) return "Aucun événement atmosphérique en cours.";
            finish("Alerte levée par l’administration.");
            return null;
        }
        Event kind = switch (action) {
            case "eclipse" -> Event.ECLIPSE;
            case "rain" -> Event.RAIN;
            case "migration" -> Event.MIGRATION;
            default -> null;
        };
        if (kind == null) return "Utilise /apoc admin meteo eclipse|rain|migration|stop.";
        if (!plugin.scenario().isEnabled() || plugin.scenario().world() == null || !plugin.clock().running()) return "Ouvre Ground Zero pour lancer un événement.";
        if (busy() || plugin.cold().busy()) return "Une alerte est déjà en cours. Termine-la avant de continuer.";
        if (kind == Event.MIGRATION && extraction != null) return "Attends la fin de l’extraction pour lancer une migration.";
        if (kind == Event.MIGRATION && !canMarch())
            return "La migration exige un survivant exposé près d’une avenue de la ville et 32 places d’Errants disponibles.";
        announce(kind, plugin.clock().now());
        return null;
    }

    private void announce(Event kind, long now) {
        int seconds = switch (kind) {
            case ECLIPSE -> rules().eclipseSeconds();
            case RAIN -> rules().rainSeconds();
            case MIGRATION -> 0; // the column itself owns its route and deadline
        };
        if (!sky.announce(kind, now, plugin.scenario().epoch(), seconds)) return;
        plugin.events().add("atmosphere", summary());
        display(active(plugin.scenario().world()), now);
    }

    private void updateEvent(World world, List<Player> active, long now) {
        if (!busy()) return;
        if (sky.stale(plugin.scenario().epoch())) { clear(); return; }
        if (sky.begin(now)) {
            if (migrating() && !migration.start(world, active)) {
                finish("Traversée annulée, aucun axe ou groupe disponible.");
                return;
            }
            if (sky.active(Event.ECLIPSE))
                plugin.events().radio("eclipse", "atmosphere", "Début de l’éclipse · " + sky.event().hint);
            else plugin.events().add("atmosphere", summary());
        }
        if (sky.active(Event.MIGRATION)) {
            migration.tick(active);
            if (!migration.active()) { finish("Fin du passage de la horde."); return; }
        } else if (sky.expired(now)) {
            finish("Fin de l’événement · " + sky.event().label);
            return;
        }
        display(active, now);
    }

    private void display(List<Player> active, long now) {
        var kind = sky.event();
        bar.color(sky.warning() ? BossBar.Color.YELLOW : switch (kind) {
            case ECLIPSE -> BossBar.Color.PURPLE;
            case RAIN -> BossBar.Color.GREEN;
            case MIGRATION -> BossBar.Color.RED;
        }).progress(sky.active(Event.MIGRATION) ? Math.clamp(migration.progress() / 100f, 0f, 1f) : sky.remaining(now))
                .name(Component.text(summary()));
        Set<UUID> present = new HashSet<>();
        for (Player player : active) {
            present.add(player.getUniqueId());
            if (viewers.add(player.getUniqueId())) {
                player.showBossBar(bar);
                player.playSound(player.getLocation(), Sound.BLOCK_BELL_RESONATE, SoundCategory.AMBIENT, .7f, .55f);
                Text.warn(player, kind.label + " · " + kind.hint);
            }
        }
        viewers.removeIf(id -> {
            if (present.contains(id)) return false;
            hide(id);
            return true;
        });
    }

    private void hide(UUID id) {
        Player player = plugin.getServer().getPlayer(id);
        if (player != null) player.hideBossBar(bar);
    }

    private void finish(String message) {
        for (UUID id : viewers) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) Text.info(player, message);
        }
        plugin.events().add("atmosphere", message);
        clear();
    }

    public void clear() {
        Event ended = sky.event();
        sky.clear();
        viewers.forEach(this::hide);
        viewers.clear();
        if (ended == Event.ECLIPSE) plugin.handLight().endEclipse();
        if (ended == Event.RAIN) plugin.thirst().endRain();
        if (ended == Event.MIGRATION) migration.stop();
    }

    public String migrationTest(Location base) { return migration.test(base); }

    /** Called at activation and once per scenario second, with the remaining participants. */
    public void extraction(Location center, int elapsedSeconds, List<Player> survivors) {
        if (elapsedSeconds < 0 || elapsedSeconds >= 120 || migrating() || !plugin.scenario().isScenarioWorld(center.getWorld())
                || survivors.stream().noneMatch(p -> p.getWorld() == center.getWorld() && exposed(p))) {
            endExtraction();
            return;
        }
        if (extraction == null) extraction = new ExtractionPressure(center);
        var kinds = extraction.advance(elapsedSeconds);
        if (kinds.isEmpty()) return;
        int count = plugin.director().extraction(center, kinds).size();
        if (count > 0) plugin.events().add("extraction", "Renforts à " + elapsedSeconds + " s · " + count + " infectés");
    }

    public void endExtraction() { extraction = null; }

    public boolean guideNemesis(World world, HuntMemory<Location> hunt, long now) {
        return extraction != null && extraction.guide(world, hunt, now);
    }

    /** Temporary roof above the next district. Never summon or move the real boss during a test. */
    public String extractionTest(Location base) {
        World world = base.getWorld();
        if (extraction != null || migrating() || !plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test réservé à la ville vide, hors extraction et migration");
        int before = plugin.mobs().count(), tickets = plugin.director().approachChunks();
        Location center = base.getBlock().getLocation().add(96.5, 0, .5);
        List<Block> floor = new ArrayList<>();
        List<Mob> wave = List.of();
        try {
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                Block block = center.getBlock().getRelative(x, -1, z);
                if (!block.getType().isAir()) throw new IllegalStateException("Plateforme occupée");
                floor.add(block);
                block.setType(Material.SMOOTH_STONE, false);
            }
            extraction = new ExtractionPressure(center);
            var kinds = extraction.advance(75);
            wave = plugin.director().extraction(center, kinds);
            if (wave.size() != 3 || !extraction.advance(75).isEmpty())
                throw new IllegalStateException("Vague tardive incomplète ou répétée");
            for (int i = 0; i < wave.size(); i++) {
                Mob mob = wave.get(i);
                if (!kinds.get(i).equals(plugin.mobs().archetypeOf(mob)) || mob.getTarget() != null
                        || !center.equals(plugin.mobs().searchGoal(mob)) || mob.getY() != center.getY()
                        || mob.getLocation().distanceSquared(center) < 121 || mob.getLocation().distanceSquared(center) > 169)
                    throw new IllegalStateException("Approche incorrecte du " + kinds.get(i));
            }
            var hunt = new HuntMemory<Location>();
            long now = plugin.clock().now();
            if (!guideNemesis(world, hunt, now) || !center.equals(hunt.goal(now)) || hunt.confirmed(now))
                throw new IllegalStateException("Signal de Némésis incorrect");
        } finally {
            endExtraction();
            for (Mob mob : wave) {
                mob.remove();
                plugin.mobs().forget(mob.getUniqueId());
            }
            for (Block block : floor) block.setType(Material.AIR, false);
        }
        if (plugin.mobs().count() != before || plugin.director().approachChunks() != tickets)
            throw new IllegalStateException("Renforts ou tickets résiduels");
        return "Trois archétypes sur le toit, approche de la balise, signal de Némésis sans cible confirmée";
    }

    /** Extra local cap from the threat level, scaled by the current phase. */
    public int localCap(int base) {
        ApocalypseConfig.Threat rules = rules();
        int bonus = (int) Math.min(rules.maxLocalBonus(), Math.floor((level() - START_LEVEL) / 2));
        return (int) Math.round((base + bonus) * rules.cycleFactors().getOrDefault(phase.key, 1.0));
    }

    /** Weight multiplier for special archetypes. */
    public double specialBoost() {
        ApocalypseConfig.Threat rules = rules();
        return Math.min(rules.specialBoostMax(), 1 + rules.specialBoostPerLevel() * (level() - START_LEVEL));
    }

    public void setLevel(double value) throws PersistenceException {
        WaveProgress next = WaveProgress.at(value);
        plugin.database().call(next::save);
        change(next);
    }

    /** Called inside the same transaction that ends all the old lives. */
    public static void resetSaved(java.sql.Connection connection) throws java.sql.SQLException {
        WaveProgress.START.save(connection);
    }

    public void resetAfterCommit() {
        change(WaveProgress.START);
        restartCycle();
    }

    private void change(WaveProgress next) {
        WaveProgress previous = progress;
        progress = next;
        if (previous.rank() != rank()) plugin.mobs().refreshThreat();
        if (previous.tier() != tier()) plugin.progress().refreshTier();
    }

    /** A gunshot or explosion during signs or pressure brings the peak forward. */
    public void loudNoise() {
        if (phase != Phase.SIGNS && phase != Phase.PRESSURE) return;
        long now = plugin.clock().now();
        long soon = now + NOISE_PEAK_DELAY_MS;
        if (phase == Phase.SIGNS) {
            phase = Phase.PRESSURE;
            phaseEnds = soon;
        } else {
            phaseEnds = Math.min(phaseEnds, soon);
        }
    }

    /** Every second. */
    public void tick() {
        World world = plugin.scenario().world();
        long now = plugin.clock().now();
        long delta = Math.max(0, Math.min(5_000, now - lastTick));
        lastTick = now;
        if (!plugin.scenario().isEnabled() || world == null || !plugin.clock().running()) {
            endExtraction();
            if (busy()) clear();
            return;
        }
        List<Player> active = active(world);
        updateEvent(world, active, now);
        if (active.isEmpty()) {
            phaseEnds += delta;
            return;
        }
        progress = progress.pressure(rules().perHour() * delta / 3_600_000.0);
        boolean peak = now >= phaseEnds && phase.next() == Phase.PEAK;
        if (now >= phaseEnds) enter(phase.next(), active, now);
        boolean night = !world.isDayTime();
        if (night && !wasNight) nightfall(active, peak);
        wasNight = night;
        if (phase == Phase.SIGNS && random.nextInt(25) == 0) sign(active.get(random.nextInt(active.size())));
        if (now - lastPersist >= PERSIST_MS) {
            lastPersist = now;
            plugin.database().submit(progress::save);
        }
    }

    public void persist() throws PersistenceException {
        plugin.database().call(progress::save);
    }

    private void enter(Phase next, List<Player> active, long now) {
        phase = next;
        phaseEnds = now + seconds(next);
        switch (next) {
            case SIGNS -> {
                if (rules().atmosphericEvents() && !busy() && !plugin.cold().busy()) {
                    World world = active.getFirst().getWorld();
                    announce(sky.draw(random, !world.isDayTime(), world.hasStorm(), canMarch()), now);
                }
                for (Player player : active) sign(player);
            }
            case PEAK -> {
                wave(active);
            }
            case RELIEF -> {
                if (migrating() || extraction != null) break;
                for (Player player : active)
                    player.sendActionBar(Component.text("Le calme revient, pour l'instant.", NamedTextColor.GRAY));
            }
            default -> {
            }
        }
    }

    private void nightfall(List<Player> active, boolean peak) {
        for (Player player : active) {
            player.showTitle(Title.title(Component.empty(), Component.text("La nuit tombe. Ils sont plus nombreux.", NamedTextColor.DARK_RED),
                    Title.Times.times(java.time.Duration.ofMillis(500), java.time.Duration.ofSeconds(3), java.time.Duration.ofSeconds(1))));
            player.playSound(player.getLocation(), Sound.AMBIENT_CAVE, SoundCategory.AMBIENT, 1f, 0.6f);
        }
        if (!peak && rules().nightHorde()) wave(active);
    }

    private void wave(List<Player> active) {
        if (active.isEmpty() || migrating() || extraction != null || !plugin.settings().spawning().enabled()
                || plugin.director().availableSlots() == 0) return;
        // Reserve the boss before group requests. A rejected wave must not advance difficulty or its cadence.
        boolean accepted = plugin.nemesis().wave(active);
        for (Player player : active) accepted |= horde(player);
        if (!accepted) return;
        boolean overtime = wave() == MAX_LEVEL;
        change(progress.next());
        hordes++;
        plugin.database().submit(progress::save);
        lastPersist = plugin.clock().now();
        String label = overtime ? "Renforts · menace maximale" : waveSummary();
        plugin.events().add("horde", label);
        for (Player player : active) {
            player.sendActionBar(Component.text(label, NamedTextColor.RED));
            if (!overtime && wave() % 50 == 0) {
                Text.good(player, "Bottes de rapidité " + org.duckcatmine.apocalypse.items.SpeedBoots.forRank(rank()).name()
                        + " disponibles · Fouille un commissariat ou traque un Sprinteur.");
            }
            if (!overtime && wave() % 20 == 0) {
                Text.good(player, "Vague " + wave() + " · +2 PV max et +10 % de dégâts contre les infectés pour tous les survivants.");
            }
        }
    }

    /** Distant groans from the direction the next wave will come from. */
    private void sign(Player player) {
        Location at = player.getLocation();
        double angle = random.nextDouble() * Math.PI * 2;
        Location far = at.clone().add(Math.cos(angle) * 14, 0, Math.sin(angle) * 14);
        player.playSound(far, random.nextBoolean() ? Sound.ENTITY_ZOMBIE_AMBIENT : Sound.ENTITY_ZOMBIE_VILLAGER_AMBIENT,
                SoundCategory.HOSTILE, 0.6f, 0.6f + random.nextFloat() * 0.2f);
    }

    /** A group spawned out of sight that walks to where the survivor is now, never homing in on them afterwards. */
    private boolean horde(Player player) {
        ApocalypseConfig.Threat rules = rules();
        int size = rules.hordeMin() + random.nextInt(rules.hordeMax() - rules.hordeMin() + 1);
        size = (int) Math.round(size * Math.min(2.0, 1 + (level() - START_LEVEL) * 0.05)
                * Math.max(0.5, plugin.settings().spawning().density() / 1.5));
        int spawned = plugin.director().horde(player, size);
        if (spawned > 0) plugin.events().add("horde", "Horde en préparation : jusqu’à " + spawned + " infectés vers " + player.getName());
        if (spawned > 0) player.playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_AMBIENT, SoundCategory.HOSTILE, 1f, 0.5f);
        return spawned > 0;
    }

    private List<Player> active(World world) {
        List<Player> result = new ArrayList<>();
        for (Player player : world.getPlayers()) {
            if (exposed(player)) result.add(player);
        }
        return result;
    }

    private long seconds(Phase value) {
        return (long) (rules().cycleSeconds().getOrDefault(value.key, 120.0) * 1000);
    }

    private ApocalypseConfig.Threat rules() {
        return plugin.settings().play().threat();
    }
}
