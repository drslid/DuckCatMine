package org.duckcatmine.apocalypse.fauna;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityEnterLoveModeEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.scenario.ProtectionListener;

/**
 * Contamination of animals (spec §15): an infected that hurts a healthy animal may contaminate it; after a visible
 * incubation the animal turns hostile (infected wolf or livestock) and follows the infected rules. Infected animals do not
 * breed, cannot be tamed, count in the global caps and survive restarts (state in the entity's data).
 */
public final class FaunaService implements Listener {
    public static final String WOLF = ApocalypseConfig.INFECTED_WOLF;
    public static final String BLACK_WOLF = ApocalypseConfig.INFECTED_BLACK_WOLF;
    public static final String LIVESTOCK = ApocalypseConfig.INFECTED_LIVESTOCK;
    private static final long WINDOW_MS = 600_000;
    private static final double SPREAD_RADIUS = 12;
    private static final double PREY_RADIUS = 16;

    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final Map<UUID, Long> incubating = new HashMap<>();
    private final Map<UUID, Long> nextAttack = new HashMap<>();
    private final Deque<Long> recent = new ArrayDeque<>();

    public FaunaService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    private ApocalypseConfig.Fauna rules() {
        return plugin.settings().play().fauna();
    }

    public int incubatingCount() {
        return incubating.size();
    }

    /** Created by the spawn director (stray infected dogs, escaped livestock): may despawn like the infected. */
    public boolean spawnedByDirector(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(plugin.keys().spawned);
    }

    public static boolean isAnimalKind(String kind) {
        return WOLF.equals(kind) || BLACK_WOLF.equals(kind) || LIVESTOCK.equals(kind);
    }

    static int infectedCount(Map<String, Integer> alive, int incubating) {
        return alive.getOrDefault(WOLF, 0) + alive.getOrDefault(BLACK_WOLF, 0)
                + alive.getOrDefault(LIVESTOCK, 0) + incubating;
    }

    /** Natural appearances and bestiary tests share the same species and population limits. */
    public LivingEntity spawnInfected(Location at, String kind) {
        ApocalypseConfig.Fauna rules = rules();
        if (!rules.enabled() || !isAnimalKind(kind)) return null;
        var archetype = plugin.settings().archetype(kind);
        if (archetype == null || !LIVESTOCK.equals(kind) && !rules.species().contains("wolf")) return null;
        Map<String, Integer> alive = plugin.mobs().countByArchetype();
        if (archetype.maxAlive() > 0 && alive.getOrDefault(kind, 0) >= archetype.maxAlive()) return null;
        if (infectedCount(alive, incubating.size()) >= rules.maxInfected()) return null;
        Class<? extends Animals> type = LIVESTOCK.equals(kind) ? livestock(rules) : Wolf.class;
        if (type == null) return null;
        Animals animal = at.getWorld().spawn(at, type, spawned -> {
            spawned.getPersistentDataContainer().set(plugin.keys().spawned, PersistentDataType.BYTE, (byte) 1);
            spawned.setAdult();
        });
        transform(animal, archetype);
        animal.setPersistent(false);
        animal.setRemoveWhenFarAway(true);
        return animal;
    }

    private Class<? extends Animals> livestock(ApocalypseConfig.Fauna rules) {
        java.util.List<Class<? extends Animals>> types = new java.util.ArrayList<>();
        for (String name : rules.species()) {
            switch (name) {
                case "cow" -> types.add(org.bukkit.entity.Cow.class);
                case "sheep" -> types.add(org.bukkit.entity.Sheep.class);
                case "pig" -> types.add(org.bukkit.entity.Pig.class);
                case "goat" -> types.add(org.bukkit.entity.Goat.class);
                case "chicken" -> types.add(org.bukkit.entity.Chicken.class);
                default -> {
                }
            }
        }
        return types.isEmpty() ? null : types.get(random.nextInt(types.size()));
    }

    public static String species(Entity entity) {
        return switch (entity.getType()) {
            case WOLF -> "wolf";
            case COW -> "cow";
            case SHEEP -> "sheep";
            case PIG -> "pig";
            case GOAT -> "goat";
            case CHICKEN -> "chicken";
            default -> null;
        };
    }

    public boolean isInfectedAnimal(Entity entity) {
        return isAnimalKind(plugin.mobs().archetypeOf(entity));
    }

    private boolean healthy(Entity entity) {
        return entity instanceof Animals && entity.isValid() && !plugin.dogs().isDog(entity)
                && species(entity) != null && rules().species().contains(species(entity))
                && !plugin.mobs().isScenarioMob(entity) && !entity.getPersistentDataContainer().has(plugin.keys().incubation);
    }

