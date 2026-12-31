package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;
import static org.duckcatmine.apocalypse.scenario.city.DomesticRooms.object;
import org.duckcatmine.apocalypse.scenario.city.EstuaryBlocks.Room;

/** Small, functional groups of furniture. Keep the two central aisles and all storage fronts open. */
final class LivingRooms {
    private LivingRooms() {}

    static boolean basin(CityLayout city,int x,int y,int z,boolean hook) {
        var lot=RegionalDwelling.at(city,x,z);
        return lot!=null && lot.basin(x,y,z,hook,city.harbour());
    }
    private static final Material[] RUG={RED_CARPET,ORANGE_CARPET,MOSS_CARPET,CYAN_CARPET,BROWN_CARPET};
    private static final Material[] PLANT={POTTED_FERN,POTTED_AZALEA_BUSH,POTTED_RED_TULIP,POTTED_BLUE_ORCHID,POTTED_OXEYE_DAISY};

    // Old centre layouts already have reserved passages, stairs and loot. Add only tabletop
    // details over full furniture blocks, inside an enclosed storey and within the current chunk.
    static void centre(ChunkCanvas c,CityLayout.Placement p) {
        int levels=switch(p.kind()) {
            case HOSPITAL -> 3;
            case POLICE -> 2;
            case SHOP, SUPERMARKET, PHARMACY, GARAGE, WAREHOUSE, FIRE_STATION -> 1;
            default -> 0;
        };
        for(int level=0;level<levels;level++) {
            int y=p.floorY()+1+level*(p.kind()==CityLayout.Kind.HOSPITAL?5:4);
            for(int x=Math.max(p.minX()+1,c.minX());x<=Math.min(p.maxX()-1,c.minX()+15);x++)
                for(int z=Math.max(p.minZ()+1,c.minZ());z<=Math.min(p.maxZ()-1,c.minZ()+15);z++) {
                    if(!c.material(x,y+1,z).isAir() || !c.material(x,y+2,z).isAir()
                            || !(c.material(x,y+3,z).isSolid() || c.material(x,y+4,z).isSolid())) continue;
                    Material prop=tabletop(c.material(x,y,z),p.seed()+level,x,z);
                    if(prop!=null) c.set(x,y+1,z,B.of(prop));
                }
        }
    }

    /** Shared with the V14 migration, where only the exact old decoration may be removed. */
    static Material tabletop(Material base, long seed, int x, int z) {
        int style = Math.floorMod(CityLayout.mix(seed,x,z),5);
        return switch (base) {
            case BOOKSHELF, JUKEBOX, NOTE_BLOCK -> style == 0 ? LANTERN : PLANT[style];
            case LOOM, CARTOGRAPHY_TABLE -> style%2 == 0 ? FLOWER_POT : WHITE_CANDLE;
            case POLISHED_ANDESITE, SMOOTH_QUARTZ -> style == 0 ? PLANT[style] : null;
            default -> null;
        };
    }

    private static void seat(Room r,int x,int z,BlockFace back) {
        r.c().set(r.x()+x,r.y()+1,r.z()+z,B.stairs(SPRUCE_STAIRS,back,false));
    }
    private static void table(Room r,int x,int z,Material object) {
        r.c().set(r.x()+x,r.y()+1,r.z()+z,B.slab(DARK_OAK_SLAB,true));
        r.at(x,2,z,object);
    }
    private static void pendant(Room r,int x,int z) {
        r.c().set(r.x()+x,r.y()+4,r.z()+z,B.lantern(true));
    }

