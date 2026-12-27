package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SeaportTest {
    @Test void docksDoNotDisplaceAnExistingSiteOrTheBridge() {
        var city=CityLayout.of(4242,true,true,5);
        assertFalse(CityLayout.of(4242,true,true,4).harbour());
        assertTrue(city.harbour() && city.regionalMetro() && city.valley());
        assertEquals(5,Seaport.FLEET.size());
        for(int x=-2156;x<=-1943;x++) for(int z=-40;z<=-22;z++) openWater(city,x,z);
        int end=Integer.MIN_VALUE;
        for(var s:Seaport.FLEET) {
            assertTrue(s.x()-s.beam()-5>end);
            end=s.x()+s.beam();
            for(int x=s.x()-s.beam()-5;x<=end;x++) for(int z=-42-s.length();z<=-41;z++) openWater(city,x,z);
        }
        for(int x=Seaport.ENTRY-2;x<=Seaport.ENTRY+2;x++)
            assertEquals(70,EstuaryRoads.y(ValleyRoads.PLAN.at(x,-8)));
    }
    private static void openWater(CityLayout city,int x,int z) {
        if(city.terrain().height(x,z)>55 || ValleyRoads.PLAN.at(x,z)!=0 || ValleyRoads.PLAN.sites.reserved(x,z)
                || Metro.overTube(x,z)) fail("Quai ou bateau hors du bassin "+x+","+z);
        assertTrue(Seaport.near(x&~15,z&~15));
    }
}
