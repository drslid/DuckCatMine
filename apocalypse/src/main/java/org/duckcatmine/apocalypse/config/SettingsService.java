package org.duckcatmine.apocalypse.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.persistence.Store;

/**
 * Difficulty settings an administrator may change in game or from the web panel: an allow-list of config.yml keys with
 * bounds. A change is checked against the whole configuration before the file is replaced (atomically), then applied
 * like {@code admin reload}; running infections and bags keep their deadlines.
 */
public final class SettingsService {
    public enum Kind { INTEGER, DECIMAL, BOOLEAN }

    public record Setting(String key, String path, Kind kind, double min, double max, String label, String group,
                          Function<ApocalypseConfig, Object> current) {
    }

    public static final List<Setting> CATALOG = catalog();
    private static List<Setting> catalog(){
        var list=new java.util.ArrayList<>(List.of(
            new Setting("infection-seconds", "infection.duration-seconds", Kind.INTEGER, 10, 600,
                    "Délai pour finir un antidote après une morsure (s)", "Infection", c -> c.infection().durationMs() / 1000),
            new Setting("bite-multiplier", "infection.bite-multiplier", Kind.DECIMAL, 0, 3,
                    "Risque de morsure (× la chance de chaque infecté)", "Infection", c -> c.infection().biteMultiplier()),
            new Setting("medical-boost", "loot.medical-boost", Kind.DECIMAL, 0.25, 10,
                    "Antidotes, sérums et inhibiteurs trouvés (×)", "Infection", c -> c.loot().medicalBoost()),
            new Setting("bag-seconds", "death.bag-lifetime-seconds", Kind.INTEGER, 30, 3600,
                    "Durée du sac après une mort (s)", "Mort", c -> c.death().bagLifetimeMs() / 1000),
            new Setting("protection-seconds", "respawn.protection-seconds", Kind.INTEGER, 0, 120,
                    "Protection au réveil (s)", "Mort", c -> c.protectionMs() / 1000),
            new Setting("spawning", "spawning.enabled", Kind.BOOLEAN, 0, 1,
                    "Apparition des infectés", "Infectés", c -> c.spawning().enabled()),
            new Setting("density", "spawning.density", Kind.DECIMAL, 0.25, 5,
                    "Densité d'infectés autour des survivants (×)", "Infectés", c -> c.spawning().density()),
            new Setting("per-tick", "spawning.per-tick", Kind.INTEGER, 1, 5,
                    "Renforts par passage (vitesse de repeuplement)", "Infectés", c -> c.spawning().perTick()),
            new Setting("global-cap", "spawning.global-cap", Kind.INTEGER, 0, 400,
                    "Plafond d'infectés dans tout le monde", "Infectés", c -> c.spawning().globalCap()),
            new Setting("night-bonus", "spawning.night-bonus", Kind.INTEGER, 0, 16,
                    "Infectés en plus la nuit, par survivant", "Infectés", c -> c.spawning().nightBonus()),
            new Setting("threat-per-hour", "threat.per-hour", Kind.DECIMAL, 0, 100,
                    "Pression par heure entre deux vagues (plafond +0,99)", "Infectés", c -> c.play().threat().perHour()),
            new Setting("search-seconds", "perception.investigate-seconds", Kind.DECIMAL, 2, 120,
                    "Abandon après perte de vue et silence (s)", "Discrétion", c -> c.play().perception().investigateSeconds()),
            new Setting("pack-radius", "perception.pack-radius", Kind.DECIMAL, 0, 128,
                    "Hurleurs et alarmes · rayon de coordination (blocs, 0 = désactivé)", "Discrétion", c -> c.play().perception().packRadius()),
            new Setting("walk-noise", "noise.walk", Kind.DECIMAL, 0, 64,
                    "Marche : portée du bruit (blocs)", "Discrétion", c -> c.play().noise().walk()),
            new Setting("sprint-noise", "noise.sprint", Kind.DECIMAL, 0, 64,
                    "Course : portée du bruit (blocs)", "Discrétion", c -> c.play().noise().sprint()),
            new Setting("break-noise", "noise.block-break", Kind.DECIMAL, 0, 64,
                    "Casser un bloc : portée du bruit (blocs)", "Discrétion", c -> c.play().noise().blockBreak()),
            new Setting("place-noise", "noise.block-place", Kind.DECIMAL, 0, 64,
                    "Poser un bloc : portée du bruit (blocs)", "Discrétion", c -> c.play().noise().blockPlace()),
            new Setting("fauna", "fauna.enabled", Kind.BOOLEAN, 0, 1,
                    "Animaux contaminés", "Faune", c -> c.play().fauna().enabled()),
            new Setting("fauna-share", "fauna.spawn-share", Kind.DECIMAL, 0, 0.6,
                    "Part d'animaux contaminés parmi les nouveaux infectés", "Faune", c -> c.play().fauna().spawnShare()),
            new Setting("fauna-chance", "fauna.infection-chance", Kind.DECIMAL, 0, 1,
                    "Risque qu'un animal mordu soit contaminé", "Faune", c -> c.play().fauna().infectionChance()),
            new Setting("vehicles", "vehicles.enabled", Kind.BOOLEAN, 0, 1,
                    "Voitures conduisibles", "Monde", c -> c.play().vehicles().enabled()),
            new Setting("city-chance", "spawn.city-chance", Kind.DECIMAL, 0, 1,
                    "Part des réveils en ville", "Monde", c -> c.play().spawn().cityChance()),
            new Setting("leave-seconds", "session.leave-seconds", Kind.INTEGER, 0, 120,
                    "Délai pour quitter Ground Zero (s)", "Monde", c -> c.play().leaveSeconds()),
            new Setting("intro", "intro.enabled", Kind.BOOLEAN, 0, 1,
                    "Introduction à la première entrée", "Monde", c -> c.play().intro()),
            new Setting("team-size", "teams.max-size", Kind.INTEGER, 2, 16,
                    "Taille maximale d'une équipe", "Monde", c -> c.play().social().teamMaxSize()),
            new Setting("indoor-chance","spawning.indoor-chance",Kind.DECIMAL,0,1,"Part des rencontres dans les bâtiments abandonnés","Infectés",c->c.spawning().indoorChance()),
            new Setting("atmosphere", "threat.atmosphere.automatic", Kind.BOOLEAN, 0, 1, "Événements automatiques au début des indices", "Survie", c -> c.play().threat().atmosphericEvents()),
            new Setting("eclipse-seconds", "threat.atmosphere.eclipse-seconds", Kind.INTEGER, 30, 600, "Durée de la prochaine éclipse (s)", "Survie", c -> c.play().threat().eclipseSeconds()),
            new Setting("rain-seconds", "threat.atmosphere.rain-seconds", Kind.INTEGER, 30, 600, "Durée de la prochaine pluie contaminée (s)", "Survie", c -> c.play().threat().rainSeconds()),
            new Setting("cold-front", "cold-front.automatic", Kind.BOOLEAN, 0, 1, "Vagues de froid automatiques", "Survie", c -> c.play().survival().coldAuto()),
            new Setting("cold-interval", "cold-front.interval-minutes", Kind.INTEGER, 5, 240, "Répit entre deux vagues de froid (min de jeu)", "Survie", c -> c.play().survival().coldIntervalMinutes()),
            new Setting("cold-duration", "cold-front.duration-minutes", Kind.INTEGER, 1, 10, "Durée de la prochaine vague de froid (min)", "Survie", c -> c.play().survival().coldDurationMinutes()),
            new Setting("thirst", "thirst.enabled", Kind.BOOLEAN, 0, 1, "Soif (jauge dans la barre d'expérience)", "Survie", c -> c.play().survival().thirst()),
            new Setting("thirst-minutes", "thirst.minutes", Kind.DECIMAL, 5, 600, "Soif : minutes de jeu pour vider la jauge", "Survie", c -> c.play().survival().thirstMinutes()),
            new Setting("tool-chance", "spawn.tool-chance", Kind.DECIMAL, 0, 1,
                    "Chance de se réveiller avec un outil", "Survie", c -> c.play().spawn().toolChance()),
            new Setting("supply-drops", "supply-drops.enabled", Kind.BOOLEAN, 0, 1, "Largages de ravitaillement", "Survie", c -> c.play().survival().supplyDrops()),
            new Setting("drop-min-minutes", "supply-drops.min-minutes", Kind.DECIMAL, 1, 240, "Largage : délai minimum (min)", "Survie", c -> c.play().survival().dropMinMinutes()),
            new Setting("drop-max-minutes", "supply-drops.max-minutes", Kind.DECIMAL, 1, 240, "Largage : délai maximum (min)", "Survie", c -> c.play().survival().dropMaxMinutes()),
            new Setting("drop-lifetime", "supply-drops.lifetime-minutes", Kind.DECIMAL, 1, 120, "Largage : minutes avant disparition", "Survie", c -> c.play().survival().dropLifetimeMinutes()),
            new Setting("boss", "boss.enabled", Kind.BOOLEAN, 0, 1, "Némésis toutes les N vagues", "Survie", c -> c.play().survival().boss()),
            new Setting("boss-every-waves", "boss.every-waves", Kind.INTEGER, 1, 200, "Némésis : nombre de vagues entre deux venues", "Survie", c -> c.play().survival().bossEveryWaves()),
            new Setting("survivors", "survivors.enabled", Kind.BOOLEAN, 0, 1, "Survivants à recruter", "Survie", c -> c.play().survival().survivors()),
            new Setting("survivor-minutes", "survivors.every-minutes", Kind.DECIMAL, 1, 600, "Survivants : un appel toutes les N minutes", "Survie", c -> c.play().survival().survivorMinutes()),
            new Setting("horses", "fauna.horses", Kind.BOOLEAN, 0, 1, "Chevaux sauvages hors de la ville", "Faune", c -> c.play().survival().horses()),
            new Setting("economy", "economy.enabled", Kind.BOOLEAN, 0, 1, "Argent, distributeurs et pompes", "Économie", c -> c.economy().enabled()),
            new Setting("fuel-price", "economy.fuel-price", Kind.INTEGER, 0, 100, "Essence : prix du litre (billets)", "Économie", c -> c.economy().fuelPrice()),
            new Setting("ration-price", "economy.ration-price", Kind.INTEGER, 0, 1000, "Ration · prix de base en billets", "Économie", c -> c.economy().rationPrice()),
            new Setting("water-price", "economy.water-price", Kind.INTEGER, 0, 1000, "Bouteille d’eau · prix de base en billets", "Économie", c -> c.economy().waterPrice()),
            new Setting("rescue-bounty", "economy.rescue-bounty", Kind.INTEGER, 0, 10000, "Prime pour un survivant sauvé (billets)", "Économie", c -> c.economy().rescueBounty()),
            new Setting("outages", "economy.outages", Kind.BOOLEAN, 0, 1, "Pannes de courant de quartier", "Économie", c -> c.economy().outages()),
            new Setting("outage-interval", "economy.outage-interval-minutes", Kind.INTEGER, 5, 1440, "Panne : une toutes les N minutes", "Économie", c -> c.economy().outageIntervalMinutes()),
            new Setting("outage-minutes", "economy.outage-minutes", Kind.INTEGER, 1, 240, "Panne : durée (min)", "Économie", c -> c.economy().outageMinutes()),
            new Setting("generator-litres", "economy.generator-litres", Kind.INTEGER, 1, 50, "Groupe électrogène : litres pour relancer", "Économie", c -> c.economy().generatorLitres())));
        for(String id:ApocalypseConfig.KNOWN_ARCHETYPES.stream().sorted().toList()){
            mob(list,id,"health","Vie maximale",1,1024,a->a.health());
            mob(list,id,"damage","Dégâts par coup",0,100,a->a.damage());
            if (!ApocalypseConfig.RESONANT.equals(id)) mob(list,id,"speed","Vitesse de déplacement",.05,.6,a->a.speed());
            mob(list,id,"armor","Armure",0,20,a->a.armor());
            mob(list,id,"scale","Taille",.4,2,a->a.scale());
            if (!ApocalypseConfig.RESONANT.equals(id)) mob(list,id,"siege-power","Force contre les murs",0,500,a->a.siegePower());
            mob(list,id,"bite-chance","Risque de morsure",0,1,a->a.biteChance());
            if (ApocalypseConfig.RESONANT.equals(id)) continue;
            list.add(new Setting("mob-"+id+"-max-alive","archetypes."+id+".max-alive",Kind.INTEGER,0,50,"Nombre maximum (0 = plafond global)","Bestiaire",c->c.archetype(id).maxAlive()));
            if(!id.startsWith("infected_"))ability(list,id,"spawn-weight","Fréquence × (0 = désactivé)",0,5,1);
        }
        ability(list,"spitter","acid-damage","Dégâts du crachat",0,20,4);
        ability(list,"spitter","acid-range","Portée du crachat",4,32,20);
        ability(list,"spitter","acid-cooldown-seconds","Pause entre crachats (s)",1,60,7);
        ability(list,"jumper","jump-range","Portée du bond",4,24,14);
        ability(list,"jumper","jump-cooldown-seconds","Pause entre bonds (s)",1,60,7);
        for(String id:List.of("runner","stalker")){
            ability(list,id,"sprint-speed","Vitesse de la charge",.1,.6,.32);
            ability(list,id,"sprint-seconds","Durée de la charge (s)",.5,10,1.5);
            ability(list,id,"cooldown-seconds","Pause entre charges (s)",1,60,10);
        }
        ability(list,"bloated","gas-radius","Rayon du nuage toxique",.5,4,3);
        ability(list,"bloated","gas-damage","Dégâts du nuage par seconde",0,10,3);
        ability(list,"bloated","gas-seconds","Durée du nuage (s)",1,8,4);
        ability(list,"abomination","slam-damage","Dégâts de la frappe au sol",0,50,10);
        ability(list,"abomination","slam-radius","Rayon de la frappe au sol",1,8,4);
        ability(list,"abomination","slam-cooldown-seconds","Pause entre frappes (s)",2,60,10);
        return List.copyOf(list);
    }
    private static void mob(List<Setting> list,String id,String key,String label,double min,double max,Function<ApocalypseConfig.Archetype,Object> read){
        list.add(new Setting("mob-"+id+"-"+key,"archetypes."+id+"."+key,Kind.DECIMAL,min,max,label,"Bestiaire",c->read.apply(c.archetype(id))));
    }
    private static void ability(List<Setting> list,String id,String key,String label,double min,double max,double fallback){
        list.add(new Setting("mob-"+id+"-"+key,"archetypes."+id+".abilities."+key,Kind.DECIMAL,min,max,label,"Bestiaire",c->c.archetype(id).ability(key,fallback)));
    }

