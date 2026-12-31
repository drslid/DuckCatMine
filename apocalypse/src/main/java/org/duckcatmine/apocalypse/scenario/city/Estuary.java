package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.generator.ChunkGenerator;

import static org.bukkit.Material.*;

/** V15. Each 96-block district parcel is chunk aligned, including west of the origin. */
public final class Estuary {
    public static final int EDGE = 2400, TILE = 96, CORE = 768;
    public record Station(String name, int i, int j) {
        public int x() { return i*TILE+48; }
        public int z() { return j*TILE+48; }
    }
    public static final List<Station> STATIONS = List.of(
            new Station("Nacelle", -1,-9), new Station("Cryoparc", -1,-17),
            new Station("Col Blanc", -1,-24), new Station("Solstice", 16,-20),
            new Station("Verre Noir", 22,-9), new Station("Silex", 10,-1),
            new Station("Arcades", 21,0), new Station("Silice", 19,18),
            new Station("Canopée", 0,22), new Station("Équinoxe", 0,9),
            new Station("Vergers", -15,18), new Station("Digue", -17,5),
            new Station("Marée", -10,0), new Station("Amirauté", -17,-6),
            new Station("Ferrières", -21,-13), new Station("Aurore", -14,-21));
    static int radius(int x,int z) { return Math.max(Math.abs(x),Math.abs(z)); }
    static boolean inside(int x,int z) {
        int i=Math.floorDiv(x,TILE), j=Math.floorDiv(z,TILE);
        return i>=-25 && i<25 && j>=-25 && j<25 && (i< -8 || i>=8 || j< -8 || j>=8);
    }

    public static boolean flooded(int x,int z) {
        return x>=-EDGE && x< -1728 && z>=-960 && z<960;
    }

    public static String district(int x,int z) {
        if (radius(x,z)>EDGE) return z< -1100 ? "Crêtes du silence" : "Forêt des pylônes";
        if (!inside(x,z)) return "Zéro";
        if (flooded(x,z)) return "Port englouti";
        if (z< -1550) return "Hauts de givre";
        if (z>1550) return x>400 ? "Salines rouges" : "Les Vergers";
        if (x>1680 && z<0) return "Verre Noir";
        if (x< -800 && z< -500) return "Forges mortes";
        return x<0 ? "Docks" : z>500 ? "Orchidées" : "Silex";
    }

    // Plateaux under foundations, gradual ramps between them, no discontinuity at the forest.
    private static double terrace(int v) {
        int a=Math.floorDiv(v,TILE);
        double t=Math.floorMod(v,TILE);
        return a+.5 + (t<18 ? (t-18)/36 : t>78 ? (t-78)/36 : 0);
    }
    static int height(int x,int z) {
        if (flooded(x,z)) return 52;
        double i=terrace(x),j=terrace(z);
        double r=Math.max(Math.abs(i),Math.abs(j))*TILE;
        double fade=Math.clamp(Math.min(r-CORE,EDGE-r)/240.,0.,1.);
        // Flatten the shoreline and blend across the next terraces without tilting foundations.
        double shore=Math.max(i*TILE+1728, Math.abs(j*TILE)-960);
        fade*=Math.clamp(shore/192.,0.,1.);
        return 64+(int)Math.round(fade*(8+4*Math.sin(i*.68+j*.21)+4*Math.cos(j*.72)
                + Math.max(0,-j-12)*2));
    }

    // Existing V1 worlds keep their exact grade and road footprints until a rebuild.
    private static int bend(int v) {
        return (int)Math.round(7*Math.sin(v*.016)+3*Math.sin(v*.007));
    }
    static int legacyRoad(int x,int z) {
        int r=radius(x,z);
        if (r<786 || r>2382) {
            int spur=Math.min(Math.abs(x-24),Math.abs(z-24));
            if (spur<=5) return spur;
        }
        if (x>=-1728 && x< -1710 && Math.min(Math.abs(z-24),Math.abs(z+552))<=5)
            return Math.min(Math.abs(z-24),Math.abs(z+552));
        return Math.min(Math.abs(Math.floorMod(x-bend(z)+48,TILE)-48),
                        Math.abs(Math.floorMod(z-bend(x)+48,TILE)-48));
    }

