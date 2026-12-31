package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rail;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Stairs;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.SewerGrid.Section;

/** A bounded walk graph: two-block headroom, operable doors, stairs, loot and bedroom access. */
final class AccessAudit {
    private static final int[][] DIRECTIONS = {{1,0},{-1,0},{0,1},{0,-1}};
    private AccessAudit() {}

    /** Sample the access columns of the finished city, without holding a city-sized blueprint in memory. */
    static String verifyCollectors(CityLayout city, org.bukkit.World world) {
        int y = CityLayout.SUBLEVEL_Y;
        var grid = city.sewers();
        var expected = new BlueprintCanvas();
        Set<Pos> dry = new HashSet<>();
        for (var shaft : grid.shafts()) {
            shaft.render(expected);
            for (int d = 0; d < shaft.depth(); d++)
                dry.add(new Pos(shaft.axisX() + (shaft.east() ? 0 : d * shaft.side()), y,
                        shaft.axisZ() + (shaft.east() ? d * shaft.side() : 0)));
        }
        for (var link : SewerTransfers.LINKS) {
            for (int z = link.z(); z <= SewerGrid.junction(link); z++)
                for (int dx = -1; dx <= 1; dx++) dry.add(new Pos(link.x() + dx, y, z));
        }
        for (var run : grid.bypasses()) {
            for (int a = -4; a <= 4; a++) dry.add(new Pos(run.wx(a, 7), y, run.wz(a, 7)));
            for (int a : new int[]{-4, 4}) for (int d = 0; d < 7; d++)
                dry.add(new Pos(run.wx(a, d), y, run.wz(a, d)));
        }
        var pumps = new java.util.HashMap<Section, SewerGrid.Hub>();
        for (var hub : grid.hubs()) {
            var spot = hub.cache();
            pumps.put(new Section(spot.x() >> 4, spot.z() >> 4), hub);
            if (city.placeAt(spot.x(), spot.y(), spot.z()) != (hub.locker() ? PlaceType.SUBLEVEL : null))
                throw new IllegalStateException("Réserve des égouts incohérente sur le plan " + spot);
            dry.add(new Pos(spot.x(), y, spot.z() - 1));
        }
        var columns = new HashSet<>(expected.blocks.keySet());
        for (var floor : dry) for (int h = 0; h <= 2; h++) columns.add(new Pos(floor.x(), y + h, floor.z()));
        for (var sign : grid.signs()) columns.add(new Pos(sign.x(), sign.y(), sign.z()));
        for (var run : grid.bypasses()) for (int a : new int[]{-2, 2})
            for (int h = 0; h <= 2; h++) columns.add(new Pos(run.wx(a, 6), y + h, run.wz(a, 6)));
        var actual = new BlueprintCanvas();
        var sections = columns.stream().collect(java.util.stream.Collectors.groupingBy(p -> new Section(p.x() >> 4, p.z() >> 4)));
        for (var section : grid.sections()) sections.putIfAbsent(section, List.of());
        sections.forEach((section, points) -> {
            var chunk = org.bukkit.Bukkit.createChunkData(world);
            city.generate(chunk, section.x(), section.z());
            for (var run : grid.channels(section.x(), section.z()))
                verifyChannel(run, run.chunkStart(section.x(), section.z()), chunk);
            var hub = pumps.get(section);
            if (hub != null && !SewerCaches.intact(hub, (x, h, z) -> chunk.getType(x & 15, h, z & 15)))
                throw new IllegalStateException("Réserve des égouts inaccessible " + hub.cache());
            for (var p : points) actual.set(p.x(), p.y(), p.z(), chunk.getBlockData(p.x() & 15, p.y(), p.z() & 15));
        });
        for (var run : grid.bypasses()) for (int a : new int[]{-2, 2}) {
            int x = run.wx(a, 6), z = run.wz(a, 6);
            var base = actual.blocks.get(new Pos(x, y + 1, z)).getMaterial();
            if (actual.blocks.get(new Pos(x, y, z)).getMaterial() != Material.DEEPSLATE_TILES
                    || !(actual.blocks.get(new Pos(x, y + 2, z)) instanceof org.bukkit.block.data.type.TripwireHook hook)
                    || hook.isAttached() || hook.isPowered() || !SewerTaps.matches(city, x, z, base, hook.getFacing()))
                throw new IllegalStateException("Robinet d’égout inaccessible en " + x + ", " + z);
        }
        for (var shaft : grid.shafts()) shaft.verify(actual);
        for (var sign : grid.signs())
            if (actual.blocks.get(new Pos(sign.x(), sign.y(), sign.z())).getMaterial() != Material.WARPED_WALL_SIGN)
                throw new IllegalStateException("Panneau d’égout absent " + sign);
        for (var p : dry) {
            if (!actual.blocks.get(p).getMaterial().isSolid()
                    || !actual.blocks.get(new Pos(p.x(), y + 1, p.z())).getMaterial().isAir()
                    || !actual.blocks.get(new Pos(p.x(), y + 2, p.z())).getMaterial().isAir())
                throw new IllegalStateException("Accès aux égouts coupé " + p);
        }
        return grid.runs().size() + " collecteurs vérifiés, " + grid.shafts().size() + " bouches d’égout, " + grid.bypasses().size() + " dérivations, "
                + grid.bypasses().size() * 2 + " robinets, "
                + grid.hubs().size() + " emplacements de réserve dont " + grid.lockers().size() + " historiques et "
                + SewerTransfers.LINKS.size() + " raccordements aux quais vérifiés";
    }

