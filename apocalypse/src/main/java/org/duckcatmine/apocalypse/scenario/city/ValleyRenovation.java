package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.BuildingUpgrade.Edit;
import org.duckcatmine.apocalypse.scenario.city.RegionalDwelling.Interior;

/** One near-player visit per lot on estuary plans 5 and 6. Never build over a modified room. */
public final class ValleyRenovation {
    private static final int[] OFFSETS={0,-24,24};
    private final Set<RegionalDwelling> inspected=new HashSet<>();

    public void reset() { inspected.clear(); }

    public void visit(DuckCatApocalypse plugin,World world,CityLayout city) {
        if (!city.harbour() || !plugin.scenario().isScenarioWorld(world) || !plugin.scenario().isEnabled()
                || !plugin.scenario().generatedCity() || plugin.renovator().running()) return;
        for(var player:world.getPlayers()) {
            var at=player.getLocation();
            for(int dx:OFFSETS) for(int dz:OFFSETS) {
                var home=RegionalDwelling.at(city,at.getBlockX()+dx,at.getBlockZ()+dz);
                if(home==null || !home.residential() || inspected.contains(home)
                        || !HomeRepairs.loaded(home.bounds(),world::isChunkLoaded)) continue;
                if(HomeRepairs.protectedBuilding(plugin,world,home.bounds())) {
                    inspected.add(home);
                    continue;
                }
                var key=marker(plugin,home,2);
                if(marked(world,home,key)
                        || renovate(plugin,world,home,key,changes(home,marked(world,home,marker(plugin,home,1)))))
                    inspected.add(home);
                return; // bound generation and world writes to one assembled lot per visit
            }
        }
    }

    private static NamespacedKey marker(DuckCatApocalypse plugin,RegionalDwelling home,int version) {
        return new NamespacedKey(plugin,"valley_rooms_"+version+"_"+(home.x()&15)+"_"+(home.z()&15));
    }

    private static boolean marked(World world,RegionalDwelling home,NamespacedKey key) {
        return world.getChunkAt(home.x()>>4,home.z()>>4).getPersistentDataContainer().has(key);
    }

    record Change(Pos pos,BlockData before,BlockData intermediate,BlockData after) {
        boolean original(BlockData live) {
            return HomeRepairs.matches(before,live) || HomeRepairs.matches(intermediate,live);
        }
    }

    // Chunks generated during V15 do not necessarily carry the first migration marker.
    // A house crossing chunk edges may contain V14, V15 and V16 at the same time.
    static List<Change> changes(RegionalDwelling home,boolean upgraded) {
        var furnished=new BlueprintCanvas();
        home.build(home.frame(furnished),Interior.V15);
        var before=upgraded ? furnished : new BlueprintCanvas();
        if(!upgraded) home.build(home.frame(before),Interior.V14);
        var after=new BlueprintCanvas();
        home.build(home.frame(after),Interior.V16);
        if(!before.containers.equals(after.containers) || !furnished.containers.equals(after.containers))
            throw new IllegalStateException("Réserves déplacées "+home);
        var delta=new ArrayList<Change>();
        // Fitting out a home overwrites existing blocks or adds new ones. Explicit air removes old trim.
        after.blocks.forEach((p,next)->{
            var old=before.blocks.getOrDefault(p,B.AIR);
            var intermediate=furnished.blocks.getOrDefault(p,B.AIR);
            if(old.equals(next) && intermediate.equals(next)) return;
            // Older wings sometimes have two ovens. Keep both and never rotate a live furnace with deposits.
            if(old.getMaterial()==Material.FURNACE || old.getMaterial()==Material.SMOKER) return;
            if(old instanceof Bed || intermediate instanceof Bed || next instanceof Bed || before.containers.containsKey(p)
                    || !home.bounds().contains(p.x(),p.z()) || p.y()<home.y())
                throw new IllegalStateException("Intervention hors logement "+home+" "+p);
            delta.add(new Change(p,old,intermediate,next));
        });
        return delta;
    }

    private static Block block(World world,Pos p) { return world.getBlockAt(p.x(),p.y(),p.z()); }

    private static boolean renovate(DuckCatApocalypse plugin,World world,RegionalDwelling home,
                                    NamespacedKey marker,List<Change> delta) {
        if(marked(world,home,marker)) return true;
        var edits=new ArrayList<Edit>();
        boolean evidence=false;
        for(var change:delta) {
            Block target=block(world,change.pos());
            var live=target.getBlockData();
            if(!HomeRepairs.untouched(plugin,target) || !world.getWorldBorder().isInside(target.getLocation())
                    || !plugin.placed().claimsAt(target.getLocation()).isEmpty()) return true;
            if(HomeRepairs.matches(change.after(),live)) continue;
            if(!change.original(live) || target.getState(false) instanceof TileState) return true;
            if(live.getMaterial().isOccluding()) evidence=true;
            edits.add(new Edit(change.pos(),live,change.after(),null));
        }
        // Air alone could be a deliberately dismantled room. Do not repair it.
        if(!evidence && !edits.isEmpty()) return true;
        return HomeRepairs.commit(world,home.bounds(),marker,edits,(edit,b)->{
            if(!HomeRepairs.matches(edit.after(),b.getBlockData()))
                throw new IllegalStateException("Rénovation interrompue en "+edit.pos());
        });
    }