    static void legacySurface(ChunkGenerator.ChunkData data,int dx,int dz,int x,int z,int y,int noise) {
        if (flooded(x,z)) {
            data.setBlock(dx,y,dz,B.GRAVEL);
            data.setRegion(dx,y+1,dz,dx+1,63,dz+1,B.WATER);
            if (Math.abs(z-24)<=4 || Math.abs(z+552)<=4) {
                int deck=64+Math.min(5,Math.min(x+EDGE,-1729-x)/3);
                data.setBlock(dx,deck,dz,B.of(SMOOTH_STONE));
                if (x%24==0 && Math.min(Math.abs(z-24),Math.abs(z+552))==4)
                    data.setRegion(dx,y+1,dz,dx+1,deck,dz+1,B.of(STONE_BRICKS));
            }
            return;
        }
        int d=legacyRoad(x,z);
        boolean desert=z>1550 && x>400;
        Material m=d==0 && Math.floorMod(x+z,9)<4 ? YELLOW_TERRACOTTA :
                d<=3 ? noise<55 ? CRACKED_DEEPSLATE_TILES : GRAY_CONCRETE :
                d<=5 ? SMOOTH_STONE : desert ? RED_SAND : z< -1550 ? SNOW_BLOCK : GRASS_BLOCK;
        data.setBlock(dx,y,dz,B.of(m));
        if (d>5 && noise<260) data.setBlock(dx,y+1,dz,B.of(desert ? DEAD_BUSH : noise<14 ? POPPY : SHORT_GRASS));
    }

    static void pave(ChunkGenerator.ChunkData data,int dx,int dz,int x,int z,int noise,int cell,int ground,boolean valley) {
        int y = EstuaryRoads.y(cell), d = EstuaryRoads.distance(cell);
        int along = EstuaryRoads.along(cell,x,z);
        boolean deck = EstuaryRoads.deck(cell), junction = EstuaryRoads.crossing(cell);
        if (deck) {
            int floor=valley?ground:52;
            data.setBlock(dx,floor,dz,B.GRAVEL);
            data.setRegion(dx,floor+1,dz,dx+1,63,dz+1,B.WATER);
            data.setBlock(dx,y-1,dz,B.of(DEEPSLATE_TILES));
            if (Math.floorMod(along,32) < 2 && d == 4 && !junction)
                data.setRegion(dx,floor+1,dz,dx+1,y,dz+1,B.of(STONE_BRICKS));
        }
        Material surface;
        if (d == 5) surface = deck ? POLISHED_ANDESITE : noise < 80 ? MOSSY_STONE_BRICKS : SMOOTH_STONE;
        else if (d == 4) surface = POLISHED_ANDESITE;
        else if (!valley && EstuaryRoads.zebra(cell,x,z)) surface = WHITE_CONCRETE;
        else if (!junction && d == 0 && Math.floorMod(along,9) < 4) surface = YELLOW_TERRACOTTA;
        else if (deck && d == 3 && !junction) surface = WHITE_CONCRETE;
        else surface = noise < 55 ? CRACKED_DEEPSLATE_TILES : GRAY_CONCRETE;
        data.setBlock(dx,y,dz,B.of(surface));
        if ((cell & EstuaryRoads.HALF) != 0)
            data.setBlock(dx,y+1,dz,B.slab(d>=4 ? SMOOTH_STONE_SLAB : POLISHED_DEEPSLATE_SLAB,false));
        if (deck && d == 5 && !junction) {
            data.setBlock(dx,y+1,dz,B.of(Math.floorMod(along,16)==0 ? SEA_LANTERN : POLISHED_DEEPSLATE));
        }
    }

    static void surface(ChunkGenerator.ChunkData data,int dx,int dz,int x,int z,int y,int noise) {
        if (flooded(x,z)) {
            data.setBlock(dx,y,dz,B.GRAVEL);
            data.setRegion(dx,y+1,dz,dx+1,63,dz+1,B.WATER);
            return;
        }
        boolean desert=z>1550 && x>400;
        data.setBlock(dx,y,dz,B.of(desert ? RED_SAND : z< -1550 ? SNOW_BLOCK : GRASS_BLOCK));
        if (noise<260) data.setBlock(dx,y+1,dz,B.of(desert ? DEAD_BUSH : noise<14 ? POPPY : SHORT_GRASS));
    }

