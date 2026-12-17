package org.duckcatmine.apocalypse.scenario.city;

import static org.duckcatmine.apocalypse.scenario.city.MetroCabin.DECK;

import io.papermc.paper.event.packet.ClientTickEndEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Point;
import org.duckcatmine.apocalypse.scenario.city.MetroService.Car;

/** Pedestrians remain on foot. Station movement is native, including walking back out before departure. */
final class MetroWalk implements Listener {
    // The opposite track is four blocks away. A single boarding step must not skip its screen.
    private static final double MAX_DOOR_STEP = 4 - MetroCabin.SIDE;
    private final DuckCatApocalypse plugin;
    private List<Car> cars = List.of();
    private final Map<UUID, Rider> riding = new HashMap<>();
    private final Map<UUID, Deck> decks = new HashMap<>();
    private UUID correcting;

    MetroWalk(DuckCatApocalypse plugin) { this.plugin = plugin; }

    private static final class Rider {
        final Car car;
        final String run;
        MetroCabin place;
        boolean moving;

        Rider(Car car, String run, MetroCabin place) {
            this.car = car;
            this.run = run;
            this.place = place;
        }
    }

    Car car(Player player) {
        Rider rider = riding.get(player.getUniqueId());
        return rider == null ? null : rider.car;
    }

    /** A rider record alone can survive a step onto the platform until the next movement packet. */
    boolean sheltered(Player player) {
        Rider rider = riding.get(player.getUniqueId());
        if (rider == null || player.isInsideVehicle() || !plugin.sessions().canAssist(player)
                || !rider.run.equals(plugin.sessions().runOf(player))) return false;
        Car car = rider.car;
        Location at = player.getLocation();
        if (at.getWorld() != car.world || Math.abs(at.getY() - DECK) > .25 || !cars.contains(car)) return false;
        var local = car.local(at);
        if (car.state.stopped()) return local.clear(car.door()) && !local.onPlatform(car.door());
        return local.onMovingDeck() || MetroCabin.local(car.previous, at.getX(), at.getZ()).onMovingDeck();
    }

