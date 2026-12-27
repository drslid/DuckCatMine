package org.duckcatmine.apocalypse.scenario.city;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ValleyServicesTest {
    @Test void supplyCoverageUsesOnlyReservedFrontages() {
        for(long seed:new long[]{4242,-18263}) {
            var city=CityLayout.of(seed,true,true,6);
            var prior=CityLayout.of(seed,true,true,5);
            assertTrue(prior.services().entrances().isEmpty());
            assertTrue(city.harbour() && city.regionalMetro());
            var menu=city.services().nearest(-2740,1380);
            assertEquals(menu.size(),menu.stream().map(CityLayout.Landmark::kind).distinct().count());
            for(var p:menu) assertTrue(city.services().entrances().stream().filter(m->m.kind().equals(p.kind()))
                    .noneMatch(m->Math.hypot(m.x()+2740,m.z()-1380)<Math.hypot(p.x()+2740,p.z()-1380)));
            var actual=new HashSet<>(city.services().entrances());
            assertEquals(actual.size(),city.services().entrances().size());
            var types=new EnumMap<PlaceType,Integer>(PlaceType.class);
            Map<String,List<PlaceType>> districts=new HashMap<>();
            int streets=0;
            for(var s:ValleyRoads.PLAN.sites.all) {
                if(s.use()!=ValleySites.Use.STREET) continue;
                streets++;
                assertEquals(ValleySites.activity(s,s.key()^seed),ValleySites.activity(s,prior));
                var shop=ValleySites.activity(s,city);
                districts.computeIfAbsent(Math.floorDiv(s.x(),768)+","+Math.floorDiv(s.z(),768),k->new ArrayList<>()).add(shop);
                if(shop==PlaceType.HOUSE) continue;
                var f=new Frame(null,s.x()-17,s.z()-17,35,35,s.front());
                assertTrue(actual.remove(new CityLayout.Landmark(shop.id(),ValleyServices.label(shop),f.worldX(14,6),f.worldZ(14,6))));
                types.merge(shop,1,Integer::sum);
            }
            assertTrue(actual.isEmpty());
            int shops=city.services().entrances().size();
            assertTrue(shops>streets*.40 && shops<streets*.5);
            assertTrue(types.size()>=22);
            assertEquals(types.get(PlaceType.HOSPITAL).intValue(),city.services().clinics().size());
            assertEquals(types.get(PlaceType.BANK).intValue(),city.services().banks().size());
            assertEquals(types.get(PlaceType.CLOTHING).intValue(),city.services().clothing().size());
            for(var group:districts.values()) {
                assertTrue(group.contains(PlaceType.SUPERMARKET));
                if(group.size()>=3) assertTrue(group.contains(PlaceType.HOSPITAL));
                if(group.size()>=5) assertTrue(group.contains(PlaceType.GAS_STATION));
                if(group.size()>=7) assertTrue(group.contains(PlaceType.BANK));
            }
            System.out.println("VALLEY SERVICES "+shops+" / "+streets+" · "+districts.size()+" zones · "+types);
        }
    }
}
