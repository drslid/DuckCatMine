package org.duckcatmine.apocalypse.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.perception.PersonalNoise;

/** Indexed defences on resident chunks. Crossbows shoot real bolts, laser cannons use line-of-sight pulses. */
public final class TurretService implements Listener {
    public static final double RANGE = 8, DAMAGE = 4;
    public static final int PER_CHUNK = 4;
    private static final long COOLDOWN = 1250;
    private record Position(World world, int x, int y, int z) {
        static Position of(Block block) { return new Position(block.getWorld(), block.getX(), block.getY(), block.getZ()); }
        Location foot() { return new Location(world, x + .5, y, z + .5); }
        Location muzzle() { return new Location(world, x + .5, y + 1.22, z + .5); }
    }
    private static final class Turret {
        final Position pos;
        PlacedBlocks.Placed placed;
        ItemDisplay model;
        LaserModel cannon;
        long nextShot, nextBite;
        void clearVisuals() {
            if (model != null) model.remove();
            if (cannon != null) cannon.remove();
            model = null;
            cannon = null;
        }
        int fired, hits;
        String outcome="none";
        String lastTravel="none";
        Turret(Position pos, PlacedBlocks.Placed placed) { this.pos = pos; this.placed = placed; }
    }
    private record Shot(Location origin, long expires, Turret turret) {}
    private final DuckCatApocalypse plugin;
    private final Map<Position, Turret> turrets = new LinkedHashMap<>();
    private final Map<UUID, Shot> shots = new HashMap<>();
    private final NamespacedKey bolt;
    private int cursor;
    private long activeTicks;

