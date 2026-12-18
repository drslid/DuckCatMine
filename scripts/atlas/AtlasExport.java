package org.duckcatmine.apocalypse.scenario.city;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import org.bukkit.block.BlockFace;
import org.bukkit.plugin.java.JavaPlugin;

/** Offline atlas exporter. Only the disposable Paper harness compiles this entry point. */
public final class AtlasExport extends JavaPlugin {
    private record Plot(long seed, List<String> palette, List<List<?>> blocks) {}

    @Override public void onEnable() {
        var city = CityLayout.of(4242, true);
        var plots = new LinkedHashMap<String, Plot>();
        // Five intact levels each. Fixed examples make the export reproducible and comparable.
        for (long seed : new long[]{863, 410, 798, 766, 30, 438, 350, 826, 1087}) {
            String id = ApartmentStyles.style(seed).name().toLowerCase(Locale.ROOT);
            if (Homes.storeys(seed) != 5 || plots.containsKey(id))
                throw new IllegalStateException("Select another example for " + id + " (" + seed + ")");
            var p = new CityLayout.Placement(CityLayout.Kind.APARTMENT, 0, 0, 15, 15, BlockFace.NORTH, seed, Terrain.CITY_Y);
            var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
            UrbanDetails.decorate(p, plan);
            AccessAudit.verify(p, plan);
            plots.put(id, snapshot(seed, plan));
        }
        if (plots.size() != ApartmentStyles.Style.values().length)
            throw new IllegalStateException("The atlas must cover every apartment style");
        try (var writer = new OutputStreamWriter(new GZIPOutputStream(
                Files.newOutputStream(Path.of("apartments.json.gz"))), StandardCharsets.UTF_8)) {
            new Gson().toJson(plots, writer);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Plot snapshot(long seed, BlueprintCanvas plan) {
        Map<String, Integer> palette = new LinkedHashMap<>();
        List<List<?>> blocks = new ArrayList<>();
        plan.blocks.forEach((at, data) -> {
            // Include the balconies and canopy. Omit the public path leading to the kerb.
            if (data.getMaterial().isAir() || at.z() < -1) return;
            int index = palette.computeIfAbsent(data.getAsString(), key -> palette.size());
            var place = plan.containers.get(at);
            int x = at.x(), y = at.y() - Terrain.CITY_Y, z = at.z() + 1;
            blocks.add(place == null ? List.of(x, y, z, index) : List.of(x, y, z, index, place.label()));
        });
        return new Plot(seed, List.copyOf(palette.keySet()), blocks);
    }
}
