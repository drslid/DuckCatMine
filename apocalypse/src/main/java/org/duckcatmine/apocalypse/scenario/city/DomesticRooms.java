package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.EstuaryBlocks.Room;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** Fit-out shared by street-facing houses and the flats over shops. Coordinates are local to a storey. */
final class DomesticRooms {
    private DomesticRooms() {}

    static void object(Room r,int x,int y,int z,String model,BlockFace face) {
        r.c().decor(r.x()+x,r.y()+y,r.z()+z,model,face);
    }

    private static void door(Room r,int x,int z,BlockFace face) {
        for(int i=1;i<=2;i++)
            r.c().set(r.x()+x,r.y()+i,r.z()+z,B.door(BIRCH_DOOR,face,i==2,false));
    }

    private static void tap(Room r,int x,int z,BlockFace face) {
        // Mount the hook on a solid backsplash, even where an old bay window met the sink.
        r.at(x-face.getModX(),2,z-face.getModZ(),QUARTZ_BRICKS);
        r.at(x,1,z,CAULDRON);
        r.c().set(r.x()+x,r.y()+2,r.z()+z,B.facing(TRIPWIRE_HOOK,face));
        object(r,x,2,z,"sink",face);
    }

    private static void refrigerator(Room r,int x,int z) {
        r.box(x,1,z,1,2,1,IRON_BLOCK);
        r.at(x,3,z,SMOOTH_QUARTZ_SLAB);
        for(int i=1;i<=2;i++)
            r.c().set(r.x()+x,r.y()+i,r.z()+z+1,B.open(IRON_TRAPDOOR,SOUTH,true));
    }

    private static void cooker(Room r,int x,int z) {
        r.at(x,2,z,AIR);
        r.at(x,3,z,POLISHED_DEEPSLATE_SLAB);
        r.at(x,4,z,POLISHED_BLACKSTONE_BRICKS);
    }

    private static void bathroom(Room r,int sinkX,int end,int showerX,int showerZ,int wcX,int wcZ,BlockFace wcFace) {
        tap(r,sinkX,end,sinkX==12?EAST:NORTH);
        r.at(sinkX,3,end,LIGHT_BLUE_STAINED_GLASS);
        r.at(sinkX,4,end,SMOOTH_QUARTZ_SLAB);
        // Keep two clear blocks for the ceramic bowl and shower enclosure in the pack.
        r.at(wcX,0,wcZ,QUARTZ_BLOCK);
        r.box(wcX,1,wcZ,1,2,1,AIR);
        int backX=wcX-wcFace.getModX(),backZ=wcZ-wcFace.getModZ();
        r.box(backX,1,backZ,1,2,1,SMOOTH_QUARTZ);
        r.at(wcX,3,wcZ,QUARTZ_SLAB);
        object(r,wcX,1,wcZ,"toilet",wcFace);
        r.at(showerX,0,showerZ,POLISHED_DIORITE);
        r.box(showerX,1,showerZ,1,2,1,AIR);
        r.box(showerX+1,2,showerZ,1,2,1,WHITE_STAINED_GLASS);
        r.at(showerX,3,showerZ,IRON_TRAPDOOR);
        object(r,showerX,1,showerZ,"shower",WEST);
    }

    static void wings(Room r,int plan,int left,int right,int split,int back,int end,boolean rich,boolean snow,
                      RegionalDwelling.Interior interior) {
        int front=left+1,layout=plan/5;
        Material cupboards=rich ? QUARTZ_PILLAR : snow ? STRIPPED_SPRUCE_WOOD : STRIPPED_BIRCH_WOOD;
        // The narrowest kitchen has only four rows. Nothing enters the double doorway at 9–10.
        tap(r,7,front,SOUTH);
        cooker(r,6,front);
        // The old chimney had a second smoker directly in front of the stove.
        r.box(6,1,front+1,1,2,1,AIR);
        r.box(8,3,front,3,1,1,cupboards);
        r.box(8,2,front,2,1,1,AIR);
        object(r,8,2,front,"toaster",SOUTH);
        object(r,9,2,front,"microwave",SOUTH);
        refrigerator(r,11,front);
        if(split-front>=6) {
            r.at(6,1,front+2,SMOOTH_QUARTZ);
            object(r,6,2,front+2,"coffee",EAST);
            r.at(6,3,front+2,cupboards);
        }
        if(split-front>=8) {
            if(snow) r.at(6,1,front+3,COMPOSTER);
            else object(r,6,1,front+3,"bin",EAST);
        }
        if(split-front==4) r.at(7,1,front+1,AIR); // a recessed porch leaves just one step to the sink
        if(split-front>=4) {
            r.at(8,2,split-2,AIR);
            object(r,8,2,split-2,"dishes",interior==RegionalDwelling.Interior.V16?EAST:NORTH);
        }
        // Keep both bed halves, the chest and the two-block bedroom entrance.
        r.box(6,2,back,4,1,1,cupboards);
        if(!rich) r.box(6,1,back-2,1,2,1,AIR);
        r.at(rich?9:6,2,back-1,AIR);
        object(r,rich?9:6,2,back-1,"bedside",NORTH);
        r.c().set(r.x()+8,r.y()+4,r.z()+back-2,B.lantern(true));
        if(back-split>7) {
            r.box(6,1,back-5,1,3,2,cupboards);
            for (int h=1;h<=2;h++) for (int z=back-5;z<=back-4;z++)
                r.c().set(r.x()+7,r.y()+h,r.z()+z,B.open(SPRUCE_TRAPDOOR,EAST,true));
            if(layout%2==0) {
                r.box(11,1,back-5,1,1,2,SPRUCE_PLANKS);
                r.at(11,2,back-5,LANTERN);
                r.at(11,2,back-4,FLOWER_POT);
            }
        }
        // Bathroom and utility room. The rear courtyard cuts the room from nine rows to three.
        door(r,24,20,EAST);
        int wc=end==23?21:22;
        bathroom(r,27,end-1,27,20,25,wc,EAST);
        r.at(25,3,end-1,SMOOTH_QUARTZ_SLAB);
        if(end>23) {
            r.box(27,1,21,1,2,1,WHITE_STAINED_GLASS);
            r.box(25,1,25,1,1,2,WHITE_CONCRETE);
            r.at(25,2,25,WHITE_CARPET);
            r.at(25,2,26,LIGHT_BLUE_CARPET);
            r.at(27,1,23,QUARTZ_BLOCK);
            r.at(27,1,26,QUARTZ_BLOCK);
            r.box(27,1,24,1,1,2,LIGHT_BLUE_STAINED_GLASS);
            r.box(28,2,24,1,2,2,WHITE_STAINED_GLASS);
            r.box(26,1,24,1,1,2,LIGHT_GRAY_CARPET);
        }
        // The rear study faces a real terrace door rather than an open hole in the perimeter.
        r.box(13,1,29,2,3,1,SPRUCE_PLANKS);
        door(r,14,29,SOUTH);
        r.at(13,2,29,GLASS);
        if(right==7) {
            object(r,21,2,8,"radio",SOUTH);
            if(rich) {
                r.box(20,1,11,4,1,1,QUARTZ_BRICKS);
                object(r,22,2,11,"dishes",NORTH);
                r.at(23,2,11,POTTED_AZALEA_BUSH);
            }
        }
    }

