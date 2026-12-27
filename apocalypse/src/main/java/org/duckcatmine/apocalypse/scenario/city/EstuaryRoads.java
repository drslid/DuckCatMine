package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import static org.duckcatmine.apocalypse.scenario.city.Estuary.*;

/** The same longitudinal sections drive terrain, bridge decks, spawns and navigation.
 * Only chunks crossed by streets allocate cells. No Bukkit or world reads. */
final class EstuaryRoads {
    static final int OUTER = EDGE - 12, QUAY = -1718, SEA_WALL = 970;
    static final int LIMIT = 3792;
    static final int EAST = 1 << 11, SOUTH = 1 << 12, DECK = 1 << 13, HALF = 1 << 14;
    private static final int SIDE = 2 * EDGE / 16;
    private static final int[] SHOULDERS = {-6,6};
    static final EstuaryRoads PLAN = new EstuaryRoads();
    private final short[][] chunks = new short[SIDE * SIDE][];
    private final List<Span> spans = new ArrayList<>();

    record Span(boolean east, int line, int start, int end, int low, int high, int bend) {
        int centre(int along) {
            if (bend == 0) return line;
            double t = (along - start) / (double)(end - start);
            return line + (int)Math.round(bend * Math.pow(Math.sin(Math.PI * t), 2));
        }
        int level(int along) {
            // Reserve a flat landing under both sides of each intersection.
            int landing = Math.min(12, (end - start) / 5);
            double t = Math.clamp((along - start - landing) / (double)(end - start - 2 * landing), 0, 1);
            return low + (int)Math.round((high - low) * t);
        }
    }

    private static int axis(int i) {
        if (i == -18) return QUAY;
        return Math.clamp(i * TILE, -OUTER, OUTER);
    }

    private static int nodeZ(int i, int j) {
        if (i <= -18 && Math.abs(j) == 10) return Integer.signum(j) * SEA_WALL;
        return Math.clamp(j * TILE, -OUTER, OUTER);
    }

    private static int elevation(int x, int z) {
        int radius = radius(x, z);
        if (radius <= CORE || radius >= OUTER || x <= QUAY && Math.abs(z) <= SEA_WALL) return 64;
        if (Math.abs(x - 960) <= 48 && Math.abs(z + 960) <= 48) return height(960,-960);
        // Keep the four filling stations level with their access streets.
        if (Math.min(Math.abs(x),Math.abs(z)) <= 96 && (radius == 1056 || radius == 1152))
            return height(Math.abs(x) > 96 ? Integer.signum(x)*1080 : 48,
                    Math.abs(z) > 96 ? Integer.signum(z)*1080 : 48);
        return Math.min(height(x,z), 64 + (OUTER - radius) / 6);
    }

    private EstuaryRoads() {
        for (int i = -25; i <= 25; i++) for (int j = -25; j <= 25; j++) {
            int x = axis(i), z = nodeZ(i,j);
            if (i < 25 && (Math.abs(j) >= 8 || i < -8 || i >= 8)
                    && (i >= -18 || Math.abs(j) >= 10)) {
                int end = axis(i + 1);
                // The two quay corners run ten blocks farther inland than the normal row.
                int line = i == -18 ? nodeZ(i+1,j) : z;
                if (j == -10 && (i == 9 || i == 10))
                    street(true, line, i == 9 ? x : 1008, i == 9 ? 912 : end, false);
                else street(true, line, x, end, Math.abs(j) != 8 && Math.abs(j) != 25
                        && !(i <= -18 && Math.abs(j) == 10));
            }
            if (j < 25 && (Math.abs(i) >= 8 || j < -8 || j >= 8)
                    && (i >= -18 || j < -10 || j >= 10)) {
                int end = nodeZ(i,j+1);
                if (i == 10 && (j == -11 || j == -10))
                    street(false, x, j == -11 ? z : -912, j == -11 ? -1008 : end, false);
                else street(false, x, z, end, Math.abs(i) != 8 && Math.abs(i) != 25 && i != -18);
            }
        }
        // NEXUS: take the perimeter instead of driving through the laboratory.
        for (int side : new int[]{-48,48}) {
            street(true, -960 + side, 912, 1008, false);
            street(false, 960 + side, -1008, -912, false);
        }
        street(false, 960, -928, -912, false);
        for (boolean east : new boolean[]{true,false}) {
            for (int line = -CityLayout.CITY_EDGE + CityLayout.CELL; line < CityLayout.CITY_EDGE; line += CityLayout.CELL) {
                if (!StreetPlan.through(east,line)) continue;
                street(east,line,-CORE,-604,false);
                street(east,line,604,CORE,false);
            }
            street(east,24,-1152,-1056,false);
            street(east,24,1056,1152,false);
            street(east,24,OUTER,EDGE-1,false);
            if (!east) street(false,24,-EDGE,-OUTER,false);
        }
        // A western viaduct joins both crossings. Keep six blocks of headroom over the shipping channel.
        add(new Span(false,-OUTER,-SEA_WALL,-900,64,69,0));
        add(new Span(false,-OUTER,-900,900,69,69,0));
        add(new Span(false,-OUTER,900,SEA_WALL,69,64,0));
        for (int z : new int[]{24,-552}) {
            add(new Span(true,z,-OUTER,-1776,69,69,0));
            add(new Span(true,z,-1776,QUAY,69,64,0));
        }
        add(new Span(true,24,-EDGE,-OUTER,69,69,0));
    }

    private void street(boolean east, int line, int start, int end, boolean curve) {
        if (Math.abs(line) == 1056 || Math.abs(line) == 1152) curve = false;
        int low = east ? elevation(start,line) : elevation(line,start);
        int high = east ? elevation(end,line) : elevation(line,end);
        int bend = curve ? Math.floorMod(CityLayout.mix(721,line,start),17)-8 : 0;
        add(new Span(east,line,start,end,low,high,bend));
    }

