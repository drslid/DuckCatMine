package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashSet;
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
        var plan = BuildingUpgrade.reference(p, city, 14);
        Function<Pos, BlockData> read = q -> plan.blocks.getOrDefault(q, B.AIR);
        verifyFurniture(city, p, plan, read);
        AccessAudit.verifyHomeDoors(p, plan, read);
        if (AtticUpgrade.supports(p)) AccessAudit.verifyAttic(p, plan, read);
        else AccessAudit.verify(p, plan, true);
    }

    static void verifyFurniture(CityLayout city, Placement p, BlueprintCanvas plan, Function<Pos, BlockData> read) {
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
