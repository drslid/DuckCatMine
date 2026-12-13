package org.duckcatmine.apocalypse.fauna;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.items.StoredInventory;

/** Nine private slots on the animal. Never use the horse's equipment inventory or a player profile for storage. */
public final class Saddlebags implements Listener {
    static final int CAPACITY = 9;
    private static final double REACH = 4.5;
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Pack> open = new HashMap<>();

    private static final class Pack implements InventoryHolder {
        final Tameable animal;
        final Inventory inventory;
        boolean dirty;

        Pack(Tameable animal) {
            this.animal = animal;
            String title = animal instanceof Wolf ? "Sacoches du chien" : "Sacoches du cheval";
            inventory = Bukkit.createInventory(this, CAPACITY, Component.text(title, NamedTextColor.GOLD));
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    public Saddlebags(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Generated horses are tame and saddled but have no owner. Riding stays open to other survivors. */
    void claim(Horse horse, Player rider) {
        if (horse.getOwnerUniqueId() != null || !survivor(rider) || !horse.isTamed()
                || !horse.getWorld().equals(rider.getWorld())) return;
        horse.setOwner(rider);
        Text.good(rider, "Ce cheval te reconnaît. À pied, accroupis-toi et clique droit à main vide pour ouvrir les 9 cases des sacoches.");
    }

    private boolean survivor(Player player) {
        return player.isOnline() && !player.isDead() && player.getGameMode() == GameMode.SURVIVAL
                && plugin.scenario().isEnabled() && plugin.clock().running() && plugin.sessions().isSurvivor(player)
                && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player);
    }

    private boolean companion(Tameable animal) {
        return animal.isTamed() && (animal instanceof Horse || plugin.dogs().isDog(animal))
                && !animal.getPersistentDataContainer().has(plugin.keys().incubation)
                && !plugin.mobs().isScenarioMob(animal) && plugin.scenario().isScenarioWorld(animal.getWorld());
    }

    static boolean withinReach(UUID owner, UUID viewer, double distanceSquared) {
        return viewer.equals(owner) && distanceSquared >= 0 && distanceSquared <= REACH * REACH;
    }

    private boolean allowed(Tameable animal, HumanEntity viewer) {
        return viewer instanceof Player player && survivor(player) && !player.isInsideVehicle()
                && animal.isValid() && !animal.isDead() && animal.getPassengers().isEmpty()
                && animal.getWorld().equals(player.getWorld()) && companion(animal)
                && withinReach(animal.getOwnerUniqueId(), player.getUniqueId(),
                        animal.getLocation().distanceSquared(player.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!player.isSneaking() || !player.getInventory().getItemInMainHand().isEmpty()
                || !(event.getRightClicked() instanceof Tameable animal) || !companion(animal)) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND || !survivor(player)) return;
        if (!allowed(animal, player)) {
            if (animal instanceof Horse && animal.getOwnerUniqueId() == null)
                Text.info(player, "Monte une première fois sur ce cheval pour qu’il te reconnaisse.");
            else if (!player.getUniqueId().equals(animal.getOwnerUniqueId()))
                Text.warn(player, "Seul le maître de ce compagnon peut ouvrir ses sacoches.");
            else Text.info(player, "Descends de selle et approche-toi de ton compagnon.");
            return;
        }
        UUID id = animal.getUniqueId();
        if (open.containsKey(id)) return;
        Pack pack;
        try {
            pack = load(animal);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Sacoches illisibles sur " + id, e);
            Text.error(player, "Ouverture impossible. Les données de tes sacoches sont préservées.");
            return;
        }
        if (player.openInventory(pack.inventory) == null) open.remove(id, pack);
        else player.playSound(animal.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, .55f, .9f);
    }

    private ItemStack[] read(Tameable animal) {
        var data = animal.getPersistentDataContainer();
        if (!data.has(plugin.keys().saddlebags)) return new ItemStack[0];
        byte[] raw = data.get(plugin.keys().saddlebags, PersistentDataType.BYTE_ARRAY);
        StoredInventory.checkedSlots(raw, CAPACITY);
        return ItemStack.deserializeItemsFromBytes(raw);
    }

    private Pack load(Tameable animal) {
        return open.computeIfAbsent(animal.getUniqueId(), ignored -> {
            Pack pack = new Pack(animal);
            pack.inventory.setContents(read(animal));
            return pack;
        });
    }

    private void save(Pack pack) {
        if (!pack.dirty) return;
        var data = pack.animal.getPersistentDataContainer();
        if (pack.inventory.isEmpty()) data.remove(plugin.keys().saddlebags);
        else data.set(plugin.keys().saddlebags, PersistentDataType.BYTE_ARRAY,
                ItemStack.serializeItemsAsBytes(pack.inventory.getContents()));
        pack.dirty = false;
    }

    /** Recheck every transfer, including shift-clicks, hotbar swaps and multi-slot drags. */
    private void check(Inventory inventory, HumanEntity viewer, Cancellable event, boolean changing) {
        if (!(inventory.getHolder(false) instanceof Pack pack)) return;
        if (open.get(pack.animal.getUniqueId()) != pack || !allowed(pack.animal, viewer)) event.setCancelled(true);
        else if (changing) pack.dirty = true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        check(event.getInventory(), event.getPlayer(), event, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        check(event.getInventory(), event.getWhoClicked(), event, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        check(event.getInventory(), event.getWhoClicked(), event, true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof Pack pack && open.get(pack.animal.getUniqueId()) == pack) {
            save(pack);
            open.remove(pack.animal.getUniqueId(), pack);
        }
    }

    private void close(Pack pack) {
        save(pack);
        open.remove(pack.animal.getUniqueId(), pack);
        List.copyOf(pack.inventory.getViewers()).forEach(HumanEntity::closeInventory);
    }

    /** Inventory operations commit after the click event. Only open views are visited. */
    public void tick() {
        for (Pack pack : List.copyOf(open.values())) {
            save(pack);
            var viewers = pack.inventory.getViewers();
            if (viewers.isEmpty() || !allowed(pack.animal, viewers.getFirst())) close(pack);
        }
    }

    public void closeAll() {
        for (Pack pack : List.copyOf(open.values())) close(pack);
    }

    @EventHandler
    public void onSave(WorldSaveEvent event) {
        if (plugin.scenario().isScenarioWorld(event.getWorld())) open.values().forEach(this::save);
    }

    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        if (open.isEmpty() || !plugin.scenario().isScenarioWorld(event.getWorld())) return;
        for (Entity entity : event.getEntities()) {
            Pack pack = open.get(entity.getUniqueId());
            if (pack != null) close(pack);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(EntityTeleportEvent event) {
        if (event.getEntity() instanceof Tameable animal && companion(animal) && event.getTo() != null
                && !event.getFrom().getWorld().equals(event.getTo().getWorld())) event.setCancelled(true);
    }

    /** Vanilla drops the saddle and armor separately. Keep the PDC intact if another listener cancels death. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Tameable animal) || !plugin.scenario().isScenarioWorld(animal.getWorld())) return;
        Pack pack = open.get(animal.getUniqueId());
        if (pack != null) close(pack);
        try {
            for (ItemStack item : read(animal)) if (item != null && !item.isEmpty()) event.getDrops().add(item);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Sacoches illisibles au décès de " + animal.getUniqueId(), e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeathConfirmed(EntityDeathEvent event) {
        if (event.getEntity() instanceof Tameable animal && plugin.scenario().isScenarioWorld(animal.getWorld()))
            animal.getPersistentDataContainer().remove(plugin.keys().saddlebags);
    }

    /** Paper fixture in the unused space high above the disposable city. */
    public String selfTest(Location base) {
        var world = base.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !Bukkit.getOnlinePlayers().isEmpty()
                || !world.getNearbyEntitiesByType(Item.class, base, 5).isEmpty())
            throw new IllegalStateException("Zone de test des sacoches occupée");
        for (Class<? extends Tameable> type : List.of(Wolf.class, Horse.class)) {
            Tameable animal = world.spawn(base, type, a -> {
                a.setAdult();
                a.setAI(false);
                a.setTamed(true);
                a.setPersistent(false);
            });
            try {
                if (animal instanceof Horse horse) horse.getInventory().setSaddle(ItemStack.of(Material.SADDLE));
                Pack first = load(animal);
                if (!companion(animal) || load(animal) != first || first.inventory.getSize() != CAPACITY)
                    throw new IllegalStateException("Sacoches absentes ou dédoublées");
                ItemStack can = plugin.items().create(ItemRegistry.JERRYCAN, 1);
                plugin.items().setFuel(can, 2.5);
                first.inventory.setItem(8, can);
                first.dirty = true;
                close(first);
                Pack again = load(animal);
                if (again == first || plugin.items().fuel(again.inventory.getItem(8)) != plugin.items().fuel(can)
                        || animal instanceof Horse horse && horse.getInventory().getSaddle() == null)
                    throw new IllegalStateException("Sacoches, équipement ou métadonnées perdus");
                again.inventory.clear();
                again.dirty = true;
                close(again);
                if (animal.getPersistentDataContainer().has(plugin.keys().saddlebags))
                    throw new IllegalStateException("Retrait non enregistré");
                Pack last = load(animal);
                last.inventory.setItem(0, ItemStack.of(Material.DIAMOND, 3));
                last.dirty = true;
                animal.setHealth(0);
                int count = world.getNearbyEntitiesByType(Item.class, base, 5).stream().map(Item::getItemStack)
                        .filter(stack -> stack.getType() == Material.DIAMOND).mapToInt(ItemStack::getAmount).sum();
                if (count != 3 || open.containsKey(animal.getUniqueId()) || read(animal).length != 0)
                    throw new IllegalStateException("Dépôt final perdu ou dupliqué sur " + type.getSimpleName() + " (" + count + ")");
            } finally {
                open.remove(animal.getUniqueId());
                animal.remove();
                world.getNearbyEntitiesByType(Item.class, base, 5).forEach(Entity::remove);
            }
        }
        return "Chien et cheval · 9 cases, selle indépendante, données restaurées, retrait et chute unique au décès";
    }
}