    /** Read the final clipped buffers, including both banks on either side of every chunk seam. */
    private static void verifyChannel(SewerGrid.Run r, int first, org.bukkit.generator.ChunkGenerator.ChunkData chunk) {
        int y = CityLayout.SUBLEVEL_Y;
        for (int a = Math.max(first, r.start()); a <= Math.min(first + 15, r.end()); a++) {
            boolean wet = r.wet(a);
            if (!wet && !r.wet(a - 1) && !r.wet(a + 1)) continue;
            for (int side = -3; side <= 0; side++) {
                int x = r.wx(a, side) & 15, z = r.wz(a, side) & 15;
                Material floor = chunk.getType(x, y, z);
                boolean channel = wet && (side == -2 || side == -1);
                boolean sealed = channel ? floor == Material.WATER
                        && chunk.getType(x, y - 1, z) == Material.MOSSY_STONE_BRICKS
                        && chunk.getType(x, y + 4, z) == Material.DEEPSLATE_BRICKS : floor.isOccluding();
                if (!sealed || wet && side != -3 && (!chunk.getType(x, y + 1, z).isAir()
                        || !chunk.getType(x, y + 2, z).isAir()))
                    throw new IllegalStateException("Canal incomplet en " + r.wx(a, side) + ", " + r.wz(a, side));
            }
        }
    }

    static Set<BlueprintCanvas.Pos> walk(BlueprintCanvas plan, BlueprintCanvas.Pos start,
                                                 Predicate<BlueprintCanvas.Pos> allowed, boolean reversible) {
        return walk(plan, start, allowed, reversible, 50_000);
    }

    // A chair or an upturned stair used as a table is not a route to the other side
    // of a room. Only allow actual flights. Keep the historical audits unchanged.
    private static boolean clearRoute(BlueprintCanvas plan, Pos feet) {
        var object = plan.decor.get(feet);
        if (object != null && switch (object.model()) {
            case "toilet", "bin", "shower" -> true;
            default -> false;
        }) return false;
        int x = feet.x(), y = feet.y() - 1, z = feet.z();
        if (!(data(plan.blocks,x,y,z) instanceof Stairs step)) return true;
        if (step.getHalf() != org.bukkit.block.data.Bisected.Half.BOTTOM) return false;
        var face = step.getFacing();
        for (int dy : new int[]{-1,1}) {
            var other = data(plan.blocks,x + dy*face.getModX(),y + dy,z + dy*face.getModZ());
            if (other instanceof Stairs s && s.getFacing() == face && s.getHalf() == step.getHalf()) return true;
        }
        return false;
    }

    private static Set<Pos> walk(BlueprintCanvas plan, Pos start, Predicate<Pos> allowed, boolean reversible, int limit) {
        if (!plan.decor.isEmpty()) allowed = allowed.and(pos -> clearRoute(plan,pos));
        Set<BlueprintCanvas.Pos> reachable = new HashSet<>();
        ArrayDeque<BlueprintCanvas.Pos> queue = new ArrayDeque<>();
        queue.add(start);
        reachable.add(start);
        while (!queue.isEmpty()) {
            var at = queue.removeFirst();
            for (int dy = -1; dy <= 1; dy += 2) {
                var next = new Pos(at.x(), at.y() + dy, at.z());
                if (!reachable.contains(next) && allowed.test(next)
                        && rung(plan.blocks, at.x(), Math.min(at.y(), next.y()), at.z())
                        && stand(plan.blocks, next)) {
                    reachable.add(next);
                    queue.add(next);
                }
            }
            for (int[] d : DIRECTIONS) for (int dy = -1; dy <= 1; dy++) {
                var next = new BlueprintCanvas.Pos(at.x() + d[0], at.y() + dy, at.z() + d[1]);
                if (reachable.contains(next) || !allowed.test(next)) continue;
                var high = dy > 0 ? next : at;
                if ((dy > 0 || reversible && dy < 0) && !(data(plan.blocks, high.x(), high.y()-1, high.z()) instanceof Stairs))
                    continue;
                if (stand(plan.blocks, next)) { reachable.add(next); queue.add(next); }
            }
            if (reachable.size() > limit) throw new IllegalStateException("Contrôle d'accès trop grand.");
        }
        return reachable;
    }

