package org.duckcatmine.apocalypse.radar;

import java.util.*;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.map.*;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.*;
import org.duckcatmine.apocalypse.scenario.city.CityDirectory.Address;

/** Printed street plan. No entity scan, exploration requirement or terrain reads from the live world. */
@SuppressWarnings("deprecation")
final class CityMap extends MapRenderer {
    private static final int INK=0x101b26, PAPER=0xffefcf, RED=0xff1515;
    enum Page { QUARTIER, VILLE, METRO, REGION }
    enum Filter {
        TOUS, SOINS, VIVRES, BOUTIQUES, ESSENCE, TRANSPORTS, SECURITE;
        boolean accepts(Address a) {
            char c=symbol(a);
            return switch(this) {
                case TOUS -> true;
                case SOINS -> c=='H';
                case VIVRES -> c=='F';
                case BOUTIQUES -> c=='$' || c=='A';
                case ESSENCE -> c=='E';
                case TRANSPORTS -> c=='M' || c=='X';
                case SECURITE -> c=='P' || c=='A';
            };
        }
    }

    static char symbol(Address a) {
        return switch(a.kind()) {
            case "hospital","pharmacy" -> 'H';
            case "supermarket","bar","cafe","restaurant","greenhouse","farm" -> 'F';
            case "police","fire_station","firestation","checkpoint" -> 'P';
            case "gas_station" -> 'E';
            case "armory" -> 'A';
            case "metro" -> 'M';
            case "express" -> 'X';
            case "harbour","town_hall","church","school","lab","library" -> 'i';
            default -> '$';
        };
    }

    record View(Page page, Filter filter, int x, int z, int scale) {
        static View at(Page page, Filter filter, int x, int z, CityLayout city) {
            int radius=Math.max(Math.abs(x),Math.abs(z));
            if(page==Page.REGION)
                return new View(page,filter,0,0,city.valley()?156:city.estuary()?78:Math.max(32,radius/48+1));
            if(page==Page.METRO || page==Page.VILLE && radius<=600)
                return new View(page,filter,0,0,Math.max(12,(radius+48)/49));
            int scale=page==Page.QUARTIER?2:12;
            int grid=32*scale;
            return new View(page,filter,Math.floorDiv(x+grid/2,grid)*grid,Math.floorDiv(z+grid/2,grid)*grid,scale);
        }
        int col(int px) { return 64+Math.round((px-x)/(float)scale); }
        int row(int pz) { return 64+Math.round((pz-z)/(float)scale); }
        boolean shows(Address a) {
            if(page==Page.METRO) return a.kind().equals("metro");
            if(page==Page.REGION && filter==Filter.TOUS)
                return a.kind().equals("express") || a.kind().equals("harbour") || a.label().equals("Horizon") || a.kind().equals("hospital");
            return filter.accepts(a);
        }
    }

    record Aim(View view,float yaw,float pitch,int border) {
        Cursor move(float facing,float tilt) {
            double turn=Math.IEEEremainder(facing-yaw,360);
            int u=Math.clamp(64+Math.round(turn*2),3,124);
            int v=Math.clamp(64+Math.round((tilt-pitch)*2),15,112);
            return new Cursor(u,v);
        }

        Address select(Cursor cursor,List<Address> markers) {
            Address best=null;
            int limit=17;
            for(var a:markers) {
                int dx=view.col(a.x())-cursor.x, dz=view.row(a.z())-cursor.z;
                int distance=dx*dx+dz*dz;
                if(distance<limit) { best=a; limit=distance; }
            }
            if(best!=null) return best;
            int x=view.x+(cursor.x-64)*view.scale, z=view.z+(cursor.z-64)*view.scale;
            return x < -border || x>=border || z < -border || z>=border ? null : new Address("pin","Repère",x,z);
        }
    }

    record Cursor(int x,int z) {}

    private static final class State {
        Page page=Page.QUARTIER;
        Filter filter=Filter.TOUS;
        View view;
        Aim aim;
        Cursor cursor;
        List<Address> markers=List.of();
        int x=Integer.MIN_VALUE,z;
        int clicked=-1;
        GpsChart base;
        byte[] sent;
    }

    private final Map<UUID,State> readers=new HashMap<>();
    private final DuckCatApocalypse plugin;
    private CityLayout layout;
    private CityDirectory directory;

    CityMap(DuckCatApocalypse plugin) { super(true); this.plugin=plugin; }
    void forget(UUID id) { readers.remove(id); }
    void clear() { readers.clear(); }

