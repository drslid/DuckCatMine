package org.duckcatmine.apocalypse.mobs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;

/** A running generator attracts idle infected, with occasional coordinated visits to the ground floor. */
public final class GeneratorNoise {
    static final class Cycle {
        private long nextPulse, nextVisit;
        final List<Visitor> visitors = new ArrayList<>(3);

        Cycle(long now) { nextVisit = now + 75_000; }

        boolean pulse(long now) {
            if (now < nextPulse) return false;
            nextPulse = now + 4_000;
            return true;
        }

        boolean visit(long now) {
            if (now < nextVisit) return false;
            nextVisit = now + 75_000;
            return true;
        }
    }

    private record Window(Block block, Location outside) {}
    private record Visitor(UUID mob, Location goal, Block window) {}

    private final DuckCatApocalypse plugin;
    private final Map<Block, Cycle> cycles = new HashMap<>();

    public GeneratorNoise(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public void stop(Block core) {
        Cycle cycle = cycles.remove(core);
        if (cycle != null) release(cycle);
    }

    public void clear() {
        cycles.values().forEach(this::release);
        cycles.clear();
    }

    private void release(Cycle cycle) {
        for (Visitor visitor : cycle.visitors)
            if (plugin.getServer().getEntity(visitor.mob) instanceof Mob mob) plugin.mobs().leaveGenerator(mob, visitor.goal);
        cycle.visitors.clear();
    }

    /** Called once a second on the scenario clock. No missed visit is replayed after a pause. */
    public void tick(Block core, InteriorSite building, UUID owner, long now) {
        World world = core.getWorld();
        Location origin = core.getLocation().add(.5, .5, .5);
        if (!plugin.scenario().isEnabled() || !plugin.clock().running() || !plugin.scenario().isScenarioWorld(world)
                || !origin.isChunkLoaded() || plugin.scenario().inRefuge(origin)) {
            stop(core);
            return;
        }
        Cycle cycle = cycles.computeIfAbsent(core, k -> new Cycle(now));
        world.playSound(origin, Sound.BLOCK_BEACON_AMBIENT, .55f, .65f);
        if (cycle.pulse(now)) plugin.noise().generator(origin);
        boolean due = cycle.visit(now);
        if (!due && cycle.visitors.isEmpty()) return;
        Player resident = world.getPlayers().stream().filter(p -> owner.equals(p.getUniqueId()) || plugin.teams().sameTeam(owner, p.getUniqueId()))
                .filter(p -> p.getLocation().distanceSquared(origin) <= 64 * 64 && plugin.threat().exposed(p))
                .findFirst().orElse(null);
        if (resident == null || !plugin.settings().spawning().enabled()) {
            release(cycle);
            return;
        }
        if (due) {
            release(cycle);
            gather(cycle, origin, building, owner, resident, now, ThreadLocalRandom.current().nextInt(2, 4));
        }
        cycle.visitors.removeIf(visitor -> {
            if (!(plugin.getServer().getEntity(visitor.mob) instanceof Mob mob)) return true;
            if (!mob.isValid() || mob.isDead() || !world.equals(mob.getWorld()) || !visitor.goal.isChunkLoaded()
                    || !plugin.mobs().followingGenerator(mob, visitor.goal, now)
                    || visitor.window != null && !shutter(visitor.window, owner)) {
                plugin.mobs().leaveGenerator(mob, visitor.goal);
                return true;
            }
            if (visitor.window != null && mob.getLocation().distanceSquared(visitor.goal) < 1)
                plugin.siege().rattle(mob, visitor.window, owner, now);
            return false;
        });
    }

    private void gather(Cycle cycle, Location origin, InteriorSite site, UUID owner, Player resident, long now, int wanted) {
        var windows = windows(origin.getWorld(), site, owner);
        List<Mob> nearby = new ArrayList<>();
        for (UUID id : plugin.mobs().trackedIds()) {
            if (plugin.getServer().getEntity(id) instanceof Mob mob && origin.getWorld().equals(mob.getWorld())
                    && origin.distanceSquared(mob.getLocation()) <= 96 * 96 && plugin.mobs().availableWalker(mob, now))
                nearby.add(mob);
        }
        nearby.sort(Comparator.comparingDouble(m -> m.getLocation().distanceSquared(origin)));
        int limit = Math.min(wanted, nearby.size() + plugin.settings().spawning().perTick());
        for (int i = 0; i < limit; i++) {
            Mob walker = i < nearby.size() ? nearby.get(i) : plugin.director().generatorWalker(resident);
            if (walker == null) break;
            Location at = walker.getLocation();
            Window window = windows.stream().min(Comparator.comparingDouble(w -> at.distanceSquared(w.outside))).orElse(null);
            Location goal = (window == null ? origin : window.outside).clone();
            plugin.mobs().approachGenerator(walker, goal, now, 65_000);
            cycle.visitors.add(new Visitor(walker.getUniqueId(), goal, window == null ? null : window.block));
        }
    }

    private boolean shutter(Block b, UUID owner) {
        if (!b.getLocation().isChunkLoaded() || (b.getType() != Material.DARK_OAK_FENCE
                && b.getType() != Material.WAXED_WEATHERED_COPPER_GRATE)) return false;
        var placed = plugin.placed().get(b);
        return placed != null && (owner.equals(placed.owner()) || plugin.teams().sameTeam(owner, placed.owner()))
                && (ItemRegistry.BARRICADE.equals(placed.kind()) || ItemRegistry.BARRICADE_REINFORCED.equals(placed.kind()));
    }

    /** Only inspect the four edges at street level, never the roof or a basement underneath. */
    private List<Window> windows(World world, InteriorSite site, UUID owner) {
        List<Window> windows = new ArrayList<>();
        for (int x = site.minX(); x <= site.maxX(); x++) {
            inspect(windows, world, owner, x, site.floorY(), site.minZ(), BlockFace.NORTH);
            inspect(windows, world, owner, x, site.floorY(), site.maxZ(), BlockFace.SOUTH);
        }
        for (int z = site.minZ(); z <= site.maxZ(); z++) {
            inspect(windows, world, owner, site.minX(), site.floorY(), z, BlockFace.WEST);
            inspect(windows, world, owner, site.maxX(), site.floorY(), z, BlockFace.EAST);
        }
        return windows;
    }

    private void inspect(List<Window> windows, World world, UUID owner, int x, int floor, int z, BlockFace side) {
        int ax = x + side.getModX(), az = z + side.getModZ();
        if (!world.isChunkLoaded(x >> 4, z >> 4) || !world.isChunkLoaded(ax >> 4, az >> 4)) return;
        Block board = world.getBlockAt(x, floor + 1, z);
        if (!shutter(board, owner)) board = board.getRelative(BlockFace.UP);
        if (!shutter(board, owner)) return;
        Block outside = world.getBlockAt(ax, floor + 1, az);
        if (!outside.getRelative(BlockFace.DOWN).isSolid()) outside = outside.getRelative(BlockFace.DOWN);
        Location feet = outside.getLocation().add(.5, 0, .5);
        if (board.getY() - outside.getY() > 1 || !outside.isPassable() || outside.isLiquid()
                || !outside.getRelative(BlockFace.UP).isPassable() || !outside.getRelative(BlockFace.DOWN).isSolid()
                || plugin.scenario().inRefuge(feet) || !world.getWorldBorder().isInside(feet)) return;
        windows.add(new Window(board, feet));
    }

    public String selfTest(Location base) {
        World world = base.getWorld();
        if (!world.getPlayers().isEmpty() || !plugin.scenario().isScenarioWorld(world) || !base.isChunkLoaded()
                || plugin.scenario().inRefuge(base)) throw new IllegalStateException("Rue de test du générateur indisponible");
        int x = base.getBlockX(), y = base.getBlockY(), z = base.getBlockZ();
        var site = new InteriorSite("shop", x - 2, z - 2, x + 2, z + 2, y);
        Block board = world.getBlockAt(x, y + 2, z + 2);
        Block floor = world.getBlockAt(x, y, z + 3);
        if (!floor.getLocation().isChunkLoaded() || !board.getLocation().isChunkLoaded()
                || !board.isEmpty() || !floor.isEmpty() || plugin.placed().get(board) != null || plugin.placed().get(floor) != null)
            throw new IllegalStateException("Support de test du générateur occupé");
        UUID owner = UUID.randomUUID();
        Mob walker = plugin.mobs().spawnWalker(base);
        Mob second = null;
        long now = plugin.clock().now();
        try {
            board.setType(Material.DARK_OAK_FENCE, false);
            floor.setType(Material.STONE, false);
            plugin.placed().put(board, new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, -1));
            var windows = windows(world, site, owner);
            if (windows.size() != 1 || !windows.getFirst().outside.getBlock().equals(floor.getRelative(BlockFace.UP))
                    || !windows(world, site, UUID.randomUUID()).isEmpty()) throw new IllegalStateException("Fenêtre ou équipe incorrecte");
            long before = plugin.noise().emitted();
            tick(base.getBlock(), site, owner, now);
            tick(base.getBlock(), site, owner, now + 1000);
            if (plugin.noise().emitted() != before + 1 || plugin.mobs().searchGoal(walker) == null)
                throw new IllegalStateException("Ronronnement manquant ou répété");
            second = plugin.mobs().spawnWalker(base.clone().add(0, 0, 1));
            Cycle cycle = cycles.get(base.getBlock());
            gather(cycle, base, site, owner, null, now, 2);
            Location goal = windows.getFirst().outside;
            if (cycle.visitors.size() != 2 || !goal.equals(plugin.mobs().searchGoal(walker))
                    || !goal.equals(plugin.mobs().searchGoal(second))) throw new IllegalStateException("Groupe absent de la fenêtre");
            plugin.noise().decoy(base, now + 12_000);
            if (cycle.visitors.stream().anyMatch(v -> plugin.mobs().followingGenerator(walker, v.goal, now)))
                throw new IllegalStateException("Leurre ignoré");
            stop(base.getBlock());
            if (!base.equals(plugin.mobs().searchGoal(walker))) throw new IllegalStateException("Leurre écrasé par l’arrêt");
            return "ronronnement espacé, deux Errants envoyés vers la fenêtre extérieure, droits de base et diversion vérifiés";
        } finally {
            stop(base.getBlock());
            plugin.mobs().forget(walker.getUniqueId());
            walker.remove();
            if (second != null) {
                plugin.mobs().forget(second.getUniqueId());
                second.remove();
            }
            plugin.placed().remove(board);
            board.setType(Material.AIR, false);
            floor.setType(Material.AIR, false);
        }
    }
}