    /** Bundles of values; anything not listed keeps its value. */
    public static final Map<String, Map<String, Object>> PRESETS = presets();

    private static Map<String, Map<String, Object>> presets() {
        Map<String, Map<String, Object>> presets = new LinkedHashMap<>();
        presets.put("relaxed", Map.ofEntries(Map.entry("infection-seconds", 360), Map.entry("bite-multiplier", 0.6),
                Map.entry("medical-boost", 4.0), Map.entry("bag-seconds", 600), Map.entry("protection-seconds", 45),
                Map.entry("density", 1.0), Map.entry("per-tick", 1), Map.entry("global-cap", 50), Map.entry("night-bonus", 1),
                Map.entry("threat-per-hour", 1.5), Map.entry("fauna-share", 0.1)));
        presets.put("normal", Map.ofEntries(Map.entry("infection-seconds", 180), Map.entry("bite-multiplier", 1.0),
                Map.entry("medical-boost", 3.0), Map.entry("bag-seconds", 300), Map.entry("protection-seconds", 30),
                Map.entry("density", 3.5), Map.entry("per-tick", 4), Map.entry("global-cap", 200), Map.entry("night-bonus", 2),
                Map.entry("threat-per-hour", 3.0), Map.entry("fauna-share", 0.15)));
        presets.put("nightmare", Map.ofEntries(Map.entry("infection-seconds", 135), Map.entry("bite-multiplier", 1.5),
                Map.entry("medical-boost", 1.5), Map.entry("bag-seconds", 180), Map.entry("protection-seconds", 15),
                Map.entry("density", 5.0), Map.entry("per-tick", 5), Map.entry("global-cap", 300), Map.entry("night-bonus", 4),
                Map.entry("threat-per-hour", 6.0), Map.entry("fauna-share", 0.25)));
        return presets;
    }

