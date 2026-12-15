package org.duckcatmine.apocalypse.radar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Cow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.survival.HandLight;

/** What one survivor personally saw. The HUD and handheld map share the same observation, never the admin feed. */
public final class Sightings implements Listener {
    public static final int RANGE = 48;
    static final long MEMORY_MS = 5_000;
    static final int CAPACITY = 32;
    private static final int NEAREST = 12;
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Memory> memories = new HashMap<>();

    public record Contact(String kind, double x, double y, double z, boolean visible) {}
    private record Seen(Contact contact, long at) {}
    private record Candidate(Mob mob, Location at, double squared) {}

    /** A run can change without leaving the world. A rebuilt city can reuse its name. */
    static final class Memory {
        private final UUID world;
        private final int epoch;
        private final String run;
        private final Map<UUID, Seen> positions = new LinkedHashMap<>();
        private long sample;
        private int cursor;

        Memory(UUID world, int epoch, String run) {
            this.world = world;
            this.epoch = epoch;
            this.run = run;
        }

        boolean matches(UUID world, int epoch, String run) {
            return this.world.equals(world) && this.epoch == epoch && this.run.equals(run);
        }

        void begin(long now) {
            sample = now;
            positions.values().removeIf(seen -> now - seen.at >= MEMORY_MS);
        }

        void see(UUID id, String kind, Location at) {
            positions.remove(id);
            if (positions.size() >= CAPACITY) positions.remove(positions.keySet().iterator().next());
            positions.put(id, new Seen(new Contact(kind, at.getX(), at.getY(), at.getZ(), true), sample));
        }

        List<Contact> snapshot(long now) {
            List<Contact> contacts = new ArrayList<>(positions.size());
            for (Seen seen : positions.values()) if (now - seen.at < MEMORY_MS) {
                Contact c = seen.contact;
                contacts.add(seen.at == sample ? c : new Contact(c.kind, c.x, c.y, c.z, false));
            }
            return List.copyOf(contacts);
        }

        // Always inspect the closest threats. Rotate the remaining budget so a blocked group cannot mask the rest.
        int nextOffset(int count) {
            if (count <= CAPACITY) return 0;
            int extra = count - NEAREST, offset = cursor % extra;
            cursor = (offset + CAPACITY - NEAREST) % extra;
            return offset;
        }
    }

