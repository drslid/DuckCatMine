package org.duckcatmine.apocalypse.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Targeted content migration. Other game rules and custom loot entries are preserved. */
public final class SurvivalUpgrade {
    private static final Set<String> VERSION_20_ITEMS = Set.of(
            "apocalypse:manual_vitality", "apocalypse:manual_strength", "apocalypse:manual_endurance",
            "apocalypse:manual_melee", "apocalypse:manual_breath", "apocalypse:medic_helmet",
            "apocalypse:impact_helmet", "apocalypse:combat_pants", "apocalypse:parkour_pants");
    private static final Set<String> VERSION_22_ITEMS = Set.of("apocalypse:build_hammer", "apocalypse:tape_measure",
            "apocalypse:tool_belt", "minecraft:iron_shovel", "minecraft:scaffolding", "minecraft:cobblestone");
    private static final Set<String> VERSION_24_ITEMS = Set.of("apocalypse:silent_boots");
    // The free shelf changed in V31. Older migrations must still recognise the original stock.
    private static final List<String> CLOTHING_SPECIALTIES_V30 = List.of("minecraft:leather_boots",
            "minecraft:leather_leggings", "minecraft:leather_chestplate", "apocalypse:outfit_scout", "apocalypse:outfit_rescuer");
    private static final List<Map<?, ?>> CLOTHING_V30 = List.of(
            Map.of("item", "apocalypse:cloth", "weight", 9, "amount", 3),
            Map.of("item", "minecraft:leather_boots", "weight", 5),
            Map.of("item", "minecraft:leather_leggings", "weight", 4),
            Map.of("item", "minecraft:leather_chestplate", "weight", 4),
            Map.of("item", "minecraft:string", "weight", 5, "amount", 3),
            Map.of("item", "apocalypse:outfit_scout", "weight", 1),
            Map.of("item", "apocalypse:outfit_rescuer", "weight", 1),
            Map.of("item", "apocalypse:parkour_pants", "weight", 3),
            Map.of("item", "apocalypse:combat_pants", "weight", 2),
            Map.of("item", "apocalypse:silent_boots", "weight", 1));

