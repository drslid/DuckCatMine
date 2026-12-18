package org.duckcatmine.apocalypse.scenario.city;

import static org.bukkit.persistence.PersistentDataType.BYTE;
import static org.bukkit.persistence.PersistentDataType.LONG;
import static org.bukkit.persistence.PersistentDataType.STRING;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

import java.util.Comparator;
import java.util.HashSet;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Keys;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.SewerGrid.Hub;

/** One reserve per intact pumping chamber. Old cities and new terrain use the same visit path. */
public final class SewerCaches {
    private final DuckCatApocalypse plugin;

    public SewerCaches(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Called once a second. Only approach a chamber from the sewer level, never from a house above. */
    public void tick() {
        var scenario = plugin.scenario();
        if (!scenario.isEnabled() || !scenario.generatedCity() || plugin.renovator().running()) return;
        var world = scenario.world();
        var city = CityLayout.of(world);
        for (var player : world.getPlayers()) {
            var at = player.getLocation();
            if (player.getGameMode() == GameMode.SPECTATOR || !plugin.sessions().canAssist(player)
                    || !city.inSewer(at.getBlockX(), at.getBlockY(), at.getBlockZ())) continue;
            SewerChannels.visit(plugin, world, city.sewers(), at.getBlockX() >> 4, at.getBlockZ() >> 4);
            for (var hub : city.sewers().hubs()) {
                if (Math.abs(hub.x() - at.getBlockX()) <= 32 && Math.abs(hub.z() - at.getBlockZ()) <= 32)
                    inspect(world, hub);
            }
        }
    }

    /** Neither the old plan nor replacing a broken barrel at its exact position grants rare loot. */
    public static boolean stock(DuckCatApocalypse plugin, Block block) {
        var world = block.getWorld();
        if (block.getY() != SUBLEVEL_Y + 1 || !plugin.scenario().isScenarioWorld(world)
                || !plugin.scenario().generatedCity() || !world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                || !(block.getState(false) instanceof Barrel barrel)) return false;
        var data = barrel.getPersistentDataContainer();
        var marker = block.getChunk().getPersistentDataContainer();
        return !data.has(plugin.keys().playerPlaced) && data.has(plugin.keys().searchPlace, STRING)
                && PlaceType.SUBLEVEL.id().equals(data.get(plugin.keys().searchPlace, STRING))
                && data.has(Keys.SEWER_CACHE, BYTE) && data.get(Keys.SEWER_CACHE, BYTE) == 1
                && marker.has(Keys.SEWER_CACHE, BYTE) && marker.get(Keys.SEWER_CACHE, BYTE) == 1
                && CityLayout.of(world).sewers().hubs().stream().anyMatch(h ->
                        h.x() + 2 == block.getX() && h.z() + 2 == block.getZ());
    }

    @FunctionalInterface
    interface Materials {
        Material at(int x, int y, int z);
    }

    /** Check the dry approach from the centre, the roof and the distinctive south-east pump. */
    static boolean intact(Hub hub, Materials blocks) {
        var pos = hub.cache();
        int x = pos.x(), y = pos.y(), z = pos.z();
        var pipe = hub.style() % 2 == 0 ? Material.WAXED_WEATHERED_CUT_COPPER : Material.WAXED_CUT_COPPER;
        if (blocks.at(x, y, z) != (hub.locker() ? Material.BARREL : Material.AIR)
                || blocks.at(x, y - 1, z) != Material.DEEPSLATE_TILES
                || blocks.at(x, y + 1, z) != Material.AIR || blocks.at(x, y + 2, z) != Material.AIR
                || blocks.at(x, y + 3, z) != Material.DEEPSLATE_BRICKS
                || blocks.at(x + 1, y, z + 1) != pipe || blocks.at(x + 1, y + 2, z + 1) != pipe
                || blocks.at(x + 1, y + 1, z + 1) != Material.WAXED_WEATHERED_COPPER_GRATE) return false;
        for (int i = hub.x(); i <= x; i++) {
            if (blocks.at(i, y - 1, z - 1) != Material.DEEPSLATE_TILES
                    || blocks.at(i, y, z - 1) != Material.AIR || blocks.at(i, y + 1, z - 1) != Material.AIR) return false;
        }
        return true;
    }

    private boolean legacy(Barrel barrel) {
        var data = barrel.getPersistentDataContainer();
        if (data.has(plugin.keys().playerPlaced) || plugin.supplyDrops().isDelivery(barrel)
                || !barrel.getBlockData().equals(B.facing(Material.BARREL, BlockFace.NORTH))
                || barrel.isLocked() || barrel.getLootTable() != null || !barrel.getInventory().getViewers().isEmpty())
            return false;
        // A never-opened original is bare. Preserve deposits and the clock on previously searched originals.
        if (data.isEmpty()) return barrel.customName() == null && barrel.getSnapshotInventory().isEmpty();
        return data.has(plugin.keys().searchPlace, STRING) && (data.has(plugin.keys().searchRolled, LONG)
                || !data.has(plugin.keys().searchRolled) && barrel.getSnapshotInventory().isEmpty())
                && PlaceType.SUBLEVEL.id().equals(data.get(plugin.keys().searchPlace, STRING));
    }

    private void inspect(World world, Hub hub) {
        int cx = hub.x() >> 4, cz = hub.z() >> 4;
        if (!world.isChunkLoaded(cx, cz)) return;
        var marker = world.getChunkAt(cx, cz).getPersistentDataContainer();
        if (marker.has(Keys.SEWER_CACHE)) return;
        // Neighbouring beacon claims are indexed only while their chunks are loaded.
        int r = PlacedBlocks.CLAIM_RADIUS + 4;
        for (int x = (hub.x() - r) >> 4; x <= (hub.x() + r) >> 4; x++)
            for (int z = (hub.z() - r) >> 4; z <= (hub.z() + r) >> 4; z++)
                if (!world.isChunkLoaded(x, z)) return;
        var pos = hub.cache();
        Block block = world.getBlockAt(pos.x(), pos.y(), pos.z());
        if (!world.getWorldBorder().isInside(block.getLocation())
                || plugin.renovator().protectedArea(world, pos.x(), pos.z())
                || plugin.renovator().exclusions().stream().anyMatch(a -> a.intersects(world.getName(),
                        hub.x() - 4, hub.z() - 4, hub.x() + 4, hub.z() + 4))
                || !plugin.placed().claimsAt(block.getLocation()).isEmpty()
                || !intact(hub, (x, y, z) -> world.getBlockAt(x, y, z).getType())
                || !HomeRepairs.untouched(plugin, block)
                || !HomeRepairs.untouched(plugin, block.getRelative(BlockFace.DOWN))
                || !HomeRepairs.untouched(plugin, block.getRelative(BlockFace.NORTH))) return;
        if (!hub.locker()) {
            if (!world.getNearbyEntities(BoundingBox.of(block)).isEmpty()) return;
            block.setBlockData(B.facing(Material.BARREL, BlockFace.NORTH), false);
        }
        try {
            var barrel = (Barrel) block.getState();
            if (hub.locker() && !legacy(barrel)) return;
            var data = barrel.getPersistentDataContainer();
            data.set(Keys.SEWER_CACHE, BYTE, (byte) 1);
            data.set(plugin.keys().searchPlace, STRING, PlaceType.SUBLEVEL.id());
            if (barrel.customName() == null) barrel.customName(Component.text("Réserve des égouts"));
            if (!barrel.update(false, false)) throw new IllegalStateException("Tonneau d’égout inaccessible " + pos);
            marker.set(Keys.SEWER_CACHE, BYTE, (byte) 1);
        } catch (RuntimeException failure) {
            if (!hub.locker()) block.setType(Material.AIR, false);
            throw failure;
        }
    }

    /** Disposable Paper world only. Exercise a real generated locker and a previously vacant pump. */
    public String trial(World world) {
        if (!world.getPlayers().isEmpty() || !plugin.scenario().isScenarioWorld(world)
                || !plugin.scenario().generatedCity()) throw new IllegalStateException("Copie de ville vide requise");
        for (boolean old : new boolean[]{false, true}) {
            var hub = CityLayout.of(world).sewers().hubs().stream().filter(h -> h.locker() == old)
                    // The oldest test worlds still have pre-sewer chunks near their origin.
                    .sorted(Comparator.comparingInt(h -> Math.abs(h.x() - 320) + Math.abs(h.z() - 320)))
                    .limit(6)
                    .filter(h -> intact(h, (x, y, z) -> world.getBlockAt(x, y, z).getType()))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Chambre intacte introuvable, historique=" + old));
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                world.getChunkAt((hub.x() >> 4) + dx, (hub.z() >> 4) + dz);
            trial(world, hub);
        }
        return "Réserves neuve et historique, armes, manuels, balise, dépôt, délai et casse vérifiés";
    }

    private void trial(World world, Hub hub) {
        var pos = hub.cache();
        var block = world.getBlockAt(pos.x(), pos.y(), pos.z());
        var marker = block.getChunk().getPersistentDataContainer();
        var original = block.getState();
        if (marker.has(Keys.SEWER_CACHE) || !HomeRepairs.untouched(plugin, block)
                || !intact(hub, (x, y, z) -> world.getBlockAt(x, y, z).getType())
                || hub.locker() && (!(original instanceof Barrel b) || !legacy(b) || !b.getPersistentDataContainer().isEmpty()))
            throw new IllegalStateException("Chambre déjà modifiée " + pos);
        var deposit = ItemStack.of(Material.DIAMOND, 3);
        int slot = -1;
        try {
            if (hub.locker()) {
                if (!plugin.search().roll(block)) throw new IllegalStateException("Réserve historique absente");
                var items = ((Barrel) block.getState(false)).getInventory();
                slot = items.firstEmpty();
                items.setItem(slot, deposit);
            } else {
                var beacon = block.getRelative(7, 0, 0); // Neighbouring chunk, still within the claim.
                if (!HomeRepairs.untouched(plugin, beacon)) throw new IllegalStateException("Balise de test occupée");
                plugin.placed().put(beacon, new PlacedBlocks.Placed(ItemRegistry.BEACON, UUID.randomUUID(), 0));
                try {
                    inspect(world, hub);
                    if (block.getType() != Material.AIR) throw new IllegalStateException("Balise ignorée");
                } finally {
                    plugin.placed().remove(beacon);
                }
                block.setBlockData(B.facing(Material.BARREL, BlockFace.NORTH), false);
                ((Barrel) block.getState(false)).getInventory().setItem(0, deposit);
                inspect(world, hub);
                var privateItems = ((Barrel) block.getState(false)).getInventory();
                if (stock(plugin, block) || plugin.search().identify(block) != null || !deposit.equals(privateItems.getItem(0)))
                    throw new IllegalStateException("Tonneau privé récupéré");
                privateItems.clear();
                block.setType(Material.AIR, false);
            }
            inspect(world, hub);
            if (!stock(plugin, block)) throw new IllegalStateException("Réserve absente " + pos);
            if (hub.locker()) {
                if (plugin.search().roll(block)) throw new IllegalStateException("Échéance historique perdue");
                plugin.search().age(block, plugin.settings().search().refillMs());
            }
            if (!plugin.search().roll(block) || plugin.search().roll(block)) throw new IllegalStateException("Lot non unique");
            var items = ((Barrel) block.getState(false)).getInventory();
            if (slot >= 0 && !deposit.equals(items.getItem(slot))) throw new IllegalStateException("Dépôt perdu");
            int count = 0;
            boolean armed = false;
            var manuals = new HashSet<UUID>();
            for (var item : items.getContents()) {
                if (item == null || item.isEmpty() || deposit.equals(item)) continue;
                count++;
                var serial = plugin.items().manualId(item);
                if (serial != null && !manuals.add(serial)) throw new IllegalStateException("Manuel dupliqué");
                armed |= plugin.items().is(item, ItemRegistry.SMG) || plugin.items().is(item, ItemRegistry.SHOTGUN);
            }
            if (count < 9 || count > 13 || !armed || manuals.size() != (count == 13 ? 2 : 1))
                throw new IllegalStateException("Lot incorrect, " + count + " piles et " + manuals.size() + " manuels");
            items.clear();
            block.setType(Material.AIR, false);
            inspect(world, hub);
            if (block.getType() != Material.AIR) throw new IllegalStateException("Tonneau cassé reconstruit");
        } finally {
            if (block.getState(false) instanceof Barrel barrel) barrel.getInventory().clear();
            marker.remove(Keys.SEWER_CACHE);
            original.update(true, false);
        }
    }
}
