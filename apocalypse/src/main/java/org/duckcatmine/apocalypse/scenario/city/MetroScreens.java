package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Track;
import org.duckcatmine.apocalypse.scenario.city.MetroService.Car;
import org.duckcatmine.apocalypse.scenario.city.MetroTimetable.Leg;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Platform screen doors. Only nearby, complete platforms receive temporary displays. */
final class MetroScreens {
    private static final float PANE_OFFSET = .995f, PANE_DEPTH = .04f;
    static final double OUTER_FACE = PANE_OFFSET + PANE_DEPTH / 2;
    private static final float HEIGHT = 2.25f;
    private final Map<Leg, Screens> visible = new IdentityHashMap<>();

    void tick(World world, Collection<MetroTimetable> lines, List<Car> active, List<Player> observers, long tick) {
        for (var table : lines) for (Leg leg : table.legs) {
            Screens screens = visible.get(leg);
            Track rail = leg.platform();
            if (!near(rail, observers, screens == null ? 32 : 40) || !loaded(world, rail)
                    || ((screens == null || tick % 10 == 0) && !complete(world, rail))
                    || (screens != null && !screens.valid(world))) {
                if (screens != null) remove(leg);
                continue;
            }
            // A scheduled train may be absent, for instance after a safety stop.
            float opening = 0;
            for (Car car : active) {
                if (car.world != world || car.y != Metro.FLOOR || car.state.leg() != leg || !car.state.stopped()) continue;
                float t = (float) car.state.door();
                opening = car.platformSide() * t * t * (3 - 2 * t); // same easing as MetroCar
                break;
            }
            if (screens == null) visible.put(leg, new Screens(world, rail, opening));
            else screens.slide(opening);
        }
    }

    void remove(Leg leg) {
        var screens = visible.remove(leg);
        if (screens != null) screens.remove();
    }

    void stop() {
        visible.values().forEach(Screens::remove);
        visible.clear();
    }

    private static boolean near(Track rail, List<Player> observers, int radius) {
        for (Player p : observers) {
            double dx = p.getX() - rail.x() - .5, dz = p.getZ() - rail.z() - .5;
            if (dx * dx + dz * dz <= radius * radius) return true;
        }
        return false;
    }

    private static boolean loaded(World world, Track rail) {
        // The middle and both ends cover every chunk along this 29-block straight.
        for (int u = -14; u <= 14; u += 14)
            if (!world.isChunkLoaded((rail.x() + u * rail.dx()) >> 4, (rail.z() + u * rail.dz()) >> 4)) return false;
        return true;
    }

    private static boolean complete(World world, Track rail) {
        for (int u = -14; u <= 14; u++) {
            var track = MetroNetwork.track(rail.x() + u * rail.dx(), rail.z() + u * rail.dz());
            if (track == null || MetroService.railLevel(world, track) != Metro.FLOOR) return false;
        }
        return true;
    }

    // At either M1 terminus the tail swings across the glass up to 3.17 blocks before the bend.
    static float reach(Track rail, int direction) {
        if (!rail.stop().line().equals("M1")) return 14.5f;
        return Math.min(14.5f, Metro.END - rail.x() * rail.dx() * direction - 3.5f);
    }

    // Local u follows the train and v is the signed lateral offset used by MetroCabin.
    private static Transformation box(Track rail, float from, float to, float v, float depth, float y, float height) {
        float u = (from + to) / 2;
        float w = rail.dx() == 0 ? depth : to - from, d = rail.dx() == 0 ? to - from : depth;
        return new Transformation(new Vector3f(u * rail.dx() + v * rail.dz() - w / 2, y,
                u * rail.dz() - v * rail.dx() - d / 2), new Quaternionf(), new Vector3f(w, height, d), new Quaternionf());
    }

    // Two leaves per doorway slide behind the fixed panels, in a separate plane to avoid flicker.
    static Transformation leaf(Track rail, int side, int car, int end, float opening) {
        float edge = car + end * Math.max(0, side * opening) * MetroCar.HALF_OPENING;
        float tip = edge + end * MetroCar.HALF_OPENING;
        return box(rail, Math.min(edge, tip), Math.max(edge, tip), side * .95f, .03f, 0, HEIGHT);
    }

    private record Slider(BlockDisplay display, int side, int car, int end) {}

    private static final class Screens {
        private final Track rail;
        private final Location anchor;
        private final List<BlockDisplay> parts = new ArrayList<>(16);
        private final List<Slider> doors = new ArrayList<>(8);
        private float opening;

        Screens(World world, Track rail, float opening) {
            this.rail = rail;
            this.opening = opening;
            anchor = new Location(world, rail.x() + .5, MetroCabin.DECK, rail.z() + .5);
            Material stripe = MetroNetwork.concrete(rail.stop().line());
            float start = -reach(rail, -1), end = reach(rail, 1);
            try {
                for (int side : new int[]{-1, 1}) {
                    part(stripe, box(rail, start, end, side * .975f, .10f, HEIGHT, .0625f));
                    pane(side, start, -2 - MetroCar.HALF_OPENING);
                    pane(side, -2 + MetroCar.HALF_OPENING, 2 - MetroCar.HALF_OPENING);
                    pane(side, 2 + MetroCar.HALF_OPENING, end);
                    for (int car : new int[]{-2, 2}) for (int sign : new int[]{-1, 1}) {
                        var display = part(Material.LIGHT_BLUE_STAINED_GLASS, leaf(rail, side, car, sign, opening));
                        display.setInterpolationDuration(1);
                        doors.add(new Slider(display, side, car, sign));
                    }
                }
            } catch (RuntimeException | Error failure) {
                remove();
                throw failure;
            }
        }

        private void pane(int side, float from, float to) {
            part(Material.LIGHT_GRAY_STAINED_GLASS, box(rail, from, to, side * PANE_OFFSET, PANE_DEPTH, 0, HEIGHT));
        }

        private BlockDisplay part(Material material, Transformation shape) {
            var display = anchor.getWorld().spawn(anchor, BlockDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setGravity(false);
                entity.setViewRange(.65f);
                entity.setBlock(material.createBlockData());
                entity.setTransformation(shape);
            });
            parts.add(display);
            return display;
        }

        void slide(float next) {
            if (next == opening) return;
            for (var door : doors) if (door.side * opening > 0 || door.side * next > 0) {
                door.display.setTransformation(leaf(rail, door.side, door.car, door.end, next));
                door.display.setInterpolationDelay(0);
            }
            opening = next;
        }

        boolean valid(World world) {
            if (!anchor.isWorldLoaded() || anchor.getWorld() != world) return false;
            for (var part : parts) if (!part.isValid()) return false;
            return true;
        }

        void remove() { parts.forEach(Entity::remove); }
    }
}
