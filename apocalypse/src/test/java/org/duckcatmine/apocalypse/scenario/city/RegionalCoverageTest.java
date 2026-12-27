package org.duckcatmine.apocalypse.scenario.city;

import java.util.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A01/A02/A06/B05/B07. Audit plan 6 without loading the world or counting road reserves as buildings. */
class RegionalCoverageTest {
    private static final int STEP = 32;

    private record Point(int x, int z) {}

    private static final class District {
        int samples, dense, water, snow, desert, forest;
        int homes, shops;
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        final Set<PlaceType> trades = EnumSet.noneOf(PlaceType.class);
        String witness;
    }

    @Test void regionalTransects() {
        var city = CityLayout.of(4242, true, true, 6);
        assertEquals(15_360, 2 * Valley.HALF);
        var regions = new TreeMap<String,District>();
        for (int z = -Valley.HALF; z < Valley.HALF; z += STEP)
            for (int x = -Valley.HALF; x < Valley.HALF; x += STEP) {
                var d = regions.computeIfAbsent(city.district(x,z), k -> new District());
                int y = city.terrain().height(x,z);
                d.samples++;
                d.low = Math.min(d.low,y);
                d.high = Math.max(d.high,y);
                if (d.witness == null) d.witness = x+","+z;
                if (y < 62) d.water++;
                else {
                    if (Estuary.radius(x,z) <= Valley.JOIN || Valley.density(x,z) > .35) d.dense++;
                    if (ValleySites.outer(x,z)) {
                        if (Valley.snow(x,z)) d.snow++;
                        else if (Valley.dry(x,z)) d.desert++;
                        else if (Valley.density(x,z) < .35 && Valley.coast(x,z) >= 30) d.forest++;
                    }
                }
            }

        assertEquals(230_400, regions.values().stream().mapToInt(d -> d.samples).sum());
        assertEquals(Set.of("Archipel","Canopée","Docks","Faubourgs","Forges mortes","Hauts de givre",
                "La Fracture","Les Vergers","Orchidées","Port englouti","Salines rouges","Silex","Verre Noir","Zéro"),
                regions.keySet());
        assertTrue(regions.get("Canopée").forest > regions.get("Canopée").samples/2);
        assertTrue(regions.get("Archipel").water > regions.get("Archipel").samples/2);
        assertEquals(regions.get("Salines rouges").samples, regions.get("Salines rouges").desert);
        var ridge = regions.get("Hauts de givre");
        assertEquals(ridge.samples, ridge.snow);
        assertTrue(ridge.high - ridge.low >= 100);

        var counts = new EnumMap<ValleySites.Use,Integer>(ValleySites.Use.class);
        var previous = CityLayout.of(4242,true,true,5);
        var repaired = new HashSet<Point>();
        for (var site : ValleyRoads.PLAN.sites.all) {
            counts.merge(site.use(), 1, Integer::sum);
            if (site.use() == ValleySites.Use.PORT) {
                assertTrue(city.flooded(site.x(),site.z()), site::toString);
                continue;
            }
            if (site.use() != ValleySites.Use.STREET) continue;
            var d = regions.get(city.district(site.x(),site.z()));
            var type = ValleySites.activity(site,city);
            if (type == PlaceType.HOUSE) d.homes++;
            else {
                d.trades.add(type);
                d.shops++;
            }
            var frame = new Frame(null,site.x()-17,site.z()-17,35,35,site.front());
            assertTrue(accessible(city,frame,14),site::toString);
            if (!accessible(previous,frame,14)) {
                repaired.add(new Point(site.x(),site.z()));
                assertTrue(accessible(city,frame,13) && accessible(city,frame,15),site::toString);
                for (int v=-1; v>=-18; v--)
                    for (int u : new int[]{12,16}) {
                        int x = frame.worldX(u,v), z = frame.worldZ(u,v);
                        assertEquals(previous.groundY(x,z),city.groundY(x,z),site::toString);
                    }
            }
            if (d.homes+d.shops == 1) d.witness = frame.worldX(14,0)+","+frame.worldZ(14,0);
        }
        assertEquals(Set.of(new Point(-802,-3739), new Point(379,-4883), new Point(555,-4355),
                new Point(1144,-4297), new Point(933,-4866), new Point(717,-4589),
                new Point(2055,-3575), new Point(4986,-3491)), repaired);
        regions.forEach((name,d) -> System.out.printf("%s %d dense=%d water=%d snow=%d sand=%d forest=%d Y=%d..%d homes=%d shops=%d trades=%d witness=%s%n",
                name,d.samples,d.dense,d.water,d.snow,d.desert,d.forest,d.low,d.high,d.homes,d.shops,d.trades.size(),d.witness));
        assertEquals(6560, counts.get(ValleySites.Use.STREET));
        assertEquals(74, counts.get(ValleySites.Use.PORT));
        assertEquals(city.services().entrances().size(), regions.values().stream().mapToInt(d -> d.shops).sum());
        for (var entry : regions.entrySet()) {
            var d = entry.getValue();
            if (d.homes+d.shops > 0) {
                assertTrue(d.trades.size() >= 10, entry.getKey());
                assertTrue(d.homes > d.shops, entry.getKey());
            }
        }
        int dense = regions.values().stream().mapToInt(d -> d.dense).sum();
        System.out.printf("Plan 6 · %.6f km² dense dry · %s%n", dense*STEP*STEP/1e6, counts);
    }

    // Plan only. Follow one lane from the lot boundary to the asphalt.
    private static boolean accessible(CityLayout city, Frame frame, int u) {
        int previous = city.groundY(frame.worldX(u,0),frame.worldZ(u,0));
        for (int v=-1; v>=-18; v--) {
            int x = frame.worldX(u,v), z = frame.worldZ(u,v);
            int y = ValleyRoads.PLAN.at(x,z) == 0 ? city.terrain().height(x,z) : city.groundY(x,z);
            if (Math.abs(previous-y)>1 || y<62) return false;
            if (city.roadway(x,z)) return true;
            previous = y;
        }
        return false;
    }

    @Test void mallsAndForts() {
        var city = CityLayout.of(4242,true,true,6);
        var malls = new HashSet<Point>();
        var forts = new HashSet<Point>();
        for (var site : ValleyRoads.PLAN.sites.all) {
            var center = new Point(site.x(),site.z());
            if (site.use()==ValleySites.Use.MALL) assertTrue(malls.add(center));
            if (site.use()==ValleySites.Use.FORT) assertTrue(forts.add(center));
        }
        // The third hypermarket is still drawn by the central Estuary generator.
        for (int i=-12; i<12; i++) for (int j=-12; j<12; j++) {
            int x = i*Estuary.TILE+48, z = j*Estuary.TILE+48;
            if (!Estuary.inside(x,z) || Estuary.reserved(i,j) || Estuary.station(i,j)) continue;
            if (Estuary.mall(i,j)) assertTrue(malls.add(new Point(x,z)));
            if (Estuary.bunker(i,j)) assertTrue(forts.add(new Point(x,z)));
        }
        assertEquals(3,malls.size());
        assertEquals(2,forts.size());
        var directory = new CityDirectory(city).addresses();
        var publicMalls = directory.stream().filter(a -> a.kind().equals("supermarket") && a.label().equals("Horizon"))
                .map(a -> new Point(a.x(),a.z())).toList();
        assertEquals(3,publicMalls.size());
        assertEquals(malls,new HashSet<>(publicMalls));
        assertTrue(directory.stream().noneMatch(a -> forts.contains(new Point(a.x(),a.z()))));
        assertEquals(22, directory.stream().filter(a -> a.kind().equals("express")).count());
    }
}