    private SurvivalUpgrade() {}
    public static boolean migrate(YamlConfiguration config, YamlConfiguration defaults) {
        config.setDefaults(defaults);
        int version = config.isSet("survival-content-version") ? config.getInt("survival-content-version") : 1;
        if (version >= 36) return false;
        if (!config.isSet("recipes.parachute")) copy(config, defaults, "recipes.parachute");
        if (version >= 34) {
            if (version == 34) config.set("death.bag-lifetime-seconds", 600);
            config.set("survival-content-version", 36);
            return true;
        }
        if (version < 2) {
            for (String id : List.of("shotgun", "smg")) {
                String path = "recipes." + id;
                if (!config.isSet(path)) defaults.getConfigurationSection(path).getValues(true).forEach((key, value) -> {
                    if (!(value instanceof ConfigurationSection)) config.set(path + "." + key, value);
                });
            }
            for (String place : List.of("house", "shop", "supermarket", "police", "warehouse")) {
                String path = "places." + place;
                int oldMin = place.equals("supermarket") ? 2 : 1, oldMax = place.equals("supermarket") ? 4 : 3;
                if (config.getInt(path + ".rolls-min") == oldMin && config.getInt(path + ".rolls-max") == oldMax) {
                    config.set(path + ".rolls-min", defaults.getInt(path + ".rolls-min"));
                    config.set(path + ".rolls-max", defaults.getInt(path + ".rolls-max"));
                }
            }
            List<Map<?, ?>> loot = new ArrayList<>(config.getMapList("places.police.loot"));
            for (Map<?, ?> entry : defaults.getMapList("places.police.loot")) {
                if (!List.of("apocalypse:pistol", "apocalypse:shotgun", "apocalypse:smg").contains(entry.get("item"))) continue;
                if (loot.stream().noneMatch(old -> java.util.Objects.equals(old.get("item"), entry.get("item")))) loot.add(entry);
            }
            config.set("places.police.loot", loot);
        }
        String recipe = "recipes.auto_turret";
        if (version < 3 && !config.isSet(recipe)) defaults.getConfigurationSection(recipe).getValues(true).forEach((key, value) -> {
            if (!(value instanceof ConfigurationSection)) config.set(recipe + "." + key, value);
        });
        if(version<4){
            for (String path : List.of("noise.walk", "noise.block-break", "noise.block-place"))
                if (!config.isSet(path)) config.set(path, defaults.get(path));
            if (!config.isSet("perception.investigate-seconds") || config.getDouble("perception.investigate-seconds") == 20)
                config.set("perception.investigate-seconds", 30);
        }
        if(version<5){
            int min=Math.max(150,config.getInt("spawning.min-distance",150));
            int max=Math.max(min+16,Math.max(180,config.getInt("spawning.max-distance",180)));
            config.set("spawning.min-distance",min);config.set("spawning.max-distance",max);
            config.set("spawning.despawn-distance",Math.max(288,Math.max(max+64,config.getInt("spawning.despawn-distance",288))));
            double power=config.isSet("archetypes.breaker.siege-power")?config.getDouble("archetypes.breaker.siege-power"):14;
            config.set("archetypes.breaker.siege-power",Math.min(500,power*2));
            for(String id:List.of("spitter","jumper","crawler","stalker","bloated")){
                String path="archetypes."+id;
                if(!config.isSet(path))copy(config,defaults,path);
            }
            // Relative existing weights stay intact. Explicitly disabled types (weight 0) stay disabled.
            for(String sector:List.of("residential","downtown","industrial","medical","outskirts","countryside","lab"))
                for(String id:List.of("spitter","jumper","crawler","stalker","bloated")){
                    String path="sectors."+sector+".mix."+id;
                    if(!config.isSet(path))config.set(path,defaults.getDouble(path));
                }
        }
        if(version<6){
            if(!config.isSet("recipes.rocket_launcher"))copy(config,defaults,"recipes.rocket_launcher");
            for(String place:List.of("military","lab")){
                String path="places."+place+".loot";List<Map<?,?>> loot=new ArrayList<>(config.getMapList(path));
                if(loot.stream().noneMatch(e->"apocalypse:rocket_launcher".equals(e.get("item"))))loot.add(Map.of("item","apocalypse:rocket_launcher","weight",1));
                config.set(path,loot);
            }
        }
        if(version<7){
            config.set("spawning.min-distance",110);config.set("spawning.max-distance",190);config.set("spawning.despawn-distance",200);
            if(config.getDouble("spawning.indoor-chance")==0)config.set("spawning.indoor-chance",.3);
            if(config.getInt("spawning.global-cap")==60||config.getInt("spawning.global-cap")==80)config.set("spawning.global-cap",120);
            if(config.getDouble("spawning.density")==1.5)config.set("spawning.density",2.5);
            if(config.getInt("spawning.per-tick")==2)config.set("spawning.per-tick",3);
        }
        if(version<8){
            // More infected and the stealth rules asked for: 20 s of silence, walking heard nearby, running heard from far away.
            // Only the previous reference values move; an administrator's own tuning stays.
            if(config.getDouble("spawning.density")==2.5)config.set("spawning.density",3.5);
            if(config.getInt("spawning.global-cap")==120)config.set("spawning.global-cap",200);
            if(config.getInt("spawning.per-tick")==3)config.set("spawning.per-tick",4);
            if(config.getDouble("perception.investigate-seconds")==30)config.set("perception.investigate-seconds",20);
            if(config.getDouble("noise.walk")==5)config.set("noise.walk",8);
            if(config.getDouble("noise.sprint")==10)config.set("noise.sprint",32);
            if(config.getDouble("pistol.range")==40)config.set("pistol.range",80);
            for(String place:List.of("house","shop","supermarket","police","garage","warehouse","gas_station","farm","lab","military")){
                String path="places."+place+".loot";
                if(!config.isSet(path))continue;
                List<Map<?,?>> loot=new ArrayList<>(config.getMapList(path));
                for(Map<?,?> entry:defaults.getMapList(path))
                    if(loot.stream().noneMatch(old->java.util.Objects.equals(old.get("item"),entry.get("item"))))loot.add(entry);
                config.set(path,loot);
            }
            for(String path:List.of("places.armory","places.airdrop","places.cache","recipes.rocket","archetypes.nemesis","archetypes.smiler"))
                if(!config.isSet(path))copy(config,defaults,path);
            for(String id:List.of("pistol","shotgun","smg","rocket_launcher","ammo")){
                String usage=config.getString("recipes."+id+".usage","");
                if(usage.contains("ans munitions")||usage.startsWith("10 roquettes")||usage.startsWith("Petit lot"))
                    config.set("recipes."+id+".usage",defaults.getString("recipes."+id+".usage"));
            }
            if(config.getInt("recipes.ammo.result.amount",8)==8)config.set("recipes.ammo.result.amount",12);
            for(String id:List.of("walker","pursuer")){
                String path="archetypes."+id+".appearances";
                if(!config.isSet(path))continue;
                List<String> looks=new ArrayList<>(config.getStringList(path));
                for(String look:List.of("engineer","scientist","guard","explorer"))if(!looks.contains(look))looks.add(look);
                config.set(path,looks);
            }
            for(String sector:List.of("residential","downtown","industrial","medical","outskirts","countryside","lab")){
                String path="sectors."+sector+".mix.smiler";
                if(!config.isSet(path)&&defaults.isSet(path))config.set(path,defaults.getDouble(path));
            }
        }
        if (version < 9) {
            if (config.getInt("death.bag-lifetime-seconds", 300) == 300) config.set("death.bag-lifetime-seconds", 600);
            if (config.getDouble("perception.investigate-seconds", 20) == 20) config.set("perception.investigate-seconds", 30);
        }
        if (version < 10) {
            if (!config.isSet("economy")) copy(config, defaults, "economy");
        }
        if (version < 11) {
            if (config.getInt("search.refill-minutes", 30) == 30) config.set("search.refill-minutes", 60);
            for (String place : List.of("house", "shop", "supermarket", "pharmacy", "hospital", "police", "garage", "warehouse", "gas_station",
                    "farm", "lab", "military", "armory", "airdrop")) {
                String path = "places." + place + ".loot";
                if (!config.isList(path) || !defaults.isList(path)) continue;
                List<Map<?, ?>> loot = new ArrayList<>(config.getMapList(path));
                for (String item : List.of("apocalypse:cash", "apocalypse:arsenal_fragment", "apocalypse:outfit_patrol", "apocalypse:outfit_handler",
                        "apocalypse:outfit_scout", "apocalypse:outfit_rescuer")) {
                    if (loot.stream().anyMatch(old -> item.equals(old.get("item")))) continue;
                    for (Map<?, ?> entry : defaults.getMapList(path)) if (item.equals(entry.get("item"))) loot.add(entry);
                }
                config.set(path, loot);
            }
            if (config.isList("places.cache.loot")) {
                List<Map<?, ?>> cache = new ArrayList<>(config.getMapList("places.cache.loot"));
                cache.removeIf(entry -> "minecraft:golden_apple".equals(entry.get("item")));
                config.set("places.cache.loot", cache);
            }
        }
        if (version < 12) {
            if (!config.isSet("recipes.repair_kit")) copy(config, defaults, "recipes.repair_kit");
            String usage = "recipes.jerrycan.usage";
            if ("Accroupi + clic droit sur une voiture pour siphonner, clic droit pour faire le plein.".equals(config.getString(usage)))
                config.set(usage, defaults.getString(usage));
            for (String place : List.of("garage", "gas_station")) {
                String path = "places." + place + ".loot";
                if (!config.isSet(path)) continue;
                List<Map<?, ?>> loot = new ArrayList<>(config.getMapList(path));
                if (loot.stream().anyMatch(entry -> "apocalypse:repair_kit".equals(entry.get("item")))) continue;
                for (Map<?, ?> entry : defaults.getMapList(path))
                    if ("apocalypse:repair_kit".equals(entry.get("item"))) loot.add(entry);
                config.set(path, loot);
            }
        }
        if (version < 13) {
            for (String id : List.of("sonic_decoy", "smoke_flare", "snare")) {
                String path = "recipes." + id;
                if (!config.isSet(path)) copy(config, defaults, path);
            }
        }
        if (version < 14) {
            for (String id : List.of("generator", "fortify_kit", "power_kit", "vault_kit")) {
                String path = "recipes." + id;
                if (!config.isSet(path)) copy(config, defaults, path);
            }
        }
        if (version < 15) {
            for (String id : List.of("jetpack_turbine", "jetpack")) {
                String path = "recipes." + id;
                if (!config.isSet(path)) copy(config, defaults, path);
            }
        }
        if (version < 16) for (String id : List.of("kitchen", "bathroom", "bedroom", "cellar", "survivor", "firestation", "hardware",
                "triage", "patrol", "quarantine", "reserve", "market", "motorpool")) {
            String path = "places." + id;
            if (!config.isSet(path)) copy(config, defaults, path);
        }
        if (version < 17) waterSupplies(config, defaults);
        if (version < 18) for (String id : List.of("cafe", "bar", "salon", "repair_shop", "clothing", "restaurant",
                "school", "town_hall", "bank", "church", "stockpile")) {
            String path = "places." + id;
            if (!config.isSet(path)) copy(config, defaults, path);
        }
        if (version < 19) localStock(config, defaults);
        if (version < 20) addLoot(config, defaults, VERSION_20_ITEMS);
        // Only replace the former default. Missing entries already inherit the bundled damage.
        if (version < 21) for (String id : List.of(ApocalypseConfig.INFECTED_WOLF, ApocalypseConfig.INFECTED_BLACK_WOLF)) {
            String path = "archetypes." + id + ".damage";
            if (config.isSet(path) && config.getDouble(path) == 4.0) config.set(path, defaults.getDouble(path));
        }
        if (version < 22) {
            for (String id : defaults.getConfigurationSection("recipes").getKeys(false)) {
                String path = "recipes." + id;
                if (id.startsWith("construction_") && !config.isSet(path)) copy(config, defaults, path);
            }
            addLoot(config, defaults, VERSION_22_ITEMS);
        }
        if (version < 23) for (String id : List.of("bar", "restaurant")) refreshments(config, defaults, id);
        if (version < 24) for (String id : List.of("clothing", "bedroom", "patrol")) addLoot(config, defaults, VERSION_24_ITEMS, id);
        if (version < 25) {
            // Migrate only the previous player presets. Do not truncate invalid values or retune custom durations.
            String duration = "infection.duration-seconds";
            double seconds = config.getDouble(duration, 0);
            if (seconds == 45 || seconds == 60 || seconds == 120) config.set(duration, (int) seconds * 3);
        }
        if (version < 26) residentialWater(config, defaults);
        if (version < 27) for (String id : List.of("laser_turret", "laser_turret_gold")) {
            String path = "recipes." + id;
            if (!config.isSet(path)) copy(config, defaults, path);
        }
        if (version < 28) {
            for (String id : List.of("hunting", "library", "greenhouse", "factory", "raider_camp", "bunker")) {
                String path = "places." + id;
                if (!config.isSet(path)) copy(config, defaults, path);
            }
            extendStandardStock(config, defaults, "firestation", Set.of("apocalypse:fire_axe", "apocalypse:bandage"));
            extendStandardStock(config, defaults, "restaurant", Set.of("apocalypse:blade"));
            extendStandardStock(config, defaults, "lab", Set.of("apocalypse:stimulant"));
        }
        // Only replace the instructions shipped with the previous controls.
        if (version < 29) Map.of(
                "pistol", "Clic droit pour tirer, F pour recharger avec des balles. Répare avant la fin de la barre d’usure.",
                "shotgun", "Fusil à pompe, gerbe de 8 plombs à courte portée. Une balle par tir, 96 tirs avant réparation.",
                "smg", "Maintiens le clic droit pour tirer en automatique. Une balle par tir.",
                "rocket_launcher", "Trouvé chargé de 5 à 20 roquettes, rechargeable. Explosion de 6 blocs, sans dégât aux constructions.").forEach((id, previous) -> {
            String path = "recipes." + id + ".usage";
            if (previous.equals(config.getString(path))) config.set(path, defaults.getString(path));
        });
        if (version < 30 && !config.isSet("archetypes.resonant")) copy(config, defaults, "archetypes.resonant");
        if (version < 31) clothing(config, defaults);
        String cap = "archetypes.resonant.max-alive";
        if (config.isSet(cap) && config.getInt(cap) == 1) config.set(cap, 0);
        for (String id : List.of("laser_red","sentry_bullet","sentry_rocket")) {
            String path="recipes."+id;
            if(!config.isSet(path)) copy(config,defaults,path);
        }
        if (config.getInt("cold-front.duration-minutes") == 3) config.set("cold-front.duration-minutes", 8);
        config.set("death.bag-lifetime-seconds", 600);
        config.set("survival-content-version", 36);
        return true;
    }

