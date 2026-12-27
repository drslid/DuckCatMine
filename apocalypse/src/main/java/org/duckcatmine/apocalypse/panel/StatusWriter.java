package org.duckcatmine.apocalypse.panel;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.infection.InfectionRules;
import org.duckcatmine.apocalypse.mobs.NemesisAdaptation;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.economy.FixtureService;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.config.SettingsService;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.BlueMapHook;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.Sector;
import org.duckcatmine.apocalypse.session.ProfileCodec;
import org.duckcatmine.apocalypse.survival.JetpackService;

/**
 * Writes {@code status.json} in the plugin folder every few seconds for the DuckCatMine web panel, which only reads it
 * (read-only mount): state, threat, rules, infected, survivors and teams. Gathered on the main thread, written off it,
 * atomically (temporary file then rename).
 */
public final class StatusWriter {
    public static final int VERSION = 3;
    private static final long PROFILES_EVERY_MS = 60_000;

    private final DuckCatApocalypse plugin;
    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final AtomicBoolean writing = new AtomicBoolean();
    private final AtomicBoolean publishingMap = new AtomicBoolean();
    private boolean stopped;
    private int classicProfiles = -1;
    private long profilesCountedAt;
    private JsonArray leaderboard = new JsonArray();
    private long leaderboardAt;
    private com.google.gson.JsonElement mapJson;
    private long mapModified;

    public StatusWriter(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public Path file() {
        return plugin.getDataFolder().toPath().resolve("status.json");
    }

    public void tick() {
        tick(true);
    }

    /** The map is sampled every second. SQLite, catalogues and profiles keep their five-second cadence. */
    public void tick(boolean full) {
        try {
            JsonObject live = mapSnapshot();
            publish(file().resolveSibling("live-map.json"), live, publishingMap);
            if (full) publish(file(), snapshot(live), writing);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "État pour le panneau non calculé", e);
        }
    }

