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
    private record Room(String name, Plot plot) {}
    private record Plot(long seed, List<String> palette, List<List<?>> blocks) {}

    @Override public void onEnable() {
        StructureLibrary.load(this);
        StructureLibrary.verify();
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
            plots.put(id, snapshot(seed, plan, 15, -1, 15, -4, 40));
        }
        if (plots.size() != ApartmentStyles.Style.values().length)
            throw new IllegalStateException("The atlas must cover every apartment style");
        write("apartments", plots);
        write("interiors", List.of(rooms(city, true), rooms(city, false)));
    }

    /** Compare like with like. Find one real plot per interior in the same shell and orientation. */
    private static Room[] rooms(CityLayout city, boolean house) {
        Room[] rooms = new Room[Interiors.COUNT];
        int remaining = rooms.length;
        for (long seed = 0; seed < 100_000 && remaining > 0; seed++) {
            if (house ? !Pavilions.model(seed, Structures.CURRENT).equals("orchard")
                      : ApartmentStyles.style(seed) != ApartmentStyles.Style.MANSARD) continue;
            int id = house ? Interiors.house(seed) : Interiors.flat(seed, 0, false);
            if (rooms[id] != null) continue;
            var kind = house ? CityLayout.Kind.HOUSE_LARGE : CityLayout.Kind.APARTMENT;
            var p = new CityLayout.Placement(kind, 0, 0, 15, house ? 14 : 15, BlockFace.NORTH, seed, Terrain.CITY_Y);
            var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
            AccessAudit.verify(p, plan);
            // Houses include two habitable levels. In towers crop the left flat at the corridor wall.
            rooms[id] = new Room(house ? PavilionRooms.name(id) : FlatRooms.name(id),
                    snapshot(seed, plan, house ? 15 : 6, 0, p.depth(), 0, house ? 8 : 3));
            remaining--;
        }
        if (remaining > 0) throw new IllegalStateException("Interior selection incomplete");
        return rooms;
    }

    private static void write(String name, Object data) {
        try (var writer = new OutputStreamWriter(new GZIPOutputStream(
                Files.newOutputStream(Path.of(name + ".json.gz"))), StandardCharsets.UTF_8)) {
            new Gson().toJson(data, writer);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Plot snapshot(long seed, BlueprintCanvas plan, int width, int front, int back, int minY, int maxY) {
        Map<String, Integer> palette = new LinkedHashMap<>();
        List<List<?>> blocks = new ArrayList<>();
        plan.blocks.forEach((at, data) -> {
            int x = at.x(), y = at.y() - Terrain.CITY_Y, z = at.z() - front;
            if (data.getMaterial().isAir() || x < 0 || x >= width || at.z() < front || at.z() >= back
                    || y < minY || y > maxY) return;
            int index = palette.computeIfAbsent(data.getAsString(), key -> palette.size());
            var place = plan.containers.get(at);
            blocks.add(place == null ? List.of(x, y, z, index) : List.of(x, y, z, index, place.label()));
        });
        return new Plot(seed, List.copyOf(palette.keySet()), blocks);
    }
}