    /** Walk from a surface entrance through the network, without crossing gaps in the generated plan. */
    static void verifyNetwork(BlueprintCanvas plan, List<CityLayout.Placement> buildings, List<CityLayout.ContainerSpot> chests,
                              List<CityLayout.InteriorSite> sites) {
        var doors = buildings.stream().map(p -> {
            Frame f = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            int entry = AccessKit.entry(p);
            return new BlueprintCanvas.Pos(f.worldX(entry, 0), p.floorY() + 1, f.worldZ(entry, 0));
        }).toList();
        var start = doors.getFirst();
        if (!stand(plan.blocks, start)) throw new IllegalStateException("Entrée de service obstruée : " + start);
        // Below grade, absent blocks represent solid rock. Only explicitly cleared space is walkable.
        var reachable = walk(plan, start, pos -> pos.y() > CityLayout.SUBLEVEL_Y && pos.y() <= Terrain.CITY_Y + 1
                && plan.blocks.containsKey(pos)
                && plan.blocks.containsKey(new BlueprintCanvas.Pos(pos.x(), pos.y() + 1, pos.z())), true);
        for (var door : doors) if (!reachable.contains(door))
            throw new IllegalStateException("Galerie sans issue vers " + door);
        for (var site : sites) {
            int x = (site.minX() + site.maxX()) >> 1, z = (site.minZ() + site.maxZ()) >> 1;
            int y = site.floorY();
            if (!reachable.contains(new BlueprintCanvas.Pos(x, y + 1, z))
                    || !CityLayout.sublevelShell(data(plan.blocks, x, y, z).getMaterial(), data(plan.blocks, x, y + 4, z).getMaterial())
                    || !data(plan.blocks, x, y + 3, z).getMaterial().isAir())
                throw new IllegalStateException("Centre de galerie inaccessible : " + site.key());
        }
        for (var chest : chests) {
            var pos = new BlueprintCanvas.Pos(chest.x(), chest.y(), chest.z());
            if (!adjacent(reachable, pos) || plan.containers.get(pos) != PlaceType.SUBLEVEL
                    || !data(plan.blocks, pos.x(), pos.y() + 1, pos.z()).getMaterial().isAir()
                    || !CityLayout.sublevelShell(data(plan.blocks, pos.x(), pos.y() - 1, pos.z()).getMaterial(),
                    data(plan.blocks, pos.x(), pos.y() + 3, pos.z()).getMaterial()))
                throw new IllegalStateException("Réserve souterraine inaccessible : " + pos);
        }
    }