    static void wings(Frame f,int y,int plan,int left,int right,int split,int back,int end,boolean rich,boolean snow) {
        var r=new Room(f,0,y,0);
        int theme=plan%5;
        // A coat nook, runner and mirror opposite the door.
        r.box(13,1,9,1,1,10,rich?RED_CARPET:LIGHT_GRAY_CARPET);
        r.box(16,1,9,1,1,3,SPRUCE_PLANKS);
        r.at(16,2,9,PLANT[theme]);
        r.at(16,2,11,LANTERN);
        r.box(16,2,10,1,2,1,LIGHT_GRAY_STAINED_GLASS);
        r.box(6,3,left+1,5,1,1,SPRUCE_SLAB);
        r.at(6,2,left+1,IRON_TRAPDOOR);
        r.at(9,2,left+1,WHITE_CANDLE);
        r.at(6,1,left+2,SMOKER);
        r.at(6,2,left+2,BRICKS);
        r.box(6,3,left+2,1,2,1,BRICKS);
        if(split-left>6) {
            table(r,7,split-2,PLANT[(theme+2)%5]);
            table(r,8,split-2,HEAVY_WEIGHTED_PRESSURE_PLATE);
            seat(r,8,split-3,NORTH);
            seat(r,7,split-1,SOUTH);
        }
        pendant(r,8,split-2);
        // Headboard lamps and reading nook.
        if(!rich) r.box(6,1,back-2,1,2,1,BOOKSHELF);
        table(r,rich?9:6,back-1,LANTERN);
        r.box(7,1,back-3,3,1,1,RUG[theme]);
        r.box(10,3,back-1,2,1,1,DARK_OAK_SLAB);
        if(back-split>5) {
            r.box(6,1,split+1,1,3,2,rich?CHISELED_BOOKSHELF:SPRUCE_PLANKS);
            table(r,11,split+2,PLANT[theme]);
        }
        // Low table, return sofa and a fireplace or wall-mounted television.
        for(int x=21;x<=24;x++) seat(r,x,14,NORTH);
        seat(r,24,15,EAST);
        r.box(21,1,15,3,1,1,RUG[theme]);
        table(r,22,16,plan%2==0?FLOWER_POT:WHITE_CANDLE);
        r.box(27,1,14,1,1,4,snow?BRICKS:STRIPPED_DARK_OAK_WOOD);
        r.box(27,2,15,1,2,2,snow?POLISHED_BLACKSTONE_BRICKS:BLACK_CONCRETE);
        r.at(27,2,14,snow?LANTERN:PLANT[theme]);
        if(snow) r.box(27,4,15,1,1,2,BRICKS);
        if(right==7) {
            r.box(20,1,8,6,1,1,rich?QUARTZ_BRICKS:SPRUCE_PLANKS);
            r.at(20,2,8,PLANT[theme]);
            r.at(25,2,8,LANTERN);
            r.at(22,2,8,plan%2==0?JUKEBOX:BOOKSHELF);
            r.at(23,2,8,NOTE_BLOCK);
            seat(r,21,10,SOUTH);
        }
        pendant(r,22,15);
        r.box(25,1,20,1,1,2,WHITE_CARPET);
        r.at(27,1,20,QUARTZ_BLOCK);
        r.at(27,2,20,FLOWER_POT);
        r.at(26,3,end-1,LIGHT_BLUE_STAINED_GLASS);
        pendant(r,26,21);
        // The last occupant's occupation sets the rear room, independent of social class.
        int z=end-2;
        r.box(20,1,z,3,1,1,snow?SPRUCE_PLANKS:OAK_PLANKS);
        r.at(20,2,z,PLANT[theme]);
        r.at(22,2,z,LANTERN);
        r.at(21,1,z,switch(plan/5) {
            case 0 -> LOOM;
            case 1 -> CARTOGRAPHY_TABLE;
            case 2 -> LECTERN;
            default -> CRAFTING_TABLE;
        });
        if(end>24) {
            seat(r,21,z-2,NORTH);
            r.box(23,1,23,1,3,3,BOOKSHELF);
            table(r,18,24,plan%2==0?LANTERN:POTTED_FERN);
            r.box(19,1,24,3,1,1,RUG[theme]);
        }
        pendant(r,20,z);
        // Seal the two returns of the recessed wings and keep a dry path to the veranda.
        if(left>7) f.fill(12,y+1,8,12,y+4,left,B.of(wallTrim(rich)));
        if(right>7) f.fill(17,y+1,8,17,y+4,right,B.of(wallTrim(rich)));
        r.box(13,1,30,5,3,3,AIR);
        table(r,16,31,PLANT[theme]);
        seat(r,17,31,EAST);
    }

