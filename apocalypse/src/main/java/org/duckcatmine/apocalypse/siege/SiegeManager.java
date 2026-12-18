package org.duckcatmine.apocalypse.siege;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Ladder;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.InfectedAudio;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.mobs.HorrorRig;
import org.duckcatmine.apocalypse.mobs.NemesisBreach;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.duckcatmine.apocalypse.perception.PersonalNoise;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;

/**
 * Infected that are blocked on the way to their prey hit the obstacle (spec §14): doors, barricades, built walls. Natural
 * rock and soil, containers, scenario stations and claimed bases whose members are all away are never
 * attacked. Damage is shown as cracks, budgets bound the destruction, and survivors can patch a damaged block.
 */
public final class SiegeManager implements Listener {
    public static final int MAP_LIMIT = 128;
    public record Position(String id, int x, int y, int z, int attackers) {}

    private static final double MAX_TARGET_DISTANCE = 16;
    private static final long FORGET_MS = 60_000;
    private static final long ATTACKER_MS = 3_000;
    private static final double VIEW_DISTANCE = 32;
    private static final double BLAST_POINTS = 40;
    private static final int MAX_BLAST_TARGETS = 8;
    private static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private static final class Damage {
        final Block block;
        final String category;
        final double resistance;
        final boolean persistent;
        double points;
        long lastHit;
        final Map<UUID, Long> attackers = new HashMap<>();

        Damage(Block block, String category, double resistance, boolean persistent) {
            this.block = block;
            this.category = category;
            this.resistance = resistance;
            this.persistent = persistent;
        }

        float progress() {
            return (float) Math.max(0, Math.min(0.99, points / resistance));
        }
    }

    private final DuckCatApocalypse plugin;
    private final SiegeLedger ledger;
    private final SiegeAlerts alerts = new SiegeAlerts();
    private long nextRefresh;
    private final Map<Block, Damage> damage = new HashMap<>();
    private final Map<UUID, Long> nextHit = new HashMap<>();
    private final Map<UUID, Long> nextRepair = new HashMap<>();
    private Boolean override;
    private long second;
    private int brokenThisSecond;
    private int brokenSinceReport;
    private long nextReport;

    public SiegeManager(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        ledger = new SiegeLedger(plugin);
    }

    public void load() throws PersistenceException {
        String stored = plugin.database().call(c -> Store.meta(c, "siege_enabled"));
        override = stored == null ? null : Boolean.valueOf(stored);
        clear();
        World world = plugin.scenario().world();
        for (var row : ledger.load()) {
            if (world.isChunkLoaded(row.x() >> 4, row.z() >> 4)) resume(world, row);
        }
    }

    public boolean enabled() {
        return override != null ? override : plugin.settings().play().siege().enabled();
    }

    /** Admin switch, persisted: it outlives restarts and config reloads. */
    public void setEnabled(boolean value) throws PersistenceException {
        plugin.database().call(c -> {
            Store.putMeta(c, "siege_enabled", Boolean.toString(value));
            return null;
        });
        override = value;
        if (!value) {
            alerts.clear();
            nextHit.clear();
            damage.values().removeIf(state -> {
                if (state.persistent) return false;
                hide(state);
                return true;
            });
        }
    }

    public int damagedBlocks() {
        return ledger.size() + (int) damage.values().stream().filter(state -> !state.persistent).count();
    }

    /** A scar, an explosion or an old save alone is never an ongoing siege. */
    public List<Position> positions(World world) {
        return positions(world, plugin.clock().now());
    }

    private List<Position> positions(World world, long now) {
        if (!enabled() || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(world)) return List.of();
        List<Position> result = new ArrayList<>();
        for (Damage state : damage.values()) {
            if (state.attackers.isEmpty() || now - state.lastHit > ATTACKER_MS) continue;
            Block block = state.block;
            int x = block.getX(), y = block.getY(), z = block.getZ();
            if (!world.equals(block.getWorld()) || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int attackers = activeAttackers(state.attackers, now, id ->
                    world.getEntity(id) instanceof Mob mob && mob.isValid() && !mob.isDead() && plugin.mobs().tracks(mob));
            if (attackers == 0) continue;
            result.add(new Position(x + ":" + y + ":" + z, x, y, z, attackers));
            if (result.size() == MAP_LIMIT) break;
        }
        return List.copyOf(result);
    }

    static int activeAttackers(Map<UUID, Long> hits, long now, Predicate<UUID> present) {
        int count = 0;
        for (var hit : hits.entrySet()) {
            long age = now - hit.getValue();
            if (age >= 0 && age <= ATTACKER_MS && present.test(hit.getKey())) count++;
        }
        return count;
    }

    /** Also includes breaches. Renovation must never fill a hole on behalf of a player. */
    public boolean hasDamage(Block block) {
        return ledger.get(block) != null;
    }

    private void resume(World world, Store.SiegeDamage row) {
        Block block = world.getBlockAt(row.x(), row.y(), row.z());
        if (block.isEmpty()) return;
        // SQLite can be one save ahead of the world after a crash. Show the original as repairable,
        // never destroy a replacement or recreate a missing block on chunk load.
        if (row.points() >= row.resistance()) {
            if (!row.original().equals(block.getBlockData().getAsString())) return;
        } else {
            String type = block.getType().getKey().asString();
            if (!row.damaged().equals(type) && !row.damaged().startsWith(type + "[")) return;
        }
        String category = category(block);
        if (category == null) return;
        Damage state = new Damage(block, category, row.resistance(), true);
        state.points = row.points();
        damage.putIfAbsent(block, state);
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!plugin.scenario().isScenarioWorld(event.getWorld())) return;
        for (var row : ledger.inChunk(event.getChunk().getX(), event.getChunk().getZ())) resume(event.getWorld(), row);
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        if (!plugin.scenario().isScenarioWorld(event.getWorld())) return;
        int x = event.getChunk().getX(), z = event.getChunk().getZ();
        damage.keySet().removeIf(b -> b.getX() >> 4 == x && b.getZ() >> 4 == z);
    }

    private boolean persistent(Block block, String category) {
        return "barricade".equals(category) || "reinforced".equals(category) || plugin.renovator().facade(block);
    }

    private Damage target(Block block, String category, double resistance) {
        return damage.computeIfAbsent(block, b -> new Damage(b, category, resistance, persistent(b, category)));
    }

    // ------------------------------------------------------------------ attack (from the mob tick)

    /** Called for each tracked infected every 5 ticks. */
    public void consider(Mob mob, ApocalypseConfig.Archetype archetype, long lastMovedAt, long now) {
        attempt(mob, archetype, lastMovedAt, now);
    }

    /** Chase the last observed position rather than a hidden player's moving coordinates. */
    public void consider(Mob mob, ApocalypseConfig.Archetype archetype, Location goal, long lastMovedAt, long now) {
        attemptAt(mob, archetype, goal, lastMovedAt, now);
    }