    /** Verify a continuous pedestrian route under the rails. Never count track crossings as access. */
    static void verifyMetro(BlueprintCanvas plan, List<CityLayout.InteriorSite> galleries) {
        final int y = Metro.FLOOR, z = Metro.Z;
        var start = new Pos(Metro.LINK, CityLayout.SUBLEVEL_Y + 1, Metro.LINK_Z - 1);
        if (!stand(plan.blocks, start)) throw new IllegalStateException("Correspondance M1 obstruée " + start);
        // A two-track bore has seven walkable lanes. Add one platform footprint per stop
        // and the original allowance for stairs, access galleries and the service network.
        int limit = 50_000 + 4 * MetroNetwork.ROUTES.stream().mapToInt(r -> r.tracks().size()).sum()
                + 31 * 17 * MetroNetwork.STOPS.size();
        var reachable = walk(plan, start, p -> p.y() > Metro.UNDERPASS && p.y() <= Terrain.CITY_Y + 1
                && plan.blocks.containsKey(p) && !(plan.blocks.get(p) instanceof Rail)
                && plan.blocks.containsKey(new Pos(p.x(), p.y() + 1, p.z())), true, limit);
        for (var site : galleries) {
            var centre = new Pos((site.minX() + site.maxX()) >> 1, site.floorY() + 1, (site.minZ() + site.maxZ()) >> 1);
            if (!reachable.contains(centre)) throw new IllegalStateException("Galerie isolée de M1 " + centre);
        }
        flight(plan, reachable, Metro.LINK, CityLayout.SUBLEVEL_Y, Metro.LINK_Z, BlockFace.NORTH, y);
        for (var route : MetroNetwork.ROUTES) for (var track : route.tracks()) {
            int x = track.x(), lane = track.z();
            if (!(data(plan.blocks, x, y, lane) instanceof Rail rail) || rail.getShape() != track.shape()
                    || !data(plan.blocks, x, y - 1, lane).getMaterial().isSolid())
                throw new IllegalStateException("Rail " + route.line() + " interrompu " + x + ", " + lane);
            // The nose sweeps farther outside a bend than it does on a straight.
            int width = rail.getShape() == Rail.Shape.EAST_WEST || rail.getShape() == Rail.Shape.NORTH_SOUTH ? 1 : 2;
            for (int dx = -width; dx <= width; dx++) for (int dz = -width; dz <= width; dz++)
                for (int dy = 1; dy <= 3; dy++) {
                    var p = new Pos(x + dx, y + dy, lane + dz);
                    if (!plan.blocks.containsKey(p) || !plan.blocks.get(p).getMaterial().isAir())
                        throw new IllegalStateException("Gabarit de rame " + route.line() + " obstrué " + p);
                }
        }
        for (var s : MetroNetwork.STOPS) {
            var frame = Metro.frame(null, s);
            if (Metro.streetAccess(s)) {
                for (int v = 4; v <= 5; v++) {
                    flight(plan, reachable, frame.worldX(-10, v), Terrain.CITY_Y, frame.worldZ(-10, v),
                            s.vertical() ? BlockFace.NORTH : BlockFace.WEST, y);
                    for (int u : new int[]{-12, -11, 10, 11}) {
                        int floor = u < 0 ? Terrain.CITY_Y : y;
                        int x = frame.worldX(u, v), lane = frame.worldZ(u, v);
                        if (!reachable.contains(new Pos(x, floor + 1, lane))
                                || !metroHeadroom(data(plan.blocks, x, floor + 3, lane), floor))
                            throw new IllegalStateException("Palier impraticable " + s.accessLabel() + " " + u + "/" + v);
                    }
                }
            }
            for (int v : new int[]{-4, 0, 6}) {
                flight(plan, reachable, frame.worldX(-6, v), y, frame.worldZ(-6, v),
                        s.vertical() ? BlockFace.SOUTH : BlockFace.EAST, Metro.UNDERPASS);
                if (!reachable.contains(new Pos(frame.worldX(-12, v), Metro.UNDERPASS + 1, frame.worldZ(-12, v))))
                    throw new IllegalStateException("Passage sous les voies condamné " + s.accessLabel());
            }
            for (int u = -4; u <= 4; u++) for (int v = -1; v <= 1; v++)
                if (!reachable.contains(new Pos(frame.worldX(u, v), y + 1, frame.worldZ(u, v))))
                    throw new IllegalStateException("Quai central inaccessible " + s.accessLabel());
            for (int u : new int[]{-3, -2, -1, 1, 2, 3}) for (int v : new int[]{-4, -3, 3, 4}) {
                var landing = new Pos(frame.worldX(u, v), y + 1, frame.worldZ(u, v));
                if (!reachable.contains(landing) || !data(plan.blocks, landing.x(), y + 3, landing.z()).getMaterial().isAir())
                    throw new IllegalStateException("Porte de métro inaccessible " + s.accessLabel() + " " + landing);
            }
            verifyOuterCrossing(plan, s, frame);
        }
        for (int lane = z + 8; lane <= Metro.TRANSFER_Z - 8; lane++)
            if (!reachable.contains(new Pos(3, y + 1, lane)))
                throw new IllegalStateException("Correspondance de République fermée " + lane);
        // An alternative route around a loop must not hide a blocked pedestrian connection.
        for (var link : MetroNetwork.TRANSFERS) {
            var path = new MetroTransfers.Passage(link.from(), link.to());
            for (int step = path.start() - 1; step <= path.end() + 1; step++) for (int side = -1; side <= 1; side++) {
                var at = new Pos(path.x(step, side), Metro.UNDERPASS + 1, path.z(step, side));
                if (!reachable.contains(at) || !stand(plan.blocks, at))
                    throw new IllegalStateException("Correspondance fermée " + link + " " + at);
            }
        }
        for (var s : MetroNetwork.STOPS) {
            Frame frame = Metro.frame(null, s);
            for (var bench : MetroFurniture.BENCHES) for (int u = bench.centre() - 1; u <= bench.centre() + 1; u++) {
                int bx = frame.worldX(u, bench.v()), bz = frame.worldZ(u, bench.v());
                var aisle = new Pos(frame.worldX(u, bench.aisle()), y + 1, frame.worldZ(u, bench.aisle()));
                for (int row = 1; row <= bench.depth(); row++) {
                    int ax = frame.worldX(u, bench.row(row)), az = frame.worldZ(u, bench.row(row));
                    if (!reachable.contains(new Pos(ax, y + 1, az))
                            || !data(plan.blocks, ax, y, az).getMaterial().isSolid()
                            || !data(plan.blocks, ax, y + 1, az).getMaterial().isAir()
                            || !data(plan.blocks, ax, y + 2, az).getMaterial().isAir()
                            || !data(plan.blocks, ax, y + 3, az).getMaterial().isAir())
                        throw new IllegalStateException("Espace devant le banc obstrué " + s.accessLabel() + " " + ax + "/" + az);
                }
                if (!MetroFurniture.seatAt(s, bx, bz)
                        || !(data(plan.blocks, bx, y + 1, bz) instanceof Stairs step)
                        || step.getMaterial() != MetroFurniture.wood(s)
                        || bx - step.getFacing().getModX() != aisle.x() || bz - step.getFacing().getModZ() != aisle.z()
                        || !data(plan.blocks, bx, y + 2, bz).getMaterial().isAir()
                        || !data(plan.blocks, bx, y + 3, bz).getMaterial().isAir())
                    throw new IllegalStateException("Banc inaccessible " + s.accessLabel() + " " + aisle);
            }
            for (var machine : MetroFurniture.MACHINES) {
                var location = machine.outlet(frame);
                Pos cache = new Pos(location.x(), y + 1, location.z());
                Pos front = new Pos(frame.worldX(machine.signU(), machine.signV()), y + 1, frame.worldZ(machine.signU(), machine.signV()));
                if (!reachable.contains(front) || plan.containers.get(cache) != PlaceType.SUBLEVEL
                        || !(plan.blocks.get(cache) instanceof Directional outlet) || outlet.getMaterial() != Material.DISPENSER
                        || cache.x() + outlet.getFacing().getModX() != front.x() || cache.z() + outlet.getFacing().getModZ() != front.z()
                        || !(data(plan.blocks, front.x(), y + 2, front.z()) instanceof Directional notice)
                        || notice.getMaterial() != Material.WARPED_WALL_SIGN || notice.getFacing() != outlet.getFacing()
                        || data(plan.blocks, cache.x(), y + 2, cache.z()).getMaterial() != Material.SEA_LANTERN
                        || machine != MetroFurniture.RARE && data(plan.blocks, cache.x(), y + 3, cache.z()).getMaterial() != machine.market().color()
                        || MetroFurniture.marketAt(cache.x(), cache.z()) != machine.market()
                        || !CityLayout.sublevelShell(data(plan.blocks, cache.x(), y, cache.z()).getMaterial(),
                                data(plan.blocks, cache.x(), y + 4, cache.z()).getMaterial()))
                    throw new IllegalStateException("Distributeur inaccessible " + s.accessLabel() + " · " + machine.market());
            }
        }
        for (var site : Metro.RECESSES) {
            for (int x = site.minX(); x <= site.maxX(); x++) for (int side = site.minZ(); side <= site.maxZ(); side++) {
                if (!reachable.contains(new Pos(x, y + 1, side)) || !data(plan.blocks, x, y + 3, side).getMaterial().isAir()
                        || !CityLayout.sublevelShell(data(plan.blocks, x, y, side).getMaterial(),
                        data(plan.blocks, x, y + 4, side).getMaterial()))
                    throw new IllegalStateException("Renfoncement M1 inaccessible " + site.key());
            }
        }
    }

