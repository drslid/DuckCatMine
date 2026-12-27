package org.duckcatmine.apocalypse.scenario.city;

import java.util.BitSet;
import static org.duckcatmine.apocalypse.scenario.city.EstuaryRoads.*;

/** Offline: prove four-way reachability over the whole playable square, not a sample of intersections.
 * Uses the same road/ground queries as navigation. Never reads or loads live chunks. */
final class RoadAudit {
    private static final int HALF = 3840, STRIDE = 2*HALF+2;
    private static final int[] STEP = {1,-1,STRIDE,-STRIDE};

    static String verify(CityLayout city) {
        if (!city.estuary() || city.streets()==null) throw new IllegalArgumentException("Plan Estuaire moderne requis");
        BitSet roads = new BitSet(STRIDE*STRIDE);
        int decks=0, rises=0;
        for (int z=-HALF; z<HALF; z++) for (int x=-HALF; x<HALF; x++) {
            if (!city.roadway(x,z)) continue;
            roads.set((z+HALF+1)*STRIDE+x+HALF+1);
            int y=city.groundY(x,z);
            if (Estuary.flooded(x,z)) {
                if (!deck(cell(x,z)) || y<=Terrain.WATER_Y) fail("Route noyée",x,z);
                decks++;
            }
            if (city.roadway(x-1,z) && Math.abs(y-city.groundY(x-1,z))>1
                    || city.roadway(x,z-1) && Math.abs(y-city.groundY(x,z-1))>1) fail("Marche",x,z);
            if (Math.abs(x-960)<32 && Math.abs(z+960)<32) fail("Route dans NEXUS",x,z);
        }
        for (Span s:PLAN.spans()) {
            int lastRise=s.start()-5;
            for (int a=s.start();a<=s.end();a++) {
                int centre=s.centre(a);
                if (a>s.start() && s.level(a)!=s.level(a-1)) {
                    if (a-lastRise < 4) fail("Pente trop forte",s.east()?a:centre,s.east()?centre:a);
                    lastRise=a;
                    rises++;
                }
                for (int d=-5;d<=5;d++) {
                    int x=s.east()?a:centre+d, z=s.east()?centre+d:a;
                    if (city.groundY(x,z)!=s.level(a)) fail("Dévers",x,z);
                    if (Math.abs(d)<=3 && !city.roadway(x,z)) fail("Voie coupée",x,z);
                }
                if (a==s.start() || a==s.end()) {
                    int x=s.east()?a:centre, z=s.east()?centre:a;
                    int dir=a==s.start()?-1:1;
                    if (!crossing(cell(x,z)) && !(x==960 && z==-928)
                            && !city.roadway(x+(s.east()?dir:0),z+(s.east()?0:dir))) fail("Impasse",x,z);
                }
            }
        }
        int total=roads.cardinality();
        int[] queue=new int[total];
        int start=roads.nextSetBit(0);
        queue[0]=start;
        roads.clear(start);
        int n=1;
        for (int i=0;i<n;i++) for (int delta:STEP) {
            int next=queue[i]+delta;
            if (roads.get(next)) {
                roads.clear(next);
                queue[n++]=next;
            }
        }
        int orphan=roads.nextSetBit(0);
        if (orphan>=0) fail((total-n)+" cases isolées",orphan%STRIDE-HALF-1,orphan/STRIDE-HALF-1);
        return "AUDIT 7680 x 7680 : "+n+" cases reliées, "+decks+" sur pont, "+rises+" transitions, "+PLAN.spans().size()+" tronçons";
    }

    private static void fail(String error,int x,int z) {
        throw new IllegalStateException(error+" en "+x+","+z);
    }
}