    private State state(Player p) {
        var city=CityLayout.of(p.getWorld());
        if(layout!=city) {
            clear();
            layout=city;
            directory=new CityDirectory(city);
        }
        return readers.computeIfAbsent(p.getUniqueId(),id->new State());
    }

    void use(PlayerInteractEvent event) {
        Player p=event.getPlayer();
        if((!event.getAction().isRightClick() && !event.getAction().isLeftClick()) || !plugin.items().is(event.getItem(),ItemRegistry.CITY_MAP)
                || !plugin.sessions().canAssist(p) || !plugin.scenario().generatedCity()) return;
        event.setCancelled(true);
        if(event.getHand()!=EquipmentSlot.HAND) return;
        var s=state(p);
        if(s.clicked==p.getTicksLived()) return;
        s.clicked=p.getTicksLived();
        if(event.getAction().isLeftClick()) {
            var at=p.getLocation();
            if(s.aim==null) {
                var view=View.at(s.page,s.filter,at.getBlockX(),at.getBlockZ(),layout);
                s.aim=new Aim(view,at.getYaw(),at.getPitch(),(int)(p.getWorld().getWorldBorder().getSize()/2));
                s.markers=markers(directory,view);
                Text.info(p,"Tourne la tête pour déplacer le viseur · clic droit pour guider · clic gauche pour annuler.");
            } else {
                s.aim=null;
                Text.info(p,"Sélection annulée.");
            }
            s.cursor=null;
            s.x=Integer.MIN_VALUE;
            return;
        }
        if(s.aim!=null) {
            // Confirm the last cursor drawn, even if the player turned since the map frame.
            if(s.cursor==null) return;
            var target=s.aim.select(s.cursor,s.markers);
            if(target==null) { Text.error(p,"Hors de la carte. Vise à l’intérieur de la région."); return; }
            s.aim=null;
            s.cursor=null;
            s.x=Integer.MIN_VALUE;
            plugin.radar().navigate(p,target);
            return;
        }
        if(p.isSneaking()) {
            if(s.page==Page.METRO) s.page=Page.VILLE;
            s.filter=Filter.values()[(s.filter.ordinal()+1)%Filter.values().length];
        } else {
            s.page=Page.values()[(s.page.ordinal()+1)%Page.values().length];
            s.filter=Filter.TOUS;
        }
        var loc=p.getLocation();
        int x=loc.getBlockX(),z=loc.getBlockZ();
        var v=View.at(s.page,s.filter,x,z,layout);
        var near=nearest(directory,v,x,z);
        Text.info(p,s.page+" · "+s.filter+(near==null?"":" · "+near.label()+" à "+Math.round(near.distance(x,z))
                +" m · X "+near.x()+" Z "+near.z()));
    }

    private static Address nearest(CityDirectory directory,View v,int x,int z) {
        Address best=null;
        double distance=Double.MAX_VALUE;
        for(var a:directory.addresses()) {
            int dx=a.x()-x,dz=a.z()-z;
            double d=(double)dx*dx+(double)dz*dz;
            if(d<distance && v.shows(a)) { distance=d; best=a; }
        }
        return best;
    }

    @Override public void render(MapView map,MapCanvas canvas,Player player) {
        if(!plugin.sessions().canAssist(player) || !plugin.scenario().generatedCity()) {
            if(readers.remove(player.getUniqueId())!=null)
                for(int i=0;i<16384;i++) canvas.setPixel(i%128,i/128,RadarService.color(INK));
            return;
        }
        State s=state(player);
        var at=player.getLocation();
        int x=at.getBlockX(),z=at.getBlockZ();
        var cursor=s.aim==null?null:s.aim.move(at.getYaw(),at.getPitch());
        if(s.view!=null && Objects.equals(cursor,s.cursor) && s.x==x && s.z==z && s.view.page==s.page && s.view.filter==s.filter) return;
        s.cursor=cursor;
        var v=s.aim==null?View.at(s.page,s.filter,x,z,layout):s.aim.view;
        if(!v.equals(s.view)) {
            s.base=background(layout,directory,v);
            s.view=v;
        }
        s.x=x; s.z=z;
        var chart=overlay(s.base,v,nearest(directory,v,x,z),x,z,layout.regionalMetro());
        if(cursor!=null) {
            var choice=s.aim.select(cursor,s.markers);
            RadarService.strip(chart,0,"Clic droit : GPS",Gps.GUIDE);
            RadarService.strip(chart,117,choice==null?"Hors region":choice.kind().equals("pin")
                    ?"X "+choice.x()+" Z "+choice.z():choice.label(),Gps.GUIDE);
            for(int i=-5;i<=5;i++) if(Math.abs(i)>=2) {
                int color= Math.abs(i)==5?INK:Gps.GUIDE;
                dot(chart,cursor.x+i,cursor.z,color);
                dot(chart,cursor.x,cursor.z+i,color);
            }
        }
        boolean fresh=s.sent==null;
        if(fresh) s.sent=new byte[16384];
        for(int i=0;i<s.sent.length;i++) {
            byte color=RadarService.color(chart.pixels[i/128][i%128]);
            if(fresh || color!=s.sent[i]) canvas.setPixel(i%128,i/128,color);
            s.sent[i]=color;
        }
    }

