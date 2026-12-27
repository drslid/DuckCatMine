package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.Biome;

import static java.lang.Math.*;

/** The regional coordinate system is shared by terrain, routes, shelters, fauna and the panel. */
public final class Valley {
    private Valley() {}
    public static final int HALF = 7680;
    static final int INNER = 1152, JOIN = INNER+5;
    public static final List<Estuary.Station> STOPS;
    static {
        var stops = new ArrayList<>(Estuary.STATIONS);
        stops.add(new Estuary.Station("Belvédère", 5,-49));
        stops.add(new Estuary.Station("Chantiers", 45,-29));
        stops.add(new Estuary.Station("Roselière", -29,32));
        stops.add(new Estuary.Station("Serrières", -52,1));
        stops.add(new Estuary.Station("Cantera", 43,33));
        stops.add(new Estuary.Station("Bois Long", -3,51));
        STOPS = List.copyOf(stops);
    }
    static double smooth(double t) {
        t=clamp(t,0.,1.);
        return t*t*(3-2*t);
    }

    // Negative distances are under water. The broad western sound has a navigable inner
    // channel, islands, a tidal marsh and a river running across the northern foothills.
    static double coast(int x,int z) {
        double shore=-1790 + 96*sin(z*.006) + 35*sin(z*.017);
        double bay=max(x-shore, abs(z+130*sin(x*.003))-1190+min(0,x+2450)*.32);
        double ocean=x+5540+410*sin(z*.0016)+165*cos(z*.004);
        double water=min(bay,ocean);
        if (x < -2300 && water < 160) {
            double u=x+210*cos(z*.0028)+84*sin((x+z)*.006);
            double v=z+310*sin(x*.0021)-76*cos(z*.0077);
            double islet=sin(u*.007+v*.003)+cos(v*.008-u*.002)+.31*cos(x*.021+z*.014)
                    +.52*sin((x-z)*.0034)-.85*smooth((-x-5250)/1250.);
            water=max(water,(islet-1.42)*95);
        }
        double riverZ=-1610+163*sin(x*.0022)+72*sin(x*.006)-max(0,x-2900)*.30;
        double river=abs(z-riverZ)-54-19*sin(x*.005);
        double mouth=abs(x+2120+95*cos(z*.007))-98;
        return min(water,min(max(river,-2120.-x),max(mouth,max(-1900.-z,z+900.))));
    }

    static double density(int x,int z) {
        double town=1.3-hypot(x*.86,z)/3700;
        town=max(town,1.08-hypot(x-4260,z+2740)/1460);
        town=max(town,.9-hypot(x+3490,z-3030)/1490);
        town=max(town,.84-hypot(x-4080,z-3110)/1020);
        town=max(town,.72-hypot(x+4900,z-160)/840);
        town=max(town,.72-hypot(x-570,z+4740)/940);
        town=max(town,.71-hypot(x+250,z-4950)/1100);
        return clamp(town+.15*sin(x*.0031+z*.0014)+.09*cos(z*.005-x*.003),0.,1.);
    }

    static boolean snow(int x,int z) { return z < -3270+310*sin(x*.0014)+86*sin(x*.009); }
    static boolean dry(int x,int z) { return z>2050+280*sin(x*.002) && x>1750+335*cos(z*.0023); }

    static String district(int x,int z) {
        if (Estuary.radius(x,z)<=JOIN) return Estuary.district(x,z);
        if (coast(x,z)<0) return x < -2780 ? "Archipel" : "Port englouti";
        if (snow(x,z)) return "Hauts de givre";
        if (dry(x,z)) return "Salines rouges";
        if (x>2860 && z< -960) return "Forges mortes";
        if (x< -2620 && z<1500) return "Archipel";
        if (density(x,z)<.14) return "Canopée";
        if (z>2010) return "Les Vergers";
        if (x< -1152) return "Docks";
        if (x>1540 && z<660) return "Verre Noir";
        return z< -1152 ? "La Fracture" : "Faubourgs";
    }

    static Biome biome(int x,int z) {
        if (coast(x,z)<0) return x< -1600 ? Biome.OCEAN : Biome.RIVER;
        if (snow(x,z)) return Biome.SNOWY_TAIGA;
        if (dry(x,z)) return Biome.DESERT;
        if (coast(x,z)<30) return Biome.SWAMP;
        return density(x,z)<.35 ? Biome.FOREST : Biome.PLAINS;
    }

    static int relief(int x,int z) {
        double d=coast(x,z);
        if (d<0) return 61-(int)min(22,-d*.13);
        double ridge=smooth((-z-2150)/2650.)*(88+48*cos(x*.002+z*.001)+26*sin(z*.008));
        double hills=18+12*sin(x*.003+z*.0012)+7*cos(z*.0041)+5*sin(x*.012-z*.009);
        return 62+(int)round(smooth(d/213)*(max(5,hills)+ridge)+min(3.,d*.12));
    }

    public static String verify(org.bukkit.World world) {
        var city=CityLayout.of(world.getSeed(),true,true,3);
        for(var stop:STOPS) {
            int x=stop.x(), z=stop.z(), y=city.terrain().height(x,z);
            Estuary.check(city,world,x,y+1,z,org.bukkit.Material.LODESTONE,null);
            Estuary.check(city,world,x,y+2,z,org.bukkit.Material.BEACON,null);
        }
        var plan=ValleyRoads.PLAN;
        var homes=new java.util.BitSet();
        for(var s:plan.sites.all) {
            long h=s.key()^world.getSeed();
            int id=floorMod(h,20);
            if(s.use()!=ValleySites.Use.STREET || homes.get(id) || floorMod(h>>5,100)<28 ||
                    floorMod(h>>5,100)>=64 || district(s.x(),s.z()).equals("La Fracture")) continue;
            var frame=new Frame(null,s.x()-17,s.z()-17,35,35,s.front());
            int v=id%5==1?13:8;
            Estuary.check(city,world,frame.worldX(10,v),s.y()+1,frame.worldZ(10,v),org.bukkit.Material.BARREL,PlaceType.KITCHEN);
            Estuary.check(city,world,frame.worldX(14,7),s.y()+1,frame.worldZ(14,7),org.bukkit.Material.OAK_DOOR,null);
            homes.set(id);
        }
        if(homes.cardinality()!=20) throw new IllegalStateException("Plans absents "+homes);
        int checked=0;
        for(int i=0;i<plan.links.size();i+=31) {
            var l=plan.links.get(i);
            int a=(l.start()+l.end())/2,x=l.x(a),z=l.z(a),y=city.groundY(x,z);
            var data=org.bukkit.Bukkit.createChunkData(world);
            city.generate(data,x>>4,z>>4);
            var top=data.getType(x&15,y+1,z&15);
            if(!data.getType(x&15,y,z&15).isSolid() || !top.isAir() && top!=org.bukkit.Material.POLISHED_DEEPSLATE_SLAB
                    || !data.getType(x&15,y+2,z&15).isAir() || !data.getType(x&15,y+3,z&15).isAir())
                throw new IllegalStateException("Chaussée bloquée en "+x+","+y+","+z);
            checked++;
        }
        return STOPS.size()+" bornes, 20 plans habités et "+checked+" chaussées";
    }
}