    private static void clothing(YamlConfiguration config, YamlConfiguration defaults) {
        if (!config.isSet("places.clothing")) return;
        String loot = "places.clothing.loot", specialties = "places.clothing.specialties";
        String min = "places.clothing.rolls-min", max = "places.clothing.rolls-max";
        boolean standard = (!config.isSet(loot) || CLOTHING_V30.equals(config.get(loot)))
                && (!config.isSet(specialties) || CLOTHING_SPECIALTIES_V30.equals(config.get(specialties)));
        if (standard) {
            config.set(loot, defaults.getMapList(loot));
            config.set(specialties, defaults.getStringList(specialties));
        } else {
            // A custom guarantee may depend on an outfit no longer available on the free shelf.
            if (!config.isSet(loot)) config.set(loot, CLOTHING_V30);
            if (!config.isSet(specialties)) config.set(specialties, CLOTHING_SPECIALTIES_V30);
        }
        if (standard && config.get(min, 2).equals(2) && config.get(max, 4).equals(4)) {
            config.set(min, defaults.getInt(min));
            config.set(max, defaults.getInt(max));
        } else {
            // A partial override such as rolls-max: 3 must not inherit the new minimum of five.
            if (!config.isSet(min)) config.set(min, 2);
            if (!config.isSet(max)) config.set(max, 4);
        }
    }

