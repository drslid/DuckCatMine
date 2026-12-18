package org.duckcatmine.apocalypse.scenario.city;

import static org.duckcatmine.apocalypse.scenario.city.CityLayout.CELL;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.ContainerSpot;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.SublevelEntry;
import org.duckcatmine.apocalypse.scenario.city.SewerTransfers.Link;
import org.duckcatmine.apocalypse.scenario.city.SewerTransfers.Sign;

/** City sewers run between cell centres. Leave the old M1 ramp and the Université staircase clear. */
final class SewerGrid {
    static final int EDGE = 552;
    static final int WATER_EDGE = -2; // The centre (0) and both positive lanes are dry.
    private static final int[] X = {-552,-456,-360,-264,-216,-120,-72,24,120,216,312,408,504,552};
    private static final int[] Z = {-552,-456,-360,-264,-168,-72,72,168,216,312,408,504,552};
    private final List<Run> runs = new ArrayList<>();
    private final List<Hub> hubs;
    private final List<Run> bypasses = new ArrayList<>();
    private final List<Sign> signs = new ArrayList<>();
    private final List<Manholes.Shaft> shafts;
    private final List<SublevelEntry> entries;
    private final List<ContainerSpot> lockers;
    private final List<InteriorSite> sites;

    record Section(int x, int z) {}
    private final Map<Section, List<Run>> channels = new HashMap<>();

    record Run(int x, int z, boolean east, int start, int end, boolean crossing, long seed,
               Manholes.Shaft shaft, Link link) {
        int wx(int along, int side) { return x + (east ? along : side); }
        int wz(int along, int side) { return z + (east ? side : along); }
        boolean exit(int along) {
            return shaft != null && Math.abs(along - (east ? shaft.axisX() - x : shaft.axisZ() - z)) <= 2;
        }
        boolean wet(int along) {
            return along > start && along < end && (!crossing || Math.abs(along) > 4)
                    && !exit(along) && (link == null || Math.abs(x + along - link.x()) > 3);
        }
        int chunkStart(int cx, int cz) {
            return east ? (cx << 4) - x : (cz << 4) - z;
        }
        boolean touches(ChunkCanvas c) {
            return c.touches(wx(start, -5), wz(start, -5), wx(end, 5), wz(end, 5));
        }
    }

    record Hub(int x, int z, int style) {
        boolean locker() { return style == 0; }
        ContainerSpot cache() { return new ContainerSpot(x + 2, SUBLEVEL_Y + 1, z + 2, PlaceType.SUBLEVEL); }

        /** Walk along the current column first, then turn on the row serving the station. */
        Sign wayfinding(List<Manholes.Shaft> shafts) {
            var link = SewerTransfers.LINKS.stream().min(Comparator.comparingInt(l ->
                    Math.abs(x - l.x()) + Math.abs(z - junction(l)))).orElseThrow();
            String station = direction(link.x(), junction(link));
            String street = shafts.stream().filter(s -> s.axisX() == x || s.axisZ() == z)
                    .min(Comparator.comparingInt(s -> Math.abs(x - s.axisX()) + Math.abs(z - s.axisZ())))
                    .map(s -> "Rue " + direction(s.axisX(), s.axisZ())).orElse("Eau impropre");
            return new Sign(x - 3, SUBLEVEL_Y + 2, z - 2, BlockFace.SOUTH,
                    street, "────────", link.stop().line() + " " + station, link.stop().name());
        }

        private String direction(int toX, int toZ) {
            if (toZ != z) return (toZ > z ? "S " : "N ") + Math.abs(z - toZ) + " m";
            return (toX > x ? "E " : "O ") + Math.abs(x - toX) + " m";
        }
    }

