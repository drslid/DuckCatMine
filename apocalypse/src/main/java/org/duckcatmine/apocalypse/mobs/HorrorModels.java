package org.duckcatmine.apocalypse.mobs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import net.kyori.adventure.key.Key;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.HorrorRig.Action;
import org.duckcatmine.apocalypse.mobs.HorrorRig.Motion;

/** Optional original item-display rigs. Native targetable mob stays visible whenever a client lacks the pack. */
public final class HorrorModels implements Listener,AutoCloseable {
    public static final UUID PACK_ID=UUID.nameUUIDFromBytes("duckcatmine-ground-zero-horror-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    public static final int MAX_MODELS=16;
    public static final Set<String> KINDS=HorrorRig.kinds();
    private static final List<String> PARTS=HorrorRig.PARTS;
    private static final class Rig {
        final Mob mob;final String kind;final List<ItemDisplay> parts;
        final List<ItemDisplay> plates = new ArrayList<>(2);
        long opened;
        Location previous;
        float climb, bank;
        float heading = Float.NaN;
        double phase;
        Action gesture;
        long started;
        int updates;
        boolean hidHost;
        Rig(Mob mob,String kind,List<ItemDisplay> parts){this.mob=mob;this.kind=kind;this.parts=parts;previous=mob.getLocation();}
        Mob mob(){return mob;}String kind(){return kind;}List<ItemDisplay> parts(){return parts;}
        void hideHost() {
            // Paper's setInvisible also changes persistent invisibility. Leave a native effect alone.
            if (!mob.isInvisible()) {
                mob.setInvisible(true);
                hidHost = true;
            }
        }
        boolean playing(long now) {
            return gesture != null && now - started < gesture.durationMs();
        }
    }
    private final DuckCatApocalypse plugin;
    private final Map<UUID,Rig> rigs=new HashMap<>();
    private final Set<UUID> ready=new HashSet<>(),requested=new HashSet<>();
    private String url,sha1,problem;
    private boolean postEffects, dusk, vehicleSounds, recordedEngines, resonant, furniture, lounge;
    private long frames;
    private org.bukkit.scheduler.BukkitTask animator;
    public HorrorModels(DuckCatApocalypse plugin){
        this.plugin=plugin;Path file=plugin.getDataFolder().toPath().resolve("resource-pack.json");
        if(!Files.isRegularFile(file))return;
        try{
            if(Files.size(file)>8192)throw new IllegalArgumentException("configuration trop grande");
            var value=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String candidate=value.get("url").getAsString(),hash=value.get("sha1").getAsString();
            var uri=java.net.URI.create(candidate);
            if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getRawUserInfo()!=null||uri.getRawQuery()!=null||uri.getRawFragment()!=null
                    ||!hash.matches("[a-f0-9]{40}")||!uri.getPath().matches("/packs/duckcatmine-horror-[a-f0-9]{16}\\.zip"))
                throw new IllegalArgumentException("URL HTTPS et SHA-1 du pack attendus");
            postEffects = supportsPostEffects(value);
            dusk = supportsDusk(value);
            vehicleSounds = supportsVehicleSounds(value);
            recordedEngines = supportsRecordedEngines(value);
            resonant = supportsResonant(value);
            furniture = supportsFurniture(value);
            lounge = supportsLounge(value);
            url=candidate;sha1=hash;
        }catch(Exception e){problem=e.getMessage();plugin.getLogger().warning("Pack visuel indisponible : "+problem);}
    }
    public boolean available(){return url!=null;}
    public int modelCount(){return rigs.size();}
    public int readyCount(){return ready.size();}
    public boolean ready(UUID id){return ready.contains(id);}
    private static boolean advertised(JsonObject manifest, String key) {
        return manifest.get(key) instanceof JsonPrimitive flag && flag.isBoolean() && flag.getAsBoolean();
    }
    static boolean supportsPostEffects(JsonObject manifest) { return advertised(manifest, "postEffects"); }
    static boolean supportsDusk(JsonObject manifest) { return supportsPostEffects(manifest) && advertised(manifest, "dusk"); }
    static boolean supportsVehicleSounds(JsonObject manifest) { return advertised(manifest, "vehicleSounds"); }
    static boolean supportsRecordedEngines(JsonObject manifest) {
        return supportsVehicleSounds(manifest) && advertised(manifest, "recordedEngines");
    }
    static boolean supportsResonant(JsonObject manifest) { return advertised(manifest, "resonant"); }
    static boolean supportsFurniture(JsonObject manifest) { return advertised(manifest, "furniture"); }
    static boolean supportsLounge(JsonObject manifest) { return supportsFurniture(manifest) && advertised(manifest, "lounge"); }
    public boolean loungeReady(UUID id) { return lounge && ready(id); }
    public boolean furnitureReady(UUID id) { return furniture && ready(id); }
    public boolean hasResonant() { return resonant; }
    public boolean hasRecordedEngines() { return recordedEngines; }
    public boolean vehicleSoundsReady(UUID id) { return vehicleSounds && ready(id); }
    public boolean hasDusk() { return dusk; }
    public boolean postEffectsReady(UUID id) { return postEffects && ready(id); }
    public String problem(){return problem;}
    public String hash(){return sha1;}
    public void offer(Player player){
        // Floodgate reserves this prefix. Geyser can acknowledge a Java pack it cannot render.
        if (player.getName().startsWith(".")) return;
        if(!available()||!plugin.scenario().isScenarioWorld(player.getWorld())||!requested.add(player.getUniqueId()))return;
        player.addResourcePack(PACK_ID,url,HexFormat.of().parseHex(sha1),"Ground Zero · ciel rouge, monstres articulés et sons originaux. Pack léger, facultatif, aucun mod requis.",false);
    }
    @EventHandler(priority=EventPriority.LOWEST)public void onJoin(PlayerJoinEvent event){
        fallbackAll();ready.remove(event.getPlayer().getUniqueId());requested.remove(event.getPlayer().getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin,()->{if(event.getPlayer().isOnline())offer(event.getPlayer());},20);
    }
    @EventHandler(priority=EventPriority.LOWEST)public void onWorld(PlayerChangedWorldEvent event){
        fallbackAll();Player player=event.getPlayer();
        // Outside Ground Zero the vanilla look returns, including the green experience bar.
        if(!plugin.scenario().isScenarioWorld(player.getWorld())&&requested.remove(player.getUniqueId())){ready.remove(player.getUniqueId());player.removeResourcePack(PACK_ID);}
        offer(player);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event){ready.remove(event.getPlayer().getUniqueId());requested.remove(event.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void onStrike(org.bukkit.event.entity.EntityDamageByEntityEvent event){
        if (event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK || event.getFinalDamage() <= 0) return;
        if (event.getDamager() instanceof Mob mob)
            play(mob, plugin.nemesis().isBoss(mob) ? Action.SMASH : Action.STRIKE);
    }

    /** Only the attached rig owns a gesture. A missing pack cannot affect combat or the creature's AI. */
    public void play(Mob mob, Action gesture) {
        Rig rig = rigs.get(mob.getUniqueId());
        if (rig == null) return;
        long now = plugin.clock().now();
        if (rig.playing(now) && (rig.gesture == Action.BREACH || gesture == Action.STRIKE
                || gesture == Action.ROAR && rig.gesture == Action.SMASH)) return;
        rig.gesture = gesture;
        rig.started = now;
    }

    public void cancelBreach(UUID mob) {
        Rig rig = rigs.get(mob);
        if (rig != null && rig.gesture == Action.BREACH) rig.gesture = null;
    }

    private Action action(Rig rig, long now) {
        Mob mob = rig.mob();
        if (plugin.horror().windingUp(mob) || plugin.mobs().windingUp(mob)) {
            if (rig.gesture != Action.CHARGE) {
                rig.gesture = Action.CHARGE;
                rig.started = now;
            }
            return Action.CHARGE;
        }
        if (rig.gesture != Action.CHARGE && rig.playing(now)) return rig.gesture;
        rig.gesture = null;
        return switch (plugin.mobs().huntState(mob, now)) {
            case PATROL -> mob.getTarget() == null ? Action.PATROL : Action.PURSUIT;
            case ALERT -> Action.ALERT;
            case PURSUIT -> Action.PURSUIT;
        };
    }
    @EventHandler public void onPack(PlayerResourcePackStatusEvent event){
        if(!PACK_ID.equals(event.getID()))return;
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED
                && requested.contains(id) && plugin.scenario().isScenarioWorld(player.getWorld())) ready.add(id);
        else {ready.remove(id);fallbackAll();}
        plugin.handLight().refreshEffects(player);
    }
    public void tick(){
        frames++;
        World world=plugin.scenario().world();
        if(!available()||world==null||!plugin.scenario().isEnabled()){fallbackAll();return;}
        List<Player> viewers=world.getPlayers();
        // Consistent shared appearance. An unready client always sees a native creature with the same hitbox/stats.
        if(viewers.isEmpty()||viewers.stream().anyMatch(p->!ready.contains(p.getUniqueId()))){fallbackAll();return;}
        for(var e:new ArrayList<>(rigs.entrySet())){
            Rig rig=e.getValue();if(!rig.mob().isValid()||rig.mob().isDead()||viewers.stream().noneMatch(p->p.getLocation().distanceSquared(rig.mob().getLocation())<80*80)){remove(e.getKey());continue;}
        }
        for(UUID id:plugin.mobs().trackedIds()){
            if(rigs.size()>=MAX_MODELS)break;
            if(rigs.containsKey(id)||!(Bukkit.getEntity(id) instanceof Mob mob)||!mob.isValid()||mob.isDead())continue;
            String kind=plugin.mobs().archetypeOf(mob);
            if (!resonant && "resonant".equals(kind)) continue;
            if(!KINDS.contains(kind)||!world.equals(mob.getWorld())||viewers.stream().noneMatch(p->p.getLocation().distanceSquared(mob.getLocation())<64*64))continue;
            Rig rig=create(mob,kind);if(rig==null)continue;rigs.put(id,rig);animate(rig);
            if(animator==null)animator=Bukkit.getScheduler().runTaskTimer(plugin,()->{
                for(Rig moving:new ArrayList<>(rigs.values()))if(moving.mob().isValid()&&!moving.mob().isDead())animate(moving);
            },2,2);
        }
    }
    public boolean active(Entity mob){return rigs.containsKey(mob.getUniqueId());}
    /** Offline integration check: attach real rigs, then restore the native creature and its equipment. */
    public void verifyRig(Mob mob,String kind){
        var equipment=mob.getEquipment();Map<EquipmentSlot,ItemStack> before=new EnumMap<>(EquipmentSlot.class);
        for(EquipmentSlot slot:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET))before.put(slot,equipment.getItem(slot).clone());
        boolean invisible = mob.isInvisible();
        double height=mob.getHeight();Rig rig=create(mob,kind);
        if(rig==null)throw new IllegalStateException("Rig non créé : "+kind);
        rigs.put(mob.getUniqueId(),rig);
        List<ItemDisplay> opened = List.of();
        try{
            // Simulate stale display overrides and a native invisibility effect expiring mid-rig.
            ItemDisplay hand = rig.parts().get(2);
            hand.setBrightness(new Display.Brightness(15, 15));
            hand.setShadowRadius(1);
            hand.setShadowStrength(1);
            hand.setGlowing(true);
            if (!invisible) mob.setInvisible(false);
            animate(rig);
            if(!mob.isInvisible()||mob.getHeight()!=height||rig.parts().size()!=6)throw new IllegalStateException("Corps du rig altéré");
            for (ItemDisplay part : rig.parts()) {
                if (!part.isValid() || part.getVehicle()!=mob || part.isVisibleByDefault() || !part.getItemStack().hasData(DataComponentTypes.ITEM_MODEL))
                    throw new IllegalStateException("Pièce non attachée");
                boolean torso = part == rig.parts().getFirst();
                if (part.getBrightness() != null || part.isGlowing() || (part.getShadowRadius() > 0) != torso
                        || (part.getShadowStrength() > 0) != torso || part.getShadowStrength() > .35f)
                    throw new IllegalStateException("Éclairage artificiel ou ombre dupliquée sur " + kind);
            }
            for(float yaw:new float[]{0,90,180,-90}){
                mob.setBodyYaw(yaw);rig.phase=0;
                rig.previous=mob.getLocation().subtract(-Math.sin(Math.toRadians(yaw))*.12,0,Math.cos(Math.toRadians(yaw))*.12);animate(rig);
                for(ItemDisplay part:rig.parts())if(Math.abs(part.getYaw())>.001||Math.abs(part.getPitch())>.001)throw new IllegalStateException("Double rotation du modèle");
                var head=rig.parts().get(1).getTransformation().getTranslation();
                var body=HorrorRig.pose(kind,"body",motion(rig,Action.PATROL,true,false,plugin.clock().now()));
                var expected=HorrorRig.offset(kind,"head",(float)(height/HorrorRig.layout(kind).height()),yaw,body);
                if(Math.abs(head.x-expected.x)>.01||Math.abs(head.z-expected.z)>.01)throw new IllegalStateException("Articulation orientée de côté");
                var transform=rig.parts().get(1).getTransformation();
                var front=new Vector3f(0,0,1).rotateY((float)Math.PI).rotate(transform.getRightRotation()).mul(transform.getScale()).rotate(transform.getLeftRotation()).normalize();
                if(front.dot(new Vector3f((float)-Math.sin(Math.toRadians(yaw)),0,(float)Math.cos(Math.toRadians(yaw))))<.99)throw new IllegalStateException("Rendu client tourné vers l’arrière");
                if(Math.abs(rig.parts().get(4).getTransformation().getLeftRotation().dot(rig.parts().get(5).getTransformation().getLeftRotation()))>.999)throw new IllegalStateException("Jambes non articulées");
                if(Math.abs(rig.parts().get(2).getTransformation().getLeftRotation().dot(rig.parts().get(3).getTransformation().getLeftRotation()))>.999)throw new IllegalStateException("Bras non articulés");
            }
            if (kind.equals("spitter")) verifyNoise(rig);
            if (kind.equals("resonant")) opened = verifyPlates(rig);
        }finally{remove(mob.getUniqueId());}
        if(mob.isInvisible()!=invisible||!mob.getPassengers().isEmpty()||opened.stream().anyMatch(Entity::isValid))
            throw new IllegalStateException("Repli natif incomplet");
        if (!invisible && "smiler".equals(kind)) {
            mob.setInvisible(true);
            try {
                Rig hidden = create(mob, kind);
                if (hidden == null) throw new IllegalStateException("Rig du Souriant invisible absent");
                release(hidden);
                if (!mob.isInvisible()) throw new IllegalStateException("Invisibilité native du Souriant perdue");
            } finally { mob.setInvisible(false); }
        }
        before.forEach((slot,item)->{if(!item.equals(equipment.getItem(slot)))throw new IllegalStateException("Équipement du rig modifié");});
    }

