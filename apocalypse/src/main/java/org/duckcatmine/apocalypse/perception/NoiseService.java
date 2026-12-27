package org.duckcatmine.apocalypse.perception;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Gate;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.mobs.ResonantHunter;
import org.duckcatmine.apocalypse.mobs.NemesisService;
import org.duckcatmine.apocalypse.perception.PersonalNoise.Kind;
import org.duckcatmine.apocalypse.survival.HandLight;

/**
 * Server-side noise events (spec §9): a noise draws nearby infected to where it happened, never to the player's current
 * position. Sneaking and darkness make a quiet survivor hard to spot from afar.
 */
public final class NoiseService implements Listener {
    private static final double DECOY_RADIUS = 96;
    public record NoiseZone(String id, int x, int y, int z, double radius, String kind, int count, long remainingMs) {}
    private enum Sound { STEP, NOISE, SHOT, VEHICLE, ALARM }

    private final DuckCatApocalypse plugin;
    private final PersonalNoise.Meter meter = new PersonalNoise.Meter();
    private final NoiseZones zones = new NoiseZones();
    private final NemesisTrail trail = new NemesisTrail();
    private final Map<UUID, Long> noisyUntil = new HashMap<>();
    private record Step(Location at, UUID mount) {}
    private final Map<UUID, Step> footsteps = new HashMap<>();
    private long emitted;

    public NoiseService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public long emitted() {
        return emitted;
    }

    /** A detached snapshot of player activity, without identities or references to live worlds. */
    public List<NoiseZone> zones(World world) {
        if (!plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(world)) return List.of();
        return zones.snapshot(world.getUID(), plugin.scenario().epoch(), plugin.clock().now());
    }

    /** A noise of the given reach at a place; {@code source} (optional) stays easy to spot for a few seconds. */
    public void emit(Location at, double radius, Player source) {
        emit(at, radius, source, Kind.ACTION);
    }

    public void emit(Location at, double radius, Player source, Kind kind) {
        emit(at, radius, source, Sound.NOISE, kind);
    }

    public PersonalNoise personal(Player player) {
        if (!plugin.clock().running() || !plugin.scenario().isEnabled()) return PersonalNoise.SILENT;
        return meter.read(Awareness.Source.of(plugin, player), plugin.clock().now());
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        meter.forget(event.getPlayer().getUniqueId());
    }

    public void shot(Location at, double radius, Player source) {
        // A successful shot breaks cover even with the noise radius configured to zero.
        if (source != null && plugin.scenario().isScenarioWorld(at.getWorld())) plugin.camouflage().shot(source);
        emit(at, radius, source, Sound.SHOT, Kind.SHOT);
    }

    public void vehicle(Location at, double radius, Player driver) {
        emit(at, radius, driver, Sound.VEHICLE, Kind.ENGINE);
    }

    public void horn(Location at, double radius, Player driver) {
        emit(at, radius, driver, Sound.VEHICLE, Kind.HORN);
    }

    /** One actual signal per train, with the same private readout for everyone sharing the ride. */
    public void metro(Location at, double radius, List<Player> riders) {
        emit(at, radius, riders.isEmpty() ? null : riders.getFirst(), Sound.VEHICLE, Kind.METRO);
        if (!plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(at.getWorld())) return;
        for (int i = 1; i < riders.size(); i++)
            meter.record(Awareness.Source.of(plugin, riders.get(i)), Kind.METRO, radius, plugin.clock().now());
    }

    public void alarm(Location at, double audibleRadius) {
        emit(at, audibleRadius, null, Sound.ALARM, Kind.ACTION);
    }

    /** A fixed hum is visible on the noise map. Only idle neighbours investigate it. */
    public void generator(Location at) {
        if (!plugin.clock().running() || !plugin.scenario().isEnabled() || !at.isWorldLoaded()
                || !plugin.scenario().isScenarioWorld(at.getWorld()) || !at.isChunkLoaded()) return;
        double radius = 24;
        emitted++;
        zones.add(at.getWorld().getUID(), plugin.scenario().epoch(), plugin.clock().now(),
                at.getBlockX(), at.getBlockY(), at.getBlockZ(), radius, false);
        plugin.resonant().hear(at, radius, null);
        plugin.mobs().hear(at, radius, false);
    }

