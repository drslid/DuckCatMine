package org.duckcatmine.apocalypse.scenario;

import java.io.File;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.persistence.Store;

/** Binding between the scenario and its dedicated world. Never deletes, replaces or regenerates a world. */
public final class ScenarioService {
    private static final Set<String> PROTECTED_WORLDS = Set.of("world", "world_nether", "world_the_end", "world_the_nether");
    private static final String STREET_PLAN = "street_plan";
    private static final String CURRENT_STREETS = "1";
    private static final String VENUE_PLAN = "venue_plan";
    private static final String CURRENT_VENUES = "1";

    private final DuckCatApocalypse plugin;
    private World world;
    private boolean enabled;
    private boolean generatedCity;
    private String problem = "Aucun monde associé : /apocalypse admin world create";
    private int epoch = 1;
    private boolean pvp;

    public ScenarioService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public boolean pvp() {
        return pvp;
    }

    /** PvP between survivors (never between teammates), announced to everyone inside. */
    public void setPvp(boolean value, String actor) {
        long now = plugin.clock().now();
        plugin.database().call(c -> {
            Store.putMeta(c, "pvp", Boolean.toString(value));
            Store.audit(c, now, actor, value ? "pvp_on" : "pvp_off", null);
            return null;
        });
        pvp = value;
        if (world == null) return;
        world.setGameRule(GameRules.PVP, value);
        for (org.bukkit.entity.Player player : world.getPlayers()) org.duckcatmine.apocalypse.Text.warn(player, rulesLine());
    }

    /** Looting and PvP rules, shown when entering and when they change. */
    public String rulesLine() {
        return (pvp ? "PvP activé, sauf entre coéquipiers." : "PvP désactivé.")
                + " À la mort, seuls les sacs à dos et leur contenu sont récupérables par tous pendant 10 minutes."
                + " Les bases avec balise sont protégées.";
    }

    public void load() {
        String name = plugin.database().call(c -> Store.meta(c, "world"));
        String origin = plugin.database().call(c -> Store.meta(c, "world_origin"));
        String expectedId = plugin.database().call(c -> Store.meta(c, "world_id"));
        String storedEpoch = plugin.database().call(c -> Store.meta(c, "world_epoch"));
        epoch = storedEpoch == null ? 1 : Integer.parseInt(storedEpoch);
        boolean wanted = "true".equals(plugin.database().call(c -> Store.meta(c, "enabled")));
        pvp = "true".equals(plugin.database().call(c -> Store.meta(c, "pvp")));
        world = null;
        enabled = false;
        if (name == null) return;
        // Even a high epoch can belong to the old grid. Decide before Paper generates any missing chunks.
        boolean bound = "bound".equals(origin);
        boolean modern, expanded;
        int estuary;
        try {
            estuary = bound ? 0 : estuary(plugin.database().call(c -> Store.meta(c, "estuary_plan")));
            modern = !bound && modernStreets(plugin.database().call(c -> Store.meta(c, STREET_PLAN)));
            expanded = !bound && expandedVenues(plugin.database().call(c -> Store.meta(c, VENUE_PLAN)));
        } catch (IllegalArgumentException ex) {
            problem = ex.getMessage();
            return;
        }
        World loaded = Bukkit.getWorld(name);
        if (loaded == null) {
            if (!storageExists(name)) {
                problem = "Le monde " + name + " est introuvable ; il n'est jamais recréé automatiquement (reconstruction volontaire : "
                        + "/apocalypse admin world recreate confirm).";
                return;
            }
            loaded = (bound ? new WorldCreator(name) : creator(name, modern, expanded, estuary)).createWorld();
        }
        if (loaded == null) {
            problem = "Chargement du monde " + name + " impossible.";
            return;
        }
        String actualId = loaded.getPersistentDataContainer().get(plugin.keys().worldId, PersistentDataType.STRING);
        if (expectedId == null || !expectedId.equals(actualId)) {
            problem = "Le monde " + name + " ne correspond pas à la base du scénario (restauration partielle ?) : scénario suspendu.";
            return;
        }
        if ("generated".equals(origin) && (!(loaded.getGenerator() instanceof GroundZeroGenerator generator)
                || generator.modernStreets() != modern || generator.expandedVenues() != expanded || generator.estuaryRevision() != estuary)) {
            problem = "Le générateur chargé ne correspond pas au plan des rues et des établissements de Ground Zero. Scénario suspendu.";
            return;
        }
        // Paper reuses the saved delegate on upgrades, ignoring WorldCreator.type().
        // Suspend only worlds using our generator. Never rewrite a world bound by an admin.
        if (loaded.getGenerator() instanceof GroundZeroGenerator && loaded.getWorldType() != WorldType.FLAT) {
            problem = "Ancien générateur de Ground Zero. Sauvegarde, arrête le serveur et consulte docs/minecraft-26.4.md avant de jouer.";
            return;
        }
        generatedCity = loaded.getGenerator() instanceof GroundZeroGenerator
                && ("generated".equals(origin) || origin == null && legacyRefuge(loaded));
        if (origin == null && generatedCity) plugin.database().call(c -> {
            Store.putMeta(c, "world_origin", "generated");
            return null;
        });
        world = loaded;
        applyRules(world);
        problem = null;
        enabled = wanted;
        BlueMapHook.ensure(plugin, world, false);
    }

