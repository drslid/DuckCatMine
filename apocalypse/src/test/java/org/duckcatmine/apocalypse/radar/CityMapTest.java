package org.duckcatmine.apocalypse.radar;

import org.duckcatmine.apocalypse.scenario.city.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CityMapTest {
    @Test void everyMetroAndExpressEntryAndThePublicServicesAreMapped() {
        var city=CityLayout.of(4242,true,true,3);
        var addresses=new CityDirectory(city).addresses();
        for(var stop:MetroNetwork.STOPS)
            assertTrue(addresses.stream().anyMatch(a->a.kind().equals("metro") && a.x()==stop.entryX()
                    && a.z()==stop.entryZ() && a.label().equals(stop.accessLabel())));
        assertEquals(22,addresses.stream().filter(a->a.kind().equals("express")).count());
        assertEquals(3,addresses.stream().filter(a->a.label().equals("Horizon")).count());
        assertFalse(addresses.stream().anyMatch(a->a.kind().equals("bunker")));
        for(var kind:new String[]{"hospital","pharmacy","clothing","supermarket","gas_station","armory","police"})
            assertTrue(addresses.stream().anyMatch(a->a.kind().equals(kind)),kind);
        for(var f:CityMap.Filter.values()) assertTrue(addresses.stream().anyMatch(f::accepts),f.name());
        var old=new CityDirectory(CityLayout.of(4242,true,true,2));
        assertEquals(16,old.addresses().stream().filter(a->a.kind().equals("express")).count());
    }

    @Test void playerAlwaysFitsBetweenTheLegendsAtEveryScale() {
        var city=CityLayout.of(4242,true,true,3);
        for(var page:CityMap.Page.values()) for(int x=-7680;x<=7680;x++) {
            var v=CityMap.View.at(page,CityMap.Filter.TOUS,x,-x,city);
            assertTrue(v.col(x)>=4 && v.col(x)<=123 && v.row(-x)>=14 && v.row(-x)<=113);
        }
    }
}