    /** Simulate the listening signal without changing a real hunter's memory. */
    private List<ItemDisplay> verifyPlates(Rig rig) {
        var offset = new Vector3f(0, 1.5f, 0);
        var pose = new HorrorRig.Pose(-.64f, 0);
        long now = plugin.clock().now();
        plates(rig, true, now, offset, pose, 1, 0);
        var first = List.copyOf(rig.plates);
        var closed = first.getFirst().getTransformation().getTranslation();
        plates(rig, true, now + 700, offset, pose, 1, 0);
        if (!first.equals(rig.plates) || first.size() != 2 || rig.parts().size() != 6
                || first.getFirst().getTransformation().getTranslation().x >= closed.x
                || first.stream().anyMatch(d -> !d.isValid() || d.getVehicle() != rig.mob()
                    || d.isVisibleByDefault() || d.isPersistent() || d.getBrightness() != null || d.getShadowRadius() != 0))
            throw new IllegalStateException("Masque du Résonant mal articulé");
        plates(rig, false, now + 10_000, offset, pose, 1, 0);
        if (!rig.plates.isEmpty() || first.stream().anyMatch(Entity::isValid))
            throw new IllegalStateException("Masque conservé après l’écoute");
        // Exercise the fallback path with the second pair still attached.
        plates(rig, true, now + 11_000, offset, pose, 1, 0);
        return List.copyOf(rig.plates);
    }

