package org.duckcatmine.apocalypse.items;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.AttackRange;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.Weapon;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.loot.LootTable;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.duckcatmine.apocalypse.survival.JetpackService;

/**
 * Scenario items are authenticated by a persistent data key, never by their name.
 * They all use an inert base material; their look comes from vanilla item models.
 */
public final class ItemRegistry {
    public static final String NAMESPACE = "apocalypse";
    public static final String ANTIDOTE = "antidote";
    public static final String BANDAGE = "bandage";
    public static final String NOTE = "note";

    /** Documents found in Ground Zero: story and hints, never game rules that the code does not apply. */
    private static final List<List<String>> NOTES = List.of(
            List.of("Journal, jour 3", "Ils ne dorment pas. Ils écoutent.", "Le moindre bruit les rameute.", "Je ne cours plus, je marche accroupi."),
            List.of("Consigne NEXUS-13", "Une morsure peut suffire.", "Vérifie le délai avec /apoc infection.", "Termine l’antidote avant 100 %."),
            List.of("Message griffonné", "Le laboratoire est au nord-est,", "au bout de la route de terre.", "N'y va pas seul."),
            List.of("Liste de courses", "Pain, piles, ruban adhésif,", "alcool à 90°…", "Tout est parti en deux heures."),
            List.of("Rapport de police", "Armurerie forcée, barreaux sciés.", "Il reste peut-être des douilles", "dans les caisses du fond."),
            List.of("Note d'infirmière", "Le stock de l'hôpital est au fond", "du rez-de-chaussée, aile arrière.", "Ne traîne pas dans les couloirs."),
            List.of("Carte postale", "Bisous de Ground Zero !", "Il fait beau, les rues sont calmes.", "(cachet du 2 juin)"),
            List.of("Avis d'évacuation", "Évacuation annulée. La place est tombée.", "Barrages militaires sur les quatre", "routes de sortie de la ville."),
            List.of("Fiche d'atelier", "Ressorts et ruban : les garages.", "Pièces d'arme : police et barrages.", "Douilles : armureries."),
            List.of("Dossier NEXUS, page 12", "Sujet 7 : croissance anormale.", "Masse supérieure à 200 kg.", "Confinement perdu."),
            List.of("Mot d'enfant", "Papa a dit de pas ouvrir la porte.", "Dehors, quelqu'un court très vite", "et puis il s'arrête pour souffler."),
            List.of("Note du gardien", "Le grand costaud encaisse tout.", "Il est lent, très lent :", "frappe à plusieurs ou fais le tour."));

    private record Definition(String name, NamedTextColor color, Material base, String model, int maxStack, List<String> lore) {
        Definition(String name, NamedTextColor color, String model, int maxStack, List<String> lore) {
            this(name, color, Material.PAPER, model, maxStack, lore);
        }
    }

    public static final String PISTOL = "pistol";
    public static final String CITY_MAP = "city_map";
    public static final String SHOTGUN = "shotgun", SMG = "smg", RADAR = "radar";
    public static final String ROCKET_LAUNCHER="rocket_launcher";
    public static final Set<String> GUNS = Set.of(PISTOL, SHOTGUN, SMG,ROCKET_LAUNCHER, "carbine", "marksman");
    public static final String AMMO = "ammo", ROCKET = "rocket";
    public static final String DECOY = "decoy";
    public static final String SONIC_DECOY = "sonic_decoy";
    public static final String SMOKE_FLARE = "smoke_flare";
    public static final String SNARE = "snare";
    public static final String WORKSHOP = "workshop";
    public static final String BUILD_HAMMER = "build_hammer";
    public static final String TAPE_MEASURE = "tape_measure";
    public static final String TOOL_BELT = "tool_belt";
    public static final String SILENT_BOOTS = "silent_boots";
    public static final String MEDICAL_STATION = "medical_station";
    public static final String BARRICADE = "barricade";
    public static final String BARRICADE_REINFORCED = "barricade_reinforced";
    public static final String SPIKE_TRAP = "spike_trap";
    public static final String BEACON = "beacon";
    public static final String GENERATOR = "generator";
    public static final String FORTIFY_KIT = "fortify_kit";
    public static final String POWER_KIT = "power_kit";
    public static final String VAULT_KIT = "vault_kit";
    public static final String AUTO_TURRET = "auto_turret";
    public static final String LASER_TURRET = "laser_turret", LASER_TURRET_GOLD = "laser_turret_gold";
    public static final Set<String> TURRETS = Set.of(AUTO_TURRET, LASER_TURRET, "laser_red", "sentry_rocket", "sentry_bullet", LASER_TURRET_GOLD);
    public static final String TREASURE_FRAGMENT = "treasure_fragment", TREASURE_MAP = "treasure_map",
            ARSENAL_FRAGMENT = "arsenal_fragment", ARSENAL_MAP = "arsenal_map";
    public static final String PIPE_BOMB = "pipe_bomb";
    public static final String MOLOTOV = "molotov";
    public static final String BOW = "bow";
    public static final String ARROW = "arrow";
    public static final String JERRYCAN = "jerrycan";
    public static final String RADIO = "radio";
    public static final String STIMULANT = "stimulant";
    public static final String CROWBAR = "crowbar";
    public static final String REPAIR_KIT = "repair_kit";
    public static final String MACABRE_VEIL = "macabre_veil";
    public static final String JETPACK_TURBINE = "jetpack_turbine";
    public static final String WATER = "water", ALARM_CLOCK = "alarm_clock", TIMER = "timer", CASH = "cash", RATION = "ration";
    public static final int DRUNK_TICKS = 60 * 20;
    public static final String BEER = "beer", VODKA = "vodka", WHISKY = "whisky";
    private static final Map<String, Integer> DRINK_COLORS = Map.of(BEER, 0xF5B532, VODKA, 0xD5F6FF, WHISKY, 0xAA4A12);
    /** Worn on the chest: each gives one numbered bonus that exists only while it is worn. */
    public static final String OUTFIT_PATROL = "outfit_patrol", OUTFIT_HANDLER = "outfit_handler", OUTFIT_SCOUT = "outfit_scout", OUTFIT_RESCUER = "outfit_rescuer";
    public static final Set<String> OUTFITS = Set.of(OUTFIT_PATROL, OUTFIT_HANDLER, OUTFIT_SCOUT, OUTFIT_RESCUER);
    /** Items that become a tracked block when placed (station, defence or claim). */
    public static final Set<String> PLACEABLE = Set.of(WORKSHOP, MEDICAL_STATION, BARRICADE, BARRICADE_REINFORCED, SPIKE_TRAP, BEACON, AUTO_TURRET,
            LASER_TURRET, "laser_red", "sentry_rocket", "sentry_bullet", LASER_TURRET_GOLD, GENERATOR);

    private final Keys keys;
    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final Map<Skill, ItemLore> manualLore = new EnumMap<>(Skill.class);
    private final ItemLore redeemedLore = ItemLore.lore(List.of(Component.text(
            "Déjà lu. Cet exemplaire ne donne plus de bonus.", NamedTextColor.GRAY)
            .decoration(TextDecoration.ITALIC, false)));
    private volatile ApocalypseConfig config;
    private java.util.function.Consumer<ItemStack> radarConfigurer = item -> {};
    public void radarConfigurer(java.util.function.Consumer<ItemStack> configure) { radarConfigurer = configure; }