    public static final Map<String, String> PRESET_LABELS = Map.of("relaxed", "Détendu", "normal", "Normal", "nightmare", "Cauchemar");

    private final DuckCatApocalypse plugin;

    public SettingsService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public static Setting find(String key) {
        for (Setting setting : CATALOG) if (setting.key().equals(key)) return setting;
        return null;
    }

    /** Current effective values (file, else bundled defaults). */
    public Map<String, Object> values() {
        Map<String, Object> values = new LinkedHashMap<>();
        ApocalypseConfig config = plugin.settings();
        for (Setting setting : CATALOG) values.put(setting.key(), setting.current().apply(config));
        return values;
    }

    /** The preset whose every value matches, or null. */
    public String activePreset() {
        Map<String, Object> values = values();
        for (Map.Entry<String, Map<String, Object>> preset : PRESETS.entrySet()) {
            boolean all = true;
            for (Map.Entry<String, Object> entry : preset.getValue().entrySet()) {
                Object current = values.get(entry.getKey());
                if (!(current instanceof Number number) || Math.abs(number.doubleValue() - ((Number) entry.getValue()).doubleValue()) > 1e-6) {
                    all = false;
                    break;
                }
            }
            if (all) return preset.getKey();
        }
        return null;
    }

    static Object parse(Setting setting, String raw) {
        String text = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replace(',', '.');
        if (setting.kind() == Kind.BOOLEAN) {
            if (List.of("on", "true", "oui", "1").contains(text)) return true;
            if (List.of("off", "false", "non", "0").contains(text)) return false;
            return null;
        }
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
        if (!(value >= setting.min() && value <= setting.max())) return null;
        if (setting.kind() == Kind.INTEGER) {
            if (value != Math.rint(value)) return null;
            return (int) value;
        }
        return Math.round(value * 1000) / 1000.0;
    }

