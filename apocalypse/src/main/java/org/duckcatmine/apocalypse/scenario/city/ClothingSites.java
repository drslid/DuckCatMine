package org.duckcatmine.apocalypse.scenario.city;

import java.util.Comparator;
import java.util.List;
import java.util.function.IntFunction;
import org.bukkit.Material;
import org.bukkit.World;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Reuse the loom by the shop window. Homes and apartment cellars also contain ordinary looms. */
public final class ClothingSites {
    private ClothingSites() {}

    public record Site(int x, int y, int z, String name, int entryX, int entryZ) {
        public boolean intact(World world) {
            return world.isChunkLoaded(x >> 4, z >> 4)
                    && intact(h -> world.getBlockAt(x, h, z).getType());
        }

        boolean intact(IntFunction<Material> column) {
            return column.apply(y) == Material.LOOM && column.apply(y - 1) == Material.SPRUCE_PLANKS
                    && column.apply(y + 1) == Material.AIR;
        }
    }

    static Site loom(Placement p) {
        var frame = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        return new Site(frame.worldX(1, 1), p.floorY() + 1, frame.worldZ(1, 1),
                Venues.sign(PlaceType.CLOTHING, p.seed())[1],
                frame.worldX(p.width() / 2, -1), frame.worldZ(p.width() / 2, -1));
    }

    public static List<Site> forCity(CityLayout city) {
        return java.util.stream.Stream.concat(city.services().clothing().stream(),city.venues().entrySet().stream()
                .filter(e -> e.getValue() == PlaceType.CLOTHING).map(e -> loom(e.getKey()))).sorted(Comparator.comparingInt(Site::x).thenComparingInt(Site::z))
                .toList();
    }

    /** Paper self-test, including the standing tile between the loom and the first stock barrel. */
    public static String verify(CityLayout city) {
        int count = 0;
        for (var entry : city.venues().entrySet()) {
            if (entry.getValue() != PlaceType.CLOTHING) continue;
            Placement p = entry.getKey();
            Site site = loom(p);
            int x = site.x(), y = site.y(), z = site.z();
            var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
            var reachable = AccessAudit.verify(p, plan, true);
            int dx = p.front().getModX(), dz = p.front().getModZ();
            var door = new Pos(site.entryX() - dx, y, site.entryZ() - dz);
            if (!site.intact(h -> plan.blocks.getOrDefault(new Pos(x, h, z), B.AIR).getMaterial())
                    || !reachable.contains(new Pos(x - dx, y, z - dz))
                    || plan.blocks.getOrDefault(door, B.AIR).getMaterial() != Material.DARK_OAK_DOOR)
                throw new IllegalStateException("Métier à tisser inaccessible " + site);
            count++;
        }
        if (count == 0) throw new IllegalStateException("Aucune boutique de vêtements sur le plan");
        return count + " boutiques de vêtements accessibles";
    }
}