    /** The global walk can reach opposite platforms via another station. Require this station's two outer flights. */
    private static void verifyOuterCrossing(BlueprintCanvas plan, MetroNetwork.Stop stop, Frame frame) {
        int feet = Metro.FLOOR + 1;
        var start = new Pos(frame.worldX(-2, -3), feet, frame.worldZ(-2, -3));
        var opposite = new Pos(frame.worldX(-2, 3), feet, frame.worldZ(-2, 3));
        var crossing = walk(plan, start, p -> {
            int u = stop.vertical() ? p.z() - stop.z() : p.x() - stop.x();
            int v = stop.vertical() ? stop.x() - p.x() : p.z() - stop.z();
            if (u < -13 || u > -2 || v < -5 || v > 6 || !plan.blocks.containsKey(p)
                    || plan.blocks.get(p) instanceof Rail || !plan.blocks.containsKey(new Pos(p.x(), p.y() + 1, p.z())))
                return false;
            if (u <= -11) return p.y() == Metro.UNDERPASS + 1;
            if (u <= -6) return (v == -4 || v == 6) && p.y() == feet + (u + 6);
            return Math.abs(v) >= 3 && p.y() == feet;
        }, true);
        if (!crossing.contains(opposite))
            throw new IllegalStateException("Quais extérieurs non reliés par les escaliers de " + stop.accessLabel());
    }

    private static boolean metroHeadroom(BlockData block, int floor) {
        return block.getMaterial().isAir() || (floor == Terrain.CITY_Y && block.getMaterial() == Material.DARK_OAK_WALL_SIGN);
    }

