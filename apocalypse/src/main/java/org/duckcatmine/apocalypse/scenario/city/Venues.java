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

    static Map<Placement, PlaceType> directory(CityLayout city) {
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

    private static int distanceSquared(Placement p) {
        int x = p.minX() + p.maxX(), z = p.minZ() + p.maxZ();
        return x * x + z * z;
    }

    static void render(Frame f, Placement p, PlaceType type) {
        switch (type) {
            case SCHOOL, BANK, CHURCH, TOWN_HALL -> PublicBuildings.render(f, p.floorY(), type, p.seed());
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
            default -> throw new IllegalArgumentException(type.name());
        };
    }
}
