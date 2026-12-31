package org.duckcatmine.apocalypse.scenario.city;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import static java.lang.Math.*;
import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;
import static org.duckcatmine.apocalypse.scenario.city.Valley.*;

/** Allocate frontage after routing. The same index serves the generator, vehicles and exact loot probes. */
final class ValleySites {
    enum Use { TERMINAL, MALL, FORT, PORT, STREET }
    record Site(int x,int y,int z,int radius,Use use,BlockFace front,long key) {
        int gap(int px,int pz) { return max(abs(px-x),abs(pz-z))-radius; }
        boolean overlaps(Site other) { return gap(other.x,other.z)<=other.radius+2; }
    }
    private final Map<Integer,List<Site>> groups=new HashMap<>();
    final List<Site> all=new ArrayList<>();

    private static int group(int x,int z) { return (x>>6)*4096+(z>>6); }
    List<Site> near(int x,int z) { return groups.getOrDefault(group(x,z),List.of()); }

    ValleySites(ValleyRoads roads) {
        for(var s:STOPS) if(outer(s.x(),s.z()))
            add(new Site(s.x(),max(67,relief(s.x(),s.z())),s.z(),10,Use.TERMINAL,NORTH,0));
        for(int i=-25;i<25;i++) for(int j=-25;j<25;j++) {
            int x=i*96+48,z=j*96+48;
            if(outer(x,z) && (Estuary.mall(i,j) || Estuary.bunker(i,j)))
                add(new Site(x,max(66,relief(x,z)),z,32,Estuary.mall(i,j)?Use.MALL:Use.FORT,NORTH,CityLayout.mix(72,i,j)));
        }
        for(int x=-3360;x< -1850;x+=144) for(int z=-970;z<940;z+=132) {
            long key=CityLayout.mix(17,x,z);
            int px=x+floorMod(key,51)-25,pz=z+floorMod(key>>9,51)-25;
            if((key&3)==0 || coast(px,pz)>-110) continue;
            var site=new Site(px,58,pz,36,Use.PORT,NORTH,key);
            if(free(roads,site)) add(site);
        }
        for(var l:roads.links) {
            int n=(l.end()-l.start()-40)/46;
            for(int i=0;i<n;i++) for(int sign:new int[]{1,-1}) {
                int a=l.start()+20+(2*i+1)*(l.end()-l.start()-40)/(2*n);
                int x=l.x(a)+(l.east()?0:sign*32), z=l.z(a)+(l.east()?sign*32:0);
                if(Estuary.radius(x,z)<=JOIN+28 || coast(x,z)<46) continue;
                long key=CityLayout.mix(211,x,z);
                if(floorMod(key,1000)>55+1170*density(x,z)) continue;
                if(abs(l.level(a)-relief(x,z))>10) continue;
                var face=l.east()?(sign>0?NORTH:SOUTH):(sign>0?WEST:EAST);
                var site=new Site(x,l.level(a),z,17,Use.STREET,face,key);
                if(free(roads,site)) add(site);
            }
        }
    }

    static boolean outer(int x,int z) {
        return x< -INNER || x>=INNER || z< -INNER || z>=INNER;
    }

    private boolean free(ValleyRoads roads,Site s) {
        for(var prior:near(s.x,s.z)) if(s.overlaps(prior)) return false;
        int r=s.radius+1;
        for(int d=-r;d<=r;d++) for(int edge=-r;edge<=r;edge+=2*r)
            if(roads.at(s.x+d,s.z+edge)!=0 || roads.at(s.x+edge,s.z+d)!=0) return false;
        return true;
    }

    private void add(Site site) {
        all.add(site);
        int r=site.radius+40;
        for(int i=(site.x-r)>>6;i<=(site.x+r)>>6;i++)
            for(int j=(site.z-r)>>6;j<=(site.z+r)>>6;j++)
                groups.computeIfAbsent(i*4096+j,k->new ArrayList<>()).add(site);
    }

    boolean path(int x,int z) {
        for(Site s:near(x,z)) {
            if(s.use!=Use.STREET) continue;
            int dx=x-s.x,dz=z-s.z, fx=s.front.getModX(), fz=s.front.getModZ();
            int v=dx*fx+dz*fz,u=dz*fx-dx*fz;
            if(v>=18 && v<=35 && u>=-4 && u<=-2) return true;
        }
        return false;
    }

    boolean pad(int x,int z) {
        for(Site s:near(x,z)) if(s.use!=Use.PORT && s.gap(x,z)<=0) return true;
        return false;
    }

    int grade(int x,int z,int ground) {
        int best=14, y=ground;
        for(Site s:near(x,z)) {
            if(s.use==Use.PORT) continue;
            int gap=s.gap(x,z);
            if(gap<=0) return s.y;
            if(gap<best) { best=gap; y=s.y; }
        }
        return best==14 ? ground : (int)round(y+(ground-y)*smooth(best/14.));
    }

    boolean reserved(int x,int z) {
        for(Site s:near(x,z)) if(s.gap(x,z)<10) return true;
        return path(x,z);
    }