    public Sightings(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Main thread, immediately before the radar's five-tick update. */
    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            clear();
            return;
        }
        long now = plugin.clock().now();
        int epoch = plugin.scenario().epoch();
        for (Player viewer : world.getPlayers()) {
            UUID id = viewer.getUniqueId();
            if (!plugin.sessions().canAssist(viewer)) {
                memories.remove(id);
                continue;
            }
            String run = plugin.sessions().runOf(viewer);
            Memory memory = memories.get(id);
            if (memory == null || !memory.matches(world.getUID(), epoch, run)) {
                memory = new Memory(world.getUID(), epoch, run);
                memories.put(id, memory);
            }
            scan(viewer, memory, now);
        }
    }

    public List<Contact> snapshot(Player viewer) {
        Memory memory = memories.get(viewer.getUniqueId());
        if (memory == null || !plugin.sessions().canAssist(viewer)
                || !memory.matches(viewer.getWorld().getUID(), plugin.scenario().epoch(), plugin.sessions().runOf(viewer)))
            return List.of();
        return memory.snapshot(plugin.clock().now());
    }

    @EventHandler public void quit(PlayerQuitEvent event) { memories.remove(event.getPlayer().getUniqueId()); }
    @EventHandler public void leave(PlayerChangedWorldEvent event) { memories.remove(event.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        if (event.getEntity() instanceof Player) memories.remove(id);
        else if (event.getEntity() instanceof Mob)
            for (Memory memory : memories.values()) memory.positions.remove(id);
    }
    public void clear() { memories.clear(); }

    private void scan(LivingEntity viewer, Memory memory, long now) {
        memory.begin(now);
        Location here = viewer.getLocation(), eye = viewer.getEyeLocation();
        Vector direction = eye.getDirection();
        List<Candidate> candidates = new ArrayList<>();
        for (Mob mob : here.getWorld().getNearbyEntitiesByType(Mob.class, here, RANGE)) {
            if (!mob.isValid() || mob.isDead() || !plugin.mobs().tracks(mob) || plugin.bags().isCarrier(mob)) continue;
            Location at = mob.getLocation();
            double squared = here.distanceSquared(at);
            if (squared > RANGE * RANGE || !inView(eye, direction, mob)) continue;
            candidates.add(new Candidate(mob, at, squared));
        }
        if (candidates.isEmpty()) return;
        candidates.sort(Comparator.comparingDouble(Candidate::squared));
        Vision vision = vision(viewer);
        int size = candidates.size(), offset = memory.nextOffset(size);
        for (int i = 0; i < Math.min(size, CAPACITY); i++) {
            int index = i < NEAREST ? i : NEAREST + (offset + i - NEAREST) % (size - NEAREST);
            Candidate c = candidates.get(index);
            if (!visible(viewer, c.mob, eye, direction, vision)) continue;
            String kind = plugin.mobs().archetypeOf(c.mob);
            if (kind != null) memory.see(c.mob.getUniqueId(), kind, c.at);
        }
    }

    private static boolean inView(Location eye, Vector direction, Mob mob) {
        return Heartbeat.inView(direction, mob.getEyeLocation().subtract(eye).toVector())
                || Heartbeat.inView(direction, torso(mob).subtract(eye).toVector());
    }

    private static Location torso(Mob mob) {
        return mob.getLocation().add(0, mob.getHeight() * .5, 0);
    }

    boolean visible(LivingEntity observer, Mob mob, Location eye, Vector direction) {
        return visible(observer, mob, eye, direction, vision(observer));
    }

    /** An invisible native host can carry a visible horror rig. A potion still conceals a Smiler. */
    private boolean visible(LivingEntity observer, Mob mob, Location eye, Vector direction, Vision vision) {
        if (observer instanceof Player player && (!player.canSee(mob) || !mob.isTrackedBy(player))
                || mob.hasPotionEffect(PotionEffectType.INVISIBILITY)
                || mob.isInvisible() && (!plugin.horrorModels().active(mob)
                        || observer instanceof Player viewer && !plugin.horrorModels().ready(viewer.getUniqueId()))
                || plugin.throwables().obscured(observer, mob)) return false;
        Location target = mob.getEyeLocation();
        if (!vision.lit(eye.distanceSquared(target), target)) return false;
        return clear(eye, direction, target) || clear(eye, direction, torso(mob));
    }

    private Vision vision(LivingEntity observer) {
        if (!(observer instanceof Player player)) return new Vision(false, false, false, false, 0);
        return new Vision(player.hasPotionEffect(PotionEffectType.BLINDNESS),
                player.hasPotionEffect(PotionEffectType.DARKNESS),
                plugin.threat().eclipse() && plugin.threat().exposed(player),
                player.hasPotionEffect(PotionEffectType.NIGHT_VISION), HandLight.level(player));
    }

    /** HandLight sends a personal night and fog to the client without changing server light or potion state. */
    record Vision(boolean blind, boolean dark, boolean eclipse, boolean nightVision, int heldLight) {
        int range(boolean illuminated) {
            if (blind || eclipse && heldLight == 0) return 5;
            if (illuminated || nightVision) return dark || eclipse ? 16 : RANGE;
            return Math.max(8, heldLight - 2);
        }

        boolean lit(double squared, Location target) {
            int minimum = range(false), maximum = range(true);
            if (squared <= minimum * minimum) return true;
            if (squared > maximum * maximum || !target.isChunkLoaded()) return false;
            Block block = target.getBlock();
            return (eclipse ? block.getLightFromBlocks() : block.getLightLevel()) > 0;
        }
    }

    private static boolean clear(Location eye, Vector direction, Location point) {
        Vector delta = point.toVector().subtract(eye.toVector());
        if (!Heartbeat.inView(direction, delta)) return false;
        if (delta.lengthSquared() < .0001) return true;
        World world = eye.getWorld();
        // Loaded endpoints do not imply loaded terrain between them. Also cover ray rounding at chunk edges.
        int x0 = (int) Math.floor(Math.min(eye.getX(), point.getX()) - .00001) >> 4;
        int x1 = (int) Math.floor(Math.max(eye.getX(), point.getX()) + .00001) >> 4;
        int z0 = (int) Math.floor(Math.min(eye.getZ(), point.getZ()) - .00001) >> 4;
        int z1 = (int) Math.floor(Math.max(eye.getZ(), point.getZ()) + .00001) >> 4;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
            if (!world.isChunkLoaded(x, z)) return false;
        double distance = delta.length();
        return world.rayTraceBlocks(eye, delta.normalize(), distance, FluidCollisionMode.NEVER, true, block -> {
            String material = block.getType().name();
            return !material.endsWith("GLASS") && !material.endsWith("GLASS_PANE");
        }) == null;
    }

    /** Exercise both visibility and the frozen position on the real Paper terrain in an empty test world. */
    public String selfTest(Location base) {
        World world = base.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test de repérage réservé à une ville vide");
        Location at = base.getBlock().getLocation().add(.5, 0, .5);
        int sign = Math.floorMod(at.getBlockX(), 16) < 8 ? 1 : -1;
        List<Block> wall = new ArrayList<>();
        for (int dy = 0; dy < 3; dy++) {
            Block block = at.getBlock().getRelative(3 * sign, dy, 0);
            if (block.getType() != Material.AIR) throw new IllegalStateException("Zone de test occupée");
            wall.add(block);
        }
        Cow observer = world.spawn(at, Cow.class, cow -> {
            cow.setAdult();
            cow.setAI(false);
            cow.setPersistent(false);
        });
        Mob walker = null;
        try {
            walker = plugin.mobs().spawn("walker", Appearance.CITIZEN, at.clone().add(6 * sign, 0, 0));
            if (walker == null) throw new IllegalStateException("Rôdeur de test absent");
            Memory memory = new Memory(world.getUID(), plugin.scenario().epoch(), "test");
            observer.setRotation(90 * sign, 0);
            scan(observer, memory, 0);
            if (!memory.positions.isEmpty()) throw new IllegalStateException("Repérage dans le dos");
            observer.setRotation(-90 * sign, 0);
            wall.forEach(b -> b.setType(Material.STONE, false));
            scan(observer, memory, 125);
            if (!memory.positions.isEmpty()) throw new IllegalStateException("Repérage à travers un mur");
            wall.forEach(b -> b.setType(Material.GLASS, false));
            scan(observer, memory, 250);
            if (memory.positions.size() != 1 || !memory.positions.containsKey(walker.getUniqueId()))
                throw new IllegalStateException("Rôdeur absent du radar derrière la vitre");
            Contact seen = memory.snapshot(250).getFirst();
            if (!seen.visible) throw new IllegalStateException("Repérage manquant derrière la vitre");
            wall.forEach(b -> b.setType(Material.STONE, false));
            if (!walker.teleport(at.clone().add(7 * sign, 0, 0))) throw new IllegalStateException("Déplacement du rôdeur refusé");
            scan(observer, memory, 500);
            Contact lost = memory.snapshot(500).getFirst();
            if (lost.visible || lost.x != seen.x) throw new IllegalStateException("Suivi du rôdeur caché");
            scan(observer, memory, 250 + MEMORY_MS);
            if (!memory.positions.isEmpty()) throw new IllegalStateException("Trace périmée conservée");
            return "Rôdeur détecté à travers la vitre, trace figée derrière le mur puis effacée après 5 s";
        } finally {
            if (walker != null) {
                plugin.mobs().forget(walker.getUniqueId());
                walker.remove();
            }
            observer.remove();
            wall.forEach(b -> b.setType(Material.AIR, false));
        }
    }
}
