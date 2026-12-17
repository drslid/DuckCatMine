package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

/** Offline, per-station conversion. Work only on the differences between the two known furniture plans. */
final class MetroFurnitureUpgrade {
    private MetroFurnitureUpgrade() {}

    private record Change(BlockState before, BlockData desired) {}

    static String run(DuckCatApocalypse plugin, World world, Stop stop, boolean apply) {
        MetroUpgrade.loadExisting(world, stop, -11, -8, 14, 8);
        var previous = new BlueprintCanvas();
        var target = new BlueprintCanvas();
        Metro.station(Metro.frame(previous, stop), stop, true);
        var frame = Metro.frame(target, stop);
        Metro.station(frame, stop, false);
        // Check the whole seating area, even where empty air is identical in both plans.
        // A player-built obstruction must not be erased, nor leave an inaccessible seat behind.
        var clearance = new java.util.HashSet<BlueprintCanvas.Pos>();
        for (var bench : MetroFurniture.BENCHES) {
            for (int u = bench.centre() - 1; u <= bench.centre() + 1; u++)
                for (int row = 0; row <= bench.depth(); row++)
                    for (int h = 0; h <= 3; h++)
                        clearance.add(new BlueprintCanvas.Pos(frame.worldX(u, bench.row(row)), Metro.FLOOR + h,
                                frame.worldZ(u, bench.row(row))));
        }
        // The seating upgrades and the original halls had identical empty lower landings.
        // Check the aisle and its approach, including the original support pillar at (12, 7).
        for (var machine : MetroFurniture.MACHINES) {
            if (machine == MetroFurniture.RARE) continue;
            for (int u = machine.u() - 2; u < machine.u(); u++)
                for (int h = 0; h <= 3; h++)
                    clearance.add(new BlueprintCanvas.Pos(frame.worldX(u, machine.v()), Metro.FLOOR + h,
                            frame.worldZ(u, machine.v())));
        }
        List<Change> changes = new ArrayList<>();
        for (var entry : target.blocks.entrySet()) {
            var pos = entry.getKey();
            var original = previous.blocks.get(pos);
            var desired = entry.getValue();
            if (desired.equals(original) && !clearance.contains(pos)) continue;
            if (original == null || !world.isChunkLoaded(pos.x() >> 4, pos.z() >> 4)
                    || plugin.renovator().protectedArea(world, pos.x(), pos.z()))
                throw new IllegalStateException("Quai protégé ou indisponible " + pos);
            var block = world.getBlockAt(pos.x(), pos.y(), pos.z());
            var actual = block.getBlockData();
            if ((!actual.equals(original) && !actual.equals(desired))
                    || plugin.placed().get(block) != null || plugin.placed().unreadable(block)
                    || !plugin.placed().claimsAt(block.getLocation()).isEmpty() || plugin.siege().hasDamage(block))
                throw new IllegalStateException("Mobilier modifié ou revendiqué " + pos + " · " + actual.getMaterial());
            if (actual.equals(desired)) continue;
            var state = block.getState();
            if (state instanceof TileState && !(desired.getMaterial() == Material.DISPENSER
                    && state instanceof Container reserve && convertible(plugin, reserve)))
                throw new IllegalStateException("Réserve occupée ou personnalisée " + pos);
            if (!world.getNearbyEntities(BoundingBox.of(block)).isEmpty())
                throw new IllegalStateException("Emplacement occupé " + pos);
            changes.add(new Change(state, desired));
        }
        String report = " · " + stop.line() + " · " + stop.name() + " · " + changes.size() + " blocs";
        if (changes.isEmpty()) return "METRO_CURRENT" + report;
        if (!apply) return "METRO_READY" + report;
        // In the east hall, signs precede their backing lamps in world-coordinate order.
        changes.sort(java.util.Comparator.comparing(change -> change.desired().getMaterial() == Material.WARPED_WALL_SIGN));
        int written = 0;
        try {
            for (var change : changes) {
                written++;
                var block = change.before().getBlock();
                block.setBlockData(change.desired(), false);
                if (!block.getBlockData().equals(change.desired()))
                    throw new IllegalStateException("Écriture incomplète à " + stop.name());
                if (block.getState() instanceof Sign sign) {
                    if (block.getY() == Metro.FLOOR + 4) CityPopulator.writeLabel(sign, MetroFurniture.benchLabel());
                    else {
                        var face = ((Directional) change.desired()).getFacing();
                        var market = MetroFurniture.marketAt(block.getX() - face.getModX(), block.getZ() - face.getModZ());
                        if (market == null) throw new IllegalStateException("Distributeur introuvable à " + stop.name());
                        CityPopulator.writeLabel(sign, MetroFurniture.label(stop, market));
                    }
                    if (!sign.update(false, false)) throw new IllegalStateException("Échec de l’enseigne.");
                } else if (change.before() instanceof Container reserve) {
                    var outlet = (Container) block.getState();
                    reserve.getPersistentDataContainer().copyTo(outlet.getPersistentDataContainer(), true);
                    // The emptied chest had 27 slots. Its slot signature cannot describe a 9-slot dispenser.
                    outlet.getPersistentDataContainer().remove(new NamespacedKey(plugin, "stock_sig"));
                    if (!outlet.update(false, false)) throw new IllegalStateException("Échec du transfert de la réserve.");
                }
            }
        } catch (RuntimeException failure) {
            for (int i = written - 1; i >= 0; i--) changes.get(i).before().update(true, false);
            throw failure;
        }
        return "METRO_APPLIED" + report;
    }

    private static boolean convertible(DuckCatApocalypse plugin, Container reserve) {
        if (reserve.isLocked() || reserve instanceof org.bukkit.loot.Lootable loot && loot.getLootTable() != null
                || reserve.customName() != null && !Component.text(PlaceType.SUBLEVEL.label()).equals(reserve.customName())
                || plugin.search().identify(reserve.getBlock()) != PlaceType.SUBLEVEL) return false;
        var known = Set.of(plugin.keys().searchPlace, plugin.keys().searchRolled, new NamespacedKey(plugin, "stock_v2"),
                new NamespacedKey(plugin, "stock_sig"), new NamespacedKey(plugin, "stock_key"));
        return known.containsAll(reserve.getPersistentDataContainer().getKeys())
                && reserve.getInventory().getSize() == 27 && reserve.getInventory().isEmpty()
                && reserve.getInventory().getViewers().isEmpty();
    }
}