    public boolean generatedCity() { return world != null && generatedCity; }

    /** Earlier builds also supplied the generator when reopening a bound world. Check the original
     * protected refuge before enabling a rebuild, without generating a missing chunk as evidence. */
    private boolean legacyRefuge(World candidate) {
        if (!candidate.getName().equals(plugin.settings().scenario().world())
                || !plugin.settings().scenario().id().equals(candidate.getPersistentDataContainer().get(Keys.SCENARIO, PersistentDataType.STRING)))
            return false;
        var legacy = plugin.settings().refuge();
        int x = legacy.centerX(), z = legacy.centerZ() + 3;
        for (int dx : new int[]{-2, 0, 2}) {
            if (!candidate.isChunkGenerated((x + dx) >> 4, z >> 4)
                    || candidate.getBlockAt(x + dx, GroundZeroGenerator.SURFACE, z).getType() != Material.STONE_BRICKS
                    || !(candidate.getBlockAt(x + dx, GroundZeroGenerator.SURFACE + 1, z).getState() instanceof org.bukkit.block.Sign sign)
                    || !sign.isWaxed() || sign.getType() != Material.SPRUCE_SIGN) return false;
        }
        return true;
    }

    /** Creates the dedicated world once; refuses if any world or folder already uses the name. */
    public String create() {
        if (plugin.database().call(c -> Store.meta(c, "world")) != null) return "Un monde est déjà associé au scénario.";
        String name = plugin.settings().scenario().world();
        if (Bukkit.getWorld(name) != null || storageExists(name))
            return "Le monde " + name + " existe déjà : rien n'a été modifié. Utilise /apocalypse admin world bind " + name + " confirm.";
        World created = creator(name, true, true, 6).createWorld();
        if (created == null) return "Création du monde impossible.";
        String id = initializeCity(created);
        bind(created, id, true);
        BlueMapHook.ensure(plugin, created, false);
        return null;
    }

    /**
     * Rebuilds the bound world once an administrator has moved its folder aside, server stopped. Deletes nothing:
     * profiles, lives and held classic inventories stay in the database; survivors of the previous generation resume
     * in a new home with what they carry.
     */
    public String recreate() {
        String name = plugin.database().call(c -> Store.meta(c, "world"));
        if (name == null) return "Aucun monde associé : utilise /apocalypse admin world create.";
        if (Bukkit.getWorld(name) != null || storageExists(name))
            return "Le monde " + name + " existe encore : arrête le serveur, mets son dossier de côté, puis relance cette commande.";
        if (!Bukkit.getOnlinePlayers().isEmpty()) return "Reconstruction refusée tant que des joueurs sont connectés.";
        if ("bound".equals(plugin.database().call(c -> Store.meta(c, "world_origin"))))
            return "Reconstruction refusée pour un monde externe.";
        if (plugin.database().call(c -> !Store.activeBags(c).isEmpty())) return "Des sacs restent à récupérer.";
        String error = plugin.renderer().invalidate();
        if (error != null) return error;
        World created = creator(name, true, true, 6).createWorld();
        if (created == null) return "Création du monde impossible.";
        String id = initializeCity(created);
        int next = epoch + 1;
        long now = plugin.clock().now();
        plugin.database().call(c -> {
            Store.putMeta(c, "world_epoch", Integer.toString(next));
            Store.clearTerrain(c);
            writeIdentity(c, id, true);
            Store.putMeta(c, "enabled", "false");
            Store.audit(c, now, "console", "world_recreate", name + " " + id + " epoch " + next);
            return null;
        });
        generatedCity = true;
        world = created;
        plugin.survivors().resetTerrain();
        plugin.sites().load();
        epoch = next;
        enabled = false;
        plugin.generators().bind(world);
        plugin.siege().load();
        problem = null;
        BlueMapHook.ensure(plugin, created, true);
        plugin.events().add("admin", "Ground Zero reconstruit (génération " + next + ")");
        return null;
    }

