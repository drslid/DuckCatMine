package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashSet;
import org.bukkit.World;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import static org.bukkit.Material.*;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;

/** SelfTest only. Walk each plan from the outside, without loading a live chunk. */
public final class BuildingAudit {
    private BuildingAudit() {}

    static void walk(BlueprintCanvas plan,Pos start) {
        walk(plan,start,null);
    }

    private static int walk(BlueprintCanvas plan,Pos start,CityLayout city) {
        if (!AccessAudit.stand(plan.blocks,start)) throw new IllegalStateException("Entrée obstruée "+start);
        var visited=AccessAudit.walk(plan,start,p->true,true);
        for(var p:plan.containers.keySet()) if (!AccessAudit.adjacent(visited,p))
            throw new IllegalStateException("Stock inaccessible "+p+" "+plan.containers.get(p)+" depuis "+start);
        if(city!=null) RegionalAccess.verify(plan,visited);
        int basins=0;
        for(var entry:plan.blocks.entrySet()) {
            var p=entry.getKey();
            if(city!=null && entry.getValue() instanceof org.bukkit.block.data.type.TripwireHook tap
                    && plan.blocks.getOrDefault(new Pos(p.x(),p.y()-1,p.z()),B.AIR).getMaterial()==CAULDRON) {
                var face=tap.getFacing();
                var approach=new Pos(p.x()+face.getModX(),p.y()-1,p.z()+face.getModZ());
                var back=new Pos(p.x()-face.getModX(),p.y(),p.z()-face.getModZ());
                if(!visited.contains(approach) || !plan.blocks.getOrDefault(back,B.AIR).getMaterial().isOccluding()
                        || !LivingRooms.basin(city,p.x(),p.y()-1,p.z(),true))
                    throw new IllegalStateException("Robinet inaccessible ou hors plan "+p);
                basins++;
            }
            if(city!=null && entry.getValue() instanceof org.bukkit.block.data.type.Stairs stairs) {
                if(stairs.getMaterial()==POLISHED_ANDESITE_STAIRS) RegionalAccess.stair(plan,visited,p,stairs);
                else if(!plan.decor.isEmpty() && !RegionalAccess.approach(visited,p,0))
                    throw new IllegalStateException("Assise inaccessible "+p);
            }
            if(city!=null && !plan.decor.isEmpty() && entry.getValue() instanceof org.bukkit.block.data.type.Furnace oven
                    && plan.containers.entrySet().stream().anyMatch(e->e.getKey().y()==p.y() && e.getValue()==PlaceType.KITCHEN)
                    && !visited.contains(new Pos(p.x()+oven.getFacing().getModX(),p.y(),p.z()+oven.getFacing().getModZ())))
                throw new IllegalStateException("Four inaccessible "+p);
            if(entry.getValue() instanceof Bed bed && !(city==null?AccessAudit.adjacent(visited,p):RegionalAccess.bed(visited,p,bed)))
                throw new IllegalStateException("Lit inaccessible "+p);
            if(entry.getValue() instanceof Door door && door.getHalf()==org.bukkit.block.data.Bisected.Half.BOTTOM) {
                if(!(plan.blocks.get(new Pos(p.x(),p.y()+1,p.z())) instanceof Door top) || top.getFacing()!=door.getFacing()
                        || top.getHalf()==door.getHalf() || !visited.contains(p))
                    throw new IllegalStateException("Porte inaccessible "+p);
            }
        }
        if(city!=null && basins!=plan.containers.values().stream()
                .filter(p->p==PlaceType.KITCHEN || p==PlaceType.BATHROOM).count())
            throw new IllegalStateException("Décompte des robinets du logement "+start+" : "+basins);
        return basins;
    }

