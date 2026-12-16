package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.Rail;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Track;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Leg;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Pose;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Run;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.State;

/** The schedule runs even in unloaded tunnels. Only nearby trains have native carts and scenery. */
public final class MetroService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Map<Run, Train> trains = new HashMap<>();
    private final Map<UUID, Car> cars = new HashMap<>();
    private final Map<Leg, TextDisplay> boards = new HashMap<>();

    public MetroService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.scenario().generatedCity() || !plugin.clock().running()) {
            stop();
            return;
        }
        List<Player> observers = world.getPlayers().stream()
                .filter(p -> p.getY() < Metro.FLOOR + 12 && plugin.sessions().canAssist(p)).toList();
        if (observers.isEmpty()) {
            if (!trains.isEmpty() || !boards.isEmpty()) stop();
            return;
        }
        advance(world, observers, plugin.clock().now() / 50);
    }

    void advance(World world, List<Player> observers, long tick) {
        for (var table : MetroTimetable.LINES) {
            for (Run run : table.runs) {
                State state = run.at(tick);
                Pose centre = table.pose(state.position());
                Train train = trains.get(run);
                if (train == null) {
                    if (!near(observers, centre.x(), centre.z(), 52)) continue;
                    int y = railLevel(world, centre.track());
                    if (y < 0 || !clear(world, table, state.position(), y)) continue;
                    train = new Train();
                    try {
                        train.front = new Car(world, table, state.position() + 2, y, true);
                        train.rear = new Car(world, table, state.position() - 2, y, false);
                        trains.put(run, train);
                    } finally {
                        if (!trains.containsKey(run)) train.remove();
                    }
                }
                if (!near(observers, centre.x(), centre.z(), 64) || !train.move(world, run, state, tick)) {
                    trains.remove(run);
                    train.remove();
                }
            }
            if (tick % 5 == 0) for (Leg leg : table.legs) board(world, observers, table, leg, tick);
        }
    }

    private static boolean near(List<Player> observers, double x, double z, int range) {
        for (var p : observers) {
            double dx = p.getX() - x, dz = p.getZ() - z;
            if (dx * dx + dz * dz <= range * range) return true;
        }
        return false;
    }

    /** Level of a usable rail in a loaded chunk, or -1. Existing M1 stations can be one block higher. */
    public static int railLevel(World world, Track track) {
        if (clear(world, track, Metro.FLOOR)) return Metro.FLOOR;
        if (Math.abs(track.z() - Metro.Z) == 2 && clear(world, track, Metro.FLOOR + 1)) return Metro.FLOOR + 1;
        return -1;
    }

    private static boolean clear(World world, MetroTimetable table, double position, int y) {
        int i = (int) Math.round(position);
        for (int n = -4; n <= 5; n++) if (!clear(world, table.route.at(i + n), y)) return false;
        return true;
    }

    private static boolean clear(World world, Track track, int y) {
        int x = track.x(), z = track.z();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        var rail = world.getBlockAt(x, y, z);
        return rail.getType() == Material.RAIL && rail.getBlockData() instanceof Rail r && r.getShape() == track.shape()
                && rail.getRelative(0, -1, 0).getType().isSolid()
                && rail.getRelative(0, 1, 0).isEmpty() && rail.getRelative(0, 2, 0).isEmpty();
    }

    private void board(World world, List<Player> observers, MetroTimetable table, Leg leg, long tick) {
        Track platform = leg.platform();
        var station = platform.stop();
        var board = boards.get(leg);
        if (!near(observers, platform.x(), platform.z(), 28) || railLevel(world, platform) < 0) {
            if (board != null) boards.remove(leg).remove();
            return;
        }
        if (board == null || !board.isValid()) {
            Location at = new Location(world, platform.x() + .5, Metro.FLOOR + 3.9, platform.z() + .5);
            board = world.spawn(at, TextDisplay.class, sign -> {
                sign.setPersistent(false);
                sign.setGravity(false);
                sign.setBillboard(Display.Billboard.CENTER);
                sign.setViewRange(.46f);
                sign.setLineWidth(240);
            });
            boards.put(leg, board);
        }
        int wait = table.waitTicks(leg, tick);
        String status = "Prochain passage · " + Math.ceilDiv(wait, 20) + " s";
        if (wait == 0) {
            status = "Service interrompu";
            for (Run run : table.runs) {
                var state = run.at(tick);
                if (state.leg() != leg || !state.open() || !trains.containsKey(run)) continue;
                status = (leg.terminus() ? "Descente" : "Clic droit · monter") + " · " + state.seconds() + " s";
            }
        }
        var text = Component.text(station.line() + "  " + station.name() + "  " + leg.direction(),
                station.line().equals("M1") ? NamedTextColor.GOLD : NamedTextColor.AQUA)
                .append(Component.newline()).append(Component.text(status, NamedTextColor.WHITE));
        if (!text.equals(board.text())) board.text(text);
    }

    private final class Train {
        Car front, rear;
        State last;

        boolean move(World world, Run run, State state, long tick) {
            var line = run.timetable();
            if (!clear(world, line, state.position(), front.y)
                    || !front.move(line, state, 2, tick) || !rear.move(line, state, -2, tick)) {
                for (Car car : List.of(front, rear)) {
                    Player rider = car.rider();
                    if (rider != null) Text.warn(rider, line.route.line() + " · Arrêt de sécurité. Voie indisponible.");
                }
                return false;
            }
            Location at = front.cart.getLocation();
            if (state.stopped() && (last == null || !last.stopped())) {
                world.playSound(at, Sound.BLOCK_NOTE_BLOCK_CHIME, .8f, 1.4f);
                for (Car car : List.of(front, rear)) {
                    Player rider = car.rider();
                    if (rider == null) continue;
                    var stop = state.leg().platform().stop();
                    Text.info(rider, stop.line() + " · " + stop.name() + (stop.sharedEntry() ? " · Correspondance M1 / M2" : "")
                            + (state.leg().terminus() ? " · Terminus, descente obligatoire." : " · Accroupis-toi pour descendre."));

                }
            }
            if (state.open() && state.leg().terminus() && (last == null || !last.open())) {
                front.cart.eject();
                rear.cart.eject();
            }
            if (state.stopped() && last != null && state.open() != last.open()) {
                world.playSound(at, state.open() ? Sound.BLOCK_IRON_DOOR_OPEN : Sound.BLOCK_IRON_DOOR_CLOSE, .75f, .8f);
            }
            if (state.open() && state.seconds() <= 2 && last != null && state.seconds() != last.seconds())
                world.playSound(at, Sound.BLOCK_NOTE_BLOCK_PLING, .8f, 1.8f);
            if (!state.stopped() && (last == null || state.age() / 20 != last.age() / 20)) {
                Player driver = front.rider() != null ? front.rider() : rear.rider();
                plugin.noise().vehicle(at, 38, driver);
                for (Car car : List.of(front, rear)) {
                    Player rider = car.rider();
                    if (rider != null) rider.sendActionBar(Component.text(line.route.line() + " " + state.leg().direction()
                            + " · " + state.seconds() + " s", NamedTextColor.AQUA));
                }
            }
            last = state;
            return true;
        }

        void remove() {
            if (front != null) front.remove();
            if (rear != null) rear.remove();
        }
    }

    private final class Car {
        final RideableMinecart cart;
        final MetroCar model;
        final int y;
        Interaction door;
        Player boarding;
        State state;

        Car(World world, MetroTimetable line, double position, int y, boolean front) {
            this.y = y;
            Pose pose = line.pose(position);
            var at = new Location(world, pose.x(), y + .0625, pose.z());
            cart = world.spawn(at, RideableMinecart.class, entity -> {
                entity.setPersistent(false);
                entity.setInvulnerable(true);
                entity.setMaxSpeed(.5);
            });
            try {
                model = new MetroCar(at, line.route.line(), front);
                cars.put(cart.getUniqueId(), this);
            } catch (RuntimeException | Error failure) {
                cart.remove();
                throw failure;
            }
        }

        Player rider() {
            var passengers = cart.getPassengers();
            return !passengers.isEmpty() && passengers.getFirst() instanceof Player p ? p : null;
        }

        boolean move(MetroTimetable line, State next, int offset, long tick) {
            if (!cart.isValid() || !model.valid() || cart.getLocation().getBlockY() != y) return false;
            Player rider = rider();
            if (rider != null && !plugin.sessions().canAssist(rider)) cart.eject();
            double position = next.position() + offset;
            Pose pose = line.pose(position);
            var target = line.pose(line.state((long) next.leg().start() + next.age() + 1).position() + offset);
            Location at = cart.getLocation();
            if (Math.hypot(pose.x() - at.getX(), pose.z() - at.getZ()) > 1.75) return false;
            // Native carts slow down with a rider. Feed back actual rail progress to keep the pair in step.
            double vx = target.x() - at.getX(), vz = target.z() - at.getZ();
            double speed = Math.hypot(vx, vz);
            if (speed < .01) cart.setVelocity(new Vector());
            else cart.setVelocity(new Vector(vx, 0, vz).multiply(Math.min(.48 / speed, rider == null ? 1 : 1.3)));
            if (state == null || tick % 2 == 0 || state.open() != next.open())
                model.update(at, pose.dx(), pose.dz(), next.door());
            if (next.open() && !next.leg().terminus()) {
                if (door == null || !door.isValid()) {
                    close();
                    door = cart.getWorld().spawn(at.clone().add(0, .7, 0), Interaction.class, hit -> {
                        hit.setPersistent(false);
                        hit.setInteractionWidth(1.84f);
                        hit.setInteractionHeight(1.9f);
                    });
                    cars.put(door.getUniqueId(), this);
                }
            } else close();
            state = next;
            return true;
        }

        void close() {
            if (door == null) return;
            cars.remove(door.getUniqueId());
            door.remove();
            door = null;
        }

        void remove() {
            close();
            cart.eject();
            cars.remove(cart.getUniqueId());
            cart.remove();
            model.remove();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void board(PlayerInteractEntityEvent event) {
        Car car = cars.get(event.getRightClicked().getUniqueId());
        if (car == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || player.isInsideVehicle() || !plugin.sessions().canAssist(player)
                || !car.cart.isValid() || player.getWorld() != car.cart.getWorld()
                || player.getLocation().distanceSquared(car.cart.getLocation()) > 16) return;
        if (car.door == null || !car.door.isValid() || car.state == null || !car.state.open()) {
            Text.warn(player, "Portes fermées · Attends le prochain métro.");
            return;
        }
        if (!car.cart.getPassengers().isEmpty()) {
            Text.warn(player, "Voiture occupée · Essaie l’autre porte.");
            return;
        }
        car.boarding = player;
        try {
            if (car.cart.addPassenger(player)) {
                Leg leg = car.state.leg();
                Text.info(player, leg.platform().stop().line() + " " + leg.direction() + " · Accroupis-toi à l’arrêt pour descendre.");
            }
        } finally {
            car.boarding = null;
        }
    }

    /** A native dismount can leave the player a block down in the rail channel.
     * Move only that rider onto the adjacent island, after Paper has finished the dismount. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void dismount(EntityDismountEvent event) {
        Car car = cars.get(event.getDismounted().getUniqueId());
        if (car == null || car.state == null || !car.state.stopped() || !plugin.isEnabled()
                || !(event.getEntity() instanceof Player p) || !plugin.sessions().canAssist(p)) return;
        Track platform = car.state.leg().platform();
        var station = platform.stop();
        Location origin = car.cart.getLocation();
        UUID id = p.getUniqueId();
        String run = plugin.sessions().runOf(p);
        int epoch = plugin.scenario().epoch();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player rider = Bukkit.getPlayer(id);
            if (!plugin.sessions().canAssist(rider) || !run.equals(plugin.sessions().runOf(rider))
                    || plugin.scenario().epoch() != epoch || rider.isInsideVehicle()
                    || rider.getWorld() != origin.getWorld()) return;
            Location feet = rider.getLocation();
            if (feet.distanceSquared(origin) > 6.25 || feet.getBlockY() < Metro.FLOOR - 1
                    || feet.getBlockY() > Metro.FLOOR + 1) return;
            int x = station.vertical() ? station.x() : origin.getBlockX();
            int z = station.vertical() ? origin.getBlockZ() : station.z();
            Location exit = new Location(rider.getWorld(), x + .5, Metro.FLOOR + 1, z + .5, feet.getYaw(), feet.getPitch());
            if (!exit.isChunkLoaded() || !feet.isChunkLoaded()) return;
            if (feet.getBlockY() == Metro.FLOOR + 1 && feet.getBlock().getRelative(0, -1, 0).getType().isSolid()) return;
            var block = exit.getBlock();
            if (block.getRelative(0, -1, 0).getType().isSolid() && block.isEmpty() && block.getRelative(0, 1, 0).isEmpty())
                rider.teleport(exit, PlayerTeleportEvent.TeleportCause.DISMOUNT);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void enter(VehicleEnterEvent event) {
        Car car = cars.get(event.getVehicle().getUniqueId());
        if (car != null && event.getEntered() != car.boarding) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void collision(VehicleEntityCollisionEvent event) {
        if (cars.containsKey(event.getVehicle().getUniqueId())) event.setCancelled(true);
    }

    public void stop() {
        trains.values().forEach(Train::remove);
        trains.clear();
        cars.clear();
        boards.values().forEach(Entity::remove);
        boards.clear();
    }
}