    static boolean mall(int i,int j) {
        return i==-12 && j==4 || i==13 && j==-14 || i==5 && j==16;
    }
    static boolean bunker(int i,int j) {
        return i==-19 && j==-18 || i==16 && j==13;
    }
    static boolean station(int i,int j) {
        for (var s:STATIONS) if (s.i==i && s.j==j) return true;
        return false;
    }

    static boolean reserved(int i,int j) {
        return (i==9 || i==10) && (j==-11 || j==-10) || (i==0 && Math.abs(j)==11)
                || (j==0 && Math.abs(i)==11) || i==0 && j==-12 || j==0 && i==-12;
    }

    static boolean grove(int k,boolean rural,boolean rich,long h) {
        return k!=0 && (rural || rich && k!=3 || (h&7)<2);
    }

    static RegionalDwelling dwelling(int i,int j,int k,long key) {
        int a=i*TILE,b=j*TILE;
        long h=CityLayout.mix(key,k,17);
        String district=district(a+48,b+48);
        boolean rich=district.equals("Verre Noir"), rural=j>=16 || j< -16;
        boolean industrial=district.equals("Forges mortes");
        Material wall=rich ? QUARTZ_BRICKS : industrial ? TUFF_BRICKS :
                rural ? i>4 && j>=16 ? CUT_SANDSTONE : STRIPPED_SPRUCE_WOOD :
                (key&1)==0 ? LIGHT_GRAY_CONCRETE : WHITE_TERRACOTTA;
        if(grove(k,rural,rich,h)) return null;
        int floors=rural || rich ? 1 : (h&7)<4 ? 1 : 2+Math.floorMod(h>>9,industrial?3:6);
        PlaceType type=k==0 && !rural && (key&3)==0 ? PlaceType.BEDROOM :
                k==1 ? EstuaryBlocks.shop(h,industrial) : PlaceType.HOUSE;
        return new RegionalDwelling(a+21+32*(k%2),height(a+48,b+48),b+21+32*(k/2),
                BlockFace.NORTH,h,wall,type,floors,industrial && (h&3)==0,false,j< -16,rich,false);
    }

    static void render(Canvas out,long seed,int x,int z,boolean modern) {
        int i=Math.floorDiv(x,TILE),j=Math.floorDiv(z,TILE);
        int a=i*TILE,b=j*TILE,y=height(a+48,b+48);
        long key=CityLayout.mix(seed,i,j);
        if (flooded(x,z)) {
            if (j==0 || j==-6 || (key&3)==0 || i==-19) return;
            EstuaryBlocks.harbour(out,a+25,b+25,key,modern);
            return;
        }
        // Keep the NEXUS compound and its original access road clear.
        if (reserved(i,j)) return;
        if (station(i,j)) {
            EstuaryBlocks.terminal(out,a+48,y,b+48);
            return;
        }
        if (mall(i,j) || bunker(i,j)) {
            EstuaryBlocks.depot(out,a+22,y,b+22,bunker(i,j),key,modern);
            return;
        }
        for (int k=0;k<4;k++) {
            long h=CityLayout.mix(key,k,17);
            int u=a+21+32*(k%2),v=b+21+32*(k/2);
            if (out instanceof ChunkCanvas canvas && !canvas.touches(u-2,v-2,u+24,v+24)) continue;
            var lot=dwelling(i,j,k,key);
            if(lot==null) EstuaryBlocks.grove(out,u,y,v,h);
            else lot.build(lot.frame(out),RegionalDwelling.Interior.current(modern));
        }
        if ((key&3)!=0) {
            out.fill(a+46,y,b+22,a+50,y,b+32,B.of(POLISHED_ANDESITE));
            out.fill(a+46,y+1,b+22,a+50,y+4,b+32,B.AIR);
            out.vehicle(a+47,y+1,b+26,false,key);
        }
    }

