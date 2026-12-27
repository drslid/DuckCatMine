package org.duckcatmine.apocalypse.items;

import java.util.*;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExpeditionTest {
    @Test void collectionsReachableWithStableVolumeIds() {
        var found=new HashSet<String>();
        var random=new Random(4242);
        for(var p:PlaceType.values()) for(int i=0;i<5000;i++) found.add(Expedition.find(p,random));
        assertEquals(30,new HashSet<>(Expedition.SUITS).size());
        for(int i=0;i<30;i++) for(int j=0;j<4;j++) assertTrue(found.contains(Expedition.id(i,j)));
        for(var skill:Skill.values()) for(int i=1;i<=8;i++) {
            String id=skill.manualId()+"_vol"+i;
            assertTrue(found.contains(id));
            assertEquals(skill,Skill.fromManual(id));
        }
        assertTrue(found.containsAll(List.of("thermal","backpack","cart","bunker_plan","laser_red","marksman")));
    }
}
