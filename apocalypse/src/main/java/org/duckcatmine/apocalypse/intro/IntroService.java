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
import org.duckcatmine.apocalypse.persistence.Store;

/** First-person wake-up played in the selected room. All sounds are private and do not attract mobs. */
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

    public boolean seen(UUID player) {
        return plugin.database().call(c -> Store.introSeen(c, player));
    }

    public boolean playing(Player player) {
        return playing.containsKey(player.getUniqueId());
    }

    public void wake(Player player) {
        stop(player, false);
        if (!enabled()) return;
        if (!seen(player.getUniqueId())) {
            street(player);
            play(player);
        }
        else {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_BREATH, SoundCategory.PLAYERS, .65f, .8f);
            player.playSound(player.getLocation().add(3, 0, 2), Sound.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, .3f, .7f);
        }
    }

    private void street(Player player) {
        var world=player.getWorld();
        if(!plugin.scenario().generatedCity()) return;
        var city=org.duckcatmine.apocalypse.scenario.city.CityLayout.of(world);
        if(!city.estuary()) return;
        int x=player.getLocation().getBlockX(), z=player.getLocation().getBlockZ();
        for(int r=4;r<=40;r++) for(int i=-r;i<=r;i++) for(int edge=0;edge<4;edge++) {
            int u=x+(edge<2?i:edge==2?-r:r),v=z+(edge<2?edge==0?-r:r:i);
            if(!world.isChunkLoaded(u>>4,v>>4) || !city.roadway(u,v)) continue;
            var at=new Location(world,u+.5,city.groundY(u,v)+1,v+.5,player.getYaw(),0);
            var b=at.getBlock();
            if(b.getType().isAir() && b.getRelative(0,1,0).getType().isAir() && b.getRelative(0,-1,0).getType().isSolid()
                    && plugin.placed().claimsAt(at).isEmpty() && !plugin.vehicles().occupiesColumn(at,2)
                    && world.getWorldBorder().isInside(at) && plugin.sessions().teleport(player,at)) return;
        }
    }

    private void play(Player player) {
        stop(player, false);
        UUID id = player.getUniqueId();
        String life = plugin.sessions().runOf(player);
        player.sendMessage(Component.text("[Passer le réveil]", NamedTextColor.GRAY)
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
                    title(player, "GROUND ZERO", "2060 · Dans la rue, tu es à découvert. Abrite-toi !", NamedTextColor.DARK_RED);
                }
                case 1 -> Text.info(player,"Radio • On a évacué l’estuaire il y a neuf ans. Il reste quelques voix sur cette fréquence.");
                case 4 -> Text.info(player,"Radio • Les habitants mordus se relèvent. D’autres créatures rôdent sous les voies. Trouve un abri, vite !");
                case 5 -> Text.info(player,"Dans une station, utilise /apoc metro express pour gagner la périphérie.");
                case 2 -> player.playSound(at.add(-4, 0, 3), Sound.ENTITY_ZOMBIE_AMBIENT, SoundCategory.HOSTILE, .4f, .75f);
                case 3 -> {
                    player.playSound(at, Sound.BLOCK_NOTE_BLOCK_BIT, SoundCategory.PLAYERS, .3f, 1.65f);
                    title(player, "GPS", "Orange · ton lit      Bleu · les survivants", NamedTextColor.GOLD);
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
