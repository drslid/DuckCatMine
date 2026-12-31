package org.duckcatmine.apocalypse.scenario.city;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.plugin.java.JavaPlugin;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;

/** Disposable Paper entry point. The game generator draws these plots into memory. */
public final class FoyerExport extends JavaPlugin {
    private record Plot(long seed, List<List<?>> blocks, List<List<?>> walk, List<List<?>> decor) {}
    private final Map<String, Plot> plots = new LinkedHashMap<>();
    private final List<String> failures = new ArrayList<>();

    @Override public void onEnable() {
        StructureLibrary.load(this);
        StructureLibrary.verify();
        var city = CityLayout.of(4242, true);
        draw(city, "studio", Kind.HOUSE_SMALL, 8, 9, 8);
        draw(city, "duplex", Kind.HOUSE_LARGE, 10, 10, 7);
        draw(city, "logis", Kind.FARMHOUSE, 9, 9, 42);
        draw(city, "mitoyenne", Kind.HOUSE_SMALL, 12, 15, 34);
        draw(city, "familiale", Kind.HOUSE_LARGE, 13, 16, 11);
        for (String id : Pavilions.FAMILIES.stream().flatMap(List::stream).toList()) {
            long seed = 0;
            while (seed < 10000 && !Pavilions.model(seed, Structures.CURRENT).equals(id)) seed++;
            if (seed == 10000) throw new IllegalStateException(id);
            draw(city, "pavillon-" + id, Kind.HOUSE_LARGE, 15, 14, seed);
        }
        // Same complete five-storey buildings as scripts/atlas/AtlasExport.java.
        for (long seed : new long[]{863, 410, 798, 766, 30, 438, 350, 826, 1087}) {
            String id = ApartmentStyles.style(seed).name().toLowerCase(Locale.ROOT);
            draw(city, "tour-" + id, Kind.APARTMENT, 15, 15, seed);
        }
        if (!failures.isEmpty()) throw new IllegalStateException(String.join("\n", failures));
        try {
            Files.writeString(Path.of("foyers.json"), new Gson().toJson(plots));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void draw(CityLayout city, String id, Kind kind, int w, int d, long seed) {
        int y = Terrain.CITY_Y;
        var p = new CityLayout.Placement(kind, 0, 0, w, d, BlockFace.NORTH, seed, y);
        var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
        InteriorAudit.verifyFurniture(city, p, plan, pos -> plan.blocks.getOrDefault(pos, B.AIR));
        if (!HomeRepairs.porch(p)) UrbanDetails.decorate(p, plan);
        // The street approach is variable. Keep its threshold and all projecting façades.
        plan.blocks.keySet().removeIf(at -> at.z() < -1);
        // Supply ground behind the kerb where a full paste would otherwise dig out the lot.
        int bottom = plan.blocks.keySet().stream().mapToInt(Pos::y).min().orElseThrow();
        for (int x = 0; x < w; x++) for (int level = bottom; level <= y; level++)
            for (int z = -1; z < d; z++) plan.blocks.putIfAbsent(new Pos(x, level, z),
                    B.of(level == y ? Material.STONE_BRICKS : Material.STONE));
        int entryX = AccessKit.entry(p);
        var walk = new ArrayList<List<?>>();
        try {
            AccessAudit.verifyHomeDoors(p, plan, pos -> plan.blocks.getOrDefault(pos, B.AIR));
            if (AtticUpgrade.supports(p)) AccessAudit.verifyAttic(p, plan, pos -> plan.blocks.getOrDefault(pos, B.AIR));
            var route = AccessAudit.verify(p, plan, true);
            InteriorAudit.verifyRoutes(p, plan, route);
            route.stream().sorted(Comparator.comparingInt(Pos::y).thenComparingInt(Pos::z).thenComparingInt(Pos::x))
                    .forEach(at -> walk.add(List.of(at.x() - entryX, at.y() - y - 1, at.z() + 1)));
        } catch (IllegalStateException ex) {
            failures.add(id + " · " + ex.getMessage());
            return;
        }
        var decor = new ArrayList<List<?>>();
        plan.decor.forEach((at, piece) -> decor.add(List.of(at.x() - entryX, at.y() - y - 1, at.z() + 1,
                piece.model(), piece.facing().name())));
        var blocks = new ArrayList<List<?>>();
        int beds = 0;
        for (var entry : plan.blocks.entrySet()) {
            Pos at = entry.getKey();
            var data = entry.getValue();
            if (data.getMaterial().isAir()) continue;
            if (data instanceof Bed bed) {
                checkPair(id, plan, at, bed);
                if (bed.getPart() == Bed.Part.FOOT) beds++;
            }
            var stock = plan.containers.get(at);
            String table = stock == null ? "" : stock == PlaceType.BEDROOM ? id : "pieces/" + stock.id();
            if (stock != null && getServer().getLootTable(NamespacedKey.fromString("duckcatmine:foyers/" + table)) == null)
                throw new IllegalStateException("Table absente " + table);
            blocks.add(List.of(at.x() - entryX, at.y() - y - 1, at.z() + 1,
                    data.getAsString(), table));
        }
        if (beds < (kind == Kind.APARTMENT ? 2 * Homes.storeys(seed) : 1)
                || plots.put(id, new Plot(seed, blocks, walk, decor)) != null) throw new IllegalStateException(id);
    }

    private static void checkPair(String id, BlueprintCanvas plan, Pos at, Bed bed) {
        var face = bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace();
        Pos other = new Pos(at.x() + face.getModX(), at.y(), at.z() + face.getModZ());
        if (!(plan.blocks.get(other) instanceof Bed mate) || mate.getPart() == bed.getPart()
                || mate.getMaterial() != bed.getMaterial() || mate.getFacing() != bed.getFacing())
            throw new IllegalStateException("Lit incomplet " + id + " " + at);
    }
}
