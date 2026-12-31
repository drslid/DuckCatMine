package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.RegionalDwelling.Interior;
import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** Furniture and shells share a write-only canvas with the loot probe. */
final class EstuaryBlocks {
    private EstuaryBlocks() {}
    record Room(Canvas c,int x,int y,int z) {
        void box(int a,int b,int d,int w,int h,int l,Material m) {
            c.fill(x+a,y+b,z+d,x+a+w-1,y+b+h-1,z+d+l-1,B.of(m));
        }
        void at(int a,int b,int d,Material m) { c.set(x+a,y+b,z+d,B.of(m)); }
        void stock(int a,int d,PlaceType type) { c.container(x+a,y+1,z+d,B.facing(BARREL,BlockFace.UP),type); }
        void ladder(int a,int d,int n) {
            for(int i=1;i<=n;i++) c.set(x+a,y+i,z+d,B.facing(LADDER,WEST));
        }
        void vines(int a,int d,int h,long seed) {
            for(int u=0;u<8;u++) {
                int length=1+Math.floorMod(CityLayout.mix(seed,u,7),h);
                for(int v=0;v<length;v++) c.set(x+a+u,y+h-v,z+d,B.leaves(AZALEA_LEAVES));
            }
        }
        void shell(int w,int d,int h,Material wall) {
            box(-1,0,-1,w+2,1,d+2,POLISHED_ANDESITE);
            box(0,1,0,w,h,d,wall);
            box(1,1,1,w-2,h,d-2,AIR);
            box(-1,h+1,-1,w+2,1,d+2,SMOOTH_STONE);
            for (int u=2;u<w-2;u+=5) {
                box(u,2,0,3,2,1,LIGHT_BLUE_STAINED_GLASS);
                box(u,2,d-1,3,2,1,GRAY_STAINED_GLASS);
            }
            for(int v=3;v<d-3;v+=5) {
                box(0,2,v,1,2,3,GLASS);
                box(w-1,2,v,1,2,3,GLASS);
            }
        }
    }

    private static final PlaceType[] STORES={PlaceType.REPAIR_SHOP,PlaceType.HARDWARE,PlaceType.ARMORY,
            PlaceType.CAFE,PlaceType.CLOTHING,PlaceType.PHARMACY,PlaceType.RESTAURANT,PlaceType.BAR};
    static PlaceType shop(long seed,boolean industrial) {
        return STORES[Math.floorMod(seed,industrial?3:STORES.length)];
    }

    private static final Material[] THEMES={BOOKSHELF,LOOM,SMOKER,JUKEBOX,LECTERN,CRAFTING_TABLE,
            CARTOGRAPHY_TABLE,FLETCHING_TABLE,SMITHING_TABLE,BLAST_FURNACE,COMPOSTER,CAULDRON,
            NOTE_BLOCK,CHISELED_BOOKSHELF,DECORATED_POT,BELL,STONECUTTER,ANVIL,END_ROD,GRINDSTONE};
    static void build(Canvas c,int x,int y,int z,Material wall,PlaceType type,int floors,long seed,boolean broken,boolean modern) {
        build(c,x,y,z,wall,type,floors,seed,broken,Interior.current(modern));
    }
    static int depth(long seed) { return 18+Math.floorMod(seed>>11,4); }

