package org.duckcatmine.apocalypse.fauna;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.Sector;

/**
 * Saddled horses left behind in the woods outside the city: ride them to go faster. A bite from an infected is fatal to
 * a horse after a short agony; it never turns.
 */
public final class HorseService implements Listener {
    public static final int WORLD_CAP = 16, NEAR_CAP = 2;
    static final long REAR_MS = 900, COOL_DOWN_MS = 6_000;
    private static final Horse.Color[] COLORS = Horse.Color.values();
    private static final Horse.Style[] STYLES = Horse.Style.values();
    private final DuckCatApocalypse plugin;
    private final NamespacedKey wild, terrain, startled;
    private final Random random = new Random();
    private final Map<UUID, Long> dying = new HashMap<>();
    private final Set<UUID> boosted = new HashSet<>();
    private final Map<UUID, Long> scares = new HashMap<>();
    private long seconds;

    public HorseService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        wild = new NamespacedKey(plugin, "wild_horse");
        terrain = new NamespacedKey(plugin, "horse_step");
        startled = new NamespacedKey(plugin, "horse_fright");
    }

    public boolean healthy(Entity entity) {
        return entity instanceof Horse horse && horse.isValid() && !horse.isDead() && !dying.containsKey(horse.getUniqueId());
    }

    /** A mounted horse can step over rubble. Preserve higher values and all unrelated modifiers. */
    private void boost(Horse horse) {
        var step = horse.getAttribute(Attribute.STEP_HEIGHT);
        if (step == null || step.getModifier(terrain) != null || step.getValue() >= 1.5) return;
        step.addTransientModifier(new AttributeModifier(terrain, 1.5 - step.getValue(), AttributeModifier.Operation.ADD_NUMBER));
        boosted.add(horse.getUniqueId());
    }

    private void unmount(Horse horse) {
        if (!boosted.remove(horse.getUniqueId())) return;
        var step = horse.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) step.removeModifier(terrain);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (event.getMount() instanceof Horse horse && horse.isTamed() && healthy(horse)
                && event.getEntity() instanceof Player rider && plugin.scenario().isEnabled()
                && plugin.scenario().isScenarioWorld(horse.getWorld()) && plugin.sessions().isSurvivor(rider)
                && !plugin.sessions().isTransitioning(rider) && !plugin.intro().playing(rider)) {
            boost(horse);
            plugin.saddlebags().claim(horse, rider);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (event.getDismounted() instanceof Horse horse) unmount(horse);
    }

    static boolean reacts(double distanceSquared, double radius, Long last, long now) {
        return Double.isFinite(radius) && radius > 0 && distanceSquared <= radius * radius
                && (last == null || now - last >= COOL_DOWN_MS);
    }

    /** A short rear with the rider still seated. Never affect protected players, the refuge or another world. */
    public void frighten(Location at, double radius) {
        World world = at.getWorld();
        if (world == null || !Double.isFinite(radius) || radius <= 0 || !plugin.clock().running()
                || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(world) || plugin.scenario().inRefuge(at)) return;
        long now = plugin.clock().now();
        for (Horse horse : world.getNearbyEntitiesByType(Horse.class, at, radius)) {
            if (!horse.isTamed() || !horse.isAdult() || !healthy(horse) || plugin.scenario().inRefuge(horse.getLocation())
                    || !reacts(at.distanceSquared(horse.getLocation()), radius, scares.get(horse.getUniqueId()), now)) continue;
            if (horse.getPassengers().stream().anyMatch(passenger -> passenger instanceof Player rider
                    && !plugin.threat().exposed(rider))) continue;
            scares.put(horse.getUniqueId(), now);
            horse.setRearing(true);
            var speed = horse.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null && speed.getModifier(startled) == null)
                speed.addTransientModifier(new AttributeModifier(startled, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            world.playSound(horse.getLocation(), Sound.ENTITY_HORSE_ANGRY, .65f, 1.15f);
        }
    }

    private void calm(Horse horse) {
        var speed = horse.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(startled) != null) {
            speed.removeModifier(startled);
            horse.setRearing(false);
        }
    }

    private void recover(long now) {
        scares.entrySet().removeIf(entry -> {
            if (!(plugin.getServer().getEntity(entry.getKey()) instanceof Horse horse)) return true;
            long elapsed = now - entry.getValue();
            if (elapsed >= REAR_MS) calm(horse);
            return elapsed >= COOL_DOWN_MS;
        });
    }

    /** The brief movement penalty must end promptly even just after the one-second herd tick. */
    public void tickFright() {
        if (scares.isEmpty()) return;
        if (plugin.scenario().isEnabled() && plugin.clock().running()) recover(plugin.clock().now());
        else stop();
    }

    @EventHandler
    public void onRemove(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof Horse horse) {
            unmount(horse);
            if (scares.remove(horse.getUniqueId()) != null) calm(horse);
        }
    }

    public void stop() {
        for (UUID id : Set.copyOf(boosted))
            if (plugin.getServer().getEntity(id) instanceof Horse horse) unmount(horse);
        boosted.clear();
        for (UUID id : scares.keySet())
            if (plugin.getServer().getEntity(id) instanceof Horse horse) calm(horse);
        scares.clear();
    }

    /** Isolated Paper fixture, using native attributes, a real horse and the same sensory paths as gameplay. */
    public String selfTest(Location base) {
        World world = base.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test de la monture réservé au scénario vide");
        Location at = base.clone().add(.5, 0, .5);
        Horse horse = world.spawn(at, Horse.class, h -> {
            h.setAdult();
            h.setPersistent(false);
            h.setTamed(true);
        });
        var observers = new java.util.ArrayList<org.bukkit.entity.Zombie>();
        try {
            var step = horse.getAttribute(Attribute.STEP_HEIGHT);
            var speed = horse.getAttribute(Attribute.MOVEMENT_SPEED);
            double height = step.getValue(), initialSpeed = speed.getValue();
            boost(horse);
            boost(horse);
            if (Math.abs(step.getValue() - Math.max(height, 1.5)) > .0001)
                throw new IllegalStateException("Pas de monture incorrect");
            unmount(horse);
            if (Math.abs(step.getValue() - height) > .0001) throw new IllegalStateException("Pas non restauré");
            for (int dy : new int[]{2, 4}) observers.add(plugin.mobs().spawnWalker(at.clone().add(0, dy, 0)));
            plugin.noise().hooves(at, 14 * 14, true);
            if (!at.equals(plugin.mobs().searchGoal(observers.getFirst())) || plugin.mobs().searchGoal(observers.getLast()) != null)
                throw new IllegalStateException("Portée des sabots incorrecte");
            plugin.noise().explosion(at.clone().add(0, 13, 0), null);
            if (horse.isRearing()) throw new IllegalStateException("Explosion distante entendue");
            plugin.noise().howl(at.clone().add(0, 19, 0), 32);
            if (!horse.isRearing() || speed.getValue() > .0001) throw new IllegalStateException("Cri sans cabrage");
            long first = scares.get(horse.getUniqueId());
            recover(first + REAR_MS);
            plugin.noise().explosion(at.clone().add(0, 8, 0), null);
            if (horse.isRearing() || Math.abs(speed.getValue() - initialSpeed) > .0001)
                throw new IllegalStateException("Cabrage répété ou vitesse non restaurée");
            recover(first + COOL_DOWN_MS);
            plugin.noise().explosion(at.clone().add(0, 8, 0), null);
            if (!horse.isRearing()) throw new IllegalStateException("Explosion proche ignorée");
            return "Pas de 1,5 bloc, sabots entendus à 2 blocs et ignorés à 4, cabrage au cri et à l’explosion, récupération";
        } finally {
            for (var walker : observers) if (walker != null) {
                plugin.mobs().forget(walker.getUniqueId());
                walker.remove();
            }
            horse.remove();
        }
    }

    /** Every second. */
    public void tick() {
        seconds++;
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            stop();
            return;
        }
        long now = plugin.clock().now();
        for (var entry : Map.copyOf(dying).entrySet()) {
            if (!(plugin.getServer().getEntity(entry.getKey()) instanceof Horse horse) || !horse.isValid()) { dying.remove(entry.getKey()); continue; }
            if (now < entry.getValue()) {
                horse.getWorld().spawnParticle(Particle.DUST, horse.getLocation().add(0, 1.4, 0), 4, .4, .3, .4,
                        new Particle.DustOptions(org.bukkit.Color.fromRGB(96, 120, 40), 1.2f));
                if (seconds % 3 == 0) horse.getWorld().playSound(horse.getLocation(), Sound.ENTITY_HORSE_HURT, 0.8f, 0.6f);
                continue;
            }
            dying.remove(entry.getKey());
            horse.eject();
            horse.getWorld().playSound(horse.getLocation(), Sound.ENTITY_HORSE_DEATH, 1f, 0.7f);
            horse.setHealth(0);
        }
        if (!plugin.settings().play().survival().horses() || seconds % 30 != 0) return;
        int total = (int) world.getEntitiesByClass(Horse.class).stream().filter(h -> h.getPersistentDataContainer().has(wild)).count();
        for (Player player : world.getPlayers()) {
            if (total >= WORLD_CAP) return;
            if (!plugin.sessions().isSurvivor(player) || player.isDead()) continue;
            Sector sector = plugin.director().sectorAt(player.getLocation());
            if (sector != Sector.COUNTRYSIDE && sector != Sector.OUTSKIRTS) continue;
            if (player.getLocation().getNearbyEntitiesByType(Horse.class, 96).size() >= NEAR_CAP) continue;
            total += herd(world, player.getLocation());
        }
    }

    private int herd(World world, Location around) {
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = 48 + random.nextDouble() * 40;
            int x = (int) Math.floor(around.getX() + Math.cos(angle) * distance), z = (int) Math.floor(around.getZ() + Math.sin(angle) * distance);
            if (plugin.director().sectorAt(new Location(world, x, around.getY(), z)) != Sector.COUNTRYSIDE) continue;
            Location spot = plugin.director().outdoorSpot(world, x, z);
            if (spot == null || !wooded(world, x, z)) continue;
            int count = 1 + random.nextInt(3);
            for (int n = 0; n < count; n++) spawn(spot.clone().add(random.nextInt(5) - 2, 0, random.nextInt(5) - 2));
            return count;
        }
        return 0;
    }

    private static boolean wooded(World world, int x, int z) {
        for (int dx = -8; dx <= 8; dx += 4)
            for (int dz = -8; dz <= 8; dz += 4) {
                if (!world.isChunkLoaded((x + dx) >> 4, (z + dz) >> 4)) continue;
                Material top = world.getHighestBlockAt(x + dx, z + dz, HeightMap.MOTION_BLOCKING).getType();
                if (Tag.LEAVES.isTagged(top) || Tag.LOGS.isTagged(top)) return true;
            }
        return false;
    }

    public Horse spawn(Location at) {
        Location spot = plugin.director().outdoorSpot(at.getWorld(), at.getBlockX(), at.getBlockZ());
        if (spot == null) spot = at;
        return spot.getWorld().spawn(spot, Horse.class, horse -> {
            horse.setColor(COLORS[random.nextInt(COLORS.length)]);
            horse.setStyle(STYLES[random.nextInt(STYLES.length)]);
            horse.setTamed(true);
            horse.setAdult();
            horse.getInventory().setSaddle(ItemStack.of(Material.SADDLE));
            horse.setPersistent(true);
            horse.setRemoveWhenFarAway(false);
            horse.getPersistentDataContainer().set(wild, PersistentDataType.BOOLEAN, true);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBite(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Horse horse) || !plugin.scenario().isScenarioWorld(horse.getWorld())) return;
        if (!plugin.mobs().isScenarioMob(event.getDamager()) || dying.containsKey(horse.getUniqueId())) return;
        if (random.nextDouble() >= plugin.settings().play().fauna().infectionChance()) return;
        dying.put(horse.getUniqueId(), plugin.clock().now() + 15_000 + random.nextInt(15_000));
        for (Entity rider : horse.getPassengers())
            if (rider instanceof Player player) player.sendActionBar(net.kyori.adventure.text.Component.text(
                    "Ton cheval a été mordu : il ne survivra pas longtemps.", net.kyori.adventure.text.format.NamedTextColor.RED));
    }
}
