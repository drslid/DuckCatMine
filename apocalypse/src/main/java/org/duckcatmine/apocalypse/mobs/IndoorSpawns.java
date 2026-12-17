package org.duckcatmine.apocalypse.mobs;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.random.RandomGenerator;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.EclipseRoom;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.RenovationAreas;

/** One encounter in some abandoned buildings. Surveyed rooms stay clear across unloads and restarts. */
public final class IndoorSpawns {
    private static final Set<String> INDOOR = Set.of("walker", "runner", "crawler", "stalker", "spitter");
    private static final Set<String> AMBUSH = Set.of("crawler", "stalker", "smiler");
    private final DuckCatApocalypse plugin;
    private final List<RenovationAreas.Area> protectedAreas;
    private final boolean protectionValid;
    private final Map<String,Long> retry=new LinkedHashMap<>();
    public IndoorSpawns(DuckCatApocalypse plugin){
        this.plugin=plugin;List<RenovationAreas.Area> areas=List.of();boolean valid=true;
        try{areas=RenovationAreas.read(plugin.getDataFolder().toPath().resolve("renovation-exclusions.json"));}
        catch(java.io.IOException e){valid=false;plugin.getLogger().warning("Apparitions intérieures suspendues : "+e.getMessage());}
        protectedAreas=areas;protectionValid=valid;
    }
    private NamespacedKey key(CityLayout.InteriorSite site){return new NamespacedKey(plugin,"interior_clear_"+site.key());}
    public void mark(World world, CityLayout.InteriorSite site, Chunk chunk) {
        // A wandering occupant may already have crossed the room boundary.
        if (chunk.getX() < (site.minX() >> 4) || chunk.getX() > (site.maxX() >> 4)
                || chunk.getZ() < (site.minZ() >> 4) || chunk.getZ() > (site.maxZ() >> 4)) {
            int cx = site.minX() >> 4, cz = site.minZ() >> 4;
            if (!world.isChunkLoaded(cx, cz)) return;
            chunk = world.getChunkAt(cx, cz);
        }
        var data = chunk.getPersistentDataContainer();
        NamespacedKey key = key(site);
        if (!data.has(key, PersistentDataType.BYTE)) data.set(key, PersistentDataType.BYTE, (byte) 1);
    }

    /** Restrict the existing sector mix. Disabled species and zero-cap sectors stay disabled underground. */
    public static Map<String, Double> mix(CityLayout.InteriorSite site, Map<String, Double> sector) {
        var allowed = site.underground() ? AMBUSH : INDOOR;
        var result = new LinkedHashMap<>(sector);
        result.keySet().retainAll(allowed);
        return result;
    }

    public record Ambush(CityLayout.InteriorSite site, int x, int z) {}

    /** The light beam works throughout the tunnels, including tracks where ambushes are forbidden. */
    public static boolean inTunnel(Location feet) {
        int y = feet.getBlockY();
        if (y < Metro.UNDERPASS + 1 || y > CityLayout.SUBLEVEL_Y + 3 || feet.getWorld() == null) return false;
        return inTunnel(CityLayout.of(feet.getWorld()), feet.getBlockX(), y, feet.getBlockZ());
    }

    public static boolean inTunnel(CityLayout layout, int x, int y, int z) {
        return Metro.inTunnel(x, y, z) || inServiceNetwork(layout, x, y, z);
    }

    private static boolean inServiceNetwork(CityLayout layout, int x, int y, int z) {
        if (layout.inSewer(x, y, z)) return true;
        if (y < CityLayout.SUBLEVEL_Y || y > CityLayout.SUBLEVEL_Y + 3) return false;
        var site = layout.interiorAt(x, CityLayout.SUBLEVEL_Y + 1, z);
        return site != null && site.underground();
    }

    /** Shelter follows the actual roof, even in a cleared room, a player base or a basement.
     * A breach in the roof immediately exposes that column. Leaves and open water offer no protection. */
    public static boolean sheltered(Location at) {
        return covered(at.getWorld(), at.getBlockX(), at.getBlockY(), at.getBlockZ());
    }

