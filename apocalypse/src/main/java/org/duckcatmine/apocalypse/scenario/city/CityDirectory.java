package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import static org.duckcatmine.apocalypse.scenario.city.CityLayout.*;

/** Public, reproducible addresses only. Never consult a chunk, loot inventory or player claim. */
public final class CityDirectory {
    public record Address(String kind, String label, int x, int z) {
        public double distance(int fromX, int fromZ) { return Math.hypot(x-fromX,z-fromZ); }
    }
    public record Block(int left, int top, int right, int bottom, boolean park) {}
    private final List<Address> addresses = new ArrayList<>();
    private final List<Block> blocks = new ArrayList<>();

    public List<Address> addresses() { return java.util.Collections.unmodifiableList(addresses); }
    public List<Block> blocks() { return java.util.Collections.unmodifiableList(blocks); }

    /** Trace roads in world space so they cannot fall between two regional pixels. */
    public static void regionalRoads(java.util.function.BiConsumer<Integer,Integer> point) {
        for (var link : ValleyRoads.PLAN.links) {
            for (int a=link.start();a<=link.end();a+=48) point.accept(link.x(a),link.z(a));
            point.accept(link.x(link.end()),link.z(link.end()));
        }
    }

    public CityDirectory(CityLayout city) {
        for (var landmark : city.landmarks()) {
            if (!landmark.kind().equals("shop"))
                addresses.add(new Address(landmark.kind(), landmark.label(), landmark.x(), landmark.z()));
        }
        for (int i=-CITY_CELLS; i<=CITY_CELLS; i++) for (int j=-CITY_CELLS; j<=CITY_CELLS; j++) {
            for (var p : city.cell(i,j).placements()) {
                blocks.add(new Block(p.minX(),p.minZ(),p.maxX(),p.maxZ(),p.kind()==Kind.PARK));
                var activity = city.venues().get(p);
                if (activity != null && activity != PlaceType.BUNKER) {
                    var f = new Frame(null,p.minX(),p.minZ(),p.width(),p.depth(),p.front());
                    shop(activity, f.worldX(p.width()/2,-1), f.worldZ(p.width()/2,-1));
                }
            }
        }
        for (var stop : MetroNetwork.stops(city))
            addresses.add(new Address("metro",stop.accessLabel(),stop.entryX(),stop.entryZ()));
        if (!city.estuary()) return;
        if (city.harbour()) addresses.add(new Address("harbour","Port des Brisants",Seaport.ENTRY,-6));
        for (var stop : city.stations())
            addresses.add(new Address("express",stop.name(),stop.x(),stop.z()));
        for (int i=-25;i<25;i++) for (int j=-25;j<25;j++) {
            int x=i*Estuary.TILE, z=j*Estuary.TILE;
            if (!Estuary.inside(x,z) || Estuary.reserved(i,j) || Estuary.station(i,j) || Estuary.bunker(i,j)) continue;
            if (Estuary.mall(i,j)) {
                addresses.add(new Address("supermarket","Horizon",x+48,z+48));
                continue;
            }
            if (city.valley() && ValleySites.outer(x,z) || Estuary.flooded(x,z)) continue;
            long h=mix(mix(city.seed(),i,j),1,17);
            String district=Estuary.district(x+48,z+48);
            if (!Estuary.grove(1,j>=16 || j< -16,district.equals("Verre Noir"),h))
                shop(EstuaryBlocks.shop(h,district.equals("Forges mortes")),x+62,z+21);
        }
        if (city.valley()) for (var site : ValleyRoads.PLAN.sites.all) {
            if (site.use()!=ValleySites.Use.STREET) continue;
            var f=new Frame(null,site.x()-17,site.z()-17,35,35,site.front());
            var type=ValleySites.activity(site,city);
            if (type!=PlaceType.HOUSE) {
                if(city.regionalShops()) addresses.add(new Address(type.id(),ValleyServices.label(type),f.worldX(14,6),f.worldZ(14,6)));
                else shop(type,f.worldX(14,7),f.worldZ(14,7));
            }
            blocks.add(new Block(site.x()-9,site.z()-9,site.x()+9,site.z()+9,false));
        }
    }

    private void shop(PlaceType type,int x,int z) {
        addresses.add(new Address(type.id(),type.label(),x,z));
    }
}
