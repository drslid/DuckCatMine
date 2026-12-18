package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class CityLayoutTest {
    private static final long SEED = 4242L;

    @Test void ninePavilionsAndNineTowersReachBothStreetPlansWithoutChangingTheOriginalFootprints() {
        var oldest = List.of("heath", "hill", "lockdown", "orchard");
        for (long seed : new long[]{0, -393, SEED, Long.MIN_VALUE}) for (boolean modern : List.of(false, true)) {
            var city = CityLayout.of(seed, modern);
            var houses = new HashSet<String>();
            var towers = new HashSet<ApartmentStyles.Style>();
            int n = CityLayout.CITY_CELLS;
            for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                for (var p : city.cell(i, j).placements()) {
                    if (ApartmentStyles.supports(p)) towers.add(ApartmentStyles.style(p.seed()));
                    if (!HomeRepairs.porch(p)) continue;
                    String original = oldest.get(Math.floorMod(p.seed(), 4));
                    assertEquals(original, Pavilions.model(p.seed(), 9));
                    assertEquals(original, Pavilions.model(p.seed(), 12));
                    String selected = Pavilions.model(p.seed(), Structures.CURRENT);
                    assertTrue(Pavilions.FAMILIES.get(oldest.indexOf(original)).contains(selected));
                    houses.add(selected);
                }
            }
            assertEquals(9, houses.size(), houses::toString);
            assertEquals(9, towers.size(), towers::toString);
        }
    }

    @Test void apartmentFindsStayBetweenTheCellarAndTheTopFlatOnBothStreetPlans() {
        for (boolean modern : List.of(false, true)) {
            var city = CityLayout.of(SEED, modern);
            int towers = 0;
            for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) {
                for (var p : city.cell(i, j).placements()) {
                    int x = p.minX() + 1, z = p.minZ() + 1, y = p.floorY() + 1;
                    if (p.kind() != CityLayout.Kind.APARTMENT) {
                        assertTrue(city.apartmentLevel(x, y, z).isEmpty(), p::toString);
                        assertNull(city.apartmentStyle(x, y, z));
                        continue;
                    }
                    towers++;
                    int floors = Homes.storeys(p.seed());
                    String theme = ApartmentStyles.style(p.seed()).name().toLowerCase(java.util.Locale.ROOT);
                    for (int level = -1; level < floors; level++) {
                        assertEquals(level, city.apartmentLevel(x, y + level * 4, z).orElseThrow(), p::toString);
                        assertEquals(level < 0 ? null : theme, city.apartmentStyle(x, y + level * 4, z));
                    }
                    assertNull(city.apartmentStyle(x, y + floors * 4, z));
                    assertNull(city.apartmentStyle(x, y + 1, z));
                    assertNull(city.apartmentStyle(p.minX(), y, z));
                    assertTrue(city.apartmentLevel(x, y + floors * 4, z).isEmpty());
                    assertTrue(city.apartmentLevel(x, CityLayout.SUBLEVEL_Y + 1, z).isEmpty());
                    assertTrue(city.apartmentLevel(x, y + 1, z).isEmpty());
                    assertTrue(city.apartmentLevel(p.maxX(), y, z).isEmpty());
                }
            }
            assertTrue(towers > 10);
        }
    }

    @Test void allNeighbourhoodServicesSurviveStreetSetbacks() {
        var expected = java.util.EnumSet.range(PlaceType.CAFE, PlaceType.CHURCH);
        expected.add(PlaceType.ARMORY);
        expected.addAll(Venues.ADDITIONS);
        for (long seed : new long[]{0, -393, SEED, Long.MIN_VALUE}) for (boolean modern : List.of(false, true)) {
            var city = CityLayout.of(seed, modern);
            var directory = city.venues();
            assertEquals(expected, new HashSet<>(directory.values()));
            assertEquals(1, java.util.Collections.frequency(directory.values(), PlaceType.TOWN_HALL));
            assertEquals(directory, Venues.directory(city));
            int plots = 0;
            for (int i = -12; i <= 12; i++) for (int j = -12; j <= 12; j++) {
                for (var p : city.cell(i, j).placements()) {
                    if (p.kind() != CityLayout.Kind.SHOP) continue;
                    plots++;
                    var type = directory.get(p);
                    assertTrue(expected.contains(type));
                    assertTrue(Venues.sign(type, p.seed()).length <= 4);
                }
            }
            assertEquals(plots, directory.size());
        }
    }

    @Test void newStoresUseDistinctBlocksAndGuideToRealDoorsWithoutRelocatingExistingServices() {
        for (long seed : new long[]{0, -393, SEED, Long.MIN_VALUE}) for (boolean modern : List.of(false, true)) {
            var old = CityLayout.of(seed, modern, false);
            var city = CityLayout.of(seed, modern, true);
            assertEquals(old.venues(), city.venues(11));
            assertEquals(old.venues().keySet(), city.venues().keySet());
            assertEquals(old.landmarks(), old.destinations());
            assertEquals(old.landmarks(), city.landmarks());
            assertEquals(11, new HashSet<>(old.venues().values()).size());
            var blocks = new HashSet<List<Integer>>();
            for (var entry : city.venues().entrySet()) {
                var p = entry.getKey();
                var type = entry.getValue();
                if (!Venues.ADDITIONS.contains(type)) {
                    assertEquals(old.venues().get(p), type);
                    continue;
                }
                assertTrue(blocks.add(List.of(CityLayout.cellOf(p.minX()), CityLayout.cellOf(p.minZ()))));
                var f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                assertTrue(city.destinations().contains(new CityLayout.Landmark(type.id(), type.label(),
                        f.worldX(p.width() / 2, -1), f.worldZ(p.width() / 2, -1))));
            }
            assertEquals(18, blocks.size());
            assertEquals(city.landmarks().size() + blocks.size(), city.destinations().size());
            for (var type : Venues.ADDITIONS) assertEquals(3, java.util.Collections.frequency(city.venues().values(), type));
        }
    }

    @Test void legacyTrapdoorSuppliesStayOnTheFourStampedCornersBelowTheHouse() {
        var city = CityLayout.of(SEED, false);
        var modern = CityLayout.of(SEED, true);
        int checked = 0;
        for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) {
            for (var p : city.previousUrbanPlots(i * CityLayout.CELL, j * CityLayout.CELL)) {
                if (!CellarStock.trapdoor(p)) continue;
                for (int u : List.of(2, 6)) for (int v : List.of(2, 6)) {
                    int x = p.minX() + u, z = p.minZ() + v, y = p.floorY() - 4;
                    assertTrue(city.residentialCellar(x, y, z, PlaceType.HOUSE, org.bukkit.Material.CHEST));
                    assertTrue(city.residentialCellar(x, y, z, PlaceType.GARAGE, org.bukkit.Material.BARREL));
                    assertFalse(city.residentialCellar(x, y, z, PlaceType.HOUSE, org.bukkit.Material.BARREL));
                    assertFalse(city.residentialCellar(x, y + 1, z, PlaceType.HOUSE, org.bukkit.Material.CHEST));
                    assertFalse(city.residentialCellar(x + 1, y, z, PlaceType.HOUSE, org.bukkit.Material.CHEST));
                    assertFalse(modern.residentialCellar(x, y, z, PlaceType.HOUSE, org.bukkit.Material.CHEST));
                }
                checked++;
            }
        }
        assertTrue(checked > 10);
    }

    @Test void stockedCellarsAreOccasionalAndDoNotDependOnOrientation() {
        int rich = 0;
        for (int i = 0; i < 2000; i++) {
            boolean stocked = CellarStock.rich(new CityLayout.Placement(CityLayout.Kind.HOUSE_SMALL, 0, 0, 15, 14, BlockFace.EAST, i, 64));
            if (stocked) rich++;
            assertEquals(stocked, CellarStock.rich(new CityLayout.Placement(CityLayout.Kind.HOUSE_LARGE, -50, 80, 12, 16, BlockFace.NORTH, i, 64)));
            assertFalse(CellarStock.rich(new CityLayout.Placement(CityLayout.Kind.APARTMENT, 0, 0, 15, 15, BlockFace.WEST, i, 64)));
        }
        assertTrue(rich >= 340 && rich <= 460, "Réserves de cave sur 2000 maisons " + rich);
    }

    @Test
    void metroStopsHaveAReversibleRouteToTheGalleryAndIdentifiableCaches() {
        var layout = CityLayout.fresh(SEED);
        assertEquals(7, Metro.STATIONS.size());
        for (int i = 0; i < Metro.STATIONS.size(); i++) {
            var station = Metro.STATIONS.get(i);
            assertEquals(station, Metro.nearest(station.x()));
            assertEquals(station, Metro.closestEntrance(station.entryX()));
            assertEquals(Metro.Z + 4, station.entryZ());
            assertTrue(Metro.entrance(station.entryX(), Metro.Z + 4));
            assertTrue(layout.isStreet(station.entryX(), Metro.Z + 4));
            assertEquals(PlaceType.SUBLEVEL, layout.placeAt(station.x() + 10, Metro.FLOOR + 1, Metro.Z - 6));
            for (int d : new int[]{-1, 1}) {
                int next = i + d;
                assertEquals(next >= 0 && next < Metro.STATIONS.size() ? Metro.STATIONS.get(next) : null, Metro.next(station, d));
                assertFalse(Metro.entrance(station.entryX(), Metro.track(d)));
                assertEquals(station.name(), MetroNetwork.track(station.x(), Metro.track(d)).stop().name());
            }
            assertNull(Metro.next(station, 0));
        }
        assertTrue(layout.undergroundSites().stream().anyMatch(site -> site.contains(Metro.LINK, Metro.LINK_Z - 1)));
        assertTrue(Metro.LANDING_Z > Metro.LINK_Z && Metro.LANDING_Z <= Metro.Z - 5);
    }

    @Test
    void allLinesUsePavementsAndShareOneStreetEntranceAtRepublique() {
        var access = new HashSet<MetroNetwork.Point>();
        for (var s : MetroNetwork.STOPS) {
            var point = new MetroNetwork.Point(s.entryX(), s.entryZ());
            assertEquals(Metro.streetAccess(s), access.add(point), s::accessLabel);
            assertTrue(Metro.entrance(point.x(), point.z()));
            if (!Metro.streetAccess(s)) {
                assertTrue(s.sharedEntry());
                assertEquals("République", s.name());
                continue;
            }
            var frame = Metro.frame(null, s);
            assertEquals(point.x(), frame.worldX(-10, 4));
            assertEquals(point.z(), frame.worldZ(-10, 4));
            for (long seed : new long[]{SEED, -74, 0, 1999}) {
                var layout = CityLayout.of(seed, true);
                for (int u = -13; u <= 11; u++) for (int v : new int[]{4, 5}) {
                    int x = frame.worldX(u, v), z = frame.worldZ(u, v);
                    assertTrue(Metro.entrance(x, z), s::accessLabel);
                    assertTrue(layout.isStreet(x, z), s::accessLabel);
                    assertFalse(layout.streets().at(x, z).drive(), s::accessLabel);
                }
            }
        }
        assertEquals(59, access.size());
    }

    @Test
    void metroUpgradeAcceptsOnlyRealStreetCoordinatesAndResolvesTheSharedEntranceOnce() {
        var targets = new HashSet<MetroNetwork.Stop>();
        for (var s : MetroNetwork.STOPS) {
            var entrance = MetroUpgrade.entrance(s.entryX(), s.entryZ());
            if (Metro.streetAccess(s)) assertEquals(s, entrance);
            else {
                assertEquals("République", entrance.name());
                assertEquals("M1", entrance.line());
            }
            targets.add(entrance);
            assertThrows(IllegalArgumentException.class, () -> MetroUpgrade.entrance(s.x(), s.z()));
            assertThrows(IllegalArgumentException.class, () -> MetroUpgrade.entrance(s.entryX() + 1, s.entryZ()));
        }
        assertEquals(59, targets.size());
        assertEquals(MetroNetwork.STOPS.stream().filter(MetroNetwork.Stop::vertical).count(), targets.stream().filter(MetroNetwork.Stop::vertical).count());
    }

    @Test
    void recessedRailsAndPedestrianLinksShareTheTunnelLayerButNeverAnAmbush() {
        var city = CityLayout.fresh(SEED);
        for (var route : MetroNetwork.ROUTES) for (var t : route.tracks()) {
            assertTrue(Metro.inTunnel(t.x(), Metro.FLOOR, t.z()));
            assertTrue(Metro.inTunnel(t.x(), Metro.FLOOR + 2, t.z()));
            assertNull(city.interiorAt(t.x(), Metro.FLOOR + 1, t.z()));
        }
        for (var s : MetroNetwork.STOPS) {
            var frame = Metro.frame(null, s);
            for (int v = -4; v <= 6; v++) {
                int x = frame.worldX(-12, v), z = frame.worldZ(-12, v);
                assertTrue(Metro.inTunnel(x, Metro.UNDERPASS + 1, z), s::accessLabel);
                assertFalse(Metro.inTunnel(x, Metro.UNDERPASS, z));
                assertNull(city.interiorAt(x, Metro.UNDERPASS + 1, z));
            }
        }
        for (int z = Metro.Z; z <= Metro.TRANSFER_Z; z++)
            assertTrue(Metro.inTunnel(3, Metro.FLOOR + 1, z));
        assertFalse(Metro.inTunnel(6, Metro.FLOOR + 1, Metro.Z + 12));
    }

    @Test
    void metroAmbushesAreConfinedToSideBaysAndNeverBlockStationsOrTrack() {
        var layout = CityLayout.fresh(SEED);
        var keys = new HashSet<String>();
        for (var site : layout.undergroundSites()) keys.add(site.key());
        assertFalse(Metro.RECESSES.isEmpty());
        for (var site : Metro.RECESSES) {
            assertTrue(keys.add(site.key()));
            assertTrue(site.underground());
            for (int x = site.minX(); x <= site.maxX(); x++) {
                assertTrue(Math.abs(x - Metro.nearest(x).x()) > 15);
                assertTrue(Math.abs(x - Metro.LINK) > 2);
                for (int z = site.minZ(); z <= site.maxZ(); z++) {
                    assertEquals(site, layout.interiorAt(x, Metro.FLOOR + 1, z));
                    assertFalse(site.atLevel(CityLayout.SUBLEVEL_Y + 1));
                    assertFalse(site.atLevel(Terrain.CITY_Y + 1));
                }
            }
        }
        for (int x = -Metro.END; x <= Metro.END; x++) for (int dz = -4; dz <= 4; dz++)
            assertNull(layout.interiorAt(x, Metro.FLOOR + 1, Metro.Z + dz));
    }

    @Test
    void siegeLeavesTheStreetEntranceCornersAndServiceStairwellIntact() {
        CityLayout layout = CityLayout.fresh(SEED);
        for (var entry : layout.sublevelEntries()) {
            var p = layout.placementsAt(entry.x(), entry.z()).getFirst();
            var face = CityRenovator.facadeOf(p);
            int front = face.front();
            assertTrue(face.column(0, front + 2));
            assertTrue(face.course(2));
            assertFalse(face.column(0, front));
            assertFalse(face.column(p.width() - 1, p.depth() - 1));
            for (int u = AccessKit.entry(p) - 1; u <= AccessKit.entry(p) + 1; u++)
                assertFalse(face.column(u, front));
            var stairs = ServiceNetwork.flight(p);
            assertFalse(face.column(stairs.u(), stairs.v()));
            for (int y = CityLayout.SUBLEVEL_Y; y <= p.floorY(); y++) assertFalse(face.course(y - p.floorY()));
            if (p.kind() == CityLayout.Kind.HOSPITAL) {
                assertFalse(face.course(5));
                assertFalse(face.course(10));
                assertTrue(face.course(11));
                assertFalse(face.course(15));
            }
        }
    }

    @Test
    void oldStartingPlotsKeepTheirBuildingsButGetTheSameThreatsAsTheRestOfTheCity() {
        for (long seed : new long[]{SEED, -370, 0}) {
            CityLayout city = CityLayout.fresh(seed);
            assertTrue(city.openGround(0, 0));
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                assertEquals(Sector.STARTER, city.cell(i, j).sector());
                Sector expected = (i == 0 && j == 0) ? Sector.DOWNTOWN : Sector.RESIDENTIAL;
                for (int dx : new int[]{-24, 0, 23}) for (int dz : new int[]{-24, 0, 23})
                    assertEquals(expected, city.sectorAt(i * CityLayout.CELL + dx, j * CityLayout.CELL + dz));
            }
        }
    }

    @Test
    void serviceRoomsAndTunnelsFormOneContinuousPlanAwayFromTheCentralSquare() {
        record Point(int x, int z) {}
        CityLayout layout = CityLayout.fresh(SEED);
        assertEquals(layout.undergroundSites(), CityLayout.fresh(SEED).undergroundSites());
        assertEquals(5, layout.undergroundSites().stream().filter(site -> site.kind().equals("basement")).count());
        Set<String> keys = new HashSet<>();
        Set<Point> remaining = new HashSet<>();
        for (var site : layout.undergroundSites()) {
            assertTrue(keys.add(site.key()));
            assertEquals(CityLayout.SUBLEVEL_Y, site.floorY());
            // These are short encounter zones on the new collectors, not contiguous service rooms.
            if (site.kind().equals("sewer")) continue;
            for (int x = site.minX(); x <= site.maxX(); x++) for (int z = site.minZ(); z <= site.maxZ(); z++) {
                assertTrue(remaining.add(new Point(x, z)), "overlapping service rooms");
                assertTrue(Math.max(Math.abs(x), Math.abs(z)) > CityLayout.CELL * 1.5);
                assertEquals(site, layout.interiorAt(x, site.floorY() + 1, z));
            }
        }
        var queue = new ArrayDeque<Point>();
        Point start = new Point(-144, 96);
        assertTrue(remaining.remove(start));
        queue.add(start);
        while (!queue.isEmpty()) {
            Point here = queue.removeFirst();
            for (int[] d : new int[][]{{0,-1},{0,1},{-1,0},{1,0}}) {
                Point next = new Point(here.x + d[0], here.z + d[1]);
                if (remaining.remove(next)) queue.add(next);
            }
        }
        assertTrue(remaining.isEmpty(), "underground sites must meet even across chunk boundaries");
    }

    @Test
    void everyStairwellFitsOneChunkAndEveryBasementHasAnIdentifiableChest() {
        Set<BlockFace> orientations = new HashSet<>();
        for (long seed = 0; seed < 32; seed++) {
            CityLayout layout = CityLayout.fresh(seed);
            assertEquals(List.of("police", "supermarket", "hospital", "supermarket", "police"),
                    layout.sublevelEntries().stream().map(CityLayout.SublevelEntry::kind).toList());
            for (var entry : layout.sublevelEntries()) {
                var p = layout.placementsAt(entry.x(), entry.z()).getFirst();
                orientations.add(p.front());
                var flight = ServiceNetwork.flight(p);
                var frame = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                for (int i = 0; i < Terrain.CITY_Y - CityLayout.SUBLEVEL_Y; i++) for (int lane = 0; lane < 2; lane++) {
                    int u = flight.u() + (flight.rear() ? lane : -i);
                    int v = flight.v() + (flight.rear() ? i : lane);
                    assertEquals(entry.x() >> 4, frame.worldX(u, v) >> 4, "flight crosses a chunk edge");
                    assertEquals(entry.z() >> 4, frame.worldZ(u, v) >> 4, "flight crosses a chunk edge");
                }
                int x = frame.worldX(p.width() - 3, p.depth() - 3);
                int z = frame.worldZ(p.width() - 3, p.depth() - 3);
                assertEquals(PlaceType.SUBLEVEL, layout.placeAt(x, CityLayout.SUBLEVEL_Y + 1, z));
                assertEquals("basement", layout.interiorAt(x, CityLayout.SUBLEVEL_Y + 1, z).kind());
            }
        }
        assertEquals(Set.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST), orientations);
    }

    @Test
    void samePlanForTheSameSeed() {
        CityLayout a = CityLayout.fresh(SEED), b = CityLayout.fresh(SEED);
        for (int i = -CityLayout.CITY_CELLS; i <= CityLayout.CITY_CELLS; i += 3) {
            for (int j = -CityLayout.CITY_CELLS; j <= CityLayout.CITY_CELLS; j += 2) assertEquals(a.cell(i, j), b.cell(i, j));
        }
        for (int r = -8; r <= 8; r += 4) assertEquals(a.region(r, -r), b.region(r, -r));
        assertFalse(a.cell(5, 7).equals(CityLayout.fresh(SEED + 1).cell(5, 7)) && a.cell(-6, 2).equals(CityLayout.fresh(SEED + 1).cell(-6, 2)),
                "another seed gives another city");
    }

    @Test
    void buildingsStayOnTheirLotAndDoNotOverlap() {
        CityLayout layout = CityLayout.fresh(SEED);
        for (int i = -CityLayout.CITY_CELLS; i <= CityLayout.CITY_CELLS; i++) {
            for (int j = -CityLayout.CITY_CELLS; j <= CityLayout.CITY_CELLS; j++) {
                List<CityLayout.Placement> buildings = new ArrayList<>();
                for (CityLayout.Placement p : layout.cell(i, j).placements()) {
                    for (int x = p.minX(); x <= p.maxX(); x++) {
                        assertTrue(CityLayout.roadDistance(x) > CityLayout.ROAD_HALF + 2, p + " touches a street at x=" + x);
                    }
                    for (int z = p.minZ(); z <= p.maxZ(); z++) {
                        assertTrue(CityLayout.roadDistance(z) > CityLayout.ROAD_HALF + 2, p + " touches a street at z=" + z);
                    }
                    if (p.kind() != CityLayout.Kind.YARD) buildings.add(p);
                }
                for (int a = 0; a < buildings.size(); a++) {
                    for (int b = a + 1; b < buildings.size(); b++) {
                        CityLayout.Placement p = buildings.get(a), q = buildings.get(b);
                        boolean overlap = p.minX() <= q.maxX() && q.minX() <= p.maxX() && p.minZ() <= q.maxZ() && q.minZ() <= p.maxZ();
                        assertFalse(overlap, p + " overlaps " + q);
                    }
                }
            }
        }
    }

    @Test
    void theWestSewerAlwaysHasAResidentialEntrance() {
        for (long seed = 0; seed < 40; seed++) {
            var plot = CityLayout.fresh(seed).cell(-3, 0).placements().get(1);
            assertEquals(CityLayout.Kind.APARTMENT, plot.kind());
            assertEquals(BlockFace.NORTH, plot.front());
            assertEquals(-142, plot.minX());
            assertEquals(-17, plot.minZ());
        }
    }

    @Test
    void civicModulesUseDedicatedLootWithoutChangingOldIds() {
        assertEquals(PlaceType.TRIAGE, PlaceType.HOSPITAL.inModule());
        assertEquals(PlaceType.PATROL, PlaceType.POLICE.inModule());
        assertEquals(PlaceType.QUARANTINE, PlaceType.MILITARY.inModule());
        assertEquals(PlaceType.RESERVE, PlaceType.ARMORY.inModule());
        assertEquals(PlaceType.MOTORPOOL, PlaceType.GAS_STATION.inModule());
        assertEquals(PlaceType.MARKET, PlaceType.SUPERMARKET.inModule());
        for (var type : PlaceType.values()) {
            assertEquals(type, PlaceType.byId(type.id()));
            assertEquals(type.inModule(), type.inModule().inModule());
        }
    }

    @Test
    void districtsBlendAtThePerimeterAndKeepEmergencyLandmarks() {
        var city = CityLayout.fresh(SEED);
        assertEquals(5, city.districts().size());
        assertEquals(2, city.landmarks().stream().filter(m -> m.kind().equals("fire_station")).count());
        assertEquals(Sector.OUTSKIRTS, city.cell(10, 10).sector());
        assertEquals(Sector.RESIDENTIAL, city.cell(-8, 0).sector());
        int detached = 0;
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
            var cell = city.cell(x, z);
            for (var p : cell.placements()) {
                if (p.kind() != CityLayout.Kind.HOUSE_SMALL && p.kind() != CityLayout.Kind.HOUSE_LARGE) continue;
                if (cell.placements().stream().noneMatch(yard -> yard.kind() == CityLayout.Kind.YARD)) continue;
                assertEquals(15, p.width());
                assertEquals(14, p.depth());
                assertTrue(cell.placements().stream().anyMatch(yard -> yard.kind() == CityLayout.Kind.YARD
                        && p.minX() > yard.minX() && p.maxX() < yard.maxX()
                        && p.minZ() > yard.minZ() && p.maxZ() < yard.maxZ()));
                detached++;
            }
        }
        assertTrue(detached > 100);
    }

    @Test
    void landmarksArePlanned() {
        CityLayout layout = CityLayout.fresh(SEED);
        assertEquals(CityLayout.Kind.PLAZA, layout.cell(0, 0).placements().getFirst().kind());
        assertEquals(CityLayout.Kind.HOSPITAL, layout.cell(3, -3).placements().getFirst().kind());
        assertEquals(Sector.MEDICAL, layout.sectorAt(3 * CityLayout.CELL, -3 * CityLayout.CELL));
        assertEquals(Sector.LAB, layout.sectorAt(CityLayout.LAB_X, CityLayout.LAB_Z));
        assertEquals(Sector.COUNTRYSIDE, layout.sectorAt(1200, 300));
        int labs = 0, checkpoints = 0;
        for (int a = -8; a <= 8; a++) {
            for (int b = -8; b <= 8; b++) {
                for (CityLayout.Placement p : layout.region(a, b)) {
                    if (p.kind() == CityLayout.Kind.LAB) labs++;
                    if (p.kind() == CityLayout.Kind.CHECKPOINT) checkpoints++;
                }
            }
        }
        assertEquals(1, labs);
        assertEquals(4, checkpoints);
    }

    @Test
    void landmarksForTheGuideAndThePanel() {
        CityLayout layout = CityLayout.fresh(SEED);
        List<CityLayout.Landmark> marks = layout.landmarks();
        assertEquals(5, marks.stream().filter(m -> m.kind().equals("pharmacy")).count());
        assertEquals(1, marks.stream().filter(m -> m.kind().equals("hospital")).count());
        assertEquals(1, marks.stream().filter(m -> m.kind().equals("lab")).count());
        assertEquals(4, marks.stream().filter(m -> m.kind().equals("checkpoint")).count());
        CityLayout.Landmark pharmacy = layout.nearest("pharmacy", 2 * CityLayout.CELL, CityLayout.CELL);
        assertEquals(2, CityLayout.cellOf(pharmacy.x()));
        assertEquals(1, CityLayout.cellOf(pharmacy.z()));
        assertEquals("Pharmacie", pharmacy.label());
        CityLayout.Landmark hospital = layout.nearest("hospital", 0, 0);
        assertEquals(3, CityLayout.cellOf(hospital.x()));
        assertEquals(-3, CityLayout.cellOf(hospital.z()));
    }

    @Test
    void cityIsFlatAndTheCountrysideIsNot() {
        Terrain terrain = CityLayout.fresh(SEED).terrain();
        for (int k = -CityLayout.CITY_EDGE; k <= CityLayout.CITY_EDGE; k += 37) {
            assertEquals(Terrain.CITY_Y, terrain.height(k, -k / 2));
        }
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int x = 1000; x < 1400; x += 8) {
            int h = terrain.height(x, x / 3);
            min = Math.min(min, h);
            max = Math.max(max, h);
        }
        assertTrue(max - min >= 6, "countryside relief " + min + ".." + max);
    }
    @Test void buildingFootprintsStayExcludedEvenWhenTheirRoofIsChanged() {
        CityLayout layout=CityLayout.fresh(SEED);
        int checked=0;
        for(int a=-4;a<=4;a++) for(int b=-4;b<=4;b++) for(var place:layout.cell(a,b).placements()) {
            switch(place.kind()) {
                case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE, APARTMENT, SHOP, HOSPITAL, WAREHOUSE, POLICE, PHARMACY -> {
                    assertFalse(layout.openGround((place.minX()+place.maxX())/2,(place.minZ()+place.maxZ())/2),place.toString());checked++;
                }
                default -> {}
            }
        }
        assertTrue(checked>20);
        assertTrue(layout.openGround(0,CityLayout.CELL*3),"open street must remain usable");
    }
}
