package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Paper self-test only. Exercise all room plans and the furniture written to actual chunk buffers. */
final class InteriorAudit {
    private InteriorAudit() {}

    static void verify(CityLayout city) {
        var houses = new HashSet<Integer>();
        var flats = new HashSet<Integer>();
        var directions = new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
        for (var face : directions) {
            for (var kind : new Kind[]{Kind.FARM, Kind.CABIN}) {
                int size = kind == Kind.FARM ? 44 : 11;
                var p = new Placement(kind, -1601, 1721, size, size, face, 42, 71);
                var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
                verifyFurniture(city, p, plan, q -> plan.blocks.getOrDefault(q, B.AIR));
                // The historic dwellings are inset. Check the home separately from the barn.
                var f = new Frame(null, p.minX(), p.minZ(), size, size, face);
                int u = kind == Kind.FARM ? 7 : 5, v = kind == Kind.FARM ? 4 : 2, radius = kind == Kind.FARM ? 4 : 3;
                var start = new Pos(f.worldX(u, v), p.floorY() + 1, f.worldZ(u, v));
                var house = new HashSet<Pos>();
                for (int x = -radius; x <= radius; x++) for (int z = 0; z <= 2 * radius; z++)
                    house.add(new Pos(f.worldX(u+x, v+z), start.y(), f.worldZ(u+x, v+z)));
                plan.containers.keySet().retainAll(house);
                plan.blocks.keySet().removeIf(at -> !house.contains(new Pos(at.x(), start.y(), at.z())));
                verifyRoutes(p, plan, AccessAudit.walk(plan, start, house::contains, true));
            }
            for (int width = 7; width <= 9; width++) for (int depth = 8; depth <= 10; depth++)
                check(city, new Placement(Kind.HOUSE_SMALL, 0, 0, width, depth, face, 81, Terrain.CITY_Y));
            for (int width = 9; width <= 11; width++) for (int depth = 9; depth <= 11; depth++)
                check(city, new Placement(Kind.HOUSE_LARGE, 0, 0, width, depth, face, 7, Terrain.CITY_Y));
            check(city, new Placement(Kind.FARMHOUSE, 0, 0, 9, 9, face, 42, Terrain.CITY_Y));
        }
        for (int seed = 0; seed < 2048; seed++) {
            var face = directions[seed % 4];
            if (houses.add(Interiors.house(seed))) {
                if (StructureLibrary.bundledHouses())
                    check(city, new Placement(Kind.HOUSE_LARGE, -17, -19, 15, 14, face, seed, Terrain.CITY_Y));
                check(city, new Placement(Kind.HOUSE_SMALL, -17, -19, 12, 15, face, seed, Terrain.CITY_Y));
                check(city, new Placement(Kind.HOUSE_LARGE, -17, -19, 13, 16, face, seed, Terrain.CITY_Y));
            }
            if (flats.add(Interiors.flat(seed, 0, false)))
                check(city, new Placement(Kind.APARTMENT, -17, -19, 15, 15, face, seed, Terrain.CITY_Y));
            if (houses.size() == Interiors.COUNT && flats.size() == Interiors.COUNT) return;
        }
        throw new IllegalStateException("Plan intérieur introuvable");
    }

    private static void check(CityLayout city, Placement p) {
        var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
        Function<Pos, BlockData> read = q -> plan.blocks.getOrDefault(q, B.AIR);
        verifyFurniture(city, p, plan, read);
        AccessAudit.verifyHomeDoors(p, plan, read);
        if (AtticUpgrade.supports(p)) AccessAudit.verifyAttic(p, plan, read);
        verifyRoutes(p, plan, AccessAudit.verify(p, plan, true));
    }

    /** Narrow rooms place the coffee table at the side of the screen to keep both aisles. */
    private static void screen(BlueprintCanvas plan, Pos at, BlockFace face) {
        for (int d = 1; d <= 5; d++) {
            Pos floor = new Pos(at.x() + d * face.getModX(), at.y() - 1, at.z() + d * face.getModZ());
            if (!plan.blocks.getOrDefault(new Pos(floor.x(), at.y(), floor.z()), B.AIR).getMaterial().isAir()) break;
            var seat = plan.decor.get(floor);
            if (seat != null && seat.model().equals("sofa") && seat.facing() == face.getOppositeFace()) return;
        }
        throw new IllegalStateException("Écran sans vue depuis le canapé " + at);
    }