    private String initializeCity(World created) {
        String id = mark(created);
        applyRules(created);
        // With spawn tickets disabled Paper can save only metadata. A verified backup needs
        // terrain as well, even before anyone joins or the panel renders the map.
        created.getChunkAt(0, 0);
        created.save();
        return id;
    }

    /** Generation number of the bound world; positions saved in an older generation are not trusted. */
    public int epoch() {
        return epoch;
    }

    /** Associates an existing, already loaded world; the main worlds are refused. */
    public String bindExisting(String name) {
        if (plugin.database().call(c -> Store.meta(c, "world")) != null) return "Un monde est déjà associé au scénario.";
        World target = Bukkit.getWorld(name);
        if (target == null) return "Monde non chargé : " + name + ".";
        if (PROTECTED_WORLDS.contains(name) || target.getUID().equals(Bukkit.getWorlds().getFirst().getUID())
                || target.getEnvironment() != World.Environment.NORMAL)
            return "Ce monde ne peut pas devenir Ground Zero : seuls les mondes dédiés de type normal sont acceptés.";
        String id = mark(target);
        applyRules(target);
        bind(target, id, false);
        return null;
    }

    private String mark(World target) {
        String id = target.getPersistentDataContainer().get(plugin.keys().worldId, PersistentDataType.STRING);
        if (id == null) id = UUID.randomUUID().toString();
        target.getPersistentDataContainer().set(Keys.SCENARIO, PersistentDataType.STRING, plugin.settings().scenario().id());
        target.getPersistentDataContainer().set(plugin.keys().worldId, PersistentDataType.STRING, id);
        return id;
    }

    static int estuary(String version) {
        if (version == null) return 0;
        if ("1".equals(version)) return 1;
        if ("2".equals(version)) return 2;
        if ("3".equals(version)) return 3;
        if ("4".equals(version)) return 4;
        if ("5".equals(version)) return 5;
        if ("6".equals(version)) return 6;
        throw new IllegalArgumentException("Version de l’estuaire inconnue. Scénario suspendu.");
    }

    static boolean modernStreets(String version) {
        if (version == null) return false;
        if (CURRENT_STREETS.equals(version)) return true;
        throw new IllegalArgumentException("Version du plan des rues inconnue. Scénario suspendu.");
    }

    static boolean expandedVenues(String version) {
        if (version == null) return false;
        if (CURRENT_VENUES.equals(version)) return true;
        throw new IllegalArgumentException("Version des établissements inconnue. Scénario suspendu.");
    }

    /** Commit the layout revision together with the new world's PDC identity, never on a normal load. */
    static void writeIdentity(Connection c, String id, boolean generated) throws SQLException {
        Store.putMeta(c, "world_id", id);
        Store.putMeta(c, "world_origin", generated ? "generated" : "bound");
        if (generated) {
            Store.putMeta(c, STREET_PLAN, CURRENT_STREETS);
            Store.putMeta(c, VENUE_PLAN, CURRENT_VENUES);
            Store.putMeta(c, "estuary_plan", "6");
        }
    }

    private void bind(World target, String id, boolean generated) {
        String name = target.getName();
        long now = plugin.clock().now();
        plugin.database().call(c -> {
            if (!id.equals(Store.meta(c, "world_id"))) Store.clearNemesisDamage(c);
            Store.putMeta(c, "world", name);
            writeIdentity(c, id, generated);
            Store.putMeta(c, "enabled", "false");
            Store.audit(c, now, "console", "world_bind", name + " " + id);
            return null;
        });
        generatedCity = generated;
        world = target;
        enabled = false;
        plugin.generators().bind(world);
        plugin.siege().load();
        problem = null;
    }