    /** Rain only needs a roof. The eclipse ends on entering a room or the underground network. */
    public static boolean eclipseShelter(Location feet, boolean generatedCity) {
        World world = feet.getWorld();
        if (world == null || !feet.isChunkLoaded()) return false;
        int y = feet.getBlockY();
        return eclipseShelter(generatedCity ? CityLayout.of(world) : null, feet.getBlockX(), y, feet.getBlockZ(),
                (x, z) -> covered(world, x, y + 1, z), (x, z) -> wall(world, x, y + 1, z));
    }

    static boolean eclipseShelter(CityLayout city, int x, int y, int z, BiPredicate<Integer, Integer> roof,
                                  BiPredicate<Integer, Integer> wall) {
        if (city != null) {
            if (Metro.outdoorEntrance(x, y, z)) return false;
            if (Metro.eclipseShelter(x, y, z) || inServiceNetwork(city, x, y, z)) return true;
            switch (EclipseRoom.at(city, x, y, z)) {
                case OUTSIDE -> { return false; }
                case INSIDE -> {
                    if (roof.test(x, z)) return true;
                    // A breached ceiling or double stairwell can leave a gap between intact spans.
                    for (int d = 1; d <= 2; d++)
                        if (roof.test(x - d, z) && roof.test(x + d, z) || roof.test(x, z - d) && roof.test(x, z + d))
                            return true;
                    return false;
                }
                case UNMAPPED -> { /* Test an actual player-built room below. */ }
            }
        }
        // Player-built shelters may have an open entrance. A canopy against a wall is still outdoors.
        if (!roof.test(x, z)) return false;
        int sides = 0;
        for (BlockFace face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (int d = 1; d <= 8; d++) {
                int px = x + d * face.getModX(), pz = z + d * face.getModZ();
                if (wall.test(px, pz)) {
                    if (++sides == 3) return true;
                    break;
                }
                if (!roof.test(px, pz)) break;
            }
        }
        return false;
    }

    private static boolean wall(World world, int x, int y, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        var block = world.getBlockAt(x, y, z);
        var type = block.getType();
        return Tag.DOORS.isTagged(type) || !block.isPassable() && !Tag.LEAVES.isTagged(type)
                && !Tag.FENCES.isTagged(type) && !Tag.WALLS.isTagged(type) && block.getBoundingBox().getHeight() >= .99;
    }

    private static boolean covered(World world, int x, int height, int z) {
        if (world == null || !world.isChunkLoaded(x >> 4, z >> 4)) return false;
        int top = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        // A railing or a puddle on top of a roof must not invalidate the solid cover below it.
        for (int y = top; y > height; y--) {
            var roof = world.getBlockAt(x, y, z);
            if (roof.isLiquid() || roof.isPassable() || Tag.LEAVES.isTagged(roof.getType())) continue;
            var bounds = roof.getBoundingBox();
            if (bounds.getWidthX() >= .99 && bounds.getWidthZ() >= .99) return true;
        }
        return false;
    }

    /** Sample the narrow galleries from the plan without touching any chunks. */
    public static Ambush ambush(CityLayout layout, double x, double z, int min, int max, RandomGenerator random) {
        return sample(layout.undergroundSites(), x, z, min, max, 0, random);
    }

    /** Prefer the next blind bend on the passenger's side of travel. At a terminus, look back. */
    public static Ambush metroAmbush(double x, double z, int min, int max, double heading, RandomGenerator random) {
        int d = Math.abs(heading) < .1 ? 0 : heading > 0 ? 1 : -1;
        Ambush ahead = sample(Metro.RECESSES, x, z, min, max, d, random);
        return ahead != null || d == 0 ? ahead : sample(Metro.RECESSES, x, z, min, max, 0, random);
    }