    private static Material wallTrim(boolean rich) { return rich?QUARTZ_BRICKS:STRIPPED_OAK_WOOD; }

    // The full-width salon keeps two aisles around a low table, including in the recessed wing.
    static void reception(Room r,int plan,int right,boolean rich,boolean snow) {
        r.box(21,1,14,4,1,2,AIR);
        r.box(22,1,16,1,2,1,AIR);
        r.box(27,2,15,1,2,2,AIR);
        Material wood=rich ? STRIPPED_DARK_OAK_WOOD : snow ? SPRUCE_PLANKS : STRIPPED_OAK_WOOD;
        sittingArea(r,22,27,15,wood,plan%5,right==7);
        // The socket panel sits on the wall behind the TV. Keep the two side windows.
        r.box(28,2,15,1,2,1,snow ? BRICKS : wood);
        if(right==7) {
            r.at(22,1,12,wood);
            r.at(22,2,12,PLANT[(plan+2)%5]);
            if(!rich) {
                r.box(23,1,10,3,1,1,OAK_PLANKS);
                r.at(25,2,10,WHITE_CANDLE);
                object(r,23,2,10,"dishes",SOUTH);
            }
        }
    }

    // The front bay moves with the storey. Keep x=10 free all the way to the shared landing.
    static void lounge(Room r,int width,int plan) {
        int v=4+plan/5;
        r.box(width-5,1,v-2,3,2,1,AIR);
        r.box(width-5,1,v-1,3,1,2,AIR);
        r.box(width-4,1,v+1,1,2,1,AIR);
        r.box(width-2,2,v,1,2,3,AIR);
        Material wood=plan%2==0?STRIPPED_OAK_WOOD:STRIPPED_DARK_OAK_WOOD;
        sittingArea(r,width>=19?width-7:width-6,width-2,v,wood,plan%5,width>=19);
        r.at(width-2,2,v+2,BOOKSHELF);
        r.box(width-1,2,v,1,2,1,wood);
    }

    private static void sittingArea(Room r,int sofa,int console,int v,Material wood,int theme,boolean roomy) {
        r.box(sofa+1,1,v-1,console-sofa-1,1,3,RUG[theme]);
        for(int z=v-1;z<=v+1;z++) object(r,sofa,1,z,"sofa",EAST);
        if(roomy) {
            object(r,sofa,1,v-2,"sofa",EAST);
            object(r,sofa+2,1,v-2,"sofa",SOUTH);
        }
        r.at(sofa+2,1,v,AIR);
        object(r,sofa+2,1,v,"table",WEST);
        r.box(console,1,v-1,1,1,3,wood);
        r.at(console,2,v-1,LANTERN);
        object(r,console,2,v,"tv",WEST);
        r.at(console,2,v+1,PLANT[theme]);
    }