    public TurretService(DuckCatApocalypse plugin) { this.plugin = plugin; bolt = new NamespacedKey(plugin, "turret_bolt"); }
    public void track(Block block, PlacedBlocks.Placed placed) {
        Position pos = Position.of(block);
        Turret turret = turrets.computeIfAbsent(pos, p -> new Turret(p, placed));
        if (!placed.kind().equals(turret.placed.kind())) {
            turret.clearVisuals();
            turret.nextShot = 0;
        }
        turret.placed = placed;
    }
    public void untrack(Block block) { remove(Position.of(block)); }
    private void remove(Position pos) {
        Turret turret = turrets.remove(pos);
        if (turret != null) turret.clearVisuals();
    }
    public boolean canManage(Player player, UUID owner) {
        return player.hasPermission("duckcat.apocalypse.admin") || player.getUniqueId().equals(owner)
                || plugin.teams().sameTeam(player.getUniqueId(), owner);
    }
    public boolean isTurret(Block block) {
        var placed = plugin.placed().get(block);
        return placed != null && ItemRegistry.TURRETS.contains(placed.kind());
    }
    private static boolean flat(Block block) {
        return block.getY() > block.getWorld().getMinHeight() && block.getY() + 1 < block.getWorld().getMaxHeight()
                && block.getRelative(BlockFace.DOWN).getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL)
                && block.getRelative(BlockFace.UP).getType().isAir();
    }
    private static Material base(String kind) {
        if ("laser_red".equals(kind)) return Material.WAXED_COPPER_BLOCK;
        if ("sentry_rocket".equals(kind)) return Material.NETHERITE_BLOCK;
        if ("sentry_bullet".equals(kind)) return Material.RAW_IRON_BLOCK;
        return ItemRegistry.LASER_TURRET_GOLD.equals(kind) ? Material.GOLD_BLOCK : ItemRegistry.LASER_TURRET.equals(kind) ? Material.IRON_BLOCK : Material.DISPENSER;
    }
    public String placementProblem(Block block, String kind) {
        if (LaserCannon.of(kind) != null) {
            if (!flat(block)) return "Pose le canon sur une face supérieure plane et entière, avec un bloc libre au-dessus.";
        } else if (!block.getRelative(BlockFace.DOWN).isSolid() || !block.getRelative(BlockFace.UP).getType().isAir())
            return "Pose la tourelle sur un sol solide, avec un bloc libre au-dessus.";
        if (plugin.placed().count(block.getChunk(), p -> ItemRegistry.TURRETS.contains(p.kind())) >= PER_CHUNK)
            return "Déjà 4 tourelles dans cette zone de 16 × 16 blocs.";
        return null;
    }
    /** Called every five ticks. At most sixteen bases acquire a target per call, with fair rotation. */
    public void tick() {
        long now = System.currentTimeMillis();
        for (var entry : Map.copyOf(shots).entrySet()) {
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (!(entity instanceof Arrow arrow) || !arrow.isValid()) { shots.remove(entry.getKey()); continue; }
            Shot shot = entry.getValue();
            if (now >= shot.expires() || !arrow.getWorld().equals(shot.origin().getWorld()) || arrow.isInBlock()
                    || arrow.getLocation().distanceSquared(shot.origin()) > RANGE * RANGE) {
                shot.turret().lastTravel="age="+arrow.getTicksLived()+" ticking="+arrow.isTicking()+" pos="+arrow.getLocation()+" block="+arrow.isInBlock()+" expired="+(now>=shot.expires());
                arrow.remove(); shots.remove(entry.getKey());
            }
        }
        if (!plugin.scenario().isEnabled() || !plugin.clock().running() || turrets.isEmpty()) return;
        activeTicks += 5;
        List<Turret> snapshot = List.copyOf(turrets.values());
        int searches = 0;
        for (int n = 0; n < snapshot.size() && searches < 16; n++) {
            Turret turret = snapshot.get(Math.floorMod(cursor++, snapshot.size()));
            Position pos = turret.pos;
            if (pos.world() != plugin.scenario().world() || !pos.world().isChunkLoaded(pos.x() >> 4, pos.z() >> 4)) { remove(pos); continue; }
            Block block = pos.world().getBlockAt(pos.x(), pos.y(), pos.z());
            String kind = turret.placed.kind();
            if (!turret.placed.equals(plugin.placed().get(block))) { remove(pos); continue; }
            if (block.getType() != base(kind)) { plugin.placed().remove(block); continue; }
            var laser = LaserCannon.of(kind);
            if (laser != null) {
                if (activeTicks >= turret.nextBite && bite(turret,block,laser)) continue;
                if (operate(turret, block, laser)) searches++;
                continue;
            }
            if (turret.model == null || !turret.model.isValid()) turret.model = crossbow(pos.muzzle());
            if (turret.placed.data() != 0 || now < turret.nextShot
                    || !plugin.generators().supplied(block, turret.placed.owner())) continue;
            searches++;
            LivingEntity target = target(pos.muzzle(), null, RANGE, Bukkit.getPlayer(turret.placed.owner()));
            if (target == null) continue;
            turret.nextShot = now + COOLDOWN;
            shoot(turret, target, now);
        }
    }

    /** A paused or recharging cannon does not consume a target search from this batch. */
    // Bit 0 retains the original pause switch. Higher bits store damage across unloads.
    private boolean bite(Turret turret, Block block, LaserCannon model) {
        turret.nextBite=activeTicks+20;
        var center=block.getLocation().add(.5,.5,.5);
        for(var mob:block.getWorld().getNearbyEntitiesByType(Mob.class,center,1.8)) {
            if(!plugin.mobs().isScenarioMob(mob) || mob.isDead() || !mob.hasLineOfSight(center.clone().add(0,.6,0))) continue;
            var old=turret.placed;
            int hp=switch(model) {case VIGILE -> 60;case AURORE -> 90;case ORAGE -> 120;case PULSAR -> 150;case HELIOS -> 180;};
            int data=old.data()+10;
            block.getWorld().playSound(center,Sound.BLOCK_ANVIL_LAND,.3f,1.4f);
            if((data>>1)>=hp) {
                plugin.placed().remove(block);
                block.setType(Material.AIR,false);
                return true;
            }
            plugin.placed().put(block,new PlacedBlocks.Placed(old.kind(),old.owner(),data));
            break;
        }
        return false;
    }

    private boolean operate(Turret turret, Block block, LaserCannon laser) {
        if (!flat(block)) {
            turret.clearVisuals();
            return false;
        }
        Location foot = turret.pos.foot();
        Location pivot = foot.clone().add(0, LaserModel.PIVOT, 0);
        if (turret.cannon == null || !turret.cannon.valid()) {
            turret.clearVisuals();
            turret.cannon = new LaserModel(pivot, laser == LaserCannon.PULSAR || laser == LaserCannon.HELIOS);
        }
        boolean active = (turret.placed.data() & 1) == 0;
        turret.cannon.power(active);
        if (!active || activeTicks < turret.nextShot) return false;
        Player owner = Bukkit.getPlayer(turret.placed.owner());
        if (!plugin.sessions().canAssist(owner)) owner = null;
        LivingEntity enemy = target(pivot, foot, LaserCannon.RANGE, owner);
        if (enemy == null) return true;
        turret.nextShot = activeTicks + laser.ticks;
        var end = aim(enemy);
        turret.cannon.aim(pivot.clone().setDirection(end.toVector().subtract(pivot.toVector())));
        laser.beam(pivot, end);
        turret.fired++;
        double before = enemy.getHealth();
        laser.fire(plugin, pivot, enemy, owner);
        if(laser==LaserCannon.ORAGE) for(var other:block.getWorld().getNearbyEntitiesByType(Mob.class,end,3)) {
            if(other!=enemy && plugin.mobs().isScenarioMob(other) && plugin.bags().canTargetCarrier(owner,other)
                    && other.hasLineOfSight(end)) other.damage(9);
        }
        if (enemy.isDead() || enemy.getHealth() < before) turret.hits++;
        plugin.noise().emit(pivot, 6, null);
        return true;
    }

    /** Feet-to-base distance includes a target exactly 20 blocks away on level ground.
     * Sight is checked independently, from the optical axis to the target's body. */
    private LivingEntity target(Location origin, Location base, double range, Player owner) {
        Location centre = base == null ? origin : base;
        LivingEntity best = null;
        double nearest = range * range;
        for (Entity entity : origin.getWorld().getNearbyEntities(centre, range, range, range)) {
            if (!(entity instanceof Mob living) || !living.isValid() || living.isDead() || living.isInvulnerable()
                    || !plugin.mobs().isScenarioMob(living) || !plugin.bags().canTargetCarrier(owner, living)) continue;
            Location aim = aim(living);
            double distance = centre.distanceSquared(base == null ? aim : living.getLocation());
            if (distance > nearest || !loadedRay(origin, aim)) continue;
            var ray = aim.toVector().subtract(origin.toVector());
            double length = ray.length();
            if (length < .01 || origin.getWorld().rayTraceBlocks(origin, ray.normalize(), length,
                    org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
            nearest = distance;
            best = living;
        }
        return best;
    }

    /** Check every crossed chunk, including a very short segment beside a chunk corner. */
    private static boolean loadedRay(Location from, Location to) {
        int x = from.getBlockX() >> 4, z = from.getBlockZ() >> 4;
        int tx = to.getBlockX() >> 4, tz = to.getBlockZ() >> 4;
        int sx = Integer.compare(tx, x), sz = Integer.compare(tz, z);
        while (from.getWorld().isChunkLoaded(x, z)) {
            if (x == tx && z == tz) return true;
            double crossX = x == tx ? Double.POSITIVE_INFINITY
                    : ((x + (sx > 0 ? 1 : 0)) * 16 - from.getX()) / (to.getX() - from.getX());
            double crossZ = z == tz ? Double.POSITIVE_INFINITY
                    : ((z + (sz > 0 ? 1 : 0)) * 16 - from.getZ()) / (to.getZ() - from.getZ());
            if (crossX <= crossZ) x += sx;
            if (crossZ <= crossX) z += sz;
        }
        return false;
    }

    public boolean hasVisual(Block block) {
        Turret turret=turrets.get(Position.of(block));
        return turret != null && (turret.model != null && turret.model.isValid()
                || turret.cannon != null && turret.cannon.valid());
    }
    /** Diagnostic on demand; no logging or extra scans in the combat loop. */
    public String diagnostics(Block base) {
        Turret t=turrets.get(Position.of(base));
        if(t==null) return "unindexed";
        boolean laser = t.cannon != null;
        Location origin = laser ? t.pos.foot().add(0, LaserModel.PIVOT, 0) : t.pos.muzzle();
        double range = laser ? LaserCannon.RANGE : RANGE;
        List<String> seen=new ArrayList<>();
        for(Entity e:origin.getWorld().getNearbyEntities(origin,range,range,range)) if(e instanceof LivingEntity living) {
            Location end=aim(living); double distance=end.distance(origin);
            var hit=distance<.01 || !loadedRay(origin,end)?null:origin.getWorld().rayTraceBlocks(origin,end.toVector().subtract(origin.toVector()).normalize(),distance,org.bukkit.FluidCollisionMode.NEVER,true);
            seen.add(e.getType()+" "+e.getUniqueId()+" enemy="+plugin.mobs().isScenarioMob(e)+" d="+distance+" valid="+e.isValid()+" ticking="+e.isTicking()+" hp="+living.getHealth()+" loaded="+loadedRay(origin,end)+" wall="+(hit==null?"none":hit.getHitBlock()));
        }
        List<String> bolts=new ArrayList<>();
        for(var e:shots.entrySet()) if(e.getValue().turret()==t) {
            Entity arrow=Bukkit.getEntity(e.getKey());
            bolts.add(arrow==null?"missing":arrow.getLocation()+" v="+arrow.getVelocity()+" age="+arrow.getTicksLived()+" ticking="+arrow.isTicking());
        }
        return "fired="+t.fired+" hits="+t.hits+" outcome="+t.outcome+" last="+t.lastTravel+" near="+seen+" bolts="+bolts;
    }
    private static Location aim(LivingEntity entity) { return entity.getLocation().add(0, Math.min(1, entity.getHeight() * .55), 0); }
    private void shoot(Turret turret, LivingEntity target, long now) {
        Location origin = turret.pos.muzzle();
        var direction = aim(target).toVector().subtract(origin.toVector()).normalize();
        Location facing = origin.clone().setDirection(direction);
        turret.model.setRotation(facing.getYaw(), facing.getPitch());
        Arrow arrow = origin.getWorld().spawnArrow(origin.clone().add(direction.clone().multiply(.35)), direction, 1.6f, 0);
        arrow.setGravity(false);
        arrow.setCritical(false);
        arrow.setDamage(2);
        arrow.setKnockbackStrength(0);
        arrow.setPersistent(false);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        Player owner = Bukkit.getPlayer(turret.placed.owner());
        if (owner != null && plugin.sessions().isSurvivor(owner) && owner.getWorld().equals(origin.getWorld())) arrow.setShooter(owner);
        // setShooter may reset pickup behaviour: explicitly keep automatic bolts unrecoverable.
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.getPersistentDataContainer().set(bolt, PersistentDataType.BOOLEAN, true);
        shots.put(arrow.getUniqueId(), new Shot(origin, now + 1500, turret));
        turret.fired++;
        origin.getWorld().playSound(origin, Sound.ITEM_CROSSBOW_SHOOT, .7f, 1.15f);
        plugin.noise().emit(origin, 8, owner, PersonalNoise.Kind.TURRET);
    }

    public boolean isLaserHit(EntityDamageEvent event) {
        return LaserCannon.isPulse(event.getDamageSource());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPulse(EntityDamageEvent event) {
        LaserCannon.calibrate(event);
    }

    private static ItemDisplay crossbow(Location at) {
        ItemStack item = ItemStack.of(Material.CROSSBOW);
        CrossbowMeta meta = (CrossbowMeta) item.getItemMeta();
        meta.addChargedProjectile(ItemStack.of(Material.ARROW));
        item.setItemMeta(meta);
        return at.getWorld().spawn(at, ItemDisplay.class, display -> {
            display.setItemStack(item);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateX((float) Math.PI / 2), new Vector3f(1.15f), new Quaternionf()));
            display.setPersistent(false); display.setInvulnerable(true); display.setGravity(false);
            display.setTeleportDuration(5); display.setInterpolationDuration(5); display.setViewRange(1f);
        });
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow) || !arrow.getPersistentDataContainer().has(bolt)) return;
        Shot shot = shots.get(arrow.getUniqueId());
        if (shot != null) { shot.turret().hits++; shot.turret().outcome=event.getEntity().getType()+" cancelled="+event.isCancelled(); }
        if (shot == null || !(event.getEntity() instanceof LivingEntity target) || !plugin.mobs().isScenarioMob(target)
                || !target.getWorld().equals(shot.origin().getWorld()) || aim(target).distanceSquared(shot.origin()) > RANGE * RANGE
                || !plugin.scenario().isEnabled()) {
            event.setCancelled(true); arrow.remove(); return;
        }
        if (!event.isCancelled()) event.setDamage(DAMAGE);
    }
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || !isTurret(event.getClickedBlock())) return;
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        if (!event.getPlayer().getInventory().getItemInMainHand().isEmpty()) return;
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        var placed = plugin.placed().get(event.getClickedBlock());
        if (!plugin.sessions().canAssist(event.getPlayer())) return;
        LaserCannon laser = LaserCannon.of(placed.kind());
        String label = laser == null ? "Mini-arbalète" : laser.name;
        int range = laser == null ? (int) RANGE : LaserCannon.RANGE;
        if (!canManage(event.getPlayer(), placed.owner())) { Text.info(event.getPlayer(), label + " · portée " + range + " blocs · propriété d'une autre équipe."); return; }
        int paused = (placed.data() ^ 1) & 1;
        plugin.placed().put(event.getClickedBlock(), new PlacedBlocks.Placed(placed.kind(), placed.owner(), placed.data() ^ 1));
        if (paused == 0 && laser != null && !flat(event.getClickedBlock())) {
            Text.info(event.getPlayer(), label + " · Rétablis le socle plat et dégage le bloc au-dessus.");
            return;
        }
        if (paused == 0 && laser == null && !plugin.generators().supplied(event.getClickedBlock(), placed.owner())) {
            Text.info(event.getPlayer(), label + " · En attente du courant de l’équipe.");
            return;
        }
        Text.good(event.getPlayer(), paused == 0 ? label + " en service · portée " + range + " blocs." : label + " en pause. Clic droit main vide pour reprendre.");
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent event) {
        if (!isTurret(event.getBlock())) return;
        ItemStack item = plugin.items().create(plugin.placed().get(event.getBlock()).kind(),1);
        plugin.placed().remove(event.getBlock());
        event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation().add(.5,.5,.5),item);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) { if (isTurret(event.getBlock())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getHolder(false) instanceof BlockInventoryHolder holder && isTurret(holder.getBlock())) event.setCancelled(true);
    }
    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent event) {
        for (var inventory : List.of(event.getSource(), event.getDestination()))
            if (inventory.getHolder(false) instanceof BlockInventoryHolder holder && isTurret(holder.getBlock())) { event.setCancelled(true); return; }
    }
    public void close() {
        for (var turret : List.copyOf(turrets.values())) turret.clearVisuals();
        for (UUID id : List.copyOf(shots.keySet())) { Entity arrow = Bukkit.getEntity(id); if (arrow != null) arrow.remove(); }
        turrets.clear(); shots.clear();
    }
    public int count() { return turrets.size(); }
}
