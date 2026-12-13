package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.type.CopperBulb;
import org.bukkit.block.data.type.Light;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Permanent window boards belong to the siege system. Electric lights only exist for viewers. */
public final class BuildingPower {
    private static final int SCAN_PER_SECOND = 512, MAX_USER_LAMPS = 32;
    private static final class Circuit {
        final InteriorSite envelope;
        final int height;
        final Set<Pos> primary, upgraded;
        final Set<Pos> lamps = new HashSet<>();
        final Set<Pos> shown = new HashSet<>();
        int cursor;

        Circuit(Placement p, int revision) {
            var face = BuildingPower.envelope(p, revision);
            envelope = frontage(p, face);
            height = face.height() + 1;
            primary = ceilings(p, 0, face);
            upgraded = ceilings(p, 2, face);
        }
    }

    private final DuckCatApocalypse plugin;
    private final Map<Location, Circuit> circuits = new HashMap<>();

    public BuildingPower(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public String fortify(Block core, Placement p) {
        if (!plugin.scenario().isScenarioWorld(core.getWorld()) || plugin.renovator().protectedBuilding(core.getWorld(), p)
                || plugin.renovator().running()) return "Bâtiment protégé ou en rénovation.";
        var placed = plugin.placed().get(core);
        if (placed == null || !ItemRegistry.GENERATOR.equals(placed.kind())) return "Générateur introuvable.";
        return BuildingUpgrade.fortify(plugin, core.getWorld(), p, placed.owner());
    }

    /** A rural building occupies only the inner part of its plot. Leave the compound and yard alone. */
    static CityRenovator.Facade envelope(Placement p) {
        return envelope(p, 4);
    }

    static CityRenovator.Facade envelope(Placement p, int revision) {
        return switch (p.kind()) {
            case CABIN -> new CityRenovator.Facade(2, 8, 2, 8, 5, 3, 4);
            case LAB -> new CityRenovator.Facade(Rural.LAB_BUILDING_U, Rural.LAB_BUILDING_U + 29,
                    Rural.LAB_BUILDING_V, Rural.LAB_BUILDING_V + 21, Rural.LAB_BUILDING_U + 15, 9, 5);
            case FARMHOUSE -> new CityRenovator.Facade(0, p.width() - 1, 0, p.depth() - 1, AccessKit.entry(p), 3, 4);
            default -> CityRenovator.facadeOf(p, revision);
        };
    }

    static InteriorSite frontage(Placement p) {
        return frontage(p, envelope(p));
    }

    private static InteriorSite frontage(Placement p, CityRenovator.Facade face) {
        var frame = new Frame(new BlueprintCanvas(), p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        int ax = frame.worldX(face.left(), face.front()), bx = frame.worldX(face.right(), face.back());
        int az = frame.worldZ(face.left(), face.front()), bz = frame.worldZ(face.right(), face.back());
        return new InteriorSite(p.kind().name(), Math.min(ax, bx), Math.min(az, bz),
                Math.max(ax, bx), Math.max(az, bz), p.floorY());
    }

    /** One central ceiling lamp per floor. Upgraded rooms add four lights spread into the corners. */
    static Set<Pos> ceilings(Placement p, int level) {
        return ceilings(p, level, envelope(p));
    }

    private static Set<Pos> ceilings(Placement p, int level, CityRenovator.Facade shape) {
        var frame = new Frame(new BlueprintCanvas(), p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        Set<Pos> points = new LinkedHashSet<>();
        int u = (shape.left() + shape.right()) / 2, v = (shape.front() + shape.back()) / 2;
        int du = (shape.right() - shape.left() + 1) / 4, dv = (shape.back() - shape.front() + 1) / 4;
        for (int dy = shape.storey(); dy <= shape.height() + 1; dy += shape.storey())
            panels(frame, points, level, p.floorY() + dy, u, v, du, dv);
        // The firehouse has a tall vehicle bay at street level and a smaller dormitory over its east wing.
        if (p.kind() == CityLayout.Kind.FIRE_STATION)
            panels(frame, points, level, p.floorY() + 12, 19, 14, 4, 5);
        return points;
    }

    private static void panels(Frame frame, Set<Pos> points, int level, int y, int u, int v, int du, int dv) {
        points.add(new Pos(frame.worldX(u, v), y, frame.worldZ(u, v)));
        if (level >= 2) for (int x : new int[]{u-du, u+du}) for (int z : new int[]{v-dv, v+dv})
            points.add(new Pos(frame.worldX(x, z), y, frame.worldZ(x, z)));
    }

    /** Check newly installed lamps incrementally, including on previously unloaded floors. */
    private static void discover(World world, Circuit circuit) {
        var p = circuit.envelope;
        int width = p.maxX() - p.minX() + 1, depth = p.maxZ() - p.minZ() + 1;
        int size = width * depth * circuit.height;
        for (int i = 0; i < Math.min(size, SCAN_PER_SECOND) && circuit.lamps.size() < MAX_USER_LAMPS; i++) {
            int index = circuit.cursor;
            circuit.cursor = (index + 1) % size;
            int x = p.minX() + index % width, z = p.minZ() + index / width % depth;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = p.floorY() + 1 + index / (width * depth);
            Material type = world.getBlockAt(x, y, z).getType();
            if (type == Material.REDSTONE_LAMP || type.name().endsWith("COPPER_BULB"))
                circuit.lamps.add(new Pos(x, y, z));
        }
    }

    private static void send(World world, Pos at, BlockData view) {
        long chunk = Chunk.getChunkKey(at.x() >> 4, at.z() >> 4);
        Location location = new Location(world, at.x(), at.y(), at.z());
        for (var player : world.getPlayers()) if (player.isChunkSent(chunk)) player.sendBlockChange(location, view);
    }

    private static void restore(World world, Pos at) {
        if (world.isChunkLoaded(at.x() >> 4, at.z() >> 4))
            send(world, at, world.getBlockAt(at.x(), at.y(), at.z()).getBlockData());
    }

    private static void remove(Location key, Circuit circuit) {
        if (circuit != null && key.isWorldLoaded()) for (Pos at : circuit.shown) restore(key.getWorld(), at);
    }

    // A partition may end directly under the geometric centre of a room. Try its four neighbours too.
    private void ceiling(World world, InteriorSite bounds, Pos centre, Lightable panel, Set<Pos> next) {
        for (BlockFace side : CEILING_CHOICES) {
            int x = centre.x() + side.getModX(), z = centre.z() + side.getModZ();
            if (x <= bounds.minX() || x >= bounds.maxX() || z <= bounds.minZ() || z >= bounds.maxZ()
                    || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Pos at = new Pos(x, centre.y(), z);
            if (next.contains(at)) continue;
            Block b = world.getBlockAt(x, centre.y(), z);
            if (!b.getRelative(BlockFace.DOWN).getType().isAir() || plugin.placed().get(b) != null || plugin.siege().hasDamage(b))
                continue;
            // The pitched roof of a cabin has no flat ceiling. A client light keeps the empty collision of air.
            if (bounds.kind().equals("CABIN") && b.getType().isAir()) {
                Light light = (Light) Material.LIGHT.createBlockData();
                light.setLevel(15);
                send(world, at, light);
            } else if (b.getType().isOccluding() && !(b.getBlockData() instanceof Lightable)
                    && !(b.getState(false) instanceof TileState)) send(world, at, panel);
            else continue;
            next.add(at);
            return;
        }
    }

    private static final BlockFace[] CEILING_CHOICES =
            {BlockFace.SELF, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST};

    public void clear() {
        circuits.forEach(BuildingPower::remove);
        circuits.clear();
    }

    /** Repaint each second for new viewers, redstone updates and chunk resends. Never replace a live block. */
    public void power(Block core, Placement p, int level, boolean on) {
        Location key = core.getLocation();
        if (!on || !plugin.scenario().isScenarioWorld(core.getWorld()) || plugin.renovator().protectedBuilding(core.getWorld(), p)) {
            remove(key, circuits.remove(key));
            return;
        }
        World world = core.getWorld();
        Circuit circuit = circuits.computeIfAbsent(key, k -> new Circuit(p,
                BuildingUpgrade.previousFacade(world, p, CityLayout.of(world.getSeed())) ? 3 : 4));
        discover(world, circuit);
        Set<Pos> next = new HashSet<>();
        circuit.lamps.removeIf(at -> {
            if (!world.isChunkLoaded(at.x() >> 4, at.z() >> 4)) return true;
            Block block = world.getBlockAt(at.x(), at.y(), at.z());
            var data = block.getBlockData();
            if (!(data instanceof CopperBulb) && data.getMaterial() != Material.REDSTONE_LAMP) return true;
            if (((Lightable) data).isLit() || plugin.siege().hasDamage(block)) return true;
            ((Lightable) data).setLit(true);
            send(world, at, data);
            next.add(at);
            return false;
        });
        Lightable panel = (Lightable) Material.REDSTONE_LAMP.createBlockData();
        panel.setLit(true);
        for (Pos at : level >= 2 ? circuit.upgraded : circuit.primary) ceiling(world, circuit.envelope, at, panel, next);
        for (Pos previous : circuit.shown) if (!next.contains(previous)) restore(world, previous);
        circuit.shown.clear();
        circuit.shown.addAll(next);
    }

    public String selfTest(Location base) {
        World world = base.getWorld();
        if (!world.getPlayers().isEmpty() || !base.isChunkLoaded())
            throw new IllegalStateException("Le contrôle électrique exige une rue vide et chargée.");
        Placement p = new Placement(CityLayout.Kind.HOUSE_SMALL, (base.getBlockX() & ~15) + 3,
                (base.getBlockZ() & ~15) + 3, 9, 10, BlockFace.EAST, 81, base.getBlockY());
        BlueprintCanvas plan = new BlueprintCanvas();
        Structures.render(p, plan, CityLayout.of(world.getSeed()));
        var windows = plan.blocks.entrySet().stream().filter(e -> e.getValue().getMaterial() == Material.GLASS_PANE)
                .map(Map.Entry::getKey).toList();
        if (windows.size() < 3) throw new IllegalStateException("Plan témoin sans vitres.");
        UUID owner = UUID.randomUUID();
        Block core = world.getBlockAt(p.minX() + 3, p.floorY() + 1, p.minZ() + 3);
        Block lamp = core.getRelative(1, 0, 0);
        Block copper = core.getRelative(2, 0, 0);
        Map<Block, BlockData> before = new HashMap<>();
        try {
            for (Pos at : windows) {
                Block b = world.getBlockAt(at.x(), at.y(), at.z());
                set(b, plan.blocks.get(at), before);
            }
            for (Pos at : ceilings(p, 2)) set(world.getBlockAt(at.x(), at.y(), at.z()), B.of(Material.STONE), before);
            set(core, B.of(Material.BARREL), before);
            set(lamp, B.of(Material.REDSTONE_LAMP), before);
            set(copper, B.of(Material.COPPER_BULB), before);
            plugin.placed().put(core, new PlacedBlocks.Placed(ItemRegistry.GENERATOR, owner, 0));
            Pos untouched = windows.getFirst();
            Block changed = world.getBlockAt(untouched.x(), untouched.y(), untouched.z());
            changed.setType(Material.STONE, false);
            String refused = fortify(core, p);
            if (refused != null) throw new IllegalStateException(refused);
            long count = before.keySet().stream().filter(b -> b.getType() == Material.DARK_OAK_FENCE
                    && new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, -1).equals(plugin.placed().get(b))).count();
            if (count < 1 || changed.getType() != Material.STONE) throw new IllegalStateException("Fenêtres mal barricadées.");
            if (fortify(core, p) == null) throw new IllegalStateException("Kit accepté sans fenêtre à renforcer.");
            power(core, p, 0, true);
            Circuit current = circuits.get(core.getLocation());
            if (current == null || current.shown.size() != 3) throw new IllegalStateException("Circuit de base incomplet.");
            power(core, p, 2, true);
            if (current.shown.size() != 7 || ((Lightable) lamp.getBlockData()).isLit() || ((Lightable) copper.getBlockData()).isLit())
                throw new IllegalStateException("Circuit amélioré ou état serveur incorrect.");
            // A lamp replaced during a run must leave the circuit immediately.
            lamp.setType(Material.STONE, false);
            power(core, p, 2, true);
            if (current.shown.size() != 6 || lamp.getType() != Material.STONE)
                throw new IllegalStateException("Remplacement de lampe ignoré.");
            power(core, p, 2, false);
            if (circuits.containsKey(core.getLocation())) throw new IllegalStateException("Circuit actif sans carburant.");
            return count + " fenêtres renforcées, mur préservé, éclairage de 3 à 7 lampes puis extinction";
        } finally {
            power(core, p, 0, false);
            before.forEach((b, data) -> {
                plugin.placed().remove(b);
                b.setBlockData(data, false);
            });
        }
    }

    private void set(Block b, BlockData value, Map<Block, BlockData> before) {
        if (!b.getType().isAir() || plugin.placed().get(b) != null || plugin.siege().hasDamage(b))
            throw new IllegalStateException("Zone témoin occupée.");
        before.put(b, b.getBlockData());
        b.setBlockData(value, false);
    }
}
