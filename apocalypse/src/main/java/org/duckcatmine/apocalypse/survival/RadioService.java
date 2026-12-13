package org.duckcatmine.apocalypse.survival;

import static org.duckcatmine.apocalypse.survival.RadioMission.*;
import static org.duckcatmine.apocalypse.survival.SurvivalJournal.button;
import static org.duckcatmine.apocalypse.survival.SurvivalJournal.line;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Landmark;

/** Opt-in receiver. All cues are private to the listener. No block, chunk, item or entity changes. */
public final class RadioService implements Listener {
    private static final String TITLE = "Les voix de la ligne 7";
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Receiver> active = new HashMap<>();

    private static final class Receiver {
        final String run;
        final List<Landmark> stops;
        final Tuning tuning = new Tuning();
        final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        int step;
        int tone = -1;

        Receiver(String run, List<Landmark> stops, int step) {
            this.run = run;
            this.stops = stops;
            this.step = step;
        }
    }

    public RadioService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private boolean eligible(Player player) {
        return plugin.scenario().isEnabled() && plugin.clock().running() && plugin.sessions().isSurvivor(player)
                && !player.isDead() && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player)
                && player.getGameMode() == GameMode.SURVIVAL && player.getWorld().getGenerator() instanceof GroundZeroGenerator;
    }

    private List<Landmark> stops(World world) {
        var home = plugin.settings().refuge();
        return route(CityLayout.of(world.getSeed()), home.centerX(), home.centerZ());
    }

    /** Private dispatch, independent of the player's progress or tuning on line 7. */
    public void sendPrivate(Player player, String message) {
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.45f, 0.75f);
        player.sendMessage(Component.text("Radio privée · Administration  ", NamedTextColor.AQUA)
                .append(Component.text(message, NamedTextColor.WHITE)));
    }

    /** The alert is heard only by connected Ground Zero survivors. It is not a NoiseService stimulus. */
    public int broadcast(String author, String message) {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled()) return 0;
        var announcement = Component.text("📻 Urgence · " + author + "  ", NamedTextColor.GOLD)
                .append(Component.text(message, NamedTextColor.WHITE));
        int sent = 0;
        for (Player listener : world.getPlayers()) {
            if (!plugin.sessions().isSurvivor(listener) || !listener.isOnline() || plugin.sessions().isTransitioning(listener)) continue;
            listener.playSound(listener.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.75f, 1.25f);
            listener.sendMessage(announcement);
            sent++;
        }
        if (sent > 0) plugin.events().radio("broadcast", "broadcast", author + " · " + message);
        return sent;
    }

    // A paper-based receiver has no native right-click action in the air.
    @EventHandler
    public void onReceiver(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick()
                || event.useItemInHand() == Event.Result.DENY || !plugin.items().is(event.getItem(), ItemRegistry.RADIO)
                || !plugin.sessions().isSurvivor(event.getPlayer())) return;
        event.setCancelled(true);
        command(event.getPlayer(), "");
    }

    public void command(Player player, String action) {
        if (action.equalsIgnoreCase("pause")) {
            if (detach(player)) Text.info(player, "Radio coupée. Reprends tes enregistrements avec /apoc radio.");
            else Text.info(player, "La radio est déjà coupée.");
            return;
        }
        String run = plugin.sessions().runOf(player);
        if (!eligible(player) || run == null) {
            Text.info(player, "La ligne 7 se capte en survie dans la ville de Ground Zero, après l’introduction.");
            return;
        }
        var stops = stops(player.getWorld());
        if (stops.isEmpty() || stops.stream().anyMatch(stop -> !inside(player.getWorld(), stop))) {
            Text.info(player, "La ligne 7 dépasse les limites de cette ville. Réception impossible.");
            return;
        }
        var receiver = active.get(player.getUniqueId());
        if (receiver != null && !receiver.run.equals(run)) {
            detach(player);
            receiver = null;
        }
        int step;
        try {
            step = receiver != null ? receiver.step : plugin.database().call(c -> RadioMission.read(c, run));
        } catch (PersistenceException error) {
            Text.error(player, "Impossible de relire les enregistrements. Réessaie plus tard.");
            return;
        }
        Location here = player.getLocation();
        if (action.equalsIgnoreCase("suivre") && step < STEPS) {
            if (receiver == null) {
                receiver = new Receiver(run, stops, step);
                active.put(player.getUniqueId(), receiver);
                player.showBossBar(receiver.bar);
                player.playSound(here, Sound.BLOCK_NOTE_BLOCK_BIT, 0.45f, 0.75f);
            }
            Text.good(player, bearing(stops.get(step), here));
            Text.info(player, "Accroupis-toi 3 s sur place. /apoc radio pour relire les messages ou couper la radio.");
            return;
        }
        player.showDialog(journal(stops, step, here, receiver != null));
    }

    private static boolean inside(World world, Landmark stop) {
        return world.getWorldBorder().isInside(new Location(world, stop.x() + .5, 65, stop.z() + .5));
    }

    private static String bearing(Landmark stop, Location here) {
        return new SurvivalJournal.Bearing(stop.label(), stop.x(), stop.z()).from(here.getBlockX(), here.getBlockZ());
    }

    private static Dialog journal(List<Landmark> stops, int step, Location here, boolean tracking) {
        List<DialogBody> body = new ArrayList<>();
        body.add(line("87,7 MHz  ·  " + step + "/" + STEPS + " enregistrements", NamedTextColor.AQUA));
        if (step < STEPS) {
            if (step == 0) body.add(line("Le dernier bus n’est jamais rentré au dépôt. Trois postes diffusent encore le trajet de Jeanne, sa conductrice.", NamedTextColor.WHITE));
            body.add(line("Prochain signal · " + bearing(stops.get(step), here), NamedTextColor.YELLOW));
            body.add(line((tracking ? "" : "Active le suivi. ") + (step + 1 == STEPS ? "Au refuge" : "À " + RANGE + " m ou moins")
                    + ", reste accroupi 3 s pour enregistrer. Reçois " + REWARD + " points au dernier arrêt.", NamedTextColor.GRAY));
        } else body.add(line("Ligne complète · +" + REWARD + " points acquis pour cette vie.", NamedTextColor.GREEN));
        for (int i = 0; i < step; i++) {
            Message message = STORY.get(i);
            body.add(line(message.title() + " · " + stops.get(i).label(), NamedTextColor.GOLD));
            body.add(line("« " + message.text() + " »", NamedTextColor.WHITE));
        }
        var action = step == STEPS ? button("Compétences", "skills") : tracking ? button("Couper la radio", "radio pause")
                : button(step == 0 ? "Suivre la ligne" : "Reprendre", "radio suivre");
        return SurvivalJournal.dialog(TITLE, body, List.of(action, button("Carnet", "carnet")));
    }

    /** Exercise the live Paper API without starting a quest. */
    public String selfTest(World world) {
        var stops = stops(world);
        if (stops.size() != STEPS) throw new IllegalStateException("Ligne 7 incomplète");
        for (int i = 0; i <= STEPS; i++) journal(stops, i, world.getSpawnLocation(), i > 0);
        return STEPS + " arrêts, dialogues de départ, d’écoute et de fin";
    }

    /** Four samples per second, only for players who switched their receiver on. */
    public void tick() {
        var iterator = active.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Player player = plugin.getServer().getPlayer(entry.getKey());
            Receiver receiver = entry.getValue();
            if (player != null && eligible(player) && receiver.run.equals(plugin.sessions().runOf(player))
                    && update(player, receiver)) continue;
            if (player != null) player.hideBossBar(receiver.bar);
            iterator.remove();
        }
    }

    private boolean update(Player player, Receiver receiver) {
        Landmark stop = receiver.stops.get(receiver.step);
        if (!inside(player.getWorld(), stop)) {
            Text.warn(player, "Signal hors de la frontière. Le suivi est suspendu.");
            return false;
        }
        Location here = player.getLocation();
        double dx = stop.x() + .5 - here.getX(), dz = stop.z() + .5 - here.getZ();
        double distance = Math.hypot(dx, dz);
        boolean near = receiver.step + 1 == STEPS ? plugin.scenario().inRefuge(here) : distance <= RANGE;
        boolean listening = player.isSneaking() && !player.isInsideVehicle();
        int elapsed = receiver.tuning.listen(plugin.clock().now(), near, listening);
        if (elapsed == HOLD_MS) return capture(player, receiver);
        String prompt = !near ? Math.round(distance) + " m " + SupplyDropService.direction(dx, dz)
                : !listening ? "Accroupis-toi 3 s" : "Réception · " + (3 - elapsed / 1000) + " s";
        String label = "Ligne 7 · " + (receiver.step + 1) + "/" + STEPS + " · " + stop.label() + " · " + prompt;
        receiver.bar.name(Component.text(label)).color(near ? BossBar.Color.GREEN : BossBar.Color.BLUE)
                .progress(near ? (float) elapsed / HOLD_MS : (float) (1 / (1 + distance / 80)));
        int tone = !near ? -1 : !listening ? 0 : 1 + elapsed / 1000;
        if (tone != receiver.tone && tone >= 0)
            player.playSound(here, Sound.BLOCK_NOTE_BLOCK_BIT, 0.35f, 0.65f + tone * 0.25f);
        receiver.tone = tone;
        if (near) {
            double angle = 2 * Math.PI * elapsed / HOLD_MS;
            player.spawnParticle(Particle.END_ROD, here.add(Math.cos(angle), .55, Math.sin(angle)), 2, .06, .08, .06, 0);
        } else if (distance < 64) {
            player.spawnParticle(Particle.END_ROD, here.add(2 * dx / distance, 1, 2 * dz / distance), 1, 0, 0, 0, 0);
        }
        return true;
    }

    private boolean capture(Player player, Receiver receiver) {
        try {
            if (!plugin.progress().recordRadio(player, receiver.run, receiver.step)) {
                Text.warn(player, "La fréquence a changé. Rouvre /apoc radio.");
                return false;
            }
        } catch (PersistenceException error) {
            Text.error(player, "Enregistrement impossible. Reprends la mission avec /apoc radio.");
            return false;
        }
        Message message = STORY.get(receiver.step++);
        // The child's two short whistles return at the station and at the refuge.
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.55f, 1.4f);
        if (receiver.step >= STEPS - 1) {
            UUID id = player.getUniqueId();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                Player listener = plugin.getServer().getPlayer(id);
                if (listener != null && eligible(listener) && receiver.run.equals(plugin.sessions().runOf(listener)))
                    listener.playSound(listener.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.55f, 1.6f);
            }, 5L);
        }
        player.sendMessage(Component.text("[87,7 MHz] " + message.title(), NamedTextColor.AQUA));
        player.sendMessage(Component.text("« " + message.text() + " »", NamedTextColor.WHITE));
        if (receiver.step == STEPS) {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.1f);
            player.sendMessage(Component.text("Ligne 7 · +" + REWARD + " points  ", NamedTextColor.GREEN)
                    .append(Component.text("[Compétences]", NamedTextColor.YELLOW).clickEvent(ClickEvent.runCommand("/apocalypse skills"))));
            return false;
        }
        receiver.tuning.listen(0, false, false);
        receiver.tone = -1;
        Text.good(player, bearing(receiver.stops.get(receiver.step), player.getLocation()));
        return true;
    }

    private boolean detach(Player player) {
        var receiver = active.remove(player.getUniqueId());
        if (receiver == null) return false;
        player.hideBossBar(receiver.bar);
        return true;
    }

    @EventHandler public void quit(PlayerQuitEvent event) { detach(event.getPlayer()); }
    @EventHandler public void leave(PlayerChangedWorldEvent event) { detach(event.getPlayer()); }

    public void stop() {
        for (Player player : plugin.getServer().getOnlinePlayers()) detach(player);
        active.clear();
    }
}
