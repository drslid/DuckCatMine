package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import org.bukkit.Material;
import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;
import org.duckcatmine.apocalypse.scenario.city.EstuaryBlocks.Room;

/** Fixed scenery. All decks are at Y63, one block above high water. */
final class Seaport {
    private Seaport() {}
    static final int ENTRY=-2052;
    record Ship(int x,int length,int beam,Material paint,boolean cargo) {}
    static final List<Ship> FLEET=List.of(
            new Ship(-2131,123,9,BLUE_TERRACOTTA,false),
            new Ship(-2075,68,6,OXIDIZED_COPPER,true),
            new Ship(-2038,36,4,ORANGE_TERRACOTTA,false),
            new Ship(-1991,181,12,RED_TERRACOTTA,true),
            new Ship(-1952,19,3,WHITE_CONCRETE,false));

    static boolean near(int x,int z) {
        return x>=-2176 && x<=-1920 && z>=-240 && z<=0;
    }

    // Submerged sorting room behind a continuous glass pressure wall. The other bay is open to the sea.
    static void boathouse(Canvas c,int x,int z,long key) {
        Room r=new Room(c,x,57,z);
        for(int a:new int[]{0,6,12,20}) for(int d:new int[]{0,8,17})
            r.box(a,-18,d,1,19,1,DEEPSLATE_TILES);
        r.box(0,0,0,21,1,18,PRISMARINE_BRICKS);
        r.box(0,1,0,13,5,18,EXPOSED_CUT_COPPER);
        r.box(1,1,1,11,5,16,AIR);
        for(int d:new int[]{0,17}) r.box(2,2,d,9,3,1,GLASS);
        for(int a:new int[]{0,12}) for(int d:new int[]{2,10}) r.box(a,2,d,1,3,6,GLASS);
        r.box(13,1,0,8,5,18,WATER);
        for(int d:new int[]{0,8,17}) r.box(20,1,d,1,5,1,DARK_PRISMARINE);
        r.box(13,1,11,4,2,4,OXIDIZED_CUT_COPPER);
        r.stock(14,6,PlaceType.MOTORPOOL);
        for(int d:new int[]{4,9,14}) {
            r.box(2,1,d,3,1,1,SPRUCE_PLANKS);
            r.at(2,2,d,d==4?CARTOGRAPHY_TABLE:NOTE_BLOCK);
            r.at(4,2,d,LANTERN);
            r.at(6,5,d,SEA_LANTERN);
        }
        r.stock(3,15,PlaceType.WAREHOUSE);
        Room deck=new Room(c,x,63,z);
        deck.box(-2,0,-4,30,1,23,SPRUCE_PLANKS);
        deck.shell(18,16,5,(key&1)==0?WEATHERED_CUT_COPPER:EXPOSED_CUT_COPPER);
        deck.box(7,1,0,4,3,1,AIR);
        deck.box(17,1,9,1,3,3,AIR);
        deck.box(1,1,2,1,3,10,BOOKSHELF);
        deck.box(3,1,4,3,1,1,DARK_OAK_PLANKS);
        deck.at(3,2,4,LECTERN);
        deck.at(5,2,4,LANTERN);
        deck.stock(4,9,PlaceType.WAREHOUSE);
        deck.box(12,1,3,4,1,1,IRON_BLOCK);
        deck.at(13,2,3,GRINDSTONE);
        deck.stock(15,4,PlaceType.REPAIR_SHOP);
        deck.box(2,1,13,4,1,1,SPRUCE_STAIRS);
        deck.box(3,1,11,3,1,2,RED_CARPET);
        deck.vines(2,16,5,key);
        for(int step=0;step<6;step++) for(int a=8;a<=9;a++) {
            r.box(a,step+2,5+step,1,3,1,AIR);
            c.set(x+a,58+step,z+5+step,B.stairs(STONE_BRICK_STAIRS,SOUTH,false));
        }
        for(int a:new int[]{-2,26}) for(int d:new int[]{-4,5,17})
            deck.box(a,-24,d,1,26,1,STRIPPED_SPRUCE_LOG);
        if((key&4)!=0) crane(deck,23,12,1);
    }

