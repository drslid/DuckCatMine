package org.duckcatmine.apocalypse.scenario.city;

import java.util.BitSet;
import java.util.EnumSet;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionalDwellingTest {
    @Test void seatAndBowlNeedAStandingPositionInFrontOnTheCorrectStorey() {
        for(var direction:new BlockFace[]{BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST}) {
            var plan=new BlueprintCanvas();
            var frame=new Frame(plan,-32,45,35,35,direction);
            frame.decor(25,65,21,"toilet",BlockFace.EAST);
            frame.decor(22,65,15,"sofa",BlockFace.EAST);
            plan.decor.forEach((p,decor)->{
                int x=decor.model().equals("toilet")?25:22,z=x==25?21:15;
                Pos front=new Pos(frame.worldX(x+1,z),65,frame.worldZ(x+1,z));
                Pos side=new Pos(frame.worldX(x,z+1),65,frame.worldZ(x,z+1));
                assertTrue(RegionalAccess.face(Set.of(front),p,decor.facing()));
                assertFalse(RegionalAccess.face(Set.of(side,new Pos(front.x(),70,front.z())),p,decor.facing()));
            });
            assertEquals(2,plan.decor.size());
        }
    }

    @Test void kitchensAndBathroomsFollowStreetFacingSetbacksAndShiftedStoreys() {
        var city=CityLayout.of(4242,true,true,6);
        var plans=new BitSet();
        var fronts=EnumSet.noneOf(BlockFace.class);
        int flats=0,shifted=0,shops=0;
        for(var site:ValleyRoads.PLAN.sites.all) {
            if(site.use()!=ValleySites.Use.STREET) continue;
            var lot=RegionalDwelling.at(city,site.x(),site.z());
            assertNotNull(lot);
            assertEquals(ValleySites.activity(site,city),lot.ground());
            var f=lot.frame(null);
            long seed=site.key()^city.seed();
            int y=site.y()+1;
            if(lot.villa()) {
                int plan=Math.floorMod(seed,20);
                plans.set(plan);
                fronts.add(site.front());
                assertEquals(1,lot.levels());
                verify(city,f,7,y,plan%5==1?13:8,true,true);
                verify(city,f,27,y,plan%5==4?22:28,true,true);
                verify(city,f,27,y,20,false,false);  // shower
                verify(city,f,25,y,plan%5==4?21:22,false,false); // toilet
            } else {
                for(int level=0;level<lot.levels();level++) {
                    int u=5+(lot.broken()?Math.min(level,3):0);
                    boolean home=level>0 || lot.ground()==PlaceType.HOUSE;
                    if(home) flats++;
                    else shops++;
                    if(u>5) shifted++;
                    verify(city,f,u+3,y+5*level,8,home,false);
                    verify(city,f,u+12,y+5*level,7+EstuaryBlocks.depth(seed)-2,home,home);
                    verify(city,f,u+14,y+5*level,7+EstuaryBlocks.depth(seed)-2,false,false);
                }
            }
        }
        assertEquals(20,plans.cardinality());
        assertEquals(4,fronts.size());
        assertTrue(flats>0 && shifted>0 && shops>0);
    }

    private static void verify(CityLayout city,Frame f,int u,int y,int v,boolean hook,boolean bowl) {
        int x=f.worldX(u,v),z=f.worldZ(u,v);
        assertEquals(hook,LivingRooms.basin(city,x,y,z,true));
        assertEquals(bowl,LivingRooms.basin(city,x,y,z,false));
        assertFalse(LivingRooms.basin(city,x,y+1,z,true));
    }

    @Test void innerPlotsRespectPreviousGenerationsNegativeCoordinatesAndShops() {
        var city=CityLayout.of(-8624,true,true,6);
        var legacy=CityLayout.of(-8624,true,true,1);
        assertNull(RegionalDwelling.at(city,0,0));
        assertNull(RegionalDwelling.at(city,-12*96+21,4*96+21)); // mall
        assertNull(RegionalDwelling.at(city,9*96+21,-10*96+21)); // NEXUS
        int plots=0;
        for(int i=-12;i<12;i++) for(int j=-12;j<12;j++) for(int k=0;k<4;k++) {
            int x=i*96+21+32*(k%2),z=j*96+21+32*(k/2);
            var lot=RegionalDwelling.at(city,x,z);
            if(lot==null) continue;
            assertEquals(lot,RegionalDwelling.at(legacy,x,z));
            assertNull(RegionalDwelling.at(city,x+25,z));
            int y=lot.y()+1;
            boolean home=lot.ground()==PlaceType.HOUSE || lot.ground()==PlaceType.BEDROOM;
            assertEquals(home,LivingRooms.basin(city,x+3,y,z+1,true));
            assertFalse(LivingRooms.basin(legacy,x+3,y,z+1,true));
            assertEquals(home,LivingRooms.basin(legacy,x+12,y,z+EstuaryBlocks.depth(lot.seed())-2,false));
            plots++;
        }
        assertTrue(plots>500);
    }
}
