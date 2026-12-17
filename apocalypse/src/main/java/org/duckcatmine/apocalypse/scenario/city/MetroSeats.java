package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;

/** Station benches only. The moving cars keep their own walkable floor. */
public final class MetroSeats implements Listener {
    private record Seat(Block block, BlockFace front, ItemDisplay mount, String run) {}

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Seat> seated = new HashMap<>();

    public MetroSeats(DuckCatApocalypse plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void sit(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || block.getY() != Metro.FLOOR + 1 || player.isSneaking()
                || !player.getInventory().getItemInMainHand().isEmpty() || player.isInsideVehicle()
                || player.getGameMode() != GameMode.SURVIVAL || !plugin.sessions().canAssist(player)
                || !plugin.scenario().generatedCity() || plugin.metro().aboard(player)
                || !(block.getBlockData() instanceof Stairs stairs)) return;
        var bench = MetroFurniture.seat(block);
        if (bench == null || plugin.placed().get(block) != null || plugin.placed().unreadable(block)
                || !plugin.teams().mayAlterClaim(player, block)) return;

        event.setCancelled(true);
        UUID id = player.getUniqueId();
        if (seated.containsKey(id)) return;
        if (seated.values().stream().anyMatch(seat -> seat.block.equals(block))) {
            Text.warn(player, "Cette place est déjà occupée.");
            return;
        }
        BlockFace front = stairs.getFacing().getOppositeFace();
        Location origin = block.getLocation();
        if (!withinReach(player.getLocation(), origin, front, bench.depth())
                || !block.getRelative(BlockFace.UP).isEmpty() || !block.getRelative(0, 2, 0).isEmpty()
                || aisle(block, front) == null) {
            Text.warn(player, "Approche-toi de la place depuis l’allée dégagée.");
            return;
        }
        String run = plugin.sessions().runOf(player);
        Location anchor = anchor(origin, front);
        ItemDisplay mount = block.getWorld().spawn(anchor, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setGravity(false);
            display.setShadowRadius(0);
            display.setShadowStrength(0);
        });
        if (!mount.isValid() || !mount.addPassenger(player)) {
            mount.remove();
            return;
        }
        seated.put(id, new Seat(block, front, mount, run));
        player.setRotation(anchor.getYaw(), 0);
        Text.info(player, "Appuie sur ta touche d’accroupissement pour te lever.");
    }

    /** Face the aisle and keep the player's back clear of the stair's high half. */
    static Location anchor(Location origin, BlockFace front) {
        return origin.clone().add(.5 + .30 * front.getModX(), .60, .5 + .30 * front.getModZ())
                .setDirection(front.getDirection());
    }

    static boolean withinReach(Location player, Location origin, BlockFace front, int depth) {
        if (player.getWorld() != origin.getWorld() || Math.abs(player.getY() - origin.getY()) > .55) return false;
        double dx = player.getX() - origin.getX() - .5, dz = player.getZ() - origin.getZ() - .5;
        double ahead = dx * front.getModX() + dz * front.getModZ();
        double sideways = dz * front.getModX() - dx * front.getModZ();
        return ahead >= .25 && ahead <= depth + .5 && Math.abs(sideways) <= 1.5;
    }

    private static Location aisle(Block seat, BlockFace front) {
        var world = seat.getWorld();
        int x = seat.getX() + front.getModX(), z = seat.getZ() + front.getModZ();
        if (!world.isChunkLoaded(x >> 4, z >> 4) || MetroNetwork.track(x, z) != null) return null;
        Block feet = world.getBlockAt(x, seat.getY(), z);
        if (!feet.isEmpty() || !feet.getRelative(BlockFace.UP).isEmpty()
                || !feet.getRelative(BlockFace.DOWN).isSolid()) return null;
        return feet.getLocation().add(.5, 0, .5);
    }

    /** Redirect only the native dismount. A subsequent teleport or profile change must always win. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void dismount(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.DISMOUNT) return;
        Player player = event.getPlayer();
        Seat seat = seated.get(player.getUniqueId());
        if (seat == null || player.isDead() || seat.block.getWorld() != player.getWorld()
                || event.getFrom().distanceSquared(seat.mount.getLocation()) > 4
                || plugin.sessions().isTransitioning(player) || !seat.run.equals(plugin.sessions().runOf(player))) return;
        Location out = aisle(seat.block, seat.front);
        if (out != null) {
            out.setYaw(player.getYaw());
            out.setPitch(player.getPitch());
            event.setTo(out);
        }
    }

    /** Wait until Paper has finished native dismount handling before removing the empty display. */
    public void tick() {
        if (seated.isEmpty()) return;
        for (UUID id : List.copyOf(seated.keySet())) {
            Seat seat = seated.get(id);
            if (seat == null) continue;
            Player player = plugin.getServer().getPlayer(id);
            if (!plugin.sessions().canAssist(player) || !seat.run.equals(plugin.sessions().runOf(player))
                    || !seat.mount.isValid() || !seat.mount.equals(player.getVehicle())
                    || !seat.block.getLocation().isChunkLoaded() || !MetroFurniture.isSeat(seat.block)) release(id);
        }
    }

    private void release(UUID id) {
        Seat seat = seated.get(id);
        if (seat == null) return;
        // Keep the seat registered through the synchronous DISMOUNT event.
        if (seat.mount.isValid()) {
            seat.mount.eject();
            seat.mount.remove();
        }
        seated.remove(id);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void quit(PlayerQuitEvent event) { release(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(PlayerDeathEvent event) { release(event.getEntity().getUniqueId()); }

    public void stop() { List.copyOf(seated.keySet()).forEach(this::release); }
}