    /** One siege step; returns why nothing was hit (for the self-test), or null after a hit. */
    public String attempt(Mob mob, ApocalypseConfig.Archetype archetype, long lastMovedAt, long now) {
        if (!(mob.getTarget() instanceof LivingEntity target) || !target.isValid()) return "sans cible";
        return attemptAt(mob, archetype, target.getLocation(), lastMovedAt, now);
    }

    public String attemptAt(Mob mob, ApocalypseConfig.Archetype archetype, Location target, long lastMovedAt, long now) {
        if (plugin.bags().isCarrier(mob)) return "garde un sac";
        if (plugin.threat().marching(mob)) return "en migration";
        if (!enabled() || archetype.siegePower() <= 0) return "désactivé";
        ApocalypseConfig.Siege rules = plugin.settings().play().siege();
        if (target == null || !target.getWorld().equals(mob.getWorld())) return "sans cible";
        if (now - lastMovedAt < rules.blockedSeconds() * 1000) return "pas bloqué";
        if (nextHit.getOrDefault(mob.getUniqueId(), 0L) > now) return "cadence";
        double distance = mob.getLocation().distance(target);
        if (distance > MAX_TARGET_DISTANCE || distance < 1.2) return "distance " + distance;
        Block obstacle = obstacle(mob, target);
        if (obstacle == null) return "aucun obstacle";
        if (obstacle.getBlockData() instanceof Door door && door.isOpen()) return "porte ouverte";
        String category = category(obstacle);
        if (category == null) return "bloc non attaquable " + obstacle.getType();
        if (protectedBlock(obstacle)) return "bloc protégé";
        Double resistance = rules.resistance().get(category);
        if (resistance == null) return "résistance inconnue " + category;
        Block key = obstacle.getBlockData() instanceof Door door && door.getHalf() == Bisected.Half.TOP ? obstacle.getRelative(0, -1, 0) : obstacle;
        Damage state = target(key, category, resistance);
        String refused = strike(mob, state, archetype.siegePower(), now, rules);
        if (refused == null && "breaker".equals(archetype.id())) plugin.horrorModels().play(mob, HorrorRig.Action.BREAK);
        return refused;
    }

    /**
     * A walker can rattle the actual shutters beside it even without seeing someone inside.
     * Ordinary façade blocks and other teams' defences are never eligible for this contact.
     */
    public void rattle(Mob mob, Block window, UUID owner, long now) {
        if (!enabled() || !window.getWorld().equals(mob.getWorld()) || !window.getLocation().isChunkLoaded()
                || !mob.isValid() || mob.isDead() || mob.getTarget() != null || !plugin.mobs().tracks(mob)
                || !ApocalypseConfig.WALKER.equals(plugin.mobs().archetypeOf(mob))
                || plugin.threat().marching(mob) || plugin.bags().isCarrier(mob)) return;
        Location feet = mob.getLocation();
        int dy = window.getY() - feet.getBlockY();
        if (dy < 0 || dy > 1 || Math.abs(window.getX() - feet.getBlockX()) + Math.abs(window.getZ() - feet.getBlockZ()) != 1
                || protectedBlock(window)) return;
        var claim = plugin.placed().get(window);
        if (claim == null || !owner.equals(claim.owner()) && !plugin.teams().sameTeam(owner, claim.owner())) return;
        String category = category(window);
        if (!"barricade".equals(category) && !"reinforced".equals(category)) return;
        var rules = plugin.settings().play().siege();
        var walker = plugin.settings().archetype(ApocalypseConfig.WALKER);
        Double resistance = rules.resistance().get(category);
        if (walker == null || walker.siegePower() <= 0 || resistance == null || nextHit.getOrDefault(mob.getUniqueId(), 0L) > now
                || now - plugin.mobs().lastMovedAt(mob) < rules.blockedSeconds() * 1000) return;
        strike(mob, target(window, category, resistance), walker.siegePower(), now, rules);
    }

    private String strike(Mob mob, Damage state, double power, long now, ApocalypseConfig.Siege rules) {
        return strike(mob, state, power, now, rules, (long) (rules.hitSeconds() * 1000));
    }

    private String strike(Mob mob, Damage state, double power, long now, ApocalypseConfig.Siege rules, long cooldownMs) {
        state.attackers.values().removeIf(at -> now - at > ATTACKER_MS);
        if (!state.attackers.containsKey(mob.getUniqueId()) && state.attackers.size() >= rules.maxAttackersPerBlock()) return "trop d'assaillants";
        state.attackers.put(mob.getUniqueId(), now);
        nextHit.put(mob.getUniqueId(), now + cooldownMs);
        hit(mob, state, power, now, rules);
        return null;
    }

    /** First non-passable block between the infected and its prey, at feet or head height, one step ahead. */
    private static Block obstacle(Mob mob, Location target) {
        Location from = mob.getLocation();
        Vector direction = target.toVector().subtract(from.toVector()).setY(0);
        if (direction.lengthSquared() < 0.04) return null;
        direction.normalize();
        // A door mounted on the far edge can block the path while the mob already occupies its cell.
        Block feet = from.getBlock();
        if (feet.getBlockData() instanceof Door door && !door.isOpen()
                && feet.rayTrace(from.clone().add(0, .5, 0), direction, 1, org.bukkit.FluidCollisionMode.NEVER) != null)
            return feet;
        for (double ahead : new double[] {0.7, 1.2}) {
            Location step = from.clone().add(direction.clone().multiply(ahead));
            if (!from.getWorld().isChunkLoaded(step.getBlockX() >> 4, step.getBlockZ() >> 4)) return null;
            for (double height : new double[] {0.2, 1.2}) {
                Block block = step.clone().add(0, height, 0).getBlock();
                if (!block.isPassable() && !block.isLiquid() && !block.equals(feet)) return block;
            }
        }
        return null;
    }

    private void hit(Mob mob, Damage state, double power, long now, ApocalypseConfig.Siege rules) {
        Block block = state.block;
        mob.swingMainHand();
        World world = block.getWorld();
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        InfectedAudio.ACTION.play(center, switch (state.category) {
            case "wood", "barricade" -> Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR;
            case "metal", "reinforced" -> Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR;
            case "glass" -> Sound.BLOCK_GLASS_HIT;
            default -> Sound.BLOCK_STONE_HIT;
        }, 1.0f, 0.8f + (float) Math.random() * 0.3f);
        world.spawnParticle(Particle.BLOCK, center, 6, 0.3, 0.3, 0.3, block.getBlockData());
        plugin.noise().emitInfected(center, plugin.settings().play().noise().siege());
        impact(List.of(state), power, now, rules);

        // Only a committed strike from an infected counts. Blasts and old scars do not open a siege.
        var claims = plugin.placed().claimsAt(center);
        if (claims.isEmpty()) return;
        var recipients = alerts.contact(claims, now, owner -> {
            var team = plugin.teams().teamOf(owner);
            return team == null ? Set.of() : team.members();
        });
        if (recipients.isEmpty()) return;
        var names = recipients.stream().map(plugin.teams()::knownName).filter(Objects::nonNull).toList();
        plugin.events().siege("Avant-poste assiégé · X " + block.getX() + " Z " + block.getZ(), recipients, names);
    }

