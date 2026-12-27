package org.duckcatmine.apocalypse.scenario.city;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.ValleySites.Site;
import static org.duckcatmine.apocalypse.scenario.city.PlaceType.*;

/** Immutable roster shared by the generator, stock replay, street signs and public guidance. */
public final class ValleyServices {
    private static final PlaceType[] ESSENTIAL = {SUPERMARKET, HOSPITAL, GAS_STATION, BANK};
    private static final PlaceType[] LOCAL = {CAFE, CLOTHING, REPAIR_SHOP, PHARMACY, RESTAURANT, BAR,
            HARDWARE, ARMORY, POLICE, LIBRARY, SCHOOL, FIRESTATION, SALON, TOWN_HALL, CHURCH, GARAGE};
    private static final PlaceType[] COUNTRY = {HUNTING, GREENHOUSE, FARM, REPAIR_SHOP, HARDWARE, CAFE, GARAGE};
    private static final PlaceType[] WORKS = {FACTORY, WAREHOUSE, REPAIR_SHOP, HARDWARE, GARAGE, ARMORY};

    public record Point(int x,int y,int z,PlaceType type) {}
    public record Clinic(int x,int y,int z,BlockFace inward) {}
    private final Map<Site,PlaceType> assignments=new HashMap<>();
    private final Map<Long,List<Point>> machines=new HashMap<>(), signs=new HashMap<>();
    private final List<Clinic> clinics=new ArrayList<>();
    private final List<ClothingSites.Site> clothing=new ArrayList<>();
    private final List<ResaleSites.Site> banks=new ArrayList<>();
    private final List<CityLayout.Landmark> entrances=new ArrayList<>();
    private static long key(int x,int z) { return ((long)x<<32) ^ (z&0xffffffffL); }

    ValleyServices(long seed,boolean active) {
        if(!active) return;
        // Count real road frontages, never sea or protected lots. Even a small hamlet needs provisions.
        var groups=new TreeMap<Long,List<Site>>();
        for(var s:ValleyRoads.PLAN.sites.all) if(s.use()==ValleySites.Use.STREET)
            groups.computeIfAbsent(key(Math.floorDiv(s.x(),768),Math.floorDiv(s.z(),768)),k->new ArrayList<>()).add(s);
        for(var entry:groups.entrySet()) {
            var lots=entry.getValue();
            lots.sort(Comparator.comparingLong(s->CityLayout.mix(seed,s.x(),s.z())));
            int count=Math.min(lots.size(),Math.max(Math.min(4,(lots.size()+1)/2),(lots.size()*42+50)/100));
            int offset=Math.floorMod(CityLayout.mix(seed,entry.getKey(),17),LOCAL.length);
            for(int i=0;i<count;i++) {
                var s=lots.get(i);
                PlaceType type;
                if(i<ESSENTIAL.length) type=ESSENTIAL[i];
                else {
                    var palette=Valley.district(s.x(),s.z()).equals("Forges mortes")?WORKS:
                            Valley.density(s.x(),s.z())<.28 && i%2==0?COUNTRY:LOCAL;
                    type=palette[(offset+i)%palette.length];
                }
                add(s,type);
            }
        }
    }