    /** One pulse at the impact point. No player exposure, wave trigger or replayable trail. */
    public void decoy(Location at, long expiresAt) {
        long now = plugin.clock().now();
        if (expiresAt <= now || !plugin.clock().running() || !plugin.scenario().isEnabled()
                || !plugin.scenario().isScenarioWorld(at.getWorld())) return;
        emitted++;
        zones.add(at.getWorld().getUID(), plugin.scenario().epoch(), now, at.getBlockX(), at.getBlockY(),
                at.getBlockZ(), DECOY_RADIUS, false);
        // A marching walker must leave its rank before the shared hunt takes over.
        if (plugin.threat().migrating()) plugin.threat().hear(at, DECOY_RADIUS);
        plugin.resonant().hear(at, DECOY_RADIUS, null);
        plugin.mobs().decoy(at, DECOY_RADIUS, now, expiresAt);
    }

    /** Only the completed scream scares a horse, never the initial sighting or interrupted warm-up. */
    public void howl(Location at, double radius) {
        emitInfected(at, radius);
        plugin.horses().frighten(at, Math.min(20, radius));
    }

    public void explosion(Location at, Player source) {
        emit(at, plugin.settings().play().noise().explosion(), source, Kind.EXPLOSION);
        plugin.horses().frighten(at, 12);
    }

    /** Nearby individuals can investigate hooves. No motor signal, stealth penalty or migration alert. */
    public void hooves(Location at, double horizontalSquared, boolean grounded) {
        hooves(at, horizontalSquared, grounded, null);
    }

    private void hooves(Location at, double horizontalSquared, boolean grounded, Player rider) {
        double radius = Footsteps.hooves(horizontalSquared, grounded, plugin.settings().play().noise().walk());
        if (radius <= 0 || !plugin.clock().running() || !plugin.scenario().isEnabled()
                || !plugin.scenario().isScenarioWorld(at.getWorld())) return;
        emitted++;
        var origin = Awareness.Source.of(plugin, rider);
        plugin.resonant().hear(at, radius, origin);
        meter.record(origin, Kind.HOOVES, radius, plugin.clock().now());
        plugin.mobs().hear(at, radius, true, origin);
    }

    /** Called only when the hunter has lost sight. A trace is a snapshot, never a tracked player. */
    public boolean followNemesisTrail(Location here, HuntMemory<Location> hunt) {
        World world = here.getWorld();
        if (!plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(world)) return false;
        long now = plugin.clock().now();
        var trace = trail.newest(world.getUID(), plugin.scenario().epoch(), now, here.getX(), here.getY(), here.getZ());
        if (trace == null) return false;
        Location at = new Location(world, trace.x(), trace.y(), trace.z());
        return hunt.followTrace(at, trace.emittedAt(), trace.expiresAt(), now, trace.source());
    }

    private void emit(Location at, double radius, Player source, Sound sound, Kind kind) {
        if (!Double.isFinite(radius) || radius <= 0 || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(at.getWorld())) return;
        emitted++;
        long now = plugin.clock().now();
        boolean survivor = source != null && plugin.sessions().isSurvivor(source);
        boolean loud = radius >= plugin.settings().play().noise().gunshot() * 0.9;
        if (source != null) {
            if (sound != Sound.STEP) noisyUntil.put(source.getUniqueId(), now + 3000);
            if (survivor)
                zones.add(at.getWorld().getUID(), plugin.scenario().epoch(), now, at.getBlockX(), at.getBlockY(),
                        at.getBlockZ(), radius, sound == Sound.SHOT);
        }
        var origin = Awareness.Source.of(plugin, source);
        meter.record(origin, kind, radius, now);
        // Empty trains run continuously. They must not overwrite a survivor's echo or draw resting hunters to the tracks.
        if (sound == Sound.STEP) plugin.resonant().step(at, radius, origin);
        else if (kind != Kind.METRO || survivor) plugin.resonant().hear(at, radius, origin);
        boolean leavesTrace = switch (sound) {
            case SHOT, VEHICLE, ALARM -> source == null || survivor;
            case NOISE -> survivor && loud;
            case STEP -> false;
        };
        if (leavesTrace) {
            var boss = plugin.settings().archetype(NemesisService.NEMESIS);
            if (boss != null)
                trail.add(at.getWorld().getUID(), plugin.scenario().epoch(), now, (long) (boss.memorySeconds() * 1000),
                        at.getX(), at.getY(), at.getZ(), radius, origin);
        }
        // A column reacts to a fixed sound, not to the hidden survivor who made it.
        if (plugin.threat().migrating() && (source == null || plugin.threat().exposed(source)))
            plugin.threat().hear(at, radius);
        if (sound == Sound.ALARM) plugin.mobs().alarm(at, radius);
        else if (sound == Sound.VEHICLE) plugin.mobs().hearVehicle(at, radius, origin);
        else if (sound == Sound.STEP) plugin.mobs().hearStep(at, radius, origin);
        else plugin.mobs().hear(at, radius, true, origin);
        if (loud && sound != Sound.STEP) plugin.threat().loudNoise();
    }