    private static Ambush sample(List<CityLayout.InteriorSite> sites, double x, double z, int min, int max,
                                int direction, RandomGenerator random) {
        Ambush chosen = null;
        int candidates = 0;
        for (var site : sites) {
            int sx = Math.floorDiv(site.minX() + site.maxX(), 2);
            int sz = Math.floorDiv(site.minZ() + site.maxZ(), 2);
            if (direction * (sx + .5 - x) < 0) continue;
            if (SpawnDistance.outside(sx + .5, sz + .5, x, z, min)
                    && !SpawnDistance.outside(sx + .5, sz + .5, x, z, max)
                    && random.nextInt(++candidates) == 0) chosen = new Ambush(site, sx, sz);
        }
        return chosen;
    }

    public void observe(World world){
        if (!plugin.scenario().isEnabled()) return;
        var layout=CityLayout.of(world);
        for(var p:world.getPlayers()){
            if (p.isDead() || !plugin.sessions().isSurvivor(p) || p.getGameMode() == GameMode.SPECTATOR) continue;
            var at = p.getLocation();
            int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
            var site = layout.interiorAt(x, y, z);
            if (site == null || plugin.generators().shelters(world, site)) continue;
            if (site.underground() ? sublevelShell(world, x, site, z)
                    : world.getHighestBlockYAt(x, z) >= y + 2) mark(world, site, p.getChunk());
        }
    }

    private static boolean sublevelShell(World world, int x, CityLayout.InteriorSite site, int z) {
        var floor = world.getType(x, site.floorY(), z);
        var roof = world.getType(x, site.floorY() + 4, z);
        return CityLayout.sublevelShell(floor, roof) || site.kind().equals("gallery")
                && floor == Material.WAXED_WEATHERED_COPPER_GRATE && roof == Material.DEEPSLATE_BRICKS;
    }
    public boolean allowed(World world,CityLayout.InteriorSite site){
        if(site==null||!protectionValid||!site.infested(world.getSeed())||System.currentTimeMillis()<retry.getOrDefault(site.key(),0L))return false;
        if(protectedAreas.stream().anyMatch(a->a.intersects(world.getName(),site.minX(),site.minZ(),site.maxX(),site.maxZ())))return false;
        if(plugin.generators().shelters(world, site))return false;
        if(plugin.placed().beacons().stream().anyMatch(c->c.world().equals(world.getName())&&c.x()>=site.minX()-12&&c.x()<=site.maxX()+12&&c.z()>=site.minZ()-12&&c.z()<=site.maxZ()+12))return false;
        for(int cx=site.minX()>>4;cx<=site.maxX()>>4;cx++)for(int cz=site.minZ()>>4;cz<=site.maxZ()>>4;cz++){
            if(!world.isChunkLoaded(cx,cz)||world.getChunkAt(cx,cz).getPersistentDataContainer().has(key(site),PersistentDataType.BYTE))return false;
        }
        return true;
    }
    public Location spot(World world,int x,int z,CityLayout.InteriorSite site){
        if(site==null||!site.contains(x,z)||!world.isChunkLoaded(x>>4,z>>4)
                || plugin.generators().shelters(world,site))return null;
        int y=site.floorY()+1;
        if (site.underground()) {
            // A matching blueprint alone would also accept solid terrain or a player mine in an old chunk.
            if (!sublevelShell(world, x, site, z)) return null;
            for (int h = 0; h < 3; h++) if (!world.getType(x, y + h, z).isAir()) return null;
        } else if (world.getHighestBlockYAt(x, z) < y + 2) return null;
        Location at=new Location(world,x+.5,y,z+.5);if(!world.getWorldBorder().isInside(at))return null;
        var feet=at.getBlock();
        if(!feet.isPassable()||feet.isLiquid()||!feet.getRelative(BlockFace.UP).isPassable()||!feet.getRelative(BlockFace.UP,2).isPassable()||!feet.getRelative(BlockFace.DOWN).isSolid())return null;
        return at;
    }
    public void prepared(CityLayout.InteriorSite site){
        retry.put(site.key(),System.currentTimeMillis()+300_000);
        while(retry.size()>256)retry.remove(retry.keySet().iterator().next());
    }
}
