package org.duckcatmine.apocalypse.items;

import java.util.*;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExpeditionTest {
    @Test void packIsPrivateToObserversWhoCanSeeTheWearer() {
        UUID owner = UUID.randomUUID(), observer = UUID.randomUUID();
        assertFalse(Expedition.packVisible(owner, UUID.fromString(owner.toString()), true));
        assertFalse(Expedition.packVisible(owner, observer, false));
        assertTrue(Expedition.packVisible(owner, observer, true));
    }

    @Test void packFollowsCurrentBodyRatherThanPreviousPositionOrCamera() {
        var player = new org.bukkit.Location(null, 10, 70, -5, 180f, 90f);
        var before = Expedition.packPosition(player, 0, false);
        assertEquals(-5.36, before.getZ(), 1e-6);
        assertEquals(71.04, before.getY(), 1e-6);
        assertEquals(90f, player.getPitch());
        player.add(4, 1, 3);
        var after = Expedition.packPosition(player, 90, true);
        assertEquals(14.36, after.getX(), 1e-6);
        assertEquals(-2, after.getZ(), 1e-6);
        assertEquals(71.83, after.getY(), 1e-6);
        assertEquals(0f, after.getPitch());
    }
    @Test void parachuteOpensOnlyOnLongFallsAndFinishesTheLastDescent() {
        assertFalse(ParachuteService.deploy(2.49));
        assertTrue(ParachuteService.deploy(2.5));
        var flight = new ParachuteService.Flight(80, 1);
        assertFalse(flight.due(70.01));
        assertTrue(flight.due(70));
        flight.update(0);
        assertFalse(flight.due(20));
    }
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
        assertTrue(found.containsAll(List.of("parachute","thermal","backpack","cart","bunker_plan","laser_red","marksman")));
    }
}