    /** Infected sounds attract idle neighbours without extending their existing search forever. */
    public void emitInfected(Location at, double radius) {
        if (radius <= 0 || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(at.getWorld())) return;
        emitted++;
        plugin.mobs().hear(at, radius, false);
    }

    /** Apply to initial detection and active pursuit alike. A noise can turn the mob, never see behind it. */
    public boolean concealed(Player player, Mob mob) {
        if (!inView(mob, player) || plugin.camouflage().hides(player, mob)) return true;
        if (HandLight.level(player) > 0) return false;
        ApocalypseConfig.Perception perception = plugin.settings().play().perception();
        double distance = player.getLocation().distance(mob.getLocation());
        boolean riding = player.getVehicle() instanceof Horse horse && horse.isTamed();
        if (!riding && sneaking(player) && distance > perception.sneakDetection()) return true;
        if (!riding && player.isSprinting()) return false;
        Long noisy = noisyUntil.get(player.getUniqueId());
        if (noisy != null && noisy > plugin.clock().now()) return false;
        return distance > perception.darkDetection() && ambientDarkness(player);
    }

    private static boolean sneaking(Player player) {
        return player.isSneaking() || player.getCurrentInput().isSneak();
    }

    public boolean inShadow(Player player) {
        return HandLight.level(player) == 0 && ambientDarkness(player);
    }

    private boolean ambientDarkness(Player player) {
        // An eclipse hides the ambient light on this client while Paper keeps its original light levels.
        return plugin.threat().eclipseFor(player)
                || light(player.getLocation().getBlock()) <= plugin.settings().play().perception().darkLightLevel();
    }

    /** Infected see in a 130° cone ahead of them; behind them a silent survivor goes unnoticed. */
    public static boolean inView(Mob mob, Player player) {
        Location eye = mob.getEyeLocation();
        eye.setPitch(0);
        return inView(eye.getDirection(), player.getLocation().toVector().subtract(eye.toVector()).setY(0));
    }

    static boolean inView(Vector look, Vector to) {
        if (look.lengthSquared() < 1e-6 || to.lengthSquared() < 1e-6) return true;
        return look.dot(to) > Math.cos(Math.toRadians(65)) * Math.sqrt(look.lengthSquared() * to.lengthSquared());
    }

    /** Visible light: block light, or sky light dimmed at night (raw sky light does not change with the time of day). */
    public static int light(Block block) {
        int sky = block.getLightFromSky();
        if (!block.getWorld().isDayTime()) sky = Math.max(0, sky - 11);
        return Math.max(block.getLightFromBlocks(), sky);
    }

    /** What a regular step would sound like here if the survivor stood up. Never emits a sound. */
    public double stepReach(Player player) {
        return stepReach(player, player.isSprinting() && !sneaking(player) ? Footsteps.Sound.SPRINT : Footsteps.Sound.WALK);
    }

    public double resonantStepReach(Player player, double walk) {
        if (player.isInsideVehicle() || plugin.metro().aboard(player) || !player.isOnGround()) return 0;
        var feet = player.getLocation().getBlock();
        if (Footsteps.soft(feet.getRelative(org.bukkit.block.BlockFace.DOWN).getType(), feet.getType())
                && !player.isSprinting()) return 0;
        return ResonantHunter.stepReach(sneaking(player) ? 0 : walk);
    }

    public double stepReach(Player player, Footsteps.Sound sound) {
        if (player.isInsideVehicle() || plugin.metro().aboard(player) || !player.isOnGround()) return 0;
        return stepReach(player, sound, player.getLocation());
    }

    /** The GPS forecast and real steps use the same equipment and hearing rules. */
    private double stepReach(Player player, Footsteps.Sound sound, Location at) {
        // Sample just below the feet so half slabs, stairs and carpets work too.
        Material floor = at.clone().subtract(0, .01, 0).getBlock().getType();
        return stepReach(sound, player.getInventory().getBoots(), floor, at.getBlock().getType());
    }

    private double stepReach(Footsteps.Sound sound, ItemStack boots, Material floor, Material feet) {
        if (Tag.DAMPENS_VIBRATIONS.isTagged(floor) || Tag.WOOL_CARPETS.isTagged(floor)) return 0;
        var noise = plugin.settings().play().noise();
        double radius = sound.reach(plugin.items().is(boots, ItemRegistry.SILENT_BOOTS), noise.walk(), noise.sprint());
        return sound == Footsteps.Sound.WALK && Footsteps.soft(floor,feet) ? 0 : Footsteps.onSurface(radius, floor, feet);
    }