    private static GpsChart background(CityLayout city,CityDirectory directory,View v) {
        var chart=new GpsChart(128,1,180);
        for(int j=11;j<117;j++) for(int i=0;i<128;i++) {
            int x=v.x+(i-64)*v.scale,z=v.z+(j-64)*v.scale;
            int color=0x4e745b;
            if(v.page==Page.METRO) color=0x243543;
            else if(v.page==Page.REGION && city.estuary() &&
                    Math.max(Math.abs(x),Math.abs(z))>(city.valley()?Valley.HALF:3840)) color=INK;
            else if(v.page!=Page.REGION && city.roadway(x,z)) color=0xd4c59f;
            else if(city.estuary() && city.flooded(x,z)) color=0x266991;
            else if(v.page==Page.REGION) color=switch(city.district(x,z)) {
                case "Hauts de givre" -> 0x9caebd;
                case "Salines rouges" -> 0xb77b50;
                case "Canopée" -> 0x265842;
                default -> 0x687775;
            };
            else if(city.isStreet(x,z)) color=0x998e76;
            chart.pixels[j][i]=color;
        }
        if(v.page==Page.QUARTIER || v.page==Page.VILLE) for(var b:directory.blocks()) {
            int left=v.col(b.left()),right=v.col(b.right()),top=v.row(b.top()),bottom=v.row(b.bottom());
            if(left>127 || right<0 || bottom<11 || top>116) continue;
            for(int j=Math.max(11,top);j<=Math.min(116,bottom);j++)
                for(int i=Math.max(0,left);i<=Math.min(127,right);i++)
                    chart.pixels[j][i]=b.park()?0x2e5b3b:
                            i==left || i==right || j==top || j==bottom?0x47494d:0x858487;
        }
        if(v.page==Page.REGION && city.valley())
            CityDirectory.regionalRoads((x,z)->dot(chart,v.col(x),v.row(z),0xa49772));
        if(v.page!=Page.REGION || city.regionalMetro()) {
            for(var route:city.regionalMetro()?MetroNetwork.ALL_ROUTES:MetroNetwork.ROUTES) {
                int color=MetroNetwork.color(route.line());
                for(var t:route.tracks()) dot(chart,v.col(t.x()),v.row(t.z()),color);
            }
            for(var stop:MetroNetwork.stops(city)) {
                int color=MetroNetwork.color(stop.line());
                int x=v.col(stop.x()),z=v.row(stop.z()),u=v.col(stop.entryX()),w=v.row(stop.entryZ());
                while(x!=u || z!=w) {
                    dot(chart,x,z,color);
                    x+=Integer.signum(u-x); z+=Integer.signum(w-z);
                }
            }
        }
        for(var a:markers(directory,v)) marker(chart,v.col(a.x()),v.row(a.z()),a,v.page!=Page.QUARTIER);
        return chart;
    }

    private static List<Address> markers(CityDirectory directory,View v) {
        var result=new ArrayList<Address>();
        var visible=new ArrayList<Address>();
        for(var a:directory.addresses()) {
            int x=v.col(a.x()),z=v.row(a.z());
            if(x>=3 && x<=124 && z>=15 && z<=112 && v.shows(a)) visible.add(a);
        }
        visible.sort(Comparator.comparingInt(CityMap::priority).thenComparingDouble(a->a.distance(v.x,v.z)));
        var used=new boolean[128][128];
        for(var a:visible) {
            int x=v.col(a.x()),z=v.row(a.z());
            if(used[z][x]) continue;
            boolean small=v.page!=Page.QUARTIER;
            int pad=small?3:8;
            for(int j=Math.max(0,z-pad);j<=Math.min(127,z+pad);j++)
                Arrays.fill(used[j],Math.max(0,x-pad),Math.min(128,x+pad+1),true);
            result.add(a);
        }
        return result;
    }

