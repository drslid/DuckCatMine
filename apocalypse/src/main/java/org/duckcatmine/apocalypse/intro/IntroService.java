package org.duckcatmine.apocalypse.intro;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.persistence.Store;

/** First arrival on a loaded street. Later wakes keep their bed. All sounds are private and do not attract mobs. */
public final class IntroService implements Listener {
    private static final int LENGTH = 6;

    private final DuckCatApocalypse plugin;
    private final Map<UUID, BukkitTask> playing = new HashMap<>();

    public IntroService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.settings().play().intro();
    }

    public boolean playing(Player player) {
        return playing.containsKey(player.getUniqueId());
    }

    public void wake(Player player) {
        wake(player,false);
    }

    public void wake(Player player, boolean first) {
        stop(player, false);
        if (!enabled()) return;
        if (first) {
            street(player);
            play(player);
        }
        else {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_BREATH, SoundCategory.PLAYERS, .65f, .8f);
            player.playSound(player.getLocation().add(3, 0, 2), Sound.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, .3f, .7f);
        }
    }

    public record Approach(int x, int z) {}

    /** Plan only. Loading the selected chunk is the responsibility of BedSpawns. */
    public static Approach approach(CityLayout city, int x, int z) {
        return findRoad(city, x, z, point -> true);
    }

    private static Approach findRoad(CityLayout city, int x, int z, java.util.function.Predicate<Approach> usable) {
        if (!city.estuary()) return null;
        for (int r = 4; r <= 40; r++) {
            for (int edge = 0; edge < 4; edge++) {
                for (int i = -r; i < r; i++) {
                    int u = x + switch (edge) { case 0 -> i; case 1 -> r; case 2 -> -i; default -> -r; };
                    int v = z + switch (edge) { case 0 -> -r; case 1 -> i; case 2 -> r; default -> -i; };
                    if (!city.roadway(u,v)) continue;
                    var point = new Approach(u,v);
                    if (usable.test(point)) return point;
                }
            }
        }
        return null;
    }

    private void street(Player player) {
        if (!plugin.scenario().generatedCity()) return;
        var world = player.getWorld();
        var city = CityLayout.of(world);
        var bed = player.getLocation();
        findRoad(city, bed.getBlockX(), bed.getBlockZ(), point -> {
            int u = point.x(), v = point.z();
            if (!world.isChunkLoaded(u >> 4, v >> 4)) return false;
            var at = new Location(world,u+.5,city.groundY(u,v)+1,v+.5,player.getYaw(),0);
            var b = at.getBlock();
            return b.getType().isAir() && b.getRelative(0,1,0).getType().isAir()
                    && b.getRelative(0,-1,0).getType().isSolid() && plugin.placed().claimsAt(at).isEmpty()
                    && !plugin.vehicles().occupiesColumn(at,2) && world.getWorldBorder().isInside(at)
                    && world.getNearbyPlayers(at, 2).stream().noneMatch(other -> other != player)
                    && plugin.sessions().teleport(player,at);
        });
    }

    private void play(Player player) {
        stop(player, false);
        UUID id = player.getUniqueId();
        String life = plugin.sessions().runOf(player);
        String district = plugin.scenario().generatedCity()
                ? CityLayout.of(player.getWorld()).district(player.getLocation().getBlockX(),player.getLocation().getBlockZ())
                : "Périmètre de quarantaine";
        player.sendMessage(Component.text("[Passer la transmission]", NamedTextColor.GRAY)
                .clickEvent(ClickEvent.runCommand("/apocalypse intro skip")));
        int[] second = {0};
        BukkitTask task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.isDead() || !plugin.sessions().isSurvivor(player)
                    || !plugin.scenario().isEnabled() || !java.util.Objects.equals(life, plugin.sessions().runOf(player))) {
                stop(player, false);
                return;
            }
            Location at = player.getLocation();
            switch (second[0]++) {
                case 0 -> {
                    player.playSound(at, Sound.ENTITY_PLAYER_BREATH, SoundCategory.PLAYERS, .9f, .75f);
                    title(player, "GROUND ZERO", "2060 · " + district + " · Mets-toi à couvert", NamedTextColor.DARK_RED);
                }
                case 1 -> Text.info(player,"Radio • Ici le dernier poste de secours. Neuf ans depuis l’évacuation. On est encore quelques-uns.");
                case 4 -> Text.info(player,"Radio • Les mordus se relèvent. Sous les voies, il y a autre chose. Ferme la porte et reste silencieux.");
                case 5 -> Text.info(player,"Suis la flèche orange. Un clic droit sur un autre lit change ton point de retour.");
                case 2 -> player.playSound(at.add(-4, 0, 3), Sound.ENTITY_ZOMBIE_AMBIENT, SoundCategory.HOSTILE, .4f, .75f);
                case 3 -> {
                    player.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, SoundCategory.PLAYERS, .3f, 1.65f);
                    title(player, "GPS", "Orange · ton abri    Bleu · survivants", NamedTextColor.GOLD);
                }
                case LENGTH -> stop(player, true);
            }
        }, 0L, 20L);
        playing.put(id, task);
    }

    public boolean skip(Player player) {
        if (!playing(player)) return false;
        stop(player, true);
        return true;
    }

    private void stop(Player player, boolean completed) {
        BukkitTask current = playing.remove(player.getUniqueId());
        if (current == null) return;
        current.cancel();
        if (!player.isOnline()) return;
        player.clearTitle();
        if (!completed) return;
        UUID id = player.getUniqueId();
        plugin.database().submit(c -> {
            Store.setIntroSeen(c, id);
            return null;
        });
    }

    private static void title(Player player, String title, String subtitle, NamedTextColor color) {
        player.showTitle(Title.title(Component.text(title, color), Component.text(subtitle, NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(1900), Duration.ofMillis(500))));
    }

    public void replay(Player player) {
        Location bed = plugin.beds().marker(player.getUniqueId(), player.getWorld());
        if (!plugin.sessions().canAssist(player) || bed == null || bed.distanceSquared(player.getLocation()) > 4
                || plugin.infections().isInfected(player.getUniqueId())) {
            Text.error(player, "Le réveil se rejoue près de ton lit, sans infection.");
            return;
        }
        play(player);
    }

    @EventHandler
    public void onWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        stop(event.getPlayer(), false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        stop(event.getPlayer(), false);
    }
}
