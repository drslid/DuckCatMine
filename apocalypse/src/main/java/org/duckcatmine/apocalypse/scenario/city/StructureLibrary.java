package org.duckcatmine.apocalypse.scenario.city;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.JarFile;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.plugin.java.JavaPlugin;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Snapshot prepared on enable. Generation threads never read files or parse Bukkit block states. */
public final class StructureLibrary {
    private record Plot(Kind kind, PlaceType place, int width, int depth, boolean exact) {}
    private static final Map<String, Plot> PLOTS = Map.of(
            "houses", new Plot(Kind.HOUSE_LARGE, PlaceType.HOUSE, 15, 14, false),
            "police", new Plot(Kind.POLICE, PlaceType.POLICE, 21, 17, true),
            "hospital", new Plot(Kind.HOSPITAL, PlaceType.HOSPITAL, 33, 29, true),
            "shops", new Plot(Kind.SUPERMARKET, PlaceType.SUPERMARKET, 31, 25, true),
            "firestation", new Plot(Kind.FIRE_STATION, PlaceType.FIRESTATION, 29, 25, false),
            "gasstation", new Plot(Kind.GAS_STATION, PlaceType.GAS_STATION, 35, 35, true),
            "military", new Plot(Kind.CHECKPOINT, PlaceType.MILITARY, 21, 21, false),
            "subway", new Plot(Kind.RUIN, PlaceType.SUBLEVEL, 7, 4, true),
            "wrecks", new Plot(Kind.RUIN, PlaceType.GARAGE, 4, 3, true));

    private static volatile StructureLibrary active = new StructureLibrary();
    private final Map<String, List<StructureTemplate>> builtin = new HashMap<>();
    private final Map<String, StructureTemplate> houses = new HashMap<>();
    private boolean completeHouses;
    private final List<StructureTemplate> previousHouses = new ArrayList<>();
    private final Map<String, List<StructureTemplate>> external = new HashMap<>();
    private final Map<StructureTemplate, Garage> garages = new java.util.IdentityHashMap<>();
    private final List<String> failures = new ArrayList<>();

    private StructureLibrary() {}

    public static void load(JavaPlugin plugin) {
        var next = new StructureLibrary();
        try {
            var source = Path.of(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isDirectory(source)) next.folders(plugin, source.resolve("structures"), false);
            else next.archive(plugin, source);
        } catch (Exception ex) {
            next.rejected(plugin, "structures intégrées", false, ex);
        }
        // Historical plans are comparison data only. Keep the same sorted indices as V8.
        for (var family : Pavilions.FAMILIES) {
            String name = family.getFirst();
            String path = "history/v8/houses/" + name + ".nbt";
            try (var in = plugin.getResource(path)) {
                if (in == null) throw new IOException("Plan V8 manquant");
                var previous = StructureTemplate.read(in, plugin.getServer()::createBlockData).getFirst();
                check("houses", previous);
                next.previousHouses.add(previous);
            } catch (IOException | RuntimeException ex) {
                next.rejected(plugin, path, false, ex);
            }
        }
        next.completeHouses = Pavilions.FAMILIES.stream().flatMap(List::stream)
                .allMatch(name -> next.houses.containsKey(name + ".nbt"));
        next.folders(plugin, plugin.getDataFolder().toPath().resolve("structures"), true);
        active = next;
        plugin.getLogger().info(next.summary());
    }

