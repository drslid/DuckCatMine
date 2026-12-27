package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;

/** Probe the emitted chunks, including both sides of negative coordinate boundaries. */
public final class RegionalMetroAudit {
    private RegionalMetroAudit() {}

    @SuppressWarnings("deprecation")
    private static void check(CityLayout city, World w, int x, int y, int z, Material expected) {
        var data=Bukkit.createChunkData(w);
        city.generate(data,x>>4,z>>4);
        var actual=data.getType(x&15,y,z&15);
        if (actual!=expected || expected==Material.RAIL && (!data.getType(x&15,y+1,z&15).isAir()
                || !data.getType(x&15,y+2,z&15).isAir()))
            throw new IllegalStateException(x+","+y+","+z+" attendu "+expected+" obtenu "+actual);
    }

    public static String verify(World world) {
        var city=CityLayout.of(world.getSeed(),true,true,4);
        for (var line:MetroNetwork.EXTENSIONS) for (var stop:line) {
            for (int d:new int[]{-2,2})
                check(city,world,stop.x()+(stop.vertical()?d:0),Metro.FLOOR,stop.z()+(stop.vertical()?0:d),Material.RAIL);
            if (!stop.lift()) continue;
            int x=stop.x(),z=stop.z(),y=city.terrain().height(x,z);
            check(city,world,x,Metro.FLOOR,z,Material.BEACON);
            check(city,world,x,Metro.FLOOR+1,z,Material.AIR);
            check(city,world,x,y+2,z,Material.BEACON);
            check(city,world,x+1,y,z,Material.STONE_BRICKS);
            check(city,world,x+1,y+1,z,Material.AIR);
        }
        for (var t:MetroNetwork.ALL_TRANSFERS) {
            if (!t.from().regional() && !t.to().regional()) continue;
            var p=new MetroTransfers.Passage(t.from(),t.to());
            for(int i=p.start();i<=p.end();i+=8)
                check(city,world,p.x(i,0),Metro.UNDERPASS+2,p.z(i,0),Material.AIR);
        }
        return "M6–M9 · 52 voies à quai, 22 ascenseurs et 4 correspondances";
    }
}