    private static void crane(Room r,int x,int z,int dir) {
        for(int a:new int[]{0,3}) for(int d:new int[]{0,3})
            r.box(x+a,1,z+d,1,23,1,YELLOW_TERRACOTTA);
        for(int h=5;h<=23;h+=6) r.box(x,h,z,4,1,4,YELLOW_CONCRETE);
        r.box(x-5,24,z,11,2,4,BLACK_CONCRETE);
        r.box(x,26,z,4,2,4,YELLOW_CONCRETE);
        r.box(x,25,z-2,4,2,2,LIGHT_BLUE_STAINED_GLASS);
        for(int a=-6;a<25;a++) {
            r.box(x+dir*a,28,z,1,1,3,YELLOW_CONCRETE);
            if(a%3==0) r.box(x+dir*a,29,z+1,1,2,1,YELLOW_TERRACOTTA);
            r.at(x+dir*a,31,z+1,YELLOW_CONCRETE);
        }
        r.box(x+dir*22,9,z+1,1,19,1,IRON_BARS);
        r.box(x+dir*22-3,6,z,7,3,3,RED_TERRACOTTA);
    }

    static void render(Canvas c) {
        var quay=new Room(c,ENTRY,63,-40);
        quay.box(-104,0,0,214,1,19,POLISHED_ANDESITE);
        quay.box(-104,-2,0,214,2,1,DEEPSLATE_BRICKS);
        for(int i=-100;i<110;i+=8) {
            quay.box(i,-24,2,2,25,2,STONE_BRICKS);
            quay.box(i,-24,16,2,25,2,STONE_BRICKS);
            quay.box(i,0,1,5,1,1,YELLOW_TERRACOTTA);
            quay.at(i,1,17,POLISHED_BLACKSTONE_WALL);
            quay.at(i,2,17,LANTERN);
        }
        // Break only the pedestrian parapet on the north side of the viaduct.
        quay.box(-2,7,26,5,1,7,POLISHED_ANDESITE);
        quay.box(-2,8,26,5,3,7,AIR);
        for(int i=0;i<7;i++) for(int dx=-2;dx<=2;dx++) {
            quay.box(dx,0,19+i,1,i+1,1,STONE_BRICKS);
            c.set(ENTRY+dx,64+i,-21+i,B.stairs(ANDESITE_STAIRS,SOUTH,false));
        }
        for(int x:new int[]{-96,-62,-42,27,73,91}) {
            quay.box(x,1,7,12,4,5,(x&2)==0?BLUE_TERRACOTTA:RED_TERRACOTTA);
            for(int i=0;i<=11;i+=3) quay.box(x+i,1,6,1,4,1,EXPOSED_CUT_COPPER);
            quay.stock(x+1,12,PlaceType.WAREHOUSE);
        }
        crane(quay,-54,8,-1);
        crane(quay,41,9,1);
        for(var ship:FLEET) {
            int length=ship.length(), w=ship.beam();
            if(c instanceof ChunkCanvas chunk && !chunk.touches(ship.x()-w-6,-43-length,ship.x()+w+2,-40)) continue;
            vessel(c,ship);
        }
    }

