package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Assign uses after road setbacks have removed plots, without changing the historical parcel RNG. */
final class Venues {
    private Venues() {}

    private static final List<PlaceType> SERVICES = List.of(PlaceType.CAFE, PlaceType.BAR, PlaceType.SALON,
            PlaceType.REPAIR_SHOP, PlaceType.CLOTHING, PlaceType.RESTAURANT);
    private static final List<PlaceType> SPECIAL = List.of(PlaceType.SCHOOL, PlaceType.BANK,
            PlaceType.CHURCH, PlaceType.ARMORY);
    static final List<PlaceType> ADDITIONS = List.of(PlaceType.HUNTING, PlaceType.LIBRARY, PlaceType.GREENHOUSE,
            PlaceType.FACTORY, PlaceType.RAIDER_CAMP, PlaceType.BUNKER);

    static Map<Placement, PlaceType> directory(CityLayout city) {
        var original = originalDirectory(city);
        return city.expandedVenues() ? expand(original) : original;
    }

    static Map<Placement, PlaceType> originalDirectory(CityLayout city) {
        List<Placement> plots = new ArrayList<>();
        int r = CityLayout.CITY_CELLS;
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
            for (var p : city.cell(i, j).placements()) if (p.kind() == CityLayout.Kind.SHOP) plots.add(p);
        }
        // One central town hall, all services within the first ring of shops, then a wider spacing
        // for schools, banks, churches and armories. Stable even if chunks arrive in reverse order.
        plots.sort(Comparator.comparingInt(Venues::distanceSquared).thenComparingLong(Placement::seed));
        if (plots.isEmpty()) return Map.of();
        var result = new HashMap<Placement, PlaceType>();
        result.put(plots.getFirst(), PlaceType.TOWN_HALL);
        Random random = new Random(CityLayout.mix(city.seed(), 0x56454E55L, 6));
        List<PlaceType> deck = new ArrayList<>();
        int round = 0;
        for (int i = 1; i < plots.size(); i++) {
            if (deck.isEmpty()) {
                deck.addAll(SERVICES);
                if (round++ % 3 == 0) deck.addAll(SPECIAL);
                Collections.shuffle(deck, random);
            }
            result.put(plots.get(i), deck.removeLast());
        }
        return Map.copyOf(result);
    }

    // Targets in 48-block cells. Draw from repeat storefronts only, never from a special site
    // or the most central example of a service. Setbacks have already removed unbuildable lots.
    private record District(PlaceType type, int i, int j) {
        int distance(Placement p) {
            int dx = p.minX() + p.maxX() - 2 * CityLayout.CELL * i;
            int dz = p.minZ() + p.maxZ() - 2 * CityLayout.CELL * j;
            return dx * dx + dz * dz;
        }
    }

    private static final List<District> DISTRICTS = List.of(
            // Workshops along the Forges, library near the Halles and food production in the Jardins.
            new District(PlaceType.FACTORY, 6, 0), new District(PlaceType.LIBRARY, -2, -3),
            new District(PlaceType.GREENHOUSE, -7, 2), new District(PlaceType.HUNTING, 1, -8),
            new District(PlaceType.RAIDER_CAMP, -6, -7), new District(PlaceType.BUNKER, 4, -4),
            new District(PlaceType.FACTORY, 8, 5), new District(PlaceType.LIBRARY, 2, 4),
            new District(PlaceType.GREENHOUSE, 5, -8), new District(PlaceType.HUNTING, -8, -2),
            new District(PlaceType.RAIDER_CAMP, 9, -6), new District(PlaceType.BUNKER, -4, 5),
            new District(PlaceType.FACTORY, 7, -5), new District(PlaceType.LIBRARY, -7, 0),
            new District(PlaceType.GREENHOUSE, -3, 8), new District(PlaceType.HUNTING, 6, 7),
            new District(PlaceType.RAIDER_CAMP, -7, 6), new District(PlaceType.BUNKER, 0, -6));

    static Map<Placement, PlaceType> expand(Map<Placement, PlaceType> original) {
        var result = new HashMap<>(original);
        var order = Comparator.comparingInt(Venues::distanceSquared).thenComparingLong(Placement::seed)
                .thenComparingInt(Placement::minX).thenComparingInt(Placement::minZ);
        var candidates = new ArrayList<Placement>();
        for (var service : SERVICES) {
            original.keySet().stream().filter(p -> original.get(p) == service)
                    .sorted(order).skip(1).forEach(candidates::add);
        }
        for (var district : DISTRICTS) {
            var plot = candidates.stream().min(Comparator.comparingInt(district::distance).thenComparing(order))
                    .orElse(null);
            if (plot == null) break;
            result.put(plot, district.type());
            // One new destination per block, even when an entire row consists of shops.
            candidates.removeIf(p -> CityLayout.cellOf(p.minX()) == CityLayout.cellOf(plot.minX())
                    && CityLayout.cellOf(p.minZ()) == CityLayout.cellOf(plot.minZ()));
        }
        return Map.copyOf(result);
    }

    private static int distanceSquared(Placement p) {
        int x = p.minX() + p.maxX(), z = p.minZ() + p.maxZ();
        return x * x + z * z;
    }

    static void render(Frame f, Placement p, PlaceType type) {
        switch (type) {
            case SCHOOL, BANK, CHURCH, TOWN_HALL -> PublicBuildings.render(f, p.floorY(), type, p.seed());
            case HUNTING, LIBRARY, GREENHOUSE, FACTORY -> DistrictShops.render(f, p, type);
            case RAIDER_CAMP, BUNKER -> Strongholds.render(f, p, type);
            default -> Storefronts.render(f, p.floorY(), type, p.seed());
        }
        f.set(f.width() / 2, p.floorY() + 3, -1, B.facing(Material.DARK_OAK_WALL_SIGN, BlockFace.NORTH));
    }

    static String[] sign(PlaceType type, long seed) {
        boolean other = (seed & 1) != 0;
        return switch (type) {
            case CAFE -> new String[]{"CAFÉ", other ? "L'Aurore" : "Les Halles", "Torréfaction"};
            case BAR -> new String[]{"BAR", other ? "Le Dernier" : "Le Zinc", other ? "Métro" : "du Marché"};
            case SALON -> new String[]{"COIFFURE", other ? "Chez Rose" : "Le Miroir", "Barbier"};
            case REPAIR_SHOP -> new String[]{"ATELIER", "Réparations", other ? "Électricité" : "Mécanique"};
            case CLOTHING -> new String[]{"VÊTEMENTS", other ? "Fil de Nuit" : "La Friperie", "Retouches"};
            case RESTAURANT -> new String[]{"RESTAURANT", other ? "Le Cèdre" : "Chez Luc", "Plat du jour"};
            case ARMORY -> new String[]{"ARMURERIE", other ? "du Nord" : "du Faubourg", "Fermé"};
            case SCHOOL -> new String[]{"ÉCOLE", "primaire", other ? "Jules Ferry" : "Les Tilleuls"};
            case TOWN_HALL -> new String[]{"MAIRIE", "État civil", "Accueil"};
            case BANK -> new String[]{"BANQUE", other ? "du Centre" : "du Canal", "Guichets"};
            case CHURCH -> new String[]{"ÉGLISE", other ? "Saint-Paul" : "Sainte-Anne", "Paroisse", "catholique"};
            case HUNTING -> new String[]{"CHASSE", other ? "Le Grand Bois" : "Le Trappeur", "Plein air"};
            case LIBRARY -> new String[]{"BIBLIOTHÈQUE", other ? "Les Archives" : "La Traverse", "Salle de prêt"};
            case GREENHOUSE -> new String[]{"SERRE", other ? "Les Pousses" : "Jardins unis", "Maraîchage"};
            case FACTORY -> new String[]{"USINE", other ? "Les Forges" : "Acier Nord", "Pièces métal"};
            case RAIDER_CAMP -> new String[]{"CAMP", other ? "Les Corbeaux" : "Les Crocs", "DÉGAGE"};
            case BUNKER -> new String[]{"ABRI CIVIL", other ? "Poste Atlas" : "Poste Delta", "Secours ↓"};
            default -> throw new IllegalArgumentException(type.name());
        };
    }
}
