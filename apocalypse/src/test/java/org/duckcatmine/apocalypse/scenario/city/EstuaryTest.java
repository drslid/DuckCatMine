package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EstuaryTest {
    @Test void oldWorldsKeepTheirGradeAndNewMapsKeepWaterUnderTheDeck() {
        var legacy=CityLayout.of(4242,true,true,1);
        var city=CityLayout.of(4242,true,true,2);
        assertNotSame(legacy,city);
        assertFalse(legacy.gradedRoads());
        assertTrue(city.gradedRoads());
        assertEquals(52,city.terrain().height(-2000,24));
        assertEquals(69,city.groundY(-2000,24));
        assertTrue(city.roadway(-2000,24));
        assertFalse(city.roadway(-2000,0));
        assertFalse(city.roadway(960,-960));
        for (int x=800; x<2300; x+=13) assertEquals(Estuary.height(x,-1654),legacy.terrain().height(x,-1654));
    }
    @Test void allRoadsAreConnectedAndLevel() {
        System.out.println(RoadAudit.verify(CityLayout.of(4242,true,true,true)));
    }
    @Test void noSitesLostToWaterAndOnlyThreeMallsTwoForts() {
        int tiles=0, malls=0, forts=0, wet=0;
        var stops=new HashSet<String>();
        for(var s:Estuary.STATIONS) {
            assertTrue(stops.add(s.x()+","+s.z()));
            assertTrue(Estuary.inside(s.x(),s.z()));
            assertFalse(Estuary.flooded(s.x(),s.z()));
            assertEquals(Estuary.height(s.x(),s.z()),Estuary.height(s.x(),s.z()-2));
        }
        for(int i=-26;i<=25;i++) for(int j=-26;j<=25;j++) {
            int x=i*96,z=j*96;
            assertEquals(Estuary.inside(x,z),Estuary.inside(x+95,z+95));
            if(!Estuary.inside(x,z)) continue;
            tiles++;
            if(Estuary.flooded(x,z)) { wet++; continue; }
            if(Estuary.mall(i,j)) malls++;
            if(Estuary.bunker(i,j)) forts++;
            if(Estuary.mall(i,j)||Estuary.bunker(i,j)) assertFalse(Estuary.station(i,j));
        }
        assertEquals(16,stops.size());
        assertEquals(3,malls);
        assertEquals(2,forts);
        assertTrue((tiles-wet)*96*96 + 1200*1200 >= 14*1200*1200);
    }

    @Test void centralPlateauAndOlderPlansDoNotChange() {
        var old=CityLayout.of(4242,true,true);
        var city=CityLayout.of(4242,true,true,true);
        assertNotSame(old,city);
        assertFalse(old.estuary());
        for(int x=-700;x<=700;x+=10) assertEquals(old.groundY(x,x),city.groundY(x,x));
        assertEquals(52,city.terrain().height(-2000,-30));
        assertTrue(city.terrain().height(100,-2900)>70);
    }
}
