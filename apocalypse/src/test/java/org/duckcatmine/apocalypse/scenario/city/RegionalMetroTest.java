package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class RegionalMetroTest {
    @Test void throughServices() {
        assertEquals(60,MetroNetwork.stops(CityLayout.of(4242,true,true,3)).size());
        var stops=MetroNetwork.stops(CityLayout.of(4242,true,true,4));
        assertEquals(86,stops.size());
        for(var s:Valley.STOPS) assertEquals(1,stops.stream()
                .filter(p->p.lift() && p.x()==s.x() && p.z()==s.z() && p.name().equals(s.name())).count());
        for(var line:MetroNetwork.EXTENSIONS) {
            var hub=line.getFirst();
            assertEquals(1,MetroNetwork.ALL_TRANSFERS.stream().filter(t->t.from().equals(hub)||t.to().equals(hub)).count());
            for(var stop:line) {
                var legs=MetroTimetable.platforms(stop);
                assertEquals(2,legs.size(),stop.name());
                assertEquals(Set.of(line.get(Math.floorMod(line.indexOf(stop)-1,line.size())),line.get((line.indexOf(stop)+1)%line.size())),
                        Set.of(legs.getFirst().next(),legs.getLast().next()));
            }
        }
        for(var r:MetroNetwork.ALL_ROUTES) for(int i=0;i<r.tracks().size();i++) {
            var t=r.at(i);
            assertSame(t,MetroNetwork.track(t.x(),t.z()));
            assertEquals(1,Math.abs(t.x()-r.at(i+1).x())+Math.abs(t.z()-r.at(i+1).z()));
        }
    }
}
