package org.duckcatmine.apocalypse.mobs;

import com.destroystokyo.paper.entity.ai.VanillaGoal;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.duckcatmine.apocalypse.siege.DoorHandle;

/**
 * Registry and behaviours of the scenario's infected. Vanilla zombie behaviours that would break the rules are switched
 * off; special archetypes get telegraphed abilities with a recovery window (spec §8).
 */
public final class MobService {
    public static final int MAP_LIMIT = 512;
    public record MapPosition(String id, String type, int x, int y, int z) {}
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private enum Phase { IDLE, WIND_UP, ACTIVE, RECOVERY }

    private static final class Tracked {
        final String archetype;
        Phase phase = Phase.IDLE;
        long phaseUntil;
        long cooldownUntil;
        boolean interrupted;
        final HuntMemory<Location> hunt = new HuntMemory<>();
        DoorHandle handle;
        double costumeScale;
        UUID seenPlayer;
        long nextCall;
        boolean navigatingSearch;
        boolean sewerRunner;
        Location generatorGoal;
        long nextPath;
        long fleeUntil;
        long vehicleHeardUntil;
        long nextGrip;
        Location lastPosition;
        long lastMovedAt;
        InfectedVoice voice;

        Tracked(String archetype) {
            this.archetype = archetype;
        }
    }

    private final DuckCatApocalypse plugin;
    private final Class<? extends Zombie> frostbiteClass;
    private final Map<UUID, Tracked> tracked = new HashMap<>();
    private final Random random = new Random();
    private boolean slamming;