    /** Only nearby, loaded façade blocks and registered barricades receive environmental damage. */
    public void blast(Location center, double radius) {
        blast(center, radius, null);
    }

    public void blast(Location center, double radius, Player source) {
        World world = center.getWorld();
        if (!enabled() || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(world) || radius <= 0) return;
        var rules = plugin.settings().play().siege();
        double range = Math.min(3.5, radius);
        int n = (int) Math.ceil(range);
        record Candidate(Block block, String category, double distance) {}
        List<Candidate> candidates = new ArrayList<>();
        for (int x = center.getBlockX() - n; x <= center.getBlockX() + n; x++) {
            for (int z = center.getBlockZ() - n; z <= center.getBlockZ() + n; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = Math.max(world.getMinHeight(), center.getBlockY() - n);
                     y <= Math.min(world.getMaxHeight() - 1, center.getBlockY() + n); y++) {
                    double distance = center.distanceSquared(new Location(world, x + .5, y + .5, z + .5));
                    if (distance > range * range) continue;
                    Block b = world.getBlockAt(x, y, z);
                    if (b.isEmpty() || b.isLiquid()) continue;
                    String category = category(b);
                    if (category != null && rules.resistance().containsKey(category) && persistent(b, category)
                            && !protectedBlock(b) && plugin.teams().mayAlterClaim(source, b))
                        candidates.add(new Candidate(b, category, distance));
                }
            }
        }
        var nearby = candidates.stream().sorted(Comparator.comparingDouble(Candidate::distance)).limit(MAX_BLAST_TARGETS)
                .map(c -> target(c.block(), c.category(), rules.resistance().get(c.category()))).toList();
        impact(nearby, BLAST_POINTS, plugin.clock().now(), rules);
    }

    /** Infected and blasts share the destruction budget. Commit the entire contact before altering the world. */
    private void impact(List<Damage> targets, double power, long now, ApocalypseConfig.Siege rules) {
        if (targets.isEmpty()) return;
        if (second != now / 1000) {
            second = now / 1000;
            brokenThisSecond = 0;
        }
        int remaining = rules.maxBlocksPerSecond() - brokenThisSecond;
        List<Store.SiegeDamage> changes = new ArrayList<>();
        double[] points = new double[targets.size()];
        for (int i = 0; i < targets.size(); i++) {
            Damage state = targets.get(i);
            points[i] = Math.min(state.resistance, state.points + power);
            if (points[i] >= state.resistance) {
                if (remaining > 0) remaining--;
                else points[i] = Math.nextDown(state.resistance);
            }
            if (state.persistent) changes.add(ledger.change(state.block, points[i], state.resistance));
        }
        ledger.save(changes);
        for (int i = 0; i < targets.size(); i++) {
            Damage state = targets.get(i);
            state.points = points[i];
            state.lastHit = now;
            if (state.points >= state.resistance) {
                brokenThisSecond++;
                destroy(state);
            } else show(state);
        }
    }

    /** Frozen identity for a single charge. A replacement, an opened door or a different owner cancels it. */
    public record Breach(Block block, String data, String upper, PlacedBlocks.Placed placed) {}

    /** The exceptional path through soil must never undermine a claim, a water channel or a ladder. */
    boolean canExcavate(Block b) {
        if (protectedBlock(b) || plugin.placed().get(b) != null || plugin.placed().unreadable(b)
                || !plugin.placed().claimsAt(b.getLocation()).isEmpty()) return false;
        for (var side : SIDES) {
            if (!b.getWorld().isChunkLoaded((b.getX() + side.getModX()) >> 4, (b.getZ() + side.getModZ()) >> 4))
                return false;
            Block next = b.getRelative(side);
            if (next.isLiquid() || next.getBlockData() instanceof org.bukkit.block.data.Waterlogged w && w.isWaterlogged())
                return false;
        }
        return true;
    }

    /** A sound is sufficient only for the blind hunter, and only for a block touching its path. */
    Breach resonantAt(Mob mob, Location goal, long now, boolean down) {
        if (goal == null || !enabled() || !plugin.scenario().isEnabled() || !plugin.clock().running()
                || goal.getWorld() != mob.getWorld() || !plugin.scenario().isScenarioWorld(mob.getWorld())
                || !mob.isValid() || mob.isDead() || !plugin.mobs().tracks(mob)
                || !ApocalypseConfig.RESONANT.equals(plugin.mobs().archetypeOf(mob)) || plugin.bags().isCarrier(mob)
                || plugin.threat().marching(mob) || plugin.throwables().stunned(mob)
                || nextHit.getOrDefault(mob.getUniqueId(), 0L) > now) return null;
        var hunter = plugin.settings().archetype(ApocalypseConfig.RESONANT);
        if (hunter == null || hunter.siegePower() <= 0) return null;
        if (down) {
            Block floor = MetroBreach.floor(plugin, mob, goal);
            if (floor == null || !plugin.settings().play().siege().resistance().containsKey("stone")) return null;
            return new Breach(floor, floor.getBlockData().getAsString(), null, null);
        }
        Block b = ResonantBreach.obstacle(mob, goal);
        if (b == null || protectedBlock(b) || plugin.placed().unreadable(b)) return null;
        String kind = category(b);
        if (kind == null || !plugin.settings().play().siege().resistance().containsKey(kind)) return null;
        var placed = plugin.placed().get(b);
        if (placed == null) {
            int x = b.getX(), y = b.getY(), z = b.getZ();
            if (plugin.scenario().generatedCity() && (Metro.inTunnel(x, y, z) || Metro.outdoorEntrance(x, y, z)
                    || CityLayout.of(b.getWorld()).inSewer(x, y, z))) return null;
            if (b.getBlockData() instanceof Door) {
                Breach door = closedDoor(b);
                if (door == null || plugin.placed().unreadable(door.block())
                        || plugin.placed().unreadable(door.block().getRelative(BlockFace.UP))) return null;
                return door;
            }
            Material type = b.getType();
            if (Tag.LOGS.isTagged(type) || !type.isOccluding() && !"glass".equals(kind)
                    && !Tag.BARS.isTagged(type) && !Tag.FENCES.isTagged(type) && !Tag.WALLS.isTagged(type)) return null;
        }
        return new Breach(b, b.getBlockData().getAsString(), null, placed);
    }

    boolean resonantHit(Mob mob, Location goal, Breach expected, long now, boolean down) {
        Block b = expected.block();
        var air = Material.AIR.createBlockData();
        if (!expected.equals(resonantAt(mob, goal, now, down))
                || !new EntityChangeBlockEvent(mob, b, air).callEvent()
                || expected.upper() != null && !new EntityChangeBlockEvent(mob, b.getRelative(BlockFace.UP), air).callEvent()
                || !expected.equals(resonantAt(mob, goal, now, down))) return false;
        var rules = plugin.settings().play().siege();
        String kind = down ? "stone" : category(b);
        Damage state = target(b, kind, rules.resistance().get(kind));
        // The entire pickaxe time has elapsed before this hit. The ordinary attacker and block budgets still apply.
        boolean broken = strike(mob, state, plugin.settings().archetype(ApocalypseConfig.RESONANT).siegePower(), now, rules, 0) == null
                && state.points >= state.resistance;
        if (down && broken && (b.getY() - Metro.FLOOR) % 3 == 2) {
            // Warn the platform below. These effects do not emit a new NoiseService signal.
            Location ceiling = new Location(b.getWorld(), b.getX() + .5, Metro.FLOOR + 4.85, b.getZ() + .5);
            b.getWorld().spawnParticle(Particle.FALLING_DUST, ceiling, 12, .3, .04, .3, 0, Material.STONE.createBlockData());
            InfectedAudio.ACTION.play(ceiling, Sound.BLOCK_DEEPSLATE_HIT, .8f, .55f);
        }
        return broken;
    }

    public Breach breachAt(Mob mob, Location goal, long now) {
        if (!enabled() || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(mob.getWorld())
                || goal == null || goal.getWorld() != mob.getWorld() || nextHit.getOrDefault(mob.getUniqueId(), 0L) > now)
            return null;
        var boss = plugin.settings().archetype("nemesis");
        if (boss == null || boss.siegePower() <= 0) return null;
        double distance = mob.getLocation().distanceSquared(goal);
        if (distance > MAX_TARGET_DISTANCE * MAX_TARGET_DISTANCE || distance < 1.2 * 1.2) return null;
        Block contact = obstacle(mob, goal);
        if (contact == null || protectedBlock(contact)) return null;
        String kind = category(contact);
        if (kind == null || !plugin.settings().play().siege().resistance().containsKey(kind)) return null;
        if ("barricade".equals(kind))
            return new Breach(contact, contact.getBlockData().getAsString(), null, plugin.placed().get(contact));
        return "wood".equals(kind) ? closedDoor(contact) : null;
    }

    private Breach closedDoor(Block contact) {
        if (!(contact.getBlockData() instanceof Door door) || door.isOpen()) return null;
        Block base = door.getHalf() == Bisected.Half.BOTTOM ? contact : contact.getRelative(BlockFace.DOWN);
        Block top = base.getRelative(BlockFace.UP);
        if (base.getType() != top.getType() || protectedBlock(base) || protectedBlock(top)
                || plugin.placed().get(base) != null || plugin.placed().get(top) != null
                || !(base.getBlockData() instanceof Door lower) || !(top.getBlockData() instanceof Door upper)
                || lower.getHalf() != Bisected.Half.BOTTOM || upper.getHalf() != Bisected.Half.TOP
                || lower.isOpen() || upper.isOpen()) return null;
        return new Breach(base, lower.getAsString(), upper.getAsString(), null);
    }

    /** Handles require direct contact with the leaf, not just the cell containing the door. */
    Breach handleAt(Mob mob, Location goal, long now) {
        if (!enabled() || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(mob.getWorld())
                || goal == null || goal.getWorld() != mob.getWorld() || !mob.isValid() || mob.isDead()
                || !plugin.mobs().tracks(mob) || plugin.bags().isCarrier(mob) || plugin.threat().marching(mob)
                || nextHit.getOrDefault(mob.getUniqueId(), 0L) > now
                || !plugin.settings().play().siege().resistance().containsKey("wood")) return null;
        Location from = mob.getLocation();
        if (from.distanceSquared(goal) > MAX_TARGET_DISTANCE * MAX_TARGET_DISTANCE
                || Math.abs(goal.getY() - from.getY()) > 2) return null;
        Block contact = obstacle(mob, goal);
        if (contact == null || !Tag.WOODEN_DOORS.isTagged(contact.getType())) return null;
        Breach door = closedDoor(contact);
        if (door == null) return null;
        Block base = door.block(), top = base.getRelative(BlockFace.UP);
        Door lower = (Door) base.getBlockData(), upper = (Door) top.getBlockData();
        if (lower.isPowered() || upper.isPowered() || lower.getFacing() != upper.getFacing()
                || lower.getHinge() != upper.getHinge() || !freeHandle(base) || !freeHandle(top)) return null;
        Vector direction = goal.toVector().subtract(from.toVector()).setY(0);
        return base.rayTrace(from.add(0, .8, 0), direction, Math.min(1.7, direction.length()),
                org.bukkit.FluidCollisionMode.NEVER) == null ? null : door;
    }

    private boolean freeHandle(Block block) {
        return !hasDamage(block) && !damage.containsKey(block) && !plugin.placed().unreadable(block)
                && plugin.placed().claimsAt(block.getLocation()).isEmpty();
    }

    boolean open(Mob mob, HuntMemory<Location> hunt, Breach expected, long now) {
        Block base = expected.block();
        if (!new EntityInteractEvent(mob, base).callEvent() || !hunt.confirmed(now)
                || !expected.equals(handleAt(mob, hunt.goal(now), now))) return false;
        Block top = base.getRelative(BlockFace.UP);
        Door lower = (Door) base.getBlockData(), upper = (Door) top.getBlockData();
        lower.setOpen(true);
        upper.setOpen(true);
        base.setBlockData(lower, false);
        top.setBlockData(upper, false);
        return true;
    }

    public boolean smash(Mob mob, Location goal, Breach expected, long now) {
        if (expected == null || !expected.equals(breachAt(mob, goal, now))) return false;
        var rules = plugin.settings().play().siege();
        String kind = expected.placed() == null ? "wood" : "barricade";
        Damage state = target(expected.block(), kind, rules.resistance().get(kind));
        return strike(mob, state, state.resistance, now, rules) == null && state.points >= state.resistance;
    }

    private void destroy(Damage state) {
        Block block = state.block;
        World world = block.getWorld();
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        damage.remove(block);
        hide(state);
        BlockData data = block.getBlockData();
        world.spawnParticle(Particle.BLOCK, center, 30, 0.35, 0.35, 0.35, data);
        world.playSound(center, switch (state.category) {
            case "wood", "barricade" -> Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR;
            case "glass" -> Sound.BLOCK_GLASS_BREAK;
            case "metal", "reinforced" -> Sound.BLOCK_ANVIL_LAND;
            default -> Sound.BLOCK_STONE_BREAK;
        }, 1.2f, 0.8f);
        if ("glass".equals(state.category)) plugin.noise().emitInfected(center, plugin.settings().play().noise().glass());
        if (data instanceof Door door) {
            Block other = block.getRelative(0, door.getHalf() == Bisected.Half.BOTTOM ? 1 : -1, 0);
            if (other.getType() == block.getType()) {
                plugin.placed().remove(other);
                other.setType(Material.AIR, false);
            }
            plugin.placed().remove(block);
            block.setType(Material.AIR, false);
        } else {
            plugin.placed().remove(block);
            block.setType(Material.AIR, true);
        }
        brokenSinceReport++;
    }

    // ------------------------------------------------------------------ rules

    /** Damage category of a block, or null when infected never attack it (natural ground, rock, furniture...). */
    String category(Block block) {
        if (block.getState(false) instanceof TileState) return null;
        PlacedBlocks.Placed placed = plugin.placed().get(block);
        if (placed != null) {
            return switch (placed.kind()) {
                case ItemRegistry.BARRICADE -> block.getType() == Material.DARK_OAK_FENCE ? "barricade" : null;
                case ItemRegistry.BARRICADE_REINFORCED -> block.getType() == Material.WAXED_WEATHERED_COPPER_GRATE ? "reinforced" : null;
                default -> null;
            };
        }
        return category(block.getType());
    }

    public static String category(Material type) {
        String name = type.name();
        if (name.contains("ORE") || name.startsWith("RAW_") || name.startsWith("INFESTED_")) return null;
        if (Tag.WOOL.isTagged(type) || Tag.LEAVES.isTagged(type) || type == Material.HAY_BLOCK || type == Material.DRIED_KELP_BLOCK)
            return "soft";
        if (name.contains("GLASS")) return "glass";
        if (name.contains("IRON") || name.contains("COPPER") || name.contains("CHAIN") || name.contains("ANVIL")) return "metal";
        if (Tag.PLANKS.isTagged(type) || Tag.LOGS.isTagged(type) || Tag.WOODEN_DOORS.isTagged(type) || Tag.WOODEN_TRAPDOORS.isTagged(type)
                || Tag.WOODEN_FENCES.isTagged(type) || Tag.FENCE_GATES.isTagged(type) || Tag.WOODEN_SLABS.isTagged(type)
                || Tag.WOODEN_STAIRS.isTagged(type) || type == Material.BOOKSHELF) return "wood";
        if (name.contains("BRICK") || name.contains("CONCRETE") && !name.endsWith("_POWDER") || name.contains("TERRACOTTA")
                || name.contains("COBBLESTONE") || name.startsWith("POLISHED_") || name.startsWith("SMOOTH_") || name.contains("QUARTZ")
                || name.startsWith("CUT_") || name.startsWith("CHISELED_") || name.contains("TILES") || name.endsWith("_WALL")
                || name.contains("PURPUR")) return "stone";
        return null;
    }

    /** World border and claimed bases whose members are all away from the scenario. */
    private boolean protectedBlock(Block block) {
        Location location = block.getLocation();
        if (!plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(block.getWorld())
                || !block.getWorld().getWorldBorder().isInside(location)
                || plugin.renovator().protectedArea(block.getWorld(), block.getX(), block.getZ())) return true;
        if (block.getBlockData() instanceof Stairs || block.getType().isOccluding() && supportsLadder(block)) return true;
        for (var claim : plugin.placed().claimsAt(location)) {
            if (!plugin.teams().anyPresent(claim.owner(), block.getWorld())) return true;
        }
        return false;
    }

    /** Preserve ladder backing. A missing neighbour is never a reason to force-load a chunk. */
    private static boolean supportsLadder(Block block) {
        for (var side : SIDES) {
            int x = block.getX() + side.getModX(), z = block.getZ() + side.getModZ();
            if (!block.getWorld().isChunkLoaded(x >> 4, z >> 4)) return true;
            if (block.getRelative(side).getBlockData() instanceof Ladder ladder && ladder.getFacing() == side) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ display, upkeep

    private void show(Damage state) {
        Location location = state.block.getLocation();
        float progress = state.progress();
        int source = sourceId(state.block);
        for (Player player : state.block.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(location) <= VIEW_DISTANCE * VIEW_DISTANCE)
                player.sendBlockDamage(location, Math.max(0.01f, progress), source);
        }
    }

    private void hide(Damage state) {
        Location location = state.block.getLocation();
        int source = sourceId(state.block);
        for (Player player : state.block.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(location) <= (VIEW_DISTANCE + 16) * (VIEW_DISTANCE + 16))
                player.sendBlockDamage(location, 0f, source);
        }
    }

    private static int sourceId(Block block) {
        return 0x5E000000 | (block.getX() * 31 * 31 + block.getY() * 31 + block.getZ()) & 0x00FFFFFF;
    }

    /** Refresh client crack overlays for surviving façades, expire only temporary damage. */
    public void tick() {
        long now = plugin.clock().now();
        boolean refresh = now >= nextRefresh;
        if (refresh) nextRefresh = now + 4_000;
        Iterator<Damage> states = damage.values().iterator();
        while (states.hasNext()) {
            Damage state = states.next();
            Block b = state.block;
            if (!b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) {
                states.remove();
            } else if ((!state.persistent && now - state.lastHit > FORGET_MS) || b.isEmpty() || !state.category.equals(category(b))) {
                states.remove();
                hide(state);
            } else if (refresh && state.persistent) show(state);
        }
        nextHit.values().removeIf(at -> at < now - 10_000);
        nextRepair.values().removeIf(at -> at < now);
        alerts.expire(now);
        if (now >= nextReport) {
            if (brokenSinceReport > 0)
                plugin.getLogger().info("Siège : " + brokenSinceReport + " bloc(s) détruit(s) depuis le dernier relevé.");
            brokenSinceReport = 0;
            nextReport = now + 60_000;
        }
    }

    public void clear() {
        for (Damage state : List.copyOf(damage.values())) hide(state);
        damage.clear();
        alerts.clear();
        nextHit.clear();
        nextRepair.clear();
        nextRefresh = 0;
    }

    // ------------------------------------------------------------------ repairs

    /** Manual repairs spend one held material. A hammer can patch the same block in a single pass. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRepair(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) return;
        if (event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();
        if (!plugin.sessions().isSurvivor(player) || clicked.getWorld() != player.getWorld() || !clicked.getLocation().isChunkLoaded()) return;
        Block key = clicked.getBlockData() instanceof Door door && door.getHalf() == Bisected.Half.TOP ? clicked.getRelative(0, -1, 0) : clicked;
        Damage state = damage.get(key);
        boolean hammer = plugin.items().is(event.getItem(), ItemRegistry.BUILD_HAMMER);
        if (state == null && !hammer) return;
        if (player.getGameMode() != GameMode.SURVIVAL || !plugin.sessions().canAssist(player)
                || !player.hasPermission("duckcat.apocalypse.play") || !plugin.teams().mayAlterClaim(player, key)
                || (clicked != key && !plugin.teams().mayAlterClaim(player, clicked)) || plugin.placed().unreadable(key)) return;
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hammer && (hand.getAmount() != 1 || !plugin.items().is(hand, ItemRegistry.BUILD_HAMMER))) return;
        if (state == null || state.points <= 0 || !state.category.equals(category(key))) {
            if (hammer) player.sendActionBar(Component.text("Aucune fissure ici · repose les blocs détruits.", NamedTextColor.GRAY));
            return;
        }
        MaterialCost cost = MaterialCost.of(state.category);
        if (cost == null || protectedBlock(key)) return;
        if (!hammer && !cost.matches(hand, plugin.items())) {
            if (hand.isEmpty()) player.sendActionBar(Component.text("Fissure · " + cost.needed(state.points)
                    + " × " + cost.label + " · clic droit à la main ou au marteau", NamedTextColor.GRAY));
            return;
        }
        event.setCancelled(true);
        long now = plugin.clock().now();
        if (nextRepair.getOrDefault(player.getUniqueId(), 0L) > now) return;
        int needed = cost.needed(state.points);
        ItemStack[] supplies = hammer ? player.getInventory().getStorageContents() : null;
        int used = hammer ? cost.take(supplies, needed, plugin.items()) : 1;
        if (used == 0) {
            player.sendActionBar(Component.text("Il manque " + needed + " × " + cost.label, NamedTextColor.YELLOW));
            return;
        }
        try {
            repair(state, used * cost.points);
        } catch (PersistenceException e) {
            plugin.getLogger().warning("Réparation non enregistrée · " + e.getMessage());
            player.sendActionBar(Component.text("Sauvegarde indisponible · matériaux conservés.", NamedTextColor.RED));
            return;
        }
        nextRepair.put(player.getUniqueId(), now + 1000);
        if (hammer) player.getInventory().setStorageContents(supplies);
        else hand.setAmount(hand.getAmount() - 1);
        Location center = key.getLocation().add(0.5, 0.5, 0.5);
        key.getWorld().playSound(center, "metal".equals(state.category) || "reinforced".equals(state.category)
                ? Sound.BLOCK_ANVIL_USE : Sound.BLOCK_WOOD_PLACE, 0.8f, 1.2f);
        plugin.noise().emit(center, plugin.settings().play().noise().crafting(), player, PersonalNoise.Kind.CRAFT);
        int percent = (int) Math.round(100 * (1 - state.points / state.resistance));
        String report = "Bloc consolidé · " + percent + " %";
        if (hammer) report += " · −" + used + " × " + cost.label + (used < needed ? " · manque " + (needed - used) : "");
        player.sendActionBar(Component.text(report, hammer && used < needed ? NamedTextColor.YELLOW : NamedTextColor.GREEN));
    }

    private void repair(Damage state, double restore) {
        double left = Math.max(0, state.points - restore);
        if (state.persistent) {
            if (left == 0) ledger.repaired(state.block);
            else ledger.save(List.of(ledger.change(state.block, left, state.resistance)));
        }
        state.points = left;
        if (left == 0) {
            damage.remove(state.block);
            hide(state);
        } else {
            show(state);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Damage state = damage.remove(block);
        if (state == null) return;
        if (state.persistent) ledger.save(List.of(ledger.change(block, state.resistance, state.resistance)));
        hide(state);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRebuild(BlockPlaceEvent event) {
        if (event.canBuild()) rebuilt(event.getBlockPlaced());
    }

    private void rebuilt(Block block) {
        if (!hasDamage(block) || block.isPassable() || block.isLiquid()) return;
        ledger.repaired(block);
        Damage state = damage.remove(block);
        if (state != null) hide(state);
    }

    enum MaterialCost {
        WOOD(12, "planches"), GLASS(12, "verre"), METAL(60, "ferraille"), STONE(30, "pierres ou briques");

        final int points;
        final String label;

        MaterialCost(int points, String label) {
            this.points = points;
            this.label = label;
        }

        static MaterialCost of(String category) {
            return switch (category) {
                case "wood", "barricade", "soft" -> WOOD;
                case "metal", "reinforced" -> METAL;
                case "glass" -> GLASS;
                case "stone" -> STONE;
                default -> null;
            };
        }

        int needed(double damage) {
            return (int) Math.ceil(damage / points);
        }

        boolean matches(ItemStack stack, ItemRegistry items) {
            if (stack == null || stack.isEmpty()) return false;
            if (this == METAL) return items.is(stack, "scrap");
            if (items.isScenarioItem(stack)) return false;
            Material type = stack.getType();
            return switch (this) {
                case WOOD -> Tag.PLANKS.isTagged(type);
                case GLASS -> type.isBlock() && type.name().contains("GLASS");
                case STONE -> type == Material.COBBLESTONE || type == Material.BRICKS;
                default -> false;
            };
        }

        /** Stage a deduction without mutating live stacks before the siege transaction succeeds.
         * Prefer cobblestone to bricks and panes to glass blocks. Named blocks stay available for manual use. */
        int take(ItemStack[] storage, int needed, ItemRegistry items) {
            int left = needed;
            int passes = this == STONE || this == GLASS ? 2 : 1;
            for (int pass = 0; pass < passes && left > 0; pass++) {
                for (int i = 0; i < storage.length && left > 0; i++) {
                    ItemStack stack = storage[i];
                    if (!matches(stack, items) || (this != METAL && stack.hasItemMeta())) continue;
                    boolean reserve = this == STONE && stack.getType() == Material.BRICKS
                            || this == GLASS && !stack.getType().name().endsWith("GLASS_PANE");
                    if (reserve != (pass == 1)) continue;
                    int count = Math.min(left, stack.getAmount());
                    storage[i] = count == stack.getAmount() ? null : stack.asQuantity(stack.getAmount() - count);
                    left -= count;
                }
            }
            return needed - left;
        }
    }

    /** Empty-world trial. Never alter the real scenario clock or a survivor's buildings. */
    public String trialResonant(Block foot) {
        World world = foot.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test de brèche réservé à une ville vide");
        Block chest = foot.getRelative(BlockFace.UP);
        Block head = chest.getRelative(BlockFace.UP);
        Block claim = foot.getRelative(BlockFace.EAST);
        List<Block> blocks = List.of(foot, chest, head, claim);
        for (Block b : blocks) {
            if (!b.getLocation().isChunkLoaded() || !b.isEmpty() || damage.containsKey(b) || hasDamage(b)
                    || plugin.placed().get(b) != null || plugin.placed().unreadable(b) || protectedBlock(b))
                throw new IllegalStateException("passage de test occupé ou protégé");
        }
        ResonantBreach mining = new ResonantBreach(plugin);
        Location start = foot.getLocation().add(.5, 0, -.5);
        Location goal = start.clone().add(0, 0, 30);
        UUID owner = UUID.randomUUID();
        long now = plugin.clock().now() + 120_000;
        Mob mob = plugin.mobs().trialPedestrian(ApocalypseConfig.RESONANT, start);
        if (mob == null) throw new IllegalStateException("Résonant absent");
        try {
            mob.getAttribute(org.bukkit.attribute.Attribute.SCALE).setBaseValue(1.48);
            // This trial runs before Paper's first physics tick. Refresh the scaled hitbox synchronously.
            mob.setPose(org.bukkit.entity.Pose.SWIMMING);
            mob.setPose(org.bukkit.entity.Pose.STANDING);
            if (mob.getHeight() <= 2) throw new IllegalStateException("gabarit du Résonant absent");
            foot.setType(Material.STONE, false);
            if (mining.tick(mob, goal, now)) throw new IllegalStateException("roche naturelle attaquée");
            foot.setType(Material.BARREL, false);
            if (mining.tick(mob, goal, now)) throw new IllegalStateException("réserve attaquée");
            foot.setType(Material.STONE_BRICKS, false);
            if (!mining.tick(mob, goal, now) || mining.tick(mob, null, now + 500) || foot.isEmpty())
                throw new IllegalStateException("minage prolongé après le silence");
            mining.tick(mob, goal, now + 1000);
            plugin.placed().put(claim, new PlacedBlocks.Placed(ItemRegistry.BEACON, owner, 0));
            if (mining.tick(mob, goal, now + 1500) || foot.isEmpty())
                throw new IllegalStateException("revendication hors ligne ignorée à l’impact");
            plugin.placed().remove(claim);
            mining.tick(mob, goal, now + 2000);
            foot.setType(Material.OAK_PLANKS, false);
            mining.tick(mob, goal, now + 2500);
            if (foot.isEmpty() || mining.tick(mob, start.clone().add(0, 0, -5), now + 7000))
                throw new IllegalStateException("changement de bloc ou de direction ignoré");
            foot.setType(Material.STONE_BRICKS, false);
            chest.setType(Material.WAXED_WEATHERED_COPPER_GRATE, false);
            plugin.placed().put(chest, new PlacedBlocks.Placed(ItemRegistry.BARRICADE_REINFORCED, owner, 0));
            head.setType(Material.STONE_BRICKS, false);
            now += 10_000;
            if (!mining.tick(mob, goal, now) || !mining.tick(mob, goal, now + 250) || foot.isEmpty()
                    || !mining.tick(mob, goal, now + 500) || !foot.isEmpty() || chest.isEmpty())
                throw new IllegalStateException("cadence de la pioche en cuivre incorrecte");
            for (int step = 3; step <= 24 && !head.isEmpty(); step++) {
                if (!mining.tick(mob, goal, now + step * 250L))
                    throw new IllegalStateException("contact perdu à la hauteur " + mob.getHeight()
                            + " devant " + chest.getType() + " et " + head.getType());
            }
            if (!chest.isEmpty() || !head.isEmpty())
                throw new IllegalStateException("brèche incomplète devant " + chest.getType() + " et " + head.getType());
            if (!hasDamage(chest) || plugin.placed().get(chest) != null)
                throw new IllegalStateException("destruction de la barricade non enregistrée");
            if (mining.tick(mob, goal, now + 7500)) throw new IllegalStateException("minage prolongé dans le vide");
            return "Pioche en cuivre, trois hauteurs, barricade persistante, silence, protection et changement de piste";
        } finally {
            mining.clear();
            nextHit.remove(mob.getUniqueId());
            plugin.mobs().forget(mob.getUniqueId());
            mob.remove();
            for (Block b : blocks) {
                damage.remove(b);
                plugin.placed().remove(b);
                b.setType(Material.AIR, false);
                ledger.repaired(b);
            }
        }
    }

    /** Paper trial with the test boss centred on a sky platform. Advance only the local charge timer. */
    public String trial(Mob mob) {
        Block gate = mob.getLocation().getBlock().getRelative(BlockFace.SOUTH);
        Block top = gate.getRelative(BlockFace.UP);
        Block lintel = top.getRelative(BlockFace.UP);
        List<Block> blocks = List.of(gate, top, lintel);
        for (Block b : blocks) {
            if (!b.isEmpty() || hasDamage(b) || plugin.placed().get(b) != null || protectedBlock(b))
                throw new IllegalStateException("passage de test occupé ou protégé");
        }
        NemesisBreach charge = new NemesisBreach(plugin);
        UUID owner = UUID.randomUUID();
        Location goal = mob.getLocation().add(0, 0, 3);
        long start = plugin.clock().now() + 60_000;
        try {
            gate.setType(Material.DARK_OAK_FENCE, false);
            if (charge.tick(mob, goal, 0, start)) throw new IllegalStateException("clôture ordinaire attaquée");
            plugin.placed().put(gate, new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, 0));
            if (charge.tick(mob, goal, start, start) || !charge.tick(mob, goal, 0, start) || gate.isEmpty())
                throw new IllegalStateException("charge sans blocage ou sans préparation");
            if (charge.tick(mob, null, 0, start + 500)) throw new IllegalStateException("charge sans souvenir confirmé");
            if (!charge.tick(mob, goal, 0, start + 1000)) throw new IllegalStateException("seconde charge absente");
            gate.setType(Material.WAXED_WEATHERED_COPPER_GRATE, false);
            plugin.placed().put(gate, new PlacedBlocks.Placed(ItemRegistry.BARRICADE_REINFORCED, owner, 0));
            if (charge.tick(mob, goal, 0, start + 2000) || gate.isEmpty())
                throw new IllegalStateException("barricade renforcée détruite");
            gate.setType(Material.DARK_OAK_FENCE, false);
            plugin.placed().put(gate, new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, 0));
            if (!charge.tick(mob, goal, 0, start + 3000) || !charge.tick(mob, goal, 0, start + 3750) || gate.isEmpty()
                    || !charge.tick(mob, goal, 0, start + 4000) || !gate.isEmpty() || plugin.placed().get(gate) != null || !hasDamage(gate))
                throw new IllegalStateException("impact, PDC ou persistance de la barricade");
            Door door = (Door) Material.OAK_DOOR.createBlockData();
            door.setHalf(Bisected.Half.BOTTOM);
            gate.setBlockData(door, false);
            door.setHalf(Bisected.Half.TOP);
            top.setBlockData(door, false);
            lintel.setType(Material.STONE, false);
            rebuilt(gate);
            var scale = mob.getAttribute(org.bukkit.attribute.Attribute.SCALE);
            double standing = scale.getValue();
            if (!charge.tick(mob, goal, 0, start + 15_000) || !charge.tick(mob, goal, 0, start + 16_000)
                    || !gate.isEmpty() || !top.isEmpty() || lintel.isEmpty() || scale.getValue() >= standing)
                throw new IllegalStateException("porte basse ou passage de Némésis");
            charge.tick(mob, null, 0, start + 19_000);
            if (scale.getValue() != standing) throw new IllegalStateException("taille non rétablie après passage");
            return "charge interrompue, barricade légère, porte basse et taille rétablie";
        } finally {
            charge.clear();
            nextHit.remove(mob.getUniqueId());
            for (Block b : blocks) {
                damage.remove(b);
                plugin.placed().remove(b);
                b.setType(Material.AIR, false);
                ledger.repaired(b);
            }
        }
    }

    private void checkHammer() {
        ItemRegistry items = plugin.items();
        ItemStack hammer = items.create(ItemRegistry.BUILD_HAMMER, 1);
        ItemStack bricks = ItemStack.of(Material.BRICKS, 3);
        ItemStack named = ItemStack.of(Material.OAK_PLANKS);
        named.editMeta(meta -> meta.displayName(Component.text("Souvenir")));
        ItemStack[] supplies = {hammer, named, bricks, ItemStack.of(Material.COBBLESTONE),
                ItemStack.of(Material.GLASS), ItemStack.of(Material.WHITE_STAINED_GLASS_PANE),
                ItemStack.of(Material.IRON_NUGGET), ItemStack.of(Material.BIRCH_PLANKS), ItemStack.of(Material.OAK_PLANKS)};
        if (MaterialCost.METAL.take(supplies, 1, items) != 0)
            throw new IllegalStateException("fausse ferraille acceptée");
        if (MaterialCost.STONE.take(supplies, 2, items) != 2 || supplies[3] != null
                || supplies[2].getAmount() != 2 || bricks.getAmount() != 3)
            throw new IllegalStateException("priorité des pierres ou modification du stock avant validation");
        if (MaterialCost.GLASS.take(supplies, 1, items) != 1 || supplies[4] == null || supplies[5] != null)
            throw new IllegalStateException("priorité des vitres");
        if (MaterialCost.WOOD.take(supplies, 3, items) != 2 || supplies[7] != null || supplies[8] != null
                || supplies[1] != named || !items.is(supplies[0], ItemRegistry.BUILD_HAMMER))
            throw new IllegalStateException("réparation partielle ou conservation du marteau");
    }

    /** Paper self-test in the empty sky. Two barricades exercise real PDC, SQLite and block changes. */
    public String trial(Block block) {
        checkHammer();
        Block light = block.getRelative(1, 0, 0);
        for (Block b : List.of(block, light)) {
            if (!b.isEmpty() || hasDamage(b) || plugin.placed().get(b) != null || protectedBlock(b))
                throw new IllegalStateException("emplacement de test occupé ou protégé");
        }
        UUID owner = UUID.randomUUID();
        try {
            block.setType(Material.WAXED_WEATHERED_COPPER_GRATE, false);
            light.setType(Material.DARK_OAK_FENCE, false);
            plugin.placed().put(block, new PlacedBlocks.Placed(ItemRegistry.BARRICADE_REINFORCED, owner, 0));
            plugin.placed().put(light, new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, 0));
            blast(block.getLocation().add(.5, .5, .5), 1.1);
            load();
            Damage state = damage.get(block);
            if (state == null || state.points != BLAST_POINTS || !light.isEmpty() || plugin.placed().get(light) != null
                    || !hasDamage(light) || damage.containsKey(light)) throw new IllegalStateException("reprise du siège");
            var breaker = plugin.settings().archetype("breaker");
            Mob mob = plugin.mobs().spawn("breaker", Appearance.HEAVY_WORKER, block.getLocation().add(.5, 0, -.5));
            long hitAt = plugin.clock().now() + 60_000;
            var world = block.getWorld();
            Predicate<Position> here = p -> p.x == block.getX() && p.y == block.getY() && p.z == block.getZ();
            try {
                if (positions(world).stream().anyMatch(here)) throw new IllegalStateException("Fissure publiée comme siège actif");
                String refused = attemptAt(mob, breaker, block.getLocation().add(.5, 0, 3.5), 0, hitAt);
                if (refused != null) throw new IllegalStateException("Briseur bloqué : " + refused);
                if (positions(world, hitAt).stream().filter(here).noneMatch(p -> p.attackers == 1)
                        || positions(world, hitAt + ATTACKER_MS + 1).stream().anyMatch(here))
                    throw new IllegalStateException("Présence ou expiration du siège sur la carte");
            } finally {
                mob.remove();
                plugin.mobs().forget(mob.getUniqueId());
            }
            if (positions(world, hitAt).stream().anyMatch(here)) throw new IllegalStateException("Assaillant retiré encore publié");
            load();
            state = damage.get(block);
            double total = BLAST_POINTS + breaker.siegePower();
            if (state == null || state.points != total) throw new IllegalStateException("coup du Briseur perdu");
            MaterialCost cost = MaterialCost.of(state.category);
            if (cost != MaterialCost.METAL || !cost.matches(plugin.items().create("scrap", 1), plugin.items()))
                throw new IllegalStateException("mauvais matériau pour la barricade renforcée");
            repair(state, cost.points);
            load();
            state = damage.get(block);
            if (state == null || state.points != total - cost.points) throw new IllegalStateException("réparation partielle perdue");
            ItemStack[] supplies = {plugin.items().create("scrap", 3)};
            int used = cost.take(supplies, cost.needed(state.points), plugin.items());
            if (used != 1 || supplies[0].getAmount() != 2) throw new IllegalStateException("surcoût du marteau");
            repair(state, used * cost.points);
            light.setType(Material.DARK_OAK_FENCE, false);
            rebuilt(light);
            load();
            if (hasDamage(block) || hasDamage(light)) throw new IllegalStateException("réparation non enregistrée");
            plugin.placed().put(light, new PlacedBlocks.Placed(ItemRegistry.BARRICADE, owner, -1));
            Mob walker = plugin.mobs().spawnWalker(light.getLocation().add(.5, 0, -.5));
            try {
                rattle(walker, light, UUID.randomUUID(), hitAt);
                if (hasDamage(light)) throw new IllegalStateException("fenêtre étrangère touchée");
                rattle(walker, light, owner, hitAt);
                rattle(walker, light, owner, hitAt);
                if (!hasDamage(light) || damage.get(light).points != plugin.settings().archetype(ApocalypseConfig.WALKER).siegePower())
                    throw new IllegalStateException("contact avec la fenêtre ou cadence de siège incorrecte");
            } finally {
                nextHit.remove(walker.getUniqueId());
                plugin.mobs().forget(walker.getUniqueId());
                walker.remove();
            }
            return "Briseur, contact de l’Errant, siège actif sur la carte, fissures, brèche, relecture SQLite et réparations à la main et au marteau vérifiés";
        } finally {
            for (Block b : List.of(block, light)) {
                damage.remove(b);
                plugin.placed().remove(b);
                b.setType(Material.AIR, false);
                ledger.repaired(b);
            }
        }
    }
}