    private static boolean supported(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".nbt") || lower.endsWith(".schem");
    }

    private void archive(JavaPlugin plugin, Path source) throws IOException {
        try (JarFile jar = new JarFile(source.toFile())) {
            var names = jar.stream().map(entry -> entry.getName())
                    .filter(name -> name.startsWith("structures/") && supported(name)).sorted().toList();
            for (String name : names) {
                String[] parts = name.split("/");
                if (parts.length != 3 || !PLOTS.containsKey(parts[1])) continue;
                try (var stream = jar.getInputStream(jar.getJarEntry(name))) {
                    register(plugin, parts[1], parts[2], stream, false);
                } catch (IOException | RuntimeException ex) {
                    rejected(plugin, name, false, ex);
                }
            }
        }
    }

    private void folders(JavaPlugin plugin, Path root, boolean local) {
        for (String folder : PLOTS.keySet()) {
            Path dir = root.resolve(folder);
            try {
                if (local) Files.createDirectories(dir);
                if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) continue;
                try (var paths = Files.list(dir)) {
                    var files = paths.filter(path -> supported(path.toString())
                            && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).limit(33).sorted().toList();
                    if (files.size() > 32) throw new IOException("Maximum 32 modèles par dossier");
                    for (Path file : files) {
                        try (var stream = Files.newInputStream(file)) {
                            register(plugin, folder, file.getFileName().toString(), stream, local);
                        } catch (IOException | RuntimeException ex) {
                            rejected(plugin, file.toString(), local, ex);
                        }
                    }
                }
            } catch (IOException | RuntimeException ex) {
                rejected(plugin, dir.toString(), local, ex);
            }
        }
    }

    private void rejected(JavaPlugin plugin, String name, boolean local, Exception ex) {
        String reason = name + " ignoré · " + ex.getMessage();
        plugin.getLogger().warning(reason);
        if (!local) failures.add(reason);
    }

    private void register(JavaPlugin plugin, String folder, String filename, InputStream in, boolean local) throws IOException {
        var templates = StructureTemplate.read(in, plugin.getServer()::createBlockData);
        var index = local ? external : builtin;
        if (index.getOrDefault(folder, List.of()).size() + templates.size() > 32)
            throw new IOException("Maximum 32 variantes par dossier");
        for (var template : templates) check(folder, template);
        if (!local && folder.equals("houses")) {
            if (templates.size() != 1) throw new IOException("Une variante requise par pavillon intégré");
            var template = templates.getFirst();
            garages.put(template, Garage.of(template));
            houses.put(filename, template);
        }
        index.computeIfAbsent(folder, key -> new ArrayList<>()).addAll(templates);
    }

    private static void check(String folder, StructureTemplate template) throws IOException {
        var plot = PLOTS.get(folder);
        int w = template.width(), d = template.depth();
        if (w > plot.width || d > plot.depth || plot.exact && (w != plot.width || d != plot.depth))
            throw new IOException("Dimensions attendues " + (plot.exact ? "" : "au maximum ") + plot.width + "×" + plot.depth);
        if (folder.equals("subway") && (template.floor() != 0 || template.height() != 5))
            throw new IOException("Rame attendue sur cinq niveaux à partir du quai");
        for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            var p = new Placement(plot.kind, 0, 0, w, d, face, 0, Terrain.CITY_Y);
            var plan = new BlueprintCanvas();
            template.draw(new Frame(plan, p.minX(), p.minZ(), w, d, face), p.floorY(), plot.place);
            AccessAudit.verifyTemplate(folder, p, plan);
        }
    }

    static boolean bundledHouses() {
        var library = active;
        return !library.external.containsKey("houses") && library.completeHouses;
    }

    static boolean bundledMilitary() {
        var library = active;
        return !library.external.containsKey("military") && library.builtin.getOrDefault("military", List.of()).size() == 1;
    }

    static StructureTemplate originalHouse(long seed) {
        return active.houses.get(Pavilions.model(seed, 12) + ".nbt");
    }

    static StructureTemplate house(long seed) {
        var library = active;
        var local = library.external.get("houses");
        if (local != null) return variant(local, seed);
        var chosen = library.houses.get(Pavilions.model(seed, Structures.CURRENT) + ".nbt");
        return chosen != null ? chosen : originalHouse(seed);
    }

    static StructureTemplate previousHouse(long seed) {
        var old = active.previousHouses;
        return old.size() == 4 ? variant(old, seed) : null;
    }

    /** The shutter gives both the mirror axis and the setback of the two-storey wing. */
    record Garage(boolean mirrored, int front) {
        static Garage of(StructureTemplate template) {
            for (var row : template.rows())
                if (row.y() == 1 && (row.z() == 1 || row.z() == 4) && row.block().getMaterial() == Material.IRON_BLOCK)
                    return new Garage(row.x() < template.width() / 2, row.z());
            return null;
        }
    }

    static Garage garage(long seed) {
        return bundledHouses() ? active.garages.get(house(seed)) : null;
    }

    private static StructureTemplate variant(List<StructureTemplate> variants, long seed) {
        return variants == null ? null : variants.get(Math.floorMod(seed, variants.size()));
    }

    static StructureTemplate selected(String folder, long seed) {
        var library = active;
        if (folder.equals("houses")) return house(seed);
        return variant(library.external.getOrDefault(folder, library.builtin.get(folder)), seed);
    }

    static boolean render(String folder, Placement p, Frame f, PlaceType defaultPlace) {
        // All variants were checked against this folder's plot. A smaller legacy plot keeps its renderer.
        var template = selected(folder, p.seed());
        if (template == null || template.width() > f.width() || template.depth() > f.depth()) return false;
        template.draw(f, p.floorY(), defaultPlace);
        return true;
    }

    private String summary() {
        return "Structures Ground Zero · " + builtin.values().stream().mapToInt(List::size).sum()
                + " intégrées, " + external.values().stream().mapToInt(List::size).sum()
                + " locales, quatre orientations contrôlées par modèle";
    }

    /** A bad user file falls back to the library. A broken or missing bundled model must fail SelfTest. */
    public static String verify() {
        var library = active;
        if (!library.failures.isEmpty()) throw new IllegalStateException(String.join(" / ", library.failures));
        for (String folder : PLOTS.keySet()) if (!library.builtin.containsKey(folder))
            throw new IllegalStateException("Aucune structure intégrée dans " + folder);
        for (var family : Pavilions.FAMILIES) for (String name : family)
            if (!library.houses.containsKey(name + ".nbt")) throw new IllegalStateException("Pavillon manquant " + name);
        return library.summary();
    }
}
