package org.duckcatmine.apocalypse.scenario.city;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;

/** Limited-stop transfer at station mouths. Only the chosen arrival chunk is requested. */
public final class Express implements Listener {
    private final DuckCatApocalypse plugin;
    private final Set<UUID> pending=new HashSet<>();
    public Express(DuckCatApocalypse plugin) { this.plugin=plugin; }

    private static boolean near(Player p) {
        if(p.getY()<43 || p.getY()>260 || p.isInsideVehicle()) return false;
        for(var s:MetroNetwork.STOPS)
            if(Math.hypot(s.entryX()-p.getX(),s.entryZ()-p.getZ())<13) return true;
        for(var s:CityLayout.of(p.getWorld()).stations())
            if(Math.hypot(s.x()-p.getX(),s.z()-p.getZ())<10) return true;
        return false;
    }

    @EventHandler public void click(PlayerInteractEvent e) {
        var b=e.getClickedBlock();
        if(b==null || e.getHand()!=EquipmentSlot.HAND || !e.getAction().isRightClick()
                || b.getType()!=Material.BEACON || b.getWorld()!=plugin.scenario().world()
                || CityLayout.of(b.getWorld()).stations().stream().noneMatch(s->s.x()==b.getX() && s.z()==b.getZ())) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        CityLayout city = CityLayout.of(b.getWorld());
        if (!city.regionalMetro() || b.getY()!=Metro.FLOOR && !p.isSneaking()) {
            choose(p,null);
            return;
        }
        if (!plugin.sessions().canAssist(p) || p.isInsideVehicle()
                || p.getLocation().distanceSquared(b.getLocation().add(.5,.5,.5))>36) return;
        int x=b.getX(), z=b.getZ(), surface=city.terrain().height(x,z);
        boolean up=b.getY()==Metro.FLOOR;
        if (!up && b.getY()!=surface+2) return;
        var dest=new Location(p.getWorld(),x+.5,up?surface+1:Metro.FLOOR+1,z+.5,
                p.getLocation().getYaw(),0);
        if (up) dest.add(1,0,0);
        var feet=dest.getBlock();
        if (!feet.getType().isAir() || !feet.getRelative(0,1,0).getType().isAir()
                || feet.getRelative(0,-1,0).getType()!=(up?Material.STONE_BRICKS:Material.BEACON)
                || !plugin.placed().claimsAt(dest).isEmpty()) {
            Text.warn(p,"Ascenseur obstrué.");
            return;
        }
        if (plugin.sessions().teleport(p,dest))
            Text.info(p,up?"Sortie · Express":"Quai central · clic sur la balise au sol pour remonter.");
    }

    public void choose(Player p,String selection) {
        World w=p.getWorld();
        if(!plugin.sessions().canAssist(p) || w!=plugin.scenario().world() || !CityLayout.of(w).estuary()) return;
        if(!near(p)) { Text.info(p,"Rejoins une bouche du métro ou une borne express."); return; }
        if(selection==null) {
            Text.info(p,"Express · 8 s d’attente sur place. Choisis une destination.");
            for(int i=0;i<=CityLayout.of(p.getWorld()).stations().size();i++) {
                String name=i==0?"République · M1 / M2":CityLayout.of(p.getWorld()).stations().get(i-1).name();
                p.sendMessage(Component.text("› "+name,i%2==0?NamedTextColor.AQUA:NamedTextColor.GRAY)
                        .clickEvent(ClickEvent.runCommand("/apoc metro express "+i)));
            }
            return;
        }
        int index;
        try { index=Integer.parseInt(selection); } catch(NumberFormatException e) { return; }
        if(index<0 || index>CityLayout.of(p.getWorld()).stations().size()) return;
        var id=p.getUniqueId();
        if(!pending.add(id)) return;
        var run=plugin.sessions().runOf(p);
        var start=p.getLocation();
        var station=index==0?null:CityLayout.of(p.getWorld()).stations().get(index-1);
        int x=index==0?-10:station.x(),z=index==0?Metro.Z+4:station.z()-2;
        int y=index==0?65:CityLayout.of(w).terrain().height(x,z)+1;
        p.playSound(start,Sound.BLOCK_NOTE_BLOCK_CHIME,1f,.75f);
        Text.info(p,"Départ dans 8 s · reste à moins de 4 m.");
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!ready(id,p,run,start)) { pending.remove(id); return; }
            w.getChunkAtAsync(x>>4,z>>4).whenComplete((chunk,error)-> Bukkit.getScheduler().runTask(plugin,()->{
                pending.remove(id);
                if(!ready(id,p,run,start)) return;
                if(error!=null || !w.isChunkLoaded(x>>4,z>>4)) { Text.warn(p,"Station indisponible."); return; }
                for(int dz=0;dz<8;dz++) for(int dx=0;dx<6;dx++) {
                    var dest=new Location(w,x+dx+.5,y,z+dz+.5);
                    if(!dest.isChunkLoaded() || !w.getWorldBorder().isInside(dest)) continue;
                    var feet=dest.getBlock();
                    if(!feet.getType().isAir() || !feet.getRelative(0,1,0).getType().isAir()
                            || !feet.getRelative(0,-1,0).getType().isSolid()
                            || !plugin.placed().claimsAt(dest).isEmpty()) continue;
                    if(plugin.sessions().teleport(p,dest)) {
                        Text.info(p,"Express · "+(station==null?"République":station.name()));
                        return;
                    }
                    break;
                }
                Text.warn(p,"Sortie de station obstruée.");
            }));
        },160);
    }

    private boolean ready(UUID id,Player session,String run,Location at) {
        var current=Bukkit.getPlayer(id);
        return current==session && plugin.sessions().canAssist(current) && current.getWorld()==at.getWorld()
                && run.equals(plugin.sessions().runOf(current)) && current.getLocation().distanceSquared(at)<=16
                && near(current);
    }
}
