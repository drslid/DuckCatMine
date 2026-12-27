package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;
import org.duckcatmine.apocalypse.scenario.city.StreetAtlas.Post;

/** Reversible enamel plates and departure forecasts. No world writes or chunk tickets. */
public final class StreetGuide implements Listener {
    private static final int RANGE = 36;
    private static final int Y = Terrain.CITY_Y;
    private final DuckCatApocalypse plugin;
    private final Map<Post, TextDisplay> signs = new HashMap<>();
    private final Map<Stop, TextDisplay> boards = new HashMap<>();

    public StreetGuide(DuckCatApocalypse plugin) { this.plugin = plugin; }

    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().generatedCity() || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            stop();
            return;
        }
        var posts = new HashSet<Post>();
        var stations = new HashSet<Stop>();
        for (Player p : world.getPlayers()) {
            if (p.getY() < Y - 2 || p.getY() >= Y + 17 || !plugin.sessions().canAssist(p)) continue;
            int count = 0;
            for (var post : StreetAtlas.nearby(CityLayout.of(world), p.getX(), p.getZ(), RANGE)) {
                if (!intact(world, post)) continue;
                posts.add(post);
                if (++count == 6) break;
            }
            for (Stop stop : StreetAtlas.ENTRIES) {
                if (StreetAtlas.distance(stop, p.getX(), p.getZ()) <= RANGE && canopy(world, stop)) stations.add(stop);
            }
        }
        retain(signs, posts, world);
        retain(boards, stations, world);
        for (Post post : posts) signs.computeIfAbsent(post, key -> {
            double x = key.x() + .5, z = key.z() + .5;
            // Put the plate just in front of the wall post, facing the approaching driver.
            var at = new Location(world, x - (key.east() ? .34 * key.side() : 0), Y + 3.28,
                    z + (key.east() ? 0 : .34 * key.side()), key.yaw(), 0);
            return plate(at, key, CityLayout.of(world).sectorAt(key.x(), key.z()));
        });
        for (Stop stop : stations) {
            var board = boards.computeIfAbsent(stop, s -> {
                double x = s.entryX() + (s.vertical() ? 0 : -.5), z = s.entryZ() + (s.vertical() ? -.5 : 1);
                return display(new Location(world, x, Y + 5.02, z, s.vertical() ? 180 : 90, 0),
                        "gz_departures", 0x0d1822, .92f);
            });
            Component text = forecast(stop, plugin.clock().now() / 50, CityLayout.of(world).regionalMetro());
            if (!text.equals(board.text())) board.text(text);
        }
    }

    private static <K> void retain(Map<K, TextDisplay> displays, Set<K> wanted, World world) {
        displays.entrySet().removeIf(entry -> {
            var d = entry.getValue();
            if (wanted.contains(entry.getKey()) && d.isValid() && d.getWorld() == world) return false;
            d.remove();
            return true;
        });
    }

    public void stop() {
        retain(signs, Set.of(), null);
        retain(boards, Set.of(), null);
    }

    private boolean publicBlock(Block b, Material expected) {
        return b.getType() == expected && plugin.placed().get(b) == null && !plugin.placed().unreadable(b)
                && plugin.placed().claimsAt(b.getLocation()).isEmpty();
    }

    private boolean intact(World w, Post post) {
        int x = post.x(), z = post.z();
        if (!w.isChunkLoaded(x >> 4, z >> 4) || plugin.renovator().protectedArea(w, x, z)) return false;
        for (int h = 1; h <= 3; h++)
            if (!publicBlock(w.getBlockAt(x, Y + h, z), Material.POLISHED_DEEPSLATE_WALL)) return false;
        return true;
    }

    private boolean canopy(World w, Stop s) {
        int x = s.entryX(), z = s.entryZ();
        int roofX = x - (s.vertical() ? 0 : 1), roofZ = z - (s.vertical() ? 1 : 0);
        return w.isChunkLoaded(x >> 4, z >> 4) && w.isChunkLoaded(roofX >> 4, roofZ >> 4)
                && !plugin.renovator().protectedArea(w, roofX, roofZ)
                && publicBlock(w.getBlockAt(x, Y, z), Material.STONE_BRICK_STAIRS)
                && publicBlock(w.getBlockAt(roofX, Y + 4, roofZ), Material.SEA_LANTERN)
                && w.getBlockAt(roofX, Y + 5, roofZ).isEmpty();
    }

    private static TextDisplay display(Location at, String tag, int rgb, float scale) {
        return at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setGravity(false);
            d.setRotation(at.getYaw(), 0);
            d.setViewRange(.6f);
            d.setLineWidth(220);
            d.addScoreboardTag(tag);
            d.setBackgroundColor(Color.fromARGB(245, rgb >> 16, rgb >> 8 & 255, rgb & 255));
            var transform = d.getTransformation();
            transform.getScale().set(scale);
            d.setTransformation(transform);
        });
    }

    private static TextDisplay plate(Location at, Post post, Sector sector) {
        int enamel = switch (sector) {
            case MEDICAL -> 0x691e32;
            case INDUSTRIAL -> 0x613418;
            case DOWNTOWN -> 0x123572;
            case RESIDENTIAL -> 0x114839;
            default -> 0x303743;
        };
        var station = StreetAtlas.closest(post.x() + .5, post.z() + .5);
        var sign = display(at, "gz_street", enamel, .81f);
        sign.text(Component.text(" " + post.street() + " ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.newline()).append(Component.text(station.accessLabel() + "  "
                        + StreetAtlas.bearing(station, post.x() + .5, post.z() + .5), NamedTextColor.YELLOW)
                        .decoration(TextDecoration.BOLD, false)));
        return sign;
    }

    static Component forecast(Stop s, long tick) {
        return forecast(s,tick,false);
    }

    static Component forecast(Stop s,long tick,boolean regional) {
        var text = Component.text().append(Component.text(s.name() + " · passages prévus", NamedTextColor.WHITE));
        for (var row : StreetAtlas.timetable(s, tick,regional)) {
            var color = TextColor.color(MetroNetwork.color(row.line()));
            text.append(Component.newline()).append(Component.text(row.line() + " → " + row.next(), color))
                    .append(Component.text(row.seconds() == 0 ? "  maintenant" : "  " + row.seconds() + " s", NamedTextColor.WHITE));
        }
        String lines = MetroTransfers.connections(s);
        if (!s.sharedEntry() && !lines.isEmpty())
            text.append(Component.newline()).append(Component.text("Correspondance " + lines, NamedTextColor.WHITE));
        return text.build();
    }

    private static Component link(String title, String goal) {
        return Component.text("[" + title + "] ", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/apoc gps " + goal));
    }

    public boolean locate(Player p) {
        if (!plugin.scenario().generatedCity() || !plugin.sessions().canAssist(p)) return false;
        var city = CityLayout.of(p.getWorld());
        var at = p.getLocation();
        String address = city.sectorAt(at.getBlockX(), at.getBlockZ()).label();
        if (p.getY() < Y - 2) address += " · sous-sol";
        else {
            for (var post : StreetAtlas.nearby(city, p.getX(), p.getZ(), RANGE)) {
                if (!intact(p.getWorld(), post)) continue;
                address += " · " + post.street() + " à proximité";
                break;
            }
        }
        address += " · XYZ " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ();
        var station = StreetAtlas.closest(p.getX(), p.getZ());
        p.sendMessage(Component.text(address + " ", NamedTextColor.WHITE)
                .append(Component.text("[Copier]", NamedTextColor.YELLOW).clickEvent(ClickEvent.copyToClipboard(address))));
        p.sendMessage(Component.text("Entrée la plus proche · " + StreetAtlas.bearing(station, p.getX(), p.getZ()),
                NamedTextColor.GRAY).append(Component.newline()).append(forecast(station, plugin.clock().now() / 50, CityLayout.of(p.getWorld()).regionalMetro())));
        p.sendMessage(Component.text("GPS  ", NamedTextColor.GOLD).append(link("Métro", "metro"))
                .append(link("Eau", "eau")).append(link("Soins", "soins")).append(link("Essence", "essence"))
                .append(link("Receleur", "revente")));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPost(PlayerInteractEvent event) {
        Block b = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.hasItem() || b == null || b.getY() <= Y || b.getY() > Y + 3
                || b.getWorld() != plugin.scenario().world() || b.getType() != Material.POLISHED_DEEPSLATE_WALL
                || !event.getPlayer().hasPermission("duckcat.apocalypse.play")) return;
        for (var post : signs.keySet()) {
            if (post.x() == b.getX() && post.z() == b.getZ() && intact(b.getWorld(), post)) {
                locate(event.getPlayer());
                return;
            }
        }
    }

    public String selfTest(Location at) {
        var post = new Post(11, Metro.Z + 5, true, 1);
        var sign = plate(at, post, Sector.DOWNTOWN);
        try {
            var entry = StreetAtlas.closest(-9.5, Metro.Z + 4.5);
            if (!sign.isValid() || sign.isPersistent() || sign.getBrightness() != null
                    || sign.isSeeThrough() || sign.text().equals(Component.empty()) || !entry.sharedEntry()
                    || StreetAtlas.timetable(entry, 0).size() != 4 || forecast(entry, 0).equals(forecast(entry, 20)))
                throw new IllegalStateException("plaque ou correspondance absente");
            return post.street() + ", quatre directions à " + entry.name();
        } finally {
            sign.remove();
        }
    }
}
