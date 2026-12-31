package org.duckcatmine.apocalypse.scenario.city;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.FurniturePlan.Piece;

/** Shared, non-persistent decorations. Blocks, loot and the kitchen work without a resource pack. */
final class HomeFurniture {
    private static final int RANGE = 14, MAX_PIECES = 144, MAX_PER_VIEWER = 40, MAX_PLANS = 96;
    private record View(Piece piece, boolean nativeBlocks) {}
    private static final class Active {
        final Display entity;
        final Set<UUID> viewers = new HashSet<>();
        boolean on;
        Active(Display entity, boolean on) { this.entity = entity; this.on = on; }
    }

    private final Map<View, Active> shown = new LinkedHashMap<>();
    private final LinkedHashMap<Long, List<Piece>> plans = new LinkedHashMap<>(32, .75f, true);
    private UUID worldId;
    private int budget;

    void clear() {
        shown.values().forEach(d -> d.entity.remove());
        shown.clear();
        plans.clear();
        worldId = null;
    }

    private List<Piece> plan(World world, int cx, int cz, boolean click) {
        if (!world.getUID().equals(worldId)) {
            clear();
            worldId = world.getUID();
        }
        if (!world.isChunkLoaded(cx,cz)) return List.of();
        long key = ((long)cx << 32) ^ (cz & 0xffffffffL);
        var cached = plans.get(key);
        if (cached != null) return cached;
        if (!click && budget <= 0) return List.of();
        budget--;
        var probe = new FurniturePlan(cx,cz);
        CityLayout.of(world).replay(cx,cz,probe);
        var result = probe.pieces();
        if (plans.size() >= MAX_PLANS) plans.remove(plans.firstEntry().getKey());
        plans.put(key,result);
        return result;
    }

    private static Block support(World world, Piece piece) {
        var p = piece.pos();
        return world.getBlockAt(p.x(),p.y()-1,p.z());
    }

    static boolean intact(DuckCatApocalypse plugin, Block base, Piece piece) {
        var space = base.getRelative(BlockFace.UP);
        var above = space.getRelative(BlockFace.UP);
        // The wall may have been breached, or this may be a protected, older
        // bathroom. Never show a free-standing cistern or load a neighbour to check it.
        if (piece.decor().model().equals("toilet")) {
            var back = piece.decor().facing().getOppositeFace();
            int x = space.getX()+back.getModX(), z = space.getZ()+back.getModZ();
            if (!base.getWorld().isChunkLoaded(x >> 4,z >> 4)
                    || !space.getRelative(back).getType().isOccluding()
                    || !above.getRelative(back).getType().isOccluding()) return false;
        }
        return piece.accepts(base.getType(),space.getType(),above.getType())
                && HomeRepairs.untouched(plugin,base) && HomeRepairs.untouched(plugin,space)
                && (!piece.decor().tall() || HomeRepairs.untouched(plugin,above));
    }

    Piece appliance(DuckCatApocalypse plugin, Block base) {
        for (var piece : plan(base.getWorld(),base.getX() >> 4,base.getZ() >> 4,true)) {
            var p = piece.pos();
            if (piece.decor().electric() && p.x() == base.getX() && p.z() == base.getZ()
                    && p.y() == base.getY()+1 && intact(plugin,base,piece)) return piece;
        }
        return null;
    }

