package org.duckcatmine.apocalypse;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.duckcatmine.apocalypse.commands.ApocalypseCommand;
import org.duckcatmine.apocalypse.scenario.city.MetroService;
import org.duckcatmine.apocalypse.scenario.city.StreetGuide;
import org.duckcatmine.apocalypse.combat.FirearmService;
import org.duckcatmine.apocalypse.combat.ThrowableService;
import org.duckcatmine.apocalypse.crafting.CraftingService;
import org.duckcatmine.apocalypse.crafting.BuildingTools;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.config.ConfigException;
import org.duckcatmine.apocalypse.config.SettingsService;
import org.duckcatmine.apocalypse.core.SystemClock;
import org.duckcatmine.apocalypse.death.BagService;
import org.duckcatmine.apocalypse.death.DeathService;
import org.duckcatmine.apocalypse.economy.ResaleService;
import org.duckcatmine.apocalypse.economy.ClothingService;
import org.duckcatmine.apocalypse.death.SafePositions;
import org.duckcatmine.apocalypse.fauna.FaunaService;
import org.duckcatmine.apocalypse.fauna.Saddlebags;
import org.duckcatmine.apocalypse.infection.InfectionService;
import org.duckcatmine.apocalypse.intro.IntroService;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.items.VanillaUseGuard;
import org.duckcatmine.apocalypse.loot.LootService;
import org.duckcatmine.apocalypse.loot.SearchService;
import org.duckcatmine.apocalypse.mobs.MobListener;
import org.duckcatmine.apocalypse.mobs.MobService;
import org.duckcatmine.apocalypse.mobs.SpawnDirector;
import org.duckcatmine.apocalypse.panel.EventLog;
import org.duckcatmine.apocalypse.panel.StatusWriter;
import org.duckcatmine.apocalypse.perception.NoiseService;
import org.duckcatmine.apocalypse.perception.CamouflageService;
import org.duckcatmine.apocalypse.persistence.BackupListener;
import org.duckcatmine.apocalypse.persistence.Database;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.progress.ProgressService;
import org.duckcatmine.apocalypse.survival.ColdService;
import org.duckcatmine.apocalypse.survival.RadioService;
import org.duckcatmine.apocalypse.scenario.ProtectionListener;
import org.duckcatmine.apocalypse.scenario.ProtectionService;
import org.duckcatmine.apocalypse.scenario.ScenarioService;
import org.duckcatmine.apocalypse.scenario.city.BuildingGenerators;
import org.duckcatmine.apocalypse.scenario.city.GeneratorVault;
import org.duckcatmine.apocalypse.session.BoundaryListener;
import org.duckcatmine.apocalypse.session.SessionService;
import org.duckcatmine.apocalypse.siege.SiegeManager;
import org.duckcatmine.apocalypse.spawn.DropService;
import org.duckcatmine.apocalypse.spawn.DepartureService;
import org.duckcatmine.apocalypse.spawn.ExtractionService;
import org.duckcatmine.apocalypse.teams.TeamService;
import org.duckcatmine.apocalypse.threat.ThreatDirector;
import org.duckcatmine.apocalypse.vehicles.VehicleService;

public final class DuckCatApocalypse extends JavaPlugin {
    private static final long TICK_PERIOD = 5L;
    private static final long TICKS_PER_SECOND = 20L / TICK_PERIOD;

