package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import org.bukkit.block.data.type.Bed;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Index only the residential plots within the border. No live chunks or Bukkit objects are kept here. */
public final class ResidentialBeds {
    public record Foot(int x, int y, int z) {
        public String encode() { return x + "," + y + "," + z; }

        public static Foot decode(String value) {
            if (value == null) return null;
            var parts = value.split(",", -1);
            if (parts.length != 3) throw new IllegalArgumentException("Coordonnées de lit incomplètes");
            return new Foot(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }

        public boolean near(Foot other, int distance) {
            return Math.abs(x - other.x) < distance && Math.abs(z - other.z) < distance;
        }
    }

    private final CityLayout layout;
    private final List<Placement> gates = new ArrayList<>();
    private final List<Placement> city = new ArrayList<>(), country = new ArrayList<>();

    public ResidentialBeds(CityLayout layout, int cx, int cz, int radius) {
        this.layout = layout;
        int n = CityLayout.CITY_CELLS;
        for (int i = Math.max(-n, CityLayout.cellOf(cx - radius)); i <= Math.min(n, CityLayout.cellOf(cx + radius)); i++)
            for (int j = Math.max(-n, CityLayout.cellOf(cz - radius)); j <= Math.min(n, CityLayout.cellOf(cz + radius)); j++)
                add(city, layout.cell(i, j).placements(), cx, cz, radius);
        for (Placement p : city) {
            int x = (p.minX()+p.maxX())/2, z = (p.minZ()+p.maxZ())/2;
            if (Math.max(Math.abs(x),Math.abs(z)) >= CityLayout.CITY_EDGE-CityLayout.CELL) gates.add(p);
        }
        for (int i = Math.floorDiv(cx - radius, CityLayout.REGION); i <= Math.floorDiv(cx + radius, CityLayout.REGION); i++)
            for (int j = Math.floorDiv(cz - radius, CityLayout.REGION); j <= Math.floorDiv(cz + radius, CityLayout.REGION); j++)
                add(country, layout.region(i, j), cx, cz, radius);
    }

    private static void add(List<Placement> to, List<Placement> plots, int cx, int cz, int radius) {
        for (Placement p : plots) {
            if (p.minX() < cx - radius || p.maxX() > cx + radius || p.minZ() < cz - radius || p.maxZ() > cz + radius) continue;
            switch (p.kind()) {
                case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE, APARTMENT, FARM, CABIN -> to.add(p);
                default -> { }
            }
        }
    }

    public static boolean homeAt(CityLayout layout, Foot foot) {
        return layout.placementsAt(foot.x(), foot.z()).stream().anyMatch(p -> switch (p.kind()) {
            case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE, APARTMENT, FARM, CABIN -> foot.y() > p.floorY()
                    && foot.x() > p.minX() && foot.x() < p.maxX() && foot.z() > p.minZ() && foot.z() < p.maxZ();
            default -> false;
        });
    }

    Placement pick(RandomGenerator rng, double cityChance) {
        List<Placement> plots = country.isEmpty() || !city.isEmpty() && rng.nextDouble() < cityChance ? city : country;
        return plots.isEmpty() ? null : plots.get(rng.nextInt(plots.size()));
    }

    /** Replay one house, including its rotated NBT template. Only the final bed feet survive earlier overwrites. */
    public Foot draw(RandomGenerator rng, double cityChance) {
        return draw(rng, cityChance, false);
    }

    Placement gate(RandomGenerator rng) {
        return gates.isEmpty() ? null : gates.get(rng.nextInt(gates.size()));
    }

    public Foot draw(RandomGenerator rng, double cityChance, boolean firstArrival) {
        Placement house = firstArrival && !gates.isEmpty() ? gate(rng) : pick(rng, cityChance);
        if (house == null) return null;
        var plan = new BlueprintCanvas();
        Structures.render(house, plan, layout);
        List<Foot> feet = new ArrayList<>();
        plan.blocks.forEach((point, data) -> {
            if (data instanceof Bed bed && bed.getPart() == Bed.Part.FOOT)
                feet.add(new Foot(point.x(), point.y(), point.z()));
        });
        return feet.isEmpty() ? null : feet.get(rng.nextInt(feet.size()));
    }
}