    /** Probe real chunk buffers, including tables in the underground vault and submerged floors. */
    public static String verify(org.bukkit.World world) {
        var city=CityLayout.of(world.getSeed(),true,true,true);
        for(var s:STATIONS) check(city,world,s.x(),height(s.x(),s.z())+1,s.z(),LODESTONE,null);
        for(int i=-25;i<25;i++) for(int j=-25;j<25;j++) {
            if(!mall(i,j) && !bunker(i,j)) continue;
            int x=i*TILE+22,z=j*TILE+22,y=height(x,z);
            if(bunker(i,j)) check(city,world,x+19,y-8,z+18,BARREL,PlaceType.ARMORY);
            else check(city,world,x+3,y+1,z+8,BARREL,PlaceType.SUPERMARKET);
        }
        check(city,world,-1911,62,7,WATER,null);
        for(int i=9;i<17;i++) {
            int x=i*TILE+21,z=3*TILE+21;
            check(city,world,x+9,height(x,z)+1,z,DARK_OAK_DOOR,null);
            check(city,world,x+5,height(x,z)+1,z+1,BARREL,PlaceType.KITCHEN);
        }
        int roadChunks = checkRoads(city,world);
        return "16 stations, 2 dépôts souterrains, 3 hypermarchés, port, 8 maisons et "+roadChunks+" tronçons routiers";
    }

    // Inspect generated Paper buffers after structures and decoration, without loading real chunks.
    private static int checkRoads(CityLayout city, org.bukkit.World world) {
        var samples = new java.util.LinkedHashSet<Long>();
        for (int[] point : new int[][]{{-2400,24},{-2388,24},{-2388,-552},{-2388,-960},{-2388,959},
                {-1728,-552},{-1728,24},{-1718,-970},{-1718,970},{-1776,24},{-2000,-552},
                {960,-916},{912,-960},{1008,-960},{960,-1008},{24,-1100},{1100,24},
                {24,768},{-168,-768},{768,-360},{-768,264},{24,-3000},{3792,24}}) {
            samples.add(((long)(point[0]>>4)<<32) | ((point[1]>>4)&0xffffffffL));
        }
        var spans = EstuaryRoads.PLAN.spans();
        for (int i=0;i<spans.size();i+=73) {
            var span=spans.get(i);
            int a=(span.start()+span.end())/2;
            int x=span.east()?a:span.centre(a), z=span.east()?span.centre(a):a;
            samples.add(((long)(x>>4)<<32) | ((z>>4)&0xffffffffL));
        }
        for (long key:samples) {
            int cx=(int)(key>>32), cz=(int)key;
            var data=org.bukkit.Bukkit.createChunkData(world);
            city.generate(data,cx,cz);
            for (int dx=0;dx<16;dx++) for (int dz=0;dz<16;dz++) {
                int x=cx*16+dx, z=cz*16+dz, cell=EstuaryRoads.cell(x,z);
                if (EstuaryRoads.distance(cell)>3) continue;
                int y=city.groundY(x,z);
                Material top=data.getType(dx,y+1,dz);
                if (!data.getType(dx,y,dz).isSolid()
                        || ((cell & EstuaryRoads.HALF)!=0 ? top!=POLISHED_DEEPSLATE_SLAB : !top.isAir())
                        || !data.getType(dx,y+2,dz).isAir() || !data.getType(dx,y+3,dz).isAir()
                        || EstuaryRoads.deck(cell) && data.getType(dx,62,dz)!=WATER)
                    throw new IllegalStateException("Route obstruée ou inondée en "+x+","+y+","+z+" ("+top+")");
            }
        }
        return samples.size();
    }

    static void check(CityLayout city,org.bukkit.World world,int x,int y,int z,Material expected,PlaceType type) {
        var buffer=org.bukkit.Bukkit.createChunkData(world);
        city.generate(buffer,x>>4,z>>4);
        if(buffer.getType(x&15,y,z&15)!=expected || type!=null && city.placeAt(x,y,z)!=type)
            throw new IllegalStateException(expected+" absent en "+x+","+y+","+z);
    }

    private Estuary() {}
}