    public ItemRegistry(Keys keys, ApocalypseConfig config) {
        this.keys = keys;
        for (Skill skill : Skill.values()) {
            definitions.put(skill.manualId(), new Definition(skill.manualName(), NamedTextColor.LIGHT_PURPLE,
                    "minecraft:enchanted_book", 1, List.of("Actif dans l’inventaire, les sacs à dos ou en main secondaire.",
                    "Chaque exemplaire ajoute un rang, même au maximum.",
                    "Si tu le déposes, tu perds son bonus.")));
        }
        for (Skill skill:Skill.values()) for(int i=1;i<=8;i++) {
            var original=definitions.get(skill.manualId());
            definitions.put(skill.manualId()+"_vol"+i,new Definition(skill.manualName()+" · "+Expedition.VOLUMES.get(i-1),
                    original.color(),original.model(),1,original.lore()));
        }
        for(int i=0;i<Expedition.SUITS.size();i++) for(int k=0;k<4;k++) {
            definitions.put(Expedition.id(i,k),new Definition(Expedition.SUITS.get(i)+" · "+Expedition.PARTS.get(k),
                    NamedTextColor.AQUA,Expedition.ARMOR.get(k),null,1,
                    List.of("Tenue complète · "+Expedition.POWERS.get(i%6),SuitTrait.of(i).label,"Série "+(1+i/6)+" / 5")));
        }
        definitions.put("thermal",new Definition("Visière thermique",NamedTextColor.GOLD,Material.CHAINMAIL_HELMET,null,1,
                List.of("IR · 24 infectés derrière les murs à 64 m.", "Cycle de secteur · 18 s de vision, 6 s de recharge.", "Blanc ≤ 12 m · jaune ≤ 32 m · rouge au-delà.")));
        definitions.put("parachute",new Definition("Parachute de secours",NamedTextColor.AQUA,"minecraft:phantom_membrane",1,
                List.of("Automatique après 2,5 blocs de chute.", "Inventaire ou sac d’expédition porté.",
                        "Usure : 1 à l’ouverture puis 1 tous les 10 blocs.")));
        definitions.put("backpack",new Definition("Sac d’expédition",NamedTextColor.GOLD,"minecraft:bundle",1,
                List.of("En main · clic droit pour ouvrir","2 × 36 cases · Maj + clic droit pour changer",
                        "Chaque sac réduit de 20 % la vitesse restante, même vide.")));
        definitions.put("cart",new Definition("Chariot de collecte",NamedTextColor.GOLD,"minecraft:chest_minecart",1,
                List.of("216 places · clic droit pour ouvrir","Accroupi pour changer de compartiment")));
        definitions.put("bunker_plan",new Definition("Carte · dépôts de la Garde",NamedTextColor.AQUA,"minecraft:map",1,
                List.of("Bastion Nord   −1776 / −1680","Bastion Sud   1584 / 1296","Accès souterrain entre les rayons")));
        definitions.put("carbine",new Definition("Carabine Aube",NamedTextColor.GOLD,"minecraft:crossbow",1,
                List.of("Clic gauche · 9 dégâts · 92 m", "F pour recharger avec des balles")));
        definitions.put("marksman",new Definition("Fusil de précision Atlas",NamedTextColor.GOLD,"minecraft:crossbow",1,
                List.of("Clic gauche · 18 dégâts · 140 m", "F pour recharger avec des balles")));
        reload(config);
        definitions.put(ANTIDOTE, new Definition("Antidote NEXUS", NamedTextColor.GREEN, "minecraft:experience_bottle", 4,
                List.of("Arrête l'infection NEXUS-13 si l'administration", "se termine avant la fin du compte à rebours.",
                        "Maintiens le clic droit. Sans effet si tu n'es pas infecté.")));
        definitions.put("scrap", new Definition("Ferraille", NamedTextColor.WHITE, "minecraft:iron_nugget", 32,
                List.of("Composant de récupération.")));
        definitions.put("cloth", new Definition("Tissu récupéré", NamedTextColor.WHITE, "minecraft:white_carpet", 32,
                List.of("Composant de récupération.")));
        definitions.put("tape", new Definition("Ruban technique", NamedTextColor.WHITE, "minecraft:gray_dye", 16,
                List.of("Composant : fixations et réparations.")));
        definitions.put("spring", new Definition("Ressort", NamedTextColor.WHITE, "minecraft:tripwire_hook", 16,
                List.of("Composant mécanique.")));
        definitions.put("gun_parts", new Definition("Pièces d'arme", NamedTextColor.YELLOW, "minecraft:netherite_scrap", 16,
                List.of("Composant rare : armes de fortune.")));
        definitions.put("casings", new Definition("Douilles", NamedTextColor.WHITE, "minecraft:gold_nugget", 32,
                List.of("Composant : munitions.")));
        definitions.put("propellant", new Definition("Charge propulsive", NamedTextColor.WHITE, "minecraft:gunpowder", 16,
                List.of("Composant : munitions. Objet de jeu abstrait.")));
        definitions.put("alcohol", new Definition("Alcool médical", NamedTextColor.WHITE, "minecraft:honey_bottle", 8,
                List.of("Composant médical : bandages.")));
        List<String> drinks = barLore(false);
        definitions.put(BEER, new Definition("Bière", NamedTextColor.YELLOW, "minecraft:potion", 4, barLore(true)));
        definitions.put(VODKA, new Definition("Vodka", NamedTextColor.AQUA, "minecraft:potion", 4, drinks));
        definitions.put(WHISKY, new Definition("Whisky", NamedTextColor.GOLD, "minecraft:potion", 4, drinks));
        definitions.put("syringe", new Definition("Seringue", NamedTextColor.AQUA, "minecraft:end_rod", 8,
                List.of("Composant médical : antidote.")));
        definitions.put("serum", new Definition("Sérum NEXUS scellé", NamedTextColor.LIGHT_PURPLE, "minecraft:dragon_breath", 4,
                List.of("Composant rare : antidote.", "Hôpital et laboratoire.")));
        definitions.put("inhibitor", new Definition("Inhibiteur", NamedTextColor.LIGHT_PURPLE, "minecraft:prismarine_crystals", 8,
                List.of("Composant rare : antidote.", "Hôpital et laboratoire.")));
        definitions.put(RADIO, new Definition("Radio de patrouille", NamedTextColor.AQUA, "minecraft:compass", 1,
                List.of("Clic droit · écouter les enregistrements", "et reprendre la piste des survivants.")));
        definitions.put(STIMULANT, new Definition("Adrénaline", NamedTextColor.AQUA, "minecraft:ghast_tear", 4,
                List.of("Injection · vitesse accrue pendant 20 secondes.", "Ne soigne pas l’infection.")));
        definitions.put(CROWBAR, new Definition("Pied-de-biche", NamedTextColor.YELLOW, "minecraft:iron_hoe", 1,
                List.of("Clic droit sur une porte blindée du commissariat", "ou de l’hôpital. Le bruit attire les infectés.")));
        definitions.put(BANDAGE, new Definition("Bandage", NamedTextColor.GREEN, "minecraft:paper", 16,
                List.of("Rend 2 cœurs. Maintiens le clic droit.", "Ne soigne pas une morsure.")));
        definitions.put(NOTE, new Definition("Note", NamedTextColor.GOLD, "minecraft:writable_book", 1, List.of()));
        definitions.put("club", new Definition("Massue improvisée", NamedTextColor.WHITE, "minecraft:wooden_shovel", 1,
                List.of("Arme de mêlée bon marché, portée courte.")));
        definitions.put("blade", new Definition("Lame de récupération", NamedTextColor.WHITE, "minecraft:stone_sword", 1,
                List.of("Rapide mais fragile.")));
        definitions.put("spear", new Definition("Lance courte", NamedTextColor.WHITE, "minecraft:stone_spear", 1,
                List.of("Frappe de plus loin, cadence réduite.")));
        definitions.put("heavy_club", new Definition("Massue renforcée", NamedTextColor.YELLOW, "minecraft:mace", 1,
                List.of("Lourde : frappe fort et repousse.")));
        definitions.put(PISTOL, new Definition("Pistolet de fortune", NamedTextColor.GOLD, "minecraft:crossbow", 1,
                List.of("Clic gauche pour tirer · F pour recharger", "Répare à l’atelier avant de casser. Les tirs attirent les infectés.")));
        definitions.put(SHOTGUN, new Definition("Fusil à pompe", NamedTextColor.GOLD, "minecraft:crossbow", 1,
                List.of("Clic gauche · 8 plombs à courte portée", "Une balle par tir · F : recharger · réparable à l'atelier.")));
        definitions.put(SMG, new Definition("Mitraillette", NamedTextColor.GOLD, "minecraft:crossbow", 1,
                List.of("Clic gauche · 1 balle. Clic droit maintenu · tir automatique.", "Une balle par tir · F : recharger · réparable à l'atelier.")));
        definitions.put(ROCKET_LAUNCHER,new Definition("Lance-roquettes",NamedTextColor.LIGHT_PURPLE,"minecraft:crossbow",1,
                List.of("Clic gauche · 1 roquette à longue portée","F : recharger avec tes roquettes (20 au plus).","Explosion puissante sur 6 blocs · attention à la proximité !","Attention aux façades et aux barricades.")));
        definitions.put(CITY_MAP, new Definition("Plan de la ville", NamedTextColor.YELLOW, Material.FILLED_MAP, null, 1,
                List.of("En main · nord en haut · point rouge = toi", "Clic droit · quartier, ville, métro, région",
                        "Accroupi + clic droit · filtrer les lieux", "Clic gauche · viser un lieu ou annuler",
                        "Clic droit · guider vers le viseur", "H soins · $ boutiques · F vivres · E essence",
                        "M métro · X express · P police · A armurerie")));
        definitions.put(RADAR, new Definition("GPS de survie", NamedTextColor.AQUA, Material.FILLED_MAP, null, 1,
                List.of("Nord en haut · orange lit · bleu survivants", "Points rouges · infectés en vue",
                        "/apoc gps · destinations · /apoc gps zoom")));
        definitions.put(AMMO, new Definition("Balles", NamedTextColor.WHITE, "minecraft:copper_nugget", 64,
                List.of("Balles universelles · pistolet, pompe, mitraillette,","carabine Aube et fusil Atlas.", "Arme en main, F pour recharger.")));
        definitions.put(ROCKET, new Definition("Roquette", NamedTextColor.LIGHT_PURPLE, "minecraft:firework_rocket", 16,
                List.of("Pour le lance-roquettes.", "Arme en main, F pour recharger.")));
        definitions.put(DECOY, new Definition("Leurre de poche", NamedTextColor.AQUA, Material.SNOWBALL, "minecraft:note_block", 8,
                List.of("À lancer (clic droit) : sonne quelques secondes", "et attire les infectés vers lui.")));
        definitions.put(SONIC_DECOY, new Definition("Leurre sonore", NamedTextColor.YELLOW, Material.SNOWBALL, "minecraft:bell", 4,
                List.of("Clic droit pour lancer. Sonne pendant 12 s.",
                        "Attire les Errants, les Sprinteurs et même", "le Némésis à 96 blocs à la ronde.")));
        definitions.put(SMOKE_FLARE, new Definition("Fumigène lumineux", NamedTextColor.AQUA, Material.SNOWBALL, "minecraft:soul_lantern", 4,
                List.of("Clic droit pour lancer une balise lumineuse.",
                        "La brume coupe la vue des infectés sur 8 blocs", "pendant 12 s et étourdit les Souriants.")));
        definitions.put(SNARE, new Definition("Fil-piège", NamedTextColor.LIGHT_PURPLE, Material.SNOWBALL, "minecraft:cobweb", 4,
                List.of("Clic droit pour lancer à l'entrée d'une pièce.",
                        "Le fil magique ralentit un infecté et prévient", "ton équipe. Un seul passage, 90 s au maximum.")));
        definitions.put(BUILD_HAMMER, new Definition("Marteau de chantier", NamedTextColor.GOLD, "minecraft:mace", 1,
                List.of("Clic droit sur une fissure pour réparer.", "Prélève les matériaux dans ton sac.")));
        definitions.put(TAPE_MEASURE, new Definition("Mètre ruban", NamedTextColor.YELLOW, "minecraft:lead", 1,
                List.of("Clic droit sur deux coins opposés.", "Accroupi + clic droit pour annuler.")));
        definitions.put(TOOL_BELT, new Definition("Ceinture de chantier", NamedTextColor.AQUA, "minecraft:orange_bundle", 1,
                List.of("En main secondaire, remplace la pile", "de blocs épuisée par une pile identique", "du sac, hors barre rapide.")));
        definitions.put(WORKSHOP, new Definition("Atelier mécanique", NamedTextColor.AQUA, Material.SMITHING_TABLE, null, 1,
                List.of("À poser : armes à feu, munitions, barricades renforcées,", "leurres et réparations.")));
        definitions.put(MEDICAL_STATION, new Definition("Poste médical", NamedTextColor.AQUA, Material.BREWING_STAND, null, 1,
                List.of("À poser : bandages et antidote NEXUS.")));
        definitions.put(BARRICADE, new Definition("Barricade légère", NamedTextColor.WHITE, Material.DARK_OAK_FENCE, null, 16,
                List.of("Retarde les infectés ; ils finissent par la casser.")));
        definitions.put(BARRICADE_REINFORCED, new Definition("Barricade renforcée", NamedTextColor.YELLOW,
                Material.WAXED_WEATHERED_COPPER_GRATE, null, 16, List.of("Résiste longtemps aux coups des infectés.")));
        definitions.put(SPIKE_TRAP, new Definition("Piège à pointes", NamedTextColor.WHITE, Material.POINTED_DRIPSTONE, null, 8,
                List.of("Blesse les infectés qui marchent dessus.", "Charges limitées.")));
        definitions.put(AUTO_TURRET, new Definition("Mini-arbalète automatique", NamedTextColor.AQUA, Material.DISPENSER, "minecraft:crossbow", 1,
                List.of("À poser sur un sol solide.", "Infectés à 8 blocs · un tir / 1,25 s · sans munitions.",
                        "Clic droit main vide : activer / mettre en pause.", "Casse-la pour la récupérer (propriétaire ou équipe).")));
        definitions.put("laser_red", new Definition("Hélios · laser rouge", NamedTextColor.GOLD, Material.WAXED_COPPER_BLOCK, null, 1,
                List.of("Sol plat · portée 20 m · tirs illimités","Main vide pour suspendre ou reprendre.")));
        definitions.put("sentry_rocket", new Definition("Orage · roquettes", NamedTextColor.GOLD, Material.NETHERITE_BLOCK, null, 1,
                List.of("Sol plat · portée 20 m · tirs illimités","Main vide pour suspendre ou reprendre.")));
        definitions.put("sentry_bullet", new Definition("Vigile · balles", NamedTextColor.GOLD, Material.RAW_IRON_BLOCK, null, 1,
                List.of("Sol plat · portée 20 m · tirs illimités","Main vide pour suspendre ou reprendre.")));
        definitions.put(LASER_TURRET, new Definition("Canon laser blanc · Aurore", NamedTextColor.WHITE, Material.IRON_BLOCK, null, 1,
                List.of("Portée de 20 blocs · 1 tir toutes les 2 s.",
                        "30 impacts pour abattre un Némésis.",
                        "Tirs illimités · Clic droit main vide pour la pause.",
                        "Améliore-le en Pulsar à l’atelier mécanique.")));
        definitions.put(LASER_TURRET_GOLD, new Definition("Canon laser violet · Pulsar", NamedTextColor.LIGHT_PURPLE, Material.GOLD_BLOCK, null, 1,
                List.of("Portée de 20 blocs · 1 tir par seconde.",
                        "20 impacts pour abattre un Némésis.",
                        "Tirs illimités · Clic droit main vide pour la pause.",
                        "L’amélioration consomme un canon Aurore.")));
        definitions.put(TREASURE_FRAGMENT, new Definition("Fragment de carte au trésor", NamedTextColor.GOLD, "minecraft:map", 16,
                List.of("Trois fragments forment une carte.", "Clic droit pour les assembler.")));
        definitions.put(TREASURE_MAP, new Definition("Carte au trésor", NamedTextColor.GOLD, "minecraft:filled_map", 1,
                List.of("Tiens-la en main : direction et distance de la cache.", "Une cache de défense t'y attend.")));
        definitions.put(BEACON, new Definition("Balise de base", NamedTextColor.AQUA, Material.LODESTONE, null, 1,
                List.of("Revendique ta base (rayon 12) pour toi et ton équipe.", "Pas de siège quand vous êtes tous absents.")));
        definitions.put(GENERATOR, new Definition("Générateur de bâtiment", NamedTextColor.GOLD,
                Material.BARREL, "minecraft:blast_furnace", 1,
                List.of("Pose-le dans un bâtiment libre", "pour le revendiquer avec ton équipe.",
                        "Clic droit avec un jerrican pour faire le plein.", "1 L dure 2 min. Capacité de 20 L.",
                        "En marche, il éclaire le bâtiment et empêche", "les apparitions à l’intérieur. Son bruit attire les Errants.")));
        definitions.put(FORTIFY_KIT, new Definition("Kit de barricadage (I)", NamedTextColor.YELLOW, "minecraft:oak_trapdoor", 1,
                List.of("Clic droit sur le générateur pour barricader", "les fenêtres du bâtiment.")));
        definitions.put(POWER_KIT, new Definition("Kit d’atelier (II)", NamedTextColor.AQUA, "minecraft:copper_bulb", 1,
                List.of("Clic droit sur le générateur de niveau I", "pour renforcer l’éclairage et installer l’atelier.",
                        "Maj + clic droit à main vide pour y accéder.")));
        definitions.put(VAULT_KIT, new Definition("Kit de coffre fortifié (III)", NamedTextColor.LIGHT_PURPLE, "minecraft:trial_key", 1,
                List.of("Clic droit sur le générateur de niveau II", "pour ajouter le coffre de ton équipe.",
                        "Clic droit à main vide pour l’ouvrir.")));
        definitions.put(PIPE_BOMB, new Definition("Bombe artisanale", NamedTextColor.RED, Material.SNOWBALL, "minecraft:tnt", 4,
                List.of("À lancer (clic droit) : explose 3,5 s plus tard.", "Blesse tout ce qui est proche, toi compris.",
                        "L'explosion s'entend dans tout le quartier.")));
        definitions.put(MOLOTOV, new Definition("Cocktail Molotov", NamedTextColor.GOLD, Material.SNOWBALL, "minecraft:splash_potion", 4,
                List.of("À lancer (clic droit) : enflamme une zone", "pendant quelques secondes.")));
        definitions.put("fire_axe", new Definition("Hache d'incendie", NamedTextColor.YELLOW, "minecraft:iron_axe", 1,
                List.of("Lourde et lente : frappe très fort.")));
        definitions.put(BOW, new Definition("Arc de fortune", NamedTextColor.WHITE, Material.BOW, null, 1,
                List.of("Silencieux : ne réveille pas le quartier.", "Tire les flèches de ton inventaire ; elles se ramassent.")));
        definitions.put(ARROW, new Definition("Flèche artisanale", NamedTextColor.WHITE, Material.ARROW, null, 32,
                List.of("Pour l'arc de fortune.")));
        definitions.put(JERRYCAN, new Definition("Jerrican", NamedTextColor.RED, "minecraft:bucket", 1,
                List.of("Clic droit sur une pompe pour acheter de l'essence.",
                        "Clic droit sur un générateur ou un véhicule", "pour remplir son réservoir.",
                        "Accroupis-toi pour siphonner un véhicule.")));
        definitions.put(REPAIR_KIT, new Definition("Kit de réparation", NamedTextColor.GOLD, "minecraft:red_shulker_box", 4,
                List.of("Clic droit sur un véhicule à l'arrêt.",
                        "Restaure jusqu'à 50 points d’intégrité du véhicule.", "À usage unique. Sans effet sur les épaves.")));
        definitions.put(WATER, new Definition("Bouteille d'eau", NamedTextColor.AQUA, "minecraft:potion", 8,
                List.of("Maintiens le clic droit pour boire · +50 points d’hydratation.", "Remplis la fiole au robinet pour le même gain.")));
        definitions.put(ALARM_CLOCK, new Definition("Réveil mécanique", NamedTextColor.AQUA, Material.SNOWBALL, "minecraft:clock", 4,
                List.of("À lancer (clic droit) : sonne fort à l'heure réglée.", "Accroupi + clic droit : régler le délai.",
                        "Attire les infectés de tout le quartier ; se ramasse ensuite.")));
        definitions.put(TIMER, new Definition("Minuteur de cuisine", NamedTextColor.AQUA, Material.SNOWBALL, "minecraft:compass", 4,
                List.of("À lancer (clic droit) : tic-tac discret, puis sonnerie.", "Accroupi + clic droit : régler le délai.",
                        "Attire les infectés proches ; se ramasse ensuite.")));
        definitions.put(MACABRE_VEIL, new Definition("Voile macabre", NamedTextColor.DARK_GREEN, "minecraft:rabbit_hide", 4,
                List.of("Clic droit · Camouflage pendant 60 s.", "Reste à plus de 3 blocs des Errants et des Rampants.",
                        "Courir, tirer ou marcher sous la pluie dissipe le voile.")));
        definitions.put(JETPACK_TURBINE, new Definition("Turbine de jetpack", NamedTextColor.AQUA, "minecraft:nautilus_shell", 4,
                List.of("Composant du jetpack à assembler à l’atelier mécanique.", "Consulte tes schémas avec /apoc stats.")));
        definitions.put(JetpackService.ID, new Definition("Jetpack", NamedTextColor.GOLD, Material.LEATHER_CHESTPLATE, "minecraft:elytra", 1,
                List.of("À porter sur le torse. En l'air, maintiens Saut : décollage.", "Les jerricans de ton inventaire alimentent le jetpack.",
                        "La jauge affiche les litres et le temps de poussée restant.",
                        "Très bruyant : tout le quartier l'entend.")));
        definitions.put(ARSENAL_FRAGMENT, new Definition("Fragment de plan d'arsenal", NamedTextColor.AQUA, "minecraft:blue_dye", 16,
                List.of("Trois fragments de la même famille forment un plan d'arsenal.", "Clic droit pour les assembler : une cache d'armes et de munitions.")));
        definitions.put(ARSENAL_MAP, new Definition("Plan d'arsenal", NamedTextColor.AQUA, "minecraft:spyglass", 1,
                List.of("Tenu en main : direction et distance de la cache d'arsenal.", "Elle est pleine d'armes et de munitions.")));
        definitions.put(OUTFIT_PATROL, new Definition("Tenue de patrouille", NamedTextColor.BLUE, Material.LEATHER_CHESTPLATE, null, 1,
                List.of("Treillis de patrouille militaire.", "Porté : +4 points de vie maximum (2 cœurs).")));
        definitions.put(OUTFIT_HANDLER, new Definition("Tenue de manutentionnaire", NamedTextColor.GOLD, Material.LEATHER_CHESTPLATE, null, 1,
                List.of("Gilet de chantier renforcé.", "Porté : +2 dégâts de mêlée (force).")));
        definitions.put(OUTFIT_SCOUT, new Definition("Tenue d'éclaireur", NamedTextColor.DARK_GREEN, Material.LEATHER_CHESTPLATE, null, 1,
                List.of("Veste légère de randonneur.", "Porté : +12 % de vitesse de marche et de sprint.")));
        definitions.put(OUTFIT_RESCUER, new Definition("Tenue de sauveteur", NamedTextColor.RED, Material.LEATHER_CHESTPLATE, null, 1,
                List.of("Combinaison de sauvetage.", "Porté : nage 60 % plus vite, 4 s de souffle en plus.")));
        definitions.put(SILENT_BOOTS, new Definition("Bottes silencieuses", NamedTextColor.AQUA, Material.LEATHER_BOOTS, null, 1,
                List.of("Aux pieds · Les infectés n’entendent plus ta marche.",
                        "Reste hors de vue. Le sprint reste audible.")));
        for (SpeedBoots boots : SpeedBoots.values()) {
            definitions.put(boots.id(), new Definition("Bottes de rapidité " + boots.name(), boots.color, Material.LEATHER_BOOTS, null, 1,
                    List.of("Aux pieds · +" + boots.percent + " % de vitesse de marche et de sprint.",
                            "Le bonus s’ajoute à l’endurance.", "Les nouvelles paires suivent le niveau de menace.")));
        }
        for (FieldGear gear : FieldGear.values()) {
            definitions.put(gear.id(), new Definition(gear.label, gear.color, gear.material, null, 1, gear.lore));
        }
        definitions.put(CASH, new Definition("Pièce du réseau", NamedTextColor.GOLD, Material.PAPER, "minecraft:gold_nugget", 64,
                List.of("De quoi payer : une ration, quelques litres.", "Range les pièces dans un sac à dos avant de mourir.")));
        definitions.put(RATION, new Definition("Ration de survie", NamedTextColor.GOLD, Material.COOKED_BEEF, null, 8,
                List.of("Une portion scellée sortie d'un distributeur.")));
    }