    // ------------------------------------------------------------------ contamination

    /** A companion's inventory must not be lootable by attacking its carrier in a PvP-free game. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCompanionHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Tameable animal) || !animal.isTamed()
                || !plugin.scenario().isScenarioWorld(animal.getWorld())
                || !(animal instanceof Horse || plugin.dogs().isDog(animal))) return;
        UUID id = animal.getOwnerUniqueId();
        if (id == null) return;
        Entity source = event.getDamageSource().getCausingEntity();
        Player attacker = ProtectionListener.attacker(source);
        if (source instanceof Wolf wolf && plugin.dogs().isDog(wolf) && wolf.isTamed()) {
            UUID handler = wolf.getOwnerUniqueId();
            attacker = handler == null ? null : Bukkit.getPlayer(handler);
            if (attacker == null) event.setCancelled(true);
        }
        if (attacker == null || id.equals(attacker.getUniqueId())) return;
        Player owner = Bukkit.getPlayer(id);
        if (!plugin.scenario().isEnabled() || owner == null || !plugin.sessions().isSurvivor(owner)
                || !plugin.sessions().isSurvivor(attacker) || plugin.scenario().inRefuge(animal.getLocation())
                || plugin.protection().isProtected(owner) || !plugin.teams().canHarm(attacker, owner))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Animals animal) || !plugin.scenario().isScenarioWorld(animal.getWorld())) return;
        if (!rules().enabled() || !plugin.mobs().isScenarioMob(event.getDamager()) || !healthy(animal)) return;
        if (plugin.scenario().inRefuge(animal.getLocation()) || random.nextDouble() >= rules().infectionChance()) return;
        if (!budget()) return;
        long now = plugin.clock().now();
        int seconds = rules().incubationMinSeconds() + random.nextInt(rules().incubationMaxSeconds() - rules().incubationMinSeconds() + 1);
        long deadline = now + seconds * 1000L;
        animal.getPersistentDataContainer().set(plugin.keys().incubation, PersistentDataType.LONG, deadline);
        animal.setPersistent(true);
        incubating.put(animal.getUniqueId(), deadline);
        recent.addLast(now);
    }

    /** At most max-infected alive and max-per-ten-minutes new contaminations. */
    private boolean budget() {
        long now = plugin.clock().now();
        while (!recent.isEmpty() && now - recent.peekFirst() > WINDOW_MS) recent.removeFirst();
        if (recent.size() >= rules().maxPerTenMinutes()) return false;
        Map<String, Integer> alive = plugin.mobs().countByArchetype();
        int infected = infectedCount(alive, incubating.size());
        return infected < rules().maxInfected() && plugin.mobs().count() < plugin.settings().spawning().globalCap();
    }

    /** Every second: incubation signs and transformations, infected animals' behaviour. */
    public void tick() {
        if (!plugin.clock().running()) return;
        long now = plugin.clock().now();
        for (Map.Entry<UUID, Long> entry : Map.copyOf(incubating).entrySet()) {
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (!(entity instanceof Animals animal) || !animal.isValid()) {
                incubating.remove(entry.getKey());
                continue;
            }
            if (now >= entry.getValue()) {
                incubating.remove(entry.getKey());
                transform(animal);
                plugin.events().add("fauna", (animal instanceof Wolf ? "Un loup" : "Un animal d'élevage") + " contaminé est devenu enragé ("
                        + animal.getLocation().getBlockX() + ", " + animal.getLocation().getBlockZ() + ")");
            } else {
                signs(animal, entry.getValue() - now);
            }
        }
        for (UUID id : plugin.mobs().trackedIds()) {
            Entity entity = Bukkit.getEntity(id);
            if (!(entity instanceof Mob mob) || !mob.isValid() || !isInfectedAnimal(mob)) continue;
            behave(mob, now);
        }
        nextAttack.values().removeIf(at -> at < now - 10_000);
    }