    /** No Bukkit objects or mutable collections cross the thread boundary. Drop a frame on a slow disk. */
    private void publish(Path path, JsonObject snapshot, AtomicBoolean pending) {
        if (!pending.compareAndSet(false, true)) return;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                String text = gson.toJson(snapshot);
                synchronized (this) {
                    if (!stopped) write(path, text);
                }
            } catch (IOException e) {
                plugin.getLogger().warning(path.getFileName() + " non écrit : " + e.getMessage());
            } finally {
                pending.set(false);
            }
        });
    }

    /** An in-flight async write must never replace a final "stopped" snapshot. */
    public synchronized void writeStopped() {
        stopped = true;
        try {
            JsonObject live = mapSnapshot();
            live.addProperty("running", false);
            for (String layer : LAYERS) live.add(layer, new JsonArray());
            live.add("survivorPositions", new JsonArray());
            write(file().resolveSibling("live-map.json"), gson.toJson(live));
            JsonObject status = snapshot(live);
            status.addProperty("running", false);
            status.add("survivors", new JsonArray());
            write(file(), gson.toJson(status));
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("État final non écrit : " + e.getMessage());
        }
    }

    private static void write(Path target, String text) throws IOException {
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.createDirectories(target.getParent());
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static final List<String> LAYERS = List.of(
            "infectedPositions", "noiseZones", "activeSieges", "vehiclePositions", "supplyDrops", "extractions");

    private JsonObject mapSnapshot() {
        var scenario = plugin.scenario();
        World world = scenario.world();
        JsonObject live = new JsonObject();
        live.addProperty("generatedAt", System.currentTimeMillis());
        live.addProperty("running", true);
        live.addProperty("enabled", scenario.isEnabled());
        live.addProperty("world", world == null ? null : world.getName());
        live.addProperty("epoch", scenario.epoch());
        JsonArray players = new JsonArray();
        live.add("survivorPositions", players);
        if (!scenario.isEnabled() || world == null) {
            for (String layer : LAYERS) live.add(layer, new JsonArray());
            return live;
        }
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().isSurvivor(player)) continue;
            Location at = player.getLocation();
            JsonObject point = gson.toJsonTree(Map.of("name", player.getName(), "x", at.getBlockX(),
                    "y", at.getBlockY(), "z", at.getBlockZ(), "yaw", at.getYaw())).getAsJsonObject();
            vehicleInfo(point, player);
            players.add(point);
        }
        live.add("infectedPositions", gson.toJsonTree(plugin.mobs().mapPositions(world, org.duckcatmine.apocalypse.mobs.MobService.MAP_LIMIT)));
        live.add("noiseZones", gson.toJsonTree(plugin.noise().zones(world)));
        live.add("activeSieges", gson.toJsonTree(plugin.siege().positions(world)));
        live.add("vehiclePositions", gson.toJsonTree(plugin.vehicles().positions(world)));
        live.add("supplyDrops", gson.toJsonTree(plugin.supplyDrops().snapshot()));
        live.add("extractions", gson.toJsonTree(plugin.extraction().snapshot()));
        return live;
    }

    private void vehicleInfo(JsonObject point, Player player) {
        var gauges = plugin.vehicles().gauges(player);
        point.addProperty("inVehicle", gauges != null);
        if (gauges != null) point.add("gauges", gson.toJsonTree(gauges));
    }

    /** Publish only the recognised catalogue entry or vanilla material. Never export player-written names or NBT. */
    private void heldItem(JsonObject survivor, String hand, ItemStack stack) {
        if (stack.isEmpty()) return;
        var items = plugin.items();
        String id = items.idOf(stack);
        boolean known = id != null && items.ids().contains(id);
        var material = stack.getType().getKey();
        survivor.add(hand, gson.toJsonTree(Map.of(
                "id", known ? id : material.toString(),
                "name", known ? items.label(id) : material.getKey().replace('_', ' '),
                "icon", known ? items.icon(id) : material.toString(),
                "amount", stack.getAmount())));
    }

    // Older panels read M1 at the top level and M2 from "loop". Extra loops need every bend.
    static Map<String, Object> metroPlan() { return metroPlan(false); }

    static Map<String, Object> metroPlan(boolean regional) {
        var loops = new java.util.ArrayList<Map<String,Object>>();
        loops.add(loop(MetroNetwork.M3, MetroNetwork.M3_CORNERS));
        loops.add(loop(MetroNetwork.M4, MetroNetwork.M4_CORNERS));
        loops.add(loop(MetroNetwork.M5, MetroNetwork.M5_CORNERS));
        if (regional) for (int i=0; i<MetroNetwork.OUTER.size(); i++)
            loops.add(loop(MetroNetwork.EXTENSIONS.get(i),MetroNetwork.OUTER.get(i)));
        return Map.of("line", "M1", "color", MetroNetwork.color("M1"), "y", Metro.FLOOR + 2,
                "stations", MetroNetwork.M1, "loop", loop(MetroNetwork.M2, MetroNetwork.M2_CORNERS),
                "loops", loops,
                "transfers", (regional ? MetroNetwork.ALL_TRANSFERS : MetroNetwork.TRANSFERS).stream().map(t -> Map.of(
                        "from", new MetroNetwork.Point(t.from().x(), t.from().z()),
                        "to", new MetroNetwork.Point(t.to().x(), t.to().z()))).toList());
    }

    private static Map<String, Object> loop(List<MetroNetwork.Stop> stops, List<MetroNetwork.Point> corners) {
        String line = stops.getFirst().line();
        return Map.of("line", line, "color", MetroNetwork.color(line), "stations", stops, "corners", corners);
    }

    private JsonObject snapshot(JsonObject live) {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        root.add("capabilities", gson.toJsonTree(List.of("departure", "teleport", "mouse-driving", "infected-map", "map-teleport", "survivor-gps", "visual-gps", "bed-spawns", "firearms-v2", "city-renovation", "auto-turrets", "stealth-search", "loot-storage", "renovation-v3", "radar-100", "distant-spawns", "horror-v1", "horror-v2", "client-facing-v3", "indoor-encounters", "infected-tuning", "weapon-recoil", "ammo-v1", "supply-drops", "nemesis", "thirst", "survivors", "power-grid", "cold-front", "atmosphere", "live-map", "extractions", "biometrics", "weapon-lab", "bestiary-spawn", "emergency-radio", "metro", "terrain-rebuild")));
        root.add("atmosphere", gson.toJsonTree(plugin.threat().forecast()));
        root.add("cold", gson.toJsonTree(plugin.cold().forecast()));
        root.addProperty("radarRange",org.duckcatmine.apocalypse.radar.RadarMath.RANGE);
        root.addProperty("weaponModels",true);
        root.addProperty("renovationBlocked",plugin.renovator().blockedByPlayers());
        root.add("renovation", gson.toJsonTree(plugin.renovator().snapshot()));
        root.add("renovationExclusions",gson.toJsonTree(plugin.renovator().exclusions()));
        root.add("teleports", gson.toJsonTree(plugin.mapTeleports().snapshot()));
        root.add("departure", gson.toJsonTree(plugin.departures().snapshot()));
        root.add("generatedAt", live.get("generatedAt"));
        root.addProperty("running", true);
        var scenario = plugin.scenario();
        World world = scenario.world();
        root.addProperty("enabled", scenario.isEnabled());
        root.addProperty("world", world == null ? null : world.getName());
        root.addProperty("epoch", scenario.epoch());
        root.addProperty("generatedCity", scenario.generatedCity());
        if (world!=null && scenario.generatedCity() && org.duckcatmine.apocalypse.scenario.city.CityLayout.of(world).estuary()) {
            var city=org.duckcatmine.apocalypse.scenario.city.CityLayout.of(world);
            root.addProperty("valley",city.valley());
            root.add("express",gson.toJsonTree(city.stations().stream()
                    .map(station->Map.of("name",station.name(),"x",station.x(),"z",station.z(),
                            "district",city.district(station.x(),station.z()))).toList()));
        }
        root.addProperty("mapRendering", plugin.renderer().running());
        if (scenario.generatedCity()) root.add("metro", gson.toJsonTree(metroPlan(world!=null && CityLayout.of(world).regionalMetro())));
        root.addProperty("problem", scenario.problem());
        root.addProperty("configProblem", plugin.configProblem());
        root.addProperty("database", plugin.database().healthy());
        root.addProperty("clockSeconds", plugin.clock().now() / 1000);
        if (world != null) {
            JsonObject time = new JsonObject();
            time.addProperty("ticks", world.getTime());
            time.addProperty("night", !world.isDayTime());
            time.addProperty("day", world.getFullTime() / 24000);
            root.add("time", time);
        }

        var threat = plugin.threat();
        JsonObject threatJson = new JsonObject();
        threatJson.addProperty("level", Math.floor(threat.level() * 100 + 1e-8) / 100.0);
        threatJson.addProperty("maxLevel", org.duckcatmine.apocalypse.threat.ThreatDirector.MAX_LEVEL);
        threatJson.addProperty("wave", threat.wave());
        threatJson.addProperty("healthMultiplier", threat.healthMultiplier());
        threatJson.addProperty("damageMultiplier", threat.damageMultiplier());
        threatJson.addProperty("rewardMultiplier", threat.rewardMultiplier());
        threatJson.addProperty("phase", threat.phase().name().toLowerCase(java.util.Locale.ROOT));
        threatJson.addProperty("phaseLabel", threat.phase().label());
        threatJson.addProperty("secondsLeft", threat.secondsLeft());
        threatJson.addProperty("hordes", threat.hordes());
        root.add("threat", threatJson);

        JsonObject rules = new JsonObject();
        rules.addProperty("pvp", scenario.pvp());
        rules.addProperty("destruction", plugin.siege().enabled());
        rules.addProperty("globalCap", plugin.settings().spawning().globalCap());
        root.add("rules", rules);

        JsonObject infected = new JsonObject();
        JsonObject labels = new JsonObject();
        int total = 0;
        for (Map.Entry<String, Integer> entry : plugin.mobs().countByArchetype().entrySet()) {
            infected.addProperty(entry.getKey(), entry.getValue());
            total += entry.getValue();
        }
        for (ApocalypseConfig.Archetype archetype : plugin.settings().archetypes().values()) labels.addProperty(archetype.id(), archetype.name());
        root.add("infected", infected);
        root.add("archetypeLabels", labels);
        root.addProperty("infectedTotal", total);
        root.addProperty("approachingInfected",plugin.director().approachingCount());
        root.addProperty("approachChunks",plugin.director().approachChunks());
        root.add("resourcePack",gson.toJsonTree(Map.of("available",plugin.horrorModels().available(),"readyPlayers",plugin.horrorModels().readyCount(),"activeModels",plugin.horrorModels().modelCount())));
        rules.addProperty("minSpawnDistance",plugin.settings().spawning().minDistance());
        rules.addProperty("maxSpawnDistance",plugin.settings().spawning().maxDistance());
        rules.addProperty("despawnDistance",200);
        root.add("archetypes", gson.toJsonTree(plugin.settings().archetypes().values().stream()
                .map(a -> Map.of("id", a.id(), "name", a.name(), "health", a.health(),
                        "damage", a.damage(), "speed", a.speed())).toList()));
        for (String layer : LAYERS) root.add(layer, live.get(layer));
        root.addProperty("incubatingAnimals", plugin.fauna().incubatingCount());
        var fixtures = plugin.fixtures();
        root.add("grid", gson.toJsonTree(Map.of(
                "vending", fixtures.loadedCount(FixtureService.Kind.VENDING),
                "pumps", fixtures.loadedCount(FixtureService.Kind.PUMP),
                "generators", fixtures.loadedCount(FixtureService.Kind.GENERATOR),
                "outages", fixtures.outages())));
        root.addProperty("nextSupplyDropSeconds", plugin.supplyDrops().secondsToNext());
        root.add("resonant", gson.toJsonTree(Map.of("alive", plugin.resonant().alive(),
                "count", plugin.resonant().count(), "active", plugin.resonant().active(),
                "cooldownSeconds", plugin.resonant().cooldownSeconds())));
        JsonObject nemesisJson = new JsonObject();
        nemesisJson.addProperty("waves", plugin.nemesis().waves());
        nemesisJson.addProperty("nextIn", plugin.nemesis().nextIn());
        var boss = plugin.nemesis().boss();
        nemesisJson.addProperty("alive", boss != null);
        nemesisJson.addProperty("incoming", boss == null && plugin.nemesis().presentOrIncoming());
        if (boss != null) {
            nemesisJson.addProperty("x", boss.getLocation().getBlockX());
            nemesisJson.addProperty("z", boss.getLocation().getBlockZ());
            nemesisJson.addProperty("health", boss.getHealth());
            nemesisJson.addProperty("resistance", plugin.nemesis().adaptation().label());
            var resistance = plugin.nemesis().adaptation().resistance();
            if (resistance != null) {
                nemesisJson.addProperty("resistanceType", resistance.name());
                nemesisJson.addProperty("damageMultiplier", NemesisAdaptation.DAMAGE_MULTIPLIER);
            }
        }
        root.add("nemesis", nemesisJson);
        root.add("survivorNpcs", gson.toJsonTree(plugin.survivors().snapshot()));
        if (world != null) root.add("sites", gson.toJsonTree(plugin.sites().visible(world)));
        root.addProperty("activeInfections", plugin.infections().count());
        root.addProperty("activeBags", plugin.bags().count());
        root.addProperty("activeTurrets", plugin.turrets().count());
        root.addProperty("damagedBlocks", plugin.siege().damagedBlocks());

        JsonArray survivors = new JsonArray();
        if (world != null) {
            for (Player player : world.getPlayers()) {
                if (!plugin.sessions().isSurvivor(player)) continue;
                JsonObject survivor = new JsonObject();
                Location at = player.getLocation();
                survivor.addProperty("name", player.getName());
                survivor.addProperty("uuid", player.getUniqueId().toString());
                survivor.addProperty("x", at.getBlockX());
                survivor.addProperty("y", at.getBlockY());
                survivor.addProperty("z", at.getBlockZ());
                survivor.addProperty("yaw", at.getYaw());
                Sector sector = plugin.director().sectorAt(at);
                survivor.addProperty("sector", sector.label());
                survivor.addProperty("inRefuge", false); // Compatibility with older panels.
                if (plugin.threat().raining()) survivor.addProperty("rainExposure", plugin.thirst().rainExposure(player));
                var cold = plugin.cold().conditions(player);
                if (cold != null) survivor.add("cold", gson.toJsonTree(cold));
                survivor.addProperty("powerOff", fixtures.powerOffAt(at.getBlockX(), at.getBlockZ()));
                if (plugin.settings().play().survival().thirst())
                    survivor.addProperty("water", Math.round(plugin.thirst().level(player) * 100));
                survivor.addProperty("health", Math.round(player.getHealth() * 10) / 10.0);
                survivor.addProperty("maxHealth", Math.round(ProfileCodec.maxHealth(player) * 10) / 10.0);
                survivor.addProperty("canAssist", plugin.sessions().canAssist(player));
                survivor.addProperty("camouflageSeconds", Math.ceilDiv(plugin.camouflage().remaining(player), 1000));
                heldItem(survivor, "mainHand", player.getInventory().getItemInMainHand());
                heldItem(survivor, "offHand", player.getInventory().getItemInOffHand());
                survivor.add("jetpack", gson.toJsonTree(JetpackService.gauge(player, plugin)));
                Long remaining = plugin.infections().remaining(player.getUniqueId());
                survivor.addProperty("infectionSeconds", remaining == null ? null : Math.ceilDiv(remaining, 1000));
                if (remaining != null) {
                    int percent = plugin.infections().percent(player.getUniqueId());
                    survivor.addProperty("infectionPercent", percent);
                    survivor.addProperty("infectionStage", InfectionRules.stageLabel(percent));
                }
                var team = plugin.teams().teamOf(player.getUniqueId());
                survivor.addProperty("team", team == null ? null : team.name());
                survivor.addProperty("points", plugin.progress().points(player));
                survivor.addProperty("lifeSeconds", plugin.progress().lifeMillis(player) / 1000);
                JsonObject skills = new JsonObject();
                plugin.progress().ranks(player).forEach(skills::addProperty);
                survivor.add("skills", skills);
                vehicleInfo(survivor, player);
                survivors.add(survivor);
            }
        }
        root.add("survivors", survivors);

        JsonArray teams = new JsonArray();
        for (Map.Entry<String, List<String>> team : plugin.teams().listing()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", team.getKey());
            JsonArray members = new JsonArray();
            team.getValue().forEach(members::add);
            entry.add("members", members);
            teams.add(entry);
        }
        root.add("teams", teams);

        long now = System.currentTimeMillis();
        if (classicProfiles < 0 || now - profilesCountedAt > PROFILES_EVERY_MS) {
            try {
                classicProfiles = plugin.database().call(c -> Store.countProfiles(c, "CLASSIC"));
                profilesCountedAt = now;
            } catch (RuntimeException e) {
                classicProfiles = -1;
            }
        }
        root.addProperty("classicProfilesHeld", classicProfiles);
        root.addProperty("borderSize", world == null ? plugin.settings().scenario().borderSize() : (int) world.getWorldBorder().getSize());
        Path map = plugin.getDataFolder().toPath().resolve("map.json");
        try {
            long modified = Files.isRegularFile(map) ? Files.getLastModifiedTime(map).toMillis() : 0;
            if (modified != mapModified) {
                mapJson = modified == 0 ? null : JsonParser.parseString(Files.readString(map));
                mapModified = modified;
            }
        } catch (IOException | RuntimeException e) {
            mapModified = -1;
        }
        if (mapJson != null && mapJson.isJsonObject()) {
            var epoch = mapJson.getAsJsonObject().get("epoch");
            if (epoch == null || epoch.isJsonPrimitive() && epoch.getAsJsonPrimitive().isNumber()
                    && epoch.getAsInt() == scenario.epoch()) root.add("map", mapJson);
        }
        extras(root, world, now);
        return root;
    }

    /** Everything the panel needs to steer a game: settings, journal, board, bags, items, places, cars. */
    private void extras(JsonObject root, World world, long now) {
        JsonObject settings = new JsonObject();
        plugin.tuning().values().forEach((key, value) -> {
            if (value instanceof Boolean bool) settings.addProperty(key, bool);
            else if (value instanceof Number number) settings.addProperty(key, number);
        });
        root.add("settings", settings);
        JsonArray catalog = new JsonArray();
        for (SettingsService.Setting setting : SettingsService.CATALOG) {
            JsonObject entry = new JsonObject();
            entry.addProperty("key", setting.key());
            entry.addProperty("label", setting.label());
            entry.addProperty("group", setting.group());
            entry.addProperty("kind", setting.kind().name().toLowerCase(java.util.Locale.ROOT));
            entry.addProperty("min", setting.min());
            entry.addProperty("max", setting.max());
            catalog.add(entry);
        }
        root.add("settingsCatalog", catalog);
        JsonObject presets = new JsonObject();
        SettingsService.PRESETS.forEach((name, values) -> {
            JsonObject preset = new JsonObject();
            preset.addProperty("label", SettingsService.PRESET_LABELS.getOrDefault(name, name));
            JsonObject entries = new JsonObject();
            values.forEach((key, value) -> entries.addProperty(key, (Number) value));
            preset.add("values", entries);
            presets.add(name, preset);
        });
        root.add("presets", presets);
        root.addProperty("activePreset", plugin.tuning().activePreset());

        root.add("events", gson.toJsonTree(plugin.events().entries()));

        if (now - leaderboardAt > PROFILES_EVERY_MS) {
            leaderboardAt = now;
            try {
                JsonArray board = new JsonArray();
                long clock = plugin.clock().now();
                for (Store.Ranking row : plugin.database().call(c -> Store.leaderboard(c, 10))) {
                    JsonObject entry = new JsonObject();
                    entry.addProperty("name", row.name());
                    entry.addProperty("alive", row.alive());
                    entry.addProperty("points", row.points());
                    entry.addProperty("kills", row.kills());
                    entry.addProperty("lifeSeconds", row.alive() ? Math.max(0, clock - row.startedAt()) / 1000 : 0);
                    entry.addProperty("careerPoints", row.careerPoints());
                    entry.addProperty("bestSurvivalSeconds", row.bestSurvivalMs() / 1000);
                    board.add(entry);
                }
                leaderboard = board;
            } catch (RuntimeException e) {
                plugin.getLogger().fine("Classement non calculé : " + e.getMessage());
            }
        }
        root.add("leaderboard", leaderboard);

        root.add("bags", gson.toJsonTree(plugin.bags().list()));

        JsonArray items = new JsonArray();
        for (String id : plugin.items().ids()) {
            if (ItemRegistry.NOTE.equals(id)) continue;
            JsonObject entry = new JsonObject();
            entry.addProperty("id", id);
            entry.addProperty("name", plugin.items().label(id));
            entry.addProperty("icon", plugin.items().icon(id));
            entry.addProperty("maxStack", plugin.items().maxStack(id));
            var gun=org.duckcatmine.apocalypse.combat.Gun.of(id,plugin.settings());
            if(gun!=null){entry.addProperty("maxShots",gun.durability());entry.addProperty("damage",gun.damage());entry.addProperty("range",gun.range());entry.addProperty("pellets",gun.pellets());}
            items.add(entry);
        }
        root.add("items", items);
        root.add("weaponLab", gson.toJsonTree(WeaponLab.snapshot(plugin.settings())));

        JsonArray landmarks = new JsonArray();
        if (world != null && world.getGenerator() instanceof GroundZeroGenerator) {
            for (CityLayout.Landmark landmark : CityLayout.of(world).destinations()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("kind", landmark.kind());
                entry.addProperty("label", landmark.label());
                entry.addProperty("x", landmark.x());
                entry.addProperty("z", landmark.z());
                landmarks.add(entry);
            }
        }
        root.add("landmarks", landmarks);

        JsonObject vehicles = new JsonObject();
        vehicles.addProperty("loaded", plugin.vehicles().loaded());
        vehicles.addProperty("driven", plugin.vehicles().driven());
        vehicles.addProperty("enabled", plugin.settings().play().vehicles().enabled());
        root.add("vehicles", vehicles);

        JsonObject blueMap = new JsonObject();
        blueMap.addProperty("available", world != null && BlueMapHook.installed());
        blueMap.addProperty("map", world == null ? null : world.getName());
        root.add("blueMap", blueMap);
    }
}
