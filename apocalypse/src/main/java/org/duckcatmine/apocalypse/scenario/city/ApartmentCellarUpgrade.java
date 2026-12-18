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
import org.bukkit.block.Chest;
import org.bukkit.block.TileState;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Furnish intact V4–V7 tower basements once. Never infer ownership of a barrel from its position. */
public final class ApartmentCellarUpgrade {
    private ApartmentCellarUpgrade() {}

    private static Frame frame(Placement p, Canvas out) {
        return new Frame(out, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
    }

    private static BlueprintCanvas furniture(Placement p) {
        var plan = new BlueprintCanvas();
        ApartmentCellar.render(p, frame(p, plan));
        return plan;
    }

    private static BlueprintCanvas shell(Placement p) {
        var plan = new BlueprintCanvas();
        Homes.apartmentCellar(frame(p, plan), p.floorY());
        return plan;
    }

    /** A freshly generated room has no migration record yet. Stamp the original chest as well,
     * so even stripping all the new furniture before the first visit cannot yield a second set. */
    static void populate(LimitedRegion region, int x0, int z0, Placement p) {
        if (p.maxX() < x0 || p.maxZ() < z0 || p.minX() >= x0 + 16 || p.minZ() >= z0 + 16) return;
        var f = frame(p, null);
        stamp(region, x0, z0, new Pos(f.worldX(1, 1), p.floorY() - 3, f.worldZ(1, 1)), Material.CHEST);
        for (Pos pos : furniture(p).containers.keySet()) stamp(region, x0, z0, pos, Material.BARREL);
    }

    private static void stamp(LimitedRegion region, int x0, int z0, Pos p, Material type) {
        int x = p.x(), y = p.y(), z = p.z();
        if (x < x0 || z < z0 || x >= x0 + 16 || z >= z0 + 16 || !region.isInRegion(x, y, z)
                || region.getType(x, y, z) != type || !(region.getBlockState(x, y, z) instanceof TileState tile)) return;
        stamp(tile);
        region.setBlockState(x, y, z, tile);
    }

    private static void stamp(TileState tile) {
        tile.getPersistentDataContainer().set(Keys.APARTMENT_CELLAR, PersistentDataType.BYTE, (byte) 1);
    }

    public static boolean installed(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && block.getType() == Material.BARREL && block.getState(false) instanceof TileState tile
                && tile.getPersistentDataContainer().has(Keys.APARTMENT_CELLAR, PersistentDataType.BYTE)
                && tile.getPersistentDataContainer().get(Keys.APARTMENT_CELLAR, PersistentDataType.BYTE) == 1;
    }

    /** Called under the housing inspection budget. Only transient obstructions need a retry. */
    static boolean inspect(DuckCatApocalypse plugin, World world, Placement p) {
        if (!ApartmentCellar.supports(p)) return true;
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.scenario().generatedCity()
                || !plugin.scenario().isEnabled() || plugin.renovator().running() || !HomeRepairs.loaded(p, world::isChunkLoaded)) return false;
        if (HomeRepairs.protectedBuilding(plugin, world, p)) return true;
        var marker = new NamespacedKey(plugin, "apartment_cellar_" + (p.minX() & 15) + "_" + (p.minZ() & 15));
        return upgrade(plugin, world, p, marker);
    }

    private static Block block(World world, Pos pos) {
        return world.getBlockAt(pos.x(), pos.y(), pos.z());
    }

    private static boolean untouched(DuckCatApocalypse plugin, Block block) {
        return plugin.placed().get(block) == null && !plugin.placed().unreadable(block) && !plugin.siege().hasDamage(block);
    }

    static boolean interior(Placement p, Pos pos) {
        return pos.y() > p.floorY() - 4 && pos.y() < p.floorY()
                && pos.x() > p.minX() && pos.x() < p.maxX() && pos.z() > p.minZ() && pos.z() < p.maxZ();
    }

    private static BoundingBox bounds(Placement p) {
        return new BoundingBox(p.minX(), p.floorY() - 3, p.minZ(), p.maxX() + 1, p.floorY(), p.maxZ() + 1);
    }