    /** Changes one setting; returns problems (empty when applied). */
    public List<String> set(String key, String raw, String actor) {
        Setting setting = find(key);
        if (setting == null) return List.of("Réglage inconnu : " + key + ".");
        Object value = parse(setting, raw);
        if (value == null) return List.of(setting.kind() == Kind.BOOLEAN ? "Valeur attendue : on ou off."
                : String.format(Locale.ROOT, "Valeur attendue entre %s et %s%s.", number(setting.min()), number(setting.max()),
                setting.kind() == Kind.INTEGER ? " (nombre entier)" : ""));
        return apply(Map.of(setting.path(), value), actor, "admin_set", key + "=" + value);
    }

    public List<String> preset(String name, String actor) {
        Map<String, Object> preset = PRESETS.get(name);
        if (preset == null) return List.of("Préréglage inconnu : " + name + " (relaxed, normal, nightmare).");
        Map<String, Object> changes = new LinkedHashMap<>();
        preset.forEach((key, value) -> changes.put(find(key).path(), value));
        return apply(changes, actor, "admin_preset", name);
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }

    private List<String> apply(Map<String, Object> changes, String actor, String action, String detail) {
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        String before;
        try {
            before = Files.readString(file, StandardCharsets.UTF_8);
            yaml.loadFromString(before);
        } catch (IOException | InvalidConfigurationException e) {
            return List.of("config.yml illisible : " + e.getMessage());
        }
        changes.forEach(yaml::set);
        String after = yaml.saveToString();
        YamlConfiguration candidate = new YamlConfiguration();
        try {
            candidate.loadFromString(after);
        } catch (InvalidConfigurationException e) {
            return List.of("Écriture refusée : " + e.getMessage());
        }
        if (plugin.getConfig().getDefaults() != null) candidate.setDefaults(plugin.getConfig().getDefaults());
        try {
            ApocalypseConfig.parse(candidate);
        } catch (ConfigException e) {
            return e.errors();
        }
        try {
            replace(file, after);
        } catch (IOException e) {
            return List.of("config.yml non écrit : " + e.getMessage());
        }
        List<String> errors = plugin.reloadSettings();
        if (!errors.isEmpty()) {
            try {
                replace(file, before);
            } catch (IOException e) {
                plugin.getLogger().severe("Retour à l'ancienne config.yml impossible : " + e.getMessage());
            }
            return errors;
        }
        long now = plugin.clock().now();
        plugin.database().submit(c -> {
            Store.audit(c, now, actor, action, detail);
            return null;
        });
        plugin.getLogger().info("Réglage (" + actor + ") : " + detail);
        plugin.events().add("admin", "Réglage modifié par " + actor + " : " + detail);
        return List.of();
    }

    private static void replace(Path file, String text) throws IOException {
        Path temp = file.resolveSibling("config.yml.tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
