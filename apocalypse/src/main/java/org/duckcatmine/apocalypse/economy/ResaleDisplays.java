package org.duckcatmine.apocalypse.economy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.duckcatmine.apocalypse.scenario.city.ResaleSites.Site;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Temporary wall-mounted counters. Only the live interaction entity can identify a sale point. */
final class ResaleDisplays {
    private static final TextColor GREEN = TextColor.color(0x74ffac);
    private static final Color SIGN = Color.fromARGB(232, 4, 28, 22);
    private static final Display.Brightness LIT = new Display.Brightness(13, 0);
    private final Map<Site, Counter> visible = new HashMap<>();

    void tick(World world, List<Site> nearby) {
        visible.entrySet().removeIf(entry -> {
            if (nearby.contains(entry.getKey()) && entry.getValue().valid(world)) return false;
            entry.getValue().remove();
            return true;
        });
        for (Site site : nearby) {
            var counter = visible.computeIfAbsent(site, key -> new Counter(world, key));
            counter.marquee(site.marquee(world));
        }
    }

    Site hit(Entity entity) {
        if (!(entity instanceof Interaction) || !entity.isValid()) return null;
        for (var entry : visible.entrySet()) if (entry.getValue().hit.equals(entity)) return entry.getKey();
        return null;
    }

    void stop() {
        visible.values().forEach(Counter::remove);
        visible.clear();
    }

    private static final class Counter {
        private final Location base;
        private final Interaction hit;
        private final List<Display> parts = new ArrayList<>(10);
        private TextDisplay street;

        Counter(World world, Site site) {
            base = site.at(world).subtract(0, .5, 0);
            try {
                // Local +Z points into the room. The tray fits inside the interaction footprint.
                box(Material.POLISHED_BLACKSTONE, .02f, -.10f, .94f, 1.92f, .31f);
                box(Material.WAXED_EXPOSED_CUT_COPPER, .105f, .21f, .83f, 1.75f, .055f);
                box(Material.WAXED_CHISELED_COPPER, .15f, .265f, .66f, .39f, .03f);
                box(Material.IRON_BLOCK, .60f, .265f, .72f, .44f, .075f);
                box(Material.BLACK_CONCRETE, .765f, .34f, .56f, .105f, .012f);
                box(Material.SMOOTH_STONE, .595f, .34f, .78f, .06f, .10f);
                box(Material.BLACK_CONCRETE, 1.115f, .265f, .71f, .60f, .055f);
                box(Material.LIME_CONCRETE, 1.76f, .265f, .18f, .045f, .025f).setBrightness(LIT);
                parts.add(label(base, Component.text("$", GREEN, TextDecoration.BOLD),
                        Color.fromARGB(0, 0, 0, 0), 0, 1.18f, .328f, 1.95f));
                Component title = Component.text("LE RECELEUR · REVENDRE", GREEN, TextDecoration.BOLD)
                        .appendNewline().append(Component.text("Clic droit", TextColor.color(0xe4fff4))
                                .decoration(TextDecoration.BOLD, false));
                // Shift the bank label away from the side wall, above the teller's window.
                parts.add(label(base, title, SIGN, site.metro() ? 0 : -.36f, 2.03f, .27f, .47f));
                hit = world.spawn(base, Interaction.class, entity -> {
                    entity.setPersistent(false);
                    entity.setGravity(false);
                    entity.setInteractionWidth(.94f);
                    entity.setInteractionHeight(1.95f);
                    entity.setResponsive(true);
                });
            } catch (RuntimeException | Error failure) {
                parts.forEach(Entity::remove);
                throw failure;
            }
        }

        private BlockDisplay box(Material material, float y, float z, float w, float h, float d) {
            var part = base.getWorld().spawn(base, BlockDisplay.class, entity -> {
                prepare(entity, base);
                entity.setBlock(material.createBlockData());
                entity.setTransformation(shape(-w / 2, y, z, w, h, d));
            });
            parts.add(part);
            return part;
        }

        private static Transformation shape(float x, float y, float z, float w, float h, float d) {
            return new Transformation(new Vector3f(x, y, z), new Quaternionf(), new Vector3f(w, h, d), new Quaternionf());
        }

        private static void prepare(Display display, Location origin) {
            display.setPersistent(false);
            display.setGravity(false);
            display.setViewRange(.5f);
            display.setBillboard(Display.Billboard.FIXED);
            display.setRotation(origin.getYaw(), 0);
        }

        private static TextDisplay label(Location at, Component text, Color background,
                                         float x, float y, float z, float scale) {
            return at.getWorld().spawn(at, TextDisplay.class, entity -> {
                prepare(entity, at);
                entity.text(text);
                entity.setBackgroundColor(background);
                entity.setBrightness(LIT);
                entity.setLineWidth(180);
                entity.setTransformation(shape(x, y, z, scale, scale, scale));
            });
        }

        void marquee(Location at) {
            if (at == null || street != null && !street.isValid()) {
                if (street != null) street.remove();
                street = null;
            }
            if (at != null && street == null)
                street = label(at, Component.text(" $  LE RECELEUR  $ ", GREEN, TextDecoration.BOLD),
                        SIGN, 0, 0, 0, 1.05f);
        }

        boolean valid(World world) {
            if (!hit.isValid() || hit.getWorld() != world) return false;
            for (var part : parts) if (!part.isValid()) return false;
            return true;
        }

        void remove() {
            hit.remove();
            parts.forEach(Entity::remove);
            if (street != null) street.remove();
        }
    }
}