    private static int priority(Address a) {
        return switch(a.kind()) {
            case "hospital","express" -> 0;
            case "metro","supermarket","police","gas_station" -> 1;
            default -> 2;
        };
    }
    private static void dot(GpsChart chart,int x,int z,int color) {
        if(x>=0 && x<128 && z>=11 && z<117) chart.pixels[z][x]=color;
    }
    private static void marker(GpsChart chart,int x,int z,Address a,boolean small) {
        char c=symbol(a);
        int color=switch(c) {
            case 'M' -> MetroNetwork.color(a.label().substring(0,2));
            case 'H' -> 0x66ff9c;
            case 'F' -> 0xffc549;
            case 'E','A' -> 0xff9140;
            case 'P' -> 0x79aaff;
            case 'X' -> PAPER;
            default -> 0x5ce8ff;
        };
        int r=small?1:4;
        for(int j=-r;j<=r;j++) for(int i=-r;i<=r;i++)
            dot(chart,x+i,z+j,Math.max(Math.abs(i),Math.abs(j))==r?INK:color);
        if(small) {
            if(c=='H' || c=='X') for(int i=-1;i<=1;i++) {
                dot(chart,x+i,z,color);
                dot(chart,x,z+i,color);
            }
            return;
        }
        var glyph=MinecraftFont.Font.getChar(c);
        for(int j=0;j<7;j++) for(int i=0;i<glyph.getWidth();i++)
            if(glyph.get(j,i)) dot(chart,x+i-glyph.getWidth()/2,z+j-3,INK);
    }

    private static GpsChart overlay(GpsChart base,View v,Address near,int x,int z,boolean regional) {
        var chart=new GpsChart(128,1,180);
        for(int j=11;j<117;j++) System.arraycopy(base.pixels[j],0,chart.pixels[j],0,128);
        int u=v.col(x),w=v.row(z);
        String label="N "+(v.filter==Filter.TOUS?v.page:v.filter);
        if(regional && v.page==Page.REGION && v.filter==Filter.TOUS) label="M6   M7   M8   M9";
        else if(v.page==Page.METRO) label="M1  M2  M3   M4   M5";
        else if(v.page!=Page.REGION) label+=" "+(128*v.scale)+"m";
        RadarService.strip(chart,0,label,PAPER);
        if(regional && v.page==Page.REGION) for(int i=0;i<4;i++)
            Arrays.fill(chart.pixels[10],i*32,i*32+32,MetroNetwork.color("M"+(6+i)));
        if(v.page==Page.METRO) for(int i=1;i<=5;i++)
            Arrays.fill(chart.pixels[10],(i-1)*25,i*25,MetroNetwork.color("M"+i));
        if(near!=null) {
            double d=near.distance(x,z);
            int dx=near.x()-x,dz=near.z()-z;
            String name=switch(near.kind()) {
                case "clothing" -> "Vetements";
                case "gas_station" -> "Essence";
                case "repair_shop" -> "Reparation";
                case "fire_station" -> "Pompiers";
                default -> near.label();
            };
            String metres=d>999?String.format(Locale.ROOT,"%.1fkm",d/1000):Math.round(d)+"m";
            RadarService.strip(chart,117,metres+" "+name,PAPER);
            if(v.filter!=Filter.TOUS || v.page==Page.METRO) {
                double factor=Math.min(1,Math.min((dx<0?u-5:122-u)*v.scale/(double)Math.max(1,Math.abs(dx)),
                        (dz<0?w-16:111-w)*v.scale/(double)Math.max(1,Math.abs(dz))));
                marker(chart,u+(int)Math.round(dx*factor/v.scale),w+(int)Math.round(dz*factor/v.scale),near,false);
            }
        } else RadarService.strip(chart,117,"Aucun lieu",PAPER);
        // Keep the player visible even on a station, over a landmark or on a bridge.
        for(int j=-3;j<=3;j++) for(int i=-3;i<=3;i++) {
            int r=i*i+j*j;
            if(r<=10) dot(chart,u+i,w+j,r<=4?RED:r<=8?PAPER:INK);
        }
        return chart;
    }

    static String verify(World world) {
        int count=world.getLoadedChunks().length;
        var city=CityLayout.of(world.getSeed(),true,true,4);
        var directory=new CityDirectory(city);
        for(var page:Page.values()) {
            var v=View.at(page,Filter.TOUS,-168,-360,city);
            var near=nearest(directory,v,-168,-360);
            var chart=overlay(background(city,directory,v),v,near,-168,-360,true);
            if(near==null || chart.pixels[v.row(-360)][v.col(-168)]!=RED)
                throw new IllegalStateException("Plan incomplet "+page);
        }
        if(count!=world.getLoadedChunks().length) throw new IllegalStateException("Chargement de terrain");
        return "GPS distinct, 4 vues, point rouge et "+directory.addresses().size()+" adresses sans chargement";
    }
}