    public String verifySilentBoots() {
        var items = plugin.items();
        ItemStack pair = ItemStack.deserializeBytes(items.loot("apocalypse:silent_boots", 2).serializeAsBytes());
        var wearable = pair.getData(DataComponentTypes.EQUIPPABLE);
        if (!items.is(pair, ItemRegistry.SILENT_BOOTS) || pair.getAmount() != 1 || pair.getMaxStackSize() != 1
                || pair.getType() != Material.LEATHER_BOOTS || !pair.hasData(DataComponentTypes.DYED_COLOR)
                || wearable == null || wearable.slot() != EquipmentSlot.FEET)
            throw new IllegalStateException("Bottes silencieuses invalides après sauvegarde");
        ItemStack imitation = pair.clone();
        imitation.editPersistentDataContainer(data -> data.remove(plugin.keys().item));
        var noise = plugin.settings().play().noise();
        var walk = Footsteps.Sound.WALK;
        var sprint = Footsteps.Sound.SPRINT;
        if (stepReach(walk, pair, Material.STONE, Material.AIR) != 0
                || stepReach(sprint, pair, Material.STONE, Material.AIR) != noise.sprint()
                || stepReach(walk, imitation, Material.STONE, Material.AIR) != noise.walk()
                || stepReach(walk, items.create("speed_boots", 1), Material.STONE, Material.AIR) != noise.walk()
                || stepReach(walk, null, Material.STONE, Material.AIR) != noise.walk())
            throw new IllegalStateException("Portée des pas incorrecte selon l’équipement");
        if (stepReach(walk, null, Material.GRASS_BLOCK, Material.TALL_GRASS) != 0
                || stepReach(walk, imitation, Material.MOSS_BLOCK, Material.SHORT_GRASS) != 0
                || stepReach(walk, null, Material.SAND, Material.AIR) != 0
                || stepReach(walk, null, Material.RED_SAND, Material.AIR) != 0
                || stepReach(sprint, pair, Material.SAND, Material.AIR) != noise.sprint() / 2
                || stepReach(sprint, null, Material.WHITE_WOOL, Material.AIR) != 0
                || stepReach(walk, null, Material.WHITE_CARPET, Material.WHITE_CARPET) != 0)
            throw new IllegalStateException("Portée des pas incorrecte selon le sol");
        return "Bottes authentifiées, marche silencieuse et portée du sprint divisée par deux sur herbe et sable, laine silencieuse";
    }

