package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Private, non-colliding scenery. Nothing replaces the glass on the server or on the client. */
public final class EclipseWindows {
    private final DuckCatApocalypse plugin;
    private final Map<UUID, View> views = new HashMap<>();

    public EclipseWindows(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private record View(World world, Placement building, List<BoundingBox> panels, List<BlockDisplay> parts) {
        boolean valid(World current) {
            return world == current && parts.stream().allMatch(Entity::isValid);
        }

        void remove() { parts.forEach(Entity::remove); }
    }

    public void clear(Player viewer) {
        var old = views.remove(viewer.getUniqueId());
        if (old != null) old.remove();
    }

    public void clear() {
        views.values().forEach(View::remove);
        views.clear();
    }

    /** Called after the real movement and on the regular light tick, including stationary teleports. */
    public void sync(Player viewer, boolean inside) {
        if (!inside || !plugin.threat().exposed(viewer) || plugin.metro().sheltered(viewer)) {
            clear(viewer);
            return;
        }
        Location feet = viewer.getLocation();
        int x = feet.getBlockX(), y = feet.getBlockY(), z = feet.getBlockZ();
        World world = feet.getWorld();
        boolean city = plugin.scenario().generatedCity();
        if (!feet.isChunkLoaded() || city && (Metro.eclipseShelter(x, y, z) || IndoorSpawns.inTunnel(feet))) {
            clear(viewer);
            return;
        }
        var building = city ? EclipseFacade.building(CityLayout.of(world), x, y, z) : null;
        var previous = views.get(viewer.getUniqueId());
        boolean valid = previous != null && previous.valid(world);
        if (valid && building != null && building.equals(previous.building)) return;
        var panels = building != null ? EclipseFacade.panels(building, EclipseFacade.garage(building))
                : EclipseFacade.shelter(x, y, z, (i, j) -> !world.isChunkLoaded(i >> 4, j >> 4)
                        || world.getHighestBlockYAt(i, j, HeightMap.MOTION_BLOCKING_NO_LEAVES) > y + 1);
        if (valid && building == null && previous.building == null && panels.equals(previous.panels)) return;
        clear(viewer);
        if (panels.isEmpty()) return;

        // Keep every entity in the viewer's loaded chunk. Its visual transform can span unloaded plots.
        Location anchor = new Location(world, x + .5, y, z + .5);
        View view = new View(world, building, panels, new ArrayList<>());
        try {
            for (var panel : panels) {
                var part = display(anchor, panel);
                view.parts.add(part);
                viewer.showEntity(plugin, part);
            }
            views.put(viewer.getUniqueId(), view);
        } catch (RuntimeException | Error failure) {
            view.remove();
            throw failure;
        }
    }

    private static BlockDisplay display(Location anchor, BoundingBox panel) {
        var offset = new Vector3f((float) (panel.getMinX() - anchor.getX()), (float) (panel.getMinY() - anchor.getY()),
                (float) (panel.getMinZ() - anchor.getZ()));
        var scale = new Vector3f((float) panel.getWidthX(), (float) panel.getHeight(), (float) panel.getWidthZ());
        return anchor.getWorld().spawn(anchor, BlockDisplay.class, part -> {
            part.setVisibleByDefault(false);
            part.setPersistent(false);
            part.setGravity(false);
            part.setInvulnerable(true);
            part.setViewRange(2);
            part.setBrightness(new Display.Brightness(0, 0));
            part.setShadowRadius(0);
            part.setBlock(Material.BLACK_CONCRETE.createBlockData());
            part.setTransformation(new Transformation(offset, new Quaternionf(), scale, new Quaternionf()));
        });
    }

    /** The GPS uses the same planes as the rendering, including at a broken window. */
    public boolean obscured(Player viewer, Location eye, Location target) {
        var view = views.get(viewer.getUniqueId());
        return view != null && view.world == eye.getWorld() && view.world == target.getWorld()
                && intersects(view.panels, eye, target);
    }

    static boolean intersects(List<BoundingBox> panels, Location eye, Location target) {
        var start = eye.toVector();
        var delta = target.toVector().subtract(start);
        double distance = delta.length();
        if (distance < .0001) return false;
        for (var panel : panels) if (panel.rayTrace(start, delta, distance) != null) return true;
        return false;
    }

    /** Paper self-test in the empty, temporary room built by HandLight. */
    public static void verify(Location at) {
        var eye = at.clone().add(0, 1.5, 0);
        var inside = eye.clone().add(.75, 0, 0);
        var street = eye.clone().add(3, 0, 0);
        var panel = new BoundingBox(at.getX() + 1.49, at.getY(), at.getZ() - 1,
                at.getX() + 1.51, at.getY() + 3, at.getZ() + 1);
        var part = display(at, panel);
        try {
            var light = part.getBrightness();
            if (!part.isValid() || part.isPersistent() || part.isVisibleByDefault()
                    || part.getBlock().getMaterial() != Material.BLACK_CONCRETE
                    || light == null || light.getBlockLight() != 0 || light.getSkyLight() != 0
                    || intersects(List.of(panel), eye, inside) || !intersects(List.of(panel), eye, street))
                throw new IllegalStateException("Masque de fenêtre incorrect");
        } finally {
            part.remove();
        }
    }
}