    private void add(Site s,PlaceType type) {
        assignments.put(s,type);
        var f=new Frame(null,s.x()-17,s.z()-17,35,35,s.front());
        int x=f.worldX(14,6),z=f.worldZ(14,6),y=s.y()+1;
        entrances.add(new CityLayout.Landmark(type.id(),label(type),x,z));
        if(type==HOSPITAL) clinics.add(new Clinic(f.worldX(14,4),y,f.worldZ(14,4),s.front().getOppositeFace()));
        if(type==CLOTHING) clothing.add(new ClothingSites.Site(f.worldX(6,8),y,f.worldZ(6,8),Valley.district(s.x(),s.z()),x,z));
        if(type==BANK) banks.add(new ResaleSites.Site(f.worldX(9,5),y,f.worldZ(9,5),s.front(),false,
                "Banque · "+Valley.district(s.x(),s.z()),x,z));
        put(signs,new Point(f.worldX(14,4),y+2,f.worldZ(14,4),type));
        if(machine(type)) put(machines,new Point(f.worldX(9,4),y,f.worldZ(9,4),type));
    }
    private static void put(Map<Long,List<Point>> index,Point p) {
        index.computeIfAbsent(key(p.x>>4,p.z>>4),k->new ArrayList<>()).add(p);
    }
    public List<Point> machines(int cx,int cz) { return List.copyOf(machines.getOrDefault(key(cx,cz),List.of())); }
    List<Point> signs(int cx,int cz) { return signs.getOrDefault(key(cx,cz),List.of()); }
    public List<Clinic> clinics() { return Collections.unmodifiableList(clinics); }
    List<ClothingSites.Site> clothing() { return clothing; }
    List<ResaleSites.Site> banks() { return banks; }
    public List<CityLayout.Landmark> entrances() { return Collections.unmodifiableList(entrances); }
    public List<CityLayout.Landmark> nearest(int x,int z) {
        var closest=new TreeMap<String,CityLayout.Landmark>();
        var byDistance=Comparator.comparingDouble((CityLayout.Landmark p)->Math.hypot(p.x()-x,p.z()-z));
        for(var point:entrances) closest.merge(point.kind(),point,
                (a,b)->byDistance.compare(a,b)<=0?a:b);
        return closest.values().stream().sorted(byDistance).toList();
    }

    PlaceType type(Site site) { return assignments.getOrDefault(site,HOUSE); }

    static String label(PlaceType type) {
        return switch(type) {
            case HOSPITAL -> "Clinique";
            case SUPERMARKET -> "Épicerie";
            case FIRESTATION -> "Pompiers";
            case REPAIR_SHOP -> "Réparations";
            case CLOTHING -> "Vêtements";
            case SALON -> "Coiffeur";
            case CHURCH -> "Chapelle";
            case TOWN_HALL -> "Mairie annexe";
            case HUNTING -> "Chasse";
            case GREENHOUSE -> "Serre";
            case POLICE -> "Police";
            case FACTORY -> "Usine";
            case GAS_STATION -> "Station-service";
            default -> type.label();
        };
    }