    SewerGrid(CityLayout city, List<InteriorSite> old) {
        var rooms = new ArrayList<>(old);
        plan(city, X, Z, false, old, rooms);
        plan(city, Z, X, true, old, rooms);
        // Each axis sits eight blocks inside its chunk. The two lanes and their banks share a section.
        for (var r : runs) {
            for (int a = r.start; a <= r.end;) {
                var section = new Section(r.wx(a, 0) >> 4, r.wz(a, 0) >> 4);
                channels.computeIfAbsent(section, k -> new ArrayList<>()).add(r);
                a = r.chunkStart(section.x, section.z) + 16;
            }
        }
        sites = List.copyOf(rooms);
        shafts = runs.stream().map(Run::shaft).filter(java.util.Objects::nonNull).toList();
        entries = shafts.stream().map(s -> new SublevelEntry("sewer", s.x(), s.z())).toList();
        var pumps = new ArrayList<Hub>();
        for (int x : X) for (int z : Z) {
            var hub = new Hub(x, z, Math.floorMod(CityLayout.mix(city.seed(), x, z), 7));
            pumps.add(hub);
            signs.add(hub.wayfinding(shafts));
        }
        hubs = List.copyOf(pumps);
        // Only historical lockers can ever be identified by the generator's plan.
        lockers = hubs.stream().filter(Hub::locker).map(Hub::cache).toList();
        for (var link : SewerTransfers.LINKS) {
            signs.add(new Sign(link.x(), SUBLEVEL_Y + 2, junction(link) + 2, BlockFace.NORTH,
                    "↓ MÉTRO ↓", link.stop().line(), link.stop().name(), "Accès nord"));
        }
        for (var shaft : shafts) {
            int side = shaft.side();
            var face = shaft.east() ? (side > 0 ? BlockFace.SOUTH : BlockFace.NORTH)
                                    : (side > 0 ? BlockFace.EAST : BlockFace.WEST);
            signs.add(new Sign(shaft.axisX() - 2 * face.getModX(), SUBLEVEL_Y + 2,
                    shaft.axisZ() - 2 * face.getModZ(), face, "↑ SORTIE ↑", "Vers la rue",
                    shaft.x() + " / " + shaft.z(), "Eau impropre"));
        }
    }

    static int junction(Link link) { return link.stop().z() + CELL; }

    private void plan(CityLayout city, int[] axes, int[] perpendicular, boolean east,
                      List<InteriorSite> old, List<InteriorSite> rooms) {
        for (int i = 0; i < axes.length; i++) {
            int axis = axes[i];
            for (int mid = -EDGE + CELL / 2; mid < EDGE; mid += CELL) {
                int x = east ? mid : axis, z = east ? axis : mid;
                // The nine-wide pumping chamber owns both ends at a junction.
                int start = Arrays.binarySearch(perpendicular, mid - 24) >= 0 ? -19 : -24;
                int end = Arrays.binarySearch(perpendicular, mid + 24) >= 0 ? 19 : 23;
                boolean crossing = old.stream().anyMatch(s -> s.kind().equals("gallery") && s.contains(x, z));
                Link link = null;
                if (east) for (var l : SewerTransfers.LINKS)
                    if (junction(l) == z && Math.abs(l.x() - x) < 24) link = l;
                Manholes.Shaft shaft = null;
                if (((mid / CELL + i) & 1) == 0) {
                    shaft = Manholes.along(city, x, z, east);
                    if (shaft != null && link != null && Math.abs(shaft.axisX() - link.x()) <= 5) shaft = null;
                }
                long seed = CityLayout.mix(city.seed(), x, z);
                var run = new Run(x, z, east, start, end, crossing, seed, shaft, link);
                runs.add(run);
                // Never carve into a service basement. These dry detours stay below ordinary cellar floors.
                if (shaft == null && link == null && (seed & 3) == 0
                        && !Metro.entrance(run.wx(0, 4), run.wz(0, 4)) && old.stream().noneMatch(s ->
                        s.minX() <= x+10 && s.maxX() >= x-10 && s.minZ() <= z+10 && s.maxZ() >= z-10))
                    bypasses.add(run);
                // No ambush on a ladder, at a junction, on a wet tile or in the metro passage.
                if (!crossing && link == null && (seed & 3) == 0)
                    rooms.add(new InteriorSite("sewer", east ? x - 4 : x, east ? z : z - 4,
                            east ? x + 4 : x + 1, east ? z + 1 : z + 4, SUBLEVEL_Y));
            }
        }
    }

