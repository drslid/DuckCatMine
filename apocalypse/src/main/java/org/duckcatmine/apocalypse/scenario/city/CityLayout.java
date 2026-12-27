package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.ChunkGenerator;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;

/**
 * Deterministic city plan of Ground Zero for one world seed. Parcels of 48 blocks around the
 * central square (cell 0,0), staggered neighbourhoods, then countryside with farms, cabins, checkpoints and the NEXUS
 * complex. Generation and loot identification replay the same plan, so they always agree.
 */
public final class CityLayout {
    public static final int CELL = 48;
    public static final int CITY_CELLS = 12;
    public static final int CITY_EDGE = CITY_CELLS * CELL + CELL / 2;
    public static final int SUBLEVEL_Y = Terrain.CITY_Y - 9;
    static final int ROAD_HALF = 3;
    static final int COUNTRY_ROAD_HALF = 2;
    static final int REGION = 192;
    public static final int LAB_X = 960;
    public static final int LAB_Z = -960;
    static final int LAB_SIZE = 64;

    private record Plan(long seed, boolean modernStreets, boolean expandedVenues, int estuaryRevision) {}
    private static final Map<Plan, CityLayout> LAYOUTS = new ConcurrentHashMap<>();

    enum Kind {
        HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE, APARTMENT, SHOP, SUPERMARKET, PHARMACY, HOSPITAL, POLICE, GARAGE,
        WAREHOUSE, GAS_STATION, FIRE_STATION, PARK, RUIN, PLAZA, YARD, FARM, CABIN, LAB, CHECKPOINT
    }

    enum Ground { GRASS, PAVED, GRAVEL, PLAZA, FIELD }

    record Placement(Kind kind, int minX, int minZ, int width, int depth, BlockFace front, long seed, int floorY) {
        int maxX() {
            return minX + Frame.spanX(width, depth, front) - 1;
        }

        int maxZ() {
            return minZ + Frame.spanZ(width, depth, front) - 1;
        }

        boolean contains(int x, int z) {
            return x >= minX - 1 && x <= maxX() + 1 && z >= minZ - 1 && z <= maxZ() + 1;
        }
    }

    record Cell(Ground ground, Sector sector, List<Placement> placements) {
    }

    private final long seed;
    private final Terrain terrain;
    private final ServiceNetwork network;
    private volatile SewerGrid sewers;

    SewerGrid sewers() {
        var grid = sewers;
        if (grid != null) return grid;
        synchronized (this) {
            if (sewers == null) sewers = new SewerGrid(this, network.sites());
            return sewers;
        }
    }
    private final Map<Long, Cell> cells = new ConcurrentHashMap<>();
    private final Map<Long, List<Placement>> regions = new ConcurrentHashMap<>();

    private final StreetPlan streets;
    private final boolean expandedVenues;
    private volatile Map<Placement, PlaceType> directory;

    boolean expandedVenues() { return expandedVenues; }

    Map<Placement, PlaceType> venues() {
        var known = directory;
        if (known == null) directory = known = Venues.directory(this);
        return known;
    }

    Map<Placement, PlaceType> venues(int revision) {
        if (revision < 12 && expandedVenues) return of(seed, modernStreets(), false).venues();
        return venues();
    }

    private final boolean estuary;
    private final boolean graded;
    private final boolean valley;
    private final boolean regionalMetro;
    private final boolean harbour;
    private final boolean regionalShops;
    private final ValleyServices services;
    public ValleyServices services() { return services; }
    boolean regionalShops() { return regionalShops; }
    public boolean harbour() { return harbour; }
    public boolean regionalMetro() { return regionalMetro; }
    public boolean valley() { return valley; }
    public List<Estuary.Station> stations() { return valley ? Valley.STOPS : Estuary.STATIONS; }
    public String district(int x,int z) { return valley ? Valley.district(x,z) : Estuary.district(x,z); }
    public boolean flooded(int x,int z) { return valley ? Valley.coast(x,z)<0 && terrain.height(x,z)<62 : Estuary.flooded(x,z); }
    private int roadCell(int x,int z) { return valley ? ValleyRoads.PLAN.at(x,z) : EstuaryRoads.cell(x,z); }
    private void regional(Canvas canvas,int x,int z) {
        if (valley && ValleySites.outer(x,z)) ValleyRoads.PLAN.sites.render(canvas,seed,x,z,this);
        else if (estuary && Estuary.inside(x,z)) Estuary.render(canvas,seed,x,z,harbour);
        if (harbour && Seaport.near(x,z)) Seaport.render(canvas);
    }
    public boolean gradedRoads() { return graded; }

    public boolean estuary() { return estuary; }

    private CityLayout(long seed, boolean modernStreets, boolean expandedVenues, int revision) {
        this.estuary = revision != 0;
        this.valley = revision >= 3;
        this.regionalMetro = revision >= 4;
        this.harbour = revision >= 5;
        this.regionalShops = revision >= 6;
        this.services = new ValleyServices(seed,regionalShops);
        this.graded = revision >= 2;
        this.expandedVenues = expandedVenues;
        this.seed = seed;
        this.terrain = new Terrain(seed, CITY_EDGE, revision);
        streets = modernStreets ? new StreetPlan(seed) : null;
        network = new ServiceNetwork(this);
    }

    public static CityLayout of(long seed) {
        return of(seed, false);
    }

    public static CityLayout of(long seed, boolean modernStreets) {
        return of(seed, modernStreets, true);
    }

    public static CityLayout of(long seed, boolean modernStreets, boolean expandedVenues) {
        return of(seed, modernStreets, expandedVenues, false);
    }

    public static CityLayout of(long seed, boolean modernStreets, boolean expandedVenues, boolean estuary) {
        return of(seed, modernStreets, expandedVenues, estuary ? 2 : 0);
    }

    public static CityLayout of(long seed, boolean modernStreets, boolean expandedVenues, int revision) {
        if (revision < 0 || revision > 6) throw new IllegalArgumentException("Plan Estuaire inconnu");
        return LAYOUTS.computeIfAbsent(new Plan(seed, modernStreets, expandedVenues, revision),
                key -> new CityLayout(seed, modernStreets, expandedVenues, revision));
    }

    public static CityLayout of(World world) {
        return world.getGenerator() instanceof GroundZeroGenerator gen
                ? of(world.getSeed(), gen.modernStreets(), gen.expandedVenues(), gen.estuaryRevision()) : of(world.getSeed(), false, false);
    }

    public boolean modernStreets() { return streets != null; }

    StreetPlan streets() { return streets; }

    public boolean throughAvenue(boolean alongX, int line) {
        return streets == null || StreetPlan.through(alongX, line);
    }

    public boolean footpath(int x, int z) {
        return streets != null && streets.at(x, z) == StreetPlan.Surface.PATH;
    }

    /** Uncached instance, for determinism tests. */
    static CityLayout fresh(long seed) {
        return new CityLayout(seed, false, true, 0);
    }

    public Terrain terrain() {
        return terrain;
    }

