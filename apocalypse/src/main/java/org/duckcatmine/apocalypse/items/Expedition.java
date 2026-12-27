package org.duckcatmine.apocalypse.items;

import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.progress.ProgressService.Skill;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/** Expedition equipment. The contents travel with the actual item, including in death bags. */
public final class Expedition implements Listener {
    static final List<String> SUITS=List.of("Sentinelle","Brise-lames","Vigie","Coursier","Taupe","Débardeur",
            "Cendre","Calypso","Luciole","Faucon","Carrière","Bélier","Bastion","Nautile","Sélène","Transit",
            "Forage","Colosse","Rempart","Abysses","Orion","Rafale","Prospecteur","Titan","Égide","Hadal",
            "Minuit","Éclair","Foreuse","Atlas");
    static final List<String> VOLUMES=List.of("Première garde","Nuits sans feu","Le fleuve","Ligne de crête",
            "Zone rouge","Après la pluie","Le dernier convoi","Point de rupture");
    static final List<String> PARTS=List.of("Bottes","Jambières","Plastron","Casque");
    static final List<Material> ARMOR=List.of(Material.LEATHER_BOOTS,Material.LEATHER_LEGGINGS,
            Material.LEATHER_CHESTPLATE,Material.LEATHER_HELMET);
    static final List<String> POWERS=List.of("Résistance","Apnée","Vision nocturne","Vitesse","Célérité","Force");
    static String id(int suit,int part) { return "suit_"+suit+"_"+part; }

    static void dye(ItemStack stack,int i) {
        stack.editMeta(org.bukkit.inventory.meta.LeatherArmorMeta.class,m->
                m.setColor(Color.fromRGB(java.awt.Color.HSBtoRGB(i*.618034f,.32f,.45f+i/6*.09f)&0xffffff)));
    }

    public static String find(PlaceType place,Random r) {
        int roll=r.nextInt(100);
        return switch(place) {
            case SUPERMARKET,MARKET -> roll<18?"cart":roll<36?"backpack":null;
            case BEDROOM,HOUSE,CELLAR,STOCKPILE -> roll<9?"backpack":null;
            case CLOTHING, SURVIVOR -> roll<74?id(r.nextInt(30),r.nextInt(4)):roll<88?"backpack":null;
            case SCHOOL,TOWN_HALL,CHURCH -> roll<50?Skill.values()[r.nextInt(5)].manualId()+"_vol"+(1+r.nextInt(8)):null;
            case ARMORY,MILITARY,RESERVE,QUARANTINE -> roll<7?"thermal":roll<17?"marksman":roll<36?"carbine":
                    roll<42?ItemRegistry.LASER_TURRET:roll==42?ItemRegistry.LASER_TURRET_GOLD:
                    roll<51?"sentry_bullet":roll<54?"sentry_rocket":roll==54?"laser_red":roll<61?"parachute":null;
            case POLICE,PATROL,BANK -> roll<9?"bunker_plan":roll<21?"carbine":null;
            default -> null;
        };
    }

    private static final NamespacedKey WEIGHT = new NamespacedKey("duckcatmine", "backpack_weight");
    private final DuckCatApocalypse plugin;
    private final Map<UUID,SuitTrait> traits=new HashMap<>();
    private final Map<UUID,ThermalSight> heat=new HashMap<>();
    private final Map<UUID,ItemDisplay> packs=new HashMap<>();
    private final Map<UUID,Integer> pages=new HashMap<>();
    public Expedition(DuckCatApocalypse plugin) { this.plugin=plugin; }
    private boolean active(Player p) {
        return plugin.scenario().isEnabled() && p.getWorld()==plugin.scenario().world()
                && plugin.sessions().canAssist(p) && !p.isDead();
    }
    static int pockets(String id) { return "backpack".equals(id)?2:"cart".equals(id)?6:0; }

    static NamespacedKey pocketKey(int page) {
        return Objects.requireNonNull(NamespacedKey.fromString("duckcatmine:pocket_" + page));
    }