    /** Isolated SelfTest only. Exercise a villa with a short bathroom and a tilted residential level above a shop. */
    public static String trial(DuckCatApocalypse plugin,Location at) {
        var world=at.getWorld();
        if(!plugin.scenario().isScenarioWorld(world)) throw new IllegalStateException("Scénario de test requis");
        int x=at.getBlockX(),y=at.getBlockY(),z=at.getBlockZ();
        exercise(plugin,world,new RegionalDwelling(x-17,y,z-17,BlockFace.WEST,19,Material.QUARTZ_BRICKS,
                PlaceType.HOUSE,1,false,true,false,true,true),true);
        exercise(plugin,world,new RegionalDwelling(x-9,y,z-9,BlockFace.NORTH,13,Material.TUFF_BRICKS,
                PlaceType.CAFE,2,true,false,false,false,false),false);
        return "Villa V15 et étage décalé V14 à V16, protections, reprise mixte et dépôt conservé";
    }

    private static void exercise(DuckCatApocalypse plugin, World world, RegionalDwelling home,boolean upgraded) {
        var marker=new NamespacedKey(plugin,"trial_valley_rooms");
        var delta=changes(home,upgraded);
        var before=new BlueprintCanvas();
        home.build(home.frame(before),upgraded ? Interior.V15 : Interior.V14);
        var p=before.containers.entrySet().stream().filter(e->e.getValue()==PlaceType.BEDROOM)
                .findFirst().orElseThrow().getKey();
        var chest=block(world,p);
        if(marked(world,home,marker) || HomeRepairs.protectedBuilding(plugin,world,home.bounds())
                || !chest.isEmpty() || !HomeRepairs.untouched(plugin,chest)
                || delta.stream().anyMatch(e->!block(world,e.pos()).isEmpty() || !HomeRepairs.untouched(plugin,block(world,e.pos()))))
            throw new IllegalStateException("Zone de test de la Vallée indisponible");
        var first=delta.getFirst();
        var conflict=delta.getLast();
        var blocked=block(world,conflict.pos());
        try {
            for(var e:delta) block(world,e.pos()).setBlockData(e.before(),false);
            chest.setBlockData(before.blocks.get(p),false);
            var inventory=((Container)chest.getState(false)).getInventory();
            inventory.setItem(5,ItemStack.of(Material.PAPER));
            plugin.placed().put(blocked,new PlacedBlocks.Placed("test",UUID.randomUUID(),0));
            renovate(plugin,world,home,marker,delta);
            if(marked(world,home,marker) || !HomeRepairs.matches(first.before(),block(world,first.pos()).getBlockData()))
                throw new IllegalStateException("Intervention partielle malgré un conflit");
            plugin.placed().remove(blocked);
            // Simulate a seam between two chunk revisions.
            block(world,first.pos()).setBlockData(first.after(),false);
            if(!upgraded) {
                var seam=delta.stream().filter(e->!e.before().equals(e.intermediate()) && !e.intermediate().equals(e.after()))
                        .findFirst().orElseThrow();
                block(world,seam.pos()).setBlockData(seam.intermediate(),false);
            }
            if(!renovate(plugin,world,home,marker,delta) || !marked(world,home,marker)
                    || !inventory.contains(Material.PAPER)) throw new IllegalStateException("Rénovation incomplète "+home);
            for(var e:delta) if(!HomeRepairs.matches(e.after(),block(world,e.pos()).getBlockData()))
                throw new IllegalStateException("Raccord incomplet "+e.pos());
            blocked.setBlockData(conflict.before(),false);
            renovate(plugin,world,home,marker,delta);
            if(!HomeRepairs.matches(conflict.before(),blocked.getBlockData())) throw new IllegalStateException("Rénovation répétée");
        } finally {
            plugin.placed().remove(blocked);
            world.getChunkAt(home.x()>>4,home.z()>>4).getPersistentDataContainer().remove(marker);
            if(chest.getState(false) instanceof Container stockpile) stockpile.getInventory().clear(5);
            chest.setType(Material.AIR,false);
            for(var e:delta) block(world,e.pos()).setType(Material.AIR,false);
        }
    }
}