    List<Manholes.Shaft> shafts() { return shafts; }
    List<SublevelEntry> entries() { return entries; }
    List<InteriorSite> sites() { return sites; }
    List<Hub> hubs() { return hubs; }
    List<ContainerSpot> lockers() { return lockers; }
    List<Sign> signs() { return signs; }
    List<Run> runs() { return runs; }
    List<Run> bypasses() { return bypasses; }

    boolean contains(int x, int z) {
        if (x < -EDGE - 5 || x > EDGE + 8 || z < -EDGE - 5 || z > EDGE + 8) return false;
        int dx = Math.abs(x - (Math.floorDiv(x, CELL) * CELL + 24));
        int dz = Math.abs(z - (Math.floorDiv(z, CELL) * CELL + 24));
        boolean vertical = dx <= 3 && Arrays.binarySearch(X, Math.floorDiv(x, CELL) * CELL + 24) >= 0;
        boolean horizontal = dz <= 3 && Arrays.binarySearch(Z, Math.floorDiv(z, CELL) * CELL + 24) >= 0;
        if (vertical && horizontal || vertical && dx <= 2 && Math.abs(z) <= EDGE + 3
                || horizontal && dz <= 2 && Math.abs(x) <= EDGE + 3) return true;
        for (var r : bypasses) {
            int along = Math.abs(r.east ? x - r.x : z - r.z);
            int side = r.east ? z - r.z : x - r.x;
            if (along <= 6 && side >= 3 && side <= 8 && (side >= 6 || along >= 3 && along <= 5)) return true;
        }
        for (var link : SewerTransfers.LINKS)
            if (Math.abs(x - link.x()) <= 1 && z >= link.z() && z <= junction(link)) return true;
        for (var shaft : shafts)
            if (x >= Math.min(shaft.axisX(), shaft.x()) && x <= Math.max(shaft.axisX(), shaft.x())
                    && z >= Math.min(shaft.axisZ(), shaft.z()) && z <= Math.max(shaft.axisZ(), shaft.z())) return true;
        return false;
    }

    java.util.Set<Section> sections() { return java.util.Collections.unmodifiableSet(channels.keySet()); }

    List<Run> channels(int cx, int cz) {
        return channels.getOrDefault(new Section(cx, cz), List.of());
    }

    boolean water(int x, int z) {
        for (var r : channels(x >> 4, z >> 4)) {
            int side = r.east ? z - r.z : x - r.x;
            if (side < WATER_EDGE || side >= 0) continue;
            if (r.wet(r.east ? x - r.x : z - r.z)) return true;
        }
        return false;
    }

    void render(ChunkCanvas c) {
        for (var r : runs) if (r.touches(c)) SewerWorks.run(c, r);
        for (var r : bypasses)
            if (c.touches(r.wx(-7, 3), r.wz(-7, 3), r.wx(7, 9), r.wz(7, 9))) SewerWorks.bypass(c, r);
        for (var h : hubs) if (c.touches(h.x - 4, h.z - 4, h.x + 4, h.z + 4)) SewerWorks.chamber(c, h);
        SewerWorks.branches(c);
        for (var sign : signs) {
            if (c.touches(sign.x(), sign.z(), sign.x(), sign.z()))
                c.set(sign.x(), sign.y(), sign.z(), B.facing(org.bukkit.Material.WARPED_WALL_SIGN, sign.face()));
        }
        SewerTransfers.render(c);
    }
}