    private void add(Span s) {
        spans.add(s);
        for (int a=s.start; a<=s.end; a++) {
            int centre=s.centre(a), level=s.level(a);
            boolean ramp = a>s.start && s.level(a-1)>level || a<s.end && s.level(a+1)>level;
            for (int offset=-5; offset<=5; offset++) {
                int x=s.east?a:centre+offset, z=s.east?centre+offset:a;
                int index=index(x,z), slot=slot(x,z);
                if (chunks[index]==null) chunks[index]=new short[256];
                int old=chunks[index][slot];
                if (old!=0 && level!=y(old))
                    throw new IllegalStateException("Raccord dénivelé en "+x+","+z+" : "+level+" / "+y(old));
                int distance=Math.min(Math.abs(offset),distance(old));
                chunks[index][slot]=(short)(level | distance<<8 | (s.east?EAST:SOUTH)
                        | (old & (EAST|SOUTH)) | (ramp?HALF:0) | (flooded(x,z)?DECK:0));
            }
        }
    }

    List<Span> spans() { return List.copyOf(spans); }
    private static int index(int x,int z) { return ((z+EDGE)>>4)*SIDE+((x+EDGE)>>4); }
    private static int slot(int x,int z) { return (z&15)*16+(x&15); }
    int at(int x,int z) {
        if (x < -EDGE || x >= EDGE || z < -EDGE || z >= EDGE) return 0;
        short[] chunk=chunks[index(x,z)];
        return chunk==null?0:chunk[slot(x,z)];
    }
    static int distance(int cell) { return cell==0?99:(cell>>8)&7; }
    static int y(int cell) { return cell & 255; }
    static boolean deck(int cell) { return (cell & DECK)!=0; }
    static boolean crossing(int cell) { return (cell & (EAST|SOUTH))==(EAST|SOUTH); }
    static int along(int cell,int x,int z) { return (cell&EAST)!=0 ? x : z; }

    static boolean zebra(int cell,int x,int z) {
        if (deck(cell) || distance(cell)>3 || crossing(cell) || (cell&HALF)!=0) return false;
        int along=along(cell,x,z);
        if (Math.abs(along)%TILE!=8 && Math.abs(along)%TILE!=9) return false;
        int delta=-Integer.signum(along)*(Math.abs(along)%TILE);
        int middle=(cell&EAST)!=0 ? PLAN.at(x+delta,z) : PLAN.at(x,z+delta);
        return crossing(middle) && y(middle)==y(cell) && distance(cell)%2==1;
    }

    // Forest exits end in turning circles before the world border.
    static int forestDistance(int x, int z) {
        int r = radius(x,z);
        if (r < EDGE || r > LIMIT + 9) return 99;
        int offset = Math.min(Math.abs(x-24),Math.abs(z-24));
        if (r < LIMIT-9 || r <= LIMIT && offset <= 3) return offset;
        int d2 = (r-LIMIT)*(r-LIMIT)+offset*offset;
        return d2 <= 49 ? 2 : d2 <= 81 ? 4 : r <= LIMIT ? offset : 99;
    }

    private static int forestLevel(int x,int z,int r) {
        int rise = z < -EDGE ? 56 : 12;
        double t = Math.clamp((r-EDGE)/400.,0.,1.);
        double westRamp = x < -EDGE ? 5*(1-t) : 0;
        return 64 + (int)Math.round(rise*t + westRamp + 6*t*Math.sin((r-EDGE)*.012));
    }

    static int cell(int x,int z) {
        if (x >= -EDGE && x < EDGE && z >= -EDGE && z < EDGE)
            return PLAN.at(x,z);
        int distance = forestDistance(x,z);
        if (distance > 5) return 0;
        int r = Math.min(LIMIT-10,radius(x,z));
        int level = forestLevel(x,z,r);
        boolean ramp = r < LIMIT-10 && (forestLevel(x,z,r-1)>level || forestLevel(x,z,r+1)>level);
        return level | distance<<8 | (Math.abs(x)>Math.abs(z)?EAST:SOUTH) | (ramp?HALF:0);
    }

    // A cutting or embankment joins the pavement to the old relief. The central 60x60
    // building pads, the submerged harbour floor and the four historic checkpoints stay intact.
    static int bank(int x,int z,int natural) {
        if (flooded(x,z)) return natural;
        int r=radius(x,z);
        if (r >= EDGE) {
            int offset=Math.min(Math.abs(x-24),Math.abs(z-24));
            if (r>LIMIT+20 || offset>25) return natural;
            double gap = Math.max(0, Math.hypot(offset,Math.max(0,r-LIMIT))-5);
            return blend(natural,forestLevel(x,z,Math.min(LIMIT-10,r)),gap,20);
        }
        if (r<CORE-12 && Math.abs(x-24)>16 && Math.abs(z-24)>16) {
            if (Math.min(CityLayout.roadDistance(x),CityLayout.roadDistance(z))>14) return natural;
        }
        int nearest=99, level=natural;
        for (int step : SHOULDERS) {
            int across=PLAN.at(x+step,z), along=PLAN.at(x,z+step);
            if (across!=0 && (across&SOUTH)!=0 && distance(across)<nearest) {
                nearest=distance(across);
                level=y(across);
            }
            if (along!=0 && (along&EAST)!=0 && distance(along)<nearest) {
                nearest=distance(along);
                level=y(along);
            }
        }
        return nearest>5 ? natural : blend(natural,level,nearest+1,7);
    }

    private static int blend(int natural,int level,double distance,int width) {
        return (int)Math.round(level+(natural-level)*Math.min(1,distance/width));
    }
}
