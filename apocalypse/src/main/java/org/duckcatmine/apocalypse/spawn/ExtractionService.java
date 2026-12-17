package org.duckcatmine.apocalypse.spawn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.city.ExtractionSites;
import org.duckcatmine.apocalypse.scenario.city.ExtractionSites.Site;
import org.duckcatmine.apocalypse.spawn.ExtractionWindow.Consent;
import org.duckcatmine.apocalypse.survival.SupplyDropService;
import org.duckcatmine.apocalypse.teams.TeamService;

/** One rescue crew for the city. Consent is short-lived, and the passenger list only shrinks after launch. */
public final class ExtractionService implements Listener {
    private record Ready(Player player, TeamService.Team team, Consent consent) {}
    private record Passenger(Player player, String run) {}

    private final DuckCatApocalypse plugin;
    private final ExtractionSites sites;
    private final Map<Site, ExtractionBeacon> beacons = new HashMap<>();
    private final Map<Site, Long> nextCall = new HashMap<>();
    private final Map<UUID, Ready> ready = new HashMap<>();
    private final Map<UUID, Passenger> passengers = new LinkedHashMap<>();
    private final BossBar bar = BossBar.bossBar(Component.empty(), 1, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private ExtractionWindow flight;
    private int lastPulse;
    private long nextScan;

    public ExtractionService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        sites = new ExtractionSites(plugin);
    }

    public record Position(int x, int y, int z, String label, int remainingSeconds, int passengers, int radius) {}

    /** Only an active signal belongs on the live map. No per-player or world references leave this thread. */
    public List<Position> snapshot() {
        if (flight == null || passengers.isEmpty()) return List.of();
        int seconds = (int) Math.ceilDiv(flight.remaining(plugin.clock().now()), 1000L);
        if (seconds == 0) return List.of();
        Site site = flight.site();
        return List.of(new Position(site.x(), site.y(), site.z(), site.label(), seconds, passengers.size(), ExtractionSites.RADIUS));
    }

    public boolean participating(UUID player) { return passengers.containsKey(player); }

    /** Keep the pads free of supply crates, even when a parachute was launched before the countdown. */
    public boolean reserved(Location spot) {
        for (Site site : sites.all(spot.getWorld())) {
            if (Math.hypot(spot.getX() - site.x() - 0.5, spot.getZ() - site.z() - 0.5) <= ExtractionSites.RADIUS) return true;
        }
        return false;
    }

    private boolean eligible(Player player) {
        return plugin.sessions().canAssist(player) && player.getGameMode() == GameMode.SURVIVAL
                && player.hasPermission("duckcat.apocalypse.play");
    }

    public void command(Player player, String action) {
        UUID id = player.getUniqueId();
        if (action.equals("annuler")) {
            if (participating(id)) withdraw(player, "Tu renonces à l’extraction.");
            else Text.info(player, ready.remove(id) != null ? "Inscription annulée." : "Tu n’es pas inscrit.");
            return;
        }
        if (!plugin.scenario().isEnabled() || !plugin.clock().running() || !plugin.sessions().isSurvivor(player)) {
            Text.info(player, "Rejoins Ground Zero pour localiser une balise d’extraction.");
            return;
        }
        long now = plugin.clock().now();
        if (flight != null) {
            Text.warn(player, "Extraction en cours · " + flight.site().label() + " · " + Durations.clock(flight.remaining(now))
                    + (participating(id) ? " · /apoc extraction annuler pour renoncer." : " · Inscriptions closes."));
            return;
        }
        if (action.isEmpty()) {
            directions(player);
            return;
        }
        if (!List.of("pret", "prêt", "lancer").contains(action)) {
            Text.info(player, "/apoc extraction [pret|lancer|annuler]");
            return;
        }
        Site site = sites.at(player.getLocation());
        if (site == null) {
            Text.warn(player, "Place-toi à moins de 3 blocs d’une balise dégagée.");
            directions(player);
            return;
        }
        if (plugin.threat().migrating()) {
            Text.warn(player, "Vol suspendu pendant le passage de la horde migratoire.");
            return;
        }
        if (!eligible(player) || !plugin.database().healthy()) {
            Text.warn(player, "Extraction indisponible. Vérifie ta survie et la disponibilité des sauvegardes.");
            return;
        }
        long wait = nextCall.getOrDefault(site, 0L) - now;
        if (wait > 0) {
            Text.warn(player, "La balise se recharge · " + Durations.clock(wait));
            return;
        }
        if (plugin.infections().isInfected(id)) {
            Text.warn(player, "Soigne ton infection avant l’appel.");
            return;
        }
        if (!action.equals("lancer")) {
            var consent = new Consent(site, plugin.sessions().runOf(player), now + ExtractionWindow.READY_MS);
            Ready previous = ready.put(id, new Ready(player, plugin.teams().teamOf(id), consent));
            Text.good(player, "Prêt pour 45 s. Reste près de la balise. Lance le départ ou attends l’appel d’un équipier.");
            if (previous != null && previous.consent().valid(site, consent.run(), now)) return;
            for (Player other : player.getWorld().getPlayers()) {
                if (other != player && plugin.teams().sameTeam(id, other.getUniqueId()) && plugin.sessions().isSurvivor(other))
                    Text.info(other, player.getName() + " est prêt à partir · " + site.label() + " · /apoc extraction lancer");
            }
            return;
        }
        launch(player, site, now);
    }

