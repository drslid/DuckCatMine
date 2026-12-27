package org.duckcatmine.apocalypse.scenario.city;

import java.util.*;
import org.bukkit.block.BlockFace;
import static java.lang.Math.*;
import static org.duckcatmine.apocalypse.scenario.city.Valley.*;
import static org.duckcatmine.apocalypse.scenario.city.EstuaryRoads.*;

/** Immutable regional network. Intermediate routing nodes do not delimit lots. */
final class ValleyRoads {
    static final int PITCH=192;
    private static final int SIDE=2*Valley.HALF/16;
    static final ValleyRoads PLAN=new ValleyRoads();
    private final short[][] streets=new short[SIDE*SIDE][];
    final List<Link> links;
    final ValleySites sites;
    private final Map<Integer,short[]> approachLevels = new HashMap<>();
    private final BitSet approachRows = new BitSet(SIDE);

    private static final class Node {
        final int i,j,x,z;
        int y;
        Node(int i,int j) {
            this.i=i; this.j=j;
            int a=i*PITCH,b=j*PITCH;
            boolean gate=max(abs(i),abs(j))==6;
            // Keep the terminal and depot forecourts free at their historical coordinates.
            int drift=gate ? 0 : max(abs(i),abs(j))<=13 ? 9 : 31;
            x=a+(j==0 ? 0 : floorMod(CityLayout.mix(81,i,j),2*drift+1)-drift);
            z=b+(i==0 ? 0 : floorMod(CityLayout.mix(52,i,j),2*drift+1)-drift);
            y=gate ? EstuaryRoads.y(EstuaryRoads.cell(x,z)) : clamp(relief(x,z),70,215);
        }
        boolean gate() { return max(abs(i),abs(j))==6; }
    }

    record Link(boolean east,int start,int end,int from,int to,int low,int high,int bend) {
        int centre(int a) {
            double t=clamp((a-start-12.)/(end-start-24),0.,1.);
            return from+(int)round((to-from)*smooth(t)+bend*pow(sin(PI*t),2));
        }
        int level(int a) {
            double t=clamp((a-start-14.)/(end-start-28),0.,1.);
            return low+(int)round((high-low)*t);
        }
        int x(int a) { return east?a:centre(a); }
        int z(int a) { return east?centre(a):a; }
    }
    private record Edge(Node a,Node b,boolean east,long hash) {
        int span() { return east?b.x-a.x:b.z-a.z; }
        boolean trunk() {
            return a.gate() || b.gate() || (east ? a.j==0 || a.j==-3 : a.i==0);
        }
        Link link() {
            int amount=max(abs(a.i),abs(a.j))<=13 ? 6 : min(23,(span()-80)/6);
            int bend=trunk() ? 0 : floorMod(hash,2*amount+1)-amount;
            return new Link(east,east?a.x:a.z,east?b.x:b.z,east?a.z:a.x,east?b.z:b.x,a.y,b.y,bend);
        }
    }

    private static boolean included(int i,int j) {
        int r=max(abs(i),abs(j));
        if (r<=6) return r==6;
        int x=i*PITCH,z=j*PITCH;
        if (i==0 || j==0 && i>=-27 || j==-3 && i>=-25 && i<=-6) return true;
        if (r<=13 && (x>=-1728 || abs(z)>=1248)) return true;
        if (coast(x,z)<-95) return false;
        // Interurban links to the western harbour, factories, orchard villages and salt plain.
        return density(x,z)>.04 || (j==-14 && i>=0 && i<=23)
                || (j==16 && i>=-19 && i<=22) || (i==-25 && abs(j)<=4);
    }

    private ValleyRoads() {
        var nodes=new LinkedHashMap<Integer,Node>();
        var edges=new ArrayList<Edge>();
        for(int i=-34;i<=34;i++) for(int j=-34;j<=34;j++) {
            if(!included(i,j)) continue;
            Node n=new Node(i,j);
            nodes.put(i*100+j,n);
            for(boolean east:new boolean[]{true,false}) {
                Node a=nodes.get(i*100+j-(east?100:1));
                if(a==null || n.gate() && a.gate()) continue;
                if((a.gate() || n.gate()) && (east?j:i)%3!=0) continue;
                edges.add(new Edge(a,n,east,CityLayout.mix(333,i*2+(east?1:0),j)));
            }
        }
        // A spanning tree joins each retained settlement. Add loops more often near dense centres.
        edges.sort(Comparator.comparingLong(e->e.trunk()?Long.MIN_VALUE:e.hash));
        Map<Node,Node> parents=new HashMap<>();
        Node root=nodes.get(600);
        for(Node n:nodes.values()) parents.put(n,n.gate()?root:n);
        var selected=new ArrayList<Edge>();
        for(Edge e:edges) {
            Node a=root(parents,e.a),b=root(parents,e.b);
            if(a!=b || e.trunk() || floorMod(e.hash,100)<8+54*density(e.a.x,e.a.z)) selected.add(e);
            if(a!=b) parents.put(a,b);
        }
        selected.removeIf(e->root(parents,e.a)!=root(parents,root));
        boolean changed;
        do {
            changed=false;
            for(Edge e:selected) {
                int rise=(e.span()-28)/5;
                Node high=e.a.y>e.b.y?e.a:e.b, low=high==e.a?e.b:e.a;
                if(high.y-low.y>rise) {
                    if(high.gate()) throw new IllegalStateException("Raccord central trop raide");
                    high.y=low.y+rise;
                    changed=true;
                }
            }
        } while(changed);
        links=selected.stream().map(Edge::link).toList();
        for(Link l:links) pave(l);
        sites=new ValleySites(this);
        for (var site : sites.all) {
            if (site.use()==ValleySites.Use.STREET && site.front()==BlockFace.EAST
                    && snow(site.x(),site.z())) checkApproach(site);
        }
    }