    private static boolean machine(PlaceType type) {
        return switch(type) {
            case HOSPITAL,PHARMACY,SUPERMARKET,GAS_STATION,ARMORY,REPAIR_SHOP,CLOTHING -> true;
            default -> false;
        };
    }
    static void furnish(Frame f,int y,PlaceType type) {
        Material color=switch(type) {
            case HOSPITAL,PHARMACY,FIRESTATION -> Material.RED_CONCRETE;
            case GAS_STATION,REPAIR_SHOP,HARDWARE,GARAGE,FACTORY -> Material.ORANGE_CONCRETE;
            case POLICE,ARMORY,BANK -> Material.BLUE_CONCRETE;
            case CAFE,RESTAURANT,BAR -> Material.BROWN_TERRACOTTA;
            default -> Material.GREEN_CONCRETE;
        };
        f.fill(8,y+3,5,20,y+3,5,B.of(color));
        f.set(14,y+3,4,B.facing(Material.WARPED_WALL_SIGN,BlockFace.NORTH));
        f.fill(7,y,2,12,y,6,B.of(Material.SMOOTH_STONE));
        if(type==BANK || machine(type)) {
            f.fill(8,y+4,3,10,y+4,6,B.of(color));
            f.set(9,y+3,5,B.of(Material.SEA_LANTERN));
            if(type==BANK) {
                f.set(9,y+1,5,B.of(Material.POLISHED_BLACKSTONE));
                f.set(9,y+2,5,B.of(Material.IRON_BARS));
            } else if(type==GAS_STATION) {
                f.set(9,y+1,4,B.of(Material.IRON_BLOCK));
                f.set(9,y+2,4,B.of(Material.ANDESITE_WALL));
            }
        }
        if(type==CLOTHING) {
            f.set(6,y,8,B.of(Material.SPRUCE_PLANKS));
            f.set(6,y+1,8,B.of(Material.LOOM));
            f.set(6,y+2,8,B.AIR);
        }
        // Replace the first generic shelf with a display belonging to the shop.
        if(type!=CAFE && type!=RESTAURANT && type!=BAR) {
            for(int z=13;z<=18;z++) {
                Material display=switch(type) {
                    case GREENHOUSE,FARM -> z%2==0?Material.POTTED_FERN:Material.POTTED_AZALEA_BUSH;
                    case SUPERMARKET -> z%2==0?Material.MELON:Material.PUMPKIN;
                    case HOSPITAL,PHARMACY -> z%2==0?Material.BREWING_STAND:Material.FLOWER_POT;
                    case SCHOOL,LIBRARY,TOWN_HALL -> Material.CHISELED_BOOKSHELF;
                    case BANK,POLICE -> Material.IRON_BARS;
                    case CHURCH -> Material.WHITE_CANDLE;
                    case GARAGE,REPAIR_SHOP,FACTORY,HARDWARE,GAS_STATION -> z%2==0?Material.GRINDSTONE:Material.STONECUTTER;
                    case ARMORY,HUNTING -> Material.FLETCHING_TABLE;
                    case CLOTHING -> z%2==0?Material.PINK_WOOL:Material.LIGHT_BLUE_WOOL;
                    case SALON -> Material.LIGHT_BLUE_STAINED_GLASS;
                    default -> Material.OAK_PLANKS;
                };
                f.set(8,y+2,z,B.of(display));
                if(type==CHURCH || type==FARM || type==GREENHOUSE) f.set(8,y+1,z,B.of(Material.SPRUCE_PLANKS));
            }
        }
        // The back room tells a different story in each profession. Keep both main aisles clear.
        var bench=switch(type) {
            case FARM,GREENHOUSE -> Material.COMPOSTER;
            case HOSPITAL,PHARMACY -> Material.CAULDRON;
            case BANK,POLICE,TOWN_HALL -> Material.CARTOGRAPHY_TABLE;
            case SCHOOL,LIBRARY,CHURCH -> Material.LECTERN;
            case SUPERMARKET,CAFE,BAR,RESTAURANT -> Material.SMOKER;
            case REPAIR_SHOP,HARDWARE,GARAGE,FACTORY,GAS_STATION -> Material.ANVIL;
            case SALON -> Material.WATER_CAULDRON;
            case CLOTHING -> Material.LOOM;
            case HUNTING -> Material.FLETCHING_TABLE;
            default -> Material.SMITHING_TABLE;
        };
        f.set(6,y+1,21,B.of(bench));
        f.set(9,y+2,22,B.of(switch(type) {
            case FARM,GREENHOUSE -> Material.POTTED_RED_TULIP;
            case HOSPITAL,PHARMACY -> Material.BREWING_STAND;
            case SUPERMARKET -> Material.MELON;
            case CAFE,BAR,RESTAURANT -> Material.CAKE;
            case SCHOOL,LIBRARY,TOWN_HALL -> Material.CHISELED_BOOKSHELF;
            case CHURCH -> Material.WHITE_CANDLE;
            case SALON,CLOTHING -> Material.POTTED_FERN;
            default -> Material.GRINDSTONE;
        }));
        if(type==HOSPITAL) {
            f.set(8,y+1,20,B.bed(Material.WHITE_BED,BlockFace.WEST,true));
            f.set(9,y+1,20,B.bed(Material.WHITE_BED,BlockFace.WEST,false));
            f.fill(17,y+2,6,19,y+2,6,B.of(Material.RED_CONCRETE));
            f.fill(18,y+1,6,18,y+3,6,B.of(Material.RED_CONCRETE));
        }
    }
}
