package org.duckcatmine.apocalypse.commands;

import java.io.IOException;
import java.nio.ByteBuffer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.infection.InfectionRules;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.duckcatmine.apocalypse.radar.RadarService;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.MapRenderer;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.survival.SurvivalJournal;

public final class ApocalypseCommand implements TabExecutor {
    private static final String PLAY = "duckcat.apocalypse.play";
    private static final String ADMIN = "duckcat.apocalypse.admin";

    private final DuckCatApocalypse plugin;
    private final MapRenderer renderer;
    private final RadioLinks links;

    public ApocalypseCommand(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        this.renderer = plugin.renderer();
        this.links = new RadioLinks(plugin.getDataFolder().toPath().resolve("radio-grants"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("admin")) {
            if (!sender.hasPermission(ADMIN)) Text.error(sender, "Réservé aux administrateurs.");
            else admin(sender, args);
            return true;
        }
        if (sub.equals("help")) {
            help(sender);
            return true;
        }
        if (!(sender instanceof Player player)) {
            Text.error(sender, "Commande réservée aux joueurs. Console : /apocalypse admin …");
            return true;
        }
        if (!player.hasPermission(PLAY)) {
            Text.error(player, "Tu n'as pas accès au scénario.");
            return true;
        }
        if (plugin.sessions().isJoining(player) && plugin.sessions().isSurvivor(player)) {
            Text.info(player, "Réveil en cours…");
            return true;
        }
        switch (sub) {
            case "join" -> {
                if (args.length > 1 && args[1].equalsIgnoreCase("solo")) {
                    if (plugin.departures().queued(player)) Text.error(player, "Quitte d'abord le groupe avec /apocalypse leave.");
                    else plugin.sessions().join(player);
                } else if (args.length > 1 && !args[1].equalsIgnoreCase(plugin.settings().scenario().id())) Text.error(player, "Scénario inconnu : " + args[1] + ".");
                else plugin.departures().open(player);
            }
            case "group", "groupe" -> {
                if (args.length > 1) Text.info(player, "Chacun se réveille chez soi. Utilise /apoc group puis retrouve les autres au GPS.");
                else plugin.departures().join(player);
            }
            case "start" -> {
                if (!plugin.departures().queued(player)) Text.error(player, "Rejoins d'abord le groupe avec /apocalypse group.");
                else { String error = plugin.departures().start(player.getName()); if (error != null) Text.error(player, error); }
            }
            case "leave" -> {
                if (plugin.departures().queued(player)) plugin.departures().leave(player);
                else plugin.sessions().requestLeave(player);
            }
            case "extraction" -> plugin.extraction().command(player, args.length == 1 ? ""
                    : args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "?");
            case "guide" -> guide(player);
            case "meteo" -> {
                if (!plugin.sessions().isSurvivor(player)) Text.info(player, "Rejoins Ground Zero avec /apoc join.");
                else {
                    Text.info(player, plugin.threat().summary());
                    if (plugin.threat().busy()) Text.info(player, plugin.threat().forecast().hint());
                }
            }
            case "froid" -> {
                if (!plugin.sessions().isSurvivor(player)) Text.info(player, "Rejoins Ground Zero avec /apoc join.");
                else {
                    Text.info(player, plugin.cold().summary());
                    Text.info(player, "À 100 % de froid, les infectés entendent tes dents claquer. Un toit, du cuir ou un feu de camp allumé à 3 blocs te protègent.");
                }
            }
            case "rue" -> {
                if (!plugin.streetGuide().locate(player)) Text.info(player, "Rejoins la ville de Ground Zero pour te repérer.");
            }
            case "metro" -> {
                if(args.length>1 && args[1].equalsIgnoreCase("express")) {
                    plugin.express().choose(player,args.length>2?args[2]:null);
                    break;
                }
                if (!plugin.sessions().isSurvivor(player) || !plugin.scenario().generatedCity()) {
                    Text.info(player, "Le métro dessert la ville générée de Ground Zero.");
                    break;
                }
                if (args.length > 1) {
                    metroStops(player, args[1].toUpperCase(Locale.ROOT));
                    break;
                }
                if(org.duckcatmine.apocalypse.scenario.city.CityLayout.of(player.getWorld()).estuary())
                    player.sendMessage(Component.text("↗ Express · 16 stations extérieures", NamedTextColor.AQUA)
                            .clickEvent(ClickEvent.runCommand("/apoc metro express")));
                Text.info(player, "Clique sur une ligne pour les arrêts et correspondances. [GPS] vise la station la plus proche de cette ligne.");
                for (String line : RadarService.lines(player)) {
                    String direction = switch (line) {
                        case "M1" -> "Les Docks ↔ Terminus Est";
                        case "M2" -> "Boucle centrale";
                        case "M3" -> "Boucle nord";
                        case "M4" -> "Boucle ouest";
                        case "M6" -> "Crêtes · Observatoire";
                        case "M7" -> "Chantiers · La Plaine";
                        case "M8" -> "Grand Sud · Les Bains";
                        case "M9" -> "Estuaire · Écluses";
                        default -> "Boucle sud et est";
                    };
                    player.sendMessage(Component.text(line + " · " + direction, TextColor.color(MetroNetwork.color(line)))
                            .clickEvent(ClickEvent.runCommand("/apoc metro " + line))
                            .append(Component.text("  [GPS]", NamedTextColor.YELLOW)
                                    .clickEvent(ClickEvent.runCommand("/apoc gps metro " + line))));
                }
                Text.info(player, "Pour changer de ligne, suis les panneaux ↓ Passage sous les voies. À République, reste au niveau du quai.");
                Text.info(player, "Attends sur le quai extérieur de ta voie. Vérifie le quai sur l’afficheur. Tu as 10 s pour monter ou descendre à pied.");
                Text.info(player, "Deux signaux annoncent la fermeture. Tu peux marcher dans ta voiture pendant le trajet.");
                Text.info(player, "Banc · Clic droit à main vide depuis l’allée pour t’asseoir. Accroupis-toi pour te lever.");
                Text.info(player, "Sur le quai · Eau " + MetroMarket.WATER.priceLabel() + " · Ration " + MetroMarket.FOOD.priceLabel()
                        + " · Dépannage " + MetroMarket.AID.priceLabel() + " · Butin rare " + MetroMarket.RARE.priceLabel());
                Text.info(player, "Clic droit sur le distributeur, puis clic gauche sur l’article à acheter. Stock partagé · /apoc gps marché");
                Text.info(player, "Les deux voitures sont séparées. Aux terminus de la M1, tout le monde descend. Le bruit attire les infectés.");
                Text.info(player, "Dans une ancienne ville, certaines lignes peuvent manquer ou rester incomplètes.");
            }
            case "carnet" -> SurvivalJournal.open(plugin, player);
            case "alertes" -> alerts(player, args);
            case "effets" -> effects(player, args);
            case "radio" -> plugin.radio().command(player, args.length > 1 ? args[1] : "");
            case "status" -> status(player);
            case "infection" -> infection(player);
            case "bag" -> {
                if (args.length > 1 && args[1].equalsIgnoreCase("open")) plugin.bags().openNearest(player);
                else bags(player);
            }
            case "recipes", "recettes" -> plugin.crafting().open(player, org.duckcatmine.apocalypse.crafting.CraftingService.Station.CATALOG,
                    args.length > 1 ? args[1] : null);
            case "team", "equipe" -> plugin.teams().command(player, args);
            case "gps", "radar", "sonar" -> {
                if (!plugin.sessions().isSurvivor(player)) Text.error(player, "Entre d’abord dans Ground Zero.");
                else plugin.radar().command(player, args.length > 1 ? args[1] : "", args.length > 2 ? args[2] : null);
            }
            case "stats" -> plugin.progress().stats(player);
            case "skills", "competences" -> plugin.progress().skills(player, args);
            case "intro" -> {
                if (args.length > 1 && (args[1].equalsIgnoreCase("skip") || args[1].equalsIgnoreCase("passer"))) {
                    if (!plugin.intro().skip(player)) Text.info(player, "Aucune introduction en cours.");
                } else {
                    plugin.intro().replay(player);
                }
            }
            default -> help(player);
        }
        return true;
    }

    private static void metroStops(Player player, String line) {
        if (!RadarService.lines(player).contains(line)) {
            Text.error(player, "Choisis une ligne disponible avec /apoc metro.");
            return;
        }
        var city = org.duckcatmine.apocalypse.scenario.city.CityLayout.of(player.getWorld());
        var stops = MetroNetwork.stops(city).stream().filter(s -> s.line().equals(line)).toList();
        String route = String.join(" · ", stops.stream().map(MetroNetwork.Stop::name).toList());
        player.sendMessage(Component.text(line + " · " + (line.equals("M1") ? "Ouest ← " + route + " → Est"
                : "Boucle ↔ " + route + " ↔ " + stops.getFirst().name()), TextColor.color(MetroNetwork.color(line))));
        for (var stop : stops) {
            var links = new ArrayList<String>();
            if (stop.sharedEntry()) links.add(line.equals("M1") ? "M2" : "M1");
            for (var link : city.regionalMetro() ? MetroNetwork.ALL_TRANSFERS : MetroNetwork.TRANSFERS) {
                if (link.from().equals(stop)) links.add(link.to().accessLabel());
                if (link.to().equals(stop)) links.add(link.from().accessLabel());
            }
            if (!links.isEmpty()) Text.info(player, stop.name() + " ↔ " + String.join(" / ", links));
        }
        player.sendMessage(Component.text("[GPS] Station " + line + " la plus proche", NamedTextColor.YELLOW)
                .clickEvent(ClickEvent.runCommand("/apoc gps metro " + line)));
    }

    private void help(CommandSender sender) {
        Text.info(sender, "/apocalypse join — choisir solo ou départ groupé (inventaire habituel conservé à part)");
        Text.info(sender, "/apocalypse group — attendre le groupe · /apocalypse start — 5 s avant le réveil dans des maisons différentes");
        Text.info(sender, "/apocalypse leave — quitter après quelques secondes immobile (jamais pendant une infection)");
        Text.info(sender, "/apoc extraction [pret|lancer|annuler] — localiser la balise, partir seul ou en équipe");
        Text.info(sender, "/apocalypse guide — règles, fouille, antidotes et voitures");
        Text.info(sender, "/apoc meteo — alerte en cours et gestes de survie");
        Text.info(sender, "/apoc froid — prévisions et protections contre le froid");
        Text.info(sender, "/apoc rue — adresse à copier, horaires du métro et raccourcis GPS");
        Text.info(sender, "/apoc metro [M1…M9] — arrêts, correspondances et embarquement");
        Text.info(sender, "/apoc carnet — objectif, réserves, repères et appels de secours");
        Text.info(sender, "/apoc alertes [stop] — associe ton appareil aux alertes de siège et de largage ou révoque tes appareils");
        Text.info(sender, "/apoc effets [on|off] — ciel rouge et effets visuels d’infection et d’éclipse");
        Text.info(sender, "/apoc radio [suivre|pause] — les voix de la ligne 7, mission et enregistrements");
        Text.info(sender, "/apocalypse status | infection | bag [open] | recipes [objet] | stats | skills | intro [skip]");
        Text.info(sender, "/apocalypse gps — carte, repérage des infectés et guidage");
        Text.info(sender, "/apoc gps habits — fouille les réserves et achète les pièces renforcées au métier à tisser");
        Text.info(sender, "/apoc gps revente — trouve le Receleur dans une banque ou une station de métro");
        Text.info(sender, "/apocalypse team create <nom> | invite <joueur> | accept | decline | leave | kick <joueur> | bags on|off | disband");
        Text.info(sender, "Injecter un antidote à un autre survivant infecté · accroupi, clic droit sur lui, antidote en main (2 s).");
        if (sender.hasPermission(ADMIN)) {
            Text.info(sender, "/apocalypse admin status | meteo eclipse|rain|migration|stop | froid start|stop | enable | disable | reload | selftest | map [rayon] | threat [valeur] | destruction on|off | horde <joueur> | pvp on|off | world create | world bind <monde> confirm | give <joueur> <objet> [n]");
            Text.info(sender, "/apocalypse admin settings | set <réglage> <valeur> | preset relaxed|normal|nightmare | evacuate <joueur> | lives reset confirm");
            Text.info(sender, "/apocalypse admin teleport <joueur> <survivant> — déplacer à côté ; departure start|cancel — départ groupé");
            Text.info(sender, "/apocalypse admin cure <joueur> — soigner l’infection · rally <joueur> <coéquipier> — regrouper");
            Text.info(sender, "/apocalypse admin spawn <joueur> <espèce> — tester une créature du bestiaire");
        }
    }

    /** General tips only. Survivors discover the map themselves. */
    private void guide(Player player) {
        Text.info(player, "— Guide de survie de Ground Zero —");
        Text.info(player, "/apoc meteo · L’éclipse agit dehors. Abrite-toi dans un bâtiment ou le métro. Purifie l’eau suspecte au feu de camp et reste silencieux sans lampe au passage de la horde.");
        Text.warn(player, "Prochaine infection · " + Durations.clock(plugin.settings().infection().durationMs())
                + " pour finir un antidote. Délai en cours · /apoc infection."
                + " À 25 % la soif double, à 50 % la toux te trahit, à 80 % les hallucinations commencent et tu cours 15 % plus vite.");
        Text.warn(player, "À 100 % un Revenant porte ton sac. Toi ou un coéquipier devez l’éliminer avant de récupérer le matériel."
                + " Délai total depuis la mort · " + Durations.clock(plugin.settings().death().bagLifetimeMs()) + " · /apoc bag");
        Text.info(player, "Antidotes : pharmacies, hôpital, laboratoire NEXUS. Ou au poste médical : sérum + inhibiteur + seringue (hôpital, laboratoire).");
        Text.info(player, "GPS · La flèche orange pointe vers ton lit. Choisis un autre lit à couvert avec un clic droit."
                + " Les flèches bleues suivent les survivants connectés. Les points rouges indiquent les infectés que tu vois. /apoc gps carte pour la carte en main.");
        Text.info(player, "Fouille les maisons et les commerces pour t’équiper. Marche accroupi derrière les murs pour les semer.");
        Text.info(player, "Métro · Monte à pied du côté indiqué sur l’afficheur. Tape /apoc metro pour les lignes et les arrêts.");
        Text.info(player, "Véhicules routiers · Clic droit sur le côté pour monter. Souris pour tourner, Sprint pour klaxonner, Maj pour descendre."
                + " Accélération et moteur abîmé attirent les infectés. Appuie sur Saut pour les décrocher.");
        Text.info(player, "À pied, remplis ton jerrican à la pompe. Sur le véhicule garé, Maj + clic droit pour siphonner, clic droit pour remplir."
                + " Répare le moteur avec un kit (+50) ou de la ferraille (+15).");
        Text.info(player, "Pour charger ou décharger le coffre, fais descendre tout le monde puis clique droit à main vide à l’arrière.");
        Text.info(player, "Chien · Un grognement discret te prévient d’un danger à moins de 20 blocs. Clique droit avec un os pour lui faire pister une cache. Assieds-le pour arrêter.");
        Text.info(player, "Cheval · Les sabots restent discrets sur les gravats. Un cri de Hurleur ou une explosion proche peut le faire cabrer.");
        Text.info(player, "Sacoches · À pied, accroupis-toi et clique droit à main vide sur ton chien ou ton cheval pour ouvrir les 9 cases.");
        Text.info(player, "Diversion · Clic droit pour lancer. Le leurre sonore attire même Némésis à 96 blocs. Le fumigène coupe la vue sur 8 blocs. Les deux durent 12 s.");
        Text.info(player, "Fouille · Vise le sol avec un fil-piège. Il prévient l’équipe et ralentit le premier infecté. Trois fils actifs par personne, 90 s chacun. Recettes via /apocalypse recipes.");
        Text.info(player, "Base · Pose un générateur dans un bâtiment libre. Clic droit avec un jerrican pour faire le plein, Maj + jerrican pour couper ou relancer. Le bruit attire les Errants.");
        Text.info(player, "Kits · Applique les trois kits dans l’ordre. I barricade les fenêtres, II ajoute l’atelier (Maj + main vide), III ouvre le coffre d’équipe (main vide).");
        Text.info(player, "Discrétion · Avance accroupi ou marche en bottes silencieuses. Cherche-les en boutique de vêtements. Dans l’herbe ou sur le sable, tes pas portent deux fois moins loin, même en sprint. Vérifie avec /apoc gps bruit. Cache-toi et reste silencieux "
                + (int) plugin.settings().play().perception().investigateSeconds() + " secondes pour les semer. S'ils te voient encore, ils poursuivent et peuvent enfoncer les obstacles.");
        Text.info(player, "Portes · Les Poursuivants et les Errants en tenue de garde, d’agent de sécurité ou d’ingénieur savent ouvrir les portes en bois. Au clic de la poignée, tu as une seconde pour te cacher.");
        Text.info(player, "Camouflage · Clic droit avec un voile macabre ou reste accroupi 5 s sans bouger dans l’ombre. Les Errants et Rampants voient à 3 blocs pendant 60 s.");
        Text.info(player, "Courir, tirer ou marcher sous la pluie rompt le camouflage. Un cœur qui accélère sur le GPS signale un danger proche hors de vue.");
        Text.info(player, "Défense : /apocalypse recipes auto_turret — mini-arbalète automatique à poser, infectés à 8 blocs.");
        Text.info(player, "Canons laser · /apoc recettes laser pour construire Aurore à l’établi, puis Pulsar à l’atelier mécanique.");
        Text.info(player, "Chantier · Ouvre Construction sur un établi. Consulte les plans avec /apoc recettes construction.");
        Text.info(player, "Armes : /apocalypse recipes (massues, hache, arc silencieux, pistolet, fusil à pompe, mitraillette, bombe artisanale, cocktail Molotov).");
        Text.info(player, "/apoc extraction — défends le cercle 2 min pour revenir à ton lit avec ton butin.");
        Text.info(player, "Partir : /apocalypse leave — après " + plugin.settings().play().leaveSeconds()
                + " s immobile sans combattre. Ta vie t'attend pour ton retour.");
        if (plugin.sessions().isSurvivor(player)) player.sendMessage(SurvivalJournal.link());
    }

    private void status(Player player) {
        if (!plugin.sessions().isSurvivor(player)) {
            Text.info(player, "Tu n'es pas dans Ground Zero. " + (plugin.scenario().isEnabled() ? "Entre avec /apocalypse join." : "Le scénario est fermé."));
            return;
        }
        Text.info(player, "Vie en cours : " + plugin.sessions().runOf(player).substring(0, 8) + ".");
        Text.info(player, plugin.threat().waveSummary());
        Text.info(player, plugin.progress().waveBonus());
        infection(player);
        bags(player);
    }

    private void infection(Player player) {
        Long remaining = plugin.infections().remaining(player.getUniqueId());
        if (remaining == null) Text.good(player, "Aucune infection.");
        else {
            int percent = plugin.infections().percent(player.getUniqueId());
            Text.error(player, "Infection · " + percent + " % · " + InfectionRules.stageLabel(percent)
                    + " · Termine ton antidote dans " + Durations.clock(remaining) + ".");
        }
    }

    private void bags(Player player) {
        List<String> lines = plugin.bags().describe(player.getUniqueId());
        if (lines.isEmpty()) Text.info(player, "Aucun sac en attente.");
        for (String line : lines) Text.warn(player, line + " · /apoc bag open à portée du sac au sol");
    }

    private void effects(Player player, String[] args) {
        var light = plugin.handLight();
        if (args.length == 2 && ("on".equalsIgnoreCase(args[1]) || "off".equalsIgnoreCase(args[1])))
            light.setEffectsEnabled(player, "on".equalsIgnoreCase(args[1]));
        else if (args.length != 1) {
            Text.error(player, "/apoc effets [on|off]");
            return;
        }
        if (!light.effectsEnabled(player))
            Text.info(player, "Filtres d’écran désactivés. Tape /apoc effets on pour les rétablir. Le brouillard et les symptômes restent actifs.");
        else if (!plugin.horrorModels().postEffectsReady(player.getUniqueId()))
            Text.info(player, "Filtres d’écran activés dès le chargement du pack compatible dans Ground Zero. /apoc effets off pour les couper.");
        else
            Text.info(player, "Filtres d’écran activés. /apoc effets off pour les couper.");
    }

    private void alerts(Player player, String[] args) {
        if (args.length == 1) {
            String code = links.issue(player.getUniqueId(), System.currentTimeMillis());
            Text.info(player, "Sur le site du serveur, ouvre Alertes joueur. Code privé à usage unique, valable 10 minutes.");
            player.sendMessage(Component.text(code + "  ·  Cliquer pour copier", NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.copyToClipboard(code)));
            Text.info(player, "/apoc alertes stop désactive les alertes sur tous tes appareils.");
        } else if (args.length == 2 && args[1].equalsIgnoreCase("stop")) {
            try {
                links.revoke(player.getUniqueId());
                Text.good(player, "Alertes joueur désactivées sur tous tes appareils.");
            } catch (IOException e) {
                Text.error(player, "Révocation impossible. Désactive les notifications dans ton navigateur.");
            }
        } else Text.error(player, "/apoc alertes [stop]");
    }

    private void admin(CommandSender sender, String[] args) {
        String action = args.length < 2 ? "status" : args[1].toLowerCase(Locale.ROOT);
        String actor = sender instanceof Player player ? player.getName() : "console";
        switch (action) {
            case "status" -> adminStatus(sender);
            case "building-preview" -> {
                try {
                    org.duckcatmine.apocalypse.scenario.city.CityRenovator.writePreview(plugin.getDataFolder().toPath().resolve("building-preview.json"));
                    Text.good(sender,"DCAPO_PREVIEW:building-preview.json");
                } catch(java.io.IOException e) { Text.error(sender,"Aperçus non enregistrés : "+e.getMessage()); }
            }
            case "turret-selftest" -> {
                try { Text.good(sender, "DCAPO_TEST:" + TurretSelfTest.start(plugin)); }
                catch (IllegalArgumentException e) { Text.error(sender,e.getMessage()); }
            }
            case "horror-selftest" -> {
                try { Text.good(sender,"DCAPO_TEST:"+HorrorSelfTest.start(plugin)); }
                catch(IllegalArgumentException e){Text.error(sender,e.getMessage());}
            }
            case "rocket-selftest" -> {
                try {Text.good(sender,"DCAPO_TEST:"+RocketSelfTest.start(plugin));}
                catch(IllegalArgumentException e){Text.error(sender,e.getMessage());}
            }
            case "enable", "disable" -> {
                String error = plugin.scenario().setEnabled(action.equals("enable"), actor);
                if (error != null) Text.error(sender, error);
                else Text.good(sender, action.equals("enable") ? "Ground Zero est ouvert." : "Ground Zero est suspendu : états conservés, horloges figées.");
            }
            case "reload" -> {
                List<String> errors = plugin.reloadSettings();
                if (errors.isEmpty()) Text.good(sender, "Configuration rechargée. Les échéances en cours ne changent pas.");
                else {
                    Text.error(sender, "Configuration refusée, la précédente reste active :");
                    errors.forEach(error -> Text.error(sender, "• " + error));
                }
            }
            case "world" -> world(sender, args);
            case "give" -> give(sender, args, actor);
            case "metro-entrance", "metro-furniture" -> {
                if (!(sender instanceof org.bukkit.command.ConsoleCommandSender
                        || sender instanceof org.bukkit.command.RemoteConsoleCommandSender)
                        || args.length != 5 || !List.of("preview", "confirm").contains(args[2])) {
                    Text.error(sender, "Console uniquement · apocalypse admin " + action + " preview|confirm <x> <z>");
                    return;
                }
                try {
                    boolean apply = args[2].equals("confirm");
                    int x = Integer.parseInt(args[3]), z = Integer.parseInt(args[4]);
                    String report = action.equals("metro-furniture") ? plugin.renovator().metroFurniture(x, z, apply)
                            : plugin.renovator().metroEntrance(x, z, apply);
                    if (apply) audit(actor, "admin_" + action.replace('-', '_'), report);
                    Text.good(sender, report);
                } catch (NumberFormatException ex) {
                    Text.error(sender, "Coordonnées entières attendues.");
                } catch (IllegalStateException | IllegalArgumentException ex) {
                    Text.error(sender, ex.getMessage());
                }
            }
            case "nexus" -> {
                if (!(sender instanceof org.bukkit.command.ConsoleCommandSender
                        || sender instanceof org.bukkit.command.RemoteConsoleCommandSender)
                        || args.length != 3 || !List.of("preview", "confirm").contains(args[2])) {
                    Text.error(sender, "Console uniquement : apocalypse admin nexus preview|confirm");
                    return;
                }
                try {
                    boolean apply = args[2].equals("confirm");
                    String report = plugin.renovator().coldRoom(apply);
                    if (apply) audit(actor, "admin_nexus", report);
                    Text.good(sender, report);
                } catch (IllegalStateException ex) { Text.error(sender, ex.getMessage()); }
            }
            case "froid" -> {
                if (args.length == 2) {
                    Text.info(sender, plugin.cold().summary());
                    return;
                }
                String mode = args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : "";
                String error = plugin.cold().control(mode);
                if (error != null) Text.error(sender, error);
                else {
                    audit(actor, "admin_cold", mode);
                    Text.good(sender, mode.equals("start") ? "Vague de froid annoncée dans 30 secondes." : "Alerte au froid terminée.");
                }
            }
            case "meteo" -> {
                if (args.length == 2) {
                    Text.info(sender, plugin.threat().summary());
                    return;
                }
                String mode = args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : "";
                String error = plugin.threat().control(mode);
                if (error != null) Text.error(sender, error);
                else {
                    audit(actor, "admin_atmosphere", mode);
                    Text.good(sender, plugin.threat().summary());
                }
            }
            case "threat" -> threat(sender, args, actor);
            case "pvp" -> {
                String mode = args.length < 3 ? "" : args[2].toLowerCase(Locale.ROOT);
                if (!mode.equals("on") && !mode.equals("off")) {
                    Text.info(sender, "PvP dans Ground Zero : " + (plugin.scenario().pvp() ? "activé" : "désactivé") + ". /apocalypse admin pvp on|off");
                    return;
                }
                plugin.scenario().setPvp(mode.equals("on"), actor);
                plugin.getLogger().info("Administration (" + actor + ") : PvP " + mode);
                Text.good(sender, "PvP " + (mode.equals("on") ? "activé (jamais entre coéquipiers)" : "désactivé") + ", annoncé aux survivants (tracé).");
            }
            case "spawn" -> {
                if (args.length != 4) {
                    Text.error(sender, "/apocalypse admin spawn <joueur> <espèce>");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                String message;
                try {
                    message = plugin.director().spawnForBestiary(target, args[3]);
                } catch (IllegalArgumentException ex) {
                    Text.error(sender, ex.getMessage());
                    return;
                }
                audit(actor, "admin_spawn", target.getName() + " " + args[3]);
                plugin.events().add("admin", "Bestiaire · " + actor + " · " + message);
                plugin.status().tick();
                Text.good(sender, message);
            }
            case "horde" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : null;
                if (target == null || !plugin.sessions().isSurvivor(target)) {
                    Text.error(sender, "/apocalypse admin horde <joueur> — le joueur doit être dans Ground Zero.");
                    return;
                }
                int size = plugin.director().horde(target, plugin.settings().play().threat().hordeMax());
                audit(actor, "admin_horde", target.getName() + " x" + size);
                if(size==0){Text.error(sender,"Approche occupée ou plafond atteint. Réessaie après quelques secondes.");return;}
                plugin.events().add("horde", "Préparation d’une horde : jusqu’à " + size + " infectés vers " + target.getName() + " par " + actor);
                Text.good(sender, "Approche en préparation : jusqu’à " + size + " infecté(s), à au moins 150 blocs de tous les joueurs.");
            }
            case "destruction" -> destruction(sender, args, actor);
            case "site" -> {
                var world = plugin.scenario().world();
                if (world == null) { Text.error(sender, "Ground Zero n'existe pas."); return; }
                if (args.length < 3) {
                    for (var site : plugin.sites().sites(world))
                        Text.info(sender, site.id() + " · " + site.label() + " · X " + site.x() + ", Z " + site.z() + (plugin.sites().built(site.id()) ? " · construit" : ""));
                    return;
                }
                if (!plugin.sites().force(world, args[2])) { Text.error(sender, "Lieu inconnu ou déjà construit : " + args[2]); return; }
                audit(actor, "admin_site", args[2]);
                Text.good(sender, "Construction de " + args[2] + " dès que ses tronçons sont chargés.");
            }
            case "nemesis", "drop", "survivor" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : null;
                if (target == null || target.isDead() || !plugin.scenario().isEnabled() || !plugin.sessions().isSurvivor(target)
                        || plugin.sessions().isTransitioning(target)) {
                    Text.error(sender, "/apocalypse admin " + action + " <joueur> — le joueur doit être dans Ground Zero.");
                    return;
                }
                if (action.equals("drop")) {
                    if (!plugin.supplyDrops().launch(target)) {
                        Text.error(sender, "Largage en préparation ou trois caisses encore en jeu.");
                        return;
                    }
                } else if (action.equals("survivor")) {
                    if (!plugin.survivors().call(target)) { Text.error(sender, "Un appel est déjà en préparation."); return; }
                } else if (!plugin.nemesis().summon(target)) { Text.error(sender, "Némésis est déjà en chasse ou ce survivant ne peut pas être traqué."); return; }
                audit(actor, "admin_" + action, target.getName());
                Text.good(sender, action.equals("survivor") ? "Appel de détresse en préparation près de " + target.getName() + "." : action.equals("drop") ? "Largage en préparation près de " + target.getName() + "." : "Némésis cherche un point d’arrivée entre 80 et 120 blocs de " + target.getName() + ".");
            }
            case "outage" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : null;
                if (target == null || !plugin.sessions().isSurvivor(target)) {
                    Text.error(sender, "/apocalypse admin outage <joueur> [minutes|stop] — coupe ou rétablit le courant du quartier du joueur.");
                    return;
                }
                if (args.length > 3 && args[3].equalsIgnoreCase("stop")) {
                    Text.good(sender, plugin.fixtures().restore(target.getLocation()) ? "Courant rétabli." : "Ce quartier n'était pas en panne.");
                } else {
                    int minutes;
                    try {
                        minutes = args.length > 3 ? Integer.parseInt(args[3]) : plugin.settings().economy().outageMinutes();
                    } catch (NumberFormatException e) {
                        minutes = -1;
                    }
                    if (minutes < 1 || minutes > 240) {
                        Text.error(sender, "Durée invalide (1 à 240 minutes).");
                        return;
                    }
                    if (!plugin.settings().economy().enabled() || !plugin.settings().economy().outages()) {
                        Text.error(sender, "Les pannes sont désactivées.");
                        return;
                    }
                    Text.good(sender, plugin.fixtures().cut(target.getLocation(), minutes) ? "Panne de " + minutes + " min dans le quartier de " + target.getName() + "." : "Ce quartier est déjà en panne.");
                }
                audit(actor, "admin_outage", target.getName());
            }
            case "upgrade" -> {
                int radius;
                try {
                    radius = args.length > 2 ? Integer.parseInt(args[2]) : 96;
                } catch (NumberFormatException e) {
                    radius = -1;
                }
                var world = plugin.scenario().world();
                if (world == null || radius < 16 || radius > 512) {
                    Text.error(sender, "/apocalypse admin upgrade [rayon 16-512] — voitures et arbres de rue tout de suite autour de toi (ou du centre-ville).");
                    return;
                }
                int x = plugin.settings().refuge().centerX(), z = plugin.settings().refuge().centerZ();
                if (sender instanceof Player player && plugin.scenario().isScenarioWorld(player.getWorld())) {
                    x = player.getLocation().getBlockX();
                    z = player.getLocation().getBlockZ();
                }
                int[] done = plugin.vehicles().upgradeArea(world, x, z, radius);
                audit(actor, "admin_upgrade", x + " " + z + " r" + radius);
                Text.good(sender, done[0] + " tronçon(s) mis à niveau ; " + done[1] + " voiture(s) chargée(s).");
            }
            case "settings" -> {
                var values = plugin.tuning().values();
                for (var setting : org.duckcatmine.apocalypse.config.SettingsService.CATALOG)
                    Text.info(sender, setting.key() + " = " + values.get(setting.key()) + " — " + setting.label());
                String preset = plugin.tuning().activePreset();
                Text.info(sender, "Préréglage : " + (preset == null ? "personnalisé" : preset) + ". /apocalypse admin set <réglage> <valeur>");
            }
            case "set" -> {
                if (args.length < 4) {
                    Text.info(sender, "/apocalypse admin set <réglage> <valeur> — liste : /apocalypse admin settings");
                    return;
                }
                List<String> errors = plugin.tuning().set(args[2].toLowerCase(Locale.ROOT), args[3], actor);
                if (errors.isEmpty()) Text.good(sender, "Réglage " + args[2] + " = " + plugin.tuning().values().get(args[2].toLowerCase(Locale.ROOT)) + " appliqué (tracé).");
                else errors.forEach(error -> Text.error(sender, error));
            }
            case "preset" -> {
                List<String> errors = args.length < 3 ? List.of("/apocalypse admin preset relaxed|normal|nightmare")
                        : plugin.tuning().preset(args[2].toLowerCase(Locale.ROOT), actor);
                if (errors.isEmpty()) Text.good(sender, "Préréglage " + args[2] + " appliqué (tracé).");
                else errors.forEach(error -> Text.error(sender, error));
            }
            case "evacuate" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : null;
                if (target == null || plugin.sessions().profile(target) != org.duckcatmine.apocalypse.session.SessionService.Profile.APOCALYPSE) {
                    Text.error(sender, "/apocalypse admin evacuate <joueur> — le joueur doit être connecté et dans Ground Zero.");
                    return;
                }
                if (plugin.sessions().evacuate(target)) {
                    audit(actor, "admin_evacuate", target.getName());
                    plugin.events().add("admin", target.getName() + " ramené hors de Ground Zero par " + actor);
                    Text.good(sender, target.getName() + " a retrouvé sa survie habituelle ; sa vie Ground Zero est gardée (tracé).");
                } else {
                    Text.error(sender, "Sortie impossible (voir les journaux du serveur).");
                }
            }
            case "departure" -> {
                if (args.length != 3 || !List.of("start", "cancel").contains(args[2])) {
                    Text.error(sender, "/apocalypse admin departure start|cancel");
                    return;
                }
                if (args[2].equals("cancel")) {
                    plugin.departures().cancel("administration");
                    audit(actor, "admin_departure_cancel", "");
                    Text.good(sender, "Départ groupé annulé, inventaires inchangés.");
                } else {
                    String error = plugin.departures().start(actor);
                    if (error != null) Text.error(sender, error);
                    else { audit(actor, "admin_departure_start", ""); Text.good(sender, "Départ groupé en préparation : compte à rebours commun de 5 secondes."); }
                }
            }
            case "renovate" -> {
                try {
                    if (args.length != 6 || !args[5].equals("confirm")) throw new IllegalArgumentException("/apocalypse admin renovate <x> <z> <rayon 16-768> confirm");
                    int x = Integer.parseInt(args[2]), z = Integer.parseInt(args[3]), radius = Integer.parseInt(args[4]);
                    if (Math.abs((long) x) > 30000000 || Math.abs((long) z) > 30000000) throw new IllegalArgumentException("Coordonnées invalides.");
                    plugin.renovator().start(x, z, radius);
                    audit(actor, "admin_renovate", x + " " + z + " r" + radius);
                    Text.good(sender, "Rénovation lancée, progression dans Maintenance. Les ajouts et conteneurs sont conservés.");
                } catch (IllegalArgumentException e) { Text.error(sender, e.getMessage()); }
            }
            case "teleport-point" -> {
                Player source = args.length == 6 ? Bukkit.getPlayerExact(args[2]) : null;
                try {
                    int x = Integer.parseInt(args[3]), z = Integer.parseInt(args[5]);
                    Integer y = args[4].equals("surface") ? null : Integer.valueOf(args[4]);
                    String job = plugin.mapTeleports().request(source, x, y, z, actor);
                    Text.good(sender, "DCAPO_PENDING:" + job);
                } catch (IllegalArgumentException | IndexOutOfBoundsException e) { Text.error(sender, e.getMessage() == null ? "Coordonnées invalides." : e.getMessage()); }
            }
            case "radio-pair", "broadcast" -> {
                // Both commands carry panel-supplied identity. Never trust a player or command block here.
                if (!(sender instanceof RemoteConsoleCommandSender || sender instanceof ConsoleCommandSender)) {
                    Text.error(sender, "Commande réservée au panneau.");
                    return;
                }
                if (action.equals("radio-pair")) {
                    try {
                        var grant = args.length == 3 ? links.redeem(args[2], System.currentTimeMillis()) : null;
                        if (grant == null) Text.error(sender, "Code expiré ou invalide.");
                        else Text.good(sender, "DCAPO_PAIR:" + grant.player() + ":" + grant.generation());
                    } catch (IOException e) {
                        Text.error(sender, "Appairage indisponible.");
                    }
                    return;
                }
                String message = args.length == 4 ? decodeRadio(args[3], true) : null;
                if (message == null || !args[2].matches("[A-Za-z0-9_]{3,16}") || !plugin.scenario().isEnabled()) {
                    Text.error(sender, "Annonce invalide ou scénario fermé.");
                    return;
                }
                int recipients = plugin.radio().broadcast(args[2], message);
                if (recipients == 0) {
                    Text.error(sender, "Aucun survivant disponible.");
                    return;
                }
                audit(args[2], "admin_broadcast", recipients + " destinataire(s)");
                plugin.status().tick();
                Text.good(sender, "DCAPO_BROADCAST:" + recipients);
            }
            case "cure", "radio" -> {
                boolean cure = action.equals("cure");
                Player target = args.length == (cure ? 3 : 4) ? Bukkit.getPlayerExact(args[2]) : null;
                if (!plugin.sessions().canAssist(target)) {
                    Text.error(sender, "Choisis un survivant disponible dans Ground Zero, hors introduction.");
                    return;
                }
                if (cure) {
                    if (!plugin.infections().cure(target)) {
                        Text.error(sender, "Aucune infection à soigner sur cette vie ou délai dépassé.");
                        return;
                    }
                    audit(actor, "admin_cure", target.getName());
                    plugin.status().tick();
                    Text.good(target, "L’administration a soigné ton infection.");
                    Text.good(sender, "Infection de " + target.getName() + " soignée.");
                } else {
                    String message = radioMessage(args[3]);
                    if (message == null) {
                        Text.error(sender, "Message radio invalide. Utilise la fiche joueur du panneau.");
                        return;
                    }
                    plugin.radio().sendPrivate(target, message);
                    audit(actor, "admin_radio", target.getName());
                    Text.good(sender, "Message radio privé envoyé à " + target.getName() + ".");
                }
            }
            case "teleport", "rally" -> {
                Player source = args.length == 4 ? Bukkit.getPlayerExact(args[2]) : null;
                Player target = args.length == 4 ? Bukkit.getPlayerExact(args[3]) : null;
                if (source == null || target == null || source.equals(target) || source.isDead() || target.isDead()
                        || !plugin.sessions().isSurvivor(source) || !plugin.sessions().isSurvivor(target)
                        || plugin.intro().playing(source) || plugin.intro().playing(target)
                        || plugin.sessions().isTransitioning(source) || plugin.sessions().isTransitioning(target)) {
                    Text.error(sender, "Choisis deux survivants différents, présents dans Ground Zero et hors introduction.");
                    return;
                }
                if (action.equals("rally") && (!plugin.sessions().canAssist(source) || !plugin.sessions().canAssist(target)
                        || !plugin.teams().sameTeam(source.getUniqueId(), target.getUniqueId()))) {
                    Text.error(sender, "Choisis deux coéquipiers disponibles dans Ground Zero.");
                    return;
                }
                var destination = org.duckcatmine.apocalypse.spawn.SafeArrival.near(target.getLocation(), new java.util.HashSet<>());
                if (destination == null) { Text.error(sender, "Aucun emplacement sûr à côté de ce survivant. Aucun joueur déplacé."); return; }
                plugin.vehicles().dismountForTeleport(source);
                plugin.sessions().cancelLeave(source, "déplacement administrateur");
                if (!plugin.sessions().teleport(source, destination)) { Text.error(sender, "Téléportation refusée."); return; }
                audit(actor, "admin_" + action, source.getName() + " -> " + target.getName());
                plugin.events().add("admin", source.getName() + " déplacé près de " + target.getName() + " par " + actor);
                plugin.status().tick();
                Text.info(source, "Déplacement administrateur : tu as rejoint " + target.getName() + ".");
                Text.good(sender, source.getName() + " a rejoint " + target.getName() + " (tracé).");
            }
            case "lives" -> {
                if (args.length != 4 || !args[2].equalsIgnoreCase("reset") || !args[3].equals("confirm")) {
                    Text.info(sender, "/apocalypse admin lives reset confirm — termine toutes les vies en cours (nouvelle partie), sans sac.");
                    return;
                }
                String error = plugin.sessions().resetAllLives(actor);
                if (error != null) Text.error(sender, error);
                else Text.good(sender, "Toutes les vies sont terminées : chacun repartira de zéro à sa prochaine entrée (tracé).");
            }
            case "map" -> {
                int radius;
                Integer slice = null;
                try {
                    radius = args.length > 2 ? Integer.parseInt(args[2]) : 320;
                    if (args.length > 3) slice = Integer.parseInt(args[3]);
                } catch (NumberFormatException e) {
                    radius = -1;
                }
                var mappedWorld=plugin.scenario().world();
                int limit = mappedWorld!=null && mappedWorld.getGenerator() instanceof org.duckcatmine.apocalypse.scenario.GroundZeroGenerator gen
                        && gen.estuary() ? org.duckcatmine.apocalypse.scenario.city.Estuary.EDGE : 1536;
                if (radius < 32 || radius > limit) {
                    Text.error(sender, "Rayon entre 32 et "+limit+" blocs.");
                    return;
                }
                String error = renderer.start(radius, slice, line -> {
                    plugin.getLogger().info(line);
                    if (!(sender instanceof org.bukkit.command.ConsoleCommandSender)) Text.info(sender, line);
                });
                if (error != null) Text.error(sender, error);
            }
            case "selftest" -> {
                List<String> report = SelfTest.run(plugin);
                boolean failed = report.stream().anyMatch(line -> line.startsWith("ÉCHEC"));
                if (sender instanceof org.bukkit.command.RemoteConsoleCommandSender) {
                    for (String line : report) plugin.getLogger().info("Autotest · " + line);
                    String summary = SelfTest.remoteSummary(report);
                    if (failed) Text.error(sender, summary);
                    else Text.good(sender, summary);
                    return;
                }
                for (String line : report) {
                    if (line.startsWith("ÉCHEC")) {
                        Text.error(sender, line);
                    } else {
                        Text.info(sender, line);
                    }
                }
                if (failed) Text.error(sender, "Autotest en échec : envoie ces lignes et les journaux du serveur.");
                else Text.good(sender, "Autotest réussi.");
            }
            default -> help(sender);
        }
    }

    private void adminStatus(CommandSender sender) {
        var scenario = plugin.scenario();
        Text.info(sender, "Monde : " + (scenario.world() == null ? "aucun" : scenario.world().getName())
                + " | ouvert : " + (scenario.isEnabled() ? "oui" : "non")
                + " | base : " + (plugin.database().healthy() ? "OK" : "EN ERREUR"));
        if (scenario.problem() != null) Text.warn(sender, scenario.problem());
        if (plugin.configProblem() != null) Text.warn(sender, plugin.configProblem());
        long players = scenario.world() == null ? 0 : scenario.world().getPlayers().stream().filter(plugin.sessions()::isSurvivor).count();
        Map<String, Integer> mobs = plugin.mobs().countByArchetype();
        Text.info(sender, "Survivants présents : " + players + " | infectés : " + mobs + " | infections actives : "
                + plugin.infections().count() + " | sacs actifs : " + plugin.bags().count()
                + " | horloge : " + plugin.clock().now() / 1000 + " s" + (plugin.clock().running() ? "" : " (figée)"));
        int held = plugin.database().call(c -> Store.countProfiles(c, "CLASSIC"));
        var fixtures = plugin.fixtures();
        Text.info(sender, "Appareils chargés : " + fixtures.loadedCount(org.duckcatmine.apocalypse.economy.FixtureService.Kind.VENDING) + " distributeur(s), "
                + fixtures.loadedCount(org.duckcatmine.apocalypse.economy.FixtureService.Kind.PUMP) + " pompe(s), "
                + fixtures.loadedCount(org.duckcatmine.apocalypse.economy.FixtureService.Kind.GENERATOR) + " groupe(s) | quartiers en panne : " + fixtures.outages()
                + " | tronçons à traiter : " + fixtures.pendingCount());
        Text.info(sender, plugin.cold().summary());
        Text.info(sender, plugin.threat().summary());
        var threat = plugin.threat();
        Text.info(sender, threat.waveSummary());
        Text.info(sender, String.format(Locale.ROOT, "Menace : %.2f | phase : %s (%d s) | hordes : %d | siège : %s, %d bloc(s) entamé(s) | animaux en incubation : %d",
                threat.level(), threat.phase().label(), threat.secondsLeft(), threat.hordes(),
                plugin.siege().enabled() ? "actif" : "coupé", plugin.siege().damagedBlocks(), plugin.fauna().incubatingCount()));
        Text.info(sender, "PvP : " + (scenario.pvp() ? "activé" : "désactivé") + " | équipes : " + plugin.teams().count());
        Text.info(sender, "Inventaires classiques gardés par le scénario : " + held
                + (held == 0 ? " — désinstallation sans risque." : " — garder le plugin installé (même désactivé) jusqu'à 0."));
    }

    private void threat(CommandSender sender, String[] args, String actor) {
        if (args.length < 3) {
            var threat = plugin.threat();
            Text.info(sender, threat.waveSummary());
            Text.info(sender, String.format(Locale.ROOT, "Menace %.2f, phase %s encore %d s. /apocalypse admin threat <1-200> pour la fixer.",
                    threat.level(), threat.phase().label(), threat.secondsLeft()));
            return;
        }
        double value;
        try {
            value = Double.parseDouble(args[2].replace(',', '.'));
        } catch (NumberFormatException e) {
            value = -1;
        }
        if (!(value >= 1 && value <= org.duckcatmine.apocalypse.threat.ThreatDirector.MAX_LEVEL)) {
            Text.error(sender, "Valeur entre 1 et 200.");
            return;
        }
        plugin.threat().setLevel(value);
        audit(actor, "admin_threat", args[2]);
        Text.good(sender, "Menace fixée à " + args[2] + " (tracé). " + plugin.threat().waveSummary());
    }

    private void destruction(CommandSender sender, String[] args, String actor) {
        String mode = args.length < 3 ? "" : args[2].toLowerCase(Locale.ROOT);
        if (!mode.equals("on") && !mode.equals("off")) {
            Text.info(sender, "Destruction de blocs par les infectés : " + (plugin.siege().enabled() ? "active" : "coupée")
                    + ". /apocalypse admin destruction on|off");
            return;
        }
        plugin.siege().setEnabled(mode.equals("on"));
        audit(actor, "admin_destruction", mode);
        Text.good(sender, "Destruction de blocs " + (mode.equals("on") ? "activée" : "coupée (dégâts en cours effacés)") + " (tracé).");
    }

    /** One base64url argument from the panel. Match the 160 UTF-16 unit limit even for multibyte text. */
    static String radioMessage(String token) {
        return decodeRadio(token, false);
    }

    static String decodeRadio(String token, boolean broadcast) {
        if (token.length() > (broadcast ? 960 : 640) || !token.matches("[A-Za-z0-9_-]+")) return null;
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(token);
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if ((broadcast ? text.codePointCount(0, text.length()) > 180 : text.length() > 160) || text.matches("(?s).*[§\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}].*")) return null;
            text = text.replaceAll("^\\p{Zs}+|\\p{Zs}+$", "");
            return text.isEmpty() ? null : text;
        } catch (IllegalArgumentException | CharacterCodingException invalid) {
            return null;
        }
    }

    private void audit(String actor, String action, String detail) {
        long now = plugin.clock().now();
        plugin.database().submit(c -> {
            Store.audit(c, now, actor, action, detail);
            return null;
        });
        plugin.getLogger().info("Administration (" + actor + ") : " + action + " " + detail);
    }

    private void world(CommandSender sender, String[] args) {
        String mode = args.length < 3 ? "" : args[2].toLowerCase(Locale.ROOT);
        if (mode.equals("create")) {
            String error = plugin.scenario().create();
            if (error != null) Text.error(sender, error);
            else Text.good(sender, "Monde Ground Zero créé. Ouvre-le avec /apocalypse admin enable.");
        } else if (mode.equals("bind") && args.length == 5 && args[4].equals("confirm")) {
            String error = plugin.scenario().bindExisting(args[3]);
            if (error != null) Text.error(sender, error);
            else Text.good(sender, "Monde " + args[3] + " associé. Vérifie les lits à couvert avant d’ouvrir.");
        } else if (mode.equals("recreate") && args.length == 4 && args[3].equals("confirm")) {
            String error = plugin.scenario().recreate();
            if (error != null) Text.error(sender, error);
            else {
                Text.good(sender, "Ground Zero reconstruit (génération " + plugin.scenario().epoch()
                        + "). Les survivants se réveilleront dans une maison avec ce qu'ils portent. Ouvre-le avec /apocalypse admin enable.");
                if (!(sender instanceof Player)) Text.info(sender, "DCAPO_REBUILT:" + plugin.scenario().epoch());
            }
        } else {
            Text.info(sender, "/apocalypse admin world create — crée un monde neuf dédié (aucun monde existant n'est touché)");
            Text.info(sender, "/apocalypse admin world bind <monde> confirm — associe un monde déjà chargé (règles de jeu modifiées)");
            Text.info(sender, "/apocalypse admin world recreate confirm — reconstruit le monde associé après avoir mis son dossier de côté (serveur arrêté)");
        }
    }

    private void give(CommandSender sender, String[] args, String actor) {
        if (args.length < 4) {
            Text.info(sender, "/apocalypse admin give <joueur> <" + String.join("|", plugin.items().ids()) + "> [quantité]");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null || !plugin.sessions().isSurvivor(target)) {
            Text.error(sender, "Le joueur doit être connecté et dans Ground Zero.");
            return;
        }
        int amount;
        try {
            amount = args.length > 4 ? Integer.parseInt(args[4]) : 1;
        } catch (NumberFormatException e) {
            amount = -1;
        }
        ItemStack stack = amount < 1 || amount > 64 ? null : plugin.items().create(args[3].toLowerCase(Locale.ROOT), amount);
        if (stack == null) {
            Text.error(sender, "Objet ou quantité invalide.");
            return;
        }
        target.getInventory().addItem(stack).values().forEach(rest -> target.getWorld().dropItemNaturally(target.getLocation(), rest));
        long now = plugin.clock().now();
        String detail = target.getName() + " " + args[3] + " x" + stack.getAmount();
        plugin.database().submit(c -> {
            Store.audit(c, now, actor, "admin_give", detail);
            return null;
        });
        plugin.getLogger().info("Don administrateur (" + actor + ") : " + detail);
        Text.good(sender, "Donné : " + detail + " (tracé).");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("join", "group", "start", "leave", "extraction", "gps", "rue", "guide", "carnet", "metro", "radio", "alertes", "effets", "meteo", "froid", "status", "infection", "bag", "recipes", "recettes", "team", "stats", "skills", "intro", "help"));
            if (sender.hasPermission(ADMIN)) options.add("admin");
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("recipes") || args[0].equalsIgnoreCase("recettes"))) {
            options.add("construction");
            options.add("laser");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("join")) {
            options.add(plugin.settings().scenario().id());
            options.add("solo");
        } else if (args.length == 2 && List.of("gps", "radar", "sonar").contains(args[0].toLowerCase(java.util.Locale.ROOT))) {
            options.addAll(RadarService.COMMANDS);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("metro")
                || args.length == 3 && List.of("gps", "radar", "sonar").contains(args[0].toLowerCase(Locale.ROOT))
                && (args[1].equalsIgnoreCase("metro") || args[1].equalsIgnoreCase("métro"))) {
            options.addAll(sender instanceof Player p ? RadarService.lines(p) : RadarService.METRO_LINES);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("extraction")) {
            options.addAll(List.of("pret", "lancer", "annuler"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("alertes")) {
            options.add("stop");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("effets")) {
            options.addAll(List.of("on", "off"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("radio")) {
            options.addAll(List.of("suivre", "pause"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("bag")) {
            options.add("open");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("team")) {
            options.addAll(List.of("create", "invite", "accept", "decline", "leave", "kick", "bags", "disband", "info"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("team") && args[1].equalsIgnoreCase("invite")) {
            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("team") && args[1].equalsIgnoreCase("kick") && sender instanceof Player player) {
            options.addAll(plugin.teams().names(player.getUniqueId()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("team") && args[1].equalsIgnoreCase("bags")) {
            options.addAll(List.of("on", "off"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("skills")) {
            options.add("up");
        } else if (args.length == 3 && args[0].equalsIgnoreCase("skills")) {
            options.addAll(List.of("vitalite", "force", "endurance", "melee", "breath"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("intro")) {
            options.add("skip");
        } else if (args[0].equalsIgnoreCase("admin") && sender.hasPermission(ADMIN)) {
            if (args.length == 2) options.addAll(List.of("status", "meteo", "froid", "enable", "disable", "reload", "selftest", "world", "give", "map", "threat",
                    "destruction", "horde", "spawn", "pvp", "settings", "set", "preset", "evacuate", "lives", "teleport", "teleport-point", "cure", "rally", "renovate", "departure", "nemesis", "drop", "survivor", "outage", "site"));
            else if (args.length == 3 && args[1].equalsIgnoreCase("spawn"))
                Bukkit.getOnlinePlayers().stream().filter(plugin.sessions()::canAssist).filter(plugin.threat()::exposed)
                        .forEach(p -> options.add(p.getName()));
            else if (args.length == 4 && args[1].equalsIgnoreCase("spawn"))
                options.addAll(plugin.settings().archetypes().keySet());
            else if (args.length == 3 && args[1].equalsIgnoreCase("departure")) options.addAll(List.of("start", "cancel"));
            else if ((args.length == 3 || args.length == 4) && args[1].equalsIgnoreCase("teleport"))
                Bukkit.getOnlinePlayers().stream().filter(plugin.sessions()::isSurvivor).forEach(p -> options.add(p.getName()));
            else if (args.length == 3 && (args[1].equalsIgnoreCase("rally") || args[1].equalsIgnoreCase("cure")))
                Bukkit.getOnlinePlayers().stream().filter(plugin.sessions()::canAssist).forEach(p -> options.add(p.getName()));
            else if (args.length == 4 && args[1].equalsIgnoreCase("rally")) {
                Player source = Bukkit.getPlayerExact(args[2]);
                if (plugin.sessions().canAssist(source))
                    Bukkit.getOnlinePlayers().stream().filter(plugin.sessions()::canAssist)
                            .filter(p -> !p.equals(source) && plugin.teams().sameTeam(source.getUniqueId(), p.getUniqueId()))
                            .forEach(p -> options.add(p.getName()));
            }
            else if (args.length == 3 && args[1].equalsIgnoreCase("set"))
                org.duckcatmine.apocalypse.config.SettingsService.CATALOG.forEach(setting -> options.add(setting.key()));
            else if (args.length == 3 && args[1].equalsIgnoreCase("preset")) options.addAll(org.duckcatmine.apocalypse.config.SettingsService.PRESETS.keySet());
            else if (args.length == 3 && (args[1].equalsIgnoreCase("evacuate") || args[1].equalsIgnoreCase("nemesis") || args[1].equalsIgnoreCase("drop") || args[1].equalsIgnoreCase("survivor") || args[1].equalsIgnoreCase("outage"))) Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            else if (args.length == 3 && args[1].equalsIgnoreCase("lives")) options.add("reset");
            else if (args.length == 4 && args[1].equalsIgnoreCase("lives")) options.add("confirm");
            else if (args.length == 3 && args[1].equalsIgnoreCase("meteo")) options.addAll(List.of("eclipse", "rain", "migration", "stop"));
            else if (args.length == 3 && args[1].equalsIgnoreCase("froid")) options.addAll(List.of("start", "stop"));
            else if (args.length == 3 && args[1].equalsIgnoreCase("horde")) Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            else if (args.length == 3 && (args[1].equalsIgnoreCase("destruction") || args[1].equalsIgnoreCase("pvp"))) options.addAll(List.of("on", "off"));
            else if (args.length == 3 && args[1].equalsIgnoreCase("world")) options.addAll(List.of("create", "bind", "recreate"));
            else if (args.length == 3 && args[1].equalsIgnoreCase("give")) Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            else if (args.length == 4 && args[1].equalsIgnoreCase("give")) options.addAll(plugin.items().ids());
            else if (args.length == 5 && args[1].equalsIgnoreCase("world")) options.add("confirm");
            else if (args.length == 4 && args[1].equalsIgnoreCase("world") && args[2].equalsIgnoreCase("recreate")) options.add("confirm");
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }
}
