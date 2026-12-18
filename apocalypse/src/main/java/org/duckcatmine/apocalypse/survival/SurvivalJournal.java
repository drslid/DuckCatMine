package org.duckcatmine.apocalypse.survival;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.infection.InfectionRules;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.economy.StreetMarket;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.duckcatmine.apocalypse.radar.RadarService;

/** Opt-in field notes, drawn from the survivor's current life and the city plan. Never loads a destination chunk. */
public final class SurvivalJournal {
    private SurvivalJournal() {}

    record Bearing(String label, int x, int z) {
        String from(int px, int pz) {
            double dx = (double) x - px, dz = (double) z - pz;
            long distance = Math.round(Math.hypot(dx, dz));
            String ahead = distance < 6 ? "sur place" : distance + " m " + SupplyDropService.direction(dx, dz);
            return label + " · " + ahead + "  (X " + x + " / Z " + z + ")";
        }
    }

    static String objective(Long infection, boolean antidote, double water, boolean bottle, int food, boolean rescue) {
        if (infection != null) return "Infection · " + Durations.clock(infection) + " au moment du relevé. "
                + (antidote ? "Maintiens le clic droit avec ton antidote." : "Demande un antidote à un allié ou cherche une pharmacie.");
        if (water < 0.25) return bottle ? "Tu as soif. Bois ta bouteille d’eau."
                : "Cherche une fiole vide en cuisine ou dans la salle de bains. Clic droit sur le robinet, le lavabo ou une source d’eau.";
        if (food <= 6) return "Mange pour reprendre ta course. Fouille les cuisines et les supermarchés.";
        if (!antidote) return "Prépare ta sortie. Cherche un antidote en pharmacie avant de t’éloigner.";
        if (rescue) return "Un appel reste sans réponse. Rejoins le survivant et fais un clic droit pour le recruter.";
        return "Repère une cache. Assemble trois fragments identiques puis tiens la carte en main.";
    }

    static String waterTip(int balance, Integer price, boolean metro) {
        if (price == null) return "Aucune bouteille disponible à proximité. "
                + (metro ? "Essaie à la prochaine station." : "Essaie une autre rue.");
        int missing = price - balance;
        String priceTag = "Distributeur " + (metro ? "bleu" : "rouge") + " le plus proche · Eau " + price + " $";
        if (missing > 0) return priceTag + " · Il te manque " + missing + " $." + (metro ? "" : " Compare les prix du quartier.");
        return priceTag + " · +50 points d’hydratation.";
    }

    public static Component link() {
        Component journal = Component.text("[Carnet de survie]", NamedTextColor.AQUA)
                .hoverEvent(Component.text("Objectif, réserves et GPS · /apoc carnet"))
                .clickEvent(ClickEvent.runCommand("/apocalypse carnet"));
        Component radio = Component.text("[Radio · Ligne 7]", NamedTextColor.GOLD)
                .hoverEvent(Component.text("Retrouve les voix du dernier bus · /apoc radio"))
                .clickEvent(ClickEvent.runCommand("/apocalypse radio"));
        return Component.empty().append(journal).appendSpace().append(radio);
    }