    static void suite(Room r,int w,int d,int plan,PlaceType type,boolean ruin) {
        int theme=plan%5;
        if(type!=PlaceType.HOUSE && type!=PlaceType.BEDROOM) {
            shop(r,w,d,theme,type);
            return;
        }
        r.box(8,1,1,3,1,2,RUG[theme]);
        if(!ruin) {
            table(r,4,4,PLANT[theme]);
            seat(r,3,5,SOUTH);
            seat(r,5,5,SOUTH);
            r.box(6,1,1,1,3,1,BOOKSHELF);
        }
        pendant(r,4,4);
        int v=4+plan/5;
        for(int a=w-5;a<=w-3;a++) seat(r,a,v-1,NORTH);
        r.box(w-5,1,v,3,1,1,RUG[theme]);
        table(r,w-4,v+1,theme==1?RED_CANDLE:PLANT[theme]);
        r.box(w-2,1,v,1,1,2,SPRUCE_PLANKS);
        r.at(w-2,2,v,LANTERN);
        r.at(w-2,2,v+1,BLACK_CONCRETE);
        pendant(r,w-4,v);
        r.at(1,2,d-4,PLANT[theme]);
        r.box(2,1,d-4,2,1,1,RUG[theme]);
        r.box(1,3,d-2,3,1,1,OAK_SLAB);
        r.box(1,1,d-6,1,2,1,theme%2==0?BOOKSHELF:CHISELED_BOOKSHELF);
        r.at(1,3,d-6,WHITE_CANDLE);
        pendant(r,3,d-4);
        r.box(13,1,d-2,1,1,1,SMOOTH_QUARTZ);
        r.at(13,2,d-2,FLOWER_POT);
        r.at(12,3,d-2,LIGHT_BLUE_STAINED_GLASS);
        if(w>=19) {
            r.box(w-3,1,d-2,1,2,1,BOOKSHELF);
            table(r,w-2,d-4,LANTERN);
            seat(r,w-4,d-4,WEST);
        }
    }

    private static void shop(Room r,int w,int d,int theme,PlaceType type) {
        boolean dining=type==PlaceType.BAR || type==PlaceType.CAFE || type==PlaceType.RESTAURANT;
        Material tool=switch(type) {
            case ARMORY,HARDWARE,WAREHOUSE,REPAIR_SHOP -> SMITHING_TABLE;
            case BAR,CAFE,RESTAURANT -> SMOKER;
            case PHARMACY -> BREWING_STAND;
            case CLOTHING -> LOOM;
            case HUNTING -> FLETCHING_TABLE;
            default -> BOOKSHELF;
        };
        r.at(5,2,2,PLANT[theme]);
        r.at(3,2,2,LANTERN);
        r.box(12,1,1,w-13,1,1,DARK_OAK_PLANKS);
        r.at(12,2,1,tool);
        r.at(w-2,2,1,LANTERN);
        for(int i=3;i<w-3;i+=4) if(i!=7) {
            if(dining) {
                for(int v:new int[]{7,11}) {
                    table(r,i,v,v==7?PLANT[theme]:WHITE_CANDLE);
                    seat(r,i-1,v,WEST);
                    seat(r,i+1,v,EAST);
                }
            } else {
                r.box(i,3,6,1,1,6,SPRUCE_SLAB);
                for(int v=6;v<12;v+=2) r.at(i,2,v,tool);
            }
            pendant(r,i,7);
        }
        r.box(w-2,1,d-6,1,1,5,POLISHED_ANDESITE);
        r.at(w-2,2,d-5,tool);
        r.at(w-2,2,d-2,LANTERN);
        r.box(2,1,d-2,4,1,1,SPRUCE_PLANKS);
        r.at(2,2,d-2,tool);
        r.at(5,2,d-2,PLANT[theme]);
        pendant(r,3,d-3);
    }

    static void depot(Room r,boolean military) {
        for(int x=3;x<48;x+=5) if(x!=23) {
            r.box(x,1,37,3,2,2,military?GREEN_TERRACOTTA:SPRUCE_PLANKS);
            r.at(x,3,37,military?SMITHING_TABLE:x%2==0?MELON:HAY_BLOCK);
            r.at(x+2,3,37,LANTERN);
            r.box(x,1,20,2,1,2,military?POLISHED_BLACKSTONE:QUARTZ_BLOCK);
            r.at(x,2,20,military?GRINDSTONE:COMPOSTER);
            r.at(x+1,2,20,military?ANVIL:PUMPKIN);
            r.at(x,2,4,NOTE_BLOCK);
            r.box(x,5,4,3,1,1,military?RED_CONCRETE:CYAN_CONCRETE);
            r.box(x+1,6,4,1,2,1,IRON_BARS);
        }
    }
}