    /** Test at floor height. A path on the other side of a corner, or from the stair below,
     * is no use for a tap, storage, appliance, bed or seat. */
    static void verifyRoutes(Placement p, BlueprintCanvas plan, Set<Pos> route) {
        for (Pos stock : plan.containers.keySet()) if (!RegionalAccess.approach(route, stock, 0))
            throw new IllegalStateException("Rangement inaccessible " + stock + " dans " + p);
        plan.blocks.forEach((at, data) -> {
            if (data instanceof Bed bed && !RegionalAccess.bed(route, at, bed)
                    || data.getMaterial() == Material.FURNACE && !RegionalAccess.approach(route, at, 0))
                throw new IllegalStateException("Lit ou four inaccessible " + at + " dans " + p);
        });
        plan.decor.forEach((at, decor) -> {
            Pos stand = decor.floorStanding() ? at : new Pos(at.x(), at.y() - 1, at.z());
            var face = decor.facing();
            if (!RegionalAccess.face(route, stand, face))
                throw new IllegalStateException("Face inaccessible " + decor + " en " + at + " dans " + p);
            if (decor.model().equals("toilet") && !RegionalAccess.backing(plan, at, face))
                throw new IllegalStateException("WC sans mur plein " + at + " dans " + p);
            if (decor.model().equals("tv")) screen(plan, at, face);
        });
    }

    static void verifyFurniture(CityLayout city, Placement p, BlueprintCanvas plan, Function<Pos, BlockData> read) {
        int homes = p.kind() == Kind.APARTMENT ? 2 * Homes.storeys(p.seed()) : 1;
        var counts = new java.util.HashMap<String, Integer>();
        plan.decor.forEach((at, decor) -> {
            var floor = new Pos(at.x(), at.y() - 1, at.z());
            var support = plan.blocks.getOrDefault(floor, B.AIR).getMaterial();
            var piece = new FurniturePlan.Piece(at, decor, support);
            Material space = read.apply(at).getMaterial();
            if (support.isAir() || !piece.accepts(read.apply(floor).getMaterial(), space,
                    read.apply(new Pos(at.x(), at.y() + 1, at.z())).getMaterial()))
                throw new IllegalStateException("Décor obstrué " + decor + " en " + at + " sur " + support + " dans " + p);
            if (decor.sink() && !ResidentialTaps.matches(p, floor.x(), floor.y(), floor.z(),
                    space == Material.TRIPWIRE_HOOK, false))
                throw new IllegalStateException("Robinet sans raccord " + at + " dans " + p);
            if (decor.electric() && plan.containers.containsKey(floor))
                throw new IllegalStateException("Appareil sur une réserve " + at + " dans " + p);
            counts.merge(decor.model(), 1, Integer::sum);
        });
        if (counts.getOrDefault("sink", 0) != homes * 2 || counts.getOrDefault("shower", 0) != homes
                || counts.getOrDefault("toilet", 0) != homes || counts.getOrDefault("tv", 0) != homes
                || (HomeInteriors.supports(p) || HomeRepairs.porch(p)) && counts.getOrDefault("table", 0) != homes
                || (HomeInteriors.supports(p) || HomeRepairs.porch(p)) && counts.getOrDefault("microwave", 0) != homes)
            throw new IllegalStateException("Équipement incomplet " + counts + " dans " + p);
        var before = BuildingUpgrade.reference(p, city, 13);
        if (!plan.containers.equals(before.containers)) throw new IllegalStateException("Réserves déplacées " + p);
        int changes = 0;
        for (var entry : plan.blocks.entrySet()) {
            Pos q = entry.getKey();
            var old = before.blocks.getOrDefault(q, B.AIR);
            var next = entry.getValue();
            if (old.equals(next)) continue;
            if (old instanceof Bed || old instanceof Door || plan.containers.containsKey(q)
                    || old.getMaterial() == Material.TRIPWIRE_HOOK || old.getMaterial() == Material.FURNACE
                    || q.y() < p.floorY() || !p.contains(q.x(), q.z()))
                throw new IllegalStateException("Équipement déplacé " + old + " en " + q);
            if (!HomeRepairs.matches(next, read.apply(q)))
                throw new IllegalStateException("Mobilier absent " + next + " en " + q + " dans " + p);
            changes++;
        }
        if (changes == 0) throw new IllegalStateException("Aucun aménagement " + p);
    }
}
