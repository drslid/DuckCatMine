package org.duckcatmine.apocalypse.crafting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;

/**
 * Identity of blocks placed from scenario items (stations, barricades, traps, base beacons), stored in the chunk's
 * persistent data so it follows the world: a vanilla look-alike never becomes a station or a barricade, breaking one
 * gives back the scenario item, pistons cannot move them. Beacons claim a base for their owner's team.
 */
public final class PlacedBlocks implements Listener {
    public static final int CLAIM_RADIUS = 12;

    public record Placed(String kind, UUID owner, int data) {
        String encode() {
            return kind + ";" + owner + ";" + data;
        }

        static Placed decode(String value) {
            if (value == null) return null;
            String[] parts = value.split(";", 3);
            if (parts.length != 3 || parts[0].isBlank()) return null;
            try {
                return new Placed(parts[0], UUID.fromString(parts[1]), Integer.parseInt(parts[2]));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
    }

    public record Claim(String world, int x, int y, int z, UUID owner, InteriorSite building, int roof) {
        public Claim(String world, int x, int y, int z, UUID owner) {
            this(world, x, y, z, owner, null, Integer.MAX_VALUE);
        }

        public boolean covers(Location location) {
            return location.getWorld().getName().equals(world)
                    && contains(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        }

        boolean contains(int bx, int by, int bz) {
            if (building != null) return by >= building.floorY() && by <= roof
                    && bx >= building.minX() && bx <= building.maxX() && bz >= building.minZ() && bz <= building.maxZ();
            return Math.abs(bx - x) <= CLAIM_RADIUS && Math.abs(bz - z) <= CLAIM_RADIUS;
        }
    }

    private final DuckCatApocalypse plugin;
    private final Map<String, Claim> claims = new HashMap<>();
    private final Map<UUID, Long> trapCooldown = new HashMap<>();

    public PlacedBlocks(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private NamespacedKey key(Block block) {
        return new NamespacedKey(plugin, "pb_" + (block.getX() & 15) + "_" + block.getY() + "_" + (block.getZ() & 15));
    }

    public Placed get(Block block) {
        if (!plugin.scenario().isScenarioWorld(block.getWorld())) return null;
        return read(block.getChunk().getPersistentDataContainer(), key(block));
    }

    private static Placed read(PersistentDataContainer data, NamespacedKey key) {
        return data.has(key, PersistentDataType.STRING) ? Placed.decode(data.get(key, PersistentDataType.STRING)) : null;
    }

    /** A damaged marker on a real storage block must not turn it into public storage. */
    public boolean unreadable(Block block) {
        if (!plugin.scenario().isScenarioWorld(block.getWorld())) return false;
        var data = block.getChunk().getPersistentDataContainer();
        var key = key(block);
        return data.has(key) && read(data, key) == null;
    }

    public void put(Block block, Placed placed) {
        block.getChunk().getPersistentDataContainer().set(key(block), PersistentDataType.STRING, placed.encode());
        if (ItemRegistry.TURRETS.contains(placed.kind())) plugin.turrets().track(block, placed);
        else plugin.turrets().untrack(block);
        if (ItemRegistry.BEACON.equals(placed.kind())) claims.put(claimKey(block), claim(block, placed));
    }

    public void remove(Block block) {
        plugin.turrets().untrack(block);
        block.getChunk().getPersistentDataContainer().remove(key(block));
        claims.remove(claimKey(block));
    }

    private static String claimKey(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private static Claim claim(Block block, Placed placed) {
        return new Claim(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), placed.owner());
    }

    /** A building keeps its bounds even when just the generator chunk unloads. */
    public List<Claim> claimsAt(Location location) {
        List<Claim> found = new ArrayList<>();
        for (Claim claim : claims.values()) if (claim.covers(location)) found.add(claim);
        Claim building = plugin.generators().claimAt(location);
        if (building != null) found.add(building);
        return found;
    }

    public List<Claim> claims() {
        List<Claim> all = new ArrayList<>(claims.values());
        all.addAll(plugin.generators().claims());
        return List.copyOf(all);
    }

    public List<Claim> beacons() {
        return List.copyOf(claims.values());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!plugin.scenario().isScenarioWorld(event.getWorld())) return;
        index(event.getChunk(), true);
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        if (!plugin.scenario().isScenarioWorld(event.getWorld())) return;
        index(event.getChunk(), false);
    }

    /** Loaded before listeners were installed: reindex persistent bases at startup too. */
    public void resumeLoaded() {
        var world = plugin.scenario().world();
        if (world != null) for (Chunk chunk : world.getLoadedChunks()) {
            index(chunk, true);
            plugin.generators().reconcile(chunk);
        }
    }

    private void index(Chunk chunk, boolean add) {
        PersistentDataContainer data = chunk.getPersistentDataContainer();
        for (NamespacedKey key : data.getKeys()) {
            if (!key.getNamespace().equals(plugin.getName().toLowerCase(java.util.Locale.ROOT)) || !key.getKey().startsWith("pb_")) continue;
            Placed placed = read(data, key);
            if (placed == null) {
                if (add) plugin.getLogger().warning("Marqueur de bloc illisible · " + key + " · chunk " + chunk.getX() + ", " + chunk.getZ());
                continue;
            }
            if (!ItemRegistry.BEACON.equals(placed.kind()) && !ItemRegistry.TURRETS.contains(placed.kind())
                    && !ItemRegistry.GENERATOR.equals(placed.kind())) continue;
            Block block;
            try {
                String[] position = key.getKey().substring(3).split("_");
                if (position.length != 3) throw new IllegalArgumentException();
                int x = Integer.parseInt(position[0]), y = Integer.parseInt(position[1]), z = Integer.parseInt(position[2]);
                if (x < 0 || x >= 16 || z < 0 || z >= 16 || y < chunk.getWorld().getMinHeight()
                        || y >= chunk.getWorld().getMaxHeight()) throw new IllegalArgumentException();
                block = chunk.getBlock(x, y, z);
            } catch (IllegalArgumentException invalid) {
                if (add) plugin.getLogger().warning("Position de bloc illisible · " + key);
                continue;
            }
            if (ItemRegistry.GENERATOR.equals(placed.kind())) {
                if (add) plugin.generators().load(block, placed);
            } else if (ItemRegistry.BEACON.equals(placed.kind())) {
                if (add) claims.put(claimKey(block), claim(block, placed)); else claims.remove(claimKey(block));
            } else if (add) plugin.turrets().track(block, placed);
            else plugin.turrets().untrack(block);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        String id = plugin.items().idOf(event.getItemInHand());
        if (id == null || !ItemRegistry.PLACEABLE.contains(id) || ItemRegistry.GENERATOR.equals(id)) return;
        Player player = event.getPlayer();
        Block block = event.getBlockPlaced();
        if (!plugin.sessions().isSurvivor(player) || !plugin.scenario().isScenarioWorld(block.getWorld())) {
            event.setCancelled(true);
            Text.warn(player, "Cet objet se pose uniquement dans Ground Zero.");
            return;
        }
        if (ItemRegistry.TURRETS.contains(id)) {
            String problem = plugin.turrets().placementProblem(block, id);
            if (problem != null) { event.setCancelled(true); Text.warn(player, problem); return; }
            return; // Index only once all protection handlers have accepted the placement.
        }
        if (ItemRegistry.SPIKE_TRAP.equals(id) && !block.getRelative(BlockFace.DOWN).isSolid()) {
            event.setCancelled(true);
            Text.warn(player, "Le piège doit être posé sur un sol solide.");
            return;
        }
        if (ItemRegistry.BEACON.equals(id) && (!claimsAt(block.getLocation()).isEmpty()
                || plugin.generators().overlapsBeacon(block))) {
            event.setCancelled(true);
            Text.warn(player, "Une balise revendique déjà ce lieu.");
            return;
        }
        Integer charges = event.getItemInHand().getPersistentDataContainer().get(plugin.keys().charges, PersistentDataType.INTEGER);
        put(block, new Placed(id, player.getUniqueId(), charges == null ? 0 : charges));
        if (ItemRegistry.BEACON.equals(id))
            Text.good(player, "Base revendiquée (rayon " + CLAIM_RADIUS + ") : aucun siège ici quand toi et ton équipe êtes absents.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDefenceInstalled(BlockPlaceEvent event) {
        if (!event.canBuild() || !plugin.scenario().isScenarioWorld(event.getBlock().getWorld())) return;
        String id = plugin.items().idOf(event.getItemInHand());
        if (id == null || !ItemRegistry.TURRETS.contains(id)) return;
        Player player = event.getPlayer();
        put(event.getBlockPlaced(), new Placed(id, player.getUniqueId(), 0));
        String model = switch (id) {
            case "laser_red" -> "Hélios · laser rouge";
            case "sentry_rocket" -> "Orage · roquettes";
            case "sentry_bullet" -> "Vigile · balles";
            case ItemRegistry.LASER_TURRET -> "Aurore · laser blanc · 20 blocs · 1 tir toutes les 2 s";
            case ItemRegistry.LASER_TURRET_GOLD -> "Pulsar · laser violet · 20 blocs · 1 tir par seconde";
            default -> "Mini-arbalète · 8 blocs";
        };
        Text.good(player, model + ". Clic droit sur le socle à main vide pour mettre en pause.");
        if (!plugin.generators().supplied(event.getBlockPlaced(), player.getUniqueId()))
            Text.warn(player, "En attente du courant de l’équipe.");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Placed placed = get(event.getBlock());
        if (placed == null || ItemRegistry.GENERATOR.equals(placed.kind())) return;
        if (ItemRegistry.TURRETS.contains(placed.kind()) && !plugin.turrets().canManage(event.getPlayer(), placed.owner())) {
            event.setCancelled(true); Text.warn(event.getPlayer(), "Seuls le propriétaire, son équipe ou un administrateur peuvent récupérer cette tourelle."); return;
        }
        event.setDropItems(false);
        // Wait for all protection listeners before returning an automatic turret to its owner.
        if (ItemRegistry.TURRETS.contains(placed.kind())) return;
        ItemStack item = plugin.items().create(placed.kind(), 1);
        if (ItemRegistry.BARRICADE.equals(placed.kind()) && placed.data() == -1) item = null;
        if (item != null && ItemRegistry.SPIKE_TRAP.equals(placed.kind())) {
            if (placed.data() <= 0) item = null;
            else item.editPersistentDataContainer(data -> data.set(plugin.keys().charges, PersistentDataType.INTEGER, placed.data()));
        }
        if (item != null) event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(0.5, 0.5, 0.5), item);
        remove(event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> get(block) != null)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> get(block) != null)) event.setCancelled(true);
    }

    // Exclude marked bases before MONITOR removes their identity and vanilla drops sellable metal.
    private boolean laserBase(Block block) {
        return switch (block.getType()) {
            case IRON_BLOCK -> isStation(block, ItemRegistry.LASER_TURRET);
            case GOLD_BLOCK -> isStation(block, ItemRegistry.LASER_TURRET_GOLD);
            default -> false;
        };
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectLaserBases(EntityExplodeEvent event) {
        event.blockList().removeIf(this::laserBase);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectLaserBases(BlockExplodeEvent event) {
        event.blockList().removeIf(this::laserBase);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        forgetDestroyed(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        forgetDestroyed(event.blockList());
    }

    private void forgetDestroyed(List<Block> blocks) {
        for (Block block : blocks) if (get(block) != null) remove(block);
    }

    public boolean isStation(Block block, String kind) {
        Placed placed = get(block);
        return placed != null && placed.kind().equals(kind);
    }

    /** Spike traps: an infected stepping on one is hurt (credited to the owner if present) and a charge is used. */
    public void stepOn(Mob mob) {
        Block block = mob.getLocation().getBlock();
        if (block.getType() != Material.POINTED_DRIPSTONE) return;
        Placed placed = get(block);
        if (placed == null || !ItemRegistry.SPIKE_TRAP.equals(placed.kind()) || placed.data() <= 0) return;
        long now = plugin.clock().now();
        Long ready = trapCooldown.get(mob.getUniqueId());
        if (ready != null && ready > now) return;
        trapCooldown.put(mob.getUniqueId(), now + 1000);
        trapCooldown.values().removeIf(until -> until < now - 5000);
        Player owner = plugin.getServer().getPlayer(placed.owner());
        double damage = plugin.settings().play().traps().damage();
        if (owner != null && plugin.sessions().isSurvivor(owner) && owner.getWorld().equals(mob.getWorld()))
            mob.damage(damage, DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(owner).withDirectEntity(owner).build());
        else mob.damage(damage, DamageSource.builder(DamageType.STALAGMITE).build());
        mob.getWorld().playSound(block.getLocation(), Sound.BLOCK_POINTED_DRIPSTONE_LAND, 1f, 0.8f);
        mob.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, mob.getLocation().add(0, 0.5, 0), 3, 0.2, 0.2, 0.2, 0);
        int left = placed.data() - 1;
        if (left <= 0) {
            remove(block);
            block.setType(Material.AIR);
            block.getWorld().playSound(block.getLocation(), Sound.BLOCK_WOOD_BREAK, 1f, 0.9f);
        } else {
            put(block, new Placed(placed.kind(), placed.owner(), left));
        }
    }

    /** Tracked blocks around a place matching a filter, for the self-test and administration. */
    public int count(Chunk chunk, Predicate<Placed> filter) {
        int count = 0;
        PersistentDataContainer data = chunk.getPersistentDataContainer();
        for (NamespacedKey key : data.getKeys()) {
            if (!key.getKey().startsWith("pb_")) continue;
            Placed placed = read(data, key);
            if (placed != null && filter.test(placed)) count++;
        }
        return count;
    }
}