    private void signs(Animals animal, long remaining) {
        Location eye = animal.getEyeLocation();
        animal.getWorld().spawnParticle(Particle.DUST, eye, 3, 0.2, 0.2, 0.2, new Particle.DustOptions(Color.fromRGB(70, 110, 40), 1.0f));
        if (random.nextInt(4) == 0) animal.getWorld().playSound(eye, sickSound(animal), 0.7f, 0.5f);
        if (!animal.hasPotionEffect(PotionEffectType.SLOWNESS))
            animal.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) Math.min(remaining / 50, 1200), 1, false, false));
        if (random.nextInt(6) == 0) animal.getWorld().spawnParticle(Particle.SNEEZE, eye, 2, 0.1, 0.1, 0.1, 0.01);
    }

    private static Sound sickSound(Entity animal) {
        return switch (animal.getType()) {
            case WOLF -> Sound.ENTITY_WOLF_WHINE;
            case COW -> Sound.ENTITY_COW_HURT;
            case SHEEP -> Sound.ENTITY_SHEEP_HURT;
            case PIG -> Sound.ENTITY_PIG_HURT;
            default -> Sound.ENTITY_GENERIC_HURT;
        };
    }

    /** The animal becomes an infected one: hostile, sick-looking, under the scenario's rules. */
    public void transform(Animals animal) {
        transform(animal, plugin.settings().archetype(animal instanceof Wolf ? WOLF : LIVESTOCK));
    }

    private void transform(Animals animal, ApocalypseConfig.Archetype archetype) {
        animal.getPersistentDataContainer().remove(plugin.keys().incubation);
        if (archetype == null) return;
        animal.removePotionEffect(PotionEffectType.SLOWNESS);
        animal.setBreed(false);
        animal.setPersistent(true);
        animal.setRemoveWhenFarAway(false);
        configure(animal, archetype);
        Location at = animal.getLocation();
        animal.getWorld().playSound(at, Sound.ENTITY_ZOMBIE_VILLAGER_CONVERTED, 1f, 0.6f);
        animal.getWorld().spawnParticle(Particle.DUST, at.add(0, 0.6, 0), 20, 0.4, 0.4, 0.4,
                new Particle.DustOptions(Color.fromRGB(50, 80, 30), 1.4f));
    }

    /** Restore the variant, native goals and current rules even after a chunk reload. */
    private void configure(Animals animal, ApocalypseConfig.Archetype archetype) {
        if (animal instanceof Wolf wolf) {
            // Paper also resets a wolf's maximum health to 8 when clearing its owner.
            if (wolf.isTamed() || wolf.getOwnerUniqueId() != null) wolf.setOwner(null);
            wolf.setSitting(false);
            if (BLACK_WOLF.equals(archetype.id())) wolf.setVariant(Wolf.Variant.BLACK);
            else if (wolf.getVariant() == Wolf.Variant.BLACK) wolf.setVariant(Wolf.Variant.PALE);
            wolf.setAngry(true);
        } else {
            Bukkit.getMobGoals().removeAllGoals(animal);
        }
        base(animal, Attribute.MOVEMENT_SPEED, archetype.speed());
        base(animal, Attribute.FOLLOW_RANGE, archetype.followRange());
        base(animal, Attribute.ARMOR, archetype.armor());
        base(animal, Attribute.KNOCKBACK_RESISTANCE, archetype.knockbackResistance());
        base(animal, Attribute.SCALE, archetype.scale());
        animal.customName(Component.text(archetype.name(), NamedTextColor.DARK_GREEN));
        animal.setCustomNameVisible(false);
        // Reconcile old wave stats after the owner reset, retaining any wounds on reload.
        plugin.mobs().adopt(animal, archetype.id());
    }

    private static void base(LivingEntity entity, Attribute attribute, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    // ------------------------------------------------------------------ behaviour

    private void behave(Mob mob, long now) {
        ApocalypseConfig.Archetype archetype = plugin.settings().archetype(plugin.mobs().archetypeOf(mob));
        if (archetype == null) return;
        if (random.nextInt(3) == 0)
            mob.getWorld().spawnParticle(Particle.DUST, mob.getEyeLocation(), 2, 0.2, 0.2, 0.2, new Particle.DustOptions(Color.fromRGB(60, 90, 35), 1.0f));
        LivingEntity target = mob.getTarget() != null && valid(mob, mob.getTarget(), archetype) ? mob.getTarget() : pick(mob, archetype);
        if (target != null && !(target instanceof Player) && plugin.mobs().searchGoal(mob) != null) {
            if (mob.getTarget() != null) mob.setTarget(null);
            return; // Keep following the shared last-known survivor position instead of switching to livestock.
        }
        if (target == null) {
            if (mob.getTarget() != null) mob.setTarget(null);
            return;
        }
        if (mob.getTarget() != target) mob.setTarget(target);
        if (mob instanceof Wolf wolf) {
            if (!wolf.isAngry()) wolf.setAngry(true);
            return;
        }
        double distance = mob.getLocation().distanceSquared(target.getLocation());
        if (distance > 2.2 * 2.2) {
            mob.getPathfinder().moveTo(target, 1.0);
            return;
        }
        if (nextAttack.getOrDefault(mob.getUniqueId(), 0L) > now) return;
        nextAttack.put(mob.getUniqueId(), now + 1200);
        mob.lookAt(target);
        mob.getWorld().playSound(mob.getLocation(), sickSound(mob), 1f, 0.5f);
        DamageSource source = DamageSource.builder(DamageType.MOB_ATTACK).withCausingEntity(mob).withDirectEntity(mob).build();
        // Livestock lack a native melee attack. Wolves use the scaled ATTACK_DAMAGE attribute above.
        target.damage(archetype.damage() * plugin.threat().damageMultiplier(), source);
    }

    private boolean valid(Mob mob, LivingEntity target, ApocalypseConfig.Archetype archetype) {
        if (!target.isValid() || target.isDead() || !target.getWorld().equals(mob.getWorld())) return false;
        if (!plugin.mobs().canSee(mob, target)) return false;
        double range = archetype.followRange();
        if (target.getLocation().distanceSquared(mob.getLocation()) > range * range) return false;
        if (target instanceof Player player) return survivorTarget(player);
        return healthy(target);
    }

    /** The nearest visible survivor within range, else a healthy animal close by (bounded spread). */
    private LivingEntity pick(Mob mob, ApocalypseConfig.Archetype archetype) {
        World world = mob.getWorld();
        Location at = mob.getLocation();
        double range = archetype.followRange();
        LivingEntity best = null;
        double bestDistance = range * range;
        for (Player player : world.getPlayers()) {
            double distance = player.getLocation().distanceSquared(at);
            if (distance < bestDistance && survivorTarget(player) && plugin.mobs().canSee(mob, player)) {
                best = player;
                bestDistance = distance;
            }
        }
        if (best != null || random.nextInt(3) != 0) return best;
        bestDistance = SPREAD_RADIUS * SPREAD_RADIUS;
        for (Entity entity : mob.getNearbyEntities(SPREAD_RADIUS, 4, SPREAD_RADIUS)) {
            if (!(entity instanceof Animals animal) || !healthy(animal) || !plugin.mobs().canSee(mob, animal)) continue;
            double distance = animal.getLocation().distanceSquared(at);
            if (distance < bestDistance) {
                best = animal;
                bestDistance = distance;
            }
        }
        return best;
    }

    private boolean survivorTarget(Player player) {
        return !player.isDead() && plugin.sessions().isSurvivor(player) && !plugin.scenario().inRefuge(player.getLocation())
                && !plugin.protection().isProtected(player);
    }

    // ------------------------------------------------------------------ persistence and rules

    /** Infected animals and incubations resume after a restart or when their chunk loads again. */
    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        if (!plugin.scenario().isScenarioWorld(event.getWorld())) return;
        for (Entity entity : event.getEntities()) resume(entity);
    }

    public void resumeLoaded() {
        World world = plugin.scenario().world();
        if (world == null) return;
        for (LivingEntity entity : world.getLivingEntities()) resume(entity);
    }

    private void resume(Entity entity) {
        if (!(entity instanceof Animals animal)) return;
        Long deadline = animal.getPersistentDataContainer().get(plugin.keys().incubation, PersistentDataType.LONG);
        if (deadline != null) {
            incubating.put(animal.getUniqueId(), deadline);
            return;
        }
        String archetype = plugin.mobs().archetypeOf(animal);
        if (isAnimalKind(archetype) && !plugin.mobs().tracks(animal)) {
            var type = plugin.settings().archetype(archetype);
            if (type != null) configure(animal, type);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (sick(event.getMother()) || sick(event.getFather())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLove(EntityEnterLoveModeEvent event) {
        if (sick(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (sick(event.getEntity())) event.setCancelled(true);
    }

    private boolean sick(Entity entity) {
        return entity != null && (plugin.mobs().isScenarioMob(entity) || entity.getPersistentDataContainer().has(plugin.keys().incubation));
    }

    /** Zombies go for livestock when no survivor is around: the way contamination spreads. */
    public LivingEntity prey(Mob infected) {
        if (!rules().enabled() || random.nextInt(4) != 0) return null;
        for (Entity entity : infected.getNearbyEntities(PREY_RADIUS, 4, PREY_RADIUS)) {
            if (entity instanceof Animals animal && (healthy(animal) || plugin.horses().healthy(animal)) && animal.getPassengers().isEmpty()
                    && plugin.mobs().canSee(infected, animal)) return animal;
        }
        return null;
    }
}
