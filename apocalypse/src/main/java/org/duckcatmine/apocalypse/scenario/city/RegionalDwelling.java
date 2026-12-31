package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import static org.duckcatmine.apocalypse.scenario.city.PlaceType.*;

/** The same footprint feeds new chunks, tap lookups and one-time furnishing of existing homes. */
record RegionalDwelling(int x, int y, int z, BlockFace front, long seed, Material wall,
                         PlaceType ground, int levels, boolean broken, boolean villa,
                         boolean snow, boolean rich, boolean valley) {
    private int size() { return valley ? 35 : 25; }
    private int u() { return valley ? 5 : 0; }
    private int v() { return valley ? 7 : 0; }

    Frame frame(Canvas out) { return new Frame(out,x,z,size(),size(),front); }
    boolean residential() { return ground == HOUSE || ground == BEDROOM || levels > 1; }

    CityLayout.Placement bounds() {
        return new CityLayout.Placement(villa ? CityLayout.Kind.HOUSE_LARGE : CityLayout.Kind.APARTMENT,
                x,z,size(),size(),front,seed,y);
    }

    enum Interior {
        LEGACY, V14, V15, V16;

        static Interior current(boolean harbour) { return harbour ? V16 : LEGACY; }
        boolean modern() { return this!=LEGACY; }
        boolean furnished() { return this==V15 || this==V16; }
    }

    void build(Frame frame, Interior interior) {
        if (villa) ValleyHomes.build(frame,y,wall,seed,snow,rich,interior);
        else EstuaryBlocks.build(frame,u(),y,v(),wall,ground,levels,seed,broken,interior);
    }

    boolean basin(int x,int y,int z,boolean hook,boolean modern) {
        int h=y-this.y-1;
        if (h<0 || h%5!=0 || h/5>=levels || h==0 && ground!=HOUSE && ground!=BEDROOM) return false;
        // A freestanding bowl existed only in the two wings and beside the bathroom stock.
        // Never promote the old workshops’ cauldrons or a player-built kitchen sink.
        if (hook && !modern) return false;
        Frame f=frame(null);
        if (villa) {
            if (h!=0) return false;
            int shape=Math.floorMod(seed,20)%5;
            return at(f,x,z,7,shape==1 ? 13 : 8) || at(f,x,z,27,shape==4 ? 22 : 28);
        }
        int a=u()+(broken ? Math.min(h/5,3) : 0);
        return (hook && at(f,x,z,a+3,v()+1)) || at(f,x,z,a+12,v()+EstuaryBlocks.depth(seed)-2);
    }

    private static boolean at(Frame f,int x,int z,int u,int v) {
        return f.worldX(u,v)==x && f.worldZ(u,v)==z;
    }

    /** At most one regional building can own this column. No chunks or block data needed. */
    static RegionalDwelling at(CityLayout city,int x,int z) {
        if (city.valley() && ValleySites.outer(x,z)) {
            for (var site:ValleyRoads.PLAN.sites.near(x,z))
                if (site.use()==ValleySites.Use.STREET && site.gap(x,z)<=0)
                    return ValleySites.dwelling(site,site.key()^city.seed(),city);
            return null;
        }
        if (!city.estuary() || !Estuary.inside(x,z) || Estuary.flooded(x,z)) return null;
        int i=Math.floorDiv(x,96), j=Math.floorDiv(z,96);
        if (Estuary.reserved(i,j) || Estuary.station(i,j) || Estuary.mall(i,j) || Estuary.bunker(i,j)) return null;
        int a=Math.floorMod(x,96)-21,b=Math.floorMod(z,96)-21;
        if(a<0 || b<0 || a>=57 || b>=57 || a%32>=25 || b%32>=25) return null;
        return Estuary.dwelling(i,j,a/32+2*(b/32),CityLayout.mix(city.seed(),i,j));
    }
}
