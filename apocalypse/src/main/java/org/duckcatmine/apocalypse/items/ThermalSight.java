package org.duckcatmine.apocalypse.items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Private thermal returns. No global glowing flag or scoreboard team. */
final class ThermalSight {
    static final int RANGE = 64, CONTACTS = 24;
    private static final int ACTIVE = 18_000, CYCLE = 24_000;
    private final List<TextDisplay> markers = new ArrayList<>();
    private final BossBar battery = BossBar.bossBar(Component.empty(), 1, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);

    static boolean active(long now) { return Math.floorMod(now, CYCLE) < ACTIVE; }

    static float energy(long now) {
        int phase = Math.floorMod(now, CYCLE);
        return phase < ACTIVE ? (ACTIVE - phase) / (float) ACTIVE : (phase - ACTIVE) / (float) (CYCLE - ACTIVE);
    }

    void update(DuckCatApocalypse plugin, Player player) {
        long now = plugin.clock().now();
        battery.progress(energy(now));
        if (!active(now)) {
            trim(0);
            battery.color(BossBar.Color.BLUE).name(Component.text("IR · recharge · " + (CYCLE - Math.floorMod(now,CYCLE) + 999)/1000 + " s"));
        } else {
            var origin = player.getLocation();
            var contacts = player.getWorld().getNearbyEntitiesByType(Mob.class, origin, RANGE).stream()
                    .filter(m -> m.isValid() && !m.isDead() && plugin.mobs().isScenarioMob(m)
                            && m.getLocation().distanceSquared(origin) <= RANGE * RANGE)
                    .sorted(Comparator.comparingDouble(m -> m.getLocation().distanceSquared(origin)))
                    .limit(CONTACTS).toList();
            trim(contacts.size());
            for (int i = 0; i < contacts.size(); i++) {
                Mob mob = contacts.get(i);
                if (markers.size() == i) markers.add(null);
                var marker = markers.get(i);
                if (marker == null || !marker.isValid()) {
                    marker = create(mob);
                    markers.set(i, marker);
                    player.showEntity(plugin, marker);
                }
                var at = mob.getEyeLocation();
                marker.teleport(at);
                int distance = (int)Math.round(origin.distance(mob.getLocation()));
                var color = distance <= 12 ? NamedTextColor.WHITE : distance <= 32 ? NamedTextColor.YELLOW : NamedTextColor.RED;
                String shape = mob.getHeight() < 1.2 ? "▰" : mob.getHeight() > 2.2 ? "▲" : "◆";
                var text = Component.text(shape + " " + distance + " m", color);
                if (!text.equals(marker.text())) marker.text(text);
            }
            battery.color(BossBar.Color.YELLOW).name(Component.text("IR · " + contacts.size() + " / " + CONTACTS + " · " + RANGE + " m"));
        }
        player.showBossBar(battery);
    }

    static TextDisplay create(Mob mob) {
        return mob.getWorld().spawn(mob.getEyeLocation(), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setSeeThrough(true);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(140, 21, 6, 21));
        });
    }

    private void trim(int size) {
        while (markers.size() > size) markers.removeLast().remove();
    }

    void close(Player player) {
        if (player != null) player.hideBossBar(battery);
        trim(0);
    }
}