    static void build(Canvas c,int x,int y,int z,Material wall,PlaceType type,int floors,long seed,boolean broken,
                      Interior interior) {
        boolean modern=interior.modern();
        int w=17+2*Math.floorMod(seed>>7,3),d=depth(seed);
        Room base=new Room(c,x,y,z);
        base.box(-1,1,-1,w+2,4,d+2,AIR);
        for(int level=0;level<floors;level++) {
            int shift=broken ? Math.min(3,level) : 0;
            Room r=new Room(c,x+shift,y+level*5,z);
            int plan=Math.floorMod(seed+level*7,20);
            r.shell(w,d,4,wall);
            r.box(0,4,0,w,1,1,broken ? EXPOSED_COPPER : BLACK_CONCRETE);
            if(level==0) {
                r.box(9,1,0,1,2,1,AIR);
                for(int b=1;b<=2;b++) c.set(x+9,y+b,z,B.door(DARK_OAK_DOOR,NORTH,b==2,false));
                r.box(7,3,-2,5,1,2,CUT_COPPER);
                r.at(9,3,-1,SEA_LANTERN);
            }
            if (broken && level>0) r.box(0,1,0,5,4,4,AIR);
            if(level==0 && type!=PlaceType.HOUSE && type!=PlaceType.BEDROOM) {
                for(int i=3;i<w-3;i+=4) {
                    if(i==7) continue;
                    if(modern && (type==PlaceType.BAR || type==PlaceType.CAFE || type==PlaceType.RESTAURANT)) {
                        r.stock(i,5,type);
                        continue;
                    }
                    Material shelf=switch(type) {
                        case BAR,CAFE,RESTAURANT -> SPRUCE_PLANKS;
                        case ARMORY,HARDWARE,REPAIR_SHOP -> IRON_BLOCK;
                        case CLOTHING -> LOOM;
                        default -> QUARTZ_BLOCK;
                    };
                    r.box(i,1,6,1,2,6,shelf);
                    r.stock(i,5,type);
                }
                r.box(2,1,2,4,1,1,SMOOTH_QUARTZ);
                r.at(2,2,2,HEAVY_WEIGHTED_PRESSURE_PLATE);
            } else {
                // Five partitions, four living-room arrangements. Clear spine at x=9 and a cross aisle at the back.
                int split=5+plan%5,depth=7+plan/5;
                if(modern && floors>1) split=Math.min(split,7-shift);
                r.box(1,1,depth,split-1,4,1,STRIPPED_BIRCH_WOOD);
                r.box(split,1,depth,1,4,d-depth-4,STRIPPED_BIRCH_WOOD);
                r.box(split,1,depth+1,1,2,2,AIR);
                r.box(2,1,depth,2,2,1,AIR);
                r.box(split-1,1,depth+1,1,1,d-depth-5,WHITE_CARPET);
                c.set(x+shift+2,r.y+1,z+d-2,B.bed(GRAY_BED,SOUTH,true));
                c.set(x+shift+2,r.y+1,z+d-3,B.bed(GRAY_BED,SOUTH,false));
                r.stock(3,d-2,PlaceType.BEDROOM);
                r.box(1,1,1,5,1,1,SMOOTH_QUARTZ);
                r.at(1,1,1,FURNACE);
                r.stock(5,1,PlaceType.KITCHEN);
                r.at(3,2,1,plan%2==0?POTTED_FERN:POTTED_CACTUS);
                r.at(2,1,1,SMOKER);
                r.at(4,2,1,plan%3==0?RED_CANDLE:FLOWER_POT);
                r.box(1,3,1,5,1,1,plan%2==0?SPRUCE_SLAB:DARK_OAK_SLAB);
                r.at(1,1,d-2,SPRUCE_PLANKS);
                r.at(1,2,d-2,LANTERN);
                r.at(1,1,d-4,BOOKSHELF);
                r.at(w-2,1,1,plan%2==0?JUKEBOX:NOTE_BLOCK);
                r.at(w-2,2,1,POTTED_AZALEA_BUSH);
                r.at(w-2,1,d-2,plan%2==0?COMPOSTER:CRAFTING_TABLE);
                r.at(w-2,3,d-2,SEA_LANTERN);
                r.box(3,1,4,3,1,1,SPRUCE_SLAB);
                r.at(3,1,5,SPRUCE_STAIRS);
                r.at(5,1,5,SPRUCE_STAIRS);
                r.box(w-5,1,3+plan/5,3,1,1,plan%2==0?CYAN_WOOL:GRAY_WOOL);
                r.box(w-5,1,2+plan/5,3,2,1,DARK_OAK_PLANKS);
                r.box(w-4,1,10,3,1,2,BOOKSHELF);
                r.at(w-3,2,10,THEMES[plan]);
                r.stock(w-3,12,PlaceType.HOUSE);
                r.box(11,1,d-5,1,4,4,SMOOTH_QUARTZ);
                r.at(12,1,d-2,CAULDRON);
                r.stock(12,d-3,PlaceType.BATHROOM);
            }
            if (modern) LivingRooms.suite(r,w,d,plan,level==0 ? type : PlaceType.HOUSE,broken && level>0);
            if (interior.furnished() && (level>0 || type==PlaceType.HOUSE || type==PlaceType.BEDROOM)) {
                int split=floors>1 ? Math.min(5+plan%5,7-shift) : 5+plan%5;
                DomesticRooms.flat(r,w,d,plan,split,broken && level>0,floors>1 && split+shift==7);
                if(interior==Interior.V16) LivingRooms.lounge(r,w,plan);
            }
            r.vines(3,d,4,seed+level);
        }
        // Fixed vertical core even when the facade is displaced one block per storey.
        if(floors>1) {
            // The flights stay aligned even when each upper facade shifts east.
            // Keep the side aisle at x=10 open between both landings.
            for (int level=0;level<floors;level++) {
                int fy=level*5;
                base.box(8,fy+1,d-10,3,4,8,AIR);
                if (level+1==floors) break;
                for (int step=0;step<5;step++) {
                    int run=d-9+step;
                    for (int dx=8;dx<=9;dx++) {
                        base.box(dx,fy+step+2,run,1,3,1,AIR);
                        c.set(x+dx,y+fy+step+1,z+run,B.stairs(POLISHED_ANDESITE_STAIRS,SOUTH,false));
                    }
                }
                base.at(10,fy+4,d-4,SEA_LANTERN);
            }
        } else if((seed&7)==1) {
            base.box(1,-5,2,w-2,5,d-4,TUFF_BRICKS);
            base.box(2,-4,3,w-4,4,d-6,AIR);
            base.box(7,-4,4,1,5,1,STONE_BRICKS);
            new Room(c,x,y-5,z).ladder(6,4,5);
            new Room(c,x,y-5,z).stock(3,8,PlaceType.CELLAR);
        }
        if((seed&2)==0) base.box(1,5*floors+1,2,6,1,4,DAYLIGHT_DETECTOR);
        else base.box(1,5*floors+1,1,4,2,3,WEATHERED_CUT_COPPER);
    }

