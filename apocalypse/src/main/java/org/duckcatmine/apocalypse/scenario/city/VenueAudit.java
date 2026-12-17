package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Door;
import org.bukkit.generator.ChunkGenerator;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Paper SelfTest. Use isolated chunk buffers, never the running world's blocks. */
public final class VenueAudit {
    private VenueAudit() {}

    public static String verify(World world) {
        CityLayout city = CityLayout.of(4242, true);
        // On the historical grid, a folded streetlight at x=227 used to replace the sign at x=228.
        var grid = CityLayout.of(482131L, false);
        var corner = grid.placementsAt(228, -163).stream()
                .filter(p -> p.kind() == Kind.SHOP && p.minX() == 222 && p.minZ() == -162).findFirst().orElseThrow();
        verifyGenerated(world, grid, corner, grid.venues().get(corner));
        // The République shop sign projects over the second lane of the surface landing.
        var republic = CityLayout.of(1, true);
        var aboveLanding = republic.placementsAt(-12, -115).stream()
                .filter(p -> p.kind() == Kind.SHOP && p.minX() == -18 && p.minZ() == -114).findFirst().orElseThrow();
        verifyGenerated(world, republic, aboveLanding, republic.venues().get(aboveLanding));
        var types = EnumSet.range(PlaceType.CAFE, PlaceType.CHURCH);
        types.add(PlaceType.ARMORY);
        types.addAll(Venues.ADDITIONS);
        int plans = 0;
        for (var type : types) {
            for (int[] size : new int[][]{{12, 12}, {12, 15}, {12, 16}, {13, 15}, {13, 16}}) {
                for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                    var p = new Placement(Kind.SHOP, -19, -17, size[0], size[1], face, plans++, Terrain.CITY_Y);
                    var plan = new BlueprintCanvas();
                    Venues.render(frame(p, plan), p, type);
                    verifyVenue(p, type, plan);
                    var old = BuildingUpgrade.reference(p, city, 4);
                    for (Pos pos : old.containers.keySet()) if (plan.containers.containsKey(pos))
                        throw new IllegalStateException(type + " réutilise un stockage de commerce V4 " + pos);
                }
            }
            var sample = city.venues().entrySet().stream().filter(e -> e.getValue() == type)
                    .map(java.util.Map.Entry::getKey).min(Comparator.comparingLong(Placement::seed))
                    .orElseThrow(() -> new IllegalStateException("Aucune parcelle " + type));
            verifyGenerated(world, city, sample, type);
        }

        // Prefer one modular cellar and one terraced home. Local schematics are never restocked.
        var cellars = new ArrayList<Placement>(2);
        boolean bundled = StructureLibrary.bundledHouses();
        int r = CityLayout.CITY_CELLS;
        search: for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
            for (var p : city.cell(i, j).placements()) {
                if (!CellarStock.rich(p)) continue;
                boolean modular = HomeRepairs.porch(p);
                if (modular && !bundled) continue;
                if (bundled && !cellars.isEmpty() && HomeRepairs.porch(cellars.getFirst()) == modular) continue;
                cellars.add(p);
                if (cellars.size() == 2) break search;
            }
        }
        if (cellars.size() != 2) throw new IllegalStateException("Deux caves approvisionnées requises");
        for (var p : cellars) verifyGenerated(world, city, p, PlaceType.STOCKPILE);
        return plans + " plans, " + types.size() + " activités, " + (types.size() + 2)
                + " enseignes et 2 caves vérifiées dans les chunks, butin V4 préservé";
    }

    private static Frame frame(Placement p, BlueprintCanvas plan) {
        return new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
    }

    private static void verifyVenue(Placement p, PlaceType type, BlueprintCanvas plan) {
        Frame f = frame(p, plan);
        int mid = p.width() / 2, y = p.floorY() + 3;
        var sign = plan.blocks.get(new Pos(f.worldX(mid, -1), y, f.worldZ(mid, -1)));
        var support = plan.blocks.getOrDefault(new Pos(f.worldX(mid, 0), y, f.worldZ(mid, 0)), B.AIR);
        if (!(sign instanceof Directional facing) || sign.getMaterial() != Material.DARK_OAK_WALL_SIGN
                || facing.getFacing() != p.front() || !support.getMaterial().isSolid())
            throw new IllegalStateException("Enseigne absente ou sans support " + type + " " + p);
        if (plan.blocks.entrySet().stream().noneMatch(e -> e.getValue().getMaterial() == Material.GLASS_PANE
                && (e.getKey().x() == p.minX() || e.getKey().x() == p.maxX()
                || e.getKey().z() == p.minZ() || e.getKey().z() == p.maxZ())))
            throw new IllegalStateException("Vitrage extérieur absent " + type + " " + p);
        long stock = plan.containers.values().stream().filter(place -> place == type).count();
        if (type == PlaceType.ARMORY ? stock != 1 : stock < 3)
            throw new IllegalStateException("Butin incohérent " + type + " × " + stock + " " + p);
        if (type == PlaceType.BUNKER || type == PlaceType.RAIDER_CAMP) Strongholds.verify(p, type, plan);
        else AccessAudit.verify(p, plan);
    }

    private static void verifyGenerated(World world, CityLayout city, Placement p, PlaceType type) {
        var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
        var chunks = new HashMap<Long, ChunkGenerator.ChunkData>();
        plan.blocks.replaceAll((at, expected) -> {
            int cx = at.x() >> 4, cz = at.z() >> 4;
            var chunk = chunks.computeIfAbsent(Chunk.getChunkKey(cx, cz), key -> {
                var buffer = Bukkit.createChunkData(world);
                city.generate(buffer, cx, cz);
                return buffer;
            });
            var actual = chunk.getBlockData(at.x() & 15, at.y(), at.z() & 15);
            if ((expected instanceof Door || plan.containers.containsKey(at)) && !expected.equals(actual))
                throw new IllegalStateException("Porte ou réserve écrasée " + type + " " + at);
            return actual;
        });
        var old = BuildingUpgrade.reference(p, city, 4);
        if (type == PlaceType.STOCKPILE) {
            // Count the four basement reserves independently of the new cache above the bedrooms.
            var v8 = BuildingUpgrade.reference(p, city, 8);
            if (!v8.containers.entrySet().containsAll(old.containers.entrySet())
                    || v8.containers.size() != old.containers.size() + 4
                    || !plan.containers.entrySet().containsAll(v8.containers.entrySet())
                    || plan.containers.size() != v8.containers.size() + 1
                    || !plan.containers.containsKey(AtticUpgrade.stash(p))
                    || plan.containers.entrySet().stream().filter(e -> e.getValue() == type && e.getKey().y() < p.floorY()).count() != 4)
                throw new IllegalStateException("Réserves de cave incomplètes " + p);
            AccessAudit.verify(p, plan);
        } else verifyVenue(p, type, plan);

        for (var version : List.of(plan, old)) {
            version.containers.forEach((at, place) -> {
                if (city.placeAt(at.x(), at.y(), at.z()) != place)
                    throw new IllegalStateException("Butin non reconnu " + type + " " + at + " · " + place);
            });
        }
    }
}
