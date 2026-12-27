package org.duckcatmine.apocalypse.radar;

import org.duckcatmine.apocalypse.scenario.city.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CityMapTest {
    @Test void cursorWrapsAtNorthAndSnapsToAPrintedAddress() {
        var view=new CityMap.View(CityMap.Page.QUARTIER,CityMap.Filter.TOUS,-64,128,2);
        var aim=new CityMap.Aim(view,179,10,7680);
        var cursor=aim.move(-178,6);
        assertEquals(new CityMap.Cursor(70,56),cursor);
        assertEquals(new CityDirectory.Address("pin","Repère",-52,112),aim.select(cursor,java.util.List.of()));
        var hospital=new CityDirectory.Address("hospital","Hôpital",-49,110);
        assertSame(hospital,aim.select(cursor,java.util.List.of(hospital)));
        assertEquals(new CityMap.Cursor(3,112),aim.move(110,90));
    }

    @Test void regionalTargetsAreInsideTheBorderAndKeepTheirOwnIcon() {
        var view=new CityMap.View(CityMap.Page.REGION,CityMap.Filter.TOUS,0,0,156);
        var aim=new CityMap.Aim(view,0,0,7680);
        assertNull(aim.select(aim.move(40,0),java.util.List.of()));
        var port=new CityDirectory.Address("harbour","Port des Brisants",-2052,-6);
        assertSame(port,aim.select(aim.move(-6,0),java.util.List.of(port)));
        var target=new Gps.Pin(Gps.Icon.PLAN,port.label(),port.x(),port.z());
        assertSame(target,Gps.nearest(java.util.List.of(new Gps.Pin(Gps.Icon.SOINS,"Clinique",1,1),target),Gps.Icon.PLAN));
    }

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