    private static boolean upgrade(DuckCatApocalypse plugin, World world, Placement p, NamespacedKey marker) {
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        if (data.has(marker)) return true;
        var f = frame(p, null);
        var original = world.getBlockAt(f.worldX(1, 1), p.floorY() - 3, f.worldZ(1, 1));
        if (!(original.getState(false) instanceof Chest chest) || !untouched(plugin, original)
                || chest.getPersistentDataContainer().has(Keys.APARTMENT_CELLAR)
                || chest.getPersistentDataContainer().has(plugin.keys().playerPlaced)) return true;

        // A missing stair, tunnel mouth, player edit or pre-existing furniture disqualifies the whole room.
        for (var entry : shell(p).blocks.entrySet()) {
            if (entry.getKey().y() > p.floorY()) continue;
            var expected = entry.getValue();
            Block b = block(world, entry.getKey());
            if (b.getType() != expected.getMaterial() || expected instanceof Stairs && !expected.equals(b.getBlockData()))
                return true;
        }
        var plan = furniture(p);
        for (Pos pos : plan.blocks.keySet()) {
            if (!interior(p, pos)) return true;
            Block b = block(world, pos);
            if (b.getType() != Material.AIR || !untouched(plugin, b) || !world.getWorldBorder().isInside(b.getLocation())
                    || !plugin.placed().claimsAt(b.getLocation()).isEmpty()) return true;
        }
        if (!world.getNearbyEntities(bounds(p)).isEmpty()) return false;
        var written = new ArrayList<Block>();
        try {
            for (var entry : plan.blocks.entrySet()) {
                Block b = block(world, entry.getKey());
                written.add(b);
                b.setBlockData(entry.getValue(), false);
                if (!b.getBlockData().equals(entry.getValue())) throw new IllegalStateException("Mobilier incomplet");
                if (plan.containers.containsKey(entry.getKey())) {
                    var tile = (TileState) b.getState();
                    stamp(tile);
                    if (!tile.update(false, false) || !installed(b)) throw new IllegalStateException("Tonneau non identifié");
                }
            }
            data.set(marker, PersistentDataType.BYTE, (byte) 1);
        } catch (RuntimeException failure) {
            for (Block b : written.reversed()) b.setType(Material.AIR, false);
            throw failure;
        }
        return true;
    }

    /** Isolated Paper only. The test marker never shares the key of a real room at the same X/Z. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        World world = at.getWorld();
        var p = new Placement(CityLayout.Kind.APARTMENT, at.getBlockX() - 7, at.getBlockZ() - 7,
                15, 15, BlockFace.WEST, 42, at.getBlockY());
        if (!plugin.scenario().isScenarioWorld(world) || HomeRepairs.protectedBuilding(plugin, world, p))
            throw new IllegalStateException("Zone de test de la cave indisponible");
        var marker = new NamespacedKey(plugin, "trial_apartment_cellar");
        var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
        var old = shell(p);
        var next = furniture(p);
        for (Pos pos : old.blocks.keySet()) {
            Block b = block(world, pos);
            if (!b.isEmpty() || !untouched(plugin, b) || data.has(marker))
                throw new IllegalStateException("Zone de test de la cave modifiée");
        }
        var target = block(world, next.containers.keySet().iterator().next());
        var chest = block(world, old.containers.keySet().iterator().next());
        try {
            old.blocks.forEach((pos, type) -> block(world, pos).setBlockData(type, false));
            var inventory = ((Chest) chest.getState(false)).getBlockInventory();
            inventory.setItem(3, ItemStack.of(Material.DIAMOND, 2));
            target.setType(Material.BARREL, false);
            upgrade(plugin, world, p, marker);
            if (data.has(marker) || installed(target)) throw new IllegalStateException("Stock privé converti en butin");
            target.setType(Material.AIR, false);
            plugin.placed().put(target, new PlacedBlocks.Placed("test", UUID.randomUUID(), 0));
            upgrade(plugin, world, p, marker);
            if (data.has(marker) || !target.isEmpty()) throw new IllegalStateException("Marqueur joueur ignoré");
            plugin.placed().remove(target);
            var occupant = world.spawn(target.getLocation().add(.5, 0, .5), org.bukkit.entity.ArmorStand.class);
            try {
                if (upgrade(plugin, world, p, marker) || !target.isEmpty()) throw new IllegalStateException("Cave occupée modifiée");
            } finally { occupant.remove(); }
            if (!upgrade(plugin, world, p, marker)) {
                var occupants = world.getNearbyEntities(bounds(p)).stream().map(e ->
                        e.getType() + " (" + e.getName() + ") en " + e.getLocation().toVector()).toList();
                throw new IllegalStateException("Cave de test encore occupée par " + occupants);
            }
            if (!data.has(marker)) throw new IllegalStateException("Cave témoin non reconnue");
            if (!((Chest) chest.getState(false)).getBlockInventory().contains(Material.DIAMOND, 2))
                throw new IllegalStateException("Dépôt du coffre de cave perdu");
            for (Pos pos : next.containers.keySet())
                if (!installed(block(world, pos))) throw new IllegalStateException("Tonneau de cave manquant en " + pos);
            inventory.clear(3);
            for (Pos pos : List.copyOf(next.blocks.keySet()).reversed()) block(world, pos).setType(Material.AIR, false);
            upgrade(plugin, world, p, marker);
            if (!target.isEmpty()) throw new IllegalStateException("Réserve recréée après destruction");
            return "Ancienne cave meublée une fois, dépôt, réserve privée et occupants préservés";
        } finally {
            plugin.placed().remove(target);
            data.remove(marker);
            // Removing a filled chest releases its contents, obstructing an immediately repeated trial.
            if (chest.getState(false) instanceof Chest original) original.getBlockInventory().clear();
            for (Pos pos : List.copyOf(old.blocks.keySet()).reversed()) block(world, pos).setType(Material.AIR, false);
        }
    }
}