    private void directions(Player player) {
        Location from = player.getLocation();
        Site site = sites.nearest(from);
        if (site == null) {
            Text.warn(player, "Aucune balise accessible dans la ville.");
            return;
        }
        double dx = site.x() + 0.5 - from.getX(), dz = site.z() + 0.5 - from.getZ();
        Text.good(player, site.label() + " · " + Text.position(site.x(), site.y(), site.z()) + " · "
                + Math.round(Math.hypot(dx, dz)) + " m " + SupplyDropService.direction(dx, dz));
        Text.info(player, "Équipe · /apoc extraction pret près de la balise. Un seul lance le départ, les autres confirment avant.");
        Text.warn(player, "/apoc extraction lancer · Tiens 2 min dans le cercle, sans infection au départ du vol.");
        Text.info(player, "Retour à ton lit avec ton butin · +" + Store.EXTRACTION_POINTS + " points · Schémas de turbine puis de jetpack.");
    }

    private void launch(Player caller, Site site, long now) {
        nextCall.put(site, now + 30_000);
        flight = new ExtractionWindow(site, plugin.scenario().epoch(), now);
        lastPulse = -1;
        board(caller);
        for (Ready candidate : ready.values()) {
            Player player = candidate.player();
            UUID id = player.getUniqueId();
            if (!participating(id) && candidate.team() == plugin.teams().teamOf(id) && plugin.teams().sameTeam(caller.getUniqueId(), id)
                    && candidate.consent().valid(site, plugin.sessions().runOf(player), now) && eligible(player)
                    && !plugin.infections().isInfected(id) && site.equals(sites.at(player.getLocation()))) board(player);
        }
        ready.clear();
        hideBeacons();
        plugin.events().radio("extraction", "extraction", "Extraction lancée · " + site.label() + " · " + passengers.size() + " à évacuer");
        tick();
    }

    private void board(Player player) {
        UUID id = player.getUniqueId();
        passengers.put(id, new Passenger(player, plugin.sessions().runOf(player)));
        plugin.sessions().cancelLeave(player, "extraction");
        plugin.protection().clear(id);
        Text.warn(player, "Alarme déclenchée ! Reste à 7 blocs maximum de la balise pendant 2 minutes. Soigne toute morsure avant le départ.");
        player.showBossBar(bar);
    }