    /** Update only a verbatim copy of the previous stock. Custom weights, removals and order stay intact. */
    private static void extendStandardStock(YamlConfiguration config, YamlConfiguration defaults, String id, Set<String> additions) {
        String path = "places." + id + ".loot";
        if (!config.isSet(path)) return;
        var current = defaults.getMapList(path);
        var previous = current.stream().filter(entry -> !additions.contains(entry.get("item"))).toList();
        if (previous.equals(config.getMapList(path))) config.set(path, current);
    }

    /** Empty bottles are new in three tables. Never restore a removed entry or change a custom stack. */
    private static void residentialWater(YamlConfiguration config, YamlConfiguration defaults) {
        String bottle = "minecraft:glass_bottle", water = "apocalypse:water";
        for (String id : List.of("kitchen", "bathroom", "house", "farm")) {
            String path = "places." + id + ".loot";
            if (!config.isSet(path)) continue;
            if (!addLoot(config, defaults, id.equals("house") ? Set.of() : Set.of(bottle), id)) continue;
            var loot = new ArrayList<>(config.getMapList(path));
            var current = defaults.getMapList(path);
            if (id.equals("farm")) replaceStandard(loot, current, water, 1, 1);
            if (id.equals("kitchen") || id.equals("house")) replaceStandard(loot, current, water, 0.5, 1);
            if (id.equals("house")) replaceStandard(loot, current, bottle, 2, 1);
            if (!loot.equals(config.getMapList(path))) config.set(path, loot);
        }
    }

