package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.BuildingUpgrade.Edit;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** V9. Compare the two finished roofs, including the street decor. Never replay a house over a live plot. */
public final class AtticUpgrade {
    private AtticUpgrade() {}

    static boolean supports(Placement p) {
        return RowAttics.supports(p) || HomeRepairs.porch(p) && StructureLibrary.bundledHouses();
    }

    static Pos stash(Placement p) {
        if (RowAttics.supports(p)) return RowAttics.stash(p);
        var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        for (var r : StructureLibrary.originalHouse(p.seed()).rows())
            if (r.y() == 11 && r.container())
                return new Pos(f.worldX(r.x(), r.z()), p.floorY() + r.y(), f.worldZ(r.x(), r.z()));
        throw new IllegalStateException("Réserve du grenier absente " + p);
    }

    static void populate(LimitedRegion region, int x0, int z0, Placement p) {
        var at = stash(p);
        int x = at.x(), y = at.y(), z = at.z();
        if (x < x0 || z < z0 || x >= x0 + 16 || z >= z0 + 16 || !region.isInRegion(x, y, z)
                || !(region.getBlockState(x, y, z) instanceof Container tile)) return;
        stamp(tile);
        region.setBlockState(x, y, z, tile);
    }

    private static void stamp(TileState tile) {
        tile.getPersistentDataContainer().set(Keys.ATTIC, PersistentDataType.BYTE, (byte) 1);
    }

