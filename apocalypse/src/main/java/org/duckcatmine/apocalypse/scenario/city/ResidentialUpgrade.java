package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.LightningRod;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.BuildingUpgrade.Edit;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Compare the finished buildings, including damaged storeys and bridges, before touching a single block. */
final class ResidentialUpgrade {
    private ResidentialUpgrade() {}

    static boolean changesStyle(Placement p) {
        if (ApartmentStyles.supports(p)) return ApartmentStyles.style(p.seed(), 12) != ApartmentStyles.style(p.seed(), 13);
        return HomeRepairs.porch(p) && StructureLibrary.bundledHouses()
                && !Pavilions.model(p.seed(), 12).equals(Pavilions.model(p.seed(), 13));
    }

    /** Called by HomeRepairs only for loaded neighbourhoods. An old attic or V9 façade is repaired first. */
    static boolean inspect(DuckCatApocalypse plugin, World world, CityLayout city, Placement p) {
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.scenario().isEnabled()
                || !plugin.scenario().generatedCity() || plugin.renovator().running()
                || !HomeRepairs.loaded(p, world::isChunkLoaded)) return false;
        if (HomeRepairs.protectedBuilding(plugin, world, p)) return true;
        String suffix = (p.minX() & 15) + "_" + (p.minZ() & 15);
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        var marker = new NamespacedKey(plugin, "home_v16_" + suffix);
        if (data.has(marker)) return true;
        int from = data.has(new NamespacedKey(plugin, "home_v15_" + suffix)) ? 15
                : data.has(new NamespacedKey(plugin, "home_v14_" + suffix)) ? 14
                : changesStyle(p) && !data.has(new NamespacedKey(plugin, "home_v13_" + suffix)) ? 12 : 13;
        return upgrade(plugin, world, city, p, marker, from, 16);
    }

    private static BlueprintCanvas plan(CityLayout city, Placement p, int revision) {
        var result = BuildingUpgrade.reference(p, city, revision);
        if (p.kind() == Kind.APARTMENT) {
            UrbanDetails.decorate(p, result, revision);
            RoofRoutes.render(city.cell(CityLayout.cellOf(p.minX()), CityLayout.cellOf(p.minZ())), result);
        }
        return result;
    }

    /** Plans 5 and 6 added occasional ornaments after V14. Reproduce the exact old height,
     * seed and ceiling checks. Leave unrelated flowers and lamps in place. */
    private static BlueprintCanvas tabletops(Placement p, BlueprintCanvas original, BlueprintCanvas before,
                                             BlueprintCanvas after) {
        var decorated = new BlueprintCanvas();
        decorated.blocks.putAll(before.blocks);
        decorated.containers.putAll(before.containers);
        int levels = switch (p.kind()) {
            case APARTMENT -> Homes.storeys(p.seed());
            case HOUSE_LARGE -> 2;
            default -> 1;
        };
        for (int level = 0; level < levels; level++) {
            int y = p.floorY() + 1 + level * 4;
            for (int x = p.minX() + 1; x < p.maxX(); x++) for (int z = p.minZ() + 1; z < p.maxZ(); z++) {
                Pos base = new Pos(x, y, z), top = new Pos(x, y + 1, z);
                var support = original.blocks.getOrDefault(base, B.AIR);
                var item = LivingRooms.tabletop(support.getMaterial(), p.seed() + level, x, z);
                if (item == null || !original.blocks.getOrDefault(top, B.AIR).getMaterial().isAir()
                        || !original.blocks.getOrDefault(new Pos(x, y + 2, z), B.AIR).getMaterial().isAir()
                        || !(original.blocks.getOrDefault(new Pos(x, y + 3, z), B.AIR).getMaterial().isSolid()
                        || original.blocks.getOrDefault(new Pos(x, y + 4, z), B.AIR).getMaterial().isSolid())) continue;
                // A V15 renovation kept props where neither the support nor its clearance
                // changed. Only recognise those exact old positions, never the entire V14 plan.
                if (before != original && (!support.equals(before.blocks.getOrDefault(base, B.AIR))
                        || before.decor.containsKey(top)
                        || !before.blocks.getOrDefault(top, B.AIR).getMaterial().isAir())) continue;
                if (after.decor.containsKey(top) || !support.equals(after.blocks.getOrDefault(base, B.AIR))
                        || !after.blocks.getOrDefault(top, B.AIR).getMaterial().isAir())
                    decorated.set(x, y + 1, z, B.of(item));
            }
        }
        return decorated;
    }

    private static List<Edit> changes(Placement p, List<BlueprintCanvas> previous, BlueprintCanvas after) {
        var before = previous.getFirst();
        var points = new LinkedHashSet<>(before.blocks.keySet());
        points.addAll(after.blocks.keySet());
        for (var plan : previous) {
            if (!plan.containers.equals(after.containers)) throw new IllegalStateException("Fouilles déplacées " + p);
            if (plan != before) points.addAll(plan.blocks.keySet());
        }
        var delta = new ArrayList<Edit>();
        for (Pos q : points) {
            if (q.y() < p.floorY() || !p.contains(q.x(), q.z())) continue;
            var old = before.blocks.getOrDefault(q, B.AIR);
            var next = after.blocks.getOrDefault(q, B.AIR);
            boolean different = false;
            for (var plan : previous) {
                var original = plan.blocks.getOrDefault(q, B.AIR);
                if (original.equals(next)) continue;
                if (plan.containers.containsKey(q) || original instanceof Bed || next instanceof Bed)
                    throw new IllegalStateException("Lit ou réserve modifié " + q);
                different = true;
            }
            if (!different) continue;
            delta.add(new Edit(q, old, next, null));
        }
        return delta;
    }

    private static Block block(World world, Pos q) {
        return world.getBlockAt(q.x(), q.y(), q.z());
    }

    private static boolean matches(BlockData plan, BlockData live) {
        // The unsealed rod at the top of the original lookout weathers in loaded chunks.
        if (plan.getMaterial() == Material.LIGHTNING_ROD && plan instanceof LightningRod a && live instanceof LightningRod b) {
            return switch (live.getMaterial()) {
                case LIGHTNING_ROD, EXPOSED_LIGHTNING_ROD, WEATHERED_LIGHTNING_ROD, OXIDIZED_LIGHTNING_ROD ->
                        a.getFacing() == b.getFacing() && !b.isWaterlogged() && !b.isPowered();
                default -> false;
            };
        }
        // Neighbours recalculate distance to a log, including for non-decaying foliage.
        return HomeRepairs.matches(plan, live) || plan.getMaterial() == live.getMaterial()
                && plan instanceof Leaves a && live instanceof Leaves b && a.isPersistent() && b.isPersistent()
                && !b.isWaterlogged();
    }

    private static boolean upgrade(DuckCatApocalypse plugin, World world, CityLayout city, Placement p,
                                   NamespacedKey marker, int from, int to) {
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        if (data.has(marker)) return true;
        var edits = new ArrayList<Edit>();
        boolean legacy = false;
        // Preflight the union once. Adjacent chunks may still contain V12 through V16.
        var after = plan(city, p, to);
        var previous = new ArrayList<BlueprintCanvas>();
        for (int revision = to - 1; revision >= from; revision--) previous.add(plan(city, p, revision));
        if (to >= 15 && city.harbour()) {
            var original = from > 14 ? plan(city, p, 14) : previous.get(to - 1 - 14);
            previous.add(tabletops(p, original, from > 14 ? previous.getFirst() : original, after));
        }
        for (var change : changes(p, previous, after)) {
            var b = block(world, change.pos());
            var live = b.getBlockData();
            if (matches(change.after(), live)) continue;
            boolean original = false;
            for (var old : previous)
                if (matches(old.blocks.getOrDefault(change.pos(), B.AIR), live)) { original = true; break; }
            if (!original || !HomeRepairs.untouched(plugin, b)
                    || b.getState(false) instanceof TileState || !world.getWorldBorder().isInside(b.getLocation())
                    || !plugin.placed().claimsAt(b.getLocation()).isEmpty()) return true;
            // A washroom may only replace an original stair or slab. Both prove the old layout.
            if (!live.getMaterial().isAir()) legacy = true;
            edits.add(new Edit(change.pos(), live, change.after(), null));
        }
        // Never refill a hole or recreate missing decorations on evidence of air alone.
        if (!legacy && !edits.isEmpty()) return true;
        return HomeRepairs.commit(world, p, marker, edits, (edit, b) -> {
            if (!matches(edit.after(), b.getBlockData()))
                throw new IllegalStateException("Habitation incomplète " + edit.pos());
        });
    }

    /** Disposable Paper fixture. Exercise the actual upgrade of each new design across chunk seams. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        var world = at.getWorld();
        if (!plugin.scenario().isScenarioWorld(world)) throw new IllegalStateException("Scénario de test requis");
        var city = CityLayout.of(world);
        int homes = 0;
        if (StructureLibrary.bundledHouses()) {
            for (int seed : new int[]{15, 20, 40, 77, 98}) {
                var p = new Placement(Kind.HOUSE_LARGE, at.getBlockX() - 7, at.getBlockZ() - 7, 15, 14,
                        BlockFace.NORTH, seed, at.getBlockY());
                exercise(plugin, world, city, p, 13);
                if (seed == 15) {
                    exercise(plugin, world, city, p, 14);
                    exercise(plugin, world, city, p, 15);
                    exercise(plugin, world, city, p, 16);
                }
                homes++;
            }
        }
        for (int seed : new int[]{30, 438, 350, 826, 1087}) {
            var p = new Placement(Kind.APARTMENT, at.getBlockX() - 7, at.getBlockZ() - 7, 15, 15,
                    BlockFace.WEST, seed, at.getBlockY());
            exercise(plugin, world, city, p, 13);
            if (seed == 30) {
                exercise(plugin, world, city, p, 14);
                exercise(plugin, world, city, p, 15);
                exercise(plugin, world, city, p, 16);
            }
        }
        // A harbour-plan apartment with an old auto-generated tabletop in a new appliance bay.
        var furnished = new Placement(Kind.APARTMENT, at.getBlockX() - 7, at.getBlockZ() - 7, 15, 15,
                BlockFace.WEST, 0, at.getBlockY());
        var harbour = CityLayout.of(world.getSeed(), true, true, 6);
        exercise(plugin, world, harbour, furnished, 15);
        exercise(plugin, world, harbour, furnished, 16);
        for (var kind : new Kind[]{Kind.HOUSE_SMALL, Kind.HOUSE_LARGE}) {
            var p = new Placement(kind, at.getBlockX() - 7, at.getBlockZ() - 7, 12, 15,
                    BlockFace.SOUTH, 42, at.getBlockY());
            exercise(plugin, world, city, p, 14);
            exercise(plugin, world, city, p, 15);
            exercise(plugin, world, city, p, 16);
        }
        return homes + " pavillons, 6 immeubles et 2 maisons en rangée, salons V16, anciennes tablettes, conflits et dépôts conservés";
    }

    private static void exercise(DuckCatApocalypse plugin, World world, CityLayout city, Placement p, int to) {
        var marker = new NamespacedKey(plugin, "trial_home_v" + to);
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        var before = plan(city, p, to - 1);
        var after = plan(city, p, to);
        boolean ornaments = p.kind() == Kind.APARTMENT && p.seed() == 0 && city.harbour();
        var decorated = ornaments ? tabletops(p, plan(city, p, 14), before, after) : before;
        var delta = changes(p, List.of(decorated), after);
        if (to == 13 && !changesStyle(p) || delta.isEmpty()) throw new IllegalStateException("Variante inchangée " + p);
        var stock = after.containers.entrySet().stream().filter(e -> e.getValue() == PlaceType.BEDROOM)
                .findFirst().orElseThrow().getKey();
        var chest = block(world, stock);
        if (data.has(marker) || HomeRepairs.protectedBuilding(plugin, world, p)
                || !chest.isEmpty() || !HomeRepairs.untouched(plugin, chest)
                || delta.stream().anyMatch(e -> !block(world, e.pos()).isEmpty() || !HomeRepairs.untouched(plugin, block(world, e.pos()))))
            throw new IllegalStateException("Zone de test de l’habitation indisponible " + p);
        var first = delta.getFirst();
        var last = delta.getLast();
        var blocked = block(world, last.pos());
        try {
            for (var e : delta) block(world, e.pos()).setBlockData(e.before(), false);
            chest.setBlockData(before.blocks.get(stock), false);
            var inventory = ((Container) chest.getState(false)).getInventory();
            inventory.setItem(5, ItemStack.of(Material.DIAMOND));
            plugin.placed().put(blocked, new PlacedBlocks.Placed("test", UUID.randomUUID(), 0));
            upgrade(plugin, world, city, p, marker, to - 1, to);
            if (data.has(marker) || !matches(first.before(), block(world, first.pos()).getBlockData()))
                throw new IllegalStateException("Écriture partielle malgré un bloc posé " + p);
            plugin.placed().remove(blocked);
            if (to == 13 && p.seed() == 98) {
                var rod = delta.stream().filter(e -> e.before().getMaterial() == Material.LIGHTNING_ROD).findFirst().orElseThrow();
                var top = block(world, rod.pos());
                top.setType(Material.WAXED_OXIDIZED_LIGHTNING_ROD, false);
                upgrade(plugin, world, city, p, marker, to - 1, to);
                if (data.has(marker)) throw new IllegalStateException("Paratonnerre ciré remplacé");
                top.setType(Material.OXIDIZED_LIGHTNING_ROD, false);
                if (!matches(rod.before(), top.getBlockData()))
                    throw new IllegalStateException("Patine inattendue " + rod.before() + " / " + top.getBlockData());
            } else if (ornaments) {
                var old = delta.stream().filter(e -> !e.before().equals(before.blocks.getOrDefault(e.pos(), B.AIR)))
                        .findFirst().orElseThrow(() -> new IllegalStateException("Ancienne tablette absente"));
                var top = block(world, old.pos());
                top.setType(Material.POTTED_CACTUS, false);
                upgrade(plugin, world, city, p, marker, to - 1, to);
                if (data.has(marker) || top.getType() != Material.POTTED_CACTUS)
                    throw new IllegalStateException("Plante inconnue remplacée");
                top.setBlockData(old.before(), false);
            } else {
                // A section generated since the update must not prevent the neighbouring chunk from catching up.
                for (var e : delta) if ((e.pos().x() >> 4) == (first.pos().x() >> 4))
                    block(world, e.pos()).setBlockData(e.after(), false);
            }
            if (!upgrade(plugin, world, city, p, marker, to - 1, to))
                throw new IllegalStateException("Emplacement occupé " + p);
            if (!data.has(marker)) throw new IllegalStateException("Rénovation refusée " + p);
            if (!inventory.contains(Material.DIAMOND)) throw new IllegalStateException("Dépôt manquant " + p);
            for (var e : delta) if (!matches(e.after(), block(world, e.pos()).getBlockData()))
                throw new IllegalStateException("Raccord incomplet " + e.pos() + " dans " + p);
            blocked.setBlockData(last.before(), false);
            upgrade(plugin, world, city, p, marker, to - 1, to);
            if (!matches(last.before(), blocked.getBlockData())) throw new IllegalStateException("Travaux répétés");
        } finally {
            plugin.placed().remove(blocked);
            data.remove(marker);
            // The next fixture uses the same plot. A dropped test diamond would keep it occupied.
            if (chest.getState(false) instanceof Container stockpile) stockpile.getInventory().clear(5);
            chest.setType(Material.AIR, false);
            for (var e : delta) block(world, e.pos()).setType(Material.AIR, false);
        }
    }
}