    private static void replaceStandard(List<Map<?, ?>> loot, List<Map<?, ?>> current, String item, Number weight, int amount) {
        var previous = amount == 1 ? Map.of("item", item, "weight", weight)
                : Map.of("item", item, "weight", weight, "amount", amount);
        int index = loot.indexOf(previous);
        if (index >= 0 && loot.stream().filter(entry -> item.equals(entry.get("item"))).count() == 1)
            current.stream().filter(entry -> item.equals(entry.get("item"))).findFirst()
                    .ifPresent(entry -> loot.set(index, entry));
    }

    private static void refreshments(YamlConfiguration config, YamlConfiguration defaults, String id) {
        String path = "places." + id;
        if (!config.isSet(path)) return;
        var additions = new java.util.HashSet<>(List.of("apocalypse:beer", "apocalypse:vodka", "apocalypse:whisky"));
        if (id.equals("bar")) additions.addAll(List.of("minecraft:bread", "minecraft:baked_potato"));
        boolean standard = addLoot(config, defaults, additions, id);
        // A partial override may rely on the old minimum being 2 even when the new one is 5.
        String min = path + ".rolls-min", max = path + ".rolls-max";
        if (standard && config.getInt(min, 2) == 2 && config.getInt(max, 4) == 4) {
            config.set(min, defaults.getInt(min));
            config.set(max, defaults.getInt(max));
        } else {
            if (!config.isSet(min)) config.set(min, 2);
            if (!config.isSet(max)) config.set(max, 4);
        }
        String specialties = path + ".specialties";
        if (standard && id.equals("bar") && (!config.isSet(specialties)
                || config.getStringList(specialties).equals(List.of("apocalypse:alcohol", "minecraft:glass_bottle"))))
            config.set(specialties, defaults.getStringList(specialties));
    }