    static void closePocket(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Pocket) player.closeInventory();
    }

    static final class Pocket implements InventoryHolder {
        final Inventory inventory;
        final NamespacedKey key;
        final ItemStack original;
        final int slot;
        Pocket(ItemStack item,int slot,int page,int count) {
            this.slot=slot;
            original=item.clone();
            key=pocketKey(page);
            inventory=Bukkit.createInventory(this,36,Component.text("Compartiment "+(page+1)+" / "+count));
            byte[] data=item.getPersistentDataContainer().get(key,PersistentDataType.BYTE_ARRAY);
            if(data!=null) inventory.setContents(ItemStack.deserializeItemsFromBytes(data));
        }
        public Inventory getInventory() { return inventory; }
    }

    @EventHandler(priority=EventPriority.HIGH)
    public void open(PlayerInteractEvent event) {
        if(!event.getAction().isRightClick() || event.getHand()!=EquipmentSlot.HAND) return;
        Player p=event.getPlayer();
        if (event.getClickedBlock()!=null && Tag.BEDS.isTagged(event.getClickedBlock().getType())) return;
        int n=pockets(plugin.items().idOf(event.getItem()));
        if(n==0 || !active(p)) return;
        event.setCancelled(true);
        var uuid=p.getUniqueId();
        int page=Math.floorMod(pages.getOrDefault(uuid,0)+(p.isSneaking()?1:0),n);
        pages.put(uuid,page);
        p.sendMessage(Component.text("Poche "+(page+1)+" / "+n+" · Ferme puis fais Maj + clic droit pour changer."));
        p.openInventory(new Pocket(event.getItem(),p.getInventory().getHeldItemSlot(),page,n).inventory);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof Pocket pocket)) return;
        if(e.getClickedInventory()==e.getWhoClicked().getInventory() && e.getSlot()==pocket.slot
                || e.getClick().isKeyboardClick() || e.getClick()==ClickType.DOUBLE_CLICK
                || e.getClick()==ClickType.SWAP_OFFHAND || forbidden(e.getCurrentItem()) || forbidden(e.getCursor()))
            e.setCancelled(true);
    }
    private boolean forbidden(ItemStack stack) {
        return stack!=null && (pockets(plugin.items().idOf(stack))>0 || stack.getType().name().endsWith("SHULKER_BOX")
                || stack.getType().name().endsWith("BUNDLE"));
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if(e.getView().getTopInventory().getHolder() instanceof Pocket) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void death(org.bukkit.event.entity.PlayerDeathEvent e) {
        var p=e.getEntity();
        release(p);
        closePocket(p);
    }

    @EventHandler public void leave(org.bukkit.event.player.PlayerQuitEvent e) {
        release(e.getPlayer());
        pages.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler public void changeWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) {
        release(e.getPlayer());
    }

    @EventHandler public void close(InventoryCloseEvent e) {
        if(!(e.getInventory().getHolder() instanceof Pocket pocket)) return;
        var bag=e.getPlayer().getInventory().getItem(pocket.slot);
        if(!pocket.original.equals(bag)) return;
        byte[] bytes=ItemStack.serializeItemsAsBytes(e.getInventory().getContents());
        bag.editPersistentDataContainer(data->data.set(pocket.key,PersistentDataType.BYTE_ARRAY,bytes));
        e.getPlayer().getInventory().setItem(pocket.slot,bag);
    }

    public void tick() {
        Set<UUID> equipped=new HashSet<>(),visible=new HashSet<>(),carrying=new HashSet<>();
        if(plugin.scenario().isEnabled() && plugin.scenario().world()!=null)
            for(Player p:plugin.scenario().world().getPlayers()) if(active(p)) {
                if (armor(p)) equipped.add(p.getUniqueId());
                if(plugin.items().is(p.getInventory().getHelmet(),"thermal")) {
                    visible.add(p.getUniqueId());
                    heat.computeIfAbsent(p.getUniqueId(), id -> new ThermalSight()).update(plugin,p);
                }
                int count = backpacks(p);
                weight(p, count, true);
                if (count > 0) {
                    carrying.add(p.getUniqueId());
                    pack(p);
                }
            }
        traits.entrySet().removeIf(e -> {
            if (equipped.contains(e.getKey())) return false;
            var p = Bukkit.getPlayer(e.getKey());
            if (p != null) e.getValue().apply(p,false);
            return true;
        });
        heat.entrySet().removeIf(e->{
            if(visible.contains(e.getKey())) return false;
            e.getValue().close(Bukkit.getPlayer(e.getKey()));
            return true;
        });
        packs.entrySet().removeIf(e->{
            if(carrying.contains(e.getKey())) return false;
            Player player = Bukkit.getPlayer(e.getKey());
            if (player != null) weight(player, 0);
            e.getValue().remove();
            return true;
        });
    }

    private int backpacks(Player p) {
        var inv = p.getInventory();
        int count = 0;
        boolean editing = p.getOpenInventory().getTopInventory().getHolder() instanceof Pocket;
        // The main hand is already in the hotbar. Never inspect a pocket or a chest.
        for (int slot = 0; slot < 36; slot++) {
            var stack = inv.getItem(slot);
            if (!plugin.items().is(stack,"backpack")) continue;
            count += stack.getAmount();
            if (!editing && GunModels.apply(stack,"backpack")) inv.setItem(slot,stack);
        }
        var off = inv.getItemInOffHand();
        if (plugin.items().is(off, "backpack")) count += off.getAmount();
        var cursor = p.getItemOnCursor();
        if (plugin.items().is(cursor, "backpack")) count += cursor.getAmount();
        return count;
    }

    static double speedFactor(int count) {
        return Math.pow(0.8, count);
    }

    /** One transient modifier preserves boots, endurance, sprint and potion bonuses. */
    private static void weight(LivingEntity carrier, int count) {
        weight(carrier, count, false);
    }

    private static void weight(LivingEntity carrier, int count, boolean notify) {
        var speed = carrier.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        var current = speed.getModifier(WEIGHT);
        if (current == null && count == 0) return;
        double amount = speedFactor(count) - 1;
        if (current != null) {
            if (current.getAmount() == amount) return;
            speed.removeModifier(WEIGHT);
        }
        if (count > 0) speed.addTransientModifier(new AttributeModifier(WEIGHT, amount,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        if (notify && carrier instanceof Player player) {
            player.sendMessage(Component.text(count == 0 ? "Sac déposé · vitesse rétablie."
                    : count + (count == 1 ? " sac" : " sacs") + " · vitesse conservée "
                    + String.format(Locale.FRANCE, "%.1f", 100 * speedFactor(count)) + " %"));
        }
    }

    public static void verifyWeight(LivingEntity carrier) {
        var speed = Objects.requireNonNull(carrier.getAttribute(Attribute.MOVEMENT_SPEED));
        double base = speed.getValue();
        for (int n : new int[]{1, 2, 2, 3, 1, 0}) {
            weight(carrier, n);
            if (Math.abs(speed.getValue() - base * speedFactor(n)) > 1e-8)
                throw new IllegalStateException("Vitesse incorrecte pour " + n + " sac(s)");
        }
        if (speed.getModifier(WEIGHT) != null) throw new IllegalStateException("Poids résiduel");
    }

    static int complete(String[] pieces) {
        if (pieces.length != 4 || pieces[0] == null || !pieces[0].startsWith("suit_")) return -1;
        for (int i = 0; i < SUITS.size(); i++) {
            if (!id(i,0).equals(pieces[0])) continue;
            for (int j = 1; j < 4; j++) if (!id(i,j).equals(pieces[j])) return -1;
            return i;
        }
        return -1;
    }

    private boolean armor(Player p) {
        var gear = p.getInventory().getArmorContents();
        int i = complete(Arrays.stream(gear).map(plugin.items()::idOf).toArray(String[]::new));
        if (i < 0) return false;
        SuitTrait next = SuitTrait.of(i);
        SuitTrait old = traits.put(p.getUniqueId(), next);
        if (old != null && old != next) old.apply(p, false);
        next.apply(p, true);
        var power=switch(i%6) {
            case 0 -> PotionEffectType.RESISTANCE;
            case 1 -> PotionEffectType.WATER_BREATHING;
            case 2 -> PotionEffectType.NIGHT_VISION;
            case 3 -> PotionEffectType.SPEED;
            case 4 -> PotionEffectType.HASTE;
            default -> PotionEffectType.STRENGTH;
        };
        p.addPotionEffect(new PotionEffect(power,i%6==2?250:32,i>=24 && i%6!=0?1:0,true,false));
        return true;
    }

    private void release(Player player) {
        var trait = traits.remove(player.getUniqueId());
        if (trait != null) trait.apply(player,false);
        var sight = heat.remove(player.getUniqueId());
        if (sight != null) sight.close(player);
        weight(player, 0);
        var display = packs.remove(player.getUniqueId());
        if (display != null) display.remove();
    }

    static Location packPosition(Location at, float bodyYaw, boolean crouching) {
        Location pos = at.clone();
        pos.setYaw(bodyYaw);
        pos.setPitch(0);
        return pos.add(pos.getDirection().multiply(-.36)).add(0, crouching ? .83 : 1.04, 0);
    }

    private static ItemDisplay spawnPack(Location pos) {
        return pos.getWorld().spawn(pos, ItemDisplay.class, d -> {
            // Hide before the first tracking packet, including on reconnect.
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            var icon = ItemStack.of(Material.PAPER);
            GunModels.apply(icon, "backpack");
            d.setItemStack(icon);
            d.setTeleportDuration(1);
            var t = d.getTransformation();
            t.getScale().set(.73f);
            d.setTransformation(t);
        });
    }

    static boolean packVisible(UUID wearer, UUID viewer, boolean seesWearer) {
        return !wearer.equals(viewer) && seesWearer;
    }

    private void pack(Player wearer) {
        var id = wearer.getUniqueId();
        var display = packs.get(id);
        if (display == null || !display.isValid() || display.getWorld() != wearer.getWorld()) {
            if (display != null) display.remove();
            display = spawnPack(packPosition(wearer.getLocation(), wearer.getBodyYaw(), wearer.isSneaking()));
            packs.put(id, display);
        }
        for (Player viewer : wearer.getWorld().getPlayers()) {
            boolean visible = packVisible(id, viewer.getUniqueId(), viewer.canSee(wearer));
            if (visible && !viewer.canSee(display)) viewer.showEntity(plugin, display);
            if (!visible && viewer.canSee(display)) viewer.hideEntity(plugin, display);
        }
    }

    /** Only the visual follows at server tick rate. Inventory and weight stay on the one-second clock. */
    public void followPacks() {
        for (var entry : packs.entrySet()) {
            var display = entry.getValue();
            if (!display.isValid()) continue;
            Player wearer = Bukkit.getPlayer(entry.getKey());
            if (wearer == null || wearer.isDead() || wearer.getWorld() != display.getWorld()) continue;
            Location pos = packPosition(wearer.getLocation(), wearer.getBodyYaw(), wearer.isSneaking());
            if (!pos.equals(display.getLocation())) display.teleport(pos);
        }
    }

    public static void verifyPack(LivingEntity carrier) {
        var display = spawnPack(packPosition(carrier.getLocation(), carrier.getBodyYaw(), false));
        try {
            if (display.isVisibleByDefault() || display.isPersistent() || display.getTeleportDuration() != 1)
                throw new IllegalStateException("Visibilité ou suivi du sac incorrect");
        } finally {
            display.remove();
        }
    }

    public static void verifyProfiles(Mob mob) {
        SuitTrait.ANCHOR.apply(mob, true);
        try {
            var marker = ThermalSight.create(mob);
            try {
                if (!marker.isSeeThrough() || marker.isPersistent() || marker.isVisibleByDefault())
                    throw new IllegalStateException("Signal thermique non privé");
            } finally { marker.remove(); }
        } finally { SuitTrait.ANCHOR.apply(mob, false); }
    }

    public void stop() {
        for (Player player : Bukkit.getOnlinePlayers()) release(player);
        traits.clear();
        heat.values().forEach(s -> s.close(null));
        heat.clear();
        packs.values().forEach(Entity::remove);
        packs.clear();
        pages.clear();
    }
}