    static void flat(Room r,int w,int d,int plan,int split,boolean ruin,boolean besideStairs) {
        int depth=7+plan/5;
        // A breached corner keeps its kitchen wall and a low parapet on the exposed edge.
        if(ruin) {
            r.box(0,1,0,5,4,1,CRACKED_STONE_BRICKS);
            r.box(0,1,1,1,4,1,TUFF_BRICKS);
            r.box(0,1,2,1,1,2,MOSSY_STONE_BRICKS);
            r.box(2,3,0,2,1,1,GRAY_STAINED_GLASS);
        }
        cooker(r,1,1);
        r.c().set(r.x()+1,r.y()+1,r.z()+1,B.facing(FURNACE,SOUTH));
        r.c().set(r.x()+2,r.y()+1,r.z()+1,B.facing(SMOKER,SOUTH));
        tap(r,3,1,SOUTH);
        r.at(4,2,1,AIR);
        object(r,4,2,1,"microwave",SOUTH);
        r.box(4,3,1,2,1,1,plan%2==0?STRIPPED_BIRCH_WOOD:STRIPPED_DARK_OAK_WOOD);
        // The two returns stop short of the cellar access at (6, 4).
        r.box(1,1,3,1,1,2,SMOOTH_QUARTZ);
        object(r,1,2,3,"toaster",EAST);
        object(r,1,2,4,"coffee",EAST);
        object(r,1,1,5,"bin",EAST);
        refrigerator(r,6,1);
        if(!ruin) {
            r.at(4,2,4,AIR);
            object(r,4,2,4,"dishes",SOUTH);
        }
        // Close off the old gap behind the bed. The stair core remains independent of the shifted façade.
        r.box(split,1,d-4,1,4,3,STRIPPED_BIRCH_WOOD);
        r.box(split,1,depth+1,1,2,1,STRIPPED_BIRCH_WOOD);
        if(besideStairs) r.box(split,1,depth+2,1,2,1,STRIPPED_BIRCH_WOOD);
        else door(r,split,depth+2,WEST);
        r.box(3,1,depth,1,2,1,STRIPPED_BIRCH_WOOD);
        door(r,2,depth,SOUTH);
        r.at(1,2,d-2,AIR);
        r.box(1,1,d-4,1,2,1,AIR);
        object(r,1,2,d-2,"bedside",NORTH);
        r.box(1,1,d-5,1,3,1,STRIPPED_DARK_OAK_WOOD);
        r.box(1,2,d-1,3,1,1,STRIPPED_OAK_WOOD);
        // Glass, tile, medicine cabinet and a separate sanitary door facing the consultation desk.
        r.box(12,1,d-5,w-13,4,1,WHITE_TERRACOTTA);
        r.box(12,3,d-5,w-13,1,1,WHITE_STAINED_GLASS);
        door(r,13,d-5,SOUTH);
        // The pharmacy already occupies (12,d-3), so use the west wall for the tap.
        r.box(13,1,d-2,1,2,1,AIR);
        bathroom(r,12,d-2,w-2,d-4,14,d-2,NORTH);
        r.at(12,3,d-3,QUARTZ_SLAB);
        if(w>=19) {
            r.at(w-4,1,d-4,QUARTZ_BLOCK);
            r.at(w-4,2,d-4,WHITE_CARPET);
            r.box(w-2,1,d-2,1,1,1,WHITE_CONCRETE);
            r.at(w-2,2,d-2,LIGHT_BLUE_CARPET);
        }
        if(w==21) {
            r.box(15,1,d-2,3,1,1,QUARTZ_BLOCK);
            r.at(16,1,d-2,LIGHT_BLUE_STAINED_GLASS);
        }
        int v=4+plan/5;
        r.box(w-2,2,v+1,1,2,2,BLACK_CONCRETE);
        r.at(w-2,1,v+2,STRIPPED_DARK_OAK_WOOD);
        object(r,w-4,2,11,"radio",WEST);
    }
}