    static void grove(Canvas out,int x,int y,int z,long h) {
        for(int i=0;i<6;i++) {
            int u=x+3+i%3*7,v=z+4+i/3*10;
            int height=5+Math.floorMod(h+i,4);
            out.fill(u-3,y+height-2,v-3,u+3,y+height,v+3,B.leaves(OAK_LEAVES));
            out.fill(u,y+1,v,u,y+height,v,B.of(OAK_LOG));
        }
    }

    static void depot(Canvas out,int x,int y,int z,boolean military,long seed,boolean modern) {
        Room r=new Room(out,x,y,z);
        r.shell(50,42,7,military ? DEEPSLATE_TILES : QUARTZ_BRICKS);
        r.box(0,5,0,50,2,1,military ? GREEN_TERRACOTTA : ORANGE_CONCRETE);
        r.box(23,1,0,4,4,1,AIR);
        out.set(x+24,y+6,z-1,B.facing(WARPED_WALL_SIGN,org.bukkit.block.BlockFace.NORTH));
        r.box(19,5,-4,12,1,5,IRON_BLOCK);
        r.vines(1,-1,7,seed);
        for(int i=3;i<48;i+=5) {
            if(i==23) continue;
            for(int d:new int[]{9,24}) {
                r.box(i,1,d,2,3,10,military?POLISHED_TUFF:WHITE_TERRACOTTA);
                r.stock(i,d-1,military ? PlaceType.MILITARY : switch(i%4){
                    case 0 -> PlaceType.HARDWARE;
                    case 1 -> PlaceType.CLOTHING;
                    case 2 -> PlaceType.PHARMACY;
                    default -> PlaceType.SUPERMARKET;
                });
                r.box(i,7,d,1,1,6,SEA_LANTERN);
            }
            r.box(i,1,4,3,1,1,BLACK_CONCRETE);
            r.at(i,2,4,STONE_BUTTON);
        }
        if (modern) LivingRooms.depot(r,military);
        if(military) {
            r.box(16,-9,10,18,9,20,OBSIDIAN);
            r.box(17,-8,11,16,8,18,AIR);
            r.box(26,-8,12,1,9,1,OBSIDIAN);
            Room vault=new Room(out,x,y-9,z);
            vault.ladder(25,12,9);
            vault.stock(19,18,PlaceType.ARMORY);
            vault.stock(30,18,PlaceType.MILITARY);
            vault.at(24,8,19,SEA_LANTERN);
        }
    }

    static void harbour(Canvas c,int x,int z,long key,boolean modern) {
        if (modern) { Seaport.boathouse(c,x,z,key); return; }
        build(c,x,58,z,EXPOSED_CUT_COPPER,PlaceType.WAREHOUSE,3,key,true,false);
        Room r=new Room(c,x,62,z);
        r.box(22,0,-4,7,1,36,SPRUCE_PLANKS);
        r.stock(27,1,PlaceType.MOTORPOOL);
        if((key&4)==0) return;
        r.box(25,-10,21,3,35,3,YELLOW_TERRACOTTA);
        r.box(20,25,21,32,2,2,YELLOW_CONCRETE);
        r.box(47,6,21,1,19,1,IRON_BARS);
        r.box(44,4,20,7,2,4,RED_TERRACOTTA);
    }

    static void terminal(Canvas out,int x,int y,int z) {
        Room r=new Room(out,x,y,z);
        r.box(-9,0,-6,19,1,13,STONE_BRICKS);
        r.box(-9,1,-6,19,5,13,AIR);
        for(int a:new int[]{-8,8}) for(int d:new int[]{-5,5}) r.box(a,1,d,1,5,1,BLACK_CONCRETE);
        r.box(-9,5,-6,19,1,13,CYAN_STAINED_GLASS);
        r.box(-9,5,-6,19,1,1,SEA_LANTERN);
        r.box(-5,1,3,11,1,1,SPRUCE_STAIRS);
        out.set(x,y+5,z-7,B.facing(WARPED_WALL_SIGN,org.bukkit.block.BlockFace.NORTH));
        r.at(0,1,0,LODESTONE);
        r.at(0,2,0,BEACON);
    }
}