    public static void open(DuckCatApocalypse plugin, Player player) {
        if (!plugin.scenario().isEnabled() || !plugin.sessions().isSurvivor(player) || player.isDead()) {
            Text.info(player, "Rejoins Ground Zero avec /apocalypse join pour ouvrir ton carnet.");
            return;
        }
        int x = player.getLocation().getBlockX(), z = player.getLocation().getBlockZ();
        boolean bottle = false, antidote = false, dirty = false;
        for (var item : player.getInventory().getContents()) {
            if (item == null || item.isEmpty()) continue;
            if (plugin.thirst().contaminated(item)) dirty = true;
            else if (!bottle) {
                var drink = plugin.thirst().drink(item);
                bottle = drink != null && drink != ThirstService.Drink.MILK && drink != ThirstService.Drink.BEER;
            }
            if (plugin.items().is(item, ItemRegistry.ANTIDOTE)) antidote = true;
        }
        var rescue = plugin.survivors().snapshot().stream().filter(npc -> npc.owner() == null)
                .min(Comparator.comparingDouble(npc -> Math.hypot(npc.x() - x, npc.z() - z))).orElse(null);
        var rules = plugin.settings().play().survival();
        double water = rules.thirst() ? plugin.thirst().level(player) : 1;
        Long infection = plugin.infections().remaining(player.getUniqueId());
        var economy = plugin.settings().economy();
        boolean metro = plugin.scenario().generatedCity() && RadarService.metroLevel(player.getLocation());
        String stats = (int) Math.ceil(player.getHealth()) + "/" + (int) Math.ceil(org.duckcatmine.apocalypse.session.ProfileCodec.maxHealth(player)) + " PV · Faim " + player.getFoodLevel() + "/20";
        if (rules.thirst()) stats += " · Eau " + Math.round(100 * water) + " %";
        int balance = economy.enabled() ? plugin.fixtures().trade().balance(player.getInventory()) : 0;
        if (economy.enabled()) stats += " · " + balance + " $";
        var body = new ArrayList<DialogBody>();
        body.add(line(stats, NamedTextColor.AQUA));
        body.add(line(objective(infection, antidote, water, bottle, player.getFoodLevel(), rescue != null),
                infection == null ? NamedTextColor.YELLOW : NamedTextColor.RED));
        if (rules.thirst() && plugin.thirst().vending()) {
            Integer price = plugin.fixtures().shopsFor(player, RadarService.SHOP_RADIUS).stream()
                    .filter(shop -> shop.prices().containsKey(ItemRegistry.WATER))
                    .map(shop -> shop.prices().get(ItemRegistry.WATER)).findFirst().orElse(null);
            body.add(line(waterTip(balance, price, metro), NamedTextColor.AQUA));
            body.add(line("Robinet · +50 points. Eau de source et lait · jusqu’à 35 %.", NamedTextColor.GRAY));
            body.add(DialogBody.plainMessage(Component.text("[Guider vers l’eau · /apoc gps eau]", NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/apoc gps eau")), 300));
            body.add(DialogBody.plainMessage(Component.text("[Vendre au Receleur · /apoc gps revente]", NamedTextColor.GREEN)
                    .clickEvent(ClickEvent.runCommand("/apoc gps revente")), 300));
        }
        if (infection != null) {
            int percent = plugin.infections().percent(player.getUniqueId());
            body.add(line("Infection · " + percent + " % · " + InfectionRules.stageLabel(percent)
                    + " · À 100 %, élimine ton Revenant avec ton équipe pour récupérer ton sac.", NamedTextColor.RED));
        }
        body.add(line(plugin.threat().waveSummary(), NamedTextColor.GOLD));
        body.add(line(plugin.progress().waveBonus(), NamedTextColor.GREEN));
        body.add(line("Compétences · Garde tes manuels sur toi. Chaque exemplaire ajoute un rang aux compétences achetées avec tes points.", NamedTextColor.GRAY));
        if (plugin.scenario().generatedCity() && plugin.settings().loot().bonusRollChance() > 0)
            body.add(line("Immeubles · Les étages hauts et les caves offrent plus de chances de trouvailles rares. Regarde derrière les piliers.", NamedTextColor.GOLD));
        if (plugin.threat().busy()) {
            body.add(line(plugin.threat().summary(), NamedTextColor.GOLD));
            body.add(line(plugin.threat().forecast().hint(), NamedTextColor.WHITE));
        }
        if (dirty && !plugin.threat().raining())
            body.add(line("Eau contaminée dans ton sac · Clic droit sur un feu de camp allumé pour la purifier.", NamedTextColor.YELLOW));
        var forecast = plugin.cold().forecast();
        if (forecast.automatic() || !forecast.phase().equals("idle"))
            body.add(line(plugin.cold().summary(), NamedTextColor.AQUA));
        if (!forecast.phase().equals("idle"))
            body.add(line("À 100 % de froid, tes dents claquent. Mets du cuir ou cherche un toit ou un feu de camp.", NamedTextColor.WHITE));
        if (economy.enabled() && plugin.scenario().generatedCity()) {
            body.add(line(metro ? "Métro · Eau " + MetroMarket.WATER.priceLabel() + " · Ration " + MetroMarket.FOOD.priceLabel()
                    + " · Dépannage " + MetroMarket.AID.priceLabel()
                    : "Distributeurs · Eau " + StreetMarket.range(economy.waterPrice()) + " · Ration "
                    + StreetMarket.range(economy.rationPrice()), NamedTextColor.GRAY));
            body.add(DialogBody.plainMessage(Component.text(metro ? "[Offres du métro · /apoc gps marché]"
                    : "[Comparer les prix · /apoc gps marché]", NamedTextColor.GOLD)
                    .clickEvent(ClickEvent.runCommand("/apoc gps marche")), 300));
        }
        body.add(DialogBody.plainMessage(plugin.hudRadar().directions(player), 300));
        if (plugin.scenario().generatedCity()) {
            body.add(DialogBody.plainMessage(Component.text("[Mon adresse et les prochains métros · /apoc rue]", NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/apoc rue")), 300));
        }
        body.add(line("/apoc gps · destinations et carte en main. Points rouges · infectés en vue.", NamedTextColor.AQUA));
        body.add(DialogBody.plainMessage(Component.text("[Canons Aurore et Pulsar · /apoc recettes laser]", NamedTextColor.LIGHT_PURPLE)
                .clickEvent(ClickEvent.runCommand("/apoc recettes laser")), 300));
        body.add(line("Repère un lit à couvert et fais un clic droit pour changer de point de réveil.", NamedTextColor.GRAY));
        body.add(line("Discrétion · ! signale un pas risqué. Reste hors de vue jusqu’à OK. Avance accroupi ou marche en bottes silencieuses, sans sprinter.", NamedTextColor.GRAY));
        player.showDialog(dialog(body));
    }

    static DialogBody line(String text, NamedTextColor color) {
        return DialogBody.plainMessage(Component.text(text, color), 300);
    }

    static ActionButton button(String text, String command) {
        return ActionButton.builder(Component.text(text)).width(132)
                .action(DialogAction.staticAction(ClickEvent.runCommand("/apocalypse " + command))).build();
    }

    public static Dialog dialog(List<DialogBody> body) {
        var buttons = List.of(button("Actualiser", "carnet"), button("Mes sacs", "bag"),
                button("Compétences", "skills"), button("Guide", "guide"),
                button("Radio · Ligne 7", "radio"), button("Statistiques", "stats"),
                button("Extraction", "extraction"), button("Schémas", "recipes jetpack"));
        return dialog("Ground Zero · Carnet de survie", body, buttons);
    }

    static Dialog dialog(String title, List<DialogBody> body, List<ActionButton> buttons) {
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .canCloseWithEscape(true).pause(false).body(body).build())
                .type(DialogType.multiAction(buttons, ActionButton.builder(Component.text("Fermer")).build(), 2)));
    }
}