    static ItemStack model(Piece piece, boolean hook, boolean on) {
        String model = hook && piece.decor().sink() ? "sink_hook" : piece.decor().model();
        ItemStack item = ItemStack.of(Material.PAPER);
        item.setData(DataComponentTypes.ITEM_MODEL, Key.key("duckcatmine:home"));
        var data = CustomModelData.customModelData().addString("duckcatmine:" + model);
        if (piece.decor().electric()) data.addColor(Color.fromRGB(on ? 0xf7a94c : 0x303030));
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, data.build());
        return item;
    }

    /** Local +Z is the working side. Cancel the item renderer’s half-turn
     * around its centre, then point the controls towards the room. */
    static Transformation pose(FurniturePlan.Decor decor) {
        return new Transformation(new Vector3f(), new Quaternionf().rotateY((float) Math.toRadians(-decor.yaw())),
                new Vector3f(1), new Quaternionf(0, 1, 0, 0));
    }

    private static void prepare(Display display) {
        display.setPersistent(false);
        display.setVisibleByDefault(false);
        display.setGravity(false);
        display.setInvulnerable(true);
        display.setViewRange(.46f);
    }

    // One non-colliding block per module for clients without the living-room models.
    private static BlockDisplay simple(World world, Piece piece) {
        var p = piece.pos();
        return world.spawn(new Location(world,p.x(),p.y(),p.z()),BlockDisplay.class, display -> {
            prepare(display);
            var facing = piece.decor().facing();
            switch (piece.decor().model()) {
                case "sofa" -> display.setBlock(B.stairs(Material.SMOOTH_QUARTZ_STAIRS, facing.getOppositeFace(),false));
                case "table" -> display.setBlock(B.slab(Material.DARK_OAK_SLAB,false));
                case "tv" -> {
                    display.setBlock(Material.BLACK_CONCRETE.createBlockData());
                    var size = facing.getModX() == 0 ? new Vector3f(1,.65f,.14f) : new Vector3f(.14f,.65f,1);
                    var centre = new Vector3f(.5f-.25f*facing.getModX(),.325f,.5f-.25f*facing.getModZ());
                    var origin = centre.sub(new Vector3f(size).mul(.5f));
                    display.setTransformation(new Transformation(origin,new Quaternionf(),size,new Quaternionf()));
                }
                default -> throw new IllegalArgumentException("Unknown lounge model " + piece.decor().model());
            }
        });
    }

    static ItemDisplay spawn(World world, Piece piece, boolean on) {
        var p = piece.pos();
        boolean hook = world.getBlockAt(p.x(),p.y(),p.z()).getType() == Material.TRIPWIRE_HOOK;
        double lift = piece.decor().model().equals("shower") ? .5 : 0;
        var at = new Location(world,p.x()+.5,p.y()+lift,p.z()+.5);
        return world.spawn(at,ItemDisplay.class, display -> {
            prepare(display);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setTransformation(pose(piece.decor()));
            display.setItemStack(model(piece,hook,on));
        });
    }

    /** SelfTest on a disposable server, including the actual Paper item components. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        var city = CityLayout.of(4242, true, true, 6);
        boolean found = false;
        search: for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++)
            for (var lot : city.cell(i,j).placements()) {
                if (lot.kind() != CityLayout.Kind.APARTMENT) continue;
                Set<String> appliances = new HashSet<>();
                for (int cx = lot.minX() >> 4; cx <= lot.maxX() >> 4; cx++)
                    for (int cz = lot.minZ() >> 4; cz <= lot.maxZ() >> 4; cz++) {
                        var probe = new FurniturePlan(cx,cz);
                        city.replay(cx,cz,probe);
                        for (var piece : probe.pieces()) {
                            var p = piece.pos();
                            if (lot.contains(p.x(),p.z())) appliances.add(piece.decor().model());
                        }
                    }
                found = appliances.containsAll(List.of("sink","microwave","toilet","shower","tv","sofa"));
                break search;
            }
        if (!found) throw new IllegalStateException("Plan du mobilier incomplet après découpage");
        var pos = new BlueprintCanvas.Pos(at.getBlockX(), at.getBlockY(), at.getBlockZ());
        var names = List.of("sink","microwave","coffee","toaster","bin","dishes","toilet","shower","bedside","radio","sofa","table","tv");
        var faces = List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST);
        for (String name : names) for (var face : faces) {
            var piece = new Piece(pos, new FurniturePlan.Decor(name,face),Material.STONE);
            if (piece.decor().lounge()) {
                var block = simple(at.getWorld(),piece);
                try {
                    if (block.isPersistent() || block.isVisibleByDefault() || block.getBlock().getMaterial().isAir()
                            || name.equals("sofa") && ((org.bukkit.block.data.type.Stairs)block.getBlock()).getFacing()
                            != face.getOppositeFace()) throw new IllegalStateException("Salon sans pack " + face);
                } finally { block.remove(); }
            }
            var display = spawn(at.getWorld(),piece,true);
            try {
                var transform = display.getTransformation();
                // Reconstruct the client-facing normal from live Paper metadata.
                var front = new Vector3f(0,0,-1).rotate(transform.getRightRotation()).mul(transform.getScale())
                        .rotate(transform.getLeftRotation()).rotateY((float)Math.toRadians(-display.getYaw()));
                if (Math.abs(front.x-face.getModX()) > .001 || Math.abs(front.z-face.getModZ()) > .001
                        || Math.abs(front.y) > .001 || transform.getTranslation().lengthSquared() > .001)
                    throw new IllegalStateException("Sens du meuble " + name + " " + face + " " + front);
                var item = display.getItemStack();
                var cmd = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
                if (!display.isValid() || display.isVisibleByDefault() || display.isPersistent()
                        || display.getBrightness() != null || !Key.key("duckcatmine:home").equals(item.getData(DataComponentTypes.ITEM_MODEL))
                        || cmd == null || !cmd.strings().equals(List.of("duckcatmine:" + name)))
                    throw new IllegalStateException("Affichage du meuble " + name);
            } finally { display.remove(); }
        }
        for (String device : List.of("microwave","toaster")) {
            var source = device.equals("toaster") ? ItemStack.of(Material.BREAD,2) : plugin.items().create("ration",2);
            var meal = Kitchen.heat(plugin,device,source);
            if (meal == null || meal.getAmount() != 1 || source.getAmount() != 2
                    || !java.util.Objects.equals(plugin.items().idOf(source),plugin.items().idOf(meal))
                    || meal.getData(DataComponentTypes.FOOD).nutrition() != 2 + source.getData(DataComponentTypes.FOOD).nutrition()
                    || Kitchen.heat(plugin,device,meal) != null)
                throw new IllegalStateException("Portion invalide pour " + device);
        }
        return "immeuble, salon, treize décors dans les quatre sens et deux préparations sans cumul";
    }

    private static double distance(Player player, Piece piece) {
        var p = piece.pos();
        double dx = player.getX()-p.x()-.5, dz = player.getZ()-p.z()-.5, dy = player.getY()-p.y();
        return dx*dx + dz*dz + 6*dy*dy;
    }

    private List<Piece> nearby(Player player) {
        int cx = player.getLocation().getBlockX() >> 4, cz = player.getLocation().getBlockZ() >> 4;
        List<Piece> list = new ArrayList<>();
        // Complete the current chunk first. Limit cold replays even at busy intersections.
        for (int ring=0;ring<=1;ring++) for (int i=-ring;i<=ring;i++) for (int j=-ring;j<=ring;j++) {
            if (ring == 1 && i == 0 && j == 0) continue;
            for (var piece : plan(player.getWorld(),cx+i,cz+j,false)) {
                if (distance(player,piece) <= RANGE*RANGE) list.add(piece);
            }
        }
        // Avoid losing the far end of a sofa to the kitchen directly upstairs.
        int feet = player.getLocation().getBlockY();
        list.sort(Comparator.<Piece>comparingInt(p -> {
            int floor = p.pos().y() - (p.decor().floorStanding() ? 0 : 1);
            return Math.abs(floor-feet) <= 1 ? 0 : 1;
        }).thenComparingDouble(p -> distance(player,p)));
        return list;
    }

    void tick(DuckCatApocalypse plugin, World world) {
        budget = 3;
        Map<View, Set<UUID>> wanted = new LinkedHashMap<>();
        Map<Piece, Boolean> power = new HashMap<>();
        for (var player : world.getPlayers()) {
            UUID id = player.getUniqueId();
            if (!plugin.sessions().isSurvivor(player)) continue;
            boolean packed = plugin.horrorModels().furnitureReady(id);
            boolean lounge = plugin.horrorModels().loungeReady(id);
            int count = 0;
            for (var piece : nearby(player)) {
                if (!packed && !piece.decor().lounge()) continue;
                var view = new View(piece,piece.decor().lounge() && !lounge);
                if (wanted.size() >= MAX_PIECES && !wanted.containsKey(view)) continue;
                var base = support(world,piece);
                if (!intact(plugin,base,piece)) continue;
                wanted.computeIfAbsent(view, ignored -> new HashSet<>()).add(id);
                if (piece.decor().electric() && plugin.generators().supplied(base,id)) power.put(piece,true);
                if (++count == MAX_PER_VIEWER) break;
            }
        }
        shown.entrySet().removeIf(entry -> {
            var display = entry.getValue().entity;
            if (display.isValid() && wanted.containsKey(entry.getKey())) return false;
            display.remove();
            return true;
        });
        wanted.forEach((view,viewers) -> {
            var piece = view.piece();
            boolean on = power.getOrDefault(piece,false);
            var active = shown.computeIfAbsent(view, key -> new Active(
                    key.nativeBlocks() ? simple(world,piece) : spawn(world,piece,on),on));
            if (active.on != on && active.entity instanceof ItemDisplay item) {
                item.setItemStack(model(piece,false,on));
                active.on = on;
            }
            active.viewers.removeIf(id -> {
                if (viewers.contains(id)) return false;
                var former = plugin.getServer().getPlayer(id);
                if (former != null) former.hideEntity(plugin,active.entity);
                return true;
            });
            for (var id : viewers) {
                var player = plugin.getServer().getPlayer(id);
                if (player != null && (active.viewers.add(id) || !player.canSee(active.entity)))
                    player.showEntity(plugin,active.entity);
            }
        });
    }
}