    private volatile ApocalypseConfig settings;
    private Keys keys;
    private Database database;
    private BuildingGenerators generators;
    private SystemClock clock;
    private ItemRegistry items;
    private ScenarioService scenario;
    private SessionService sessions;
    private InfectionService infections;
    private DeathService deaths;
    private BagService bags;
    private MobService mobs;
    private org.duckcatmine.apocalypse.mobs.HorrorService horror;
    private org.duckcatmine.apocalypse.mobs.HorrorModels horrorModels;
    private LootService loot;
    private SearchService search;
    private NoiseService noise;
    private CamouflageService camouflage;
    private PlacedBlocks placed;
    private CraftingService crafting;
    private FirearmService firearms;
    private org.duckcatmine.apocalypse.combat.RocketService rockets;
    private org.duckcatmine.apocalypse.combat.TurretService turrets;
    private org.duckcatmine.apocalypse.radar.RadarService radar;
    private ThrowableService throwables;
    private VehicleService vehicles;
    private org.duckcatmine.apocalypse.scenario.city.CityRenovator renovator;
    private DropService drops;
    private org.duckcatmine.apocalypse.spawn.MapTeleportService mapTeleports;
    private DepartureService departures;
    private ExtractionService extraction;
    private final MetroService metro = new MetroService(this);
    private final StreetGuide streetGuide = new StreetGuide(this);
    private SiegeManager siege;
    private ThreatDirector threat;
    private FaunaService fauna;
    private Saddlebags saddlebags;
    private TeamService teams;
    private ProgressService progress;
    private RadioService radio;
    private ColdService cold;
    private IntroService intro;
    private StatusWriter status;
    private final org.duckcatmine.apocalypse.scenario.MapRenderer renderer = new org.duckcatmine.apocalypse.scenario.MapRenderer(this);
    public org.duckcatmine.apocalypse.scenario.MapRenderer renderer() { return renderer; }
    private org.duckcatmine.apocalypse.survival.ThirstService thirst;
    private org.duckcatmine.apocalypse.survival.BedSpawns beds;
    private org.duckcatmine.apocalypse.combat.AlarmService alarms;
    private org.duckcatmine.apocalypse.fauna.HorseService horses;
    private org.duckcatmine.apocalypse.mobs.NemesisService nemesis;
    private org.duckcatmine.apocalypse.mobs.ResonantService resonant;
    private org.duckcatmine.apocalypse.survival.SupplyDropService supplyDrops;
    private org.duckcatmine.apocalypse.survivors.SurvivorService survivors;
    private org.duckcatmine.apocalypse.items.Expedition expedition;
    private org.duckcatmine.apocalypse.items.ParachuteService parachutes;
    private org.duckcatmine.apocalypse.scenario.city.Express express;
    public org.duckcatmine.apocalypse.scenario.city.Express express() { return express; }
    private org.duckcatmine.apocalypse.survival.TreasureService treasures;
    private org.duckcatmine.apocalypse.scenario.city.SiteService sites;
    private org.duckcatmine.apocalypse.radar.HudRadarService hudRadar;
    private org.duckcatmine.apocalypse.radar.Sightings sightings;
    private org.duckcatmine.apocalypse.survival.HandLight handLight;
    private org.duckcatmine.apocalypse.survival.SewerAmbience sewerAmbience;
    private org.duckcatmine.apocalypse.scenario.city.SewerCaches sewerCaches;
    private org.duckcatmine.apocalypse.survival.JetpackService jetpacks;
    private org.duckcatmine.apocalypse.fauna.DogService dogs;
    private org.duckcatmine.apocalypse.economy.FixtureService fixtures;
    private ResaleService resale;
    private ClothingService clothing;
    private org.duckcatmine.apocalypse.survival.AmbienceService ambience;
    private final EventLog events = new EventLog();
    private SettingsService tuning;
    private ProtectionService protection;
    private SafePositions safePositions;
    private SpawnDirector director;
    private BukkitTask ticker;
    private long ticks;
    private String configProblem;

