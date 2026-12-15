package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Material;

/** Keep the front approach predictable; no furniture, fences or random decay on the entry route. */
final class AccessKit {
    static final int MARGIN=12;
    private AccessKit() {}
    static boolean eligible(CityLayout.Kind kind) {
        return switch(kind) {
            case HOUSE_SMALL,HOUSE_LARGE,FARMHOUSE,APARTMENT,SHOP,SUPERMARKET -> true;
            default -> false;
        };
    }
    static int entry(CityLayout.Placement p) {
        int mid=p.width()/2;
        return p.kind()==CityLayout.Kind.SUPERMARKET && mid%4==3?mid+1:mid;
    }
    static void approach(CityLayout.Placement p,Canvas out,CityLayout layout) {
        if(!eligible(p.kind()) || !CityLayout.urban(p.minX(),p.minZ())) return;
        Frame f=new Frame(out,p.minX(),p.minZ(),p.width(),p.depth(),p.front());
        int u=entry(p);
        for(int step=1;step<=MARGIN;step++) {
            int v=-step;
            if (layout.modernStreets()) {
                // A diagonal pavement can touch the left or right edge of the path first.
                for (int side = u - 1; side <= u + 1; side++) {
                    int x = f.worldX(side, v), z = f.worldZ(side, v);
                    var surface = layout.streets().at(x, z);
                    if (surface != StreetPlan.Surface.LOT && surface != StreetPlan.Surface.VERGE) return;
                }
            }
            f.fill(u-1,p.floorY(),v,u+1,p.floorY(),v,B.of(Material.STONE_BRICKS));
            f.fill(u-1,p.floorY()+1,v,u+1,p.floorY()+2,v,B.AIR);
            // Stop at the public strip even when this block has a pedestrian path in place of a road.
            int x = f.worldX(u, v), z = f.worldZ(u, v);
            if (layout.isStreet(x, z) || Math.min(CityLayout.roadDistance(x), CityLayout.roadDistance(z))
                    <= CityLayout.ROAD_HALF + 2) break;
        }
    }
}