    List<Player> riders(Car front, Car rear) {
        var result = new ArrayList<Player>();
        riding.forEach((id, rider) -> {
            if (rider.car != front && rider.car != rear) return;
            Player player = Bukkit.getPlayer(id);
            if (player != null && plugin.sessions().canAssist(player)) result.add(player);
        });
        return result;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void walk(PlayerMoveEvent event) {
        if (!event.hasChangedPosition() || event instanceof PlayerTeleportEvent) return;
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        Location from = event.getFrom(), to = event.getTo();
        if (!MetroBarrier.level(from, to) || player.isInsideVehicle()
                || !plugin.scenario().generatedCity() || !plugin.scenario().isScenarioWorld(from.getWorld())
                || !plugin.sessions().canAssist(player)) return;
        Rider rider = riding.get(id);
        if (rider != null) {
            Car car = rider.car;
            MetroCabin start = car.local(from), end = car.local(to);
            if (to.getY() > DECK + .10 || to.getY() < DECK - .08
                    || car.state.stopped() && Math.abs(end.x()) > MAX_DOOR_STEP) {
                event.setCancelled(true);
            } else if (start.through(end, car.door()) && !end.overlaps()) {
                riding.remove(id);
            } else if (car.state.stopped()) {
                var accepted = passage(player, to, car, start, end);
                if (accepted == null) event.setCancelled(true);
                else if (accepted.overlaps()) rider.place = accepted;
                else riding.remove(id);
            } else if (!end.onMovingDeck() && !MetroCabin.local(car.previous, to.getX(), to.getZ()).onMovingDeck()) {
                // Late input can be valid in the preceding frame. Never cancel it back beyond the rear wall.
                event.setCancelled(true);
            }
            return;
        }
        boolean blocked = false;
        for (Car car : cars) {
            if (from.getWorld() != car.world || from.getY() >= DECK + 2.1 || from.getY() < DECK - 1.1) continue;
            var start = car.local(from);
            var end = car.local(to);
            if (!start.hits(end)) continue;
            int side = car.door();
            if (start.approaching(end, side) && Math.abs(start.x()) <= MAX_DOOR_STEP && !car.state.leg().terminus()
                    && Math.abs(from.getY() - DECK) <= .08 && Math.abs(to.getY() - DECK) <= .08) {
                var accepted = passage(player, to, car, start, end);
                if (accepted != null) {
                    board(player, car, accepted);
                    return;
                }
            }
            if (!start.overlaps() || end.overlaps()) {
                blocked = true;
                break;
            }
        }
        // The timetable can leave a platform empty for a minute. Only a successful boarding
        // above may bypass its screens, even if neither train has been materialised.
        Axis along = MetroBarrier.hit(from, to);
        if (along != null ? !slide(player, from, to, along) : blocked) event.setCancelled(true);
    }

    /** Keep the parallel part of an ordinary diagonal step along the glass. Never snap a jump
     * onto a platform, move through a second screen at a bend, or step into a stairwell. */
    private boolean slide(Player player, Location from, Location to, Axis along) {
        if (Math.abs(from.getY() - DECK) > .01 || Math.abs(to.getY() - DECK) > .01
                || from.distanceSquared(to) > .25) return false;
        Location next = to.clone();
        if (along == Axis.X) next.setZ(from.getZ());
        else next.setX(from.getX());
        if (next.distanceSquared(from) < .0001 || MetroBarrier.hit(from, next) != null || !next.isChunkLoaded()
                || !next.getWorld().getBlockAt(next.getBlockX(), Metro.FLOOR, next.getBlockZ()).getType().isOccluding())
            return false;
        for (Car car : cars)
            if (from.getWorld() == car.world && car.local(from).hits(car.local(next))) return false;
        return position(player, to, next.getX(), next.getZ());
    }

    // setTo would cause a second, unauthorised PLUGIN teleport. Use the same guarded
    // correction as the moving deck and keep the player's current look direction.
    private MetroCabin passage(Player player, Location to, Car car, MetroCabin start, MetroCabin end) {
        if (end.clear(car.door()) && start.betweenJambs(end, car.door())) return end;
        var guided = start.guide(end, car.door());
        if (guided == null || !position(player, to, guided.worldX(car.pose), guided.worldZ(car.pose))) return null;
        return guided;
    }

    private void board(Player player, Car car, MetroCabin place) {
        riding.put(player.getUniqueId(), new Rider(car, plugin.sessions().runOf(player), place));
        Text.info(player, car.line.route.line() + " " + car.state.leg().direction() + MetroService.transfer(car.state.leg().next())
                + " · Sors à pied quand les portes s’ouvrent.");
    }

    void tick(World world, List<Car> active, List<Player> observers, long tick) {
        cars = active;
        var seen = new HashSet<UUID>();
        for (Player p : observers) {
            if (p.isInsideVehicle() || p.getWorld() != world) continue;
            var id = p.getUniqueId();
            seen.add(id);
            Location at = p.getLocation();
            deck(p, at, tick);
            var rider = riding.get(id);
            if (rider != null && (!rider.run.equals(plugin.sessions().runOf(p)) || rider.car.world != world
                    || Math.abs(at.getY() - DECK) > 1.1 || rider.car.location().distanceSquared(at) > 16)) {
                riding.remove(id);
                rider = null;
            }
            if (rider != null) {
                var car = rider.car;
                if (!active.contains(car)) {
                    riding.remove(id);
                    exit(p, at, car, car.platformSide());
                    Text.warn(p, car.line.route.line() + " · Arrêt de sécurité. Voie indisponible.");
                } else if (!car.state.stopped()) {
                    carry(p, at, rider);
                } else {
                    stationary(p, at, rider);
                }
            } else if (at.getY() >= DECK - 1.1 && at.getY() < DECK + 2.1) {
                // A moving car can reach a stationary pedestrian without a PlayerMoveEvent.
                for (Car car : active) {
                    var local = car.local(at);
                    if (local.overlaps()) {
                        if (local.nearEntrance(car.door()) && !car.state.leg().terminus() && Math.abs(at.getY() - DECK) <= .08) {
                            // A partial step near the jamb needs the next move event to determine intent.
                            if (local.atThreshold(car.door())) board(p, car, local);
                        } else exit(p, at, car, local.x() < 0 ? -1 : 1);
                        break;
                    }
                }
            }
        }
        riding.keySet().retainAll(seen);
        for (UUID id : List.copyOf(decks.keySet())) if (!seen.contains(id)) restore(id);
    }

    private void stationary(Player p, Location at, Rider rider) {
        Car car = rider.car;
        var local = car.local(at);
        if (rider.moving) {
            rider.moving = false;
            p.setVelocity(new Vector());
        }
        boolean closing = car.state.age() >= MetroTimetable.SLIDE + MetroTimetable.OPEN;
        if (!local.overlaps() && local.atThreshold(car.door()) && Math.abs(at.getY() - DECK) <= .08) {
            riding.remove(p.getUniqueId());
            return;
        }
        if (closing && (car.state.leg().terminus() || local.onPlatform(car.platformSide()))) {
            if (exit(p, at, car, car.platformSide())) riding.remove(p.getUniqueId());
            return;
        }
        if (car.door() != 0 && !local.clear(car.door()) && local.smallStepFrom(rider.place)) return;
        // A person astride the closing leaves finishes the step on the nearer side.
        rider.place = local.clear(car.door()) ? local : local.inside();
        if (!rider.place.equals(local) || Math.abs(at.getY() - DECK) > .05)
            position(p, at, rider.place.worldX(car.pose), rider.place.worldZ(car.pose));
        p.setFallDistance(0);
    }

    /** The client adds its own walking impulse to the deck velocity. Track the desired point in
     * car space to cancel accumulated drift without resetting the camera or teleporting every tick. */
    private void carry(Player p, Location at, Rider rider) {
        Car car = rider.car;
        var input = p.getCurrentInput();
        int forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
        int left = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
        double yaw = Math.toRadians(at.getYaw());
        double speed = (input.isSneak() ? .03 : p.isSprinting() ? .127 : .098) / Math.max(1, Math.hypot(left, forward));
        double wx = speed * (left * Math.cos(yaw) - forward * Math.sin(yaw));
        double wz = speed * (left * Math.sin(yaw) + forward * Math.cos(yaw));
        // The display lerps from previous to pose this tick. Match the same interval for the feet.
        double x = rider.place.worldX(car.previous), z = rider.place.worldZ(car.previous);
        double ex = x - at.getX(), ez = z - at.getZ();
        if (Math.hypot(ex, ez) > MetroTimetable.RIDER_DRIFT || Math.abs(at.getY() - DECK) > .08) {
            if (!position(p, at, x, z)) return;
            ex = ez = 0;
        }
        rider.place = rider.place.walk(car.pose, wx, wz);
        double vx = rider.place.worldX(car.pose) - x - wx + .20 * ex;
        double vz = rider.place.worldZ(car.pose) - z - wz + .20 * ez;
        p.setVelocity(new Vector(vx, 0, vz));
        p.setFallDistance(0);
        rider.moving = true;
    }

    private boolean position(Player player, Location at, double x, double z) {
        Location target = new Location(at.getWorld(), x, DECK, z, at.getYaw(), at.getPitch());
        for (int bx = (int) Math.floor(x - .30); bx <= Math.floor(x + .30); bx++)
            for (int bz = (int) Math.floor(z - .30); bz <= Math.floor(z + .30); bz++)
                if (!MetroService.headroom(at.getWorld(), bx, bz)) return false;
        correcting = player.getUniqueId();
        try {
            return plugin.sessions().teleport(player, target);
        } finally {
            correcting = null;
        }
    }

    private boolean exit(Player p, Location at, Car car, int side) {
        for (int direction : new int[]{side, -side}) {
            var point = new MetroCabin(direction * 1.55, car.local(at).inside().z());
            double x = point.worldX(car.pose), z = point.worldZ(car.pose);
            var block = new Location(car.world, x, DECK - 1, z);
            if (!block.isChunkLoaded() || !block.getBlock().isSolid()) continue;
            if (position(p, at, x, z)) {
                p.setFallDistance(0);
                p.setVelocity(new Vector());
                return true;
            }
        }
        return false;
    }

    /** A client-only floor over the recessed rails gives ordinary walking physics. Never replace
     * the real rails or restore stale block data after a broken track or an unload. */
    private record Deck(World world, Set<Point> tiles) {}

    // Paper periodically sends the real supporting blocks to a grounded client above a recessed
    // rail. Reassert only the tiles under its feet after movement, even on sub-event-sized steps.
    @EventHandler
    public void support(ClientTickEndEvent event) {
        Player player = event.getPlayer();
        var id = player.getUniqueId();
        var rider = riding.get(id);
        if (rider != null && rider.moving && player.getWorld() == rider.car.world) {
            var at = player.getLocation();
            var pose = rider.car.pose;
            if (!rider.car.local(at).onMovingDeck() && plugin.sessions().canAssist(player))
                position(player, at, rider.place.worldX(pose), rider.place.worldZ(pose));
        }
        Deck deck = decks.get(id);
        if (deck == null || player.getWorld() != deck.world || Math.abs(player.getY() - DECK) > .10) return;
        int x0 = (int) Math.floor(player.getX() - .30), x1 = (int) Math.floor(player.getX() + .30);
        int z0 = (int) Math.floor(player.getZ() - .30), z1 = (int) Math.floor(player.getZ() + .30);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
            if (deck.tiles.contains(new Point(x, z)))
                player.sendBlockChange(new Location(deck.world, x, Metro.FLOOR, z), Material.BARRIER.createBlockData());
    }

    private void deck(Player p, Location at, long tick) {
        Set<Point> tiles = new HashSet<>();
        if (at.getY() >= DECK - .1 && at.getY() < DECK + 3) for (Car car : cars) {
            if (car.y != Metro.FLOOR || Math.abs(car.pose.x() - at.getX()) > 12 || Math.abs(car.pose.z() - at.getZ()) > 12) continue;
            int centre = (int) Math.round(car.state.position() + car.offset);
            for (int d = -2; d <= 2; d++) {
                var track = car.line.route.at(centre + d);
                tiles.add(new Point(track.x(), track.z()));
            }
        }
        var id = p.getUniqueId();
        var last = decks.get(id);
        if (last != null && last.world != at.getWorld()) last = null;
        if (last != null) for (Point t : last.tiles) if (!tiles.contains(t)) reveal(p, t);
        for (Point t : tiles) {
            if (last != null && last.tiles.contains(t) && tick % 20 != 0) continue;
            p.sendBlockChange(new Location(at.getWorld(), t.x(), Metro.FLOOR, t.z()), Material.BARRIER.createBlockData());
        }
        if (tiles.isEmpty()) decks.remove(id);
        else decks.put(id, new Deck(at.getWorld(), tiles));
    }

    private static void reveal(Player p, Point t) {
        var world = p.getWorld();
        if (world.isChunkLoaded(t.x() >> 4, t.z() >> 4)) {
            var block = world.getBlockAt(t.x(), Metro.FLOOR, t.z());
            p.sendBlockChange(block.getLocation(), block.getBlockData());
        }
    }

    private void restore(UUID id) {
        var deck = decks.remove(id);
        Player p = Bukkit.getPlayer(id);
        if (deck != null && p != null && p.getWorld() == deck.world)
            for (Point t : deck.tiles) reveal(p, t);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (id.equals(correcting)) return;
        riding.remove(id);
        restore(id);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        riding.remove(id);
        decks.remove(id);
    }

    void stop() {
        if (cars.isEmpty() && riding.isEmpty() && decks.isEmpty()) return;
        for (var entry : List.copyOf(riding.entrySet())) {
            Player p = Bukkit.getPlayer(entry.getKey());
            Car car = entry.getValue().car;
            if (p != null && !p.isDead() && p.getWorld() == car.world && !plugin.sessions().isTransitioning(p)
                    && p.getLocation().distanceSquared(car.location()) <= 16)
                exit(p, p.getLocation(), car, car.platformSide());
        }
        riding.clear();
        for (var id : List.copyOf(decks.keySet())) restore(id);
        cars = List.of();
    }
}