    private static void flight(BlueprintCanvas plan, Set<Pos> reachable, int x, int top, int z, BlockFace uphill, int bottom) {
        for (int y = top; y > bottom; y--, x -= uphill.getModX(), z -= uphill.getModZ()) {
            if (!(data(plan.blocks, x, y, z) instanceof Stairs step) || step.getFacing() != uphill
                    || !reachable.contains(new Pos(x, y + 1, z)) || !metroHeadroom(data(plan.blocks, x, y + 3, z), y))
                throw new IllegalStateException("Escalier du métro impraticable " + x + ", " + y + ", " + z);
        }
    }

    /** Check the finished template in its rotated frame, before it is eligible for generation. */
    static void verifyTemplate(String folder, CityLayout.Placement p, BlueprintCanvas plan) {
        if (folder.equals("wrecks")) {
            if (!plan.containers.isEmpty()) throw new IllegalStateException("Épave avec butin hors parcelle");
            return;
        }
        var reachable = verify(p, plan, true);
        Frame frame = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        if (folder.equals("subway")) {
            Pos cache = new Pos(frame.worldX(1, 2), p.floorY() + 1, frame.worldZ(1, 2));
            if (plan.containers.size() != 1 || plan.containers.get(cache) != PlaceType.SUBLEVEL
                    || !CityLayout.sublevelShell(data(plan.blocks, cache.x(), cache.y() - 1, cache.z()).getMaterial(),
                            data(plan.blocks, cache.x(), cache.y() + 3, cache.z()).getMaterial()))
                throw new IllegalStateException("Réserve de la rame inaccessible ou mal balisée");
        }
        if (folder.equals("hospital")) {
            var pad = Civic.extractionSite(p);
            if (!reachable.contains(new Pos(pad.x(), pad.y(), pad.z())))
                throw new IllegalStateException("Héliport sans escalier");
        }
        if (folder.equals("police") || folder.equals("hospital") || folder.equals("shops")) {
            // The station landing is cut after the building is placed. Validate both the normal
            // floor plan and the final one so a rail cannot close a doorway or erase a cache.
            var before = Map.copyOf(plan.containers);
            ServiceNetwork.flight(p).draw(frame);
            if (!before.equals(plan.containers)) throw new IllegalStateException("Réserve sur la trémie");
            var finished = verify(p, plan, true);
            var flight = ServiceNetwork.flight(p);
            int x = frame.worldX(flight.u(), flight.v()), z = frame.worldZ(flight.u(), flight.v());
            if (!finished.contains(new Pos(x, p.floorY() + 1, z)))
                throw new IllegalStateException("Accès aux galeries techniques obstrué");
        }
    }

    static Set<Pos> verify(CityLayout.Placement p, BlueprintCanvas plan) {
        return verify(p, plan, false);
    }

    /** Rebuild the walk from the actual chunk buffers. A diagonal reach from the floor below is not a landing. */
    static void verifyAttic(CityLayout.Placement p, BlueprintCanvas plan, Function<Pos, BlockData> read) {
        var goal = AtticUpgrade.stash(p);
        var actual = new BlueprintCanvas();
        actual.containers.putAll(plan.containers);
        for (int x = p.minX(); x <= p.maxX(); x++) for (int z = p.minZ(); z <= p.maxZ(); z++)
            for (int y = p.floorY() - 5; y <= goal.y() + 2; y++) {
                var at = new Pos(x, y, z);
                actual.blocks.put(at, read.apply(at));
            }
        var walk = verify(p, actual, true);
        if (!plan.containers.containsKey(goal) || actual.blocks.get(goal).getMaterial() != plan.blocks.get(goal).getMaterial())
            throw new IllegalStateException("Réserve du grenier absente " + goal);
        for (int[] d : DIRECTIONS) {
            var landing = new Pos(goal.x() + d[0], goal.y(), goal.z() + d[1]);
            if (walk.contains(landing) && data(actual.blocks, landing.x(), landing.y() - 1, landing.z()).getMaterial().isSolid())
                return;
        }
        throw new IllegalStateException("Pas de palier devant la réserve du grenier " + goal);
    }