    /** Once per second, compare ground positions. Camera rotation and a held sprint key are silent. */
    public void tick() {
        var world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled()) { footsteps.clear(); meter.clear(); return; }
        meter.expire(plugin.clock().now());
        var present = new java.util.HashSet<UUID>();
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().isSurvivor(player)) continue;
            present.add(player.getUniqueId());
            var vehicle = player.getVehicle();
            if (plugin.metro().aboard(player) || vehicle != null && !(vehicle instanceof Horse)) {
                footsteps.remove(player.getUniqueId());
                continue;
            }
            Location at = vehicle == null ? player.getLocation() : vehicle.getLocation();
            UUID mount = vehicle == null ? null : vehicle.getUniqueId();
            Step previous = footsteps.put(player.getUniqueId(), new Step(at, mount));
            if (previous == null || !previous.at().getWorld().equals(at.getWorld())
                    || !java.util.Objects.equals(previous.mount(), mount)) continue;
            double dx = at.getX() - previous.at().getX(), dz = at.getZ() - previous.at().getZ();
            if (vehicle instanceof Horse horse) {
                if (horse.isTamed() && plugin.threat().exposed(player)) hooves(at, dx*dx + dz*dz, horse.isOnGround(), player);
                continue;
            }
            Footsteps.Sound sound = Footsteps.sound(dx*dx+dz*dz, player.isOnGround(), sneaking(player), player.isSprinting(), player.isInsideVehicle());
            double radius = sound == Footsteps.Sound.NONE ? 0 : stepReach(player, sound, at);
            if (radius == 0 && Footsteps.quietStep(dx*dx+dz*dz, player.isOnGround())
                    && !Footsteps.soft(at.getBlock().getRelative(org.bukkit.block.BlockFace.DOWN).getType(),at.getBlock().getType())
                    && plugin.threat().exposed(player))
                plugin.resonant().step(at, 0, Awareness.Source.of(plugin, player));
            if (radius > 0) emit(at, radius, player, Sound.STEP,
                    sound == Footsteps.Sound.SPRINT ? Kind.SPRINT : Kind.WALK);
        }
        footsteps.keySet().retainAll(present);
        noisyUntil.values().removeIf(until -> until < plugin.clock().now());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Material type = event.getBlock().getType();
        boolean glass = type == Material.GLASS || type == Material.GLASS_PANE || Tag.IMPERMEABLE.isTagged(type) || type.name().endsWith("GLASS_PANE");
        emit(event.getBlock().getLocation(), glass ? plugin.settings().play().noise().glass() : plugin.settings().play().noise().blockBreak(),
                event.getPlayer(), glass ? Kind.GLASS : Kind.BREAK);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        emit(event.getBlock().getLocation(), plugin.settings().play().noise().blockPlace(), event.getPlayer(), Kind.PLACE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        explosion(event.getLocation(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        explosion(event.getBlock().getLocation(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && plugin.mobs().isScenarioMob(event.getEntity())
                && !plugin.turrets().isLaserHit(event))
            emit(event.getEntity().getLocation(), plugin.settings().play().noise().melee(), player, Kind.MELEE);
    }

    // Paper emits one BLOCK_OPEN after a successful use, regardless of hand or door half.
    // The garage and secured doors use their own scripted sounds instead.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAction(GenericGameEvent event) {
        GameEvent action = event.getEvent();
        if (action != GameEvent.BLOCK_OPEN && action != GameEvent.EAT && action != GameEvent.DRINK) return;
        if (event.isAsynchronous()
                || !(event.getEntity() instanceof Player player) || !plugin.sessions().canAssist(player)
                || !plugin.scenario().isScenarioWorld(event.getWorld())) return;
        // Paper emits EAT/DRINK once on completion, including cake, potions and milk.
        // Do not also emit from hunger, hydration or inventory events.
        if (action != GameEvent.BLOCK_OPEN) {
            consumption(player.getLocation(), player, action);
            return;
        }
        Location at = event.getLocation();
        if (at.isChunkLoaded()) doorNoise(at, at.getBlock().getBlockData(), player);
    }

    public void sipTap(Block basin, Player player) {
        consumption(basin.getLocation().toCenterLocation(), player, GameEvent.DRINK);
    }

    private void consumption(Location at, Player player, GameEvent action) {
        if (action == GameEvent.EAT) emit(at, 6, player, Kind.EAT);
        else if (action == GameEvent.DRINK) emit(at, 4, player, Kind.DRINK);
    }

    private void doorNoise(Location at, BlockData data, Player player) {
        if (!(data instanceof Door || data instanceof TrapDoor || data instanceof Gate)) return;
        Location origin = at.toCenterLocation();
        if (data instanceof Door door && door.getHalf() == Bisected.Half.TOP) origin.subtract(0, 1, 0);
        emit(origin, 12, player, Kind.DOOR);
    }

    public void verifyConsumption(Location here, Mob listener) {
        Location meal = here.clone().add(5, 0, 0);
        Location sip = here.clone().subtract(3, 0, 0);
        long before = emitted;
        consumption(meal, null, GameEvent.EAT);
        if (!meal.equals(plugin.mobs().searchGoal(listener)))
            throw new IllegalStateException("repas ignoré à cinq blocs");
        consumption(sip, null, GameEvent.DRINK);
        consumption(meal, null, GameEvent.DRINK);
        if (emitted != before + 3 || !sip.equals(plugin.mobs().searchGoal(listener)))
            throw new IllegalStateException("portée ou nombre de bruits de boisson incorrect");
    }

    public void verifyDoorNoise(Location lower, Mob listener) {
        var door = (Door) Material.OAK_DOOR.createBlockData();
        door.setOpen(true);
        long before = emitted;
        doorNoise(lower, Material.CHEST.createBlockData(), null);
        if (emitted != before) throw new IllegalStateException("coffre confondu avec une porte");
        for (var half : Bisected.Half.values()) {
            door.setHalf(half);
            doorNoise(lower.clone().add(0, half == Bisected.Half.TOP ? 1 : 0, 0), door, null);
            Location goal = plugin.mobs().searchGoal(listener);
            if (emitted != ++before || goal == null || goal.distanceSquared(lower.toCenterLocation()) > .001)
                throw new IllegalStateException("bruit de porte mal localisé");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getHolder(false) instanceof BlockInventoryHolder holder && event.getPlayer() instanceof Player player
                && plugin.sessions().isSurvivor(player))
            emit(holder.getBlock().getLocation(), plugin.settings().play().noise().container(), player, Kind.CONTAINER);
    }
}
