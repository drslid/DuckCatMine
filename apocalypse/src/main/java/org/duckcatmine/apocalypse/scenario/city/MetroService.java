package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.Rail;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Track;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Leg;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Pose;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Run;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.State;
import org.duckcatmine.apocalypse.vehicles.VehicleAudio;

/** The schedule runs even in unloaded tunnels. Only nearby trains have cars and walking decks. */
public final class MetroService {
    private final DuckCatApocalypse plugin;
    private final Map<Run, Train> trains = new HashMap<>();
    private final MetroWalk walking;
    private final MetroScreens screens = new MetroScreens();
    private final MetroSeats seats;
    private final MetroContacts contacts;
    private final Map<Leg, TextDisplay> boards = new HashMap<>();
    private Set<MetroTimetable> visible = Set.of();
    private long lastTick = -1;

    public MetroService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        walking = new MetroWalk(plugin);
        seats = new MetroSeats(plugin);
        contacts = new MetroContacts(plugin);
    }

    public org.bukkit.event.Listener listener() { return walking; }
    public org.bukkit.event.Listener seatListener() { return seats; }
    public boolean aboard(Player player) { return walking.car(player) != null; }
    public boolean sheltered(Player player) { return walking.sheltered(player); }
    public double headingX(Player player) {
        var car = walking.car(player);
        return car == null ? player.getLocation().getDirection().getX() : car.pose.dx();
    }

    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.scenario().generatedCity() || !plugin.clock().running()) {
            stop();
            return;
        }
        List<Player> observers = world.getPlayers().stream()
                .filter(p -> p.getY() < Metro.FLOOR + 12 && plugin.sessions().canAssist(p)).toList();
        if (observers.isEmpty()) {
            stop();
            return;
        }
        seats.tick();
        lastTick = MetroTimetable.frame(lastTick, plugin.clock().now() / 50);
        advance(world, observers, lastTick);
    }

    void advance(World world, List<Player> observers, long tick) {
        var active = new ArrayList<Car>();
        var nearby = new LinkedHashSet<MetroTimetable>();
        for (var player : observers) {
            var at = player.getLocation();
            nearby.addAll(MetroTimetable.nearby(at.getBlockX(), at.getBlockZ()));
        }
        if (!CityLayout.of(world).regionalMetro()) nearby.removeIf(t -> t.legs.getFirst().platform().stop().regional());
        for (var table : visible) if (!nearby.contains(table)) retire(table);
        visible = nearby;
        for (var table : visible) {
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
                        train.front = new Car(world, table, state, y, 2);
                        train.rear = new Car(world, table, state, y, -2);
                        trains.put(run, train);
                    } finally {
                        if (!trains.containsKey(run)) train.remove();
                    }
                }
                if (!near(observers, centre.x(), centre.z(), MetroTimetable.VIEW) || !train.move(world, run, state)) {
                    trains.remove(run);
                    train.remove();
                } else {
                    active.add(train.front);
                    active.add(train.rear);
                }
            }
            if (tick % 5 == 0) for (Leg leg : table.legs) board(world, observers, table, leg, tick);
        }
        // Check the final poses of BOTH cars and neighbouring trains before moving an infected.
        for (var it = trains.values().iterator(); it.hasNext();) {
            Train train = it.next();
            if (contacts.makeRoom(train.front, active, train.struck)
                    && contacts.makeRoom(train.rear, active, train.struck)) continue;
            // Same safety stop as a blocked track. Never crush a mob through a wall or carry it inside.
            active.remove(train.front);
            active.remove(train.rear);
            it.remove();
            train.remove();
        }
        contacts.update(world, active);
        walking.tick(world, active, observers, tick);
        screens.tick(world, visible, active, observers, tick);
    }

    // A transfer, disconnect or teleport can put an entire circuit outside every observer's sector.
    private void retire(MetroTimetable table) {
        for (var run : table.runs) {
            var train = trains.remove(run);
            if (train != null) train.remove();
        }
        for (var leg : table.legs) {
            var board = boards.remove(leg);
            if (board != null) board.remove();
            screens.remove(leg);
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
        if (Math.abs(track.x()) <= Metro.END && Math.abs(track.z() - Metro.Z) == 2
                && clear(world, track, Metro.FLOOR + 1)) return Metro.FLOOR + 1;
        return -1;
    }

    private static boolean clear(World world, MetroTimetable table, double position, int y) {
        int i = (int) Math.round(position);
        for (int n = -4; n <= 5; n++) {
            var rail = table.route.at(i + n);
            if (!clear(world, rail, y)) return false;
            // The carriage and a passenger's shoulders extend past the one-block rail.
            if (!headroom(world, rail.x() - rail.dz(), rail.z() + rail.dx())
                    || !headroom(world, rail.x() + rail.dz(), rail.z() - rail.dx())) return false;
        }
        return true;
    }

    static boolean headroom(World world, int x, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        return world.getBlockAt(x, Metro.FLOOR + 1, z).isPassable()
                && world.getBlockAt(x, Metro.FLOOR + 2, z).isPassable();
    }

    private static int boardingSide(World world, Track rail) {
        return MetroCabin.boardingSide(rail, (x, z) -> headroom(world, x, z)
                && world.getBlockAt(x, Metro.FLOOR, z).isSolid());
    }

    private static String platformName(Track rail, int side) {
        return side == MetroCabin.platformSide(rail) ? "Quai extérieur" : "Quai central";
    }

    static String transfer(Stop station) {
        String lines = MetroTransfers.connections(station);
        return lines.isEmpty() ? "" : " · Correspondance " + lines;
    }

    static Component nextStop(Leg leg, int seconds) {
        String line = leg.platform().stop().line();
        return Component.text(line + " " + leg.direction(), TextColor.color(MetroNetwork.color(line)))
                .append(Component.text(" · " + seconds + " s" + transfer(leg.next()), NamedTextColor.WHITE));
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
            CityPopulator.updatePlatformSign(world, leg);
            MetroFurniture.updatePrice(plugin, world, station);
        }
        int wait = table.waitTicks(leg, tick);
        int side = boardingSide(world, platform);
        String status = "Prochain passage · " + Math.ceilDiv(wait, 20) + " s";
        if (wait == 0) {
            status = "Service interrompu";
            for (Run run : table.runs) {
                var state = run.at(tick);
                if (state.leg() != leg || !state.open() || !trains.containsKey(run)) continue;
                side = trains.get(run).front.platformSide();
                status = (leg.terminus() ? "Descente" : "Entrée à pied") + " · " + state.seconds() + " s";
            }
        }
        if (side == 0) status = "Quais indisponibles";
        else status = platformName(platform, side) + transfer(station) + "\n" + status;
        var text = Component.text(station.line() + "  " + station.name() + "  " + leg.direction(),
                TextColor.color(MetroNetwork.color(station.line())))
                .append(Component.newline()).append(Component.text(status, NamedTextColor.WHITE));
        if (!text.equals(board.text())) board.text(text);
    }

    /** Spread the 12-tick clips across each stop and trip, so a change of phase never doubles a beat. */
    static String trainSound(State last, State state) {
        if (last == null) return null; // Materialising halfway through a trip is not a departure.
        int start = state.stopped() ? 0 : MetroTimetable.STOP;
        int duration = state.stopped() ? MetroTimetable.STOP : state.leg().travel();
        int clips = Math.round(duration / 12f);
        int index = (state.age() - start) * clips / duration;
        if (last.leg() == state.leg() && last.stopped() == state.stopped()
                && (last.age() - start) * clips / duration >= index) return null;
        if (state.stopped()) return "idle";
        if (index == 0 && last.stopped()) return "start";
        return index == clips - 1 ? "stop" : "drive";
    }

    private final class Train {
        Car front, rear;
        State last;
        // Shared by both cars. Keep a contact across a station stop, until the train has passed.
        final Set<UUID> struck = new HashSet<>();

        boolean move(World world, Run run, State state) {
            var line = run.timetable();
            if (!clear(world, line, state.position(), front.y)) return false;
            // Latch the side once on arrival, including when a train appears partway through a stop.
            if (state.stopped() && (last == null || last.leg() != state.leg() || !last.stopped())) {
                int side = boardingSide(world, state.leg().platform());
                if (side == 0) return false;
                front.side = rear.side = side;
            }
            if (!front.move(state) || !rear.move(state)) return false;
            if (!struck.isEmpty()) {
                double cx = (front.pose.x() + rear.pose.x()) / 2, cz = (front.pose.z() + rear.pose.z()) / 2;
                struck.removeIf(id -> {
                    var mob = world.getEntity(id);
                    return mob == null || mob.isDead() || Math.hypot(mob.getX() - cx, mob.getZ() - cz) > 10;
                });
            }
            Location at = front.location();
            String sound = trainSound(last, state);
            if (sound != null) {
                var source = new Location(world, (front.pose.x() + rear.pose.x()) / 2, MetroCabin.DECK,
                        (front.pose.z() + rear.pose.z()) / 2);
                VehicleAudio.metro(plugin, source, sound);
            }
            if (state.stopped() && (last == null || !last.stopped()))
                world.playSound(at, Sound.BLOCK_NOTE_BLOCK_CHIME, .8f, 1.4f);
            if (state.stopped() && last != null && state.open() != last.open()) {
                world.playSound(at, state.open() ? Sound.BLOCK_IRON_DOOR_OPEN : Sound.BLOCK_IRON_DOOR_CLOSE, .75f, .8f);
                if (state.open()) {
                    var stop = state.leg().platform().stop();
                    for (Player p : walking.riders(front, rear))
                        Text.info(p, stop.line() + " · " + stop.name() + transfer(stop)
                                + " · " + platformName(state.leg().platform(), front.platformSide())
                                + (state.leg().terminus() ? " · Terminus, descente obligatoire." : " · Sors à pied."));
                }
            }
            if (state.open() && state.seconds() <= 2 && last != null && state.seconds() != last.seconds())
                world.playSound(at, Sound.BLOCK_NOTE_BLOCK_PLING, .8f, 1.8f);
            if (!state.stopped() && (last == null || state.age() / 20 != last.age() / 20)) {
                var riders = walking.riders(front, rear);
                plugin.noise().metro(at, 38, riders);
                if (!riders.isEmpty()) {
                    var message = nextStop(state.leg(), state.seconds());
                    for (Player rider : riders) rider.sendActionBar(message);
                }
            }
            last = state;
            return true;
        }

        void remove() {
            if (front != null) front.model.remove();
            if (rear != null) rear.model.remove();
        }
    }

    /** The timetable is the single source of position for graphics, floor and passengers. */
    static final class Car {
        final World world;
        final MetroTimetable line;
        final int y, offset;
        final MetroCar model;
        private int side;
        State state;
        Pose previous, pose;

        Car(World world, MetroTimetable line, State state, int y, int offset) {
            this.world = world;
            this.line = line;
            this.y = y;
            this.offset = offset;
            side = MetroCabin.platformSide(state.leg().platform());
            pose = line.carPose(state.position() + offset);
            model = new MetroCar(location(), line.route.line(), offset > 0);
        }

        Location location() {
            return new Location(world, pose.x(), MetroCabin.DECK - MetroCar.SILL, pose.z());
        }

        boolean move(State current) {
            if (!model.valid()) return false;
            var at = line.carPose(current.position() + offset);
            if (Math.hypot(pose.x() - at.x(), pose.z() - at.z()) > 1.75) return false;
            previous = pose;
            pose = at;
            state = current;
            model.update(location(), pose.dx(), pose.dz(), current.door() * platformSide());
            return model.valid();
        }

        int platformSide() { return side; }
        int door() { return state.open() ? platformSide() : 0; }

        MetroCabin local(Location at) { return MetroCabin.local(pose, at.getX(), at.getZ()); }
    }

    public void stop() {
        lastTick = -1;
        visible = Set.of();
        contacts.update(null, List.of());
        seats.stop();
        walking.stop();
        screens.stop();
        trains.values().forEach(Train::remove);
        trains.clear();
        boards.values().forEach(TextDisplay::remove);
        boards.clear();
    }
}