    private static void vessel(Canvas c,Ship s) {
        int w=s.beam(), n=s.length();
        var r=new Room(c,s.x(),63,-43);
        int gate=n/3;
        // A stepped keel below the waterline and a narrowing bow, leaving seawater untouched outside.
        for(int i=0;i<n;i++) {
            int width=Math.min(w,Math.min(w-2+i,1+(n-i-1)*w/Math.max(5,n/5)));
            for(int depth=1;depth<=Math.min(6,w);depth++) {
                int b=Math.max(0,width-depth/2);
                r.box(-b,-depth,-i,2*b+1,1,1,depth==1?s.paint():depth==2?BLACK_CONCRETE:RED_TERRACOTTA);
            }
            r.box(-width,0,-i,2*width+1,1,1,SPRUCE_PLANKS);
            for(int side:new int[]{-1,1}) if(side==1 || Math.abs(i-gate)>1)
                r.at(side*width,1,-i,i%8==0?SEA_LANTERN:IRON_BARS);
        }
        r.box(-w-5,0,-gate-2,4,1,gate+6,DARK_OAK_PLANKS);
        r.box(-w-1,0,-gate-1,1,1,3,DARK_OAK_PLANKS);
        for(int i=0;i<=gate;i+=7) r.box(-w-5,-24,-i,1,25,1,DARK_OAK_LOG);
        int levels=w>=9?3:w>=5?2:1;
        int cabin=w-2;
        for(int floor=0;floor<levels;floor++) {
            int h=floor*5;
            r.box(-cabin,h+1,-12,2*cabin+1,4,9,WHITE_CONCRETE);
            r.box(1-cabin,h+1,-11,2*cabin-1,4,7,AIR);
            r.box(1-cabin,h+2,-12,2*cabin-1,2,1,LIGHT_BLUE_STAINED_GLASS);
            r.box(-cabin,h+2,-10,2*cabin+1,2,1,GLASS);
            r.box(1-cabin,h+2,-10,2*cabin-1,2,1,AIR);
            r.box(-cabin,h+5,-12,2*cabin+1,1,9,s.paint());
            r.box(0,h+1,-12,1,2,1,AIR);
            r.at(0,h+4,-8,SEA_LANTERN);
            if(cabin>1) {
                r.box(-cabin+2,h+1,-6,2*cabin-2,1,1,SPRUCE_PLANKS);
                r.at(0,h+2,-6,CARTOGRAPHY_TABLE);
                r.at(1,h+2,-6,LANTERN);
                r.at(1-cabin,h+1,-9,BOOKSHELF);
                r.at(cabin-1,h+1,-8,JUKEBOX);
                r.at(-1,h+1,-10,SPRUCE_STAIRS);
                if(floor>0) c.container(s.x()-cabin+1,64+h,-54,B.facing(BARREL,UP),PlaceType.MOTORPOOL);
            }
            if(floor+1<levels) {
                for(int k=0;k<5;k++) {
                    r.box(2,h+k+2,-5-k,1,3,1,AIR);
                    c.set(s.x()+2,64+h+k,-48-k,B.stairs(OAK_STAIRS,NORTH,false));
                }
                r.box(2,h+1,-6,1,1,1,AIR);
            }
        }
        r.box(0,levels*5+1,-7,1,w+2,1,IRON_BARS);
        r.at(0,levels*5+w+3,-7,SEA_LANTERN);
        r.stock(0,-14,PlaceType.MOTORPOOL);
        if(w<5) return;
        for(int i=gate+6;i<n-n/5-6;i+=11) for(int side:new int[]{-1,1}) {
            int a=side<0?-w+2:2;
            if(s.cargo()) {
                r.box(a,1,-i-7,w-3,4,8,i%2==0?OXIDIZED_COPPER:ORANGE_TERRACOTTA);
                r.box(a,5,-i-7,w-3,3,8,i%3==0?WHITE_TERRACOTTA:BLUE_TERRACOTTA);
                r.stock(a,-i+1,PlaceType.WAREHOUSE);
            } else {
                r.box(a,1,-i-7,w-3,4,8,WHITE_TERRACOTTA);
                r.box(a+1,1,-i-6,w-5,3,6,AIR);
                r.box(side<0?-2:2,1,-i-3,1,2,1,AIR);
                r.box(side<0?a:w-2,2,-i-6,1,2,6,GLASS);
                r.at(a+2,1,-i-5,SPRUCE_STAIRS);
                r.at(a+2,1,-i-2,BOOKSHELF);
                r.at(a+2,3,-i-3,SEA_LANTERN);
                r.stock(a+3,-i-5,PlaceType.BEDROOM);
            }
        }
    }
}