    @Override
    public void onEnable() {
        migrateConfig();
        saveDefaultConfig();
        migrateSurvivalContent();
        reloadConfig();
        keys = new Keys(this);
        try {
            settings = ApocalypseConfig.parse(getConfig());
        } catch (ConfigException e) {
            e.errors().forEach(error -> getLogger().severe("Configuration invalide : " + error));
            try {
                settings = ApocalypseConfig.parse(getConfig().getDefaults());
                configProblem = "config.yml invalide : règles de référence appliquées (voir les erreurs au démarrage).";
                getLogger().severe(configProblem);
            } catch (ConfigException | RuntimeException fatal) {
                enterSafeMode("configuration illisible");
                return;
            }
        }
        items = new ItemRegistry(keys, settings);
        List<String> itemErrors = items.validate(settings);
        if (!itemErrors.isEmpty()) {
            itemErrors.forEach(error -> getLogger().severe("Configuration invalide : " + error));
            enterSafeMode("objets de butin inconnus");
            return;
        }
        try {
            database = Database.open(getDataFolder().toPath().resolve("apocalypse.db"), getLogger());
            clock = new SystemClock(System::nanoTime);
            String stored = database.call(c -> Store.meta(c, "clock_ms"));
            clock.start(stored == null ? 0L : Long.parseLong(stored));
            clock.pause();
            protection = new ProtectionService(this);
            safePositions = new SafePositions(this);
            org.duckcatmine.apocalypse.scenario.city.StructureLibrary.load(this);
            scenario = new ScenarioService(this);
            sessions = new SessionService(this);
            mobs = new MobService(this);
            loot = new LootService(this);
            infections = new InfectionService(this);
            bags = new BagService(this);
            deaths = new DeathService(this);
            director = new SpawnDirector(this);
            noise = new NoiseService(this);
            camouflage = new CamouflageService(this);
            placed = new PlacedBlocks(this);
            generators = new BuildingGenerators(this);
            crafting = new CraftingService(this);
            firearms = new FirearmService(this);
            rockets=new org.duckcatmine.apocalypse.combat.RocketService(this);
            turrets = new org.duckcatmine.apocalypse.combat.TurretService(this);
            throwables = new ThrowableService(this);
            vehicles = new VehicleService(this);
            drops = new DropService(this);
            renovator = new org.duckcatmine.apocalypse.scenario.city.CityRenovator(this);
            mapTeleports = new org.duckcatmine.apocalypse.spawn.MapTeleportService(this);
            radar = new org.duckcatmine.apocalypse.radar.RadarService(this);
            horror=new org.duckcatmine.apocalypse.mobs.HorrorService(this);
            horrorModels=new org.duckcatmine.apocalypse.mobs.HorrorModels(this);
            items.radarConfigurer(radar::configure);
            departures = new DepartureService(this);
            extraction = new ExtractionService(this);
            siege = new SiegeManager(this);
            threat = new ThreatDirector(this);
            fauna = new FaunaService(this);
            teams = new TeamService(this);
            progress = new ProgressService(this);
            radio = new RadioService(this);
            cold = new ColdService(this);
            intro = new IntroService(this);
            status = new StatusWriter(this);
            tuning = new SettingsService(this);
            thirst = new org.duckcatmine.apocalypse.survival.ThirstService(this);
            beds = new org.duckcatmine.apocalypse.survival.BedSpawns(this);
            alarms = new org.duckcatmine.apocalypse.combat.AlarmService(this);
            horses = new org.duckcatmine.apocalypse.fauna.HorseService(this);
            nemesis = new org.duckcatmine.apocalypse.mobs.NemesisService(this);
            resonant = new org.duckcatmine.apocalypse.mobs.ResonantService(this);
            supplyDrops = new org.duckcatmine.apocalypse.survival.SupplyDropService(this);
            survivors = new org.duckcatmine.apocalypse.survivors.SurvivorService(this);
            expedition = new org.duckcatmine.apocalypse.items.Expedition(this);
            treasures = new org.duckcatmine.apocalypse.survival.TreasureService(this);
            sites = new org.duckcatmine.apocalypse.scenario.city.SiteService(this);
            sightings = new org.duckcatmine.apocalypse.radar.Sightings(this);
            hudRadar = new org.duckcatmine.apocalypse.radar.HudRadarService(this);
            handLight = new org.duckcatmine.apocalypse.survival.HandLight(this);
            sewerAmbience = new org.duckcatmine.apocalypse.survival.SewerAmbience(this);
            sewerCaches = new org.duckcatmine.apocalypse.scenario.city.SewerCaches(this);
            dogs = new org.duckcatmine.apocalypse.fauna.DogService(this);
            saddlebags = new Saddlebags(this);
            fixtures = new org.duckcatmine.apocalypse.economy.FixtureService(this);
            resale = new ResaleService(this);
            clothing = new ClothingService(this);
            ambience = new org.duckcatmine.apocalypse.survival.AmbienceService(this);
            jetpacks = new org.duckcatmine.apocalypse.survival.JetpackService(this);
            getServer().getScheduler().runTaskTimer(this, jetpacks::tick, 1L, 1L);
            parachutes = new org.duckcatmine.apocalypse.items.ParachuteService(this);
            getServer().getScheduler().runTaskTimer(this, parachutes::tick, 1L, 1L);
            getServer().getScheduler().runTaskTimer(this, expedition::followPacks, 1L, 1L);
            getServer().getScheduler().runTaskTimer(this, metro::tick, 1L, 1L);
            getServer().getScheduler().runTaskTimer(this, resonant::motion, 1L, 1L);
            scenario.load();
            resonant.load();
            generators.bind(scenario.world());
            director.restore();
            if (scenario.isEnabled()) clock.resume();
            infections.load();
            bags.load();
            siege.load();
            threat.load();
            survivors.load();
            sites.load();
            teams.load();
        } catch (PersistenceException e) {
            getLogger().log(Level.SEVERE, "Base du scénario inaccessible", e);
            if (database != null) database.close();
            database = null;
            enterSafeMode("base de données inaccessible");
            return;
        }
        PluginManager events = getServer().getPluginManager();
        Path databaseFile = getDataFolder().toPath().resolve("apocalypse.db");
        events.registerEvents(new BackupListener(database, Database.snapshotPath(databaseFile), getLogger()), this);
        events.registerEvents(new BoundaryListener(this), this);
        events.registerEvents(new ProtectionListener(this), this);
        events.registerEvents(new MobListener(this), this);
        events.registerEvents(horror,this);
        events.registerEvents(horrorModels,this);
        events.registerEvents(new VanillaUseGuard(items), this);
        events.registerEvents(infections, this);
        events.registerEvents(bags, this);
        events.registerEvents(deaths, this);
        events.registerEvents(loot, this);
        search = new SearchService(this);
        events.registerEvents(search, this);
        events.registerEvents(resale, this);
        events.registerEvents(clothing, this);
        events.registerEvents(new org.duckcatmine.apocalypse.loot.MetroDispenser(this), this);
        events.registerEvents(noise, this);
        events.registerEvents(camouflage, this);
        events.registerEvents(placed, this);
        events.registerEvents(generators, this);
        events.registerEvents(new GeneratorVault(generators), this);
        events.registerEvents(crafting, this);
        events.registerEvents(new BuildingTools(this), this);
        events.registerEvents(firearms, this);
        events.registerEvents(turrets, this);
        placed.resumeLoaded();
        events.registerEvents(radar, this);
        events.registerEvents(sightings, this);
        radar.restore();
        events.registerEvents(throwables, this);
        events.registerEvents(vehicles, this);
        events.registerEvents(metro.listener(), this);
        events.registerEvents(streetGuide, this);
        events.registerEvents(metro.seatListener(), this);
        events.registerEvents(siege, this);
        events.registerEvents(fauna, this);
        events.registerEvents(teams, this);
        events.registerEvents(progress, this);
        events.registerEvents(radio, this);
        events.registerEvents(cold, this);
        events.registerEvents(intro, this);
        events.registerEvents(departures, this);
        events.registerEvents(extraction, this);
        events.registerEvents(thirst, this);
        events.registerEvents(new org.duckcatmine.apocalypse.survival.Intoxication(this), this);
        events.registerEvents(handLight, this);
        events.registerEvents(jetpacks, this);
        events.registerEvents(parachutes, this);
        events.registerEvents(dogs, this);
        events.registerEvents(saddlebags, this);
        events.registerEvents(fixtures, this);
        events.registerEvents(beds, this);
        events.registerEvents(alarms, this);
        events.registerEvents(horses, this);
        events.registerEvents(nemesis, this);
        events.registerEvents(nemesis.adaptation(), this);
        events.registerEvents(supplyDrops, this);
        events.registerEvents(survivors, this);
        events.registerEvents(expedition, this);
        express = new org.duckcatmine.apocalypse.scenario.city.Express(this);
        events.registerEvents(express,this);
        events.registerEvents(treasures, this);
        events.registerEvents(sites, this);
        fauna.resumeLoaded();
        throwables.start();
        vehicles.start();
        fixtures.start();
        ApocalypseCommand command = new ApocalypseCommand(this);
        PluginCommand registered = getCommand("apocalypse");
        if (registered != null) {
            registered.setExecutor(command);
            registered.setTabCompleter(command);
        }
        for (Player player : getServer().getOnlinePlayers()) {sessions.reconcile(player);horrorModels.offer(player);}
        ticker = getServer().getScheduler().runTaskTimer(this, this::tick, TICK_PERIOD, TICK_PERIOD);
        getLogger().info("Ground Zero " + (scenario.isEnabled() ? "ouvert" : "fermé")
                + (scenario.problem() == null ? "" : " — " + scenario.problem()));
    }

