package org.duckcatmine.apocalypse.vehicles;

import java.nio.ByteBuffer;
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
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.scenario.RefugeArea;

/** One native inventory per open boot. The body PDC travels with the car up to the refuge perimeter. */
final class VehicleHold implements Listener {
    private static final class Hold implements InventoryHolder {
        final Vehicle vehicle;
        final Entity body;
        final Inventory inventory;
        boolean dirty;

        Hold(Vehicle vehicle, Entity body, int slots, String title) {
            this.vehicle = vehicle;
            this.body = body;
            inventory = Bukkit.createInventory(this, slots, Component.text(title, NamedTextColor.GOLD));
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Vehicle> vehicles;
    private final Map<UUID, Hold> opened = new HashMap<>();

    VehicleHold(DuckCatApocalypse plugin, Map<UUID, Vehicle> vehicles) {
        this.plugin = plugin;
        this.vehicles = vehicles;
    }

    /** Ground coordinates relative to the vehicle. Model +Z is the front. Allow a small loading angle. */
    static boolean atRear(Vehicle vehicle, double x, double y, double z) {
        double yaw = Math.toRadians(vehicle.yaw);
        double dx = x - vehicle.x, dy = y - vehicle.y, dz = z - vehicle.z;
        double behind = Math.sin(yaw) * dx - Math.cos(yaw) * dz - vehicle.model.halfLength();
        double side = Math.cos(yaw) * dx + Math.sin(yaw) * dz;
        return behind >= -.45 && Math.abs(side) <= vehicle.model.halfWidth() + 1
                && Math.abs(dy) <= 1.5 && behind * behind + side * side + dy * dy <= 9;
    }

    private static boolean atRear(Vehicle vehicle, Player player) {
        Location at = player.getLocation();
        return vehicle.world.equals(at.getWorld()) && atRear(vehicle, at.getX(), at.getY(), at.getZ());
    }

    /** Parking stays outside the protected square. A nearby boot can be unloaded on foot. */
    static boolean unloading(Vehicle vehicle, RefugeArea refuge) {
        return refuge.near((int) Math.floor(vehicle.x), (int) Math.floor(vehicle.z), 6);
    }

    private boolean eligible(Player player, Vehicle vehicle) {
        return player.isOnline() && !player.isDead() && !player.isInsideVehicle()
                && player.getGameMode() == GameMode.SURVIVAL && plugin.scenario().isEnabled()
                && plugin.sessions().isSurvivor(player) && !plugin.sessions().isTransitioning(player)
                && !plugin.intro().playing(player) && vehicles.get(vehicle.id) == vehicle;
    }

    /** Called for an empty-hand click on either the interaction or a solid parking cell. */
    boolean interact(Player player, Vehicle vehicle) {
        if (!eligible(player, vehicle)) return true;
        Entity body = vehicle.body == null ? null : Bukkit.getEntity(vehicle.body);
        if (body == null || !body.isValid()) return true;
        boolean wreck = vehicle.model == VehicleModel.WRECK;
        if (wreck && !body.getPersistentDataContainer().has(plugin.keys().vehicleHold)) return false;
        if (vehicle.model == VehicleModel.MOTORBIKE || !atRear(vehicle, player)) {
            if (!player.isSneaking()) return false;
            Text.info(player, vehicle.model == VehicleModel.MOTORBIKE
                    ? "La moto n’a pas de coffre." : "Place-toi derrière le véhicule puis clique droit à main vide.");
            return true;
        }
        if (!vehicle.stationary()) {
            Text.warn(player, "Le véhicule doit être à l’arrêt et tous ses occupants doivent descendre.");
            return true;
        }
        Hold hold;
        try {
            hold = load(vehicle, body);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Coffre illisible, données conservées pour " + vehicle.id, e);
            Text.error(player, "Le coffre est illisible. Son contenu a été préservé.");
            return true;
        }
        if (hold.inventory.getViewers().contains(player)) return true;
        if (player.openInventory(hold.inventory) != null)
            vehicle.world.playSound(player.getLocation(), Sound.BLOCK_BARREL_OPEN, .8f, 1.1f);
        else if (hold.inventory.getViewers().isEmpty()) opened.remove(vehicle.id, hold);
        return true;
    }

    private Hold load(Vehicle vehicle, Entity body) {
        Hold existing = opened.get(vehicle.id);
        if (existing != null) return existing;
        byte[] raw = body.getPersistentDataContainer().get(plugin.keys().vehicleHold, PersistentDataType.BYTE_ARRAY);
        int slots = raw == null ? vehicle.model.holdSlots() : checkedSlots(raw, vehicle.model);
        String title = vehicle.model == VehicleModel.WRECK ? "Épave · Retrait uniquement"
                : unloading(vehicle, plugin.scenario().refugeArea()) ? "Déchargement · Refuge" : "Coffre · " + vehicle.model.label();
        Hold hold = new Hold(vehicle, body, slots, title);
        if (raw != null) hold.inventory.setContents(ItemStack.deserializeItemsFromBytes(raw));
        opened.put(vehicle.id, hold);
        return hold;
    }

    /** Paper v1 writes a count and a length per stack. Check before Paper allocates from these lengths. */
    static int checkedSlots(byte[] raw, VehicleModel model) {
        ByteBuffer data = ByteBuffer.wrap(raw);
        if (data.remaining() < 5 || data.get() != 1) throw new IllegalArgumentException("Format de coffre inconnu");
        int count = data.getInt();
        int capacity = model == VehicleModel.WRECK ? count : model.holdSlots();
        if (count < 9 || count > 27 || count % 9 != 0 || count > capacity)
            throw new IllegalArgumentException("Capacité de coffre incohérente");
        for (int i = 0; i < count; i++) {
            if (data.remaining() < 4) throw new IllegalArgumentException("Coffre tronqué");
            int size = data.getInt();
            if (size < 0 || size > data.remaining()) throw new IllegalArgumentException("Objet tronqué");
            data.position(data.position() + size);
        }
        if (data.hasRemaining()) throw new IllegalArgumentException("Données de coffre excédentaires");
        return capacity;
    }

    private void flush(Hold hold) {
        if (!hold.dirty) return;
        var data = hold.body.getPersistentDataContainer();
        if (hold.inventory.isEmpty()) data.remove(plugin.keys().vehicleHold);
        else data.set(plugin.keys().vehicleHold, PersistentDataType.BYTE_ARRAY,
                ItemStack.serializeItemsAsBytes(hold.inventory.getContents()));
        hold.dirty = false;
    }

    /** Close every viewer before removing the old display. Copy even unreadable bytes verbatim. */
    byte[] takeSnapshot(Vehicle vehicle) {
        close(vehicle);
        Entity body = Bukkit.getEntity(vehicle.body);
        if (body == null) throw new IllegalStateException("Carrosserie absente pour " + vehicle.id);
        return body.getPersistentDataContainer().get(plugin.keys().vehicleHold, PersistentDataType.BYTE_ARRAY);
    }

    void restore(Vehicle vehicle, byte[] raw) {
        if (raw == null) return;
        Entity body = Bukkit.getEntity(vehicle.body);
        if (body == null) throw new IllegalStateException("Nouvelle carrosserie absente pour " + vehicle.id);
        body.getPersistentDataContainer().set(plugin.keys().vehicleHold, PersistentDataType.BYTE_ARRAY, raw);
    }

    private boolean valid(Hold hold, HumanEntity viewer) {
        Vehicle vehicle = hold.vehicle;
        return viewer instanceof Player player && opened.get(vehicle.id) == hold && vehicle.stationary()
                && hold.body.isValid() && hold.body.getUniqueId().equals(vehicle.body)
                && eligible(player, vehicle) && atRear(vehicle, player);
    }

    /** Wrecks allow withdrawals only. In particular a hotbar swap or reverse shift-click could deposit loot. */
    static boolean withdrawal(boolean top, InventoryAction action) {
        if (!top) return action != InventoryAction.MOVE_TO_OTHER_INVENTORY;
        return switch (action) {
            case PICKUP_ALL, PICKUP_SOME, PICKUP_HALF, PICKUP_ONE, MOVE_TO_OTHER_INVENTORY -> true;
            default -> false;
        };
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Hold hold)) return;
        boolean top = event.getRawSlot() >= 0 && event.getRawSlot() < hold.inventory.getSize();
        if (!valid(hold, event.getWhoClicked()) || hold.vehicle.model == VehicleModel.WRECK && !withdrawal(top, event.getAction()))
            event.setCancelled(true);
        else hold.dirty = true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Hold hold)) return;
        if (!valid(hold, event.getWhoClicked()) || hold.vehicle.model == VehicleModel.WRECK
                && event.getRawSlots().stream().anyMatch(slot -> slot < hold.inventory.getSize()))
            event.setCancelled(true);
        else hold.dirty = true;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Hold hold)) return;
        flush(hold);
        // The closing viewer can still be in the list during this callback.
        if (hold.inventory.getViewers().stream().allMatch(event.getPlayer()::equals))
            opened.remove(hold.vehicle.id, hold);
    }

    /** The server commits clicks after the inventory events. Persist changes on the following tick. */
    void tick() {
        if (opened.isEmpty()) return;
        for (Hold hold : List.copyOf(opened.values())) {
            flush(hold);
            for (HumanEntity viewer : List.copyOf(hold.inventory.getViewers()))
                if (!valid(hold, viewer)) viewer.closeInventory();
        }
    }

    void close(Vehicle vehicle) {
        Hold hold = opened.get(vehicle.id);
        if (hold == null) return;
        flush(hold);
        opened.remove(vehicle.id);
        List.copyOf(hold.inventory.getViewers()).forEach(HumanEntity::closeInventory);
    }

    void closeAll() {
        for (Hold hold : List.copyOf(opened.values())) close(hold.vehicle);
    }

    /** Disposable Paper fixture. Exercise shared access, body replacement and recovery from a wreck. */
    void selfTest(Vehicle vehicle, Runnable destroy) {
        Entity body = Bukkit.getEntity(vehicle.body);
        Hold first = load(vehicle, body);
        int size = vehicle.model.holdSlots();
        if (first.inventory.getSize() != size || load(vehicle, body).inventory != first.inventory)
            throw new IllegalStateException("Coffre non partagé ou taille incorrecte");
        first.inventory.setItem(0, ItemStack.of(Material.DIAMOND, 7));
        ItemStack can = plugin.items().create(ItemRegistry.JERRYCAN, 1);
        plugin.items().setFuel(can, 3.25);
        first.inventory.setItem(1, can);
        first.dirty = true;
        tick();
        close(vehicle);
        Hold reopened = load(vehicle, body);
        if (reopened == first || reopened.inventory.getItem(0) == null)
            throw new IllegalStateException("Coffre absent après le rechargement");
        // The last transaction must survive even if the body is replaced before the next tick.
        reopened.inventory.setItem(size - 1, plugin.items().create(ItemRegistry.REPAIR_KIT, 1));
        reopened.dirty = true;
        destroy.run();
        Entity wreck = Bukkit.getEntity(vehicle.body);
        if (vehicle.model != VehicleModel.WRECK || wreck == null || wreck.getUniqueId().equals(body.getUniqueId()))
            throw new IllegalStateException("Carrosserie non remplacée");
        Hold again = load(vehicle, wreck);
        ItemStack diamonds = again.inventory.getItem(0);
        if (again == reopened || again.inventory.getSize() != size || diamonds == null || diamonds.getAmount() != 7
                || diamonds.getType() != Material.DIAMOND || plugin.items().fuel(again.inventory.getItem(1)) != plugin.items().fuel(can)
                || !plugin.items().is(again.inventory.getItem(size - 1), ItemRegistry.REPAIR_KIT))
            throw new IllegalStateException("Cargaison non conservée au rechargement");
        again.inventory.clear();
        again.dirty = true;
        if (takeSnapshot(vehicle) != null) throw new IllegalStateException("Cargaison encore présente après retrait");
    }
}