    // Pilot in the snowy foothills. A bend can make terrain() switch which road
    // shoulder it samples, leaving a two-block step in an otherwise level path.
    // Test the centreline first, then align just the three path lanes to the road.
    private void checkApproach(ValleySites.Site site) {
        int start = site.x()+site.radius()+1, end = site.x()+32;
        int previous = site.y(), centre = site.z()-3;
        for (int x=start; x<end && at(x,centre)==0; x++) {
            int height = terrain(x,centre,relief(x,centre),false);
            if (abs(height-previous)>1) {
                for (int z=centre-1; z<=centre+1; z++) {
                    int road = at(end,z);
                    if (road==0 || abs(y(road)-site.y())>1) continue;
                    approachRows.set((z+Valley.HALF)>>4);
                    for (int u=start; u<end && at(u,z)==0; u++)
                        approachLevels.computeIfAbsent(index(u,z), k -> new short[256])[slot(u,z)] = (short)y(road);
                }
                return;
            }
            previous=height;
        }
    }

    private static Node root(Map<Node,Node> parents,Node node) {
        while(parents.get(node)!=node) {
            parents.put(node,parents.get(parents.get(node)));
            node=parents.get(node);
        }
        return node;
    }

    private static int index(int x,int z) { return ((z+Valley.HALF)>>4)*SIDE+((x+Valley.HALF)>>4); }
    private static int slot(int x,int z) { return (z&15)*16+(x&15); }

    private void pave(Link l) {
        for(int a=l.start;a<=l.end;a++) {
            int cx=l.x(a),cz=l.z(a),level=l.level(a);
            boolean ramp=l.level(a-1)>level || l.level(a+1)>level;
            for(int d=-5;d<=5;d++) {
                int x=cx+(l.east?0:d), z=cz+(l.east?d:0);
                if(Estuary.radius(x,z)<=JOIN) continue;
                int index=index(x,z),slot=slot(x,z);
                if(streets[index]==null) streets[index]=new short[256];
                int old=streets[index][slot];
                if(old!=0 && y(old)!=level) throw new IllegalStateException("Talus en travers de la route "+x+","+z);
                streets[index][slot]=(short)(level | min(abs(d),distance(old))<<8 | (l.east?EAST:SOUTH)
                        | (old&(EAST|SOUTH)) | (ramp?EstuaryRoads.HALF:0) | (coast(x,z)<0?DECK:0));
            }
        }
    }

    int at(int x,int z) {
        int r=Estuary.radius(x,z);
        if(r<=JOIN) return EstuaryRoads.cell(x,z);
        if(r>=Valley.HALF) return 0;
        var chunk=streets[index(x,z)];
        return chunk==null?0:chunk[slot(x,z)];
    }

    int terrain(int x,int z,int natural,boolean levelApproaches) {
        int cell=at(x,z);
        if(cell!=0) return deck(cell)?min(natural,61):y(cell);
        if (levelApproaches && Estuary.radius(x,z)<Valley.HALF && approachRows.get((z+Valley.HALF)>>4)) {
            short[] levels=approachLevels.get(index(x,z));
            if (levels!=null && levels[slot(x,z)]!=0) return levels[slot(x,z)];
        }
        int level=sites.grade(x,z,natural);
        if(sites.pad(x,z) || natural<62) return level;
        for(int d=6;d<=18;d+=6) for(int sign=-1;sign<=1;sign+=2) {
            int other=at(x+sign*d,z);
            if((other&SOUTH)==0) other=at(x,z+sign*d);
            if(other!=0 && !deck(other)) {
                double w=smooth((d-5+distance(other))/20.);
                return (int)round(y(other)+(level-y(other))*w);
            }
        }
        return level;
    }
}
