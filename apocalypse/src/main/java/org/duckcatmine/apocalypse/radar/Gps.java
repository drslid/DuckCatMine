package org.duckcatmine.apocalypse.radar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Private bearings shared by the resource-pack dial, plain HUD, /apoc gps and older handheld maps. */
record Gps(Integer bed, List<Contact> players) {
    static final int ORANGE = 0xffaa32, BLUE = 0x4fb4ff;
    record Contact(String name, int direction) {}

    static Gps read(DuckCatApocalypse plugin, Player viewer) {
        Location at = viewer.getLocation();
        Location bed = plugin.beds().marker(viewer.getUniqueId(), at.getWorld());
        List<Contact> contacts = new ArrayList<>();
        for (Player other : at.getWorld().getPlayers()) {
            if (other.equals(viewer) || !plugin.sessions().canAssist(other) || !viewer.canSee(other)
                    || other.isInvisible() || other.hasPotionEffect(PotionEffectType.INVISIBILITY)) continue;
            contacts.add(new Contact(other.getName(), direction(at, other.getLocation())));
        }
        contacts.sort(Comparator.comparing(Contact::name));
        return new Gps(bed == null ? null : direction(at, bed), contacts);
    }

    private static int direction(Location at, Location to) {
        return RadarMath.bearing(to.getX() - at.getX(), to.getZ() - at.getZ(), at.getYaw());
    }

    /** The chat command always names everyone. Group bearings on the plain HUD if the names would overflow. */
    Component text(boolean compact) {
        var line = Component.text().append(Component.text("GPS", NamedTextColor.GRAY));
        if (bed != null) line.append(Component.text("  " + RadarMath.symbol(bed) + " Lit", TextColor.color(ORANGE)));
        if (compact && players.stream().mapToInt(p -> p.name().length() + 5).sum() > 22) {
            players.stream().map(p -> RadarMath.symbol(p.direction())).distinct()
                    .forEach(arrow -> line.append(Component.text(" " + arrow, TextColor.color(BLUE))));
        } else {
            for (Contact p : players)
                line.append(Component.text("  " + RadarMath.symbol(p.direction()) + " " + p.name(), TextColor.color(BLUE)));
        }
        return line.build();
    }
}
