package org.duckcatmine.apocalypse.spawn;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.scenario.city.ExtractionSites;

/** The pad stays walkable, including in an existing city. No block or firework entity is placed. */
record ExtractionBeacon(Interaction button, ItemDisplay icon, TextDisplay label) {
    private static final Particle.DustOptions RED = new Particle.DustOptions(Color.fromRGB(255, 54, 35), 1.6f);
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(255, 188, 50), 1.3f);

    static ExtractionBeacon show(Location at) {
        var world = at.getWorld();
        var label = world.spawn(at.clone().add(0, 1.35, 0), TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setBillboard(Display.Billboard.CENTER);
            e.setBrightness(new Display.Brightness(15, 15));
            e.text(Component.text("✦ EXTRACTION · 02:00\n", NamedTextColor.GOLD)
                    .append(Component.text("Retour à ton lit avec ton butin\n", NamedTextColor.AQUA))
                    .append(Component.text("Clic droit · prêt\nMaj + clic droit · lancer", NamedTextColor.WHITE)));
        });
        var icon = world.spawn(at.clone().add(0, 0.55, 0), ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setItemStack(new ItemStack(Material.BEACON));
            e.setGlowing(true);
            e.setGlowColorOverride(Color.ORANGE);
        });
        var button = world.spawn(at, Interaction.class, e -> {
            e.setPersistent(false);
            e.setInteractionWidth(1.3f);
            e.setInteractionHeight(1.4f);
            e.setResponsive(true);
        });
        return new ExtractionBeacon(button, icon, label);
    }

    boolean valid() { return button.isValid() && icon.isValid() && label.isValid(); }

    void remove() {
        button.remove();
        icon.remove();
        label.remove();
    }

    /** A red flare rises over the pad every 30 seconds. Only the signal is visible at long range. */
    static void signal(Location at, int halfSeconds) {
        var world = at.getWorld();
        int step = halfSeconds % 60;
        double height = Math.min(34, 3 + step * 4);
        var flare = at.clone().add(0, height, 0);
        world.spawnParticle(Particle.DUST, flare, 12, 0.35, 0.4, 0.35, 0, RED, true);
        world.spawnParticle(Particle.END_ROD, flare, step == 8 ? 35 : 4, 0.15, 0.2, 0.15, step == 8 ? 0.25 : 0.03, null, true);
        if (step <= 8) world.spawnParticle(Particle.FIREWORK, flare.clone().subtract(0, 1.8, 0), 16, 0.12, 1.1, 0.12, 0.01);
        for (int i = 0; i < 32; i++) {
            double angle = (i + (halfSeconds % 2) * 0.5) * Math.PI / 16;
            world.spawnParticle(Particle.DUST, at.getX() + ExtractionSites.RADIUS * Math.cos(angle), at.getY() + 0.25,
                    at.getZ() + ExtractionSites.RADIUS * Math.sin(angle), 1, 0, 0, 0, 0, halfSeconds < 180 ? GOLD : RED);
        }
    }
}