    private static void localStock(YamlConfiguration config, YamlConfiguration defaults) {
        if (!config.isSet("search.refill-minutes") || config.getInt("search.refill-minutes") == 60)
            config.set("search.refill-minutes", defaults.getInt("search.refill-minutes"));
        // Some earlier cities only inherited the underground stock from the bundled defaults.
        if (!config.isSet("places.sublevel")) copy(config, defaults, "places.sublevel");
        for (String id : defaults.getConfigurationSection("places").getKeys(false)) {
            String path = "places." + id;
            if (!config.isSet(path) || config.isSet(path + ".specialties")) continue;
            var items = config.getMapList(path + ".loot");
            var specialties = id.equals("clothing") ? CLOTHING_SPECIALTIES_V30 : defaults.getStringList(path + ".specialties");
            var typical = specialties.stream()
                    .filter(item -> items.stream().anyMatch(entry -> item.equals(entry.get("item")))).toList();
            if (!typical.isEmpty()) config.set(path + ".specialties", typical);
        }
    }

    /** Keep local weights, amounts and order. A replacement table need not adopt the city's new items. */
    private static void addLoot(YamlConfiguration config, YamlConfiguration defaults, Set<String> additions) {
        for (String id : defaults.getConfigurationSection("places").getKeys(false))
            addLoot(config, defaults, additions, id);
    }

    /** Return false when a replacement table should retain its own roll count and specialties too. */
    private static boolean addLoot(YamlConfiguration config, YamlConfiguration defaults, Set<String> additions, String id) {
        String path = "places." + id + ".loot";
        if (!config.isSet(path)) return true;
        var reference = defaults.getMapList(path);
        var loot = new ArrayList<>(config.getMapList(path));
        var present = new java.util.HashSet<>();
        loot.forEach(entry -> present.add(entry.get("item")));
        // Compare against the original stock, even when upgrading across multiple releases.
        var original = (id.equals("clothing") ? CLOTHING_V30 : reference).stream().map(entry -> entry.get("item"))
                .filter(item -> !VERSION_20_ITEMS.contains(item) && !VERSION_22_ITEMS.contains(item)
                        && !VERSION_24_ITEMS.contains(item) && !additions.contains(item)).toList();
        if (original.isEmpty() || original.stream().filter(present::contains).count() * 2 < original.size()) return false;
        int before = loot.size();
        for (var entry : reference) {
            Object item = entry.get("item");
            if (additions.contains(item) && present.add(item)) loot.add(entry);
        }
        if (loot.size() > before) config.set(path, loot);
        return true;
    }

    /** Only replace the previous reference bottle, never a custom weight, stack or removed entry. */
    private static void waterSupplies(YamlConfiguration config, YamlConfiguration defaults) {
        for (String place : List.of("kitchen", "survivor", "market", "house", "shop", "supermarket", "police",
                "warehouse", "gas_station", "farm", "military", "armory", "airdrop", "bedroom")) {
            String path = "places." + place + ".loot";
            if (!config.isSet(path)) continue;
            var loot = new ArrayList<>(config.getMapList(path));
            var current = defaults.getMapList(path);
            int weight = switch (place) {
                case "kitchen", "supermarket" -> 10;
                case "survivor" -> 8;
                case "market" -> 11;
                case "house", "gas_station" -> 7;
                case "shop" -> 6;
                case "police", "warehouse" -> 3;
                case "farm", "armory" -> 4;
                case "military" -> 5;
                case "airdrop" -> 14;
                default -> 0;
            };
            int amount = switch (place) {
                case "supermarket", "armory" -> 2;
                case "airdrop" -> 3;
                default -> 1;
            };
            replaceStandard(loot, current, "apocalypse:water", weight, amount);
            // Only untouched room tables gain bills. Keep local substitutes and their relative odds.
            var withoutCash = current.stream().filter(e -> !"apocalypse:cash".equals(e.get("item"))).toList();
            if ((place.equals("bedroom") || place.equals("market"))
                    && (loot.equals(withoutCash) || loot.equals(withoutCash.stream()
                            .filter(e -> !VERSION_20_ITEMS.contains(e.get("item"))
                                    && !VERSION_24_ITEMS.contains(e.get("item"))).toList())))
                config.set(path, current);
            else if (!loot.equals(config.getMapList(path))) config.set(path, loot);
        }
    }

    private static void copy(YamlConfiguration target,YamlConfiguration defaults,String path){
        if(!defaults.isConfigurationSection(path))return;
        defaults.getConfigurationSection(path).getValues(true).forEach((key,value)->{
            if(!(value instanceof ConfigurationSection))target.set(path+"."+key,value);
        });
    }
}