    /** Exercise the full auditory path, including the actual head display, with a stationary test creature. */
    private void verifyNoise(Rig rig) {
        Mob mob = rig.mob();
        plugin.mobs().adopt(mob, rig.kind());
        try {
            mob.setBodyYaw(0);
            Location sound = mob.getLocation().add(3, 0, 0);
            plugin.noise().emit(sound, 2, null);
            animate(rig);
            if (action(rig, plugin.clock().now()) != Action.PATROL) throw new IllegalStateException("Bruit hors portée entendu");
            ItemDisplay head = rig.parts().get(1);
            var before = head.getTransformation().getLeftRotation();
            plugin.noise().emit(sound, 4, null);
            animate(rig);
            var after = head.getTransformation().getLeftRotation();
            var front = new Vector3f(0, 0, 1).rotate(after);
            if (action(rig, plugin.clock().now()) != Action.ALERT || !sound.equals(plugin.mobs().searchGoal(mob))
                    || front.x < .97f || mob.getEyeLocation().getDirection().getX() < .97 || Math.abs(before.dot(after)) > .95f)
                throw new IllegalStateException("La tête ne réagit pas à la source sonore");
        } finally {
            plugin.mobs().forget(mob.getUniqueId());
        }
    }
    private static void lighting(ItemDisplay display, String part, double width) {
        // Both light channels follow the client, including its private flashlight and eclipse.
        if (display.getBrightness() != null) display.setBrightness(null);
        if (display.isGlowing()) display.setGlowing(false);
        float radius = HorrorRig.shadowRadius(part, width);
        float strength = HorrorRig.shadowStrength(radius);
        if (display.getShadowRadius() != radius) display.setShadowRadius(radius);
        if (display.getShadowStrength() != strength) display.setShadowStrength(strength);
    }
    private Rig create(Mob mob,String kind){
        List<ItemDisplay> displays=new ArrayList<>();
        Rig rig = new Rig(mob, kind, displays);
        try{
            for(String part:PARTS){
                ItemStack model=ItemStack.of(Material.PAPER);model.setData(DataComponentTypes.ITEM_MODEL,Key.key("duckcatmine:"+kind+"_"+part));
                show(attach(mob, part, model, displays));
            }
            rig.hideHost();hideEquipment(mob,true);return rig;
        }catch(RuntimeException e){release(rig);return null;}
    }
    private ItemDisplay attach(Mob mob, String part, ItemStack model, List<ItemDisplay> owned) {
        ItemDisplay display = mob.getWorld().spawn(mob.getLocation(), ItemDisplay.class, e -> {
            e.setVisibleByDefault(false);
            e.setPersistent(false);
            e.setInvulnerable(true);
            e.setGravity(false);
            e.setItemStack(model);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setRotation(0, 0);
            e.setInterpolationDuration(2);
            e.setInterpolationDelay(0);
            e.setViewRange(1f);
            e.setDisplayWidth(3);
            e.setDisplayHeight(4);
            lighting(e, part, mob.getWidth());
        });
        owned.add(display);
        if (!mob.addPassenger(display)) throw new IllegalStateException("Modèle non attaché");
        return display;
    }

