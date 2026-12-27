package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ValleyTest {
    @Test void regionalLayout() {
        var city=CityLayout.of(4242,true,true,3);
        var plan=ValleyRoads.PLAN;
        System.out.println("VALLEY "+plan.links.size()+" links "+plan.sites.all.size()+" sites");
        assertTrue(city.valley());
        assertEquals(22,city.stations().size());
        for(var site:plan.sites.all) {

            for(int x=site.x()-site.radius();x<=site.x()+site.radius();x++) for(int z=site.z()-site.radius();z<=site.z()+site.radius();z++) {
                if(plan.at(x,z)!=0) fail("road through "+site+" at "+x+","+z);
                if(site.use()!=ValleySites.Use.PORT && city.terrain().height(x,z)!=site.y())
                    fail("uneven "+site+" at "+x+","+z+" y="+city.terrain().height(x,z));
            }
        }
    }
    @Test void roadContinuity() {
        var city=CityLayout.of(4242,true,true,3);
        int half=Valley.HALF,width=2*half;
        var cells=new java.util.BitSet(width*width);
        for(int z=-half;z<half;z++) for(int x=-half;x<half;x++)
            if(city.roadway(x,z)) cells.set((z+half)*width+x+half);
        int[] queue=new int[cells.cardinality()];
        int[] delta={1,-1,width,-width};
        int start=cells.nextSetBit(0);
        queue[0]=start;
        cells.clear(start);
        int tail=1;
        for(int i=0;i<tail;i++) for(int d:delta) {
            int n=queue[i]+d;
            if(cells.get(n)) {
                cells.clear(n);
                queue[tail++]=n;
            }
        }
        int first=cells.nextSetBit(0);
        System.out.println("VALLEY "+tail+"/"+queue.length+" first disconnected "+(first%width-half)+","+(first/width-half));
        assertEquals(queue.length,tail);
        for(var l:ValleyRoads.PLAN.links) for(int a=l.start();a<=l.end();a++) {
            int x=l.x(a),z=l.z(a);
            if(Math.abs(l.level(a)-l.level(a+1))>1) fail("slope "+x+","+z);
            for(int d=-3;d<=3;d++) {
                int u=x+(l.east()?0:d),v=z+(l.east()?d:0);
                if(!city.roadway(u,v) || city.groundY(u,v)!=l.level(a)) fail("crossfall "+u+","+v);
            }
        }
    }
}