    /** Runs on the same thread as movement and the profile journal. Never catches up missed alarms in a burst. */
    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            if (flight != null || !ready.isEmpty() || !beacons.isEmpty()) stop();
            return;
        }
        long now = plugin.clock().now();
        if (flight == null) {
            if (now >= nextScan) {
                nextScan = now + 1000;
                ready.values().removeIf(candidate -> candidate.consent().until() <= now || !candidate.player().isOnline());
                scan(world);
            }
            return;
        }
        if (flight.epoch() != plugin.scenario().epoch() || !sites.available(world, flight.site())) {
            stop();
            return;
        }
        for (Passenger p : List.copyOf(passengers.values())) {
            if (!valid(p)) withdraw(p.player(), "Extraction perdue. Tu as quitté la zone ou changé de vie.");
        }
        if (flight == null) return;
        long remaining = flight.remaining(now);
        Location center = flight.site().center(world);
        if (remaining == 0) {
            arrive(center);
            return;
        }
        int pulse = (int) ((ExtractionWindow.DURATION_MS - remaining) / 500);
        if (pulse == lastPulse) return;
        boolean second = lastPulse < 0 || lastPulse / 2 != pulse / 2;
        lastPulse = pulse;
        plugin.alarms().extraction(center, pulse, second);
        ExtractionBeacon.signal(center, pulse);
        if (!second) return;
        bar.name(Component.text("Extraction vers ton lit · " + Durations.clock(remaining) + " · En zone " + passengers.size()));
        bar.progress((float) remaining / ExtractionWindow.DURATION_MS);
        plugin.threat().extraction(center, pulse / 2, passengers.values().stream().map(Passenger::player).toList());
        if (pulse / 2 % 10 == 0) for (Passenger p : passengers.values()) {
            if (plugin.infections().isInfected(p.player().getUniqueId())) Text.warn(p.player(), "Infection détectée. Antidote requis avant le départ !");
        }
    }

    private boolean valid(Passenger p) {
        return eligible(p.player()) && p.run().equals(plugin.sessions().runOf(p.player())) && inside(p.player().getLocation());
    }

    private boolean inside(Location at) {
        return flight != null && at.getWorld() == plugin.scenario().world() && flight.contains(at.getX(), at.getY(), at.getZ());
    }

    private void arrive(Location center) {
        var survivors = List.copyOf(passengers.values());
        center.getWorld().playSound(center, Sound.BLOCK_BEACON_ACTIVATE, 3f, 1.1f);
        center.getWorld().spawnParticle(Particle.END_ROD, center.clone().add(0, 3, 0), 120, 2, 3, 2, 0.08);
        ExtractionWindow departing = flight;
        var transfers = new ArrayList<CompletableFuture<Boolean>>();
        try {
            for (Passenger p : survivors) {
                if (!participating(p.player().getUniqueId()) || !valid(p)) continue;
                passengers.remove(p.player().getUniqueId());
                p.player().hideBossBar(bar);
                try {
                    transfers.add(plugin.sessions().extract(p.player(), p.run(), () -> {
                        Location at = p.player().getLocation();
                        return eligible(p.player()) && departing.epoch() == plugin.scenario().epoch()
                                && at.getWorld() == center.getWorld() && departing.contains(at.getX(), at.getY(), at.getZ());
                    }).exceptionally(error -> {
                        plugin.getLogger().log(Level.SEVERE, "Retour au lit interrompu pour " + p.player().getUniqueId(), error);
                        return false;
                    }));
                } catch (RuntimeException error) {
                    plugin.getLogger().log(Level.SEVERE, "Extraction interrompue pour " + p.player().getUniqueId(), error);
                    Text.error(p.player(), "Extraction interrompue. Reconnecte-toi pour vérifier la sauvegarde.");
                }
            }
        } finally {
            stop();
        }
        CompletableFuture.allOf(transfers.toArray(CompletableFuture[]::new)).thenRun(() -> {
            long rescued = transfers.stream().filter(result -> result.join()).count();
            plugin.events().add("extraction", "Vol terminé · " + rescued + " secouru(s)");
        });
    }

    private void withdraw(Player player, String reason) {
        UUID id = player.getUniqueId();
        ready.remove(id);
        if (passengers.remove(id) == null) return;
        player.hideBossBar(bar);
        if (reason != null) Text.warn(player, reason);
        if (passengers.isEmpty()) {
            plugin.events().add("extraction", "Vol annulé · zone abandonnée");
            stop();
        }
    }

    public void stop() {
        for (Passenger p : passengers.values()) {
            p.player().hideBossBar(bar);
            Text.warn(p.player(), "Extraction interrompue. La balise est indisponible.");
        }
        passengers.clear();
        ready.clear();
        hideBeacons();
        if (flight != null) plugin.threat().endExtraction();
        flight = null;
        nextScan = 0;
    }

    private void scan(World world) {
        var players = world.getPlayers();
        if (players.isEmpty()) { hideBeacons(); return; }
        for (Site site : sites.all(world)) {
            Location center = site.center(world);
            boolean visible = players.stream().anyMatch(p -> plugin.sessions().isSurvivor(p)
                    && p.getLocation().distanceSquared(center) <= 48 * 48) && sites.available(world, site);
            var beacon = beacons.get(site);
            if (beacon != null && (!visible || !beacon.valid())) beacons.remove(site).remove();
            if (visible && !beacons.containsKey(site)) beacons.put(site, ExtractionBeacon.show(center));
        }
    }

    private void hideBeacons() {
        beacons.values().forEach(ExtractionBeacon::remove);
        beacons.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction button) || event.getHand() != EquipmentSlot.HAND) return;
        for (var entry : beacons.entrySet()) {
            if (!entry.getValue().button().equals(button)) continue;
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (entry.getKey().equals(sites.at(player.getLocation()))) command(player, player.isSneaking() ? "lancer" : "pret");
            else Text.warn(player, "Approche-toi de la balise.");
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (participating(event.getPlayer().getUniqueId()) && !inside(event.getTo()))
            withdraw(event.getPlayer(), "Tu as quitté le cercle. Extraction perdue.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) { move(event); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(PlayerDeathEvent event) { withdraw(event.getEntity(), null); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent event) { withdraw(event.getPlayer(), null); }

    public String siteTest(World world) { return sites.selfTest(world); }

    public String signalTest(Location at) {
        var marker = ExtractionBeacon.show(at);
        try {
            if (!marker.valid()) throw new IllegalStateException("Balise invisible");
            long before = plugin.noise().emitted();
            for (int i = 0; i <= 8; i++) {
                ExtractionBeacon.signal(at, i);
                plugin.alarms().extraction(at, i, i % 2 == 0);
            }
            if (plugin.noise().emitted() != before + 5) throw new IllegalStateException("Cadence de la sirène incorrecte");
        } finally {
            marker.remove();
        }
        if (marker.valid()) throw new IllegalStateException("Balise persistante");
        return "Balise retirée, fusée visible et cinq impulsions sonores";
    }
}
