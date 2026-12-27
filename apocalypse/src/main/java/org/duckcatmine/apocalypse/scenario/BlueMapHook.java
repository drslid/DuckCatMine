package org.duckcatmine.apocalypse.scenario;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.google.gson.Gson;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/**
 * Shows Ground Zero on the server's BlueMap (the 3D map of the web panel) when BlueMap is installed: one map
 * configuration written once, then BlueMap reloads it. A rebuilt world purges the old render.
 */
public final class BlueMapHook {
    private BlueMapHook() {
    }

    public static boolean installed() {
        return Bukkit.getPluginManager().getPlugin("BlueMap") != null;
    }

    public static void ensure(DuckCatApocalypse plugin, World world, boolean rebuilt) {
        if (world == null || !installed() || !world.getName().matches("[a-z0-9_-]{1,32}")) return;
        File maps = new File(plugin.getDataFolder().getParentFile(), "BlueMap/maps");
        if (!maps.isDirectory()) return;
        File file = new File(maps, world.getName() + ".conf");
        boolean created = false;
        if (!file.exists()) {
            var center = world.getWorldBorder().getCenter();
            String conf = String.join("\n",
                    "# Ground Zero (DuckCatApocalypse), écrit une fois par le plugin ; modifiable.",
                    "world: \"" + Bukkit.getWorlds().getFirst().getName() + "\"",
                    "dimension: \"" + world.getKey().asString() + "\"",
                    "name: \"Ground Zero\"",
                    "sorting: 50",
                    "start-pos: { x: " + center.getBlockX() + ", z: " + center.getBlockZ() + " }",
                    "sky-color: \"#8e98a4\"",
                    "void-color: \"#000000\"",
                    "sky-light: 1",
                    "ambient-light: 0.1",
                    "remove-caves-below-y: 55",
                    "cave-detection-ocean-floor: -5",
                    "cave-detection-uses-block-light: false",
                    "min-inhabited-time: 0",
                    "render-mask: [",
                    "  {",
                    "  }",
                    "]",
                    "render-edges: true",
                    "edge-light-strength: 8",
                    "enable-perspective-view: true",
                    "enable-flat-view: true",
                    "enable-free-flight-view: true",
                    "enable-hires: true",
                    "storage: \"file\"",
                    "ignore-missing-light-data: false",
                    "marker-sets: {",
                    "}",
                    "");
            try {
                Files.writeString(file.toPath(), conf, StandardCharsets.UTF_8);
                created = true;
                plugin.getLogger().info("Carte BlueMap de Ground Zero ajoutée : " + file.getPath());
            } catch (IOException e) {
                plugin.getLogger().warning("Carte BlueMap non ajoutée : " + e.getMessage());
                return;
            }
        }
        if (world.getGenerator() instanceof GroundZeroGenerator) {
            try {
                String original = Files.readString(file.toPath());
                String updated = markers(original, CityLayout.of(world));
                if (!original.equals(updated)) {
                    var temp = Files.createTempFile(maps.toPath(), "gz-", ".tmp");
                    try {
                        Files.writeString(temp, updated, StandardCharsets.UTF_8);
                        Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                        created = true;
                    } finally {
                        Files.deleteIfExists(temp);
                    }
                }
            } catch (IOException | IllegalArgumentException e) {
                plugin.getLogger().warning("Repères BlueMap inchangés · " + e.getMessage());
            }
        }
        String map = world.getName();
        if (created) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> console("bluemap reload light"), 200L);
        }
        if (rebuilt) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> console("bluemap purge " + map), 400L);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> console("bluemap update " + map), 600L);
        }
    }

    private static final String BEGIN = "# DuckCatMine markers begin";
    private static final String END = "# DuckCatMine markers end";

    /** HOCON merges objects. Only replace our own delimited section, never the administrator's sets. */
    static String markers(String input, CityLayout layout) {
        int start = input.indexOf(BEGIN), end = input.indexOf(END);
        if ((start >= 0) != (end >= 0) || end < start || start != input.lastIndexOf(BEGIN) || end != input.lastIndexOf(END))
            throw new IllegalArgumentException("section de repères modifiée");
        var stations = MetroNetwork.stops(layout).stream()
                .filter(s -> s.line().equals("M1") || !s.sharedEntry())
                .map(s -> new CityLayout.Landmark(s.line().toLowerCase(java.util.Locale.ROOT), s.accessLabel(),
                        s.entryX(), s.entryZ())).toList();
        var sets = new LinkedHashMap<String, Object>();
        sets.put("gz-districts", group("Quartiers", layout, layout.districts(), 30));
        sets.put("gz-sites", group("Services et ravitaillement", layout, layout.destinations(), 18));
        if (!layout.services().entrances().isEmpty()) {
            var regional=group("Commerces de la Vallée", layout, layout.services().entrances(), 8);
            regional.put("default-hidden",true);
            sets.put("gz-valley", regional);
        }
        sets.put("gz-metro", group("Métro · Accès prévus", layout, stations, 5));
        String generated = BEGIN + "\nmarker-sets: " + new Gson().toJson(sets) + "\n" + END;
        if (start < 0) return input + "\n" + generated + "\n";
        return input.substring(0, start) + generated + input.substring(end + END.length());
    }

    private static Map<String, Object> group(String label, CityLayout layout, List<CityLayout.Landmark> points, int height) {
        var markers = new LinkedHashMap<String, Object>();
        for (var point : points) {
            var position = new LinkedHashMap<String, Integer>();
            position.put("x", point.x());
            position.put("y", layout.groundY(point.x(), point.z()) + height);
            position.put("z", point.z());
            var poi = new LinkedHashMap<String, Object>();
            poi.put("type", "poi");
            poi.put("label", point.label());
            poi.put("position", position);
            markers.put(point.kind() + "_" + point.x() + "_" + point.z(), poi);
        }
        var group = new LinkedHashMap<String, Object>();
        group.put("label", label);
        group.put("toggleable", true);
        group.put("markers", markers);
        return group;
    }

    private static void console(String command) {
        if (installed()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }
}
