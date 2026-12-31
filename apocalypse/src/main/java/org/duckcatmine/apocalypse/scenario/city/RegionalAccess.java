package org.duckcatmine.apocalypse.scenario.city;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Stairs;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** Paper checks on the assembled lot, after stair openings, façade shifts and street-facing rotations. */
final class RegionalAccess {
    private RegionalAccess() {}
    private static final BlockFace[] SIDES={NORTH,SOUTH,EAST,WEST};

    private static Material at(BlueprintCanvas plan,Pos p,int dy) {
        return plan.blocks.getOrDefault(dy==0?p:new Pos(p.x(),p.y()+dy,p.z()),B.AIR).getMaterial();
    }

    private static Pos offset(Pos p,BlockFace face,int dy) {
        return new Pos(p.x()+face.getModX(),p.y()+dy,p.z()+face.getModZ());
    }

    static boolean approach(Set<Pos> route,Pos p,int dy) {
        for(var face:SIDES) if(route.contains(offset(p,face,dy))) return true;
        return false;
    }

    static boolean face(Set<Pos> route,Pos p,BlockFace face) {
        return route.contains(offset(p,face,0));
    }

    static boolean backing(BlueprintCanvas plan,Pos p,BlockFace face) {
        Pos wall=offset(p,face.getOppositeFace(),0);
        return at(plan,wall,0).isOccluding() && at(plan,wall,1).isOccluding();
    }

    /** A half-height bed's head may be reached over its own foot, even with two nightstands. */
    static boolean bed(Set<Pos> route,Pos p,Bed bed) {
        if(approach(route,p,0)) return true;
        var other=offset(p,bed.getPart()==Bed.Part.HEAD?bed.getFacing().getOppositeFace():bed.getFacing(),0);
        return approach(route,other,0);
    }

    static void verify(BlueprintCanvas plan,Set<Pos> route) {
        for(var p:plan.containers.keySet()) if(!approach(route,p,0))
            throw new IllegalStateException("Rangement sans accès de plain-pied "+p+" "+plan.containers.get(p));
        var living=new java.util.HashSet<Integer>();
        var bathrooms=new java.util.HashSet<Integer>();
        for(var entry:plan.decor.entrySet()) {
            var p=entry.getKey();
            var model=entry.getValue();
            Material support=at(plan,p,-1);
            if(support.isAir() || !new FurniturePlan.Piece(p,model,support).accepts(support,at(plan,p,0),at(plan,p,1)))
                throw new IllegalStateException("Support ou volume de meuble indisponible "+p+" "+model);
            Pos floor=model.floorStanding() ? p : new Pos(p.x(),p.y()-1,p.z());
            // Fixtures require an unobstructed working position, even when a door is openable.
            if(!face(route,floor,model.facing()) || model.needsFront()
                    && !at(plan,offset(floor,model.facing(),0),1).isAir())
                throw new IllegalStateException("Face inaccessible "+p+" "+model);
            if(model.model().equals("toilet")) {
                if(!backing(plan,p,model.facing()))
                    throw new IllegalStateException("WC sans mur plein "+p);
                bathrooms.add(floor.y());
            }
            if(model.model().equals("tv")) {
                salon(plan,p,model.facing());
                living.add(floor.y());
            }
            if(model.model().equals("shower") && at(plan,offset(p,model.facing().getOppositeFace(),0),1)!=WHITE_STAINED_GLASS)
                throw new IllegalStateException("Douche sans vitrage dépoli "+p);
        }
        plan.containers.forEach((p,type)->{
            if(type==PlaceType.BEDROOM && (!living.contains(p.y()) || !bathrooms.contains(p.y())))
                throw new IllegalStateException("Salon ou WC absent à l’étage "+p);
        });
    }

    /** The screen, table and centre cushion share a sightline, independent of the street orientation. */
    private static void salon(BlueprintCanvas plan,Pos screen,BlockFace facing) {
        boolean table=false;
        Pos floor=new Pos(screen.x(),screen.y()-1,screen.z());
        for(int distance=1;distance<=5;distance++) {
            floor=offset(floor,facing,0);
            if(!at(plan,floor,1).isAir()) break;
            var decor=plan.decor.get(floor);
            if(decor==null) continue;
            if(decor.model().equals("table")) table=true;
            if(decor.model().equals("sofa") && decor.facing()==facing.getOppositeFace() && table) return;
        }
        throw new IllegalStateException("Écran sans vue depuis le canapé "+screen);
    }

    static void stair(BlueprintCanvas plan,Set<Pos> route,Pos p,Stairs step) {
        var direction=step.getFacing();
        Pos bottom=offset(p,direction.getOppositeFace(),0);
        Pos ahead=offset(p,direction,1);
        Pos top=at(plan,ahead,0)==POLISHED_ANDESITE_STAIRS ? offset(p,direction,2) : ahead;
        if(!route.contains(bottom) || !route.contains(new Pos(p.x(),p.y()+1,p.z())) || !route.contains(top)
                || !at(plan,p,3).isAir())
            throw new IllegalStateException("Palier ou échappée des marches encombrés "+p);
    }
}
