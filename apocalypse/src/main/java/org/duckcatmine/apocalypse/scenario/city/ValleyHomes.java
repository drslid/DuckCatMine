package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.duckcatmine.apocalypse.scenario.city.RegionalDwelling.Interior;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** Street-facing single-storey houses. Wings meet a common hall from u=13 to 16. */
final class ValleyHomes {
    private ValleyHomes() {}
    static void build(Frame f,int y,Material wall,long seed,boolean snow,boolean rich,boolean modern) {
        build(f,y,wall,seed,snow,rich,Interior.current(modern));
    }
    static void build(Frame f,int y,Material wall,long seed,boolean snow,boolean rich,Interior interior) {
        int plan=Math.floorMod(seed,20), shape=plan%5, layout=plan/5;
        int left=shape==1 ? 12:7, right=shape==2 ? 13:7;
        int backLeft=shape==3?24:29, backRight=shape==4?23:29;
        Material floor=rich?DARK_OAK_PLANKS:snow?SPRUCE_PLANKS:BIRCH_PLANKS;
        // The wing setbacks leave an entry garden, a covered porch or a rear courtyard.
        for(int x=5;x<=28;x++) {
            int front=x<12?left:x>17?right:7;
            int back=x<12?backLeft:x>17?backRight:29;
            f.fill(x,y,front,x,y,back,B.of(floor));
            f.fill(x,y+1,front,x,y+4,back,B.AIR);
            f.fill(x,y+5,front-1,x,y+5,back+1,B.of(snow?SPRUCE_PLANKS:SMOOTH_STONE));
            if(snow) {
                int rise=Math.min(x-5,28-x)/2;
                f.fill(x,y+6,front-1,x,y+6+rise,front-1,B.of(SPRUCE_PLANKS));
                f.fill(x,y+6,back+1,x,y+6+rise,back+1,B.of(SPRUCE_PLANKS));
                f.fill(x,y+6+rise,front-1,x,y+6+rise,back+1,B.of(SNOW_BLOCK));
            }
            for(int z=front;z<=back;z++) {
                boolean end=z==front||z==back;
                if(!end && x!=5 && x!=28 && !(x==12 && (z<left || z>backLeft))
                        && !(x==17 && (z<right || z>backRight))) continue;
                f.fill(x,y+1,z,x,y+4,z,B.of(wall));
                if(Math.floorMod(CityLayout.mix(seed,x,z),7)==0)
                    f.set(x,y+1,z,B.of(MOSSY_STONE_BRICKS));
                if(end ? x%6>=1 && x%6<=4 && x!=28 : z%7>=2 && z%7<=4)
                    f.fill(x,y+2,z,x,y+3,z,B.of(rich?LIGHT_BLUE_STAINED_GLASS:GLASS));
            }
        }
        f.set(14,y+1,7,B.door(OAK_DOOR,NORTH,false,false));
        f.set(14,y+2,7,B.door(OAK_DOOR,NORTH,true,false));
        f.fill(13,y+1,29,14,y+2,29,B.AIR);
        f.fill(13,y,30,17,y,32,B.of(SPRUCE_PLANKS));
        f.fill(12,y+4,5,16,y+4,6,B.of(CUT_COPPER_SLAB));
        f.set(14,y+3,6,B.lantern(true));
        // Open kitchen, enclosed kitchen, study or through lounge.
        int split=17+layout;
        f.fill(6,y+1,split,12,y+4,split,B.of(STRIPPED_BIRCH_WOOD));
        f.fill(9,y+1,split,10,y+3,split,B.AIR);
        f.fill(12,y+1,split+1,12,y+4,backLeft-1,B.of(STRIPPED_BIRCH_WOOD));
        if(layout==1 || layout==3) {
            f.fill(12,y+1,left+1,12,y+4,split-1,B.of(STRIPPED_BIRCH_WOOD));
            f.fill(12,y+1,split-3,12,y+2,split-2,B.AIR);
        }
        if(layout>=2) {
            f.fill(17,y+1,right+1,17,y+4,18,B.of(BOOKSHELF));
            f.fill(17,y+1,15,17,y+2,16,B.AIR);
            f.fill(18,y+1,18,22,y+3,18,B.of(STRIPPED_OAK_WOOD));
            f.set(20,y+1,16,B.of(LECTERN));
            f.set(21,y+1,16,B.of(CARTOGRAPHY_TABLE));
        }
        f.fill(6,y+1,left+1,10,y+1,left+1,B.of(SMOOTH_QUARTZ));
        f.set(6,y+1,left+1,B.facing(SMOKER,SOUTH));
        f.set(7,y+1,left+1,B.of(CAULDRON));
        f.set(8,y+2,left+1,B.of(FLOWER_POT));
        stock(f,10,y,left+1,PlaceType.KITCHEN);
        f.fill(7,y+1,split-2,8,y+1,split-2,B.slab(OAK_SLAB,true));
        f.set(7,y+1,split-3,B.stairs(OAK_STAIRS,NORTH,false));
        for(int x=7;x<=(rich?8:7);x++) {
            f.set(x,y+1,backLeft-1,B.bed(rich?RED_BED:GRAY_BED,SOUTH,true));
            f.set(x,y+1,backLeft-2,B.bed(rich?RED_BED:GRAY_BED,SOUTH,false));
        }
        stock(f,10,y,backLeft-1,PlaceType.BEDROOM);
        f.set(10,y+2,backLeft-1,B.of(FLOWER_POT));
        f.fill(21,y+1,14,24,y+1,14,B.stairs(SPRUCE_STAIRS,NORTH,false));
        f.fill(24,y+1,19,24,y+4,backRight-1,B.of(WHITE_TERRACOTTA));
        f.fill(25,y+1,19,27,y+4,19,B.of(WHITE_TERRACOTTA));
        f.fill(24,y+1,20,24,y+2,20,B.AIR);
        f.set(27,y+1,backRight-1,B.of(CAULDRON));
        stock(f,25,y,backRight-1,PlaceType.BATHROOM);
        stock(f,18,y,backRight-1,PlaceType.HOUSE);
        f.fill(18,y+1,20,21,y+1,21,B.of(rich?CYAN_CARPET:BROWN_CARPET));
        if (interior.modern()) LivingRooms.wings(f,y,plan,left,right,split,backLeft,backRight,rich,snow);
        if (interior.furnished()) {
            var room=new EstuaryBlocks.Room(f,0,y,0);
            DomesticRooms.wings(room,plan,left,right,split,backLeft,backRight,rich,snow,interior);
            if(interior==Interior.V16) LivingRooms.reception(room,plan,right,rich,snow);
        }
        for(int z:new int[]{11,22}) f.set(15,y+4,z,B.lantern(true));
        f.fill(5,y+5,15,5,y+7,16,B.of(BRICKS));
        f.fill(4,y+1,14,4,y+3,16,B.of(OAK_LEAVES));
    }
    private static void stock(Canvas f,int x,int y,int z,PlaceType place) {
        f.container(x,y+1,z,B.facing(BARREL,UP),place);
    }
}