    public static boolean isMelee(String id) {
        return ApocalypseConfig.WEAPONS.contains(id);
    }

    public void reload(ApocalypseConfig config) {
        this.config = config;
        for (Skill skill : Skill.values()) {
            var lines = new ArrayList<Component>();
            lines.add(Component.text(skill.perRank(config.play().progression()), NamedTextColor.GREEN)
                    .decoration(TextDecoration.ITALIC, false));
            for (String line : definitions.get(skill.manualId()).lore())
                lines.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            manualLore.put(skill, ItemLore.lore(lines));
        }
    }

    public Set<String> ids() {
        return definitions.keySet();
    }

    /** Display name of a scenario item, or null. */
    public String label(String id) {
        Definition definition = definitions.get(id);
        return definition == null ? null : definition.name();
    }

    /** A panel gift creates one stack, just like the console command. */
    public int maxStack(String id) {
        Definition definition = definitions.get(id);
        return definition == null ? 0 : definition.maxStack();
    }

    /** Vanilla visual used by the panel; no ItemStack allocation on each status refresh. */
    public String icon(String id) {
        Definition definition = definitions.get(id);
        return definition == null ? null : definition.model() == null ? definition.base().getKey().toString() : definition.model();
    }

    public ItemStack create(String id, int amount) {
        Definition definition = definitions.get(id);
        if (definition == null) return null;
        ItemStack stack = ItemStack.of(definition.base());
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text(definition.name(), definition.color()));
        if (definition.model() != null) stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(definition.model()));
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, definition.maxStack());
        Skill skill = Skill.fromManual(id);
        if (skill != null) {
            stack.setData(DataComponentTypes.LORE, manualLore.get(skill));
            stack.editPersistentDataContainer(data -> data.set(keys.manualId, PersistentDataType.STRING, UUID.randomUUID().toString()));
        } else {
            applyLore(stack, definition);
        }
        if (NOTE.equals(id)) {
            List<String> note = NOTES.get(ThreadLocalRandom.current().nextInt(NOTES.size()));
            stack.setData(DataComponentTypes.ITEM_NAME, Component.text("Note : " + note.getFirst(), definition.color()));
            List<Component> text = new ArrayList<>();
            for (String line : note.subList(1, note.size())) text.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true));
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(text));
        }
        if (STIMULANT.equals(id)) {
            stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                    .consumeSeconds(1.2f).animation(ItemUseAnimation.BRUSH)
                    .sound(Sound.ITEM_ARMOR_EQUIP_LEATHER).hasConsumeParticles(false)
                    .addEffect(ConsumeEffect.applyStatusEffects(List.of(new PotionEffect(PotionEffectType.SPEED, 400, 0)), 1.0f))
                    .build());
        }
        if (BANDAGE.equals(id)) {
            stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                    .consumeSeconds(1.6f)
                    .animation(ItemUseAnimation.BRUSH)
                    .sound(Sound.ITEM_ARMOR_EQUIP_LEATHER)
                    .hasConsumeParticles(false)
                    .addEffect(ConsumeEffect.applyStatusEffects(List.of(new PotionEffect(PotionEffectType.INSTANT_HEALTH, 1, 0)), 1.0f))
                    .build());
        }
        if (ANTIDOTE.equals(id)) {
            ApocalypseConfig.Infection infection = config.infection();
            stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                    .consumeSeconds(infection.antidoteUseSeconds())
                    .animation(ItemUseAnimation.DRINK)
                    .sound(Sound.ENTITY_GENERIC_DRINK)
                    .hasConsumeParticles(false)
                    .build());
            stack.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects()
                    .canSprint(infection.antidoteAllowSprint())
                    .speedMultiplier(infection.antidoteSpeedMultiplier())
                    .build());
        }
        if (isMelee(id)) melee(stack, config.play().weapons().get(id));
        if (GUNS.contains(id)) {
            GunModels.apply(stack,id);
            stack.setData(DataComponentTypes.MAX_DAMAGE, org.duckcatmine.apocalypse.combat.Gun.of(id, config).durability());
            stack.setData(DataComponentTypes.DAMAGE, 0);
            stack.editPersistentDataContainer(data -> {
                data.set(keys.magazine, PersistentDataType.INTEGER, org.duckcatmine.apocalypse.combat.Ammo.found(id, ThreadLocalRandom.current()));
                data.set(keys.ammoReady, PersistentDataType.BOOLEAN, true);
                data.set(keys.gunId, PersistentDataType.STRING, java.util.UUID.randomUUID().toString());
            });
        }
        if (SMG.equals(id)) {
            stack.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(3600f)
                    .animation(ItemUseAnimation.NONE).sound(Sound.create(Key.key("minecraft:intentionally_empty"), null)).hasConsumeParticles(false).build());
            stack.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects().canSprint(true).speedMultiplier(1f).build());
        }
        if (SPIKE_TRAP.equals(id))
            stack.editPersistentDataContainer(data -> data.set(keys.charges, PersistentDataType.INTEGER, config.play().traps().charges()));
        if (BOW.equals(id)) {
            stack.setData(DataComponentTypes.MAX_DAMAGE, 150);
            stack.setData(DataComponentTypes.DAMAGE, 0);
        }
        if (OUTFITS.contains(id)) outfit(stack, id);
        if ("parachute".equals(id)) {
            stack.setData(DataComponentTypes.MAX_DAMAGE, ParachuteService.LIFE);
            stack.setData(DataComponentTypes.DAMAGE, 0);
        }
        if ("backpack".equals(id)) GunModels.apply(stack,id);
        if(id.startsWith("suit_")) Expedition.dye(stack,Integer.parseInt(id.split("_")[1]));
        if (SILENT_BOOTS.equals(id)) stack.setData(DataComponentTypes.DYED_COLOR,
                io.papermc.paper.datacomponent.item.DyedItemColor.dyedItemColor(Color.fromRGB(0x204441)));
        SpeedBoots boots = SpeedBoots.byId(id);
        if (boots != null) speedBoots(stack, boots);
        FieldGear gear = FieldGear.byId(id);
        if (gear != null) gear.apply(stack);
        Integer tint = DRINK_COLORS.get(id);
        if (WATER.equals(id) || tint != null) {
            var drink = Consumable.consumable().consumeSeconds(1.6f).animation(ItemUseAnimation.DRINK)
                    .sound(Sound.ENTITY_GENERIC_DRINK).hasConsumeParticles(false);
            if (tint != null) {
                // Only tint the bottle. A base water potion would bypass the survival economy.
                stack.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents()
                        .customColor(Color.fromRGB(tint)).build());
                drink.addEffect(ConsumeEffect.applyStatusEffects(List.of(
                        new PotionEffect(PotionEffectType.NAUSEA, DRUNK_TICKS, 0, false, false, true)), 1.0f));
            }
            stack.setData(DataComponentTypes.CONSUMABLE, drink.build());
            stack.setData(DataComponentTypes.USE_REMAINDER, io.papermc.paper.datacomponent.item.UseRemainder.useRemainder(ItemStack.of(Material.GLASS_BOTTLE)));
        }

        stack.editPersistentDataContainer(data -> data.set(keys.item, PersistentDataType.STRING, id));
        if (RADAR.equals(id) || CITY_MAP.equals(id)) radarConfigurer.accept(stack);
        stack.setAmount(Math.max(1, Math.min(amount, definition.maxStack())));
        if (JERRYCAN.equals(id)) setFuel(stack, 0);
        return stack;
    }

    public UUID manualId(ItemStack stack) {
        return Skill.fromManual(idOf(stack)) == null ? null : manualSerial(stack);
    }

    private UUID manualSerial(ItemStack stack) {
        if (stack.getAmount() != 1 || stack.getMaxStackSize() != 1) return null;
        var data = stack.getPersistentDataContainer();
        if (!data.has(keys.manualId, PersistentDataType.STRING)) return null;
        try {
            String raw = data.get(keys.manualId, PersistentDataType.STRING);
            return raw.length() == 36 ? UUID.fromString(raw) : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // Server thread only. Cache identities, never bonuses or mutable ItemStacks. A changed page
    // has different bytes even when another player's backpack occupies the same slot.
    private final Map<ByteBuffer, Map<UUID, Skill>> pocketBooks = new LinkedHashMap<>(128, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<ByteBuffer, Map<UUID, Skill>> entry) {
            return size() > 128;
        }
    };

    public Map<Skill, Integer> carriedManuals(PlayerInventory inventory, Set<String> redeemed) {
        var owner = inventory.getHolder();
        var holder = owner == null ? null : owner.getOpenInventory().getTopInventory().getHolder();
        return carriedManuals(inventory.getStorageContents(), inventory.getItemInOffHand(), redeemed,
                holder instanceof Expedition.Pocket pocket ? pocket : null);
    }

    private Map<Skill, Integer> carriedManuals(ItemStack[] storage, ItemStack offhand, Set<String> redeemed,
                                               Expedition.Pocket open) {
        var counts = new EnumMap<Skill, Integer>(Skill.class);
        var seen = new HashSet<UUID>();
        for (int i = 0; i <= storage.length; i++) {
            ItemStack stack = i == storage.length ? offhand : storage[i];
            String id = idOf(stack);
            if ("backpack".equals(id)) {
                for (int page = 0; page < Expedition.pockets(id); page++) {
                    var key = Expedition.pocketKey(page);
                    Map<UUID, Skill> books;
                    // Until close, the stored copy is stale. Never grant both sets of bonuses.
                    if (open != null && open.slot == i && open.key.equals(key) && open.original.equals(stack)) {
                        books = indexBooks(open.inventory.getContents());
                    } else {
                        byte[] bytes = stack.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY);
                        if (bytes == null) continue;
                        books = pocketBooks.computeIfAbsent(ByteBuffer.wrap(bytes), ignored -> {
                            try {
                                return indexBooks(ItemStack.deserializeItemsFromBytes(bytes));
                            } catch (IllegalArgumentException ex) {
                                return Map.of();
                            }
                        });
                    }
                    books.forEach((serial, skill) -> {
                        if (seen.add(serial) && !redeemed.contains(serial.toString())) counts.merge(skill, 1, Integer::sum);
                    });
                }
                continue;
            }
            if (stack == null || stack.getType() != Material.PAPER) continue;
            Skill skill = Skill.fromManual(id);
            if (skill == null) continue;
            UUID copy = manualSerial(stack);
            if (copy == null) continue;
            boolean retired = !redeemed.isEmpty() && redeemed.contains(copy.toString());
            // Migrate old instructions in place, keeping the copy's identity, name and other components.
            ItemLore current = retired ? redeemedLore : manualLore.get(skill);
            if (!current.equals(stack.getData(DataComponentTypes.LORE))) stack.setData(DataComponentTypes.LORE, current);
            if (!retired && seen.add(copy)) counts.merge(skill, 1, Integer::sum);
        }
        return counts;
    }

    private Map<UUID, Skill> indexBooks(ItemStack[] contents) {
        var books = new LinkedHashMap<UUID, Skill>();
        for (var item : contents) {
            if (item == null || item.getType() != Material.PAPER) continue;
            Skill skill = Skill.fromManual(idOf(item));
            if (skill == null) continue;
            UUID serial = manualSerial(item);
            if (serial != null) books.putIfAbsent(serial, skill);
        }
        return books;
    }

    public String selfTestManuals() {
        for (Skill skill : Skill.values()) {
            ItemStack book = create(skill.manualId(), 2);
            UUID copy = manualId(book);
            ItemStack restored = ItemStack.deserializeBytes(book.serializeAsBytes());
            if (copy == null || !copy.equals(manualId(restored)) || restored.getAmount() != 1
                    || restored.getMaxStackSize() != 1 || Skill.fromManual(idOf(restored)) != skill
                    || copy.equals(manualId(create(skill.manualId(), 1))))
                throw new IllegalStateException("Identité du manuel perdue pour " + skill.manualName());
            restored.editPersistentDataContainer(data -> data.remove(keys.manualId));
            if (manualId(restored) != null) throw new IllegalStateException("Manuel sans numéro accepté");
            ItemStack second = create(skill.manualId(), 1);
            book.unsetData(DataComponentTypes.LORE);
            var storage = new ItemStack[]{book, book.clone(), null, restored, ItemStack.of(Material.PAPER)};
            if (!carriedManuals(storage, second, Set.of(), null).equals(Map.of(skill, 2))
                    || !copy.equals(manualId(book)) || !manualLore.get(skill).equals(book.getData(DataComponentTypes.LORE))
                    || !carriedManuals(storage, null, Set.of(), null).equals(Map.of(skill, 1))
                    || !carriedManuals(storage, null, Set.of(copy.toString()), null).isEmpty()
                    || !redeemedLore.equals(book.getData(DataComponentTypes.LORE)))
                throw new IllegalStateException("Cumul passif ou retrait incorrect pour " + skill.manualName());
        }
        Skill skill = Skill.values()[0];
        ItemStack bag = create("backpack", 1), other = create("backpack", 1);
        var first = create(skill.manualId(), 1);
        var second = create(skill.manualId() + "_vol8", 1);
        var third = create(skill.manualId(), 1);
        bag.editPersistentDataContainer(data -> {
            data.set(Expedition.pocketKey(0), PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(new ItemStack[]{first}));
            data.set(Expedition.pocketKey(1), PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(new ItemStack[]{second}));
        });
        other.editPersistentDataContainer(data -> data.set(Expedition.pocketKey(0), PersistentDataType.BYTE_ARRAY,
                ItemStack.serializeItemsAsBytes(new ItemStack[]{third, second.clone()})));
        var storage = new ItemStack[]{ItemStack.deserializeBytes(bag.serializeAsBytes()), first.clone()};
        if (!carriedManuals(storage, other, Set.of(), null).equals(Map.of(skill, 3))
                || !carriedManuals(storage, null, Set.of(manualId(first).toString()), null).equals(Map.of(skill, 1)))
            throw new IllegalStateException("Cumul des manuels dans les sacs");
        storage[1] = null;
        var open = new Expedition.Pocket(storage[0], 0, 0, 2);
        open.inventory.clear();
        if (!carriedManuals(storage, null, Set.of(), open).equals(Map.of(skill, 1)))
            throw new IllegalStateException("Manuel retiré encore actif");
        open.inventory.setItem(35, third);
        if (!carriedManuals(storage, null, Set.of(), open).equals(Map.of(skill, 2)))
            throw new IllegalStateException("Manuel ajouté dans la poche ouverte sans effet");
        storage[0] = null;
        if (!carriedManuals(storage, null, Set.of(), open).isEmpty())
            throw new IllegalStateException("Sac déposé encore actif");
        return Skill.values().length + " manuels passifs, sacs portés, poche ouverte, doublons et anciennes lectures vérifiés";
    }

    /** Like outfits, use one native slot-bound modifier. No ticking or persistent player effect. */
    private static void speedBoots(ItemStack stack, SpeedBoots boots) {
        stack.setData(DataComponentTypes.DYED_COLOR,
                io.papermc.paper.datacomponent.item.DyedItemColor.dyedItemColor(org.bukkit.Color.fromRGB(boots.dye)));
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.MOVEMENT_SPEED, new AttributeModifier(org.bukkit.NamespacedKey.fromString("apocalypse:speed_boots"),
                        boots.percent / 100.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1), EquipmentSlotGroup.FEET)
                .build());
    }

    /** Exercise the same native serialization used for bags and profile swaps on an isolated Paper server. */
    public String selfTestSpeedBoots() {
        for (SpeedBoots tier : SpeedBoots.values()) {
            ItemStack stack = ItemStack.deserializeBytes(create(tier.id(), 2).serializeAsBytes());
            var data = stack.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (!is(stack, tier.id()) || stack.getAmount() != 1 || stack.getType() != Material.LEATHER_BOOTS
                    || !stack.hasData(DataComponentTypes.DYED_COLOR) || data == null || data.modifiers().size() != 1)
                throw new IllegalStateException("Bottes de rapidité " + tier + " invalides après sauvegarde");
            var entry = data.modifiers().getFirst();
            if (entry.getGroup() != EquipmentSlotGroup.FEET || entry.attribute() != Attribute.MOVEMENT_SPEED
                    || entry.modifier().getOperation() != AttributeModifier.Operation.MULTIPLY_SCALAR_1
                    || Math.abs(entry.modifier().getAmount() - tier.percent / 100.0) > 1e-6)
                throw new IllegalStateException("Bonus de vitesse incorrect pour les bottes " + tier);
        }
        return "Cinq paires de rapidité, de +6 % à +22 %, bonus limité aux pieds après sauvegarde";
    }

    public String selfTestFieldGear() {
        for (FieldGear gear : FieldGear.values()) {
            ItemStack stack = ItemStack.deserializeBytes(loot(NAMESPACE + ":" + gear.id(), 2).serializeAsBytes());
            var dye = stack.getData(DataComponentTypes.DYED_COLOR);
            var equipped = stack.getData(DataComponentTypes.EQUIPPABLE);
            var attributes = stack.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            var slot = gear.material == Material.LEATHER_HELMET ? EquipmentSlotGroup.HEAD : EquipmentSlotGroup.LEGS;
            if (!is(stack, gear.id()) || stack.getAmount() != 1 || stack.getType() != gear.material
                    || dye == null || dye.color().asRGB() != gear.dye || equipped == null || equipped.slot().getGroup() != slot
                    || attributes == null || attributes.modifiers().size() != gear.bonuses().size())
                throw new IllegalStateException(gear.label + " invalide après sauvegarde");
            for (var bonus : gear.bonuses()) {
                if (attributes.modifiers().stream().noneMatch(entry -> entry.getGroup() == slot
                        && entry.attribute() == bonus.attribute() && entry.modifier().getOperation() == bonus.operation()
                        && Math.abs(entry.modifier().getAmount() - bonus.amount()) < 1e-6))
                    throw new IllegalStateException(gear.label + " · bonus incorrect pour " + bonus.attribute());
            }
        }
        return "Trois casques et trois jambières · teintes, emplacements et bonus conservés après sauvegarde";
    }

    /** Colour and one numbered bonus, active only in the chest slot: nothing stacks, nothing survives taking the outfit off. */
    private void outfit(ItemStack stack, String id) {
        java.awt.Color rgb = switch (id) {
            case OUTFIT_PATROL -> new java.awt.Color(40, 60, 100);
            case OUTFIT_HANDLER -> new java.awt.Color(235, 120, 20);
            case OUTFIT_SCOUT -> new java.awt.Color(85, 107, 47);
            default -> new java.awt.Color(200, 50, 50);
        };
        stack.setData(DataComponentTypes.DYED_COLOR, io.papermc.paper.datacomponent.item.DyedItemColor.dyedItemColor(org.bukkit.Color.fromRGB(rgb.getRed(), rgb.getGreen(), rgb.getBlue())));
        ItemAttributeModifiers.Builder bonus = ItemAttributeModifiers.itemAttributes();
        org.bukkit.NamespacedKey key = org.bukkit.NamespacedKey.fromString("apocalypse:" + id);
        switch (id) {
            case OUTFIT_PATROL -> bonus.addModifier(Attribute.MAX_HEALTH, new AttributeModifier(key, 4, AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.CHEST);
            case OUTFIT_HANDLER -> bonus.addModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(key, 2, AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.CHEST);
            case OUTFIT_SCOUT -> bonus.addModifier(Attribute.MOVEMENT_SPEED, new AttributeModifier(key, 0.12, AttributeModifier.Operation.MULTIPLY_SCALAR_1), EquipmentSlotGroup.CHEST);
            default -> {
                bonus.addModifier(Attribute.WATER_MOVEMENT_EFFICIENCY, new AttributeModifier(key, 0.6, AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.CHEST);
                bonus.addModifier(Attribute.OXYGEN_BONUS, new AttributeModifier(org.bukkit.NamespacedKey.fromString("apocalypse:" + id + "_breath"), 4, AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.CHEST);
            }
        }
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, bonus.build());
    }

    /** Real attack values on an inert base: vanilla applies them, wears the weapon per hit and breaks it at the end. */
    private void melee(ItemStack stack, ApocalypseConfig.Weapon weapon) {
        ItemAttributeModifiers.Builder attributes = ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(keys.weaponDamage, weapon.damage() - 1,
                        AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.MAINHAND)
                .addModifier(Attribute.ATTACK_SPEED, new AttributeModifier(keys.weaponSpeed, weapon.attacksPerSecond() - 4,
                        AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.MAINHAND);
        if (weapon.knockback() > 0) attributes.addModifier(Attribute.ATTACK_KNOCKBACK, new AttributeModifier(keys.weaponKnockback,
                weapon.knockback(), AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.MAINHAND);
        stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, attributes.build());
        stack.setData(DataComponentTypes.MAX_DAMAGE, weapon.durability());
        stack.setData(DataComponentTypes.DAMAGE, 0);
        stack.setData(DataComponentTypes.WEAPON, Weapon.weapon().itemDamagePerAttack(1).build());
        if (weapon.reach() > 3.01) stack.setData(DataComponentTypes.ATTACK_RANGE, AttackRange.attackRange()
                .minReach(0).maxReach((float) weapon.reach()).minCreativeReach(0).maxCreativeReach((float) weapon.reach() + 1)
                .hitboxMargin(0.1f).mobFactor(1).build());
    }

    public boolean is(ItemStack stack, String id) {
        return id.equals(idOf(stack));
    }

    private static List<String> barLore(boolean beer) {
        return List.of("Maintiens le clic droit pour boire.",
                beer ? "Hydratation +25 points · Ivresse pendant 60 s." : "Ivresse pendant 60 s · Ne désaltère pas.",
                "Dégâts reçus −50 % pendant l’ivresse.",
                "Reboire relance la minute sans cumul.",
                "Le lait met fin à l’effet.");
    }

    public boolean isAlcoholicDrink(ItemStack stack) {
        String id = idOf(stack);
        return id != null && DRINK_COLORS.containsKey(id);
    }

    private static void applyLore(ItemStack stack, Definition definition) {
        List<Component> lore = new ArrayList<>();
        for (String line : definition.lore()) lore.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
    }

    /** Refresh instructions after pickup, never while an item is part of a signed loot stock. */
    public boolean refreshPlayerLore(ItemStack stack) {
        String id = idOf(stack);
        if (id == null || !DRINK_COLORS.containsKey(id) && !GUNS.contains(id)) return false;
        var lore = stack.getData(DataComponentTypes.LORE);
        if (DRINK_COLORS.containsKey(id)) {
            if (lore == null || lore.lines().size() != 3
                    || !(lore.lines().getLast() instanceof net.kyori.adventure.text.TextComponent line)
                    || !line.content().equals("Une autre bouteille relance la minute.")) return false;
            applyLore(stack, definitions.get(id));
            return true;
        }
        if (lore == null || lore.lines().isEmpty()
                || !(lore.lines().getFirst() instanceof net.kyori.adventure.text.TextComponent first)
                || !(first.content().startsWith("Clic droit : ") || first.content().startsWith("Maintiens le clic droit : "))) return false;
        applyLore(stack, definitions.get(id));
        return true;
    }

    /** Weapons from before stored rounds: launchers keep their remaining rockets, guns get a found load once. */
    public boolean loadLegacyGun(ItemStack stack) {
        String id = idOf(stack);
        if (id == null || !GUNS.contains(id) || stack.getPersistentDataContainer().has(keys.ammoReady)) return false;
        int wear = java.util.Objects.requireNonNullElse(stack.getData(DataComponentTypes.DAMAGE), 0);
        int rounds = ROCKET_LAUNCHER.equals(id)
                ? org.duckcatmine.apocalypse.combat.Ammo.legacyRockets(stack.getPersistentDataContainer().get(keys.charges, PersistentDataType.INTEGER), wear)
                : org.duckcatmine.apocalypse.combat.Ammo.found(id, ThreadLocalRandom.current());
        if (ROCKET_LAUNCHER.equals(id)) {
            stack.setData(DataComponentTypes.MAX_DAMAGE, org.duckcatmine.apocalypse.combat.Ammo.LAUNCHER_DURABILITY);
            stack.setData(DataComponentTypes.DAMAGE, 0);
        }
        applyLore(stack, definitions.get(id));
        stack.editPersistentDataContainer(data -> {
            data.set(keys.magazine, PersistentDataType.INTEGER, rounds);
            data.set(keys.ammoReady, PersistentDataType.BOOLEAN, true);
            data.remove(keys.charges);
        });
        return true;
    }

    /** A searched or dropped item: like {@link #resolve}, with found jerrycans holding some fuel. */
    public ItemStack loot(String namespaced, int amount) {
        ItemStack stack = resolve(namespaced, amount);
        if (stack != null && is(stack, JERRYCAN)) setFuel(stack, ThreadLocalRandom.current().nextInt(6, 21));
        return stack;
    }

    /** A single PDC value cannot represent independent fuel levels on a stack. */
    public boolean singleCan(ItemStack stack) {
        return is(stack, JERRYCAN) && stack.getAmount() == 1;
    }

    private double boundedFuel(double litres) {
        return Double.isFinite(litres) ? Math.clamp(litres, 0, config.play().vehicles().jerrycanLitres()) : 0;
    }

    /** Litres in a jerrycan (0 for anything else). */
    public double fuel(ItemStack stack) {
        if (!singleCan(stack)) return 0;
        Double litres = stack.getPersistentDataContainer().get(keys.fuel, PersistentDataType.DOUBLE);
        return litres == null ? 0 : boundedFuel(litres);
    }

    /** Sets the litres of a jerrycan and shows them in its name and look. */
    public void setFuel(ItemStack stack, double litres) {
        if (!singleCan(stack)) return;
        double value = boundedFuel(litres);
        stack.editPersistentDataContainer(data -> data.set(keys.fuel, PersistentDataType.DOUBLE, value));
        double capacity = config.play().vehicles().jerrycanLitres();
        String level = value == 0 ? "vide" : (value < 0.1 ? "<0,1" : litresLabel(value)) + " / " + litresLabel(capacity) + " L";
        stack.setData(DataComponentTypes.ITEM_NAME, Component.text("Jerrican (" + level + ")", NamedTextColor.RED));
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key(value == 0 ? "minecraft:bucket" : "minecraft:lava_bucket"));
    }

    private static String litresLabel(double litres) {
        long tenths = Math.round(litres * 10);
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "," + tenths % 10;
    }

    public String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return stack.getPersistentDataContainer().get(keys.item, PersistentDataType.STRING);
    }

    public boolean isScenarioItem(ItemStack stack) {
        return idOf(stack) != null;
    }

    /** Resolves {@code apocalypse:<id>} or a vanilla {@code minecraft:<item>} identifier. */
    public ItemStack resolve(String namespaced, int amount) {
        if (namespaced.startsWith(NAMESPACE + ":")) return create(namespaced.substring(NAMESPACE.length() + 1), amount);
        Material material = Material.matchMaterial(namespaced);
        if (material == null || !material.isItem() || material.isAir()) return null;
        return ItemStack.of(material, Math.max(1, Math.min(amount, material.getMaxStackSize())));
    }

    /** Needs a running server: vanilla identifiers are checked against the real item registry. */
    public List<String> validate(ApocalypseConfig config) {
        List<String> errors = new ArrayList<>();
        for (ApocalypseConfig.Archetype archetype : config.archetypes().values()) {
            check(errors, "archetypes." + archetype.id() + ".guaranteed-loot", archetype.guaranteed());
            check(errors, "archetypes." + archetype.id() + ".bonus-loot", archetype.bonus());
        }
        for (ApocalypseConfig.Place place : config.places().values()) check(errors, "places." + place.id() + ".loot", place.loot());
        for (ApocalypseConfig.Recipe recipe : config.play().recipes().values()) {
            if (resolve(recipe.result().item(), recipe.result().amount()) == null)
                errors.add("recipes." + recipe.id() + ".result : objet inconnu " + recipe.result().item() + ".");
            for (String ingredient : recipe.ingredients().keySet()) {
                if (!ingredient.startsWith("#") && resolve(ingredient, 1) == null)
                    errors.add("recipes." + recipe.id() + ".ingredients : objet inconnu " + ingredient + ".");
            }
        }
        return errors;
    }

    private void check(List<String> errors, String path, LootTable table) {
        for (LootTable.Entry entry : table.entries()) {
            if (resolve(entry.item(), entry.amount()) == null) errors.add(path + " : objet inconnu " + entry.item() + ".");
        }
    }
}
