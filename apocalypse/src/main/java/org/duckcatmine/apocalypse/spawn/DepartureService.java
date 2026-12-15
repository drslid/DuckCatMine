package org.duckcatmine.apocalypse.spawn;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.session.SessionService;

/** Optional shared lobby. Inventories are untouched until the common countdown has finished. */
public final class DepartureService implements Listener {
    private static final int SECONDS = 5;
    private final DuckCatApocalypse plugin;
    private final DepartureGroup group = new DepartureGroup();
    private BukkitTask timer;

    private static final class Menu implements InventoryHolder {
        Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    public DepartureService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    private boolean eligible(Player player) {
        return player != null && player.isOnline() && !player.isDead() && !plugin.sessions().isJoining(player)
                && player.hasPermission("duckcat.apocalypse.play")
                && plugin.sessions().profile(player) == SessionService.Profile.CLASSIC
                && !plugin.scenario().isScenarioWorld(player.getWorld());
    }

    public void open(Player player) {
        if (!eligible(player)) {
            Text.error(player, "Quitte d'abord Ground Zero pour préparer un nouveau départ, ou attends la préparation en cours.");
            return;
        }
        Menu menu = new Menu();
        menu.inventory = Bukkit.createInventory(menu, 36, Component.text("Ground Zero · Votre départ"));
        menu.inventory.setItem(10, item(Material.COMPASS, "Départ solo", "Reprendre ta vie ou te réveiller dans une maison."));
        menu.inventory.setItem(12, item(Material.CAMPFIRE, "Attendre le groupe", "Chacun se réveille chez soi. Retrouvez-vous au GPS.", "En attente : " + names()));
        menu.inventory.setItem(14, item(Material.CLOCK, "Lancer le départ · 5 secondes", "Compte à rebours commun à tout le groupe.", "Destination : " + targetName()));
        menu.inventory.setItem(16, item(Material.BARRIER, "Quitter la salle d'attente", "Ta survie habituelle reste intacte."));
        player.openInventory(menu.inventory);
    }

    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        stack.editMeta(meta -> {
            meta.displayName(Component.text(name, NamedTextColor.GREEN));
            meta.lore(java.util.Arrays.stream(lore).map(s -> Component.text(s, NamedTextColor.GRAY)).toList());
        });
        return stack;
    }

    public void join(Player player) {
        if (!eligible(player) || !plugin.scenario().isEnabled() || plugin.scenario().world() == null) {
            Text.error(player, "Départ indisponible : reste hors de Ground Zero et vérifie qu'il est ouvert.");
            return;
        }
        if (!group.join(player.getUniqueId())) {
            Text.error(player, "Le départ est déjà en préparation. Attends le prochain groupe.");
            return;
        }
        inform(player.getName() + " rejoint le départ. Groupe : " + names() + ". Destination : " + targetName()
                + ". /apocalypse start pour lancer le compte à rebours.");
        plugin.status().tick();
        open(player);
    }

    public boolean queued(Player player) { return group.members().contains(player.getUniqueId()); }

    public void leave(Player player) {
        group.remove(player.getUniqueId());
        player.clearTitle();
        if (group.members().isEmpty()) stopTimer();
        Text.info(player, "Tu as quitté le départ groupé. Rien n'a changé dans ton inventaire.");
        inform(player.getName() + " a quitté le groupe.");
        plugin.status().tick();
    }

    public String start(String actor) {
        if (group.phase() != DepartureGroup.Phase.WAITING) return "Le compte à rebours est déjà en préparation.";
        prune();
        if (group.members().isEmpty()) return "Aucun joueur dans la salle d'attente. /apocalypse join pour la rejoindre.";
        if (!plugin.scenario().isEnabled() || plugin.scenario().world() == null || !plugin.database().healthy()) return "Ground Zero n'est pas prêt.";
        long token = group.prepare();
        if (!group.countdown(token, SECONDS)) return "Départ annulé.";
        plugin.events().add("departure", "Départ groupé lancé par " + actor + " · " + names());
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::countdown, 0, 20);
        plugin.status().tick();
        return null;
    }

    private void prune() {
        for (UUID id : group.members()) if (!eligible(Bukkit.getPlayer(id))) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) player.clearTitle();
            group.remove(id);
        }
    }

    private void countdown() {
        prune();
        if (group.members().isEmpty()) { stopTimer(); return; }
        if (!plugin.scenario().isEnabled() || !plugin.database().healthy()) { cancel("Ground Zero n'est plus disponible."); return; }
        int seconds = group.seconds();
        if (seconds == 0) {
            List<UUID> members = group.members();
            stopTimer();
            group.cancel();
            for (UUID id : members) {
                Player player = Bukkit.getPlayer(id);
                if (!eligible(player)) continue;
                player.clearTitle();
                // Only the clock is shared. Each participant uses the normal private profile and bedroom path.
                plugin.sessions().join(player);
            }
            plugin.status().tick();
            return;
        }
        for (UUID id : group.members()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            player.closeInventory();
            player.showTitle(Title.title(Component.text(String.valueOf(seconds), NamedTextColor.GREEN),
                    Component.text("Départ simultané · " + targetName(), NamedTextColor.GRAY),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, .6f, seconds == 1 ? 1.6f : 1f);
        }
        group.elapseSecond();
    }

    public void cancel(String reason) {
        inform("Départ annulé : " + reason);
        for (UUID id : group.members()) { Player player = Bukkit.getPlayer(id); if (player != null) player.clearTitle(); }
        group.cancel();
        stopTimer();
        plugin.status().tick();
    }

    public void stop() { group.cancel(); stopTimer(); }
    private void stopTimer() { if (timer != null) { timer.cancel(); timer = null; } }
    private void inform(String text) { for (UUID id : group.members()) { Player p = Bukkit.getPlayer(id); if (p != null) Text.info(p, text); } }
    private String names() { return group.members().stream().map(Bukkit::getPlayer).filter(java.util.Objects::nonNull).map(Player::getName).collect(java.util.stream.Collectors.joining(", ")); }
    private String targetName() { return "chambres séparées"; }

    public Map<String, Object> snapshot() {
        return Map.of("phase", group.phase().name().toLowerCase(Locale.ROOT), "seconds", group.seconds(), "target", targetName(),
                "members", group.members().stream().map(Bukkit::getPlayer).filter(java.util.Objects::nonNull).map(Player::getName).toList());
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != menu.inventory) return;
        int slot = event.getRawSlot();
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            if (slot == 10) {
                if (group.phase() != DepartureGroup.Phase.WAITING && queued(player)) { Text.error(player, "Quitte d'abord le départ en cours."); return; }
                group.remove(player.getUniqueId());
                plugin.sessions().join(player);
            } else if (slot == 12) join(player);
            else if (slot == 14) {
                if (!queued(player)) { Text.error(player, "Rejoins d'abord la salle d'attente."); return; }
                String error = start(player.getName()); if (error != null) Text.error(player, error);
            } else if (slot == 16) leave(player);
        });
    }
    @EventHandler public void onDrag(InventoryDragEvent event) { if (event.getView().getTopInventory().getHolder(false) instanceof Menu) event.setCancelled(true); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { group.remove(event.getPlayer().getUniqueId()); if (group.members().isEmpty()) stopTimer(); }
}