    public MobService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        // No linkage to a 26.4-only class, enum constant or effect on Paper 26.3.
        var type = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENTITY_TYPE).get(NamespacedKey.minecraft("frostbite"));
        var entityClass = type != null && type.isSpawnable() ? type.getEntityClass() : null;
        frostbiteClass = entityClass != null && Zombie.class.isAssignableFrom(entityClass)
                ? entityClass.asSubclass(Zombie.class) : null;
    }

    public boolean frostbiteAvailable() {
        return frostbiteClass != null;
    }

    boolean isFrostbite(Entity entity) {
        return frostbiteAvailable() && frostbiteClass.isInstance(entity) && isScenarioMob(entity);
    }

    public String archetypeOf(Entity entity) {
        return entity == null ? null : entity.getPersistentDataContainer().get(plugin.keys().archetype, PersistentDataType.STRING);
    }

    public String appearanceOf(Entity entity) {
        return entity == null ? null : entity.getPersistentDataContainer().get(plugin.keys().appearance, PersistentDataType.STRING);
    }

    public boolean isScenarioMob(Entity entity) {
        return archetypeOf(entity) != null;
    }

    /** True while an abomination slam is being applied: area damage, never a bite. */
    public boolean slamming() {
        return slamming;
    }

    public int count() {
        return tracked.size();
    }

    public Map<String, Integer> countByArchetype() {
        Map<String, Integer> counts = new HashMap<>();
        for (Tracked mob : tracked.values()) counts.merge(mob.archetype, 1, Integer::sum);
        return counts;
    }

    /** Main-thread snapshot of already tracked, loaded creatures. Never loads chunks or scans a world. */
    public List<MapPosition> mapPositions(World world, int limit) {
        int cap = Math.min(MAP_LIMIT, Math.max(0, limit));
        if (world == null || cap == 0) return List.of();
        List<MapPosition> points = new ArrayList<>();
        for (Map.Entry<UUID, Tracked> entry : tracked.entrySet()) {
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead() || !world.equals(living.getWorld())) continue;
            if (plugin.bags().isCarrier(living)) continue; // Tracked by bag id on the rescue layer.
            Location at = living.getLocation();
            points.add(new MapPosition(entry.getKey().toString(), entry.getValue().archetype, at.getBlockX(), at.getBlockY(), at.getBlockZ()));
            if (points.size() >= cap) break;
        }
        return points;
    }

    public Zombie spawn(String archetypeId, Appearance appearance, Location location) {
        return spawn(archetypeId, appearance, location, Wardrobe.entityClass(appearance), true);
    }

    Zombie spawnFrostbite(Appearance fallback, Location location) {
        return frostbiteClass == null ? spawn(ApocalypseConfig.WALKER, fallback, location)
                : spawn(ApocalypseConfig.WALKER, Appearance.CITIZEN, location, frostbiteClass, true);
    }

    /** Paper fixtures only. Native spawn randomization can give even a subsequently adult zombie a mount. */
    public Zombie trialPedestrian(String archetypeId, Location location) {
        return spawn(archetypeId, Appearance.CITIZEN, location, Wardrobe.entityClass(Appearance.CITIZEN), false);
    }

    private Zombie spawn(String archetypeId, Appearance appearance, Location location, Class<? extends Zombie> type,
                         boolean randomizeData) {
        ApocalypseConfig.Archetype archetype = plugin.settings().archetype(archetypeId);
        if (archetype == null) return null;
        Tracked state = new Tracked(archetype.id());
        // Adopted animals can share an archetype, but never this ability.
        if (DoorHandle.capable(archetype.id(), appearance)) state.handle = new DoorHandle();
        Zombie zombie = location.getWorld().spawn(location, type, CreatureSpawnEvent.SpawnReason.CUSTOM,
                randomizeData && !ApocalypseConfig.RESONANT.equals(archetype.id()),
                mob -> configure(mob, archetype, appearance, type == frostbiteClass, state));
        // Suppress vanilla groans and hit sounds before the first five-tick AI update.
        state.voice = new InfectedVoice(zombie, plugin.clock().now());
        tracked.put(zombie.getUniqueId(), state);
        if ("abomination".equals(archetype.id()))
            InfectedAudio.CRY.play(location, Sound.ENTITY_RAVAGER_ROAR, 1f, 0.5f);
        return zombie;
    }

    public Zombie spawnWalker(Location location) {
        return spawn(ApocalypseConfig.WALKER, Appearance.CITIZEN, location);
    }

    private void configure(Zombie zombie, ApocalypseConfig.Archetype archetype, Appearance appearance,
                           boolean frostbite, Tracked state) {
        // The native idle gaze seeks nearby players even without a target, defeating the rear blind spot.
        Bukkit.getMobGoals().removeGoal(zombie, VanillaGoal.LOOK_AT_PLAYER);
        zombie.setAdult();
        zombie.setShouldBurnInDay(false);
        zombie.setCanBreakDoors(false);
        zombie.setCanPickupItems(false);
        zombie.setPersistent(false);
        zombie.setRemoveWhenFarAway(false); // the bounded director owns despawning, including approaches at 150+ blocks
        EntityEquipment equipment = zombie.getEquipment();
        equipment.clear();
        for (EquipmentSlot slot : SLOTS) equipment.setDropChance(slot, 0f);
        double size = frostbite ? 1 : Wardrobe.dress(zombie, appearance, random);
        applyThreat(zombie, archetype, true);
        double variation = archetype.speedVariation() * (random.nextDouble() * 2 - 1);
        base(zombie, Attribute.MOVEMENT_SPEED, archetype.speed() + variation);
        base(zombie, Attribute.FOLLOW_RANGE, archetype.followRange());
        base(zombie, Attribute.SPAWN_REINFORCEMENTS, 0);
        base(zombie, Attribute.ARMOR, archetype.armor());
        base(zombie, Attribute.KNOCKBACK_RESISTANCE, archetype.knockbackResistance());
        state.costumeScale = "crawler".equals(archetype.id()) ? 1 : size;
        setScale(zombie, archetype.scale() * state.costumeScale, state.handle != null);
        HorrorService.fallback(zombie,archetype.id());
        NamedTextColor color = switch (archetype.id()) {
            case "abomination" -> NamedTextColor.DARK_RED;
            case "howler", "breaker" -> NamedTextColor.RED;
            case "runner", "pursuer", "jumper" -> NamedTextColor.GOLD;
            case "spitter","bloated" -> NamedTextColor.GREEN;
            default -> NamedTextColor.GRAY;
        };
        zombie.customName(frostbite ? Component.text("Marcheur givré", NamedTextColor.AQUA) : Component.text(archetype.name(), color));
        zombie.setCustomNameVisible(false);
        zombie.getPersistentDataContainer().set(plugin.keys().archetype, PersistentDataType.STRING, archetype.id());
        zombie.getPersistentDataContainer().set(plugin.keys().appearance, PersistentDataType.STRING, frostbite ? "frostbite" : appearance.id());
        if (ApocalypseConfig.RESONANT.equals(archetype.id())) ResonantHunter.configure(zombie);
    }

    // Cap the final adult height below the two-block lintel, including after live tuning.
    private static void setScale(Mob mob, double scale, boolean handlesDoors) {
        base(mob, Attribute.SCALE, Math.clamp(scale, .4, handlesDoors ? 1.02 : 2));
    }

    /** Exercise both server versions without forcing a cold snap or leaving entities in the city. */
    public String selfTestFrostbite(Location at) {
        if (!plugin.scenario().isScenarioWorld(at.getWorld()))
            throw new IllegalArgumentException("Test attendu dans une rue de Ground Zero.");
        int before = count();
        Zombie walker = spawnFrostbite(Appearance.CITIZEN, at);
        if (walker == null) throw new IllegalStateException("Marcheur indisponible");
        try {
            if (!walker.isValid() || !tracks(walker) || count() != before + 1
                    || !ApocalypseConfig.WALKER.equals(archetypeOf(walker)) || walker.isPersistent()
                    || tracked.get(walker.getUniqueId()).handle == null || walker.getHeight() >= 2
                    || walker.getCanPickupItems() || walker.canBreakDoors() || walker.getRemoveWhenFarAway()
                    || !walker.getEquipment().getItemInMainHand().isEmpty()
                    || walker.getAttribute(Attribute.SPAWN_REINFORCEMENTS).getBaseValue() != 0)
                throw new IllegalStateException("Règles du marcheur non respectées");
            boolean nativeType = isFrostbite(walker);
            if (Bukkit.getMinecraftVersion().startsWith("26.4") && !nativeType)
                throw new IllegalStateException("Variante Frostbite absente en 26.4");
            if (Bukkit.getMinecraftVersion().startsWith("26.3") && nativeType)
                throw new IllegalStateException("Variante Frostbite inattendue en 26.3");
            if (!nativeType) {
                if (!Appearance.CITIZEN.id().equals(appearanceOf(walker)) || walker.getType() != org.bukkit.entity.EntityType.ZOMBIE)
                    throw new IllegalStateException("Repli sur le marcheur ordinaire absent");
                return "Marcheur ordinaire, variante native indisponible";
            }
            if (!"frostbite".equals(appearanceOf(walker)) || !walker.getType().getKey().equals(NamespacedKey.minecraft("frostbite")))
                throw new IllegalStateException("Variante native incorrecte");
            // Neither stand-in is added to the world.
            Zombie converted = at.getWorld().createEntity(at, Zombie.class);
            if (new EntityTransformEvent(walker, List.of(converted), EntityTransformEvent.TransformReason.DROWNED).callEvent())
                throw new IllegalStateException("Transformation du marcheur givré autorisée");
            Snowball probe = at.getWorld().createEntity(at, Snowball.class);
            probe.setShooter(walker);
            if (new ProjectileLaunchEvent(probe).callEvent())
                throw new IllegalStateException("Projectile du marcheur givré autorisé");
            return "Frostbite natif, transformation et projectile bloqués";
        } finally {
            walker.remove();
            forget(walker.getUniqueId());
        }
    }

    private static void base(LivingEntity entity, Attribute attribute, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    static double remainingHealth(double current, double oldMax, double newMax) {
        return Math.clamp(current / oldMax, 0, 1) * newMax;
    }

    /** Always compute from the archetype, even on a previously scaled save. Paper may cap the effective maximum. */
    private void applyThreat(LivingEntity mob, ApocalypseConfig.Archetype type, boolean fresh) {
        AttributeInstance health = mob.getAttribute(Attribute.MAX_HEALTH);
        double target = plugin.threat().health(type.health());
        if (health != null && (fresh || health.getBaseValue() != target)) {
            double current = mob.getHealth(), previous = health.getValue();
            health.setBaseValue(target);
            mob.setHealth(fresh ? health.getValue() : remainingHealth(current, previous, health.getValue()));
        }
        base(mob, Attribute.ATTACK_DAMAGE, type.damage() * plugin.threat().damageMultiplier());
    }

    /** A wave changes only health and strength. Random speed, posture and attack state stay intact. */
    public void refreshThreat() {
        applySettings(null);
    }

    /** Live tuning preserves the creature's remaining health fraction and current combat state. */
    public void applySettings(ApocalypseConfig previous) {
        World world = plugin.scenario().world();
        if (world == null) return;
        for (var entry : tracked.entrySet()) {
            if (!(world.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isValid() || mob.isDead()) continue;
            var a = plugin.settings().archetype(entry.getValue().archetype);
            if (a == null) continue;
            applyThreat(mob, a, false);
            if (previous == null) continue;
            base(mob, Attribute.MOVEMENT_SPEED, entry.getValue().sewerRunner ? patrolSpeed(a.speed()) : a.speed());
            base(mob, Attribute.ARMOR, a.armor());
            base(mob, Attribute.KNOCKBACK_RESISTANCE, a.knockbackResistance());
            base(mob, Attribute.FOLLOW_RANGE, a.followRange());
            var old = previous.archetype(entry.getValue().archetype);
            // A capped height cannot be used to recover the original costume after a settings change.
            double costume = entry.getValue().costumeScale;
            if (costume == 0) costume = old == null ? 1 : mob.getAttribute(Attribute.SCALE).getBaseValue() / old.scale();
            setScale(mob, a.scale() * costume, entry.getValue().handle != null);
        }
    }

    /** Simulate a wounded creature from an older wave without moving the whole city to a test level. */
    public String verifyThreat(Location at) {
        if (!plugin.scenario().isScenarioWorld(at.getWorld()))
            throw new IllegalArgumentException("Test attendu dans une rue de Ground Zero.");
        Zombie walker = spawnWalker(at);
        if (walker == null) throw new IllegalStateException("Marcheur indisponible");
        try {
            var type = plugin.settings().archetype(ApocalypseConfig.WALKER);
            var hp = walker.getAttribute(Attribute.MAX_HEALTH);
            var attack = walker.getAttribute(Attribute.ATTACK_DAMAGE);
            double speed = walker.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();
            double expected = plugin.threat().health(type.health());
            double strength = type.damage() * plugin.threat().damageMultiplier();
            if (hp.getBaseValue() != expected || Math.abs(walker.getHealth() - hp.getValue()) > .001
                    || attack.getBaseValue() != strength) throw new IllegalStateException("Force initiale incorrecte");
            hp.setBaseValue(expected == 80 ? 40 : 80);
            walker.setHealth(hp.getValue() / 4);
            attack.setBaseValue(1);
            refreshThreat();
            refreshThreat();
            if (hp.getBaseValue() != expected || Math.abs(walker.getHealth() - hp.getValue() / 4) > .001
                    || attack.getBaseValue() != strength || walker.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue() != speed)
                throw new IllegalStateException("Blessure perdue ou puissance cumulée au changement de vague");
            return "Vie restante à 25 %, force ajustée une seule fois et vitesse individuelle conservée";
        } finally {
            walker.remove();
            forget(walker.getUniqueId());
        }
    }

    /** The wet tunnels favour fast patrols. Do not change unrelated runners or their recovery window. */
    static double patrolSpeed(double base) { return Math.min(.60, base * 1.8); }

    void sewerRunner(Mob mob) {
        Tracked state = tracked.get(mob.getUniqueId());
        if (state == null) return;
        state.sewerRunner = true;
        base(mob, Attribute.MOVEMENT_SPEED, patrolSpeed(plugin.settings().archetype(state.archetype).speed()));
    }

    public int countNear(Location center, double radius) {
        int count = 0;
        double squared = radius * radius;
        for (UUID id : tracked.keySet()) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null && entity.getWorld().equals(center.getWorld()) && entity.getLocation().distanceSquared(center) <= squared) count++;
        }
        return count;
    }

    public Iterable<UUID> trackedIds() {
        return Map.copyOf(tracked).keySet();
    }

    public void forget(UUID id) {
        Tracked state = tracked.remove(id);
        if (state != null && state.voice != null && state.voice.replacesNative()
                && Bukkit.getEntity(id) instanceof Mob mob && mob.isValid() && !mob.isDead()) mob.setSilent(false);
    }

    private void updateVoice(Mob mob, Tracked state, long now) {
        if (state.voice == null) state.voice = new InfectedVoice(mob, now);
        state.voice.tick(plugin, mob, state.archetype, now);
    }

    boolean voices(Entity entity) {
        Tracked state = tracked.get(entity.getUniqueId());
        return state != null && state.voice != null && state.voice.replacesNative();
    }

    public String selfTestVoice(Location at) {
        if (!plugin.scenario().isScenarioWorld(at.getWorld())) throw new IllegalArgumentException("Hors scénario");
        Zombie walker = spawnWalker(at);
        if (walker == null) throw new IllegalStateException("Marcheur indisponible");
        try {
            Tracked state = tracked.get(walker.getUniqueId());
            long now = plugin.clock().now();
            if (!voices(walker) || !walker.isSilent()) throw new IllegalStateException("Voix native audible à l’apparition");
            updateVoice(walker, state, now + 6000);
            if (!voices(walker) || !walker.isSilent() || walker.getAmbientSound() == null
                    || walker.getDeathSound() == null || walker.getHurtSound() == null)
                throw new IllegalStateException("Sons du marcheur indisponibles");
            Location origin = walker.getEyeLocation();
            var near = InfectedAudio.VOICE.mix(origin.clone().add(2, 0, 0), origin, 1);
            var far = InfectedAudio.VOICE.mix(origin.clone().add(0, 12, 0), origin, 1);
            if (near == null || near.volume() != 1 || far == null || far.volume() > .05f || !far.at().equals(origin)
                    || InfectedAudio.VOICE.mix(origin.clone().add(16, 0, 0), origin, 1) != null
                    || InfectedAudio.ACTION.mix(origin.clone().add(20, 0, 0), origin, 1) == null)
                throw new IllegalStateException("Atténuation des infectés incorrecte");
            forget(walker.getUniqueId());
            if (walker.isSilent()) throw new IllegalStateException("Voix native non restaurée");
            return "voix à 2 blocs, étage à 12 blocs, silence à 16 blocs et alerte à 20 blocs";
        } finally {
            forget(walker.getUniqueId());
            walker.remove();
        }
    }

    /** Retire cold walkers after the event without granting rewards. */
    public void sweep() {
        Iterator<UUID> ids = tracked.keySet().iterator();
        while (ids.hasNext()) {
            Entity entity = Bukkit.getEntity(ids.next());
            if (entity == null || !entity.isValid()) {
                ids.remove();
            } else if (isFrostbite(entity) && !plugin.cold().active()) {
                ids.remove();
                entity.remove();
            }
        }
    }

    /** Removes the spawned infected; contaminated animals of the world stay (they resume on the next start). */
    public void removeAll() {
        for (UUID id : trackedIds()) {
            Entity entity = Bukkit.getEntity(id);
            if (entity instanceof Zombie || plugin.fauna().spawnedByDirector(entity)) entity.remove();
        }
        tracked.clear();
    }

    // ------------------------------------------------------------------ behaviours (every 5 ticks)

    public void tick() {
        if (!plugin.clock().running()) return;
        long now = plugin.clock().now();
        for (Map.Entry<UUID, Tracked> entry : Map.copyOf(tracked).entrySet()) {
            if (!(Bukkit.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isValid()) continue;
            Tracked state = entry.getValue();
            ApocalypseConfig.Archetype archetype = plugin.settings().archetype(state.archetype);
            if (archetype == null) continue;
            if (ApocalypseConfig.RESONANT.equals(state.archetype)) {
                plugin.placed().stepOn(mob);
                continue;
            }
            if (state.sewerRunner && !SewerPatrols.inSewer(CityLayout.of(mob.getWorld()), mob.getLocation())) {
                state.sewerRunner = false;
                base(mob, Attribute.MOVEMENT_SPEED, archetype.speed());
                // Both modifiers are offsets from the old base. Preserve the current phase outside the tunnel.
                if (state.phase == Phase.ACTIVE)
                    speed(mob, plugin.keys().burst, archetype.ability("sprint-speed", .34));
                if (state.phase == Phase.RECOVERY)
                    speed(mob, plugin.keys().slowed, archetype.ability("recovery-speed", .12));
            }
            updateVoice(mob, state, now);
            if (plugin.throwables().stunned(mob)) {
                if (state.handle != null) state.handle.cancel();
                state.hunt.clear();
                state.navigatingSearch = false;
                state.fleeUntil = 0;
                if (mob.getTarget() != null) mob.setTarget(null);
                if (mob.getPathfinder().hasPath()) mob.getPathfinder().stopPathfinding();
                continue;
            }
            LivingEntity target = mob.getTarget();
            if (target != null && !(target instanceof Player) && obscured(mob, target)) loseTarget(mob);
            if (plugin.director().approaching(mob) || plugin.threat().marching(mob)
                    || NemesisService.NEMESIS.equals(state.archetype) || now < state.fleeUntil) {
                if (state.handle != null) state.handle.cancel();
                if (target instanceof Player && !canSee(mob, target)) loseTarget(mob);
                continue;
            }
            if (state.fleeUntil != 0) stopFleeing(mob, state);
            perceive(mob, state, archetype, now);
            Location remembered = state.hunt.goal(now);
            if (state.handle != null && state.handle.tick(plugin.siege(), mob, archetype, state.hunt, now)) {
                state.nextPath = 0;
            } else if (remembered != null && state.hunt.confirmed(now)) {
                plugin.siege().consider(mob, archetype, remembered, state.lastMovedAt, now);
            } else if (mob instanceof Zombie && mob.getTarget() == null && remembered == null) {
                LivingEntity prey = plugin.fauna().prey(mob);
                if (prey != null) mob.setTarget(prey);
            }
            plugin.placed().stepOn(mob);
            switch (state.archetype) {
                case "runner", "stalker" -> runner(mob, state, archetype, now);
                case "howler" -> howler(mob, state, archetype, now);
                case "abomination" -> abomination(mob, state, archetype, now);
                default -> {
                }
            }
        }
    }

    /** Registers an existing creature (an infected animal) under an archetype, with the same rules as spawned infected. */
    public void adopt(LivingEntity entity, String archetype) {
        if (entity instanceof Mob mob) Bukkit.getMobGoals().removeGoal(mob, VanillaGoal.LOOK_AT_PLAYER);
        var type = plugin.settings().archetype(archetype);
        if (type != null) applyThreat(entity, type, !isScenarioMob(entity));
        entity.getPersistentDataContainer().set(plugin.keys().archetype, PersistentDataType.STRING, archetype);
        Tracked state = new Tracked(archetype);
        Tracked previous = tracked.put(entity.getUniqueId(), state);
        if (previous != null) state.voice = previous.voice;
    }

    public boolean tracks(Entity entity) {
        return tracked.containsKey(entity.getUniqueId());
    }

    /** A disguise breaks pursuit immediately. Do not copy the hidden position or refresh the sighting deadline. */
    public void conceal(Player player) {
        for (UUID id : trackedIds()) {
            if (Bukkit.getEntity(id) instanceof Mob mob && mob.isValid() && !mob.isDead()
                    && mob.getWorld().equals(player.getWorld()) && mob.getTarget() instanceof Player target
                    && target.getUniqueId().equals(player.getUniqueId()) && plugin.camouflage().hides(player, mob))
                loseTarget(mob);
        }
    }

    private static void loseTarget(Mob mob) {
        mob.setTarget(null);
        mob.getPathfinder().stopPathfinding();
    }

    /** Smoke affects all targets. The view cone, posture, camouflage and light apply to survivors. */
    boolean obscured(Mob observer, LivingEntity target) {
        return ApocalypseConfig.RESONANT.equals(archetypeOf(observer))
                || target instanceof Player player && plugin.noise().concealed(player, observer)
                || plugin.throwables().obscured(observer, target);
    }

    /** Apply the same optical obstruction to native targets and scripted attacks, including their wind-up. */
    public boolean canSee(Mob observer, LivingEntity target) {
        return !distracted(observer) && !obscured(observer, target) && observer.hasLineOfSight(target);
    }

    boolean distracted(Entity entity) {
        Tracked state = tracked.get(entity.getUniqueId());
        return state != null && (state.hunt.diverted(plugin.clock().now()) || plugin.throwables().stunned(entity));
    }

    public boolean repelled(Entity entity) {
        Tracked state = tracked.get(entity.getUniqueId());
        return state != null && plugin.clock().now() < state.fleeUntil;
    }

    /** A direct beam interrupts the stalker's dash and breaks contact, including native targeting. */
    public void repel(Mob mob, Location source) {
        Tracked state = tracked.get(mob.getUniqueId());
        if (state == null || !("stalker".equals(state.archetype) || NemesisService.SMILER.equals(state.archetype)
                || "crawler".equals(state.archetype) && plugin.scenario().generatedCity() && IndoorSpawns.inTunnel(mob.getLocation()))
                || plugin.throwables().stunned(mob)
                || !mob.getWorld().equals(source.getWorld()) || !plugin.scenario().isScenarioWorld(mob.getWorld())
                || plugin.director().approaching(mob)) return;
        long now = plugin.clock().now();
        boolean start = now >= state.fleeUntil;
        state.fleeUntil = now + 750;
        Location here = mob.getLocation();
        if (start) {
            state.hunt.clear();
            state.seenPlayer = null;
            state.navigatingSearch = false;
            state.phase = Phase.IDLE;
            clearSpeed(mob, plugin.keys().burst);
            clearSpeed(mob, plugin.keys().slowed);
            mob.setTarget(null);
            mob.getPathfinder().stopPathfinding();
            here.getWorld().spawnParticle(Particle.SMOKE, mob.getEyeLocation(), 6, .2, .15, .2, .02);
        } else if (now < state.nextPath) return;
        state.nextPath = now + 1000;
        Vector away = here.toVector().subtract(source.toVector()).setY(0);
        if (away.lengthSquared() < .001) away = mob.getLocation().getDirection().setY(0).multiply(-1);
        if (away.lengthSquared() < .001) return;
        away.normalize();
        if (start && safeRetreat(here.clone().add(away))) {
            mob.setVelocity(away.clone().multiply(.32).setY(mob.getVelocity().getY()));
        }
        // A wall behind the infected may leave a way out to one side.
        for (double turn : new double[]{0, 1, -1}) {
            Location goal = here.clone().add(away.clone().rotateAroundY(turn).multiply(6));
            if (!safeRetreat(goal)) continue;
            var path = mob.getPathfinder().findPath(goal);
            if (path == null || path.getFinalPoint() == null || path.getFinalPoint().distanceSquared(source) <= here.distanceSquared(source)
                    || !path.getPoints().stream().allMatch(this::safeRetreat)) continue;
            if (mob.getPathfinder().moveTo(path, 1.25)) return;
        }
    }

    private boolean safeRetreat(Location at) {
        return at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && at.getWorld().getWorldBorder().isInside(at);
    }

    private void stopFleeing(Mob mob, Tracked state) {
        state.fleeUntil = 0;
        state.nextPath = 0;
        mob.getPathfinder().stopPathfinding();
    }

    public void endEclipse() {
        tracked.forEach((id, state) -> {
            if (state.fleeUntil != 0 && Bukkit.getEntity(id) instanceof Mob mob) stopFleeing(mob, state);
        });
    }

    /** Sends an infected towards a place (a horde walking to where a survivor was), without tracking them afterwards. */
    public void send(Entity entity, Location goal, long durationMs) {
        Tracked state = tracked.get(entity.getUniqueId());
        if (state == null || ApocalypseConfig.RESONANT.equals(state.archetype) || distracted(entity)) return;
        state.hunt.investigate(goal.clone(), plugin.clock().now(), Math.min(durationMs, searchMs()), false);
        state.nextPath = 0;
    }

    boolean availableWalker(Mob mob, long now) {
        Tracked state = tracked.get(mob.getUniqueId());
        return state != null && ApocalypseConfig.WALKER.equals(state.archetype) && mob.isValid() && !mob.isDead()
                && mob.getTarget() == null && !state.hunt.confirmed(now) && !distracted(mob)
                && (state.generatorGoal == null || state.generatorGoal != state.hunt.goal(now))
                && !plugin.bags().isCarrier(mob) && !plugin.director().approaching(mob) && !plugin.threat().marching(mob);
    }

    /** The actual doorstep is a sound lead, never visual evidence of a hidden player. */
    void approachGenerator(Mob mob, Location doorstep, long now, long duration) {
        Tracked state = tracked.get(mob.getUniqueId());
        state.generatorGoal = doorstep;
        state.hunt.investigate(doorstep, now, duration, true);
        state.nextPath = 0;
    }

    boolean followingGenerator(Mob mob, Location doorstep, long now) {
        Tracked state = tracked.get(mob.getUniqueId());
        // Identity deliberately distinguishes a new sighting or sound at the same coordinates.
        return state != null && state.generatorGoal == doorstep && state.hunt.goal(now) == doorstep
                && mob.getTarget() == null && !distracted(mob);
    }

    void leaveGenerator(Mob mob, Location doorstep) {
        Tracked state = tracked.get(mob.getUniqueId());
        if (state == null || state.generatorGoal != doorstep) return;
        state.generatorGoal = null;
        if (state.hunt.goal(plugin.clock().now()) == doorstep) {
            state.hunt.clear();
            state.navigatingSearch = false;
            if (mob.getTarget() == null) mob.getPathfinder().stopPathfinding();
        }
    }

    private long searchMs() { return (long) (plugin.settings().play().perception().investigateSeconds() * 1000); }

    private long contactMs(Tracked state) {
        var type = plugin.settings().archetype(state.archetype);
        return type == null ? searchMs() : Math.min(searchMs(), (long) (type.memorySeconds() * 1000));
    }

    /** Footsteps and fleeting sightings use species memory. A stronger lead can start a full investigation. */
    public void hearStep(Location at, double radius, Awareness.Source source) {
        signal(at, radius, Signal.STEP, null, source);
    }

    /** A sound supplies its position, never the hidden survivor's current position. */
    public void hear(Location at, double radius, boolean refreshActive) {
        hear(at, radius, refreshActive, null);
    }

    public void hear(Location at, double radius, boolean refreshActive, Awareness.Source source) {
        signal(at, radius, refreshActive ? Signal.NOISE : Signal.INFECTED, null, source);
    }

    public void hearVehicle(Location at, double radius, Awareness.Source source) {
        signal(at, radius, Signal.VEHICLE, null, source);
    }

    /** Only an agile infected that heard a vehicle in the last two seconds can catch one passing by. */
    public boolean canGrip(Mob mob) {
        Tracked state = tracked.get(mob.getUniqueId());
        long now = plugin.clock().now();
        return state != null && now < state.vehicleHeardUntil && now >= state.nextGrip;
    }

    public void shakenOff(UUID mob) {
        Tracked state = tracked.get(mob);
        if (state != null) state.nextGrip = plugin.clock().now() + 3000;
    }

    /** The pack follows the device, never its owner. Other creatures still hear the original sound. */
    public void alarm(Location at, double audibleRadius) {
        signal(at, audibleRadius, Signal.PACK, at, null);
    }

    /** Redirect only existing infected. A bag guardian must stay near its bag. */
    public void decoy(Location at, double radius, long now, long expiresAt) {
        for (var entry : tracked.entrySet()) {
            Tracked state = entry.getValue();
            if (!ApocalypseConfig.WALKER.equals(state.archetype) && !"runner".equals(state.archetype)
                    && !NemesisService.NEMESIS.equals(state.archetype)) continue;
            if (!(Bukkit.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isValid() || mob.isDead()
                    || !at.getWorld().equals(mob.getWorld()) || plugin.bags().isCarrier(mob)
                    || plugin.threat().marching(mob)) continue;
            Location here = mob.getLocation();
            if (here.distanceSquared(at) > radius * radius
                    || !state.hunt.divert(at.clone(), now, expiresAt)) continue;
            state.vehicleHeardUntil = 0;
            state.seenPlayer = null;
            if (mob.getTarget() != null) mob.setTarget(null);
            mob.getPathfinder().stopPathfinding();
            mob.lookAt(at);
        }
    }

    public void clearDecoys() {
        long now = plugin.clock().now();
        tracked.forEach((id, state) -> {
            if (!state.hunt.diverted(now)) return;
            state.hunt.cancelDiversion(now);
            state.navigatingSearch = false;
            if (Bukkit.getEntity(id) instanceof Mob mob) mob.getPathfinder().stopPathfinding();
        });
    }

    private enum Signal { STEP, NOISE, INFECTED, VEHICLE, PACK }

    private boolean listening(Mob mob, Tracked state, long now) {
        return !plugin.director().approaching(mob) && !plugin.threat().marching(mob)
                && now >= state.fleeUntil && !state.hunt.diverted(now) && !plugin.throwables().stunned(mob);
    }

    /** One pass over loaded infected. The hearing radius and the rally point need not coincide. */
    private void signal(Location at, double radius, Signal signal, Location rally, Awareness.Source source) {
        if (!plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(at.getWorld())) return;
        double pack = plugin.settings().play().perception().packRadius();
        if (radius <= 0 && (rally == null || pack <= 0)) return;
        if (rally != null && !at.getWorld().equals(rally.getWorld())) return;
        long now = plugin.clock().now(), duration = searchMs();
        for (Map.Entry<UUID, Tracked> entry : tracked.entrySet()) {
            Tracked state = entry.getValue();
            if (NemesisService.NEMESIS.equals(state.archetype) || ApocalypseConfig.RESONANT.equals(state.archetype)) continue;
            boolean coordinated = rally != null && pack > 0 && (ApocalypseConfig.WALKER.equals(state.archetype) || "runner".equals(state.archetype));
            double reach = coordinated ? pack : radius;
            if (reach <= 0 || !(Bukkit.getEntity(entry.getKey()) instanceof Mob mob) || !mob.isValid() || mob.isDead()
                    || !mob.getWorld().equals(at.getWorld())) continue;
            Location here = mob.getLocation();
            if (here.distanceSquared(at) > reach * reach || !listening(mob, state, now)) continue;
            if (signal == Signal.VEHICLE && ("runner".equals(state.archetype) || "jumper".equals(state.archetype)))
                state.vehicleHeardUntil = now + 2000;
            Player target = target(mob);
            if (target != null && canSee(mob, target)) continue;
            if (signal == Signal.PACK || signal == Signal.VEHICLE) {
                state.hunt.investigate((rally != null ? rally : at).clone(), now, duration, true, source);
            } else if (!state.hunt.hear(at.clone(), now, signal == Signal.STEP ? contactMs(state) : duration,
                    signal != Signal.INFECTED, source)) {
                continue;
            }
            // Turn the native field of view too, even without the pack. Movement controls yaw in motion.
            if (mob.getVelocity().setY(0).lengthSquared() < .0001) {
                Location goal = state.hunt.goal(now);
                if (goal == null) continue; // An archetype can have zero memory.
                float yaw = HorrorRig.motionYaw(goal.getX() - here.getX(), goal.getZ() - here.getZ(), here.getYaw());
                mob.setRotation(yaw, here.getPitch());
                mob.setBodyYaw(yaw);
            }
            // Repeated bells and footsteps never bypass the pathfinder's one-second budget.
        }
    }

    /** The boss has its own navigator but shares the same memory with the rig, radar and awareness. */
    HuntMemory<Location> resonantMemory(Mob mob) {
        Tracked state = tracked.get(mob.getUniqueId());
        return state != null && ApocalypseConfig.RESONANT.equals(state.archetype) ? state.hunt : null;
    }

    HuntMemory<Location> nemesisMemory(Mob mob) {
        Tracked state = tracked.get(mob.getUniqueId());
        return state != null && NemesisService.NEMESIS.equals(state.archetype) ? state.hunt : null;
    }

    public HuntMemory.State huntState(Entity entity, long now) {
        Tracked state = tracked.get(entity.getUniqueId());
        if (state != null && now < state.fleeUntil) return HuntMemory.State.ALERT;
        return state == null ? HuntMemory.State.PATROL : state.hunt.state(now);
    }

    /** A search belongs to the survivor who caused it, regardless of who happens to stand near the goal now. */
    public Awareness awareness(Player player) {
        Awareness.Source viewer = Awareness.Source.of(plugin, player);
        if (viewer == null || !plugin.clock().running() || !plugin.scenario().isEnabled()) return Awareness.CALM;
        var scan = new Awareness.Scan(viewer);
        long now = plugin.clock().now();
        Location here = player.getLocation();
        double reach = plugin.noise().stepReach(player);
        boolean risk = false;
        for (var entry : tracked.entrySet()) {
            if (!(here.getWorld().getEntity(entry.getKey()) instanceof Mob mob) || !mob.isValid() || mob.isDead()) continue;
            Tracked state = entry.getValue();
            if (now < state.fleeUntil || state.hunt.diverted(now) || plugin.throwables().stunned(mob)) continue;
            // Direct contact is independent of the archetype's memory, which may be zero.
            Player target = target(mob);
            if (target == player && canSee(mob, player)) return scan.result(true, false);
            state.hunt.report(scan, now);
            double audible = ApocalypseConfig.RESONANT.equals(state.archetype)
                    ? plugin.noise().resonantStepReach(player, reach) : reach;
            if (risk || audible <= 0 || NemesisService.NEMESIS.equals(state.archetype)
                    || mob.getLocation().distanceSquared(here) > audible * audible) continue;
            // An audible step can break a migration rank before the normal hearing pass.
            risk = plugin.threat().marching(mob) ? plugin.threat().exposed(player)
                    : listening(mob, state, now) && (target == null || !canSee(mob, target));
        }
        return scan.result(false, risk);
    }

    /** Read-only snapshot for administration and the Paper self-test. */
    public Location searchGoal(Entity entity) {
        Tracked state = tracked.get(entity.getUniqueId());
        Location goal = state == null ? null : state.hunt.goal(plugin.clock().now());
        return goal == null ? null : goal.clone();
    }

    /** Paper fixture. The trial boss is detached from the persistent encounter and adaptation history. */
    public String verifyDecoy(Location origin) {
        World world = origin.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test du leurre réservé à une ville vide");
        List<Mob> fixtures = new ArrayList<>();
        try {
            fixtures.add(spawnWalker(origin));
            fixtures.add(spawn("runner", Appearance.CITIZEN, origin));
            fixtures.add(plugin.nemesis().trial(origin));
            Mob prey = world.spawn(origin.clone().add(1, 0, 0), org.bukkit.entity.Pig.class);
            fixtures.add(prey);
            List<Mob> hunters = fixtures.subList(0, 3);
            long now = plugin.clock().now(), end = now + 12_000;
            for (Mob mob : hunters) {
                mob.setTarget(prey);
                tracked.get(mob.getUniqueId()).hunt.see(prey.getLocation(), now, 30_000);
            }
            Location impact = origin.clone().add(0, 0, 96);
            plugin.noise().decoy(impact.clone().add(0, 0, 1), end);
            for (Mob mob : hunters)
                if (distracted(mob) || mob.getTarget() == null) throw new IllegalStateException("Leurre entendu au-delà de 96 blocs");
            int before = count();
            Location signal = impact.clone();
            plugin.noise().decoy(signal, end);
            signal.add(3, 0, 0);
            if (count() != before) throw new IllegalStateException("Le leurre a créé un infecté");
            alarm(origin, 16);
            hearVehicle(origin, 16, null);
            for (Mob mob : hunters) {
                HuntMemory<Location> hunt = tracked.get(mob.getUniqueId()).hunt;
                if (mob.getTarget() != null || !impact.equals(searchGoal(mob)) || hunt.confirmed(now) || !distracted(mob)
                        || new EntityTargetLivingEntityEvent(mob, prey, EntityTargetLivingEntityEvent.TargetReason.CLOSEST_ENTITY).callEvent())
                    throw new IllegalStateException("Diversion incorrecte pour " + archetypeOf(mob));
                if (hunt.goal(end) != null || hunt.diverted(end))
                    throw new IllegalStateException("Diversion prolongée pour " + archetypeOf(mob));
            }
            return "Errant, sprinteur et Némésis détournés à 96 blocs, cible relâchée et siège interrompu pendant 12 s.";
        } finally {
            for (Mob fixture : fixtures) if (fixture != null) {
                forget(fixture.getUniqueId());
                fixture.remove();
            }
        }
    }

    /** Leave the last lead on the current floor, including in cellars. Never read a hidden player's position. */
    void wanderOff(Mob mob, Predicate<Location> permitted) {
        var navigator = mob.getPathfinder();
        navigator.stopPathfinding();
        if (plugin.bags().isCarrier(mob)) return;
        Location here = mob.getLocation();
        Vector away = here.getDirection().setY(0);
        if (away.lengthSquared() < 1e-6) away.setZ(1);
        away.normalize().multiply(-8);
        for (double turn : new double[]{0, Math.PI / 2, -Math.PI / 2, Math.PI}) {
            Location next = here.clone().add(away.clone().rotateAroundY(turn));
            if (!safeRetreat(next) || !permitted.test(next)) continue;
            var path = navigator.findPath(next);
            if (path == null || path.getFinalPoint() == null || path.getFinalPoint().distanceSquared(here) < 9
                    || Math.abs(path.getFinalPoint().getY() - here.getY()) > 2
                    || !path.getPoints().stream().allMatch(at -> safeRetreat(at) && permitted.test(at))) continue;
            if (navigator.moveTo(path, .8)) return;
        }
    }

    /** See -> pursue; lose sight -> investigate only the remembered place; silence -> wander again. */
    private void perceive(Mob mob, Tracked state, ApocalypseConfig.Archetype archetype, long now) {
        Location here = mob.getLocation();
        if (state.lastPosition == null || !state.lastPosition.getWorld().equals(here.getWorld()) || state.lastPosition.distanceSquared(here) > 0.36) {
            state.lastPosition = here;
            state.lastMovedAt = now;
        }
        Player target = target(mob);
        if (target != null && plugin.sessions().isSurvivor(target) && !plugin.protection().isProtected(target)
                && canSee(mob, target)) {
            sighting(mob, state, target.getUniqueId(), target.getLocation(), now, Awareness.Source.of(plugin, target));
            return;
        }
        state.seenPlayer = null;
        // Vanilla must not keep following the live coordinates of an unseen player through a wall.
        if (mob.getTarget() instanceof Player) loseTarget(mob);
        Location goal = state.hunt.goal(now);
        if (goal == null || !goal.getWorld().equals(mob.getWorld())) {
            if (state.navigatingSearch && mob.getTarget() == null) wanderOff(mob, at -> true);
            state.navigatingSearch = false;
            return;
        }
        state.navigatingSearch = true;
        if (mob.getTarget() != null) mob.setTarget(null);
        if (here.distanceSquared(goal) < (goal == state.generatorGoal ? .25 : 4)) {
            // Do not shorten a confirmed siege through a closed door. Only an inspected, empty spot goes cold.
            if (goal != state.generatorGoal && (!state.hunt.confirmed(now) || here.distanceSquared(goal) < 1.2 * 1.2
                    || goal.isChunkLoaded() && mob.hasLineOfSight(goal.clone().add(0, 1, 0)))) state.hunt.searched(now);
            if (mob.getPathfinder().hasPath()) mob.getPathfinder().stopPathfinding();
            return;
        }
        // The door is rechecked below in tick(). Don't recalculate a blocked path during the gesture.
        if (state.handle != null && state.handle.turning() && state.hunt.confirmed(now)) return;
        // A stationary decoy does not need a fresh route every second while the current leg advances.
        if (state.hunt.diverted(now) && now - state.lastMovedAt < 2_000 && mob.getPathfinder().hasPath()) return;
        if (now < state.nextPath || !goal.getWorld().isChunkLoaded(goal.getBlockX() >> 4, goal.getBlockZ() >> 4)) return;
        state.nextPath = now + 1000;
        // The native pathfinder has a bounded search range. Advance towards the remembered point in short steps.
        Location waypoint=goal;
        if(here.distanceSquared(goal)>16*16){
            var delta=goal.toVector().subtract(here.toVector());waypoint=here.clone().add(delta.normalize().multiply(16));
            if(!mob.getWorld().isChunkLoaded(waypoint.getBlockX()>>4,waypoint.getBlockZ()>>4))return;
        }
        mob.getPathfinder().moveTo(waypoint, now < state.vehicleHeardUntil || "pursuer".equals(state.archetype) ? 1.15 : 1.0);
    }

    /** A new sighting shares one snapshot. Neither continued vision nor an echo rebroadcasts it. */
    private void sighting(Mob mob, Tracked state, UUID player, Location at, long now) {
        sighting(mob, state, player, at, now, null);
    }

    private void sighting(Mob mob, Tracked state, UUID player, Location at, long now, Awareness.Source source) {
        state.hunt.see(at.clone(), now, contactMs(state), source);
        state.navigatingSearch = true;
        if ("howler".equals(state.archetype) && !player.equals(state.seenPlayer) && now >= state.nextCall) {
            signal(mob.getLocation(), 0, Signal.PACK, state.hunt.goal(now), source);
            state.nextCall = now + 2_000;
            state.seenPlayer = player;
        }
    }

    /** Real block halves and hunt state, with a local clock for the gesture only. */
    public String verifyDoor(Location origin) {
        if (!plugin.scenario().isScenarioWorld(origin.getWorld()) || !origin.getWorld().getPlayers().isEmpty())
            throw new IllegalStateException("Test de porte réservé à une ville vide");
        var siege = plugin.siege();
        if (!siege.enabled()) return "ignoré : sièges désactivés";
        Block base = origin.getBlock().getRelative(BlockFace.SOUTH), top = base.getRelative(BlockFace.UP);
        for (Block block : List.of(base, top))
            if (!block.isEmpty() || siege.hasDamage(block) || plugin.placed().get(block) != null)
                throw new IllegalStateException("Passage de test occupé");
        verifyDoor(origin, base, ApocalypseConfig.WALKER, Appearance.GUARD);
        verifyDoor(origin, base, ApocalypseConfig.WALKER, Appearance.CITIZEN_TALL);
        verifyDoor(origin, base, ApocalypseConfig.WALKER, Appearance.NURSE);
        verifyDoor(origin, base, "pursuer", Appearance.DRIFTER);
        verifyDoor(origin, base, "runner", Appearance.RUNNER);
        verifyDoor(origin, base, "howler", Appearance.HOWLER);
        return "6 silhouettes adultes, bruit seul et oubli, fer et redstone refusés, ouverture en une seconde sans casse";
    }

    private void verifyDoor(Location origin, Block base, String id, Appearance look) {
        Block top = base.getRelative(BlockFace.UP);
        var siege = plugin.siege();
        Zombie zombie = spawn(id, look, origin, Wardrobe.entityClass(look), false);
        try {
            Tracked state = tracked.get(zombie.getUniqueId());
            if (state.handle == null) throw new IllegalStateException("Poignée absente " + id + "/" + look);
            var type = plugin.settings().archetype(state.archetype);
            long now = plugin.clock().now();
            Location goal = origin.clone().add(0, 0, 4);
            testDoor(base, Material.OAK_DOOR);
            state.hunt.hear(goal, now, 5000, true);
            if (state.handle.tick(siege, zombie, type, state.hunt, now))
                throw new IllegalStateException("Une piste sonore seule actionne la poignée");
            state.hunt.see(goal, now, 1000);
            if (!state.handle.tick(siege, zombie, type, state.hunt, now)
                    || state.handle.tick(siege, zombie, type, state.hunt, now + 1000)
                    || ((Door) base.getBlockData()).isOpen())
                throw new IllegalStateException("Piste expirée pendant le geste");
            state.hunt.see(goal, now + 1000, 6000);
            state.handle.tick(siege, zombie, type, state.hunt, now + 1000);
            testDoor(base, Material.IRON_DOOR);
            if (state.handle.tick(siege, zombie, type, state.hunt, now + 2000) || ((Door) top.getBlockData()).isOpen())
                throw new IllegalStateException("Porte en fer actionnée");
            testDoor(base, Material.OAK_DOOR);
            Door powered = (Door) top.getBlockData();
            powered.setPowered(true);
            top.setBlockData(powered, false);
            if (state.handle.tick(siege, zombie, type, state.hunt, now + 2000))
                throw new IllegalStateException("Porte alimentée actionnée");
            testDoor(base, Material.SPRUCE_DOOR);
            if (!state.handle.tick(siege, zombie, type, state.hunt, now + 2250)
                    || !state.handle.tick(siege, zombie, type, state.hunt, now + 3000)
                    || ((Door) base.getBlockData()).isOpen() || zombie.getHeight() >= 2 || zombie.canBreakDoors())
                throw new IllegalStateException("Gabarit ou délai de la poignée");
            state.handle.tick(siege, zombie, type, state.hunt, now + 3250);
            if (!((Door) base.getBlockData()).isOpen() || !((Door) top.getBlockData()).isOpen()
                    || siege.hasDamage(base) || siege.hasDamage(top) || state.handle.tick(siege, zombie, type, state.hunt, now + 3500))
                throw new IllegalStateException("Ouverture des deux moitiés ou dégâts inattendus");
        } finally {
            forget(zombie.getUniqueId());
            zombie.remove();
            top.setType(Material.AIR, false);
            base.setType(Material.AIR, false);
        }
    }

    /** Start native navigation on the empty Paper test arena. The caller owns the doorway and the mob. */
    public Runnable trialDoorPassage(Zombie mob) {
        if (!plugin.scenario().isScenarioWorld(mob.getWorld()) || !mob.getWorld().getPlayers().isEmpty())
            throw new IllegalStateException("Test de franchissement réservé à une ville vide");
        Block base = mob.getLocation().getBlock().getRelative(BlockFace.SOUTH);
        if (!base.isEmpty() || !base.getRelative(BlockFace.UP).isEmpty()) throw new IllegalStateException("Seuil occupé");
        testDoor(base, Material.OAK_DOOR);
        Tracked state = tracked.get(mob.getUniqueId());
        var type = plugin.settings().archetype(state.archetype);
        long now = plugin.clock().now();
        state.hunt.see(mob.getLocation().add(0, 0, 4), now, 6000);
        if (!state.handle.tick(plugin.siege(), mob, type, state.hunt, now)
                || !state.handle.tick(plugin.siege(), mob, type, state.hunt, now + 1000)
                || !((Door) base.getBlockData()).isOpen()) throw new IllegalStateException("Passage resté fermé");
        // Paper ground navigation requires a physics tick after spawning, just like verifyPack.
        return () -> {
            perceive(mob, state, type, now + 1250);
            if (!mob.getPathfinder().hasPath())
                throw new IllegalStateException("Chemin absent après ouverture, au sol=" + mob.isOnGround());
        };
    }

    private static void testDoor(Block base, Material material) {
        Door door = (Door) material.createBlockData();
        door.setFacing(BlockFace.SOUTH);
        door.setHalf(Bisected.Half.BOTTOM);
        base.setBlockData(door, false);
        door.setHalf(Bisected.Half.TOP);
        base.getRelative(BlockFace.UP).setBlockData(door, false);
    }

    /** Synchronous trial. Native departure after a physics tick is exercised in verifyPack. */
    public String verifyStealth(Location origin) {
        World world = origin.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test de discrétion réservé à une ville vide");
        Mob walker = spawnWalker(origin);
        try {
            if (Bukkit.getMobGoals().hasGoal(walker, VanillaGoal.LOOK_AT_PLAYER))
                throw new IllegalStateException("Regard automatique encore actif");
            var state = tracked.get(walker.getUniqueId());
            var type = plugin.settings().archetype(state.archetype);
            long now = plugin.clock().now();
            long duration = (long) (Math.min(type.memorySeconds(), plugin.settings().play().perception().investigateSeconds()) * 1000);
            Location last = origin.clone().add(0, 0, 3);
            Location hidden = last.clone();
            sighting(walker, state, UUID.randomUUID(), hidden, now);
            hidden.add(2, 0, 0);
            if ((duration > 0 && !last.equals(state.hunt.goal(now + duration - 1))) || state.hunt.goal(now + duration) != null)
                throw new IllegalStateException("Position cachée suivie ou délai de mémoire incorrect");
            var author = new Awareness.Source(UUID.randomUUID(), "stealth-test", plugin.scenario().epoch());
            hearStep(last, 5, author);
            long afterStep = plugin.clock().now();
            var active = new Awareness.Scan(author);
            var neighbour = new Awareness.Scan(new Awareness.Source(UUID.randomUUID(), "other", author.epoch()));
            state.hunt.report(active, afterStep);
            state.hunt.report(neighbour, afterStep);
            if ((duration >= 1000 && active.result(false, false).state() != Awareness.State.HEARD)
                    || neighbour.result(false, false).state() != Awareness.State.CALM)
                throw new IllegalStateException("Jauge de bruit absente ou attribuée à un autre survivant");
            if ((duration > 0 && !last.equals(state.hunt.goal(now))) || state.hunt.confirmed(now)
                    || state.hunt.goal(afterStep + duration) != null)
                throw new IllegalStateException("Un pas révèle le joueur ou prolonge sa piste");
            sighting(walker, state, author.player(), origin, now, author);
            perceive(walker, state, type, now);
            var quiet = new Awareness.Scan(author);
            state.hunt.report(quiet, now + 2_000);
            if (quiet.result(false, false).state() != Awareness.State.CALM || state.hunt.goal(now + 2_000) != null)
                throw new IllegalStateException("Le lieu vide est encore surveillé");
            return "Regard automatique supprimé, piste fixe de " + duration / 1000 + " s, jauge personnelle et fin de recherche après inspection.";
        } finally {
            forget(walker.getUniqueId());
            walker.remove();
        }
    }

    /** Paper trial with a simulated visual contact. No player or hidden entity is used as a pathfinding target. */
    public String verifyPack(Location origin, Mob walker, Mob runner) {
        double before = plugin.settings().play().perception().packRadius();
        List<Mob> fixtures = new ArrayList<>(List.of(walker, runner));
        try {
            if (!plugin.tuning().set("pack-radius", "6", "autotest").isEmpty())
                throw new IllegalStateException("Rayon de meute refusé");
            adopt(walker, "walker");
            adopt(runner, "runner");
            Mob howler = spawn("howler", Appearance.CITIZEN, origin);
            fixtures.add(howler);
            Mob distant = spawnWalker(origin.clone().add(7, 0, 0));
            fixtures.add(distant);
            Mob breaker = spawn("breaker", Appearance.CITIZEN, origin.clone().add(2, 0, 0));
            fixtures.add(breaker);
            Location seen = origin.clone().add(0, 0, 8);
            long now = plugin.clock().now();
            UUID player = UUID.randomUUID();
            var leader = tracked.get(howler.getUniqueId());
            sighting(howler, leader, player, seen, now);
            sighting(howler, leader, player, seen.clone().add(4, 0, 0), now + 250);
            for (Mob member : List.of(walker, runner)) {
                var state = tracked.get(member.getUniqueId());
                if (!seen.equals(searchGoal(member)) || state.hunt.confirmed(now) || member.getTarget() != null)
                    throw new IllegalStateException("Piste de meute incorrecte pour " + state.archetype
                            + ", distance=" + member.getLocation().distance(howler.getLocation())
                            + ", destination=" + searchGoal(member) + ", cible=" + member.getTarget());
                perceive(member, state, plugin.settings().archetype(state.archetype), now);
                if (!member.getPathfinder().hasPath())
                    throw new IllegalStateException("Trajet de meute absent pour " + state.archetype + ", au sol=" + member.isOnGround());
            }
            if (searchGoal(distant) != null || searchGoal(breaker) != null)
                throw new IllegalStateException("Alerte hors rayon ou mauvais archétype");
            UUID second = UUID.randomUUID();
            Location updated = seen.clone().add(3, 0, 0);
            sighting(howler, leader, second, updated, now + 500);
            if (!seen.equals(searchGoal(walker))) throw new IllegalStateException("Appels trop rapprochés");
            sighting(howler, leader, second, updated, now + 2_000);
            if (!updated.equals(searchGoal(walker))) throw new IllegalStateException("Nouvelle cible non signalée");
            var other = tracked.get(breaker.getUniqueId()).hunt;
            other.see(seen, now, searchMs());
            plugin.alarms().verifyBell(origin);
            if (!origin.equals(searchGoal(walker)) || !origin.equals(searchGoal(runner))
                    || !origin.equals(searchGoal(breaker)) || other.confirmed(now) || searchGoal(distant) != null)
                throw new IllegalStateException("Portées de l'alarme incorrectes");
            if (!plugin.tuning().set("pack-radius", "0", "autotest").isEmpty())
                throw new IllegalStateException("Arrêt de la coordination refusé");
            sighting(howler, leader, UUID.randomUUID(), seen, now + 4_000);
            if (!origin.equals(searchGoal(walker))) throw new IllegalStateException("Meute encore active");
            plugin.alarms().verifyBell(origin);
            if (!origin.equals(searchGoal(distant))) throw new IllegalStateException("Audition ordinaire désactivée");
            long end = now + 12_000;
            plugin.noise().decoy(seen, end);
            for (Mob member : List.of(walker, runner)) {
                var state = tracked.get(member.getUniqueId());
                perceive(member, state, plugin.settings().archetype(state.archetype), now + 1_000);
            }
            plugin.noise().decoy(seen, end);
            for (Mob member : List.of(walker, runner))
                if (!member.getPathfinder().hasPath() || !seen.equals(searchGoal(member)))
                    throw new IllegalStateException("Trajet perdu au deuxième bip du leurre pour " + archetypeOf(member));
            var state = tracked.get(walker.getUniqueId());
            walker.setRotation(0, 0);
            perceive(walker, state, plugin.settings().archetype(state.archetype), end);
            var retreat = walker.getPathfinder().getCurrentPath();
            if (state.hunt.goal(end) != null || walker.getTarget() != null || retreat == null || retreat.getFinalPoint() == null
                    || retreat.getFinalPoint().getZ() > walker.getZ() - 3)
                throw new IllegalStateException("L’errant ne repart pas après avoir perdu la piste");
            return "Meute : piste fixe, trajets maintenus entre deux bips, départ après expiration, alarme, portée et désactivation vérifiés.";
        } finally {
            for (Mob mob : fixtures) {
                if (mob == null) continue;
                forget(mob.getUniqueId());
                mob.remove();
            }
            if (!plugin.tuning().set("pack-radius", Double.toString(before), "autotest").isEmpty())
                throw new IllegalStateException("Rayon de meute non restauré");
        }
    }

    /** Last time this infected actually moved (siege uses it to tell a blocked infected from an idle one). */
    public long lastMovedAt(Entity entity) {
        Tracked state = tracked.get(entity.getUniqueId());
        return state == null ? 0 : state.lastMovedAt;
    }
    public boolean windingUp(Entity entity){Tracked state=tracked.get(entity.getUniqueId());return state!=null&&state.phase==Phase.WIND_UP;}

    /** A hit interrupts a howler's scream while it is being prepared. */
    public void damaged(Entity entity) {
        Tracked state = tracked.get(entity.getUniqueId());
        if (state != null && "howler".equals(state.archetype) && state.phase == Phase.WIND_UP) state.interrupted = true;
    }

    private Player target(Mob mob) {
        return mob.getTarget() instanceof Player player && player.isValid() && !player.isDead()
                && player.getWorld().equals(mob.getWorld()) ? player : null;
    }

    /** Announced burst of speed, then an exhausted recovery: the window to break line of sight or strike. */
    private void runner(Mob mob, Tracked state, ApocalypseConfig.Archetype archetype, long now) {
        switch (state.phase) {
            case IDLE -> {
                Player target = target(mob);
                if (target == null || now < state.cooldownUntil) return;
                double range = archetype.ability("sprint-range", 14);
                double distance = mob.getLocation().distanceSquared(target.getLocation());
                if (distance > range * range || distance < 9 || !canSee(mob, target)) return;
                InfectedAudio.ACTION.play(mob.getEyeLocation(), Sound.ENTITY_FOX_SCREECH, 1f, 0.55f);
                state.phase = Phase.WIND_UP;
                state.phaseUntil = now + 500;
            }
            case WIND_UP -> {
                if (now < state.phaseUntil) return;
                double burst = archetype.ability("sprint-speed", 0.34);
                speed(mob, plugin.keys().burst, state.sewerRunner ? patrolSpeed(burst) : burst);
                state.phase = Phase.ACTIVE;
                state.phaseUntil = now + (long) (archetype.ability("sprint-seconds", 2.5) * 1000);
            }
            case ACTIVE -> {
                if (now < state.phaseUntil) return;
                clearSpeed(mob, plugin.keys().burst);
                speed(mob, plugin.keys().slowed, archetype.ability("recovery-speed", 0.12));
                state.phase = Phase.RECOVERY;
                state.phaseUntil = now + (long) (archetype.ability("recovery-seconds", 3) * 1000);
            }
            case RECOVERY -> {
                if ((now / 250) % 3 == 0) {
                    InfectedAudio.VOICE.play(mob.getEyeLocation(), Sound.ENTITY_WOLF_PANT, 0.85f, 0.6f);
                    mob.getWorld().spawnParticle(Particle.CLOUD, mob.getEyeLocation(), 2, 0.1, 0.1, 0.1, 0.01);
                }
                if (now < state.phaseUntil) return;
                clearSpeed(mob, plugin.keys().slowed);
                state.phase = Phase.IDLE;
                state.cooldownUntil = now + (long) (archetype.ability("cooldown-seconds", 8) * 1000);
            }
        }
    }

    /** Prepared scream, interrupted by a hit; draws nearby infected to it and asks for a small capped reinforcement. */
    private void howler(Mob mob, Tracked state, ApocalypseConfig.Archetype archetype, long now) {
        double radius = archetype.ability("radius", 32);
        switch (state.phase) {
            case IDLE -> {
                Player target = target(mob);
                if (target == null || now < state.cooldownUntil || !canSee(mob, target)) return;
                if (mob.getLocation().distanceSquared(target.getLocation()) > radius * radius * 0.5) return;
                state.phase = Phase.WIND_UP;
                state.interrupted = false;
                state.phaseUntil = now + (long) (archetype.ability("charge-seconds", 2) * 1000);
                speed(mob, plugin.keys().slowed, 0);
                InfectedAudio.CRY.play(mob.getEyeLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 1f, 1.6f);
            }
            case WIND_UP -> {
                mob.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, mob.getEyeLocation().add(0, 0.4, 0), 1, 0.2, 0.1, 0.2, 0);
                if (state.interrupted) {
                    clearSpeed(mob, plugin.keys().slowed);
                    state.phase = Phase.IDLE;
                    state.cooldownUntil = now + 10_000;
                    InfectedAudio.VOICE.play(mob.getEyeLocation(), Sound.ENTITY_ZOMBIE_VILLAGER_HURT, 1f, 0.7f);
                    return;
                }
                if (now < state.phaseUntil) return;
                clearSpeed(mob, plugin.keys().slowed);
                scream(mob, radius, (int) archetype.ability("reinforcements", 2));
                state.phase = Phase.IDLE;
                state.cooldownUntil = now + (long) (archetype.ability("cooldown-seconds", 40) * 1000);
            }
            default -> state.phase = Phase.IDLE;
        }
    }

    /** Three screams: a call for reinforcements, a far-reaching alert, or a piercing shriek that dazes nearby survivors. */
    private void scream(Mob howler, double radius, int reinforcements) {
        Location origin = howler.getLocation();
        Player target = howler.getTarget() instanceof Player player ? player : null;
        int kind = random.nextInt(3);
        switch (kind) {
            case 0 -> {
                InfectedAudio.CRY.play(origin, Sound.ENTITY_GHAST_SCREAM, 1f, 0.5f);
                howler.getWorld().spawnParticle(Particle.SONIC_BOOM, howler.getEyeLocation(), 1);
                plugin.noise().howl(origin, radius);
                if (reinforcements > 0 && target != null) plugin.director().reinforce(target, reinforcements);
            }
            case 1 -> {
                InfectedAudio.CRY.play(origin, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1.5f);
                InfectedAudio.CRY.play(origin, Sound.ENTITY_WARDEN_ROAR, 0.30f, 1.3f);
                howler.getWorld().spawnParticle(Particle.SONIC_BOOM, howler.getEyeLocation().add(0, 0.6, 0), 3, 0.6, 0.3, 0.6, 0);
                plugin.noise().howl(origin, radius * 2);
                plugin.threat().loudNoise();
            }
            default -> {
                InfectedAudio.CRY.play(origin, Sound.ENTITY_GHAST_HURT, 1f, 1.8f);
                InfectedAudio.CRY.play(origin, Sound.ENTITY_VEX_CHARGE, 0.30f, 0.6f);
                plugin.noise().howl(origin, radius * 0.75);
                for (Player player : howler.getWorld().getPlayers()) {
                    if (!plugin.sessions().isSurvivor(player) || player.getLocation().distanceSquared(origin) > 144 || plugin.protection().isProtected(player)) continue;
                    player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.DARKNESS, 80, 0, false, false, true));
                    player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 40, 1, false, false, true));
                }
                if (target != null) plugin.director().reinforce(target, 1);
            }
        }
        if (target != null) target.sendActionBar(Component.text(switch (kind) {
            case 0 -> "Un hurleur appelle des renforts !";
            case 1 -> "Un hurleur donne l'alerte : tout le quartier l'a entendu.";
            default -> "Un cri strident te vrille les tympans !";
        }, NamedTextColor.RED));
    }

    /** Telegraphed ground slam: visible wind-up, area damage that is never a bite, long recovery. */
    private void abomination(Mob mob, Tracked state, ApocalypseConfig.Archetype archetype, long now) {
        switch (state.phase) {
            case IDLE -> {
                Player target = target(mob);
                if (target == null || now < state.cooldownUntil) return;
                if (mob.getLocation().distanceSquared(target.getLocation()) > 3.5 * 3.5) return;
                state.phase = Phase.WIND_UP;
                state.phaseUntil = now + (long) (archetype.ability("slam-wind-up-seconds", 1.5) * 1000);
                speed(mob, plugin.keys().slowed, 0);
                InfectedAudio.CRY.play(mob.getEyeLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 0.6f);
            }
            case WIND_UP -> {
                mob.getWorld().spawnParticle(Particle.LARGE_SMOKE, mob.getLocation().add(0, 0.2, 0), 6, 1.2, 0.1, 1.2, 0.01);
                if (now < state.phaseUntil) return;
                slam(mob, archetype);
                speed(mob, plugin.keys().slowed, archetype.speed() * 0.3);
                state.phase = Phase.RECOVERY;
                state.phaseUntil = now + (long) (archetype.ability("slam-recovery-seconds", 3) * 1000);
            }
            case RECOVERY -> {
                if (now < state.phaseUntil) return;
                clearSpeed(mob, plugin.keys().slowed);
                state.phase = Phase.IDLE;
                state.cooldownUntil = now + (long) (archetype.ability("slam-cooldown-seconds", 10) * 1000);
            }
            default -> state.phase = Phase.IDLE;
        }
    }

    private void slam(Mob mob, ApocalypseConfig.Archetype archetype) {
        Location center = mob.getLocation();
        double radius = archetype.ability("slam-radius", 4);
        double damage = archetype.ability("slam-damage", 10) * plugin.threat().damageMultiplier();
        InfectedAudio.CRY.play(center, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.6f);
        mob.getWorld().spawnParticle(Particle.EXPLOSION, center, 3, 1.5, 0.2, 1.5, 0);
        DamageSource source = DamageSource.builder(DamageType.MOB_ATTACK_NO_AGGRO).withCausingEntity(mob).withDirectEntity(mob).build();
        for (Player player : mob.getWorld().getPlayers()) {
            if (player.isDead() || !plugin.sessions().isSurvivor(player) || plugin.protection().isProtected(player)) continue;
            Location at = player.getLocation();
            if (at.distanceSquared(center) > radius * radius || plugin.metro().sheltered(player)) continue;
            slamming = true;
            try {
                player.damage(damage, source);
            } finally {
                slamming = false;
            }
            Vector push = at.toVector().subtract(center.toVector()).setY(0);
            if (push.lengthSquared() > 1e-4) push.normalize();
            player.setVelocity(push.multiply(0.9).setY(0.45));
        }
    }

    /** Sets the total movement speed through a removable modifier (the base value keeps the per-mob variation). */
    private static void speed(Mob mob, NamespacedKey key, double target) {
        AttributeInstance instance = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (instance == null) return;
        instance.removeModifier(key);
        instance.addTransientModifier(new AttributeModifier(key, target - instance.getBaseValue(), AttributeModifier.Operation.ADD_NUMBER));
    }

    private static void clearSpeed(Mob mob, NamespacedKey key) {
        AttributeInstance instance = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (instance != null) instance.removeModifier(key);
    }
}
