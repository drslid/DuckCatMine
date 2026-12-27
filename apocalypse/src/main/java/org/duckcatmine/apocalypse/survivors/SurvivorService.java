package org.duckcatmine.apocalypse.survivors;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.InfectedAudio;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.survival.FieldSearch;


/** Civilians flee on sight. Keep old role and follower keys for saved entities. */
public final class SurvivorService implements Listener {
    public enum Role {
        ENGINEER("Ingénieur", "Ingénieure", 0xE67E22),
        SCIENTIST("Scientifique", "Scientifique", 0xF4F6F7),
        GUARD("Garde", "Garde", 0x1F3A5F),
        EXPLORER("Explorateur", "Exploratrice", 0x8E7B56),
        COOK("Cuisinier", "Cuisinière", 0xF2EFE6);
        final String male, female;
        final int color;
        Role(String male, String female, int color) { this.male = male; this.female = female; this.color = color; }
        public String id() { return name().toLowerCase(Locale.ROOT); }
        public String label(boolean woman) { return woman ? female : male; }
        Appearance infectedLook() { return this == COOK ? Appearance.FARMER : Appearance.valueOf(name()); }
        String skin() { return this == COOK ? SCIENTIST.id() : id(); }
        static Role of(String id) { for (Role r : values()) if (r.id().equals(id)) return r; return null; }
    }
    public record Info(String id, String name, String role, String owner, String state, int x, int y, int z, long expiresAt) {
        /** Loaded NPCs check proximity themselves. A stale record must not block all further radio calls. */
        boolean expired(long now) {
            return owner == null && now >= expiresAt;
        }
    }
    private static final String[] MEN = {"Hugo", "Karim", "Léo", "Mathis", "Yanis", "Bastien", "Malik", "Théo", "Samuel", "Nolan"};
    private static final String[] WOMEN = {"Léa", "Inès", "Chloé", "Sarah", "Manon", "Yasmine", "Clara", "Jade", "Nadia", "Emma"};
    public static final long INCUBATION_MS = 10_000, WAITING_MS = 1_200_000;
    private final Map<UUID,Long> screams = new HashMap<>();
    private static final Gson GSON = new Gson();

    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final NamespacedKey role, owner, name, woman, state, until, follow, expires;
    private final Map<String, Info> registry = new LinkedHashMap<>();
    private long nextCall, seconds;
    private boolean calling;
    public SurvivorService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        role = key("survivor_role"); owner = key("survivor_owner"); name = key("survivor_name"); woman = key("survivor_woman");
        state = key("survivor_state"); until = key("survivor_until");
        follow = key("survivor_follow"); expires = key("survivor_expires");
    }

    private NamespacedKey key(String id) { return new NamespacedKey(plugin, id); }

    public void load() {
        try {
            String stored = plugin.database().call(c -> Store.meta(c, "survivors"));
            if (stored != null) for (Info info : GSON.<List<Info>>fromJson(stored, new TypeToken<List<Info>>() {}.getType())) {
                // Older snapshots omitted the waiting deadline. Give them one last full interval to be rescued.
                if (info.owner() == null && info.expiresAt() == 0)
                    info = new Info(info.id(), info.name(), info.role(), null, info.state(), info.x(), info.y(), info.z(),
                            plugin.clock().now() + WAITING_MS);
                registry.put(info.id(), info);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Registre des survivants illisible : " + e.getMessage());
        }
    }

    private void persist() {
        String json = GSON.toJson(new ArrayList<>(registry.values()));
        plugin.database().submit(c -> { Store.putMeta(c, "survivors", json); return null; });
    }

    /** The archived world owns the old NPCs. Do not write their IDs back at shutdown. */
    public void resetTerrain() { registry.clear(); }

    public List<Info> snapshot() { return List.copyOf(registry.values()); }

    public boolean isSurvivor(Entity entity) {
        return entity instanceof Mannequin && entity.getPersistentDataContainer().has(role);
    }

    /** Called at the door, including immediately after a rescue, before the next walking tick. */
    public List<Mannequin> followers(UUID leader, Location door) {
        return door.getWorld().getNearbyEntitiesByType(Mannequin.class, door, 12, 4, 12).stream()
                .filter(m -> !m.isInsideVehicle() && follows(m, leader) && m.getLocation().distanceSquared(door) <= 144)
                .sorted(Comparator.comparingDouble((Mannequin m) -> m.getLocation().distanceSquared(door))
                        .thenComparing(Entity::getUniqueId))
                .toList();
    }

    public boolean follows(Mannequin m, UUID leader) {
        var data = m.getPersistentDataContainer();
        return isSurvivor(m) && m.isValid() && !m.isDead() && leader.equals(ownerOf(m))
                && Boolean.TRUE.equals(data.get(follow, PersistentDataType.BOOLEAN))
                && !"away".equals(data.get(state, PersistentDataType.STRING));
    }

    // ------------------------------------------------------------------ appearance

    private Mannequin create(Location at, Role kind, boolean female, boolean infected) {
        String first = female ? WOMEN[random.nextInt(WOMEN.length)] : MEN[random.nextInt(MEN.length)];
        return at.getWorld().spawn(at, Mannequin.class, m -> {
            var data = m.getPersistentDataContainer();
            data.set(role, PersistentDataType.STRING, kind.id());
            data.set(name, PersistentDataType.STRING, first);
            data.set(woman, PersistentDataType.BOOLEAN, female);
            data.set(state, PersistentDataType.STRING, infected ? "infected" : "idle");
            if (infected) data.set(until, PersistentDataType.LONG, plugin.clock().now() + INCUBATION_MS);
            data.set(expires, PersistentDataType.LONG, plugin.clock().now() + WAITING_MS);
            if (random.nextInt(5)==0) {
                data.set(key("child"),PersistentDataType.BOOLEAN,true);
                m.getAttribute(Attribute.SCALE).setBaseValue(.68);
            }
            m.setPersistent(true);
            m.setRemoveWhenFarAway(false);
            var health = m.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) health.setBaseValue(30);
            m.setHealth(30);
            dress(m);
        });
    }

    private void dress(Mannequin m) {
        Role kind = roleOf(m);
        if (kind == null) return;
        boolean sick = "infected".equals(m.getPersistentDataContainer().get(state, PersistentDataType.STRING));
        boolean female = Boolean.TRUE.equals(m.getPersistentDataContainer().get(woman, PersistentDataType.BOOLEAN));
        m.setProfile(ResolvableProfile.resolvableProfile().skinPatch(p -> p
                .body(Key.key("duckcatmine", "entity/survivor/" + kind.skin() + (sick ? "_infected" : "")))
                .model(female ? org.bukkit.profile.PlayerTextures.SkinModel.SLIM : org.bukkit.profile.PlayerTextures.SkinModel.CLASSIC)).build());
        var eq = m.getEquipment();
        eq.setChestplate(leather(Material.LEATHER_CHESTPLATE, sick ? 0x6B8E23 : kind.color));
        switch (kind) {
            case ENGINEER -> eq.setHelmet(leather(Material.LEATHER_HELMET, 0xF1C40F));
            case GUARD -> eq.setHelmet(ItemStack.of(Material.CHAINMAIL_HELMET));
            case EXPLORER -> eq.setHelmet(leather(Material.LEATHER_HELMET, 0x7B5B3A));
            case COOK -> eq.setHelmet(leather(Material.LEATHER_HELMET, 0xFFFFFF));
            default -> eq.setHelmet(null);
        }
        m.customName(Component.text(nameOf(m) + " · " + kind.label(female) + (sick ? " (mordu" + (female ? "e" : "") + ")" : ""),
                sick ? NamedTextColor.RED : NamedTextColor.GREEN));
        m.setCustomNameVisible(true);
    }

    private static ItemStack leather(Material material, int rgb) {
        ItemStack stack = ItemStack.of(material);
        stack.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(Color.fromRGB(rgb)));
        return stack;
    }

    private Role roleOf(Entity e) { return Role.of(e.getPersistentDataContainer().get(role, PersistentDataType.STRING)); }
    private String nameOf(Entity e) { return e.getPersistentDataContainer().getOrDefault(name, PersistentDataType.STRING, "Survivant"); }
    private UUID ownerOf(Entity e) {
        String id = e.getPersistentDataContainer().get(owner, PersistentDataType.STRING);
        return id == null ? null : UUID.fromString(id);
    }
    private boolean female(Entity e) { return Boolean.TRUE.equals(e.getPersistentDataContainer().get(woman, PersistentDataType.BOOLEAN)); }
    private String label(Entity e) { Role r = roleOf(e); return nameOf(e) + (r == null ? "" : " (" + r.label(female(e)).toLowerCase(Locale.ROOT) + ")"); }

    /** Stand-in for a rescued follower in the isolated vehicle tests. */
    public Mannequin trialFollower(Location at, UUID leader) {
        Mannequin m = create(at, Role.ENGINEER, false, false);
        enlist(m, leader);
        return m;
    }

    private void enlist(Mannequin m, UUID leader) {
        m.getPersistentDataContainer().set(owner, PersistentDataType.STRING, leader.toString());
        m.getPersistentDataContainer().set(follow, PersistentDataType.BOOLEAN, true);
    }

    /** Exercise real block shapes and mannequin movement in the disposable Paper world. */
    public String trialRoute(Location at) {
        var world=at.getWorld();
        var changed=new ArrayList<org.bukkit.block.Block>();
        Mannequin m=null;
        try {
            for (int x=0;x<=7;x++) for (int z=0;z<=3;z++) for (int y=-1;y<=4;y++) {
                var block=at.getBlock().getRelative(x,y,z);
                if (!block.getType().isAir()) throw new IllegalStateException("Zone de test de l’escorte occupée");
                if (y==-1 && x<=3 || x==2 && y>=0 && y<=2 || x>=6 && z==2 && y==1) {
                    changed.add(block);
                    block.setType(Material.STONE,false);
                }
            }
            for (int i=0;i<2;i++) {
                var stair=at.getBlock().getRelative(4+i,i,2);
                changed.add(stair);
                var shape=(org.bukkit.block.data.type.Stairs)Material.OAK_STAIRS.createBlockData();
                shape.setFacing(BlockFace.EAST);
                stair.setBlockData(shape,false);
                var door=(org.bukkit.block.data.type.Door)Material.OAK_DOOR.createBlockData();
                door.setFacing(BlockFace.EAST);
                door.setHalf(i==0 ? org.bukkit.block.data.Bisected.Half.BOTTOM : org.bukkit.block.data.Bisected.Half.TOP);
                door.setOpen(true);
                at.getBlock().getRelative(2,i,2).setBlockData(door,false);
            }
            m=trialFollower(at,UUID.randomUUID());
            Location goal=at.clone().add(7,2,2);
            var route=EscortRoute.find(EscortRoute.Step.at(at),EscortRoute.Step.at(goal),new EscortRoute.Terrain(world));
            var doorBlock=at.getBlock().getRelative(2,0,2);
            var door=(org.bukkit.block.data.type.Door)doorBlock.getBlockData();
            boolean checked=false;
            for (var step:route) {
                if (step.x()==doorBlock.getX() && step.z()==doorBlock.getZ()) {
                    door.setOpen(false);
                    doorBlock.setBlockData(door,false);
                    if (advance(m,step,goal)) throw new IllegalStateException("Porte fermée franchie");
                    door.setOpen(true);
                    doorBlock.setBlockData(door,false);
                    checked=true;
                }
                if (!advance(m,step,goal)) throw new IllegalStateException("Escorte bloquée en "+step);
            }
            if (!checked || m.getLocation().distanceSquared(goal)>1.01)
                throw new IllegalStateException("Palier inaccessible "+route);
            var back=EscortRoute.find(EscortRoute.Step.at(m.getLocation()),EscortRoute.Step.at(at),new EscortRoute.Terrain(world));
            for (var step:back) if (!advance(m,step,at)) throw new IllegalStateException("Descente bloquée");
            if (m.getLocation().distanceSquared(at)>1.01) throw new IllegalStateException("Retour impossible");
            return "Mur contourné, porte refermée puis ouverte, escalier aller-retour";
        } finally {
            if (m!=null) { forget(m); m.remove(); }
            for (var block:changed) block.setType(Material.AIR,false);
        }
    }

    public String trial(Location at) {
        Mannequin m=create(at, Role.ENGINEER, false, false);
        try {
            long now=plugin.clock().now();
            bite(m,now);
            bite(m,now+2000);
            if(m.getPersistentDataContainer().getOrDefault(until,PersistentDataType.LONG,0L)!=now+10_000
                    || m.getPose()!=org.bukkit.entity.Pose.SWIMMING)
                throw new IllegalStateException("Chute ou délai incorrect");
            return "Chute, morsure et délai unique de dix secondes";
        } finally { forget(m); m.remove(); }
    }

    public String trialTurn(Location at) {
        Mannequin m=create(at, Role.COOK, true, true);
        try {
            var zombie=turn(m);
            if(zombie==null || m.isValid()) throw new IllegalStateException("Mutation incomplète");
            zombie.remove();
            plugin.mobs().forget(zombie.getUniqueId());
            return "Mutation d’une habitante en infectée";
        } finally { forget(m); m.remove(); }
    }

    private record Walk(UUID leader, ArrayDeque<EscortRoute.Step> steps) {}
    private final Map<UUID,Walk> walks = new HashMap<>();

    /** One block per five ticks. Recheck the next edge in case a door has closed since planning. */
    public void walkTick() {
        World world = plugin.scenario().world();
        if (walks.isEmpty()) return;
        if (world == null || !plugin.scenario().isEnabled()) { walks.clear(); return; }
        for (var id : List.copyOf(walks.keySet())) {
            Walk walk = walks.get(id);
            if (walk == null) continue;
            Player p = plugin.getServer().getPlayer(walk.leader);
            if (!(world.getEntity(id) instanceof Mannequin m) || !follows(m,walk.leader) || m.isInsideVehicle()
                    || p == null || p.getWorld()!=world || !plugin.sessions().canAssist(p)
                    || !plugin.sessions().runOf(p).equals(m.getPersistentDataContainer().get(key("escort_run"),PersistentDataType.STRING))
                    || !advance(m, walk.steps.removeFirst(), p.getLocation())) {
                walks.remove(id);
                continue;
            }
            if (walk.steps.isEmpty()) walks.remove(id);
            remember(m);
        }
    }

    private static boolean advance(Mannequin m, EscortRoute.Step step, Location goal) {
        Location at=m.getLocation();
        var from=EscortRoute.Step.at(at);
        var terrain=new EscortRoute.Terrain(m.getWorld());
        if (from.distance(step)!=1 || !step.equals(terrain.next(from,step.x(),step.z()))
                || !terrain.clear(at.getX(),at.getZ(),from.x()+.5,from.z()+.5,at.getY(),at.getY()+1.8)) return false;
        Location next=new Location(m.getWorld(),step.x()+.5,step.y(),step.z()+.5);
        if (next.distanceSquared(goal)<.49) return false;
        next.setYaw((float)Math.toDegrees(Math.atan2(at.getX()-next.getX(),next.getZ()-at.getZ())));
        return m.teleport(next);
    }

    public void tick() {
        walks.clear();
        seconds++;
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled()) return;
        long now = plugin.clock().now();
        var rules = plugin.settings().play().survival();
        // Expire unloaded calls without loading their chunks. Nearby NPCs still in sight are re-indexed by behave.
        registry.values().removeIf(info -> info.expired(now));
        for (Mannequin m : world.getEntitiesByClass(Mannequin.class)) {
            if (!isSurvivor(m) || !m.isValid()) continue;
            behave(m, now);
        }
        if (seconds % 30 == 0) persist();
        if (!rules.survivors()) return;
        List<Player> active = new ArrayList<>();
        for (Player p : world.getPlayers())
            if (plugin.sessions().isSurvivor(p) && !p.isDead()) active.add(p);
        if (nextCall == 0) nextCall = now + (long) (Math.min(3,rules.survivorMinutes()) * 60_000 * (0.5 + random.nextDouble()));
        if (active.isEmpty()) { nextCall += 1000; return; }
        if (now < nextCall) return;
        nextCall = now + (long) (Math.min(3,rules.survivorMinutes()) * 60_000 * (0.7 + random.nextDouble() * 0.6));
        long waiting = registry.values().stream().filter(i -> i.owner() == null).count();
        if (waiting < 8) call(active.get(random.nextInt(active.size())));
    }

    /** A survivor waits 40 to 90 blocks away and calls for help on the radio. Admin command too. */
    public boolean call(Player near) {
        if (calling) return false;
        calling = true;
        FieldSearch.near(plugin, near, 40, 90, spot -> plugin.placed().claimsAt(spot).isEmpty()).thenAccept(spot -> {
            if (spot == null) {
                plugin.events().add("survivor", "Appel annulé. Aucun point de rencontre disponible.");
                return;
            }
            World world = spot.getWorld();
            Role kind = Role.values()[random.nextInt(Role.values().length)];
            boolean sick = random.nextDouble() < plugin.settings().play().survival().survivorInfectedChance();
            Mannequin m = create(spot, kind, random.nextBoolean(), sick);
            remember(m);
            persist();
            plugin.events().add("survivor", label(m) + " appelle à l'aide en X " + spot.getBlockX() + ", Z " + spot.getBlockZ());
            for (Player player : world.getPlayers()) {
                if (!plugin.sessions().isSurvivor(player)) continue;
                double dx = spot.getX() - player.getX(), dz = spot.getZ() - player.getZ();
                player.sendMessage(Component.text("📻 TALKIE ", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.text("« Ici " + nameOf(m) + ", " + kind.label(female(m)).toLowerCase(Locale.ROOT)
                                + (sick ? ". J'ai été mordu" + (female(m) ? "e" : "") + "… aidez-moi" : ". Je suis seul" + (female(m) ? "e" : "") + ", venez me chercher")
                                + " ! » ", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false))
                        .append(Component.text("→ " + Math.round(Math.hypot(dx, dz)) + " m " + org.duckcatmine.apocalypse.survival.SupplyDropService.direction(dx, dz),
                                NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.7f, 1.2f);
            }
        }).whenComplete((ignored, error) -> {
            calling = false;
            if (error != null) plugin.getLogger().log(java.util.logging.Level.WARNING, "Appel de secours interrompu", error);
        });
        return true;
    }

    private void remember(Mannequin m) {
        UUID o = ownerOf(m);
        Location at = m.getLocation();
        registry.put(m.getUniqueId().toString(), new Info(m.getUniqueId().toString(), nameOf(m), roleOf(m).id(), o == null ? null : o.toString(),
                m.getPersistentDataContainer().getOrDefault(state, PersistentDataType.STRING, "idle"), at.getBlockX(), at.getBlockY(), at.getBlockZ(),
                m.getPersistentDataContainer().getOrDefault(expires, PersistentDataType.LONG, 0L)));
    }

    // ------------------------------------------------------------------ behaviour

    private void scream(Mannequin m,boolean bitten) {
        boolean child=m.getPersistentDataContainer().has(key("child"));
        Sound sound=child ? (bitten ? Sound.ENTITY_FOX_HURT : Sound.ENTITY_FOX_SCREECH)
                : female(m) ? (bitten ? Sound.ENTITY_GHAST_HURT : Sound.ENTITY_GHAST_SCREAM)
                : (bitten ? Sound.ENTITY_PLAYER_HURT : Sound.ENTITY_VILLAGER_HURT);
        InfectedAudio.CRY.play(m.getEyeLocation(),sound,.78f,child?1.7f:female(m)?1.2f:.73f);
    }

    private void bite(Mannequin m,long now) {
        var data=m.getPersistentDataContainer();
        if("infected".equals(data.get(state,PersistentDataType.STRING))) return;
        data.set(state,PersistentDataType.STRING,"infected");
        data.set(until,PersistentDataType.LONG,now+INCUBATION_MS);
        data.remove(follow);
        scream(m,true);
        m.setPose(org.bukkit.entity.Pose.SWIMMING,true);
        dress(m);
        remember(m);
    }

    private Location hospital(Location at) {
        World world=at.getWorld();
        if (!plugin.scenario().generatedCity()) return null;
        var city=org.duckcatmine.apocalypse.scenario.city.CityLayout.of(world);
        Location best=city.destinations().stream()
                .filter(p -> p.kind().equals("hospital"))
                .map(p -> new Location(world,p.x()-13.5,65,p.z()+.5).setDirection(BlockFace.EAST.getDirection()))
                .min(Comparator.comparingDouble(at::distanceSquared)).orElse(null);
        double distance=best==null?Double.POSITIVE_INFINITY:best.distanceSquared(at);
        for(var clinic:city.services().clinics()) {
            double dx=clinic.x()+.5-at.getX(),dz=clinic.z()+.5-at.getZ(),dy=clinic.y()-at.getY();
            double d=dx*dx+dz*dz+dy*dy;
            if(d<distance) {
                best=new Location(world,clinic.x()+.5,clinic.y(),clinic.z()+.5)
                        .setDirection(clinic.inward().getDirection());
                distance=d;
            }
        }
        return best;
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void rescue(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Mannequin m) || !isSurvivor(m)
                || e.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND) return;
        Player p=e.getPlayer();
        if (!plugin.sessions().canAssist(p) || p.getWorld()!=plugin.scenario().world()
                || m.getWorld()!=p.getWorld() || p.getLocation().distanceSquared(m.getLocation())>25) return;
        e.setCancelled(true);
        var data=m.getPersistentDataContainer();
        if ("infected".equals(data.get(state,PersistentDataType.STRING))) {
            p.sendMessage(Component.text("Trop tard, la morsure est irréversible.",NamedTextColor.RED));
            return;
        }
        Location desk=hospital(m.getLocation());
        if (desk==null) return;
        if (ownerOf(m)!=null && !p.getUniqueId().equals(ownerOf(m))) {
            p.sendMessage(Component.text("Ce civil est déjà accompagné.",NamedTextColor.YELLOW));
            return;
        }
        enlist(m,p.getUniqueId());
        data.set(state,PersistentDataType.STRING,"escort");
        data.set(key("escort_run"),PersistentDataType.STRING,plugin.sessions().runOf(p));
        data.set(expires,PersistentDataType.LONG,plugin.clock().now()+WAITING_MS);
        m.swingMainHand();
        remember(m);
        p.sendMessage(Component.text("Escorte "+nameOf(m)+" à la croix rouge de la clinique ou de l’hôpital · X "+desk.getBlockX()
                +" Z "+desk.getBlockZ()+" · marche à proximité ou prends un véhicule.",NamedTextColor.AQUA));
    }

    private Player leader(Mannequin m,long now) {
        var data=m.getPersistentDataContainer();
        UUID uuid=ownerOf(m);
        if (uuid==null) return null;
        Player p=plugin.getServer().getPlayer(uuid);
        if (plugin.sessions().canAssist(p) && p.getWorld()==m.getWorld()
                && plugin.sessions().runOf(p).equals(data.get(key("escort_run"),PersistentDataType.STRING))) {
            data.set(expires,PersistentDataType.LONG,now+WAITING_MS);
            return p;
        }
        if (now>=data.getOrDefault(expires,PersistentDataType.LONG,0L)) {
            data.remove(owner);
            data.remove(follow);
            data.remove(key("escort_run"));
            data.set(state,PersistentDataType.STRING,"idle");
            data.set(expires,PersistentDataType.LONG,now+WAITING_MS);
            remember(m);
        }
        return null;
    }

    private boolean admit(Mannequin m, Player p, Location entrance) {
        if (entrance==null || !entrance.isChunkLoaded() || !m.hasLineOfSight(entrance.clone().add(0,1,0))) return false;
        Location ward=entrance.clone().add(entrance.getDirection().multiply(2));
        if (!ward.isChunkLoaded() || !ward.getBlock().isPassable() || !ward.getBlock().getRelative(BlockFace.UP).isPassable()
                || !ward.getBlock().getRelative(BlockFace.DOWN).isSolid()) return false;
        if (p.getInventory().firstEmpty()<0) {
            p.sendActionBar(Component.text("Libère une case pour la récompense de l’hôpital.",NamedTextColor.GOLD));
            return true;
        }
        String id=switch(random.nextInt(4)) {
            case 0 -> "laser_red";
            case 1 -> "thermal";
            case 2 -> "marksman";
            default -> "silent_boots";
        };
        var prize=plugin.items().create(id,1);
        if(prize==null || !m.teleport(ward)) return false;
        var title=Component.text(nameOf(m)+" à l’abri",NamedTextColor.GREEN);
        forget(m);
        m.remove();
        p.getInventory().addItem(prize).values().forEach(item->p.getWorld().dropItemNaturally(p.getLocation(),item));
        p.showTitle(net.kyori.adventure.title.Title.title(title,Component.text("Récompense rare · ",NamedTextColor.GOLD)
                .append(prize.displayName())));
        p.playSound(p.getLocation(),Sound.UI_TOAST_CHALLENGE_COMPLETE,.45f,1.2f);
        return true;
    }

    private void behave(Mannequin m,long now) {
        var data=m.getPersistentDataContainer();
        if("infected".equals(data.get(state,PersistentDataType.STRING))) {
            if(now>=data.getOrDefault(until,PersistentDataType.LONG,now)) turn(m);
            else m.setPose(org.bukkit.entity.Pose.SWIMMING,true);
            return;
        }
        if(ownerOf(m)==null && now>=data.getOrDefault(expires,PersistentDataType.LONG,Long.MAX_VALUE)) {
            forget(m);
            m.remove();
            return;
        }
        if(m.isInsideVehicle()) return;
        var at=m.getLocation();
        Mob enemy=m.getWorld().getNearbyEntitiesByType(Mob.class,at,18).stream()
                .filter(plugin.mobs()::isScenarioMob).filter(m::hasLineOfSight)
                .min(Comparator.comparingDouble(e->e.getLocation().distanceSquared(at))).orElse(null);
        Player escort=leader(m,now);
        if (escort!=null) {
            var entrance=hospital(m.getLocation());
            if (entrance!=null && entrance.distanceSquared(at)<=36 && escort.getLocation().distanceSquared(entrance)<=100
                    && admit(m,escort,entrance)) return;
        }
        if (enemy==null && escort==null) return;
        if(enemy!=null && enemy.getLocation().distanceSquared(at)<4) { bite(m,now); return; }
        if(enemy!=null && now>=screams.getOrDefault(m.getUniqueId(),0L)) {
            screams.put(m.getUniqueId(),now+4600);
            scream(m,false);
        }
        if (escort!=null) {
            Location goal=escort.getLocation();
            var route=EscortRoute.find(EscortRoute.Step.at(at), EscortRoute.Step.at(goal), new EscortRoute.Terrain(m.getWorld()));
            if (route.isEmpty()) {
                m.setRotation((float)Math.toDegrees(Math.atan2(at.getX()-goal.getX(),goal.getZ()-at.getZ())),0);
            } else {
                if (enemy!=null) m.swingMainHand();
                walks.put(m.getUniqueId(), new Walk(escort.getUniqueId(), route));
            }
            return;
        }
        double away=Math.atan2(at.getZ()-enemy.getZ(),at.getX()-enemy.getX());
        for(double turn:new double[]{0,.65,-.65,1.3,-1.3}) {
            double dx=Math.cos(away+turn),dz=Math.sin(away+turn);
            var next=at.clone();
            for(int step=0;step<7;step++) {
                var target=next.clone().add(dx*.45,0,dz*.45);
                if(!target.isChunkLoaded()) break;
                var block=target.getBlock();
                if(!block.isPassable() || block.isLiquid() || !block.getRelative(BlockFace.UP).isPassable()
                        || !block.getRelative(BlockFace.DOWN).getType().isSolid()) break;
                next=target;
            }
            if(next.distanceSquared(at)<.5) continue;
            next.setYaw((float)Math.toDegrees(Math.atan2(-dx,dz)));
            if (enemy!=null) m.swingMainHand();
            m.teleport(next);
            break;
        }
        remember(m);
    }

    private void forget(Mannequin m) {
        registry.remove(m.getUniqueId().toString());
        walks.remove(m.getUniqueId());
        screams.remove(m.getUniqueId());
    }

    private Mob turn(Mannequin m) {
        Location at=m.getLocation();
        var infected=plugin.mobs().spawn(ApocalypseConfig.WALKER,roleOf(m).infectedLook(),at);
        if(infected==null) return null;
        plugin.events().add("survivor",nameOf(m)+" a succombé à une morsure.");
        forget(m);
        m.remove();
        InfectedAudio.VOICE.play(at,Sound.ENTITY_ZOMBIE_VILLAGER_CONVERTED,1,.7f);
        return infected;
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void onHurt(EntityDamageByEntityEvent event) {
        if(event.getEntity() instanceof Mannequin m && isSurvivor(m) && plugin.scenario().isEnabled()
                && m.getWorld()==plugin.scenario().world() && plugin.mobs().isScenarioMob(event.getDamager())) {
            event.setCancelled(true);
            bite(m,plugin.clock().now());
        }
    }

    @EventHandler public void onDeath(EntityDeathEvent event) {
        if(event.getEntity() instanceof Mannequin m && isSurvivor(m)) {
            event.getDrops().clear();
            forget(m);
        }
    }
    public void stop() { walks.clear(); screams.clear(); persist(); }
}