    private static void export(String name,BlueprintCanvas plan,int x,int y,int z) {
        try {
            var dir=java.nio.file.Files.createDirectories(java.nio.file.Path.of("brisants"));
            try(var out=java.nio.file.Files.newBufferedWriter(dir.resolve(name+".tsv"))) {
                for(var entry:plan.blocks.entrySet()) {
                    var p=entry.getKey();
                    var type=plan.containers.get(p);
                    out.write((p.x()-x)+"\t"+(p.y()-y)+"\t"+(p.z()-z)+"\t"+entry.getValue().getAsString()
                            +"\t"+(type==null?"":type.id())+"\n");
                }
            }
        } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    private static void examples(BlueprintCanvas port) {
        export("port",port,Seaport.ENTRY,63,-40);
        var house=new BlueprintCanvas();
        ValleyHomes.build(new Frame(house,0,0,35,35,org.bukkit.block.BlockFace.NORTH),65,WHITE_CONCRETE,111,false,true,true);
        export("maison",house,14,65,0);
        for(var type:new PlaceType[]{PlaceType.HOUSE,PlaceType.CAFE}) {
            var lot=new BlueprintCanvas();
            EstuaryBlocks.build(lot,0,65,0,WHITE_CONCRETE,type,type==PlaceType.HOUSE?3:1,111,false,true);
            export(type==PlaceType.HOUSE?"immeuble":"cafe",lot,9,65,0);
        }
        for(boolean fort:new boolean[]{false,true}) {
            var depot=new BlueprintCanvas();
            EstuaryBlocks.depot(depot,0,66,0,fort,111,true);
            export(fort?"fort":"marche",depot,24,66,0);
        }
    }

    public static String verify(World world) {
        var city=CityLayout.of(world.getSeed(),true,true,6);
        var sites=ValleyRoads.PLAN.sites;
        boolean full=java.nio.file.Files.isRegularFile(java.nio.file.Path.of(".full-city-audit"));
        int homes=0,wet=0,centre=0,inner=0,basins=0;
        var seen=new HashSet<String>();
        var errors=new java.util.ArrayList<String>();
        var checked=new HashSet<String>();
        var exported=java.util.EnumSet.noneOf(PlaceType.class);
        for(var site:sites.all) {
            var plan=new BlueprintCanvas();
            long h=site.key()^city.seed();
            if(site.use()==ValleySites.Use.PORT) {
                wet++;
                int x=site.x()-20,z=site.z()-12;
                Seaport.boathouse(plan,x,z,h);
                if(plan.blocks.values().stream().anyMatch(b->b instanceof Door)) throw new IllegalStateException("Porte en mer");
                if(full && wet==1) export("entrepot",plan,x,63,z);
                plan.containers.remove(new Pos(x+14,58,z+6)); // dive cache
                walk(plan,new Pos(x+8,64,z-2));
                if(wet==1) {
                    Estuary.check(city,world,x+16,61,z+2,WATER,null);
                    Estuary.check(city,world,x+12,61,z+2,GLASS,null);
                    Estuary.check(city,world,x+11,61,z+2,AIR,null);
                    Estuary.check(city,world,x+14,58,z+6,BARREL,PlaceType.MOTORPOOL);
                }
            } else if(site.use()==ValleySites.Use.STREET) {
                if(!full && !seen.add(ValleySites.activity(site,city)+":"+Math.floorMod(h,20))) continue;
                var frame=new Frame(plan,site.x()-17,site.z()-17,35,35,site.front());
                ValleySites.frontage(frame,site,h,city);
                var type=ValleySites.activity(site,city);
                if(full && type!=PlaceType.HOUSE && exported.add(type))
                    export("vallee-"+type.id(),plan,frame.worldX(14,0),site.y(),frame.worldZ(14,0));
                if(type!=PlaceType.HOUSE && checked.add(type.id()+site.front())) {
                    int y=site.y();
                    Estuary.check(city,world,frame.worldX(14,4),y+3,frame.worldZ(14,4),WARPED_WALL_SIGN,null);
                    Estuary.check(city,world,frame.worldX(8,12),y+1,frame.worldZ(8,12),BARREL,type);
                    if(type==PlaceType.GAS_STATION) {
                        Estuary.check(city,world,frame.worldX(9,4),y+1,frame.worldZ(9,4),IRON_BLOCK,null);
                        Estuary.check(city,world,frame.worldX(9,4),y+2,frame.worldZ(9,4),ANDESITE_WALL,null);
                    }
                }
                if(type==PlaceType.BANK) {
                    var bank=city.services().banks().stream().filter(b->b.x()==frame.worldX(9,5) && b.z()==frame.worldZ(9,5))
                            .findFirst().orElseThrow();
                    if(!bank.intact((x,y,z)->plan.blocks.getOrDefault(new Pos(x,y,z),B.AIR).getMaterial()))
                        throw new IllegalStateException("Guichet inaccessible "+bank);
                }
                try { basins+=walk(plan,new Pos(frame.worldX(14,0),site.y()+1,frame.worldZ(14,0)),city); }
                catch(IllegalStateException ex) { errors.add(site+" seed="+h+" "+ex.getMessage()); }
                homes++;
            } else if(site.use()!=ValleySites.Use.TERMINAL) {
                EstuaryBlocks.depot(plan,0,66,0,site.use()==ValleySites.Use.FORT,h,true);
                walk(plan,new Pos(24,67,0));
            }
        }
        for(int i=-12;i<12;i++) for(int j=-12;j<12;j++) {
            int x=i*96,z=j*96;
            if(!Estuary.inside(x,z) || Estuary.reserved(i,j) || Estuary.station(i,j)) continue;
            if(!full && i!=-11) continue;
            var plan=new BlueprintCanvas();
            Estuary.render(plan,city.seed(),x,z,true);
            if(Estuary.mall(i,j) || Estuary.bunker(i,j)) {
                walk(plan,new Pos(x+46,Estuary.height(x+48,z+48)+1,z+22));
            } else {
                // Check each detached lot separately. Daylight between plots isn't a shared corridor.
                for(int k=0;k<4;k++) {
                    int u=x+21+32*(k%2),v=z+21+32*(k/2),y=Estuary.height(x+48,z+48);
                    if(!(plan.blocks.get(new Pos(u+9,y+1,v)) instanceof Door)) continue;
                    var lot=new BlueprintCanvas();
                    plan.blocks.forEach((p,b)->{if(p.x()>=u-1 && p.x()<u+25 && p.z()>=v-1 && p.z()<v+25) lot.blocks.put(p,b);});
                    plan.decor.forEach((p,b)->{if(lot.blocks.containsKey(p)) lot.decor.put(p,b);});
                    plan.containers.forEach((p,t)->{if(lot.blocks.containsKey(p)) lot.containers.put(p,t);});
                    try { basins+=walk(lot,new Pos(u+9,y+1,v-1),city); }
                    catch(IllegalStateException ex) { errors.add("Lot "+u+","+v+" "+ex.getMessage()); }
                    inner++;
                }
            }
        }
        if(full) for(int i=-CityLayout.CITY_CELLS;i<=CityLayout.CITY_CELLS;i++)
            for(int j=-CityLayout.CITY_CELLS;j<=CityLayout.CITY_CELLS;j++)
                for(var p:city.cell(i,j).placements()) {
                    var plan=BuildingUpgrade.reference(p,city,Structures.CURRENT);
                    var venue=city.venues().get(p);
                    try {
                    if(venue==PlaceType.BUNKER || venue==PlaceType.RAIDER_CAMP) Strongholds.verify(p,venue,plan);
                    else if(!plan.decor.isEmpty()) InteriorAudit.verifyRoutes(p,plan,AccessAudit.verify(p,plan,true));
                    else if(AccessKit.eligible(p.kind())) AccessAudit.verify(p,plan);
                    else for(var q:plan.containers.keySet())
                        if(!plan.blocks.get(q).getMaterial().isSolid()) throw new IllegalStateException("Stock détruit "+q);
                    } catch(IllegalStateException ex) { errors.add(p+" "+ex.getMessage()); }
                    centre++;
                }
        if(!errors.isEmpty()) throw new IllegalStateException(errors.size()+" problèmes "+errors.stream().limit(8).toList());
        var port=new BlueprintCanvas();
        Seaport.render(port);
        walk(port,new Pos(Seaport.ENTRY,71,-8));
        for(var s:Seaport.FLEET) Estuary.check(city,world,s.x(),64,-57,BARREL,PlaceType.MOTORPOOL);
        if(full) examples(port);
        return city.services().entrances().size()+" services régionaux, "+checked.size()+" variantes vérifiées. Port et cinq navires, "+wet+" entrepôts, "+homes+" façades, "+inner+" lots et "+centre+" parcelles centrales, "+basins+" robinets accessibles";
    }
}