    private static boolean installed(TileState tile) {
        return tile.getPersistentDataContainer().getOrDefault(Keys.ATTIC, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public static boolean searchable(CityLayout city, TileState tile) {
        for (var p : city.placementsAt(tile.getX(), tile.getZ())) {
            if (!supports(p) || tile.getY() < p.floorY() + 5) continue;
            if (stash(p).equals(new Pos(tile.getX(), tile.getY(), tile.getZ()))) return installed(tile);
        }
        return true;
    }

    static boolean inspect(DuckCatApocalypse plugin, World world, CityLayout city, Placement p) {
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.scenario().generatedCity()
                || !plugin.scenario().isEnabled() || plugin.renovator().running() || !HomeRepairs.loaded(p, world::isChunkLoaded)) return false;
        if (HomeRepairs.protectedBuilding(plugin, world, p)
                || HomeRepairs.porch(p) && StructureLibrary.previousHouse(p.seed()) == null) return true;
        var marker = new NamespacedKey(plugin, "home_attic_" + (p.minX() & 15) + "_" + (p.minZ() & 15));
        return upgrade(plugin, world, city, p, marker);
    }

    private static BlueprintCanvas reference(Placement p, CityLayout city, int revision) {
        var plan = BuildingUpgrade.reference(p, city, revision);
        if (RowAttics.supports(p)) UrbanDetails.decorate(p, plan);
        return plan;
    }

    private static Block block(World world, Pos pos) {
        return world.getBlockAt(pos.x(), pos.y(), pos.z());
    }

    private static boolean untouched(DuckCatApocalypse plugin, Block block) {
        return !plugin.placed().unreadable(block) && plugin.placed().get(block) == null && !plugin.siege().hasDamage(block);
    }

    // Vanilla recalculates connections and stair corners as neighbouring chunks finish.
    private static boolean matches(BlockData expected, BlockData live) {
        if (expected.equals(live)) return true;
        if (expected.getMaterial() != live.getMaterial() || live instanceof Waterlogged w && w.isWaterlogged()) return false;
        if (expected instanceof Stairs a && live instanceof Stairs b)
            return a.getFacing() == b.getFacing() && a.getHalf() == b.getHalf();
        return live instanceof MultipleFacing || live instanceof org.bukkit.block.data.type.Wall;
    }

    // The original upstairs wall can be missing even when every changed block still matches V8.
    private static boolean supported(World world, Pos at, Directional ladder, BlueprintCanvas before, BlueprintCanvas after) {
        var face = ladder.getFacing().getOppositeFace();
        var back = new Pos(at.x() + face.getModX(), at.y(), at.z() + face.getModZ());
        var wall = after.blocks.get(back);
        if (wall == null || !wall.getMaterial().isOccluding()) return false;
        // A changed support is checked by the normal edit pass and built along with the ladder.
        return !wall.equals(before.blocks.get(back)) || matches(wall, block(world, back).getBlockData());
    }

    private static boolean upgrade(DuckCatApocalypse plugin, World world, CityLayout city, Placement p, NamespacedKey marker) {
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        if (data.has(marker)) return true;
        var goal = stash(p);
        var before = reference(p, city, 8);
        var after = reference(p, city, 9);
        if (!after.containers.containsKey(goal) || before.containers.containsKey(goal)) return true;
        var points = new LinkedHashSet<>(before.blocks.keySet());
        points.addAll(after.blocks.keySet());
        var edits = new ArrayList<Edit>();
        boolean legacyRoof = false;
        // Allow both versions along a chunk seam. No other material may be replaced, even inside a truss.
        for (var at : points) {
            if (at.y() <= p.floorY() || !p.contains(at.x(), at.z())) continue;
            var old = before.blocks.getOrDefault(at, B.AIR);
            var next = after.blocks.getOrDefault(at, B.AIR);
            if (next.getMaterial() == Material.LADDER && !supported(world, at, (Directional) next, before, after)) return true;
            if (old.equals(next)) continue;
            var b = block(world, at);
            var live = b.getBlockData();
            if (!untouched(plugin, b) || !world.getWorldBorder().isInside(b.getLocation())) return true;
            if (matches(next, live)) {
                if (at.equals(goal) && (!(b.getState(false) instanceof TileState tile) || !installed(tile))) return true;
                continue;
            }
            if (!matches(old, live) || b.getState(false) instanceof TileState || before.containers.containsKey(at)
                    || after.containers.containsKey(at) && !at.equals(goal)) return true;
            // Do not recreate a removed cache in an already generated V9 roof, even before its first visit.
            if (at.y() >= goal.y() - 1 && old.getMaterial().isSolid()
                    && (at.x() >> 4) == (goal.x() >> 4) && (at.z() >> 4) == (goal.z() >> 4)) legacyRoof = true;
            edits.add(new Edit(at, live, next, after.containers.get(at)));
        }
        if (!edits.isEmpty()) {
            if (!legacyRoof && edits.stream().anyMatch(e -> e.pos().equals(goal))) return true;
            var bounds = new BoundingBox(p.minX(), p.floorY() + 1, p.minZ(), p.maxX() + 1, p.floorY() + 22, p.maxZ() + 1);
            for (var entity : world.getNearbyEntities(bounds)) {
                var box = entity.getBoundingBox().expand(0, .1, 0);
                for (var edit : edits) {
                    var q = edit.pos();
                    if (box.overlaps(new BoundingBox(q.x(), q.y(), q.z(), q.x() + 1, q.y() + 1, q.z() + 1))) return false;
                }
            }
        }
        int written = 0;
        try {
            for (var edit : edits) {
                var b = block(world, edit.pos());
                b.setBlockData(edit.after(), false);
                written++;
                if (edit.pos().equals(goal)) {
                    var tile = (TileState) b.getState();
                    stamp(tile);
                    if (!tile.update(false, false)) throw new IllegalStateException("Réserve du grenier non identifiée");
                }
            }
            data.set(marker, PersistentDataType.BYTE, (byte) 1);
        } catch (RuntimeException failure) {
            while (written > 0) {
                var edit = edits.get(--written);
                block(world, edit.pos()).setBlockData(edit.before(), false);
            }
            throw failure;
        }
        return true;
    }

    /** Paper self-test in the isolated sky fixture. Keep its completion key separate from real plots. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        var world = at.getWorld();
        var city = CityLayout.of(world);
        int rows = RowAttics.verify(city);
        if (!StructureLibrary.bundledHouses()) return rows + " rangées, pavillons locaux exclus";
        var p = new Placement(CityLayout.Kind.HOUSE_LARGE, at.getBlockX() - 7, at.getBlockZ() - 7,
                15, 14, BlockFace.EAST, 3, at.getBlockY());
        var marker = new NamespacedKey(plugin, "trial_attic");
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        var old = reference(p, city, 8);
        var next = reference(p, city, 9);
        var points = new LinkedHashSet<>(old.blocks.keySet());
        points.addAll(next.blocks.keySet());
        points.removeIf(q -> !p.contains(q.x(), q.z()));
        if (!plugin.scenario().isScenarioWorld(world) || data.has(marker) || HomeRepairs.protectedBuilding(plugin, world, p)
                || points.stream().anyMatch(q -> !block(world, q).isEmpty() || !untouched(plugin, block(world, q))))
            throw new IllegalStateException("Zone de test du grenier indisponible");
        var target = block(world, stash(p));
        try {
            for (var q : points) if (old.blocks.containsKey(q)) block(world, q).setBlockData(old.blocks.get(q), false);
            var bedroom = old.containers.entrySet().stream().filter(e -> e.getValue() == PlaceType.BEDROOM)
                    .findFirst().orElseThrow().getKey();
            var chest = block(world, bedroom);
            ((Container) chest.getState(false)).getInventory().setItem(2, org.bukkit.inventory.ItemStack.of(Material.DIAMOND));
            target.setType(Material.BARREL, false);
            upgrade(plugin, world, city, p, marker);
            if (data.has(marker) || installed((TileState) target.getState())) throw new IllegalStateException("Coffre privé converti");
            target.setBlockData(old.blocks.getOrDefault(stash(p), B.AIR), false);
            var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            var support = world.getBlockAt(f.worldX(9, 10), p.floorY() + 7, f.worldZ(9, 10));
            var wall = support.getBlockData();
            support.setType(Material.AIR, false);
            upgrade(plugin, world, city, p, marker);
            if (data.has(marker) || !support.isEmpty()) throw new IllegalStateException("Échelle sans mur");
            support.setBlockData(wall, false);
            var occupant = world.spawn(target.getLocation().add(.5, 0, .5), org.bukkit.entity.ArmorStand.class);
            try {
                if (upgrade(plugin, world, city, p, marker)) throw new IllegalStateException("Travaux dans un grenier occupé");
            } finally { occupant.remove(); }
            if (!upgrade(plugin, world, city, p, marker) || !data.has(marker) || !installed((TileState) target.getState())
                    || !((Container) chest.getState(false)).getInventory().contains(Material.DIAMOND))
                throw new IllegalStateException("Migration du grenier incomplète");
            AccessAudit.verifyAttic(p, next, q -> block(world, q).getBlockData());
            target.setType(Material.AIR, false);
            upgrade(plugin, world, city, p, marker);
            if (!target.isEmpty()) throw new IllegalStateException("Réserve recréée");
            return rows + " rangées, accès au grenier, dépôt préservé et migration unique";
        } finally {
            data.remove(marker);
            for (var q : points) block(world, q).setType(Material.AIR, false);
        }
    }
}
