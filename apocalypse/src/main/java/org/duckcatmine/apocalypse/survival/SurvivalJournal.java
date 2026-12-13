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
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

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
        if (water < 0.25) return bottle ? "Tu as soif. Bois ta bouteille d’eau." : "Trouve de l’eau. Remplis une fiole à un point d’eau.";
        if (food <= 6) return "Mange pour reprendre ta course. Fouille les cuisines et les supermarchés.";
        if (!antidote) return "Prépare ta sortie. Cherche un antidote en pharmacie avant de t’éloigner.";
        if (rescue) return "Un appel reste sans réponse. Rejoins le survivant et fais un clic droit pour le recruter.";
        return "Repère une cache. Assemble trois fragments identiques puis tiens la carte en main.";
    }

    public static Component link() {
        Component journal = Component.text("[Carnet de survie]", NamedTextColor.AQUA)
                .hoverEvent(Component.text("Objectif, réserves et directions · /apoc carnet"))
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
            if (plugin.thirst().contaminated(item)) dirty = true;
            else if (plugin.items().is(item, ItemRegistry.WATER)) bottle = true;
            if (plugin.items().is(item, ItemRegistry.ANTIDOTE)) antidote = true;
        }
        var rescue = plugin.survivors().snapshot().stream().filter(npc -> npc.owner() == null)
                .min(Comparator.comparingDouble(npc -> Math.hypot(npc.x() - x, npc.z() - z))).orElse(null);
        var rules = plugin.settings().play().survival();
        double water = rules.thirst() ? plugin.thirst().level(player) : 1;
        Long infection = plugin.infections().remaining(player.getUniqueId());
        var economy = plugin.settings().economy();
        String stats = (int) Math.ceil(player.getHealth()) + "/" + (int) Math.ceil(org.duckcatmine.apocalypse.session.ProfileCodec.maxHealth(player)) + " PV · Faim " + player.getFoodLevel() + "/20";
        if (rules.thirst()) stats += " · Eau " + Math.round(100 * water) + " %";
        if (economy.enabled()) stats += " · " + plugin.fixtures().trade().balance(player.getInventory()) + " $";
        var body = new ArrayList<DialogBody>();
        body.add(line(stats, NamedTextColor.AQUA));
        body.add(line(objective(infection, antidote, water, bottle, player.getFoodLevel(), rescue != null),
                infection == null ? NamedTextColor.YELLOW : NamedTextColor.RED));
        if (infection != null) {
            int percent = plugin.infections().percent(player.getUniqueId());
            body.add(line("Infection · " + percent + " % · " + InfectionRules.stageLabel(percent)
                    + " · À 100 %, élimine ton Revenant avec ton équipe pour récupérer ton sac.", NamedTextColor.RED));
        }
        body.add(line(plugin.threat().waveSummary(), NamedTextColor.GOLD));
        body.add(line(plugin.progress().waveBonus(), NamedTextColor.GREEN));
        body.add(line("Compétences · Dépense tes points en Vitalité et en Force. Des bottes de rapidité se cachent dans les commerces.", NamedTextColor.GRAY));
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
            body.add(line("À 100 % de froid, tes dents claquent. Mets du cuir ou cherche un toit, le refuge ou un feu de camp.", NamedTextColor.WHITE));
        if (economy.enabled()) body.add(line("Distributeurs · Eau " + economy.waterPrice() + " $ · Ration "
                + economy.rationPrice() + " $", NamedTextColor.GRAY));
        var refuge = plugin.settings().refuge();
        var points = new ArrayList<Bearing>();
        points.add(new Bearing("Refuge", refuge.centerX(), refuge.centerZ()));
        if (plugin.scenario().generatedCity()) {
            var station = Metro.closestEntrance(x);
            points.add(new Bearing("M1 · " + station.name() + " · /apoc metro", station.entryX(), station.entryZ()));
            body.add(line("Accroupi et hors de vue, tes pas restent silencieux. Change de cachette avant la fin des recherches.", NamedTextColor.GRAY));
        }
        if (player.getWorld().getGenerator() instanceof GroundZeroGenerator) {
            var layout = CityLayout.of(player.getWorld().getSeed());
            for (String kind : List.of("pharmacy", "supermarket", "gas_station")) {
                var place = layout.nearest(kind, x, z);
                if (place != null) points.add(new Bearing(place.label(), place.x(), place.z()));
            }
        }
        for (var point : points) body.add(line(point.from(x, z), NamedTextColor.WHITE));
        if (rescue != null) {
            String name = rescue.name() + ("infected".equals(rescue.state()) ? " · infection" : " · SOS");
            body.add(line(new Bearing(name, rescue.x(), rescue.z()).from(x, z), NamedTextColor.GOLD));
        }
        var drop = plugin.supplyDrops().nearest(x, z);
        if (drop != null) {
            String name = "Largage · " + Durations.clock(drop.expiresAt - plugin.clock().now());
            body.add(line(new Bearing(name, drop.x, drop.z).from(x, z), NamedTextColor.GREEN));
        }
        body.add(line("Le jeu continue. Actualise pour revoir les distances et délais.", NamedTextColor.GRAY));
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