    private void show(ItemDisplay display) {
        for (Player viewer : display.getWorld().getPlayers())
            if (ready.contains(viewer.getUniqueId())) viewer.showEntity(plugin, display);
    }

    private static void closePlates(Rig rig) {
        rig.plates.forEach(Entity::remove);
        rig.plates.clear();
    }

    private void plates(Rig rig, boolean listening, long now, Vector3f head, HorrorRig.Pose pose, float scale, float yaw) {
        if (!listening) {
            if (!rig.plates.isEmpty()) closePlates(rig);
            return;
        }
        Mob mob = rig.mob();
        boolean create = rig.plates.isEmpty();
        if (create) rig.opened = now;
        for (int i = 0; i < 2; i++) {
            var display = create ? attach(mob, "mask", ItemStack.of(Material.BROWN_TERRACOTTA), rig.plates)
                    : rig.plates.get(i);
            if (!display.isValid() || display.getVehicle() != mob)
                throw new IllegalStateException("Volet du masque détaché");
            var plate = HorrorRig.listeningPlate(i == 0 ? -1 : 1, now - rig.opened, scale, yaw, pose);
            var position = plate.offset().add(head).add((float)(mob.getX()-display.getX()),
                    (float)(mob.getY()-display.getY()), (float)(mob.getZ()-display.getZ()));
            display.setRotation(0, 0);
            display.setInterpolationDelay(0);
            display.setTransformation(new Transformation(position, plate.rotation(), plate.size(),
                    HorrorRig.itemRendererCorrection()));
            if (create) show(display);
        }
    }