    /**
     * Without its database the scenario cannot swap profiles. Survivors are kept out rather than let
     * them carry Ground Zero items into the classic world; everyone else plays normally.
     */
    private void enterSafeMode(String reason) {
        getLogger().severe("Mode sûr (" + reason + ") : les joueurs porteurs d'un profil Ground Zero ne peuvent pas se connecter.");
        Component message = Component.text("Ground Zero est en maintenance : ta survie est conservée. Reviens plus tard.");
        Listener guard = new Listener() {
            @EventHandler(priority = EventPriority.LOWEST)
            public void onJoin(PlayerJoinEvent event) {
                Player player = event.getPlayer();
                if ("APOCALYPSE".equals(player.getPersistentDataContainer().get(keys.profile, PersistentDataType.STRING)))
                    player.kick(message);
            }
        };
        getServer().getPluginManager().registerEvents(guard, this);
        for (Player player : getServer().getOnlinePlayers()) {
            if ("APOCALYPSE".equals(player.getPersistentDataContainer().get(keys.profile, PersistentDataType.STRING))) player.kick(message);
        }
    }

    /** A config.yml of an older version is set aside (never deleted) so the new defaults are written. */
    private void migrateConfig() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) return;
        int version = YamlConfiguration.loadConfiguration(file).getInt("config-version", 1);
        if (version >= ApocalypseConfig.VERSION) return;
        File aside = new File(getDataFolder(), "config.v" + version + ".yml");
        for (int n = 2; aside.exists(); n++) aside = new File(getDataFolder(), "config.v" + version + "-" + n + ".yml");
        if (file.renameTo(aside)) getLogger().warning("config.yml version " + version + " mise de côté (" + aside.getName()
                + ") : nouvelle configuration version " + ApocalypseConfig.VERSION + " écrite. Reporte tes réglages à la main si besoin.");
        else getLogger().severe("Impossible de mettre de côté l'ancienne config.yml : règles de référence appliquées.");
    }

    private void migrateSurvivalContent() {
        File file = new File(getDataFolder(), "config.yml");
        var raw = YamlConfiguration.loadConfiguration(file);
        try (var stream = getResource("config.yml")) {
            if (stream == null) return;
            var defaults = YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            if (!org.duckcatmine.apocalypse.config.SurvivalUpgrade.migrate(raw, defaults)) return;
            ApocalypseConfig.parse(raw);
            var aside = getDataFolder().toPath().resolve("config.before-content-" + System.currentTimeMillis() + ".yml");
            java.nio.file.Files.copy(file.toPath(), aside);
            raw.save(file);
            getLogger().info("Contenu de survie mis à jour. Copie de la configuration précédente dans " + aside.getFileName());
        } catch (Exception e) { getLogger().warning("Migration du contenu différée, config actuelle conservée : " + e.getMessage()); }
    }

    public String configProblem() {
        return configProblem;
    }

    private void tick() {
        ticks++;
        try {
            progress.tick();
            infections.tick();
            camouflage.tick();
            mobs.tick();
            nemesis.tick();
            resonant.tick();
            horror.tick();
            horrorModels.tick();
            firearms.tick();
            turrets.tick();
            alarms.tick();
            extraction.tick();
            handLight.tick();
            sightings.tick();
            radar.tick();
            sewerAmbience.tick();
            bags.animate();
            dogs.guideTick();
            horses.tickFright();
            saddlebags.tick();
            radio.tick();
            fixtures.tick();
            sessions.tickLeaves();
            if (ticks % TICKS_PER_SECOND == 0) {
                resale.tick();
                clothing.tick();
                streetGuide.tick();
                sewerCaches.tick();
                search.refreshOpen();
                cold.tick();
                noise.tick();
                generators.tick();
                director.approachTick();
                if(scenario.world()!=null)director.indoor().observe(scenario.world());
                siege.tick();
                threat.tick();
                thirst.tick();
                horses.tick();
                nemesis.smilers();
                supplyDrops.tick();
                survivors.tick();
                expedition.tick();
                treasures.tick();
                sites.tick();
                fauna.tick();
                dogs.tick();
                ambience.tick();
                bags.tick();
                protection.tick();
                safePositions.sampleAll();
                mobs.sweep();
            }
            hudRadar.tick(); // Include this tick’s footsteps and the searches they started.
            survivors.walkTick();
            if (ticks % (TICKS_PER_SECOND * settings.spawning().intervalSeconds()) == 0) director.tick();
            if (ticks % TICKS_PER_SECOND == 0) status.tick(ticks % (TICKS_PER_SECOND * 5) == 0);
            if (ticks % (TICKS_PER_SECOND * settings.checkpointMs() / 1000) == 0 && clock.running()) persistClock();
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Erreur dans la boucle du scénario", e);
        }
    }

    private void persistClock() {
        long now = clock.now();
        int epoch = scenario.epoch();
        var living = resonant.snapshots();
        database.submit(c -> {
            Store.putMeta(c, "clock_ms", Long.toString(now));
            for (var row : living) Store.saveResonant(c, epoch, row);
            return null;
        });
    }

    /** Keeps the last valid configuration when the new one is invalid. */
    public List<String> reloadSettings() {
        YamlConfiguration candidate = YamlConfiguration.loadConfiguration(getDataFolder().toPath().resolve("config.yml").toFile());
        candidate.setDefaults(getConfig().getDefaults() == null ? new YamlConfiguration() : getConfig().getDefaults());
        try {
            ApocalypseConfig parsed = ApocalypseConfig.parse(candidate);
            List<String> errors = new ArrayList<>(items.validate(parsed));
            if (!errors.isEmpty()) return errors;
            configProblem = null;
            var previous=settings;settings = parsed;
            if(mobs!=null)mobs.applySettings(previous);
            if (progress != null && !previous.play().progression().equals(parsed.play().progression())) progress.refreshTier();
            items.reload(parsed);
            if (fixtures != null && !previous.economy().equals(parsed.economy())) fixtures.refreshAll();
            reloadConfig();
            return List.of();
        } catch (ConfigException e) {
            return e.errors();
        }
    }

    @Override
    public void onDisable() {
        if (beds != null) beds.stop();
        if (saddlebags != null) saddlebags.closeAll();
        metro.stop();
        streetGuide.stop();
        if (dogs != null) dogs.stop();
        if (horses != null) horses.stop();
        if (extraction != null) extraction.stop();
        if (threat != null) threat.clear();
        if (cold != null) cold.clear();
        if (radio != null) radio.stop();
        if(resonant!=null)resonant.close();
        if(nemesis!=null)nemesis.close();
        if(director!=null)director.close();
        if (sites != null) sites.cleanHomes();
        if(horrorModels!=null)horrorModels.close();
        if(horror!=null)horror.close();
        if(rockets!=null)rockets.close();
        if(alarms!=null)alarms.stop();
        if(supplyDrops!=null)supplyDrops.stop();
        if(survivors!=null)survivors.stop();
        if(expedition!=null) expedition.stop();
        if (camouflage != null) camouflage.clear();
        if(hudRadar!=null)hudRadar.stop();
        if (sightings != null) sightings.clear();
        if(handLight!=null)handLight.stop();
        if (jetpacks != null) jetpacks.stop();
        if (parachutes != null) parachutes.stop();
        if (renovator != null) renovator.close();
        if (turrets != null) turrets.close();
        if (ticker != null) ticker.cancel();
        if (database == null) return;
        if (sessions != null && safePositions != null) {
            for (Player player : getServer().getOnlinePlayers()) {
                try {
                    sessions.persistPresence(player, true);
                } catch (PersistenceException e) {
                    getLogger().warning("Position sûre de " + player.getName() + " non enregistrée.");
                }
            }
        }
        if (bags != null) bags.hideAll();
        if (generators != null) generators.pause();
        if (throwables != null) throwables.stop();
        if (departures != null) departures.stop();
        if (vehicles != null) vehicles.stop();
        if (fixtures != null) fixtures.stop();
        if (resale != null) resale.stop();
        if (clothing != null) clothing.stop();
        if (status != null) status.writeStopped();
        if (siege != null) siege.clear();
        if (mobs != null) mobs.removeAll();
        if (threat != null) {
            try {
                threat.persist();
            } catch (PersistenceException e) {
                getLogger().warning("Niveau de menace non enregistré (tolérance : 30 s de jeu).");
            }
        }
        if (infections != null) infections.hideAll();
        if (clock != null) {
            long now = clock.pause();
            try {
                database.call(c -> {
                    Store.putMeta(c, "clock_ms", Long.toString(now));
                    return null;
                });
            } catch (PersistenceException e) {
                getLogger().log(Level.SEVERE, "Horloge du scénario non enregistrée (tolérance : un intervalle de sauvegarde)", e);
            }
        }
        database.close();
    }

    public ApocalypseConfig settings() {
        return settings;
    }

    public Keys keys() {
        return keys;
    }

    public Database database() {
        return database;
    }

    public SystemClock clock() {
        return clock;
    }

    public ItemRegistry items() {
        return items;
    }

    public ScenarioService scenario() {
        return scenario;
    }

    public SessionService sessions() {
        return sessions;
    }

    public InfectionService infections() {
        return infections;
    }

    public DeathService deaths() {
        return deaths;
    }

    public BagService bags() {
        return bags;
    }

    public MobService mobs() {
        return mobs;
    }
    public org.duckcatmine.apocalypse.mobs.HorrorService horror(){return horror;}
    public org.duckcatmine.apocalypse.survival.ThirstService thirst(){return thirst;}
    public org.duckcatmine.apocalypse.survival.HandLight handLight(){return handLight;}
    public org.duckcatmine.apocalypse.survival.BedSpawns beds(){return beds;}
    public org.duckcatmine.apocalypse.combat.AlarmService alarms(){return alarms;}
    public org.duckcatmine.apocalypse.fauna.HorseService horses(){return horses;}

    public Saddlebags saddlebags() { return saddlebags; }

    public org.duckcatmine.apocalypse.survival.TreasureService treasures() { return treasures; }
    public org.duckcatmine.apocalypse.mobs.ResonantService resonant(){return resonant;}
    public org.duckcatmine.apocalypse.mobs.NemesisService nemesis(){return nemesis;}
    public org.duckcatmine.apocalypse.survival.SupplyDropService supplyDrops(){return supplyDrops;}
    public org.duckcatmine.apocalypse.survivors.SurvivorService survivors(){return survivors;}
    public org.duckcatmine.apocalypse.scenario.city.SiteService sites(){return sites;}
    public org.duckcatmine.apocalypse.mobs.HorrorModels horrorModels(){return horrorModels;}

    public org.duckcatmine.apocalypse.scenario.city.SewerCaches sewerCaches() { return sewerCaches; }

    public SpawnDirector director() {
        return director;
    }

    public LootService loot() {
        return loot;
    }

    public SearchService search() {
        return search;
    }

    public CamouflageService camouflage() { return camouflage; }

    public org.duckcatmine.apocalypse.radar.Sightings sightings() { return sightings; }
    public org.duckcatmine.apocalypse.radar.HudRadarService hudRadar() { return hudRadar; }

    public NoiseService noise() {
        return noise;
    }

    public PlacedBlocks placed() {
        return placed;
    }

    public BuildingGenerators generators() { return generators; }

    public CraftingService crafting() {
        return crafting;
    }

    public org.duckcatmine.apocalypse.scenario.city.CityRenovator renovator() { return renovator; }

    public org.duckcatmine.apocalypse.spawn.MapTeleportService mapTeleports() { return mapTeleports; }

    public org.duckcatmine.apocalypse.radar.RadarService radar() { return radar; }

    public org.duckcatmine.apocalypse.combat.TurretService turrets() { return turrets; }

    public FirearmService firearms() {
        return firearms;
    }
    public org.duckcatmine.apocalypse.combat.RocketService rockets(){return rockets;}

    public ThrowableService throwables() {
        return throwables;
    }

    public VehicleService vehicles() {
        return vehicles;
    }

    public org.duckcatmine.apocalypse.economy.FixtureService fixtures() {
        return fixtures;
    }

    public ResaleService resale() { return resale; }
    public ClothingService clothing() { return clothing; }

    public org.duckcatmine.apocalypse.fauna.DogService dogs() {
        return dogs;
    }

    public MetroService metro() { return metro; }
    public StreetGuide streetGuide() { return streetGuide; }
    public ExtractionService extraction() { return extraction; }
    public DepartureService departures() { return departures; }
    public StatusWriter status() { return status; }

    public DropService drops() {
        return drops;
    }

    public SiegeManager siege() {
        return siege;
    }

    public ThreatDirector threat() {
        return threat;
    }

    public FaunaService fauna() {
        return fauna;
    }

    public TeamService teams() {
        return teams;
    }

    public ColdService cold() { return cold; }
    public RadioService radio() { return radio; }

    public ProgressService progress() {
        return progress;
    }

    public IntroService intro() {
        return intro;
    }

    public ProtectionService protection() {
        return protection;
    }

    public EventLog events() {
        return events;
    }

    public SettingsService tuning() {
        return tuning;
    }

    public SafePositions safePositions() {
        return safePositions;
    }
}