    void render(Canvas out,long seed,int x,int z,CityLayout city) {
        boolean modern=city.harbour();
        int cx=(x&~15)+8, cz=(z&~15)+8;
        for(Site s:near(cx,cz)) {
            if(s.gap(cx,cz)>8) continue;
            long h=s.key^seed;
            switch(s.use) {
                case TERMINAL -> EstuaryBlocks.terminal(out,s.x,s.y,s.z);
                case MALL,FORT -> EstuaryBlocks.depot(out,s.x-26,s.y,s.z-26,s.use==Use.FORT,h,modern);
                case PORT -> EstuaryBlocks.harbour(out,s.x-20,s.z-12,h,modern);
                case STREET -> frontage(new Frame(out,s.x-17,s.z-17,35,35,s.front),s,h,city);
            }
        }
    }

    static PlaceType activity(Site s,long h) {
        int roll=floorMod(h>>5,100);
        if(roll>=28) return PlaceType.HOUSE;
        boolean industrial=district(s.x,s.z).equals("Forges mortes");
        if(roll<23) return EstuaryBlocks.shop(h,industrial);
        return industrial?PlaceType.WAREHOUSE:density(s.x,s.z)<.28?PlaceType.HUNTING:PlaceType.LIBRARY;
    }

    static PlaceType activity(Site s,CityLayout city) {
        return city.regionalShops()?city.services().type(s):activity(s,s.key^city.seed());
    }

    static RegionalDwelling dwelling(Site s,long h,CityLayout city) {
        String district=district(s.x,s.z);
        int y=s.y;
        boolean industrial=district.equals("Forges mortes"), rich=district.equals("Verre Noir");
        boolean rural=density(s.x,s.z)<.28;
        boolean snow=snow(s.x,s.z), dry=dry(s.x,s.z);
        boolean ruined=district.equals("La Fracture") && (h&3)==0;
        Material wall=industrial?TUFF_BRICKS:rich?QUARTZ_BRICKS:snow?STRIPPED_SPRUCE_WOOD:dry?CUT_SANDSTONE:
                rural?OAK_PLANKS:(h&1)==0?WHITE_TERRACOTTA:LIGHT_GRAY_CONCRETE;
        int roll=floorMod(h>>5,100);
        PlaceType type=activity(s,city);
        int floors=rural || rich || snow ? 1 : 2+floorMod(h>>19,industrial?3:6);
        boolean villa=type==PlaceType.HOUSE && !ruined && (floors==1 || roll<64);
        return new RegionalDwelling(s.x-17,y,s.z-17,s.front,h,wall,type,villa?1:floors,ruined,villa,snow,rich,true);
    }

    static void frontage(Frame f,Site s,long h,CityLayout city) {
        var lot=dwelling(s,h,city);
        lot.build(f,RegionalDwelling.Interior.current(city.harbour()));
        var type=lot.ground();
        int y=s.y;
        boolean industrial=district(s.x,s.z).equals("Forges mortes"), rural=density(s.x,s.z)<.28;
        if(type!=PlaceType.HOUSE) {
            // Rear workshops and counters stay outside the stock aisle and stair core.
            Material work=switch(type) {
                case BAR,CAFE,RESTAURANT -> SMOKER;
                case ARMORY,HARDWARE,REPAIR_SHOP,WAREHOUSE -> SMITHING_TABLE;
                case CLOTHING -> LOOM;
                case HUNTING -> FLETCHING_TABLE;
                case LIBRARY -> BOOKSHELF;
                default -> CRAFTING_TABLE;
            };
            f.fill(6,y+1,20,6,y+1,22,B.of(work));
            f.fill(7,y+1,22,10,y+1,22,B.of(SPRUCE_PLANKS));
            f.set(7,y+2,22,B.lantern(false));
            f.fill(11,y+3,6,12,y+3,6,B.of(industrial?ORANGE_CONCRETE:CYAN_CONCRETE));
            f.fill(7,y+4,10,7,y+4,14,B.of(SEA_LANTERN));
            if(work==SMOKER) {
                f.fill(9,y+1,14,9,y+1,16,B.stairs(SPRUCE_STAIRS,WEST,false));
                f.fill(10,y+1,14,10,y+1,16,B.slab(OAK_SLAB,true));
            }
        }
        f.fill(13,y,0,15,y,6,B.of(rural?GRAVEL:POLISHED_ANDESITE));
        f.fill(13,y+1,0,15,y+3,4,B.AIR);
        if(city.regionalShops() && type!=PlaceType.HOUSE) ValleyServices.furnish(f,y,type);
        if((h&7)<3) {
            f.fill(23,y,0,29,y,5,B.of(SMOOTH_STONE));
            f.fill(23,y+1,0,29,y+4,5,B.AIR);
            f.vehicle(24,y+1,2,true,h);
        }
        if((h&3)!=0) {
            f.fill(1,y+1,5,1,y+2,29,B.of(rural?OAK_LEAVES:MOSSY_STONE_BRICKS));
            f.fill(2,y+1,28,3,y+1,30,B.of(MOSS_BLOCK));
            f.set(3,y+2,29,B.of(FLOWERING_AZALEA));
        }
    }
}