    private static Motion motion(Rig rig, Action action, boolean walking, boolean running, long now) {
        double seconds = action.durationMs() == 0 ? now / 1000.0 + (rig.mob().getEntityId() & 31) * .17
                : (now - rig.started) / 1000.0;
        return new Motion(action, rig.phase, walking, running, seconds, rig.climb, rig.bank);
    }

    private void animate(Rig rig){
        Mob mob=rig.mob();Location here=mob.getLocation();
        rig.hideHost();
        boolean refreshLighting = rig.updates++ % 10 == 0;
        double dx=here.getX()-rig.previous.getX(),dz=here.getZ()-rig.previous.getZ(),distance=Math.hypot(dx,dz);
        long now = plugin.clock().now();
        Action action = action(rig, now);
        boolean walking=distance>.005&&distance<3,running=walking&&action!=Action.PATROL&&distance/.1>1.8;
        float yaw=HorrorRig.motionYaw(walking?dx:0,walking?dz:0,mob.getBodyYaw());
        if (walking) {
            double cycles = distance / (running ? 1.8 : action == Action.PATROL ? 1.45 : 1.1);
            // A charge can cross a whole stride between two display updates.
            if (running && "resonant".equals(rig.kind)) cycles = Math.min(.38, cycles);
            rig.phase += cycles * Math.TAU;
        }
        if ("resonant".equals(rig.kind)) {
            double rise = here.getY() - rig.previous.getY();
            float up = walking && rise > .05 && rise <= 1.1 && action != Action.LEAP ? 1 : 0;
            float turn = walking && Float.isFinite(rig.heading) ? HorrorRig.turn(rig.heading, yaw) : 0;
            rig.climb += (up - rig.climb) * (up > 0 ? .8f : .32f);
            rig.bank += (turn - rig.bank) * .58f;
            rig.heading = walking ? yaw : Float.NaN;
        }
        rig.previous=here;
        float scale=(float)(mob.getHeight()/HorrorRig.layout(rig.kind()).height());
        Motion motion = motion(rig, action, walking, running, now);
        var body = HorrorRig.pose(rig.kind(), "body", motion);
        for(int n=0;n<rig.parts().size();n++){
            ItemDisplay display=rig.parts().get(n);
            if(!display.isValid() || display.getVehicle()!=mob){remove(mob.getUniqueId());return;}
            String part=PARTS.get(n);
            if (refreshLighting) lighting(display, part, mob.getWidth());
            var pose = part.equals("body") ? body : HorrorRig.pose(rig.kind(), part, motion);
            var offset=HorrorRig.offset(rig.kind(),part,scale,yaw,body);
            if (part.equals("head") && rig.kind().equals("resonant")) {
                boolean listening = plugin.resonant().listening(mob.getUniqueId(), now);
                if (listening) {
                    offset.y += .18f * scale;
                    pose = new HorrorRig.Pose(-.64f, .18f * (float) Math.sin(now * .003));
                }
                try {
                    plates(rig, listening, now, offset, pose, scale, yaw);
                } catch (RuntimeException failed) {
                    remove(mob.getUniqueId());
                    return;
                }
            }
            offset.add((float)(mob.getX()-display.getX()),(float)(mob.getY()-display.getY()),(float)(mob.getZ()-display.getZ()));
            // Passengers retain their own entity yaw. Neutralize it so world-facing rotation is applied exactly once.
            display.setRotation(0,0);
            display.setInterpolationDelay(0);display.setTransformation(new Transformation(offset,
                    HorrorRig.rotation(yaw,pose),new Vector3f(scale),HorrorRig.itemRendererCorrection()));
        }
        if(frames%20==0)hideEquipment(mob,true);
    }
    private void hideEquipment(Mob mob,boolean hide){
        var eq=mob.getEquipment();if(eq==null)return;
        Map<EquipmentSlot,ItemStack> equipment=new EnumMap<>(EquipmentSlot.class);
        for(EquipmentSlot slot:List.of(EquipmentSlot.HAND,EquipmentSlot.OFF_HAND,EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET))equipment.put(slot,hide?ItemStack.empty():eq.getItem(slot));
        for(Player p:mob.getWorld().getPlayers())p.sendEquipmentChange(mob,equipment);
    }
    public void sound(Location at,String name,float volume){
        if(!available())return;
        for(Player p:at.getWorld().getPlayers())if(ready.contains(p.getUniqueId())&&p.getLocation().distanceSquared(at)<32*32)
            p.playSound(at,"duckcatmine:horror."+name,SoundCategory.HOSTILE,volume,1f);
    }
    private void release(Rig rig) {
        closePlates(rig);
        rig.parts().forEach(Entity::remove);
        if (rig.mob().isValid()) {
            if (rig.hidHost) rig.mob().setInvisible(false);
            hideEquipment(rig.mob(), false);
        }
    }
    private void remove(UUID id){
        Rig rig = rigs.remove(id);
        if (rig == null) return;
        release(rig);
        if (rigs.isEmpty() && animator != null) { animator.cancel(); animator = null; }
    }
    public void fallbackAll(){for(UUID id:new ArrayList<>(rigs.keySet()))remove(id);}
    @Override public void close(){fallbackAll();ready.clear();requested.clear();}
}
