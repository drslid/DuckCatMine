package org.duckcatmine.apocalypse.scenario.city;

import static org.duckcatmine.apocalypse.scenario.city.CityLayout.CELL;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.SUBLEVEL_Y;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.ContainerSpot;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.SublevelEntry;

/** One continuous maintenance line. The plan is pure, rendering clips to the chunk being generated. */
final class ServiceNetwork {
    private final List<Placement> buildings;
    private final List<InteriorSite> sites;
    private final List<SublevelEntry> entries;
    private final List<ContainerSpot> chests;

    ServiceNetwork(CityLayout layout) {
        List<Placement> stops = new ArrayList<>();
        List<InteriorSite> rooms = new ArrayList<>();
        List<ContainerSpot> loot = new ArrayList<>();
        List<SublevelEntry> stairs = new ArrayList<>();
        // Cell centres follow the line west police → market → hospital → market → east police.
        // Bends are real 3×3 rooms. No part of the tunnel crosses the starter district.
        int[][] route = {{-3, 2}, {-3, -3}, {-2, -3}, {3, -3}, {4, -3}, {4, 4}, {6, 4}, {6, 6}};
        InteriorSite previous = null;
        int lastX = 0, lastZ = 0;
        for (int[] cell : route) {
            int i = cell[0], j = cell[1], x = i * CELL, z = j * CELL;
            Placement p = layout.cell(i, j).placements().stream()
                    .filter(b -> b.kind() == Kind.POLICE || b.kind() == Kind.HOSPITAL || b.kind() == Kind.SUPERMARKET)
                    .findFirst().orElse(null);
            InteriorSite room;
            if (p == null) {
                room = new InteriorSite("gallery", x - 1, z - 1, x + 1, z + 1, SUBLEVEL_Y);
            } else {
                stops.add(p);
                room = new InteriorSite("basement", p.minX() + 1, p.minZ() + 1, p.maxX() - 1, p.maxZ() - 1, SUBLEVEL_Y);
                Frame f = frame(p, null); // coordinate conversion only
                Flight flight = flight(p);
                stairs.add(new SublevelEntry(p.kind().name().toLowerCase(Locale.ROOT),
                        f.worldX(flight.u, flight.v), f.worldZ(flight.u, flight.v)));
                int u = p.width() - 3, v = p.depth() - 3;
                loot.add(new ContainerSpot(f.worldX(u, v), SUBLEVEL_Y + 1, f.worldZ(u, v), PlaceType.SUBLEVEL));
            }
            if (previous != null) {
                if (lastX == x) {
                    InteriorSite north = lastZ < z ? previous : room, south = lastZ < z ? room : previous;
                    gallery(rooms, north.maxZ() + 1, south.minZ() - 1, x, false);
                } else {
                    gallery(rooms, previous.maxX() + 1, room.minX() - 1, z, true);
                }
            }
            rooms.add(room);
            previous = room;
            lastX = x;
            lastZ = z;
        }
        buildings = List.copyOf(stops);
        sites = List.copyOf(rooms);
        entries = List.copyOf(stairs);
        chests = List.copyOf(loot);
    }

    // Keep an encounter local to a short segment even in the longest straight tunnel.
    private static void gallery(List<InteriorSite> sites, int start, int end, int centre, boolean east) {
        for (int a = start; a <= end; a += 16) {
            int b = Math.min(end, a + 15);
            sites.add(east ? new InteriorSite("gallery", a, centre - 1, b, centre + 1, SUBLEVEL_Y)
                    : new InteriorSite("gallery", centre - 1, a, centre + 1, b, SUBLEVEL_Y));
        }
    }

    List<InteriorSite> sites() { return sites; }
    List<SublevelEntry> entries() { return entries; }
    List<ContainerSpot> chests() { return chests; }
    boolean hasChest(int x, int z) {
        for (var chest : chests) if (chest.x() == x && chest.z() == z) return true;
        return false;
    }