    static long mix(long seed, long a, long b) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        return h ^ (h >>> 33);
    }

    static int roadDistance(int v) {
        int m = Math.floorMod(v - CELL / 2, CELL);
        return Math.min(m, CELL - m);
    }

    static boolean urban(int x, int z) {
        return Math.max(Math.abs(x), Math.abs(z)) <= CITY_EDGE + ROAD_HALF;
    }

    static int cellOf(int v) {
        return Math.floorDiv(v + CELL / 2, CELL);
    }

    // ------------------------------------------------------------------ queries

    /** Y of the walkable ground (street level) at a column, ignoring buildings. */
    public int groundY(int x, int z) {
        if (urban(x, z)) return Terrain.CITY_Y;
        if (graded) {
            int road = roadCell(x,z);
            if (road != 0) return EstuaryRoads.y(road);
        }
        int h = terrain.height(x, z);
        return countryRoad(x, z) && h < Terrain.WATER_Y + 1 ? Terrain.WATER_Y + 1 : Math.max(h, Terrain.WATER_Y);
    }

    public Sector sectorAt(int x, int z) {
        if (Math.abs(x - LAB_X) <= LAB_SIZE && Math.abs(z - LAB_Z) <= LAB_SIZE) return Sector.LAB;
        if (valley && ValleySites.outer(x,z) || estuary && Estuary.inside(x,z)) return switch (district(x,z)) {
            case "Forges mortes", "Docks", "Port englouti" -> Sector.INDUSTRIAL;
            case "Verre Noir", "Silex" -> Sector.DOWNTOWN;
            case "Canopée", "Archipel" -> Sector.COUNTRYSIDE;
            case "Hauts de givre", "Salines rouges" -> Sector.OUTSKIRTS;
            default -> Sector.RESIDENTIAL;
        };
        if (!urban(x, z)) return Sector.COUNTRYSIDE;
        int i = cellOf(x), j = cellOf(z);
        // Keep the historical building plans and street furniture while applying normal threat rules.
        Sector district = cell(i, j).sector();
        if (district != Sector.STARTER) return district;
        return i == 0 && j == 0 ? Sector.DOWNTOWN : Sector.RESIDENTIAL;
    }

    /** Place type of a generated searchable container at this exact block, or {@code null}. */
    public PlaceType placeAt(int x, int y, int z) {
        if (y == Metro.FLOOR + 1 && MetroFurniture.marketAt(x, z) != null
                && (regionalMetro || Math.max(Math.abs(x),Math.abs(z)) < 600)) return PlaceType.SUBLEVEL;
        if (valley && ValleySites.outer(x,z) || estuary && Estuary.inside(x, z)) {
            var probe = new ProbeCanvas(x,y,z);
            regional(probe,x,z);
            if (probe.found() != null) return probe.found();
        }
        if (y == SUBLEVEL_Y + 1 && (network.hasChest(x, z)
                || sewers().lockers().stream().anyMatch(c -> c.x() == x && c.z() == z))) return PlaceType.SUBLEVEL;
        for (Placement placement : placementsAt(x, z)) {
            ProbeCanvas probe = new ProbeCanvas(x, y, z);
            Structures.render(placement, probe, this);
            if (probe.found() != null) return probe.found();
            // Both street plans had generic shops before V6. Their shelves keep their original table.
            if (placement.kind() == Kind.SHOP) {
                Structures.renderRevision(placement, probe, this, 5);
                if (probe.found() != null) return probe.found();
            }
        }
        List<Placement> previous = urban(x, z) ? previousUrbanPlots(x, z) : placementsAt(x, z);
        for (var placement : previous) {
            if (!placement.contains(x, z)) continue;
            ProbeCanvas probe = new ProbeCanvas(x, y, z);
            for (int revision = 3; revision > 0; revision--) {
                Structures.renderRevision(placement, probe, this, revision);
                if (probe.found() != null) return probe.found();
            }
        }
        return null;
    }

    /** V1–3 parcels predate the belt road and only exist on the original street grid. */
    List<Placement> previousUrbanPlots(int x, int z) {
        return streets == null && urban(x, z) ? planCell(cellOf(x), cellOf(z), false).placements() : List.of();
    }

    /** One shared chest per house. A second bedroom barrel, a cellar or an apartment never gets a second draw. */
    public boolean houseChest(int x, int y, int z, PlaceType place) {
        if (place != PlaceType.BEDROOM && place != PlaceType.HOUSE) return false;
        var target = new CollectCanvas.Spot(x, y, z);
        if (houseChest(placementsAt(x, z), target, Structures.CURRENT)) return true;
        // V1–3 used smaller parcels and the generic HOUSE table. V2 and V3 share the same chests.
        if (place != PlaceType.HOUSE) return false;
        var previous = previousUrbanPlots(x, z);
        return houseChest(previous, target, 3) || houseChest(previous, target, 1);
    }

    private boolean houseChest(List<Placement> plots, CollectCanvas.Spot target, int revision) {
        for (var p : plots) {
            if (p.kind() != Kind.HOUSE_SMALL && p.kind() != Kind.HOUSE_LARGE
                    && p.kind() != Kind.CABIN && p.kind() != Kind.FARM) continue;
            if (!p.contains(target.x(), target.z())) continue;
            var chests = new CollectCanvas(Material.CHEST);
            Structures.renderRevision(p, chests, this, revision);
            // Authored houses can contain several chests. Use stable plan order, never the order of visits.
            CollectCanvas.Spot first = null;
            for (var entry : chests.found().entrySet()) {
                if (entry.getValue() == PlaceType.BEDROOM) return target.equals(entry.getKey());
                if (first == null && entry.getValue() == PlaceType.HOUSE) first = entry.getKey();
            }
            if (target.equals(first)) return true;
        }
        return false;
    }

    /** Only for already identified loot. An attic, shop or tunnel can share the same supply table. */
    public boolean residentialCellar(int x, int y, int z, PlaceType place, Material material) {
        boolean chest = material == Material.CHEST;
        if (!chest && material != Material.BARREL) return false;
        if (place == PlaceType.HOUSE || place == PlaceType.GARAGE) {
            // SiteService stamped these two containers directly, before houses had a planned basement.
            if (chest != (place == PlaceType.HOUSE)) return false;
            for (var p : placementsAt(x, z)) if (CellarStock.corner(p, x, y, z)) return true;
            for (var p : previousUrbanPlots(x, z)) if (CellarStock.corner(p, x, y, z)) return true;
            return false;
        }
        if (chest ? place != PlaceType.CELLAR && place != PlaceType.SURVIVOR
                : place != PlaceType.STOCKPILE && place != PlaceType.MOTORPOOL
                && place != PlaceType.TRIAGE && place != PlaceType.HARDWARE) return false;
        for (var p : placementsAt(x, z)) {
            boolean pavilion = HomeRepairs.porch(p) && StructureLibrary.bundledHouses();
            if (!pavilion && !RowAttics.supports(p) && !ApartmentCellar.supports(p)) continue;
            if (y != p.floorY() - (pavilion ? 4 : 3)) continue;
            var probe = new ProbeCanvas(x, y, z);
            Structures.render(p, probe, this);
            if (probe.found() == place) return true;
        }
        return false;
    }

    /** Only the container row of an apartment, excluding its façade, roof, street and deeper tunnels. */
    public OptionalInt apartmentLevel(int x, int y, int z) {
        var p = apartmentAt(x, y, z);
        return p == null ? OptionalInt.empty() : OptionalInt.of((y - p.floorY() - 1) / 4);
    }

    /** Supply theme for an identified apartment container. Cellars keep their own tables. */
    public String apartmentStyle(int x, int y, int z) {
        var p = apartmentAt(x, y, z);
        if (p == null || y <= p.floorY() || !ApartmentStyles.supports(p)) return null;
        return ApartmentStyles.style(p.seed()).name().toLowerCase(java.util.Locale.ROOT);
    }

    private Placement apartmentAt(int x, int y, int z) {
        if (!urban(x, z)) return null;
        for (var p : cell(cellOf(x), cellOf(z)).placements()) {
            if (p.kind() != Kind.APARTMENT || x <= p.minX() || x >= p.maxX() || z <= p.minZ() || z >= p.maxZ()) continue;
            int height = y - p.floorY() - 1;
            if (height % 4 == 0 && height >= -4 && height < 4 * Homes.storeys(p.seed()))
                return p;
        }
        return null;
    }

    List<Placement> placementsAt(int x, int z) {
        List<Placement> found = new ArrayList<>();
        if (urban(x, z)) {
            for (Placement placement : cell(cellOf(x), cellOf(z)).placements()) if (placement.contains(x, z)) found.add(placement);
        } else {
            for (int a = Math.floorDiv(x - LAB_SIZE, REGION); a <= Math.floorDiv(x + LAB_SIZE, REGION); a++) {
                for (int b = Math.floorDiv(z - LAB_SIZE, REGION); b <= Math.floorDiv(z + LAB_SIZE, REGION); b++) {
                    for (Placement placement : region(a, b)) if (placement.contains(x, z)) found.add(placement);
                }
            }
        }
        return found;
    }

    /** A searchable container of the plan, in world coordinates. */
    public record ContainerSpot(int x, int y, int z, PlaceType place) {
    }

    /** Searchable containers of the city block (i, j) as the generator leaves them (needs a running server). */
    public List<ContainerSpot> containers(int i, int j) { return containers(i, j, Structures.CURRENT); }
    public List<ContainerSpot> containers(int i,int j,int revision) {
        CollectCanvas canvas = new CollectCanvas();
        var planned = revision >= 4 ? cell(i, j) : planCell(i, j, false);
        for (Placement placement : planned.placements()) Structures.renderRevision(placement, canvas, this, revision);
        List<ContainerSpot> spots = new ArrayList<>();
        canvas.found().forEach((spot, place) -> spots.add(new ContainerSpot(spot.x(), spot.y(), spot.z(), place)));
        if (revision >= 3) {
            var stops = revision >= 11 ? MetroNetwork.stops(this) : revision >= 7 ? MetroNetwork.ORIGINAL : MetroNetwork.M1;
            for (var station : stops) {
                var frame = Metro.frame(null, station);
                for (var machine : MetroFurniture.MACHINES) {
                    if (revision < 8 && machine != MetroFurniture.RARE) continue;
                    var outlet = machine.outlet(frame);
                    if (cellOf(outlet.x()) == i && cellOf(outlet.z()) == j)
                        spots.add(new ContainerSpot(outlet.x(), Metro.FLOOR + 1, outlet.z(), PlaceType.SUBLEVEL));
                }
            }
            for (var chest : network.chests()) {
                if (cellOf(chest.x()) == i && cellOf(chest.z()) == j) spots.add(chest);
            }
        }
        if (revision >= 7) for (var locker : sewers().lockers())
            if (cellOf(locker.x()) == i && cellOf(locker.z()) == j) spots.add(locker);
        return spots;
    }

    /** A place worth knowing: kind id, French label and centre. */
    public record Landmark(String kind, String label, int x, int z) {
    }

    private record LandmarkIndex(List<Landmark> landmarks, List<ExtractionSites.Site> extractionSites,
                                 List<Landmark> destinations) {}
    private volatile LandmarkIndex landmarkIndex;

    List<ExtractionSites.Site> extractionSites() {
        return landmarkIndex().extractionSites();
    }

    /** Pharmacies, hospital, police stations, supermarkets, gas stations, checkpoints and the NEXUS lab. */
    public List<Landmark> landmarks() {
        return landmarkIndex().landmarks();
    }

    /** Public guidance includes shop entrances. Missions and rural generation only use fixed landmarks. */
    public List<Landmark> destinations() {
        return landmarkIndex().destinations();
    }

    private LandmarkIndex landmarkIndex() {
        LandmarkIndex known = landmarkIndex;
        if (known != null) return known;
        List<Landmark> list = new ArrayList<>();
        List<ExtractionSites.Site> sites = new ArrayList<>();
        for (int i = -CITY_CELLS; i <= CITY_CELLS; i++) {
            for (int j = -CITY_CELLS; j <= CITY_CELLS; j++) {
                Kind special = special(i, j);
                if (special == null || special == Kind.PLAZA || special == Kind.PARK) continue;
                for (Placement placement : cell(i, j).placements()) {
                    if (placement.kind() != special) continue;
                    if (special == Kind.HOSPITAL || special == Kind.POLICE) sites.add(Civic.extractionSite(placement));
                    list.add(new Landmark(special.name().toLowerCase(java.util.Locale.ROOT), label(special),
                            (placement.minX() + placement.maxX()) / 2, (placement.minZ() + placement.maxZ()) / 2));
                }
            }
        }
        int edge = CITY_EDGE + 80, far = 1100;
        list.add(new Landmark("checkpoint", label(Kind.CHECKPOINT), CELL / 2, -edge));
        list.add(new Landmark("checkpoint", label(Kind.CHECKPOINT), CELL / 2, edge));
        list.add(new Landmark("checkpoint", label(Kind.CHECKPOINT), edge, CELL / 2));
        list.add(new Landmark("checkpoint", label(Kind.CHECKPOINT), -edge, CELL / 2));
        list.add(new Landmark("gas_station", label(Kind.GAS_STATION), CELL / 2 + 21, -far + 15));
        list.add(new Landmark("gas_station", label(Kind.GAS_STATION), far + 15, CELL / 2 + 21));
        list.add(new Landmark("gas_station", label(Kind.GAS_STATION), CELL / 2 + 21, far + 15));
        list.add(new Landmark("gas_station", label(Kind.GAS_STATION), -far + 15, CELL / 2 + 21));
        list.add(new Landmark("lab", label(Kind.LAB), LAB_X, LAB_Z));
        var fixed = List.copyOf(list);
        if (expandedVenues) {
            venues().entrySet().stream().filter(e -> Venues.ADDITIONS.contains(e.getValue()))
                    .sorted(Map.Entry.comparingByKey(java.util.Comparator.comparingInt(Placement::minX)
                            .thenComparingInt(Placement::minZ))).forEach(entry -> {
                var p = entry.getKey();
                var type = entry.getValue();
                var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                list.add(new Landmark(type.id(), type.label(), f.worldX(p.width() / 2, -1), f.worldZ(p.width() / 2, -1)));
            });
        }
        landmarkIndex = new LandmarkIndex(fixed, List.copyOf(sites), List.copyOf(list));
        return landmarkIndex;
    }

    private static String label(Kind kind) {
        return switch (kind) {
            case PHARMACY -> "Pharmacie";
            case HOSPITAL -> "Hôpital";
            case POLICE -> "Commissariat";
            case FIRE_STATION -> "Caserne de pompiers";
            case SUPERMARKET -> "Supermarché";
            case GAS_STATION -> "Station-service";
            case CHECKPOINT -> "Barrage militaire";
            case LAB -> "Laboratoire NEXUS";
            default -> kind.name();
        };
    }

    /** Map annotations follow the exact plan. Group names are separate from encounter sectors. */
    public List<Landmark> districts() {
        return List.of(new Landmark("finance", "La Bourse · centre financier", -96, 0),
                new Landmark("commercial", "Les Halles · commerces", -96, -144),
                new Landmark("medical", "Saint-Roch · urgences", 144, -144),
                new Landmark("housing", "Les Jardins · banlieue", -336, 96),
                new Landmark("industry", "Les Forges · zone industrielle", 384, -48));
    }

    /** Closest landmark of a kind, or null. */
    public Landmark nearest(String kind, int x, int z) {
        Landmark best = null;
        long bestDistance = Long.MAX_VALUE;
        for (Landmark landmark : landmarks()) {
            if (!landmark.kind().equals(kind)) continue;
            long dx = landmark.x() - x, dz = landmark.z() - z, distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = landmark;
            }
        }
        return best;
    }

    /** Outside every building footprint (streets, yards, parks, squares, fields, ruins): somewhere to stand outdoors. */
    public boolean openGround(int x, int z) {
        for (Placement placement : placementsAt(x, z)) {
            boolean inside = x >= placement.minX() && x <= placement.maxX() && z >= placement.minZ() && z <= placement.maxZ();
            if (!inside) continue;
            switch (placement.kind()) {
                case YARD, PARK, PLAZA, RUIN, FARM, GAS_STATION, CHECKPOINT -> {
                }
                default -> {
                    return false;
                }
            }
        }
        return true;
    }

    public record InteriorSite(String kind,int minX,int minZ,int maxX,int maxZ,int floorY) {
        public boolean underground() { return kind.equals("basement") || kind.equals("gallery") || kind.equals("metro") || kind.equals("sewer"); }
        public boolean atLevel(int feetY) { return feetY > floorY && (!underground() || feetY <= floorY + 2); }
        public String key() { return (kind.equals("metro") ? "metro_" : kind.equals("sewer") ? "sewer_" : underground() ? "sub_" : "") + minX + "_" + minZ; }
        public boolean contains(int x, int z) {
            int margin = underground() ? 0 : 2; // The service network already excludes the surrounding walls.
            return x >= minX + margin && x <= maxX - margin && z >= minZ + margin && z <= maxZ - margin;
        }
        public boolean infested(long seed){return underground() || Math.floorMod(mix(seed,minX,minZ),100)<35;}
    }
    /** Coordinates of the uppermost stair block at street level. Old chunks may have no stairs. */
    public record SublevelEntry(String kind, int x, int z) {}
    public List<SublevelEntry> sublevelEntries() { return network.entries(); }
    public List<InteriorSite> undergroundSites() { return sewers().sites(); }
    public List<SublevelEntry> sewerEntries() { return sewers().entries(); }
    public static boolean sewerCover(Material material) { return material == Manholes.COVER; }

    public boolean inSewer(int x, int y, int z) {
        if (SewerTransfers.contains(x, y, z)) return true;
        if (y < SUBLEVEL_Y || y > SUBLEVEL_Y + 3 || !urban(x, z)) return false;
        for (var s : network.sites()) if (s.kind().equals("gallery") && s.contains(x, z)) return true;
        return sewers().contains(x, z);
    }
    public static boolean sublevelShell(Material floor, Material roof) {
        return (floor == Material.DEEPSLATE_TILES || floor == Material.POLISHED_DEEPSLATE)
                && (roof == Material.DEEPSLATE_BRICKS || roof == Material.SEA_LANTERN);
    }

    /** The Y coordinate is the occupant's feet. Surface queries never discover a room below the street. */
    public InteriorSite interiorAt(int x, int y, int z) {
        if (y > Metro.FLOOR && y <= Metro.FLOOR + 2) return Metro.recess(x, z);
        if (y > SUBLEVEL_Y && y <= SUBLEVEL_Y + 2 && urban(x, z)) {
            for (InteriorSite site : undergroundSites()) if (site.contains(x, z)) return site;
        }
        InteriorSite surface = interiorAt(x, z);
        return surface != null && surface.atLevel(y) ? surface : null;
    }

    private boolean collectStyles(int i, int j, java.util.Set<String> houses, java.util.Set<ApartmentStyles.Style> towers) {
        int count = houses.size() + towers.size();
        for (var p : cell(i, j).placements()) {
            if (ApartmentStyles.supports(p)) towers.add(ApartmentStyles.style(p.seed()));
            if (HomeRepairs.porch(p) && StructureLibrary.bundledHouses())
                houses.add(Pavilions.model(p.seed(), Structures.CURRENT));
        }
        return count != houses.size() + towers.size();
    }

    /** Compare final chunk buffers against the loot plan, including seams and the second decor pass. */
    public String verifyStructures(org.bukkit.World world) {
        String report = StructureLibrary.verify();
        var sample = CityLayout.of(4242, modernStreets());
        int count = 0, doors = 0, houseChests = 0, attics = 0;
        var cellars = java.util.EnumSet.noneOf(ApartmentCellar.Theme.class);
        boolean extra = false;
        // Keep the sewer staircase and hidden barrel fixtures. Add real plots until every style crosses the generator.
        var houses = new java.util.HashSet<String>();
        var towers = java.util.EnumSet.noneOf(ApartmentStyles.Style.class);
        var cells = new ArrayList<int[]>();
        for (int[] c : new int[][]{{3, -3}, {-3, 2}, {-2, -3}, {0, -11}, {-4, -1}, {-3, 0}, {-2, 2}, {-7, 0}, {1, 0}, {-1, 0}}) {
            sample.collectStyles(c[0], c[1], houses, towers);
            cells.add(c);
        }
        int expected = StructureLibrary.bundledHouses() ? 9 : 0;
        outer: for (int i = -CITY_CELLS; i <= CITY_CELLS; i++) for (int j = -CITY_CELLS; j <= CITY_CELLS; j++) {
            if (houses.size() == expected && towers.size() == ApartmentStyles.Style.values().length) break outer;
            if (sample.collectStyles(i, j, houses, towers)) cells.add(new int[]{i, j});
        }
        if (houses.size() != expected || towers.size() != ApartmentStyles.Style.values().length)
            throw new IllegalStateException("Échantillon incomplet des habitations " + houses + " " + towers);
        for (int[] cell : cells) {
            var chunks = new java.util.HashMap<Long, ChunkGenerator.ChunkData>();
            java.util.function.BiFunction<Integer, Integer, ChunkGenerator.ChunkData> chunkAt = (x, z) ->
                    chunks.computeIfAbsent(pack(x >> 4, 0, z >> 4), id -> {
                        var buffer = org.bukkit.Bukkit.createChunkData(world);
                        sample.generate(buffer, x >> 4, z >> 4);
                        return buffer;
                    });
            for (var spot : sample.containers(cell[0], cell[1])) {
                int x = spot.x(), y = spot.y(), z = spot.z();
                var chunk = chunkAt.apply(x, z);
                var material = chunk.getType(x & 15, y, z & 15);
                boolean intact = switch (material) {
                    case CHEST -> !chunk.getType(x & 15, y + 1, z & 15).isOccluding();
                    case DISPENSER, DROPPER, BARREL -> true;
                    default -> false;
                };
                if (!intact || sample.placeAt(x, y, z) != spot.place())
                    throw new IllegalStateException("Réserve écrasée ou incohérente " + spot + " · " + material);
                count++;
            }
            for (var p : sample.cell(cell[0], cell[1]).placements()) {
                boolean house = HomeRepairs.porch(p) && StructureLibrary.bundledHouses();
                if (!house && !HomeInteriors.supports(p)) continue;
                var plan = BuildingUpgrade.reference(p, sample, Structures.CURRENT);
                java.util.function.Function<BlueprintCanvas.Pos, BlockData> read = at -> chunkAt.apply(at.x(), at.z())
                        .getBlockData(at.x() & 15, at.y(), at.z() & 15);
                doors += AccessAudit.verifyHomeDoors(p, plan, read);
                InteriorAudit.verifyFurniture(sample, p, plan, read);
                for (var entry : plan.containers.entrySet()) {
                    var q = entry.getKey();
                    boolean inCellar = sample.residentialCellar(q.x(), q.y(), q.z(), entry.getValue(), read.apply(q).getMaterial());
                    if (inCellar != (q.y() < p.floorY()))
                        throw new IllegalStateException("Étage de réserve incorrect " + q + " dans " + p);
                }
                if (AtticUpgrade.supports(p)) {
                    AccessAudit.verifyAttic(p, plan, read);
                    attics++;
                }
                var selected = plan.containers.entrySet().stream().filter(entry -> {
                    var at = entry.getKey();
                    return sample.houseChest(at.x(), at.y(), at.z(), entry.getValue());
                }).toList();
                boolean home = p.kind() == Kind.HOUSE_SMALL || p.kind() == Kind.HOUSE_LARGE;
                if (selected.size() != (home ? 1 : 0) || home && (selected.getFirst().getValue() != PlaceType.BEDROOM
                        || read.apply(selected.getFirst().getKey()).getMaterial() != Material.CHEST))
                    throw new IllegalStateException("Coffre principal de maison incohérent " + p);
                if (home) houseChests++;
                if (ApartmentCellar.supports(p)) {
                    AccessAudit.verifyApartmentCellar(p, plan, BuildingUpgrade.reference(p, sample, 7), read);
                    cellars.add(ApartmentCellar.theme(p));
                    extra |= ApartmentCellar.extra(p);
                }
            }
        }
        if (cellars.size() != ApartmentCellar.Theme.values().length || !extra)
            throw new IllegalStateException("Échantillon incomplet des caves d’immeubles");
        if (attics == 0) throw new IllegalStateException("Aucun grenier contrôlé");
        return report + ", " + houses.size() + " pavillons, " + towers.size() + " styles d’immeubles, "
                + count + " conteneurs dont " + houseChests + " coffres principaux de maison, " + doors + " portes vérifiées dans les chunks, "
                + attics + " greniers accessibles, "
                + cellars.size() + " variantes de caves d’immeubles et cache supplémentaire, "
                + CityLayout.of(4242, true).verifyStreets(world) + " colonnes de voirie vérifiées";
    }

    /** Exercise both sides of chunk seams, including a roundabout, diagonal roads and an M1 station. */
    private int verifyStreets(World world) {
        int road = 0, monuments = 0, paths = 0;
        for (int[] point : new int[][]{{-216,-168}, {216,-168}, {-216,168}, {216,120}, {-133,-224},
                {-133,-225}, {-71,-76}, {177,73}, {0,Metro.Z}, {-24,72}, {120,-72}, {-312,120}}) {
            var chunk = org.bukkit.Bukkit.createChunkData(world);
            int cx = point[0] >> 4, cz = point[1] >> 4;
            generate(chunk, cx, cz);
            int y = Terrain.CITY_Y;
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                int x = (cx << 4) + dx, z = (cz << 4) + dz;
                var type = streets.at(x, z);
                if (type == StreetPlan.Surface.CENTRE) {
                    if (chunk.getType(dx, y + 1, dz) != Material.POLISHED_GRANITE)
                        throw new IllegalStateException("Îlot absent en " + x + ", " + z);
                    monuments++;
                }
                if (!type.drive() && type != StreetPlan.Surface.PATH) continue;
                if (type.drive()) road++;
                else paths++;
                int noise = (int) (mix(seed, x, z) & 1023);
                if (chunk.getType(dx, y, dz) != StreetFinish.paving(type, noise).getMaterial()
                        || !chunk.getType(dx, y + 1, dz).isAir() || !chunk.getType(dx, y + 2, dz).isAir())
                    throw new IllegalStateException("Voie obstruée ou altérée en " + x + ", " + z + " · " + type);
            }
        }
        if (monuments != 4 || paths == 0 || road == 0) throw new IllegalStateException("Échantillon de voirie incomplet");
        return road + paths;
    }

    /** Check the walk graph and the actual chunk writer, without loading or editing the live city. */
    public String verifyUnderground(org.bukkit.World world) {
        String report = network.verify(this);
        for (var entry : network.entries())
            verifyGenerated(world, entry.x(), Terrain.CITY_Y, entry.z(), Material.DEEPSLATE_TILE_STAIRS);
        for (int step = 0; step < 5; step++) for (int z : new int[]{-10, -9})
            verifyGenerated(world, -142 + step, SUBLEVEL_Y + 1 + step, z, Material.DEEPSLATE_TILE_STAIRS);
        for (var chest : network.chests())
            verifyGenerated(world, chest.x(), chest.y(), chest.z(), Material.CHEST);
        BlueprintCanvas plan = new BlueprintCanvas();
        network.render(plan);
        Metro.render(plan, this);
        SewerWorks.branches(plan);
        SewerTransfers.render(plan);
        SewerTransfers.verify(plan);
        AccessAudit.verifyMetro(plan, network.sites());

        // Compare the joined plan against real, disposable Paper chunk buffers, including every chunk seam.
        record Section(int x, int z) {}
        var sections = new java.util.HashMap<Section, List<BlueprintCanvas.Pos>>();
        for (var at : plan.blocks.keySet()) {
            // Include the entire metro network, its lowered track beds, street stairs and transfers.
            if (at.y() > Metro.FLOOR + 6 && !Metro.entrance(at.x(), at.z()) && !SewerTransfers.footprint(at.x(), at.z())
                    && !(Math.abs(at.x() - Metro.LINK) <= 2 && at.z() >= Metro.LINK_Z - 1 && at.z() <= Metro.Z - 4))
                continue;
            var section = new Section(at.x() >> 4, at.z() >> 4);
            sections.computeIfAbsent(section, ignored -> new ArrayList<>()).add(at);
        }
        for (var section : sections.entrySet()) {
            var chunk = org.bukkit.Bukkit.createChunkData(world);
            generate(chunk, section.getKey().x(), section.getKey().z());
            for (var at : section.getValue()) {
                BlockData expected = plan.blocks.get(at);
                int x = at.x() & 15, z = at.z() & 15;
                if (chunk.getType(x, at.y(), z) != expected.getMaterial()
                        || ((expected instanceof org.bukkit.block.data.Rail || expected instanceof org.bukkit.block.data.type.Stairs
                        || expected.getMaterial() == Material.DISPENSER || expected.getMaterial() == Material.WARPED_WALL_SIGN)
                        && !chunk.getBlockData(x, at.y(), z).equals(expected)))
                    throw new IllegalStateException("Plan du métro différent du chunk généré " + at + " attendu " + expected);
            }
        }
        return report + ", escaliers et coffres générés dans les chunks, M1 · " + Metro.STATIONS.size() + " stations, "
                + Metro.RECESSES.size() + " renfoncements, M2 · " + MetroNetwork.M2.size()
                + " stations, M3 · " + MetroNetwork.M3.size() + ", M4 · " + MetroNetwork.M4.size() + ", M5 · " + MetroNetwork.M5.size()
                + ", " + (MetroNetwork.TRANSFERS.size() + 1) + " correspondances, "
                + (MetroNetwork.STOPS.size() * MetroFurniture.BENCHES.size() * 3) + " places et "
                + (MetroNetwork.STOPS.size() * MetroFurniture.MACHINES.size()) + " distributeurs, entrées sur deux files, voies en contrebas, passages sous les rails, "
                + AccessAudit.verifyCollectors(this, world);
    }

    private void verifyGenerated(org.bukkit.World world, int x, int y, int z, Material expected) {
        var chunk = org.bukkit.Bukkit.createChunkData(world);
        generate(chunk, x >> 4, z >> 4);
        if (chunk.getType(x & 15, y, z & 15) != expected || !chunk.getType(x & 15, y + 1, z & 15).isAir())
            throw new IllegalStateException("Génération incomplète à " + x + ", " + y + ", " + z);
    }
    /** Generated abandoned interiors only: never invent an interior in a player-built house. */
    public InteriorSite interiorAt(int x,int z){
        for(Placement p:placementsAt(x,z)){
            if(!switch(p.kind()){case HOUSE_SMALL,HOUSE_LARGE,FARMHOUSE,APARTMENT,SHOP,SUPERMARKET,PHARMACY,POLICE,FIRE_STATION,HOSPITAL,GARAGE,WAREHOUSE,CABIN,LAB -> true;default -> false;})continue;
            var site=new InteriorSite(p.kind().name().toLowerCase(java.util.Locale.ROOT),p.minX(),p.minZ(),p.maxX(),p.maxZ(),p.floorY());
            if(site.contains(x,z))return site;
        }
        return null;
    }

    /** Walkable ground of a column ignoring roofs: the site floor inside a placement, street level in the city, else {@code terrainTop}. */
    public int floorAt(int x, int z, int terrainTop) {
        for (Placement placement : placementsAt(x, z)) {
            if (x >= placement.minX() && x <= placement.maxX() && z >= placement.minZ() && z <= placement.maxZ()) return placement.floorY();
        }
        return urban(x, z) ? Terrain.CITY_Y : terrainTop;
    }

    /** Bare roadway, excluding street furniture, pavements and the islands of roundabouts. */
    public boolean roadway(int x, int z) {
        if (!urban(x, z)) return countryRoad(x, z);
        return streets == null ? Math.min(roadDistance(x), roadDistance(z)) <= ROAD_HALF : streets.at(x, z).drive();
    }

    /** True when the column belongs to a public street or path, where infected may roam. */
    public boolean isStreet(int x, int z) {
        if (urban(x, z)) return streets == null ? roadDistance(x) <= ROAD_HALF + 2 || roadDistance(z) <= ROAD_HALF + 2
                : streets.at(x, z).street();
        return countryRoad(x, z);
    }

    boolean countryRoad(int x, int z) {
        if (estuary && !graded && Estuary.inside(x,z)) return Estuary.legacyRoad(x,z) <= 3;
        if (graded) return EstuaryRoads.distance(roadCell(x,z)) <= 3;
        if (urban(x, z)) return false;
        if (Math.abs(x - CELL / 2) <= COUNTRY_ROAD_HALF || Math.abs(z - CELL / 2) <= COUNTRY_ROAD_HALF) return true;
        return Math.abs(x - LAB_X) <= COUNTRY_ROAD_HALF && z <= CELL / 2 && z >= LAB_Z + LAB_SIZE / 2;
    }

    // ------------------------------------------------------------------ plan

    Cell cell(int i, int j) {
        return cells.computeIfAbsent(i * 1_000_003L + j, key -> planCell(i, j));
    }

    private Sector sector(int i, int j) {
        int ring = Math.max(Math.abs(i), Math.abs(j));
        if (ring <= 1) return Sector.STARTER;
        if (industrial(i, j)) return Sector.INDUSTRIAL;
        if (Math.abs(i - 3) <= 1 && Math.abs(j + 3) <= 1) return Sector.MEDICAL;
        // Long commercial fingers radiate from the avenues. A seeded transition breaks
        // the square rings without moving the streets used by migrations and M1.
        double distance = Math.hypot(i, j) + ((mix(seed, i, j) >>> 56) / 255.0 - .5) * 1.65;
        if (distance <= 5.2 || (Math.abs(j) <= 1 && Math.abs(i) < 7)) return Sector.DOWNTOWN;
        if (distance <= 10.7) return Sector.RESIDENTIAL;
        return Sector.OUTSKIRTS;
    }

    private Sector previousSector(int i, int j) {
        int ring = Math.max(Math.abs(i), Math.abs(j));
        if (ring <= 1 || industrial(i, j) || Math.abs(i - 3) <= 1 && Math.abs(j + 3) <= 1) return sector(i, j);
        if (ring <= 5) return Sector.DOWNTOWN;
        return ring <= 10 ? Sector.RESIDENTIAL : Sector.OUTSKIRTS;
    }

    private static boolean industrial(int i, int j) {
        return i >= 6 && i <= 11 && j >= -4 && j <= 3;
    }

    private Kind special(int i, int j) {
        if (i == 0 && j == 0) return Kind.PLAZA;
        if (i == 3 && j == -3) return Kind.HOSPITAL;
        if ((i == -4 && j == -1) || (i == 7 && j == 2)) return Kind.FIRE_STATION;
        if ((i == -3 && j == 2) || (i == 6 && j == 6)) return Kind.POLICE;
        if ((i == -2 && j == -3) || (i == 4 && j == 4) || (i == -7 && j == 6) || (i == 8 && j == -7)) return Kind.SUPERMARKET;
        if ((i == 2 && j == 1) || (i == -6 && j == -5) || (i == 7 && j == 5) || (i == -4 && j == 8) || (i == 2 && j == -9))
            return Kind.PHARMACY;
        if ((i == 0 && j == -11) || (i == 11 && j == 0) || (i == -11 && j == 0) || (i == 0 && j == 11)) return Kind.GAS_STATION;
        if ((i == -1 && j == 1) || (i == 5 && j == -6) || (i == -8 && j == -8)) return Kind.PARK;
        return null;
    }

    private Cell planCell(int i, int j) {
        Cell original = planCell(i, j, true);
        if (streets == null || special(i, j) != null || (i == -3 && j == 0)) return original;
        // The garden and its house form one plot. A curved avenue reserves both before any blocks are drawn.
        var kept = new ArrayList<Placement>();
        var plots = original.placements();
        for (int k = 0; k < plots.size(); k++) {
            Placement plot = plots.get(k);
            if (streets.intersects(plot)) {
                if (plot.kind() == Kind.YARD) k++;
                continue;
            }
            kept.add(plot);
        }
        if (kept.size() == plots.size()) return original;
        return new Cell(Ground.GRASS, original.sector(), List.copyOf(kept));
    }

    /** Renovations may compare revisions only on the same plot, including its type and orientation. */
    boolean unchangedPlot(Placement p) {
        return !urban(p.minX(), p.minZ())
                || planCell(cellOf(p.minX()), cellOf(p.minZ()), false).placements().contains(p);
    }

    // Replay the old parcel sizes for unopened containers in worlds generated before the modular city.
    private Cell planCell(int i, int j, boolean modular) {
        Random r = new Random(mix(seed, i, j));
        int cx = i * CELL, cz = j * CELL;
        int minX = cx - 18, minZ = cz - 18;
        Sector sector = modular ? sector(i, j) : previousSector(i, j);
        List<Placement> list = new ArrayList<>();
        Kind special = special(i, j);
        int y = Terrain.CITY_Y;
        if (!modular && special == Kind.FIRE_STATION) special = null;
        if (special != null) {
            switch (special) {
                case PLAZA -> list.add(new Placement(Kind.PLAZA, minX, minZ, 37, 37, BlockFace.NORTH, r.nextLong(), y));
                case HOSPITAL -> list.add(new Placement(Kind.HOSPITAL, minX + 2, minZ + 4, 33, 29, BlockFace.WEST, r.nextLong(), y));
                case FIRE_STATION -> list.add(centered(Kind.FIRE_STATION, cx, cz, 29, 25, face(r), r, y));
                case POLICE -> list.add(centered(Kind.POLICE, cx, cz, 21, 17, face(r), r, y));
                case SUPERMARKET -> list.add(centered(Kind.SUPERMARKET, cx, cz, 31, 25, face(r), r, y));
                case PHARMACY -> {
                    shopRow(list, r, cx, cz, y, sector);
                    list.removeFirst();
                    list.addFirst(new Placement(Kind.PHARMACY, minX, minZ, 12, 15, BlockFace.NORTH, r.nextLong(), y));
                }
                case GAS_STATION -> list.add(new Placement(Kind.GAS_STATION, minX + 1, minZ + 1, 35, 35, gasFront(i, j), r.nextLong(), y));
                case PARK -> list.add(new Placement(Kind.PARK, minX, minZ, 37, 37, BlockFace.NORTH, r.nextLong(), y));
                default -> {
                }
            }
            Ground ground = switch (special) {
                case PLAZA -> Ground.PLAZA;
                case PARK -> Ground.GRASS;
                case GAS_STATION, SUPERMARKET, POLICE -> Ground.PAVED;
                default -> Ground.PAVED;
            };
            return new Cell(ground, sector, List.copyOf(list));
        }
        int roll = r.nextInt(100);
        Ground ground;
        switch (sector) {
            case INDUSTRIAL -> {
                ground = Ground.GRAVEL;
                if (roll < 55) list.add(centered(Kind.WAREHOUSE, cx, cz, 33, 25, face(r), r, y));
                else if (roll < 85) garages(list, r, cx, cz, y);
                else ruins(list, r, cx, cz, y);
            }
            case DOWNTOWN, MEDICAL -> {
                ground = Ground.PAVED;
                boolean financial = modular && sector == Sector.DOWNTOWN && i <= -2 && Math.abs(j) <= 2;
                if (modular && i == -3 && j == 0) {
                    // This entrance must align with the west sewer, regardless of the seed.
                    apartments(list, r, cx, cz, y);
                    var corner = list.get(1);
                    list.set(1, new Placement(Kind.APARTMENT, cx + 2, cz - 17, 15, 15, BlockFace.NORTH, corner.seed(), y));
                } else if (roll < (financial ? 80 : 40)) apartments(list, r, cx, cz, y);
                else if (roll < 82) shopRow(list, r, cx, cz, y, sector);
                else if (roll < 90) list.add(new Placement(Kind.PARK, minX, minZ, 37, 37, BlockFace.NORTH, r.nextLong(), y));
                else ruins(list, r, cx, cz, y);
            }
            case STARTER -> {
                ground = Ground.GRASS;
                if (roll < 70) houses(list, r, cx, cz, y, 0, modular);
                else {
                    ground = Ground.PAVED;
                    shopRow(list, r, cx, cz, y, sector);
                }
            }
            case OUTSKIRTS -> {
                int fields = modular ? Math.clamp((int) ((Math.hypot(i, j) - 10) * 22), 18, 98) : 25;
                ground = roll < fields ? Ground.FIELD : Ground.GRASS;
                if (roll >= fields) houses(list, r, cx, cz, y, 45, modular);
            }
            default -> {
                ground = Ground.GRASS;
                if (roll < 72) houses(list, r, cx, cz, y, 8, modular);
                else if (roll < 84) shopRow(list, r, cx, cz, y, sector);
                else if (roll < 90) list.add(new Placement(Kind.PARK, minX, minZ, 37, 37, BlockFace.NORTH, r.nextLong(), y));
                else ruins(list, r, cx, cz, y);
            }
        }
        return new Cell(ground, sector, List.copyOf(list));
    }

    private static BlockFace gasFront(int i, int j) {
        if (i == 0) return BlockFace.EAST;
        return BlockFace.SOUTH;
    }

    private static BlockFace face(Random r) {
        return switch (r.nextInt(4)) {
            case 0 -> BlockFace.NORTH;
            case 1 -> BlockFace.EAST;
            case 2 -> BlockFace.SOUTH;
            default -> BlockFace.WEST;
        };
    }

    private static Placement centered(Kind kind, int cx, int cz, int width, int depth, BlockFace front, Random r, int y) {
        int sx = Frame.spanX(width, depth, front), sz = Frame.spanZ(width, depth, front);
        return new Placement(kind, cx - sx / 2, cz - sz / 2, width, depth, front, r.nextLong(), y);
    }

    /** Four parcels of 18 x 18; each house faces one of its two streets. */
    private static void houses(List<Placement> list, Random r, int cx, int cz, int y, int emptyPercent, boolean modular) {
        int[][] parcels = {{cx - 18, cz - 18, 0}, {cx + 1, cz - 18, 1}, {cx - 18, cz + 1, 2}, {cx + 1, cz + 1, 3}};
        for (int[] parcel : parcels) {
            long s = r.nextLong();
            int roll = r.nextInt(100);
            boolean large = r.nextInt(100) < 35;
            int w = large ? 9 + r.nextInt(3) : 7 + r.nextInt(3);
            int d = large ? 9 + r.nextInt(3) : 8 + r.nextInt(3);
            int corner = parcel[2];
            boolean northSouth = r.nextBoolean();
            BlockFace front = northSouth ? (corner < 2 ? BlockFace.NORTH : BlockFace.SOUTH) : (corner % 2 == 0 ? BlockFace.WEST : BlockFace.EAST);
            if (roll < emptyPercent) continue;
            list.add(new Placement(Kind.YARD, parcel[0], parcel[1], 18, 18, front, s, y));
            Kind kind = roll < emptyPercent + 6 ? Kind.RUIN : roll < emptyPercent + 10 ? Kind.GARAGE : large ? Kind.HOUSE_LARGE : Kind.HOUSE_SMALL;
            if (kind == Kind.GARAGE) {
                w = 12;
                d = 13;
            }
            int setback = 3 + r.nextInt(2);
            if (modular && (kind == Kind.HOUSE_SMALL || kind == Kind.HOUSE_LARGE)) {
                w = 15;
                d = 14;
                setback = 2;
            }
            int sx = Frame.spanX(w, d, front), sz = Frame.spanZ(w, d, front);
            int x = switch (front) {
                case WEST -> parcel[0] + setback;
                case EAST -> parcel[0] + 18 - setback - sx;
                default -> parcel[0] + (18 - sx) / 2;
            };
            int z = switch (front) {
                case NORTH -> parcel[1] + setback;
                case SOUTH -> parcel[1] + 18 - setback - sz;
                default -> parcel[1] + (18 - sz) / 2;
            };
            list.add(new Placement(kind, x, z, w, d, front, r.nextLong(), y));
        }
    }

    /** Two rows of three narrow buildings on the sidewalk line, back to back with an alley. */
    private static void shopRow(List<Placement> list, Random r, int cx, int cz, int y, Sector sector) {
        int[] xs = {cx - 18, cx - 6, cx + 6};
        int[] ws = {12, 12, 13};
        for (int row = 0; row < 2; row++) {
            BlockFace front = row == 0 ? BlockFace.NORTH : BlockFace.SOUTH;
            for (int k = 0; k < 3; k++) {
                int roll = r.nextInt(100);
                long s = r.nextLong();
                int depth = 15 + r.nextInt(2);
                Kind kind = roll < 46 ? Kind.SHOP : roll < 66 ? Kind.HOUSE_LARGE : roll < 80 ? Kind.GARAGE
                        : roll < 90 ? Kind.RUIN : sector == Sector.DOWNTOWN ? Kind.SHOP : Kind.HOUSE_SMALL;
                int z = row == 0 ? cz - 18 : cz + 18 - depth + 1;
                list.add(new Placement(kind, xs[k], z, ws[k], depth, front, s, y));
            }
        }
    }

    private static void apartments(List<Placement> list, Random r, int cx, int cz, int y) {
        int[][] parcels = {{cx - 18, cz - 18, 0}, {cx + 1, cz - 18, 1}, {cx - 18, cz + 1, 2}, {cx + 1, cz + 1, 3}};
        for (int[] parcel : parcels) {
            int corner = parcel[2];
            BlockFace front = r.nextBoolean() ? (corner < 2 ? BlockFace.NORTH : BlockFace.SOUTH) : (corner % 2 == 0 ? BlockFace.WEST : BlockFace.EAST);
            int roll = r.nextInt(100);
            long s = r.nextLong();
            Kind kind = roll < 82 ? Kind.APARTMENT : roll < 92 ? Kind.SHOP : Kind.RUIN;
            int size = kind == Kind.APARTMENT ? 15 : 12;
            int offset = (18 - size) / 2;
            int x = front == BlockFace.WEST ? parcel[0] + 1 : front == BlockFace.EAST ? parcel[0] + 17 - size : parcel[0] + offset;
            int z = front == BlockFace.NORTH ? parcel[1] + 1 : front == BlockFace.SOUTH ? parcel[1] + 17 - size : parcel[1] + offset;
            list.add(new Placement(kind, x, z, size, size, front, s, y));
        }
    }

    private static void garages(List<Placement> list, Random r, int cx, int cz, int y) {
        list.add(new Placement(Kind.GARAGE, cx - 18, cz - 18, 13, 14, BlockFace.NORTH, r.nextLong(), y));
        list.add(new Placement(Kind.GARAGE, cx + 5, cz - 18, 13, 14, BlockFace.NORTH, r.nextLong(), y));
        list.add(new Placement(Kind.WAREHOUSE, cx - 16, cz + 2, 31, 15, BlockFace.SOUTH, r.nextLong(), y));
    }

    private static void ruins(List<Placement> list, Random r, int cx, int cz, int y) {
        int[][] parcels = {{cx - 16, cz - 16}, {cx + 3, cz - 16}, {cx - 16, cz + 3}, {cx + 3, cz + 3}};
        for (int[] parcel : parcels) {
            long s = r.nextLong();
            if (r.nextInt(100) < 25) continue;
            list.add(new Placement(Kind.RUIN, parcel[0], parcel[1], 13, 13, face(r), s, y));
        }
    }

    List<Placement> region(int a, int b) {
        return regions.computeIfAbsent(a * 1_000_003L + b, key -> planRegion(a, b));
    }

    private List<Placement> planRegion(int a, int b) {
        List<Placement> list = new ArrayList<>();
        int x0 = a * REGION, z0 = b * REGION;
        Random r = new Random(mix(seed ^ 0x51ED270B27L, a, b));
        addFixed(list, x0, z0);
        if (valley) return List.copyOf(list);
        if (estuary && Math.max(Math.abs(x0 + REGION / 2), Math.abs(z0 + REGION / 2)) <= Estuary.EDGE + REGION / 2)
            return List.copyOf(list);
        int far = CITY_EDGE + Terrain.BLEND + 24;
        boolean nearCity = Math.max(Math.abs(x0 + REGION / 2), Math.abs(z0 + REGION / 2)) < far + REGION / 2;
        int roll = r.nextInt(100);
        if (nearCity || roll >= 62) return List.copyOf(list);
        boolean farm = roll < 34;
        int size = farm ? 44 : 11;
        int x = x0 + 24 + r.nextInt(REGION - 48 - size);
        int z = z0 + 24 + r.nextInt(REGION - 48 - size);
        if (Math.max(Math.abs(x), Math.abs(z)) < far || touchesRoad(x, z, size, size) || touchesLab(x, z, size)) return List.copyOf(list);
        int pad = pad(x, z, size);
        list.add(new Placement(farm ? Kind.FARM : Kind.CABIN, x, z, size, size, face(r), r.nextLong(), pad));
        return List.copyOf(list);
    }

    private void addFixed(List<Placement> list, int x0, int z0) {
        int edge = CITY_EDGE + 80;
        int[][] checkpoints = {{CELL / 2 - 10, -edge - 10, 0}, {CELL / 2 - 10, edge - 10, 2}, {edge - 10, CELL / 2 - 10, 1}, {-edge - 10, CELL / 2 - 10, 3}};
        for (int[] spot : checkpoints) {
            if (inRegion(spot[0] + 10, spot[1] + 10, x0, z0)) {
                BlockFace front = switch (spot[2]) {
                    case 0 -> BlockFace.NORTH;
                    case 1 -> BlockFace.EAST;
                    case 2 -> BlockFace.SOUTH;
                    default -> BlockFace.WEST;
                };
                list.add(new Placement(Kind.CHECKPOINT, spot[0], spot[1], 21, 21, front, mix(seed, spot[0], spot[1]), pad(spot[0], spot[1], 21)));
            }
        }
        int far = 1100;
        int[][] stations = {{CELL / 2 + 6, -far, 3}, {far, CELL / 2 + 6, 0}, {CELL / 2 + 6, far, 3}, {-far, CELL / 2 + 6, 0}};
        for (int[] spot : stations) {
            if (inRegion(spot[0] + 15, spot[1] + 15, x0, z0)) {
                BlockFace front = spot[2] == 3 ? BlockFace.WEST : BlockFace.NORTH;
                list.add(new Placement(Kind.GAS_STATION, spot[0], spot[1], 31, 31, front, mix(seed, spot[0], spot[1]), pad(spot[0], spot[1], 31)));
            }
        }
        int labMinX = LAB_X - LAB_SIZE / 2, labMinZ = LAB_Z - LAB_SIZE / 2;
        if (inRegion(LAB_X, LAB_Z, x0, z0))
            list.add(new Placement(Kind.LAB, labMinX, labMinZ, LAB_SIZE, LAB_SIZE, BlockFace.SOUTH, mix(seed, LAB_X, LAB_Z), pad(labMinX, labMinZ, LAB_SIZE)));
    }

    private static boolean inRegion(int x, int z, int x0, int z0) {
        return x >= x0 && x < x0 + REGION && z >= z0 && z < z0 + REGION;
    }

    private boolean touchesRoad(int x, int z, int sx, int sz) {
        int margin = COUNTRY_ROAD_HALF + 4;
        int road = CELL / 2;
        if (x - margin <= road && x + sx + margin >= road) return true;
        if (z - margin <= road && z + sz + margin >= road) return true;
        return x - margin <= LAB_X && x + sx + margin >= LAB_X && z + sz >= LAB_Z && z <= road;
    }

    private static boolean touchesLab(int x, int z, int size) {
        int labMinX = LAB_X - LAB_SIZE / 2 - 30, labMinZ = LAB_Z - LAB_SIZE / 2 - 30;
        return x + size >= labMinX && x <= labMinX + LAB_SIZE + 60 && z + size >= labMinZ && z <= labMinZ + LAB_SIZE + 60;
    }

    /** Floor level of a countryside site: median-ish terrain height, never below water. */
    int pad(int x, int z, int size) {
        int[] samples = {
                terrain.height(x, z), terrain.height(x + size, z), terrain.height(x, z + size),
                terrain.height(x + size, z + size), terrain.height(x + size / 2, z + size / 2)};
        java.util.Arrays.sort(samples);
        return Math.max(samples[2], Terrain.WATER_Y + 1);
    }

    // ------------------------------------------------------------------ chunk generation

    /** A parked car of the plan: 4 x 2 footprint from (minX, minZ), standing at {@code y}. */
    public record GarageBay(double x, int y, double z, float yaw, long seed) {}

    /** Only bikes fit while leaving a walkable aisle to the inside shutter button. */
    public List<GarageBay> garageBays(org.duckcatmine.apocalypse.DuckCatApocalypse plugin, World world, int cx, int cz) {
        List<GarageBay> result = new ArrayList<>();
        int x0 = cx << 4, z0 = cz << 4;
        for (int i = cellOf(x0); i <= cellOf(x0+15); i++) for (int j = cellOf(z0); j <= cellOf(z0+15); j++) {
            if (Math.max(Math.abs(i), Math.abs(j)) > CITY_CELLS) continue;
            for (var p : cell(i,j).placements()) {
                if (!HomeRepairs.porch(p) || Math.floorMod(p.seed() >>> 18, 3) != 0) continue;
                var garage = StructureLibrary.garage(p.seed());
                if (garage == null) continue;
                var frame = new Frame(null,p.minX(),p.minZ(),p.width(),p.depth(),p.front());
                int u = garage.mirrored() ? 3 : 11, v = garage.front()+3;
                int x = frame.worldX(u,v), z = frame.worldZ(u,v);
                if ((x >> 4) != cx || (z >> 4) != cz || !HomeRepairs.loaded(p, world::isChunkLoaded) || HomeRepairs.protectedBuilding(plugin,world,p)) continue;
                boolean free = true;
                for (int k = -3; k <= 1 && free; k++) {
                    int bx = frame.worldX(u,v+k), bz = frame.worldZ(u,v+k);
                    if (!world.isChunkLoaded(bx >> 4,bz >> 4)) { free = false; break; }
                    var floor = world.getBlockAt(bx,p.floorY(),bz);
                    if (!floor.isSolid() || !HomeRepairs.untouched(plugin,floor)) free = false;
                    for (int dy = 1; dy <= 2; dy++) {
                        var b = floor.getRelative(0,dy,0);
                        if (!HomeRepairs.untouched(plugin,b) || (k == -3 ? b.getType() != Material.IRON_BLOCK : !b.isEmpty()))
                            free = false;
                    }
                }
                if (free) result.add(new GarageBay(x+.5,p.floorY()+1,z+.5,
                        (float)Math.toDegrees(Math.atan2(-p.front().getModX(),p.front().getModZ())),p.seed()));
            }
        }
        return result;
    }

    public record VehicleSpot(int minX, int y, int minZ, boolean alongX, long seed) {
        public double centerX() {
            return minX + (alongX ? 2.0 : 1.0);
        }

        public double centerZ() {
            return minZ + (alongX ? 1.0 : 2.0);
        }
    }

    /** Cars whose centre lies in the chunk, replayed from the plan exactly where older chunks drew them in blocks. */
    public List<VehicleSpot> vehicles(int chunkX, int chunkZ) {
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        List<VehicleSpot> spots = new ArrayList<>();
        Canvas canvas = new Canvas() {
            @Override
            public void set(int x, int y, int z, BlockData data) {
            }

            @Override
            public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockData data) {
            }

            @Override
            public void container(int x, int y, int z, BlockData data, PlaceType place) {
            }

            @Override
            public void vehicle(int x, int y, int z, boolean alongX, long seed) {
                VehicleSpot spot = new VehicleSpot(x, y, z, alongX, seed);
                if (((int) Math.floor(spot.centerX()) >> 4) == chunkX && ((int) Math.floor(spot.centerZ()) >> 4) == chunkZ
                        && !spots.contains(spot)) spots.add(spot);
            }
        };
        replay(chunkX, chunkZ, canvas);
        return spots;
    }

    /** Draws every structure that touches the chunk on a canvas, without placing anything in the world. */
    private void replay(int chunkX, int chunkZ, Canvas canvas) {
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        regional(canvas,x0,z0);
        int ci1 = cellOf(x0), ci2 = cellOf(x0 + 15), cj1 = cellOf(z0), cj2 = cellOf(z0 + 15);
        for (int i = ci1; i <= ci2; i++) {
            for (int j = cj1; j <= cj2; j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) > CITY_CELLS) continue;
                for (Placement placement : cell(i, j).placements()) {
                    if (touches(x0, z0, placement.minX() - 1, placement.minZ() - 1, placement.maxX() + 1, placement.maxZ() + 1))
                        Structures.render(placement, canvas, this);
                }
            }
        }
        if (Math.max(Math.abs(x0), Math.abs(z0)) <= CITY_EDGE + CELL) Streets.furnish(canvas, this, x0, z0);
        int ra1 = Math.floorDiv(x0 - LAB_SIZE, REGION), ra2 = Math.floorDiv(x0 + 15 + LAB_SIZE, REGION);
        int rb1 = Math.floorDiv(z0 - LAB_SIZE, REGION), rb2 = Math.floorDiv(z0 + 15 + LAB_SIZE, REGION);
        for (int a = ra1; a <= ra2; a++) {
            for (int b = rb1; b <= rb2; b++) {
                for (Placement placement : region(a, b)) {
                    if (touches(x0, z0, placement.minX() - 8, placement.minZ() - 8, placement.maxX() + 8, placement.maxZ() + 8))
                        Structures.render(placement, canvas, this);
                }
            }
        }
    }

    /** Pump columns of the gas stations in this chunk, as {x, y, z} of the iron block under an andesite wall. */
    public List<int[]> pumps(int chunkX, int chunkZ) {
        List<int[]> found = new ArrayList<>();
        java.util.Set<Long> irons = new java.util.HashSet<>();
        Canvas canvas = new Canvas() {
            @Override
            public void set(int x, int y, int z, BlockData data) {
                if (data.getMaterial() == org.bukkit.Material.IRON_BLOCK) irons.add(pack(x, y, z));
                else if (data.getMaterial() == org.bukkit.Material.ANDESITE_WALL && irons.contains(pack(x, y - 1, z))
                        && (x >> 4) == chunkX && (z >> 4) == chunkZ) found.add(new int[] {x, y - 1, z});
            }

            @Override
            public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockData data) {
            }

            @Override
            public void container(int x, int y, int z, BlockData data, PlaceType place) {
            }

            @Override
            public void vehicle(int x, int y, int z, boolean alongX, long seed) {
            }
        };
        replay(chunkX, chunkZ, canvas);
        return found;
    }

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    private static boolean touches(int x0, int z0, int x1, int z1, int x2, int z2) {
        return Math.max(x1, x2) >= x0 && Math.min(x1, x2) <= x0 + 15 && Math.max(z1, z2) >= z0 && Math.min(z1, z2) <= z0 + 15;
    }
    public void generate(ChunkGenerator.ChunkData data, int chunkX, int chunkZ) {
        ChunkCanvas canvas = new ChunkCanvas(data, chunkX, chunkZ);
        int x0 = chunkX << 4, z0 = chunkZ << 4, min = data.getMinHeight();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                int h = terrain.height(x, z);
                data.setBlock(dx, min, dz, B.BEDROCK);
                data.setRegion(dx, min + 1, dz, dx + 1, Math.min(0, h - 3), dz + 1, B.DEEPSLATE);
                if (h - 3 > 0) data.setRegion(dx, Math.max(0, min + 1), dz, dx + 1, h - 3, dz + 1, B.STONE);
                data.setRegion(dx, h - 3, dz, dx + 1, h, dz + 1, B.DIRT);
                surface(data, dx, dz, x, z, h);
            }
        }
        regional(canvas,x0,z0);
        int ci1 = cellOf(x0), ci2 = cellOf(x0 + 15), cj1 = cellOf(z0), cj2 = cellOf(z0 + 15);
        for (int i = ci1; i <= ci2; i++) {
            for (int j = cj1; j <= cj2; j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) > CITY_CELLS) continue;
                for (Placement placement : cell(i, j).placements()) {
                    if (canvas.touches(placement.minX() - 1, placement.minZ() - 1, placement.maxX() + 1, placement.maxZ() + 1)) {
                        if (!Structures.renderRevision(placement, canvas, this, Structures.CURRENT))
                            UrbanDetails.decorate(placement, canvas);
                        if (harbour) LivingRooms.centre(canvas,placement);
                    } else if(canvas.touches(placement.minX()-AccessKit.MARGIN,placement.minZ()-AccessKit.MARGIN,placement.maxX()+AccessKit.MARGIN,placement.maxZ()+AccessKit.MARGIN))
                        AccessKit.approach(placement,canvas,this);
                    if (placement.kind() == Kind.POLICE) Civic.markForecourt(placement, canvas);
                }
                RoofRoutes.render(cell(i, j), canvas);
            }
        }
        if (Math.max(Math.abs(x0), Math.abs(z0)) <= CITY_EDGE + CELL) Streets.furnish(canvas, this, x0, z0);
        // Generation only. Replaying a plan for vehicles, pumps or renovations must not open old streets.
        network.render(canvas);
        Metro.render(canvas, this);
        if (canvas.touches(-560, -560, 560, 560)) sewers().render(canvas);
        int ra1 = Math.floorDiv(x0 - LAB_SIZE, REGION), ra2 = Math.floorDiv(x0 + 15 + LAB_SIZE, REGION);
        int rb1 = Math.floorDiv(z0 - LAB_SIZE, REGION), rb2 = Math.floorDiv(z0 + 15 + LAB_SIZE, REGION);
        for (int a = ra1; a <= ra2; a++) {
            for (int b = rb1; b <= rb2; b++) {
                for (Placement placement : region(a, b)) {
                    int margin = 8;
                    if (canvas.touches(placement.minX() - margin, placement.minZ() - margin, placement.maxX() + margin, placement.maxZ() + margin)) {
                        Structures.render(placement, canvas, this);
                        // Generation only. Loot probes, renovations and existing chunks keep the original plan.
                        RuralDetails.decorate(placement, canvas);
                    }
                }
            }
        }
    }

    private void surface(ChunkGenerator.ChunkData data, int dx, int dz, int x, int z, int h) {
        long hash = mix(seed, x, z);
        int noise = (int) (hash & 1023);
        if (urban(x, z)) {
            data.setBlock(dx, h, dz, urbanSurface(x, z, noise));
            return;
        }
        if (graded && roadCell(x,z) != 0) {
            Estuary.pave(data,dx,dz,x,z,noise,roadCell(x,z),h,valley);
            return;
        }
        if (valley && ValleySites.outer(x,z)) {
            if (h<62) {
                data.setBlock(dx,h,dz,noise<460 ? B.GRAVEL : B.SAND);
                data.setRegion(dx,h+1,dz,dx+1,63,dz+1,B.WATER);
            } else {
                if(ValleyRoads.PLAN.sites.path(x,z)) {
                    data.setBlock(dx,h,dz,B.of(noise<140 ? Material.GRAVEL : Material.ANDESITE));
                    return;
                }
                boolean frost=Valley.snow(x,z), dry=Valley.dry(x,z);
                data.setBlock(dx,h,dz,B.of(h<=63 ? Material.SAND : frost ? Material.SNOW_BLOCK
                        : dry ? Material.RED_SAND : h>135 && noise<350 ? Material.ANDESITE : Material.GRASS_BLOCK));
                if (noise<185 && h>63 && !ValleyRoads.PLAN.sites.reserved(x,z))
                    data.setBlock(dx,h+1,dz,B.of(frost ? Material.SNOW : dry ? Material.DEAD_BUSH :
                            noise<12 ? Material.FERN : Material.SHORT_GRASS));
            }
            return;
        }
        if (estuary && Estuary.inside(x,z)) {
            if (graded) Estuary.surface(data,dx,dz,x,z,h,noise);
            else Estuary.legacySurface(data,dx,dz,x,z,h,noise);
            return;
        }
        if (countryRoad(x, z)) {
            if (h <= Terrain.WATER_Y) {
                data.setRegion(dx, h + 1, dz, dx + 1, Terrain.WATER_Y + 1, dz + 1, B.WATER);
                data.setBlock(dx, Terrain.WATER_Y + 1, dz, B.of(Material.SPRUCE_PLANKS));
            } else {
                Material material = noise < 520 ? Material.DIRT_PATH : noise < 820 ? Material.GRAVEL : noise < 960 ? Material.COARSE_DIRT : Material.COBBLESTONE;
                data.setBlock(dx, h, dz, B.of(material));
            }
            return;
        }
        if (h <= Terrain.WATER_Y) {
            data.setBlock(dx, h, dz, noise < 600 ? B.SAND : noise < 900 ? B.GRAVEL : B.of(Material.CLAY));
            data.setRegion(dx, h + 1, dz, dx + 1, Terrain.WATER_Y + 1, dz + 1, B.WATER);
            return;
        }
        data.setBlock(dx, h, dz, h <= Terrain.WATER_Y + 1 && noise < 700 ? B.SAND : B.GRASS);
        if (noise < 90) data.setBlock(dx, h + 1, dz, B.of(Material.SHORT_GRASS));
        else if (noise < 100) data.setBlock(dx, h + 1, dz, B.of(noise < 95 ? Material.DANDELION : Material.POPPY));
    }

    /** Baseline for urban entrance approaches; property rendering then supplies fences and plants. */
    BlockData approachTerrain(int x,int y,int z) {
        if(!urban(x,z)) return null;
        if(y>Terrain.CITY_Y) return B.AIR;
        if(y<Terrain.CITY_Y) return B.DIRT;
        return urbanSurface(x, z, (int) (mix(seed, x, z) & 1023));
    }

    private BlockData urbanSurface(int x, int z, int noise) {
        if (streets != null) {
            var surface = StreetFinish.paving(streets.at(x, z), noise);
            return surface != null ? surface : lot(cell(cellOf(x), cellOf(z)).ground(), noise);
        }
        int rx=roadDistance(x),rz=roadDistance(z);
        if(rx<=ROAD_HALF || rz<=ROAD_HALF) return Streets.road(x,z,rx,rz,noise);
        if(rx<=ROAD_HALF+2 || rz<=ROAD_HALF+2) return Streets.sidewalk(noise);
        return lot(cell(cellOf(x),cellOf(z)).ground(),noise);
    }

    private static BlockData lot(Ground ground, int noise) {
        return switch (ground) {
            case PAVED -> B.of(noise < 700 ? Material.STONE_BRICKS : noise < 900 ? Material.CRACKED_STONE_BRICKS : Material.MOSSY_STONE_BRICKS);
            case PLAZA -> B.of(noise < 800 ? Material.POLISHED_ANDESITE : Material.ANDESITE);
            case GRAVEL -> B.of(noise < 500 ? Material.GRAVEL : noise < 850 ? Material.COARSE_DIRT : Material.ANDESITE);
            case FIELD -> B.of(noise < 900 ? Material.COARSE_DIRT : Material.GRASS_BLOCK);
            default -> B.of(noise < 960 ? Material.GRASS_BLOCK : Material.COARSE_DIRT);
        };
    }

    long seed() {
        return seed;
    }
}
