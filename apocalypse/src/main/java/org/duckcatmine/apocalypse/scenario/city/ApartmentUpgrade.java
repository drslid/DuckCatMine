package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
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
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.BuildingUpgrade.Edit;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** V10. Refit only the changed masonry and fittings. Never rebuild a live floor or replace a tile. */
final class ApartmentUpgrade {
    private ApartmentUpgrade() {}

    static boolean inspect(DuckCatApocalypse plugin, World world, CityLayout city, Placement p) {
        if (!ApartmentStyles.supports(p)) return true;
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.scenario().generatedCity()
                || !plugin.scenario().isEnabled() || plugin.renovator().running()
                || !HomeRepairs.loaded(p, world::isChunkLoaded)) return false;
        if (HomeRepairs.protectedBuilding(plugin, world, p)) return true;
        var marker = new NamespacedKey(plugin, "apartment_style_" + (p.minX() & 15) + "_" + (p.minZ() & 15));
        return upgrade(plugin, world, city, p, marker);
    }

    /** The style is an overlay. Weathering and bridges have the final word on both versions. */
    private static List<Edit> changes(CityLayout city, Placement p) {
        var before = BuildingUpgrade.reference(p, city, 9);
        var overlay = new BlueprintCanvas();
        ApartmentStyles.render(p, new Frame(overlay, p.minX(), p.minZ(), p.width(), p.depth(), p.front()), 10);
        var cell = city.cell(CityLayout.cellOf(p.minX()), CityLayout.cellOf(p.minZ()));
        UrbanDetails.decorate(p, before, 9);
        UrbanDetails.decorate(p, overlay, 10);
        RoofRoutes.render(cell, before);
        RoofRoutes.render(cell, overlay);
        var changes = new ArrayList<Edit>();
        for (var entry : overlay.blocks.entrySet()) {
            var q = entry.getKey();
            if (q.y() < p.floorY() || !p.contains(q.x(), q.z())) continue;
            var old = before.blocks.getOrDefault(q, B.AIR);
            var next = entry.getValue();
            if (old.equals(next)) continue;
            if (before.containers.containsKey(q) || overlay.containers.containsKey(q))
                throw new IllegalStateException("Réserve déplacée " + q);
            changes.add(new Edit(q, old, next, null));
        }
        return changes;
    }

    private static Block block(World world, Pos q) {
        return world.getBlockAt(q.x(), q.y(), q.z());
    }

    private static boolean upgrade(DuckCatApocalypse plugin, World world, CityLayout city, Placement p, NamespacedKey marker) {
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        if (data.has(marker)) return true;
        var edits = new ArrayList<Edit>();
        boolean legacy = false;
        for (var change : changes(city, p)) {
            var b = block(world, change.pos());
            var live = b.getBlockData();
            // The city can straddle two generations at a chunk boundary.
            if (HomeRepairs.matches(change.after(), live)) continue;
            if (!HomeRepairs.matches(change.before(), live) || !HomeRepairs.untouched(plugin, b)
                    || b.getState(false) instanceof TileState || !world.getWorldBorder().isInside(b.getLocation())) return true;
            // The balcony can be one block closer to a neighbouring claim than the walls.
            if ((b.getX() < p.minX() || b.getX() > p.maxX() || b.getZ() < p.minZ() || b.getZ() > p.maxZ())
                    && !plugin.placed().claimsAt(b.getLocation()).isEmpty()) return true;
            if (live.getMaterial().isOccluding()) legacy = true;
            edits.add(new Edit(change.pos(), live, change.after(), null));
        }
        // A missing decoration alone is never evidence of a V9 tower.
        if (!legacy && !edits.isEmpty()) return true;
        return HomeRepairs.commit(world, p, marker, edits, (edit, b) -> {
            if (!HomeRepairs.matches(edit.after(), b.getBlockData()))
                throw new IllegalStateException("Façade incomplète " + edit.pos());
        });
    }

    /** Disposable Paper fixture. Exercise the exact delta, including conflicts and restart markers. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        World world = at.getWorld();
        var city = CityLayout.of(world);
        ApartmentStyles.verify(city);
        var p = new Placement(CityLayout.Kind.APARTMENT, at.getBlockX() - 7, at.getBlockZ() - 7,
                15, 15, BlockFace.EAST, 42, at.getBlockY());
        var marker = new NamespacedKey(plugin, "trial_apartment_style");
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        var delta = changes(city, p);
        var old = BuildingUpgrade.reference(p, city, 9);
        var stock = old.containers.entrySet().stream().filter(e -> e.getValue() == PlaceType.BEDROOM)
                .findFirst().orElseThrow().getKey();
        var chest = block(world, stock);
        if (!plugin.scenario().isScenarioWorld(world) || HomeRepairs.protectedBuilding(plugin, world, p)
                || data.has(marker) || !chest.isEmpty() || !HomeRepairs.untouched(plugin, chest)
                || delta.stream().anyMatch(e -> !block(world, e.pos()).isEmpty() || !HomeRepairs.untouched(plugin, block(world, e.pos()))))
            throw new IllegalStateException("Zone de test de l’immeuble indisponible");
        var first = delta.getFirst();
        var last = delta.getLast();
        var target = block(world, last.pos());
        try {
            for (var e : delta) block(world, e.pos()).setBlockData(e.before(), false);
            chest.setBlockData(old.blocks.get(stock), false);
            var inventory = ((Container) chest.getState(false)).getInventory();
            inventory.setItem(5, ItemStack.of(Material.DIAMOND));
            plugin.placed().put(target, new PlacedBlocks.Placed("test", UUID.randomUUID(), 0));
            upgrade(plugin, world, city, p, marker);
            if (data.has(marker) || !block(world, first.pos()).getBlockData().equals(first.before()))
                throw new IllegalStateException("Bloc posé ignoré ou travaux partiels");
            plugin.placed().remove(target);
            var occupant = world.spawn(target.getLocation().add(.5, 0, .5), org.bukkit.entity.ArmorStand.class);
            try {
                if (upgrade(plugin, world, city, p, marker)) throw new IllegalStateException("Travaux dans un passage occupé");
            } finally { occupant.remove(); }
            if (!upgrade(plugin, world, city, p, marker) || !data.has(marker) || !inventory.contains(Material.DIAMOND)
                    || delta.stream().anyMatch(e -> !HomeRepairs.matches(e.after(), block(world, e.pos()).getBlockData())))
                throw new IllegalStateException("Immeuble incomplet ou dépôt perdu");
            target.setBlockData(last.before(), false);
            upgrade(plugin, world, city, p, marker);
            if (!target.getBlockData().equals(last.before())) throw new IllegalStateException("Travaux répétés");
            return "9 styles, 4 orientations, accès, dépôt et travaux uniques vérifiés";
        } finally {
            plugin.placed().remove(target);
            data.remove(marker);
            // The next fixture uses the same plot. A dropped test diamond would keep it occupied.
            if (chest.getState(false) instanceof Container stockpile) stockpile.getInventory().clear(5);
            chest.setType(Material.AIR, false);
            for (var e : delta) block(world, e.pos()).setType(Material.AIR, false);
        }
    }
}