    private static Frame frame(Placement p, Canvas out) {
        return new Frame(out, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
    }

    static Flight flight(Placement p) {
        return p.kind() == Kind.SUPERMARKET ? V2Shops.serviceStairs() : Civic.serviceStairs(p.kind());
    }

    /** Two lanes descending either towards the rear or towards the left, in the building's own frame. */
    record Flight(int u, int v, boolean rear) {
        void draw(Frame f) {
            var tread = B.stairs(Material.DEEPSLATE_TILE_STAIRS, rear ? BlockFace.NORTH : BlockFace.EAST, false);
            var edge = B.of(Material.YELLOW_CONCRETE);
            for (int i = 0; i < Terrain.CITY_Y - SUBLEVEL_Y; i++) {
                int x = rear ? u : u - i, z = rear ? v + i : v;
                int right = rear ? x + 1 : x, back = rear ? z : z + 1, y = Terrain.CITY_Y - i;
                if (y > SUBLEVEL_Y + 1) f.fill(x, SUBLEVEL_Y + 1, z, right, y - 1, back, B.of(Material.DEEPSLATE_BRICKS));
                f.fill(x, y, z, right, y, back, tread);
                f.fill(x, y + 1, z, right, y + 3, back, B.AIR);
                if (i < 4) {
                    for (int side : new int[]{-1, 2}) {
                        int sx = rear ? x + side : x, sz = rear ? z : z + side;
                        f.set(sx, Terrain.CITY_Y, sz, i == 0 ? B.of(Material.SEA_LANTERN) : edge);
                        if (i < 3) f.set(sx, Terrain.CITY_Y + 1, sz, B.pane(Material.IRON_BARS, !rear));
                    }
                }
            }
        }
    }

    private static boolean touches(Canvas canvas, InteriorSite s) {
        return !(canvas instanceof ChunkCanvas chunk) || chunk.touches(s.minX() - 1, s.minZ() - 1, s.maxX() + 1, s.maxZ() + 1);
    }

    void render(Canvas canvas) {
        int y = SUBLEVEL_Y;
        if (canvas instanceof ChunkCanvas chunk
                && !chunk.touches(-4 * CELL, -4 * CELL, 7 * CELL, 7 * CELL)) return;
        // Line every section first, then hollow their union. Adjacent runs never seal each other's doors.
        for (var s : sites) {
            if (!touches(canvas, s)) continue;
            canvas.fill(s.minX() - 1, y, s.minZ() - 1, s.maxX() + 1, y + 4, s.maxZ() + 1, B.of(Material.DEEPSLATE_BRICKS));
            if (s.kind().equals("gallery")) {
                // A copper conduit and grated inspection panels run along one wall, never across the walkway.
                boolean east = s.maxX() - s.minX() > 2;
                int x0 = east ? s.minX() : s.minX() - 1, z0 = east ? s.minZ() - 1 : s.minZ();
                int x1 = east ? s.maxX() : x0, z1 = east ? z0 : s.maxZ();
                canvas.fill(x0, y + 2, z0, x1, y + 2, z1, B.of(Material.WAXED_WEATHERED_CUT_COPPER));
                canvas.set((x0 + x1) >> 1, y + 2, (z0 + z1) >> 1, B.of(Material.WAXED_COPPER_GRATE));
            }
        }
        for (var s : sites) {
            if (!touches(canvas, s)) continue;
            int x = Math.floorDiv(s.minX() + s.maxX(), 2), z = Math.floorDiv(s.minZ() + s.maxZ(), 2);
            canvas.fill(s.minX(), y, s.minZ(), s.maxX(), y, s.maxZ(), B.of(Material.DEEPSLATE_TILES));
            canvas.fill(s.minX(), y + 1, s.minZ(), s.maxX(), y + 3, s.maxZ(), B.AIR);
            // Some gallery circuits are dead. Keep landings and service rooms illuminated.
            if (!s.kind().equals("gallery") || Math.floorMod(CityLayout.mix(17, x, z), 5) >= 2)
                canvas.set(x, y + 4, z, B.of(Material.SEA_LANTERN));
            if (s.kind().equals("gallery")) {
                var strip = B.of(Material.POLISHED_DEEPSLATE);
                if (s.maxX() - s.minX() > 2) canvas.fill(s.minX(), y, z, s.maxX(), y, z, strip);
                else canvas.fill(x, y, s.minZ(), x, y, s.maxZ(), strip);
            }
        }
        for (var p : buildings) {
            if (canvas instanceof ChunkCanvas chunk && !chunk.touches(p.minX(), p.minZ(), p.maxX(), p.maxZ())) continue;
            Frame f = frame(p, canvas);
            if (p.kind() == Kind.SUPERMARKET) V2Shops.receivingBay(f, y, AccessKit.entry(p));
            else Civic.serviceRoom(f, p.kind(), y);
            Structures.chest(f, p.width() - 3, y + 1, p.depth() - 3, BlockFace.NORTH, PlaceType.SUBLEVEL);
            flight(p).draw(f);
        }
    }

    String verify(CityLayout layout) {
        BlueprintCanvas plan = new BlueprintCanvas();
        for (var p : buildings) Structures.render(p, plan, layout);
        var existing = java.util.Map.copyOf(plan.containers);
        render(plan);
        if (!plan.containers.entrySet().containsAll(existing.entrySet()) || plan.containers.size() != existing.size() + chests.size())
            throw new IllegalStateException("Butin de surface modifié par les souterrains");
        AccessAudit.verifyNetwork(plan, buildings, chests, sites);
        return buildings.size() + " accès reliés, " + chests.size() + " réserves souterraines accessibles";
    }
}
