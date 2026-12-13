package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Rail;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Short, single-passenger M1 shuttles. Native rail physics, no remote chunk generation, no player teleport. */
public final class MetroService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Ride> rides = new HashMap<>();

    private static final class Ride {
        final RideableMinecart cart;
        final UUID passenger;
        final Metro.Station destination;
        final int direction;
        final List<BlockDisplay> body = new ArrayList<>();
        int ticks;
        double previousX;

        Ride(RideableMinecart cart, Player player, Metro.Station destination, int direction) {
            this.cart = cart;
            this.passenger = player.getUniqueId();
            this.destination = destination;
            this.direction = direction;
            this.previousX = cart.getX();
        }

        void remove() {
            cart.eject();
            cart.remove();
            body.forEach(Entity::remove);
        }

        void decorate() {
            Material stripe = direction == 1 ? Material.ORANGE_CONCRETE : Material.LIGHT_BLUE_CONCRETE;
            panel(Material.POLISHED_DEEPSLATE, -1.32f, .03f, -.61f, 2.64f, .32f, 1.22f);
            panel(Material.WHITE_CONCRETE, -1.32f, 2.16f, -.66f, 2.64f, .18f, 1.32f);
            for (int d : new int[]{-1, 1}) {
                panel(stripe, -1.30f, .35f, d < 0 ? -.61f : .52f, 2.60f, .35f, .09f);
                panel(Material.LIGHT_GRAY_CONCRETE, d < 0 ? -1.27f : 1.14f, .70f, -.60f, .13f, 1.46f, .12f);
                panel(Material.LIGHT_GRAY_CONCRETE, d < 0 ? -1.27f : 1.14f, .70f, .48f, .13f, 1.46f, .12f);
            }
            panel(Material.SEA_LANTERN, direction < 0 ? -1.34f : 1.22f, .36f, -.41f, .12f, .19f, .82f);
        }

        void panel(Material block, float x, float y, float z, float w, float h, float l) {
            body.add(cart.getWorld().spawn(cart.getLocation(), BlockDisplay.class, display -> {
                display.setPersistent(false);
                display.setGravity(false);
                display.setTeleportDuration(2);
                display.setViewRange(.65f);
                display.setBlock(block.createBlockData());
                display.setTransformation(new Transformation(new Vector3f(x, y, z), new Quaternionf(),
                        new Vector3f(w, h, l), new Quaternionf()));
            }));
        }
    }

    public MetroService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void board(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || block.getType() != Material.LEVER
                || block.getY() != Metro.FLOOR + 1 || block.getZ() != Metro.Z + 1
                || !plugin.scenario().isScenarioWorld(block.getWorld()) || !plugin.scenario().generatedCity()) return;
        Metro.Station station = Metro.nearest(block.getX());
        int d = Integer.signum(block.getX() - station.x());
        Metro.Station next = Metro.next(station, d);
        if (next == null || block.getX() != station.switchX(d)
                || block.getRelative(0, 0, -1).getType() != (d > 0 ? Material.ORANGE_CONCRETE : Material.LIGHT_BLUE_CONCRETE)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || player.isInsideVehicle() || !plugin.sessions().canAssist(player)
                || player.getLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) > 25) return;

        int x = block.getX(), z = Metro.track(d);
        World world = block.getWorld();
        if (!clear(world, x, z) || !clear(world, x + d, z)) {
            Text.warn(player, "M1 · Voie interrompue. Continue à pied.");
            return;
        }
        for (Ride active : rides.values()) {
            if (active.direction == d && (active.destination == next || Math.abs(active.cart.getX() - x) < 8)) {
                Text.warn(player, "M1 · Une rame circule déjà sur ce tronçon.");
                return;
            }
        }
        Location origin = new Location(world, x + .5, Metro.FLOOR + 1.0625, z + .5);
        var cart = world.spawn(origin, RideableMinecart.class, entity -> {
            entity.setPersistent(false);
            entity.setInvulnerable(true);
            entity.setMaxSpeed(.55);
        });
        Ride ride = new Ride(cart, player, next, d);
        try {
            if (!cart.addPassenger(player)) return;
            ride.decorate();
            rides.put(cart.getUniqueId(), ride);
        } finally {
            if (!rides.containsKey(cart.getUniqueId())) ride.remove();
        }
        world.playSound(origin, Sound.BLOCK_NOTE_BLOCK_CHIME, 1, 1.3f);
        Text.info(player, "M1 → " + next.name() + " · Accroupis-toi pour descendre avant l’arrêt.");
    }

    @EventHandler(ignoreCancelled = true)
    public void collision(VehicleEntityCollisionEvent event) {
        if (rides.containsKey(event.getVehicle().getUniqueId())) event.setCancelled(true);
    }

    private static boolean clear(World world, int x, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        Block rail = world.getBlockAt(x, Metro.FLOOR + 1, z);
        return rail.getType() == Material.RAIL && rail.getBlockData() instanceof Rail r && r.getShape() == Rail.Shape.EAST_WEST
                && rail.getRelative(0, 1, 0).isEmpty() && rail.getRelative(0, 2, 0).isEmpty();
    }

    public void tick() {
        if (rides.isEmpty()) return;
        rides.values().removeIf(ride -> {
            if (advance(ride)) return false;
            ride.remove();
            return true;
        });
    }

    private boolean advance(Ride ride) {
        RideableMinecart cart = ride.cart;
        if (!cart.isValid() || cart.getPassengers().size() != 1 || !(cart.getPassengers().getFirst() instanceof Player p)
                || !ride.passenger.equals(p.getUniqueId()) || !plugin.sessions().canAssist(p)) return false;
        double distance = ride.direction * (ride.destination.x() + .5 - cart.getX());
        Location at = cart.getLocation();
        if (distance <= .32) {
            cart.getWorld().playSound(at, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.8f);
            Text.info(p, "M1 · " + ride.destination.name() + " · Sortie au sud du quai.");
            return false;
        }
        int z = Metro.track(ride.direction), x = at.getBlockX();
        if (++ride.ticks > 900 || at.getBlockZ() != z || at.getBlockY() != Metro.FLOOR + 1
                || !clear(cart.getWorld(), x, z) || !clear(cart.getWorld(), x + ride.direction, z)
                || !clear(cart.getWorld(), x + 2 * ride.direction, z)
                || (ride.ticks % 40 == 0 && Math.abs(ride.previousX - at.getX()) < 1)) {
            Text.warn(p, "M1 · Arrêt de sécurité. Voie interrompue ou secteur indisponible.");
            return false;
        }
        if (ride.ticks % 40 == 0) ride.previousX = at.getX();
        if (ride.ticks % 2 == 0) {
            at.setYaw(0);
            at.setPitch(0);
            for (var display : ride.body) display.teleport(at);
        }
        if (ride.ticks % 20 == 1) {
            plugin.noise().vehicle(at, 38, p);
            p.sendActionBar(Component.text("M1  →  " + ride.destination.name() + "  ·  " + (int) Math.ceil(distance) + " m",
                    NamedTextColor.AQUA));
        }
        double speed = Math.min(.50, Math.min(.10 + ride.ticks * .025, .10 + distance * .06));
        cart.setVelocity(new Vector(ride.direction * speed, 0, 0));
        return true;
    }

    public void stop() {
        rides.values().forEach(Ride::remove);
        rides.clear();
    }
}