    /** SelfTest on final chunk buffers, including any service exit cut after the building pass. */
    static void verifyApartmentCellar(CityLayout.Placement p, BlueprintCanvas plan,
                                      BlueprintCanvas previous, Function<Pos, BlockData> read) {
        int floor = p.floorY(), y = floor - 3;
        var additions = new BlueprintCanvas();
        var f = new Frame(additions, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        ApartmentCellar.render(p, f);
        if (!plan.containers.entrySet().containsAll(previous.containers.entrySet())
                || !plan.containers.entrySet().containsAll(additions.containers.entrySet())
                || additions.containers.size() != (ApartmentCellar.extra(p) ? 3 : 2)
                || !additions.containers.containsValue(PlaceType.STOCKPILE)
                || !additions.containers.containsValue(ApartmentCellar.theme(p).stock))
            throw new IllegalStateException("Fouilles déplacées ou manquantes " + p);
        additions.blocks.forEach((at, block) -> {
            if (at.y() < y || at.y() >= floor || !B.AIR.equals(previous.blocks.get(at)) || !block.equals(read.apply(at)))
                throw new IllegalStateException("Mobilier de cave incompatible avec le terrain " + at);
        });

        var actual = new BlueprintCanvas();
        for (int x = p.minX(); x <= p.maxX(); x++) for (int z = p.minZ(); z <= p.maxZ(); z++)
            for (int h = y - 1; h <= floor + 2; h++) actual.set(x, h, z, read.apply(new Pos(x, h, z)));
        int u = AccessKit.entry(p);
        var start = new Pos(f.worldX(u, 0), floor + 1, f.worldZ(u, 0));
        if (!stand(actual.blocks, start)) throw new IllegalStateException("Hall condamné " + start);
        var reachable = walk(actual, start, at -> at.y() >= y && at.y() <= floor + 1 && actual.blocks.containsKey(at), true);
        for (int lane = u; lane <= u + 1; lane++) for (int step = 0; step < 4; step++) {
            var landing = new Pos(f.worldX(lane, 9 + step), y + step + 1, f.worldZ(lane, 9 + step));
            if (!reachable.contains(landing)) throw new IllegalStateException("Escalier de cave bloqué " + landing);
        }
        for (var at : plan.containers.keySet()) if (at.y() == y) {
            boolean accessible = false;
            for (int[] d : DIRECTIONS) if (reachable.contains(new Pos(at.x() + d[0], y, at.z() + d[1]))) accessible = true;
            if (!accessible) throw new IllegalStateException("Réserve de cave inaccessible " + at);
        }
    }

    /** SelfTest only. Check intact homes before any simulated breach, also against final chunk buffers. */
    static int verifyHomeDoors(CityLayout.Placement p, BlueprintCanvas plan, Function<Pos, BlockData> read) {
        int doors = 0;
        for (var entry : plan.blocks.entrySet()) {
            if (!(entry.getValue() instanceof Door door)) continue;
            Pos at = entry.getKey();
            int x = at.x(), y = at.y(), z = at.z();
            boolean lower = door.getHalf() == org.bukkit.block.data.Bisected.Half.BOTTOM;
            if (lower) doors++;
            if (!door.equals(read.apply(at)) || !read.apply(new Pos(x, y + (lower ? -1 : 1), z)).getMaterial().isSolid())
                throw new IllegalStateException("Porte, seuil ou linteau absent " + at);
            int dx = door.getFacing().getModX(), dz = door.getFacing().getModZ();
            for (int side : new int[]{-1, 1}) {
                var jamb = read.apply(new Pos(x + side * dz, y, z + side * dx));
                if (!jamb.getMaterial().isSolid() || jamb instanceof Door)
                    throw new IllegalStateException("Montant de porte absent " + at);
                if (!clear(read.apply(new Pos(x + side * dx, y, z + side * dz))))
                    throw new IllegalStateException("Passage de porte obstrué " + at);
            }
        }
        if (doors == 0) throw new IllegalStateException("Logement sans porte " + p);
        if (p.kind() == CityLayout.Kind.APARTMENT) {
            Frame f = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            // From the bedroom door to the bedside, without entering the bathroom at (x+2,10).
            int[][] path = {{2,9}, {1,9}, {0,9}, {0,10}, {0,11}, {1,11}, {1,12}};
            for (int level = 0; level < Homes.storeys(p.seed()); level++) {
                int y = p.floorY() + level * 4 + 1;
                for (int x : new int[]{1, 10}) for (int[] step : path) {
                    int bx = f.worldX(x + step[0], step[1]), bz = f.worldZ(x + step[0], step[1]);
                    if (!read.apply(new Pos(bx, y - 1, bz)).getMaterial().isSolid()
                            || !clear(read.apply(new Pos(bx, y, bz))) || !clear(read.apply(new Pos(bx, y + 1, bz))))
                        throw new IllegalStateException("Accès direct au lit obstrué " + new Pos(bx, y, bz));
                }
            }
        }
        return doors;
    }

    static Set<Pos> verify(CityLayout.Placement p, BlueprintCanvas plan, boolean reversible) {
        Frame f=new Frame(plan,p.minX(),p.minZ(),p.width(),p.depth(),p.front());
        int u=AccessKit.entry(p),y=p.floorY()+1;
        var start=new BlueprintCanvas.Pos(f.worldX(u,0),y,f.worldZ(u,0));
        if(!stand(plan.blocks,start)) throw new IllegalStateException("Entrée obstruée : "+p.kind()+" "+p.width()+"×"+p.depth());
        for(int v=0;v<=2;v++) if(!stand(plan.blocks,new BlueprintCanvas.Pos(f.worldX(u,v),y,f.worldZ(u,v))))
            throw new IllegalStateException("Passage derrière la porte obstrué : "+p.kind());
        var reachable = walk(plan, start, pos -> pos.y() > p.floorY() - 9 && pos.y() <= p.floorY() + 40
                && (pos.y() >= y || plan.blocks.containsKey(pos)
                    && plan.blocks.containsKey(new Pos(pos.x(), pos.y() + 1, pos.z())))
                && pos.x() >= p.minX() - AccessKit.MARGIN && pos.x() <= p.maxX() + AccessKit.MARGIN
                && pos.z() >= p.minZ() - AccessKit.MARGIN && pos.z() <= p.maxZ() + AccessKit.MARGIN, reversible);
        int outside=0;
        for(int step=1;step<=AccessKit.MARGIN;step++) {
            var floor=plan.blocks.get(new BlueprintCanvas.Pos(f.worldX(u,-step),p.floorY(),f.worldZ(u,-step)));
            if(floor!=null && floor.getMaterial().isSolid()) outside=step; else break;
        }
        if(outside>0 && !reachable.contains(new BlueprintCanvas.Pos(f.worldX(u,-outside),y,f.worldZ(u,-outside))))
            throw new IllegalStateException("Chemin vers la rue inaccessible : "+p.kind());
        for(var entry:plan.containers.entrySet()) {
            var pos=entry.getKey();
            if(!adjacent(reachable,pos)) throw new IllegalStateException("Coffre/rayon inaccessible : "+p.kind()+" "+pos);
            BlockData block=data(plan.blocks,pos.x(),pos.y(),pos.z());
            if(block.getMaterial()==Material.CHEST && data(plan.blocks,pos.x(),pos.y()+1,pos.z()).getMaterial().isOccluding())
                throw new IllegalStateException("Couvercle de coffre bloqué : "+p.kind()+" "+pos);
        }
        for(var entry:plan.blocks.entrySet()) {
            var material=entry.getValue().getMaterial();
            if(material.name().endsWith("_BED") && !adjacent(reachable,entry.getKey()))
                throw new IllegalStateException("Lit inaccessible : "+p.kind()+" "+entry.getKey());
            if(entry.getValue() instanceof Door door && door.getHalf()==org.bukkit.block.data.Bisected.Half.BOTTOM) {
                var pos=entry.getKey();var upper=data(plan.blocks,pos.x(),pos.y()+1,pos.z());
                if(!(upper instanceof Door other) || other.getHalf()!=org.bukkit.block.data.Bisected.Half.TOP || other.isOpen()!=door.isOpen() || other.getFacing()!=door.getFacing())
                    throw new IllegalStateException("Moitiés de porte incohérentes : "+p.kind());
            }
        }
        return reachable;
    }
    static boolean adjacent(Set<BlueprintCanvas.Pos> points,BlueprintCanvas.Pos goal) {
        for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}}) for(int dy=-1;dy<=1;dy++)
            if(points.contains(new BlueprintCanvas.Pos(goal.x()+d[0],goal.y()+dy,goal.z()+d[1]))) return true;
        return false;
    }
    private static BlockData data(Map<BlueprintCanvas.Pos,BlockData> plan,int x,int y,int z) {
        return plan.getOrDefault(new BlueprintCanvas.Pos(x,y,z),B.AIR);
    }
    private static boolean rung(Map<Pos,BlockData> plan, int x, int y, int z) {
        var block = data(plan, x, y, z);
        if (block.getMaterial() != Material.LADDER || !(block instanceof Directional ladder)) return false;
        var back = ladder.getFacing().getOppositeFace();
        return data(plan, x + back.getModX(), y, z + back.getModZ()).getMaterial().isOccluding();
    }
    static boolean stand(Map<Pos,BlockData> plan, Pos pos) {
        int x = pos.x(), y = pos.y(), z = pos.z();
        var floor = data(plan, x, y - 1, z);
        boolean solid = (floor.getMaterial().isSolid() || floor instanceof Stairs || floor instanceof org.bukkit.block.data.type.Slab)
                && !(floor instanceof Door);
        boolean climbing = rung(plan, x, y, z);
        return (solid || climbing || rung(plan, x, y - 1, z))
                && (climbing || clear(data(plan, x, y, z)))
                && (clear(data(plan, x, y + 1, z)) || rung(plan, x, y + 1, z));
    }
    private static boolean clear(BlockData block) {
        Material m=block.getMaterial();
        return m.isAir() || block instanceof Door || !m.isSolid() && m!=Material.WATER && m!=Material.LAVA && m!=Material.LADDER;
    }
}