    public String setEnabled(boolean value, String actor) {
        if (value && world == null) return problem;
        long now = plugin.clock().now();
        plugin.database().call(c -> {
            Store.putMeta(c, "enabled", Boolean.toString(value));
            Store.audit(c, now, actor, value ? "enable" : "disable", null);
            return null;
        });
        if (enabled == value) return null;
        enabled = value;
        if (value) {
            plugin.clock().resume();
        } else {
            plugin.camouflage().clear();
            plugin.hudRadar().stop();
            plugin.extraction().stop();
            plugin.metro().stop();
            plugin.threat().clear();
            plugin.handLight().clearEffects();
            plugin.generators().pause();
            plugin.throwables().clearTactical();
            plugin.sessions().evacuateAll();
            plugin.resonant().close();
            plugin.nemesis().close();
            plugin.mobs().removeAll();
            plugin.bags().hideAll();
            long paused = plugin.clock().pause();
            plugin.database().call(c -> {
                Store.putMeta(c, "clock_ms", Long.toString(paused));
                return null;
            });
        }
        return null;
    }

    private void applyRules(World target) {
        target.setGameRule(GameRules.KEEP_INVENTORY, false);
        target.setGameRule(GameRules.PVP, pvp);
        target.setGameRule(GameRules.LOCATOR_BAR, false);
        target.setGameRule(GameRules.PLAYERS_SLEEPING_PERCENTAGE, 101);
        target.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        target.setGameRule(GameRules.SPAWN_PATROLS, false);
        target.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        target.setGameRule(GameRules.SPAWN_WARDENS, false);
        target.setGameRule(GameRules.SPAWN_MOBS, false);
        target.setGameRule(GameRules.MOB_GRIEFING, false);
        target.setGameRule(GameRules.IMMEDIATE_RESPAWN, false);
        target.setDifficulty(Difficulty.valueOf(plugin.settings().scenario().difficulty()));
        ApocalypseConfig.Refuge refuge = plugin.settings().refuge();
        WorldBorder border = target.getWorldBorder();
        border.setCenter(refuge.centerX() + 0.5, refuge.centerZ() + 0.5);
        border.setSize(target.getGenerator() instanceof GroundZeroGenerator gen && gen.estuary()
                ? (gen.estuaryRevision()>=3 ? 15360 : 7680) : plugin.settings().scenario().borderSize());
    }

    private static WorldCreator creator(String name, boolean modernStreets, boolean expandedVenues, int estuary) {
        return new WorldCreator(name)
                .environment(World.Environment.NORMAL)
                // Paper 26.4 merges vanilla noise and surface generation. Use a flat delegate so
                // our own surface pass exclusively owns the terrain, even in newly explored chunks.
                .type(WorldType.FLAT)
                .generator(new GroundZeroGenerator(modernStreets, expandedVenues, estuary))
                .generateStructures(false);
    }

    /** Minecraft 26.x keeps extra dimensions below the main world folder. */
    private static boolean storageExists(String name) {
        File container = Bukkit.getWorldContainer();
        if (new File(container, name).exists()) return true;
        File[] roots = container.listFiles(File::isDirectory);
        if (roots == null) return false;
        for (File root : roots) {
            File[] namespaces = new File(root, "dimensions").listFiles(File::isDirectory);
            if (namespaces == null) continue;
            for (File namespace : namespaces) if (new File(namespace, name).exists()) return true;
        }
        return false;
    }

    public World world() {
        return world;
    }

    public boolean isEnabled() {
        return enabled && world != null;
    }

    public String problem() {
        return problem;
    }

    public boolean isScenarioWorld(World candidate) {
        return candidate != null && world != null && candidate.getUID().equals(world.getUID());
    }

    /** Legacy coordinates still anchor the border of existing cities. No public protection applies. */
    public RefugeArea refugeArea() {
        var center = plugin.settings().refuge();
        return new RefugeArea(center.centerX(), center.centerZ(), 0);
    }

    public boolean inRefuge(Location location) {
        return location != null && isScenarioWorld(location.getWorld())
                && refugeArea().contains(location.getBlockX(), location.getBlockZ());
    }

    /** Last-resort bag recovery point if neither the death nor last known position is usable. */
    public Location bagFallback() {
        Location center = world.getWorldBorder().getCenter();
        int x = center.getBlockX(), z = center.getBlockZ();
        return new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5);
    }

    public Location fallbackExit() {
        return Bukkit.getWorlds().getFirst().getSpawnLocation();
    }
}
