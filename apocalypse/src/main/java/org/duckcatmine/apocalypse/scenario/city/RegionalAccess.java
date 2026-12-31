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

    /** A half-height bed's head may be reached over its own foot, even with two nightstands. */
    static boolean bed(Set<Pos> route,Pos p,Bed bed) {
        if(approach(route,p,0)) return true;
        var other=offset(p,bed.getPart()==Bed.Part.HEAD?bed.getFacing().getOppositeFace():bed.getFacing(),0);
        return approach(route,other,0);
    }

    static void verify(BlueprintCanvas plan,Set<Pos> route) {
        for(var p:plan.containers.keySet()) if(!approach(route,p,0))
            throw new IllegalStateException("Rangement sans accès de plain-pied "+p+" "+plan.containers.get(p));
        for(var entry:plan.decor.entrySet()) {
            var p=entry.getKey();
            var model=entry.getValue();
            Material support=at(plan,p,-1);
            if(support.isAir() || !new FurniturePlan.Piece(p,model,support).accepts(support,at(plan,p,0),at(plan,p,1)))
                throw new IllegalStateException("Support ou volume de meuble indisponible "+p+" "+model);
            int dy=model.tall() || model.model().equals("bin") ? 0 : -1;
            if(model.tall() ? !route.contains(offset(p,model.facing(),dy)) : !approach(route,p,dy))
                throw new IllegalStateException("Meuble sans accès de plain-pied "+p+" "+model);
            if(model.model().equals("shower") && at(plan,offset(p,model.facing().getOppositeFace(),0),1)!=WHITE_STAINED_GLASS)
                throw new IllegalStateException("Douche sans vitrage dépoli "+p);
        }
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
