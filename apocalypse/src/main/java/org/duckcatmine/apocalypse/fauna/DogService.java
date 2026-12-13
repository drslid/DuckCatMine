package org.duckcatmine.apocalypse.fauna;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.mobs.Appearance;

/**
 * Stray dogs roam the streets now and then; meat or a bone wins one over. A tamed dog follows its survivor (right click:
 * sit / follow, vanilla), attacks the infected nearby, and the infected never attack it.
 */
public final class DogService implements Listener {
    private static final Set<Material> TREATS = Set.of(Material.BONE, Material.BEEF, Material.COOKED_BEEF, Material.PORKCHOP,
            Material.COOKED_PORKCHOP, Material.CHICKEN, Material.COOKED_CHICKEN, Material.MUTTON, Material.COOKED_MUTTON,
            Material.RABBIT, Material.COOKED_RABBIT, Material.ROTTEN_FLESH);
    private static final int MAX_STRAYS = 6;
    private final DuckCatApocalypse plugin;
    private final NamespacedKey key;
    private final Map<UUID, Long> nextGrowl = new HashMap<>();
    private final Map<UUID, Long> nextSearch = new HashMap<>();
    private final Map<UUID, DogTrail> trails = new HashMap<>();

    public DogService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "companion");
    }

    public boolean isDog(Entity entity) {
        return entity instanceof Wolf wolf && plugin.scenario().isScenarioWorld(wolf.getWorld())
                && (wolf.isTamed() || wolf.getPersistentDataContainer().has(key, PersistentDataType.BYTE))
                && !plugin.mobs().isScenarioMob(wolf) && !wolf.getPersistentDataContainer().has(plugin.keys().incubation);
    }

    private boolean playing(Player player) {
        return player != null && player.isOnline() && !player.isDead() && player.getGameMode() == GameMode.SURVIVAL
                && plugin.sessions().isSurvivor(player) && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player);
    }

    /** A rig hides its vanilla body even in daylight. That visual trick is not Smiler camouflage. */
    static boolean warning(String kind, double distanceSquared, boolean night, boolean invisible) {
        return distanceSquared < 20 * 20 && ("stalker".equals(kind) || "smiler".equals(kind) && (night || invisible));
    }

    private boolean danger(Wolf wolf) {
        boolean night = !wolf.getWorld().isDayTime() || plugin.threat().eclipse();
        Location here = wolf.getLocation();
        for (Entity near : wolf.getNearbyEntities(20, 20, 20)) {
            if (!(near instanceof Mob mob) || mob.isDead()) continue;
            String kind = plugin.mobs().archetypeOf(mob);
            if (!("stalker".equals(kind) || "smiler".equals(kind)) || plugin.mobs().repelled(mob)) continue;
            boolean hidden = mob.hasPotionEffect(PotionEffectType.INVISIBILITY)
                    || mob.isInvisible() && !plugin.horrorModels().active(mob);
            if (warning(kind, here.distanceSquared(mob.getLocation()), night, hidden)) return true;
        }
        return false;
    }

    private void alert(Wolf wolf, long now) {
        UUID id = wolf.getOwnerUniqueId();
        if (id == null || nextGrowl.containsKey(id)) return;
        Player owner = plugin.getServer().getPlayer(id);
        if (!playing(owner) || !wolf.getWorld().equals(owner.getWorld()) || plugin.scenario().inRefuge(owner.getLocation())
                || wolf.getLocation().distanceSquared(owner.getLocation()) > 16 * 16 || !danger(wolf)) return;
        nextGrowl.put(id, now + 10_000);
        owner.playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, SoundCategory.NEUTRAL, .55f, .8f);
    }

    /** Once a second: tamed dogs go for the closest infected; now and then a stray appears near a survivor. */
    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) return;
        long now = plugin.clock().now();
        nextGrowl.values().removeIf(until -> until <= now);
        nextSearch.values().removeIf(until -> until <= now);
        int strays = 0;
        for (Wolf wolf : world.getEntitiesByClass(Wolf.class)) {
            if (!isDog(wolf)) continue;
            if (!wolf.isTamed()) {
                strays++;
                if (world.getPlayers().stream().noneMatch(p -> p.getLocation().distanceSquared(wolf.getLocation()) < 160 * 160)) wolf.remove();
                continue;
            }
            if (wolf.isDead()) continue;
            clearForbiddenTarget(wolf);
            if (plugin.scenario().inRefuge(wolf.getLocation())) continue;
            alert(wolf, now);
            if (wolf.isSitting() || (wolf.getTarget() != null && !wolf.getTarget().isDead())) continue;
            LivingEntity prey = null;
            double best = 12 * 12;
            for (Entity near : wolf.getNearbyEntities(12, 5, 12)) {
                if (!(near instanceof LivingEntity living) || living.isDead() || !plugin.mobs().isScenarioMob(near)
                        || plugin.bags().isCarrier(living) || plugin.scenario().inRefuge(living.getLocation())) continue;
                double d = near.getLocation().distanceSquared(wolf.getLocation());
                if (d < best && wolf.hasLineOfSight(near)) { best = d; prey = living; }
            }
            if (prey != null) wolf.setTarget(prey);
        }
        if (strays >= MAX_STRAYS) return;
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().isSurvivor(player) || plugin.scenario().inRefuge(player.getLocation())
                    || ThreadLocalRandom.current().nextInt(240) != 0) continue;
            if (!player.getNearbyEntities(48, 16, 48).stream().filter(this::isDog).allMatch(e -> ((Wolf) e).isTamed())) continue;
            Location spot = spot(player.getLocation());
            if (spot == null) continue;
            world.spawn(spot, Wolf.class, wolf -> {
                wolf.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
                wolf.setRemoveWhenFarAway(false);
            });
            return;
        }
    }

    public void guideTick() {
        if (!plugin.scenario().isEnabled() || !plugin.clock().running()) {
            stop();
            return;
        }
        if (trails.isEmpty()) return;
        long now = plugin.clock().now();
        trails.entrySet().removeIf(entry -> {
            Wolf wolf = entry.getValue().wolf(plugin);
            Player owner = plugin.getServer().getPlayer(entry.getKey());
            if (playing(owner) && isDog(wolf) && entry.getValue().guide(plugin, owner, wolf, now)) return false;
            DogTrail.halt(wolf);
            return true;
        });
    }

    public void stop() {
        for (DogTrail trail : trails.values()) DogTrail.halt(trail.wolf(plugin));
        trails.clear();
        nextSearch.clear();
        nextGrowl.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        DogTrail trail = trails.remove(event.getPlayer().getUniqueId());
        if (trail != null) DogTrail.halt(trail.wolf(plugin));
    }

    private void command(Player player, Wolf wolf) {
        UUID id = player.getUniqueId();
        if (!id.equals(wolf.getOwnerUniqueId())) {
            Text.warn(player, "Seul son maître peut lui confier une piste.");
            return;
        }
        if (plugin.scenario().inRefuge(player.getLocation()) || plugin.scenario().inRefuge(wolf.getLocation())) {
            Text.info(player, "Sors du Refuge avec ton chien pour chercher une cache.");
            return;
        }
        if (nextSearch.containsKey(id)) return;
        long now = plugin.clock().now();
        nextSearch.put(id, now + 3_000);
        Location target = plugin.search().nearestUnsearched(player, wolf.getLocation());
        if (target == null) {
            Text.info(player, "Ton chien ne trouve aucune piste à proximité.");
            return;
        }
        DogTrail previous = trails.put(id, new DogTrail(plugin, player, wolf, target, now));
        if (previous != null) DogTrail.halt(previous.wolf(plugin));
        wolf.setSitting(false);
        Text.good(player, "Ton chien a flairé une cache. Suis-le ou assieds-le pour arrêter la recherche.");
    }

    private Location spot(Location near) {
        World world = near.getWorld();
        for (int attempt = 0; attempt < 6; attempt++) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2), distance = 16 + ThreadLocalRandom.current().nextDouble(12);
            int x = (int) Math.floor(near.getX() + Math.cos(angle) * distance), z = (int) Math.floor(near.getZ() + Math.sin(angle) * distance);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Block ground = world.getBlockAt(x, y, z);
            if (!ground.getType().isSolid() || ground.isLiquid() || Math.abs(y + 1 - near.getY()) > 6) continue;
            Location at = new Location(world, x + 0.5, y + 1, z + 0.5);
            if (!plugin.scenario().inRefuge(at)) return at;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFeed(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Wolf wolf) || !isDog(wolf)) return;
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (wolf.isTamed() && hand.getType() != Material.BONE) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND || !playing(player) || wolf.isDead()
                || !plugin.scenario().isEnabled() || !plugin.clock().running() || plugin.items().isScenarioItem(hand)) return;
        if (wolf.isTamed()) {
            command(player, wolf);
            return;
        }
        if (!TREATS.contains(hand.getType())) {
            Text.info(player, "Un chien errant. Donne-lui de la viande ou un os pour l'apprivoiser.");
            return;
        }
        hand.setAmount(hand.getAmount() - 1);
        player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
        if (ThreadLocalRandom.current().nextInt(3) != 0) {
            wolf.getWorld().spawnParticle(Particle.SMOKE, wolf.getLocation().add(0, 0.8, 0), 6, 0.2, 0.2, 0.2, 0.01);
            Text.info(player, "Il mange, mais reste méfiant. Encore un peu.");
            return;
        }
        wolf.setOwner(player);
        wolf.setTamed(true);
        wolf.setSitting(false);
        wolf.getWorld().spawnParticle(Particle.HEART, wolf.getLocation().add(0, 1, 0), 6, 0.3, 0.3, 0.3, 0);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.1f);
        Text.good(player, "Ton chien te protège. Clic droit avec un os pour pister une cache, à main vide pour l’asseoir ou le rappeler.");
        Text.info(player, "Accroupi, clic droit à main vide pour les sacoches.");
    }

    /** Paper's direct setTarget API can bypass targeting events. Also recheck the active goal. */
    private void clearForbiddenTarget(Wolf wolf) {
        if (forbidden(wolf, wolf.getTarget())) wolf.setTarget(null);
    }

    /** Native retaliation must respect PvP even when the owner leaves, switches teams or returns to the refuge. */
    private boolean forbidden(Entity attacker, Entity target) {
        if (target == null || !(attacker instanceof Wolf wolf) || !isDog(wolf)) return false;
        if (plugin.bags().isCarrier(target)) return true;
        if (!(target instanceof Player victim)) return false;
        UUID id = wolf.getOwnerUniqueId();
        if (id == null || id.equals(victim.getUniqueId())) return true;
        Player owner = plugin.getServer().getPlayer(id);
        return !plugin.scenario().isEnabled() || !plugin.clock().running() || !playing(owner) || !playing(victim)
                || plugin.scenario().inRefuge(wolf.getLocation()) || plugin.protection().isProtected(victim)
                || !plugin.teams().canHarm(owner, victim);
    }

    /** The infected ignore dogs. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (forbidden(event.getEntity(), event.getTarget())
                || isDog(event.getTarget()) && plugin.mobs().isScenarioMob(event.getEntity())) event.setCancelled(true);
    }

    /** ...and cannot hurt (or contaminate) them. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) damager = shooter;
        if (forbidden(damager, event.getEntity())) event.setCancelled(true);
        if (!isDog(event.getEntity())) return;
        if (plugin.mobs().isScenarioMob(damager) || damager instanceof Mob && !(damager instanceof Wolf)) event.setCancelled(true);
    }

    /** Disposable Paper instance only. The actual walk starts after a physics tick in HorrorSelfTest. */
    public String selfTest(Location base) {
        World world = base.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test du chien réservé à une ville vide");
        Location here = base.getBlock().getLocation().add(.5, 0, .5);
        int sign = Math.floorMod(here.getBlockX(), 16) < 8 ? 1 : -1;
        Location goal = here.clone().add(6 * sign, .5, 0);
        var touched = new java.util.LinkedHashMap<Block, org.bukkit.block.data.BlockData>();
        Wolf wolf = null;
        Mob stalker = null;
        try {
            for (int i = 0; i <= 6; i++) {
                Block floor = here.clone().add(sign * i, -1, 0).getBlock();
                if (!floor.isEmpty() || !floor.getRelative(0, 1, 0).isEmpty()) throw new IllegalStateException("Zone de test occupée");
                touched.put(floor, floor.getBlockData());
                floor.setType(Material.STONE, false);
            }
            wolf = world.spawn(here, Wolf.class, w -> {
                w.setAdult();
                w.setTamed(true);
                w.setSitting(false);
                w.setPersistent(false);
            });
            if (!isDog(wolf)) throw new IllegalStateException("Chien apprivoisé ignoré");
            wolf.getPersistentDataContainer().set(plugin.keys().incubation, PersistentDataType.LONG, 1L);
            if (isDog(wolf)) throw new IllegalStateException("Loup contaminé accepté");
            wolf.getPersistentDataContainer().remove(plugin.keys().incubation);
            stalker = plugin.mobs().spawn("stalker", Appearance.CITIZEN, here.clone().add(0, 19, 0));
            if (stalker == null || !danger(wolf)) throw new IllegalStateException("Traqueur non détecté à 19 blocs");
            stalker.teleport(here.clone().add(0, 20, 0));
            if (danger(wolf)) throw new IllegalStateException("Alerte à 20 blocs");
            stalker.getPersistentDataContainer().set(plugin.keys().carrierBag, PersistentDataType.STRING, "selftest-dog");
            if (new EntityTargetLivingEntityEvent(wolf, stalker,
                    EntityTargetLivingEntityEvent.TargetReason.OWNER_ATTACKED_TARGET).callEvent())
                throw new IllegalStateException("Riposte sur un Revenant autorisée");
            wolf.setTarget(stalker);
            double before = stalker.getHealth();
            stalker.damage(1, wolf);
            clearForbiddenTarget(wolf);
            if (wolf.getTarget() != null || stalker.getHealth() != before)
                throw new IllegalStateException("Le chien a pu s’attaquer à un Revenant");
            touched.put(goal.getBlock(), goal.getBlock().getBlockData());
            goal.getBlock().setType(Material.BARREL, false);
            if (!DogTrail.visible(wolf, goal)) throw new IllegalStateException("Tonneau invisible sur un trajet libre");
            Block wall = here.clone().add(2 * sign, 0, 0).getBlock();
            touched.put(wall, wall.getBlockData());
            wall.setType(Material.BRICKS, false);
            if (DogTrail.visible(wolf, goal)) throw new IllegalStateException("Détection à travers le mur");
            return "Loup sain, Traqueur à 19 blocs, limite stricte à 20, Revenant ignoré, cache derrière le mur masquée";
        } finally {
            if (stalker != null) {
                plugin.mobs().forget(stalker.getUniqueId());
                stalker.remove();
            }
            if (wolf != null) wolf.remove();
            touched.forEach((block, data) -> block.setBlockData(data, false));
        }
    }
}
