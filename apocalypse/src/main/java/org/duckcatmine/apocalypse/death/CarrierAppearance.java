package org.duckcatmine.apocalypse.death;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The native zombie keeps its gait and hitbox. Only its viewers see the owner's outfit. */
public final class CarrierAppearance implements AutoCloseable {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND);

    /** Dimensions in pixels, measured from the carrier's feet. At zero yaw the zombie faces +Z. */
    record Part(Material material, int x, int y, int z, int width, int height, int depth) {
        Transformation pose(float yaw, float scale, Vector3f anchor) {
            Quaternionf turn = new Quaternionf().rotationY((float) Math.toRadians(-yaw));
            Vector3f corner = new Vector3f(x, y, z).mul(scale / 16).rotate(turn).add(anchor);
            return new Transformation(corner, turn, new Vector3f(width, height, depth).mul(scale / 16), new Quaternionf());
        }
    }

    static final List<Part> PACK = List.of(
            new Part(Material.BROWN_WOOL, -4, 13, -8, 8, 10, 5),
            new Part(Material.SPRUCE_PLANKS, -4, 19, -9, 8, 4, 1),
            new Part(Material.DARK_OAK_PLANKS, -3, 14, -9, 6, 4, 1),
            new Part(Material.RAW_GOLD_BLOCK, -1, 18, -10, 2, 2, 2),
            new Part(Material.GREEN_WOOL, -5, 23, -7, 10, 3, 4));

    private final Zombie carrier;
    private final Map<EquipmentSlot, ItemStack> costume;
    private final List<BlockDisplay> parts = new ArrayList<>();
    private boolean closed;
    private int frames;

    private CarrierAppearance(Zombie carrier, Map<EquipmentSlot, ItemStack> costume) {
        this.carrier = carrier;
        this.costume = costume;
    }

    /** Snapshot on the server thread. Never store container contents, lore, attributes or item identity in the costume. */
    public static byte[] capture(Player player, UUID owner, List<ItemStack> drops) {
        try {
            var outfit = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
            outfit.put(EquipmentSlot.HEAD, head(player, owner));
            if (player != null && owner.equals(player.getUniqueId())) {
                for (EquipmentSlot slot : SLOTS) {
                    if (slot == EquipmentSlot.HEAD) continue;
                    ItemStack item = player.getInventory().getItem(slot);
                    if (item != null && !item.isEmpty()) outfit.put(slot, cosmetic(item));
                }
            } else {
                // Older saved inventories may only be available as a flattened list of carried items.
                for (ItemStack item : drops) {
                    if (item == null || item.isEmpty()) continue;
                    var wearable = item.getData(DataComponentTypes.EQUIPPABLE);
                    if (wearable == null) continue;
                    switch (wearable.slot()) {
                        case CHEST, LEGS, FEET -> outfit.put(wearable.slot(), cosmetic(item));
                        default -> { }
                    }
                }
            }
            return ItemStack.serializeItemsAsBytes(SLOTS.stream().map(s -> outfit.getOrDefault(s, ItemStack.empty())).toList());
        } catch (RuntimeException e) {
            // Cosmetic metadata must never prevent recording a death and its real inventory.
            org.bukkit.Bukkit.getLogger().warning("Apparence du porteur indisponible pour " + owner + " · " + e.getMessage());
            return new byte[0];
        }
    }

    private static ItemStack head(Player player, UUID owner) {
        var profile = ResolvableProfile.resolvableProfile().uuid(owner);
        if (player != null && owner.equals(player.getUniqueId())) {
            // Keep the actual skin from the game, including custom skins. No blocking web lookup on death.
            var textures = player.getPlayerProfile().getProperties().stream().filter(p -> p.getName().equals("textures")).findFirst();
            textures.ifPresent(texture -> profile.name(player.getName()).addProperty(texture));
        }
        ItemStack head = ItemStack.of(Material.PLAYER_HEAD);
        head.setData(DataComponentTypes.PROFILE, profile);
        return head;
    }

    private static ItemStack cosmetic(ItemStack item) {
        ItemStack result = ItemStack.of(item.getType());
        result.copyDataFrom(item, Set.of(DataComponentTypes.DYED_COLOR, DataComponentTypes.ITEM_MODEL,
                DataComponentTypes.CUSTOM_MODEL_DATA, DataComponentTypes.TRIM, DataComponentTypes.EQUIPPABLE)::contains);
        return result;
    }

    public static CarrierAppearance attach(DuckCatApocalypse plugin, Zombie carrier, UUID owner, byte[] visual) {
        var outfit = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
        if (visual != null && visual.length > 0) {
            try {
                ItemStack[] parts = ItemStack.deserializeItemsFromBytes(visual);
                if (parts.length != SLOTS.size() || parts[0].getType() != Material.PLAYER_HEAD
                        || !parts[0].hasData(DataComponentTypes.PROFILE)
                        || !owner.equals(parts[0].getData(DataComponentTypes.PROFILE).uuid()))
                    throw new IllegalArgumentException("profil incompatible");
                for (int i = 0; i < parts.length; i++) outfit.put(SLOTS.get(i), parts[i]);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Tenue du porteur illisible pour " + owner + " · " + ex.getMessage());
            }
        }
        outfit.computeIfAbsent(EquipmentSlot.HEAD, slot -> head(null, owner));
        var appearance = new CarrierAppearance(carrier, outfit);
        try {
            appearance.tick();
        } catch (RuntimeException e) {
            appearance.removeParts();
            throw e;
        }
        return appearance;
    }

    /** Five server ticks per frame. Use passenger attachment so the pack follows jumps and knockback. */
    public void tick() {
        if (closed) return;
        if (!carrier.isValid() || carrier.isDead()) {
            close();
            return;
        }
        if (frames++ % 4 == 0) {
            for (Player viewer : carrier.getTrackedBy()) viewer.sendEquipmentChange(carrier, costume);
        }
        if (parts.size() != PACK.size() || parts.stream().anyMatch(d -> !d.isValid() || d.getVehicle() != carrier)) {
            removeParts();
            if (!mount()) return;
        }
        float scale = (float) (carrier.getHeight() / 1.95);
        for (int i = 0; i < parts.size(); i++) {
            BlockDisplay display = parts.get(i);
            Vector3f anchor = new Vector3f((float) (carrier.getX() - display.getX()), (float) (carrier.getY() - display.getY()),
                    (float) (carrier.getZ() - display.getZ()));
            display.setRotation(0, 0);
            Transformation pose = PACK.get(i).pose(carrier.getBodyYaw(), scale, anchor);
            if (!pose.equals(display.getTransformation())) {
                display.setInterpolationDelay(0);
                display.setTransformation(pose);
            }
        }
    }

    private boolean mount() {
        boolean ready = false;
        try {
            for (Part part : PACK) {
                BlockDisplay display = carrier.getWorld().spawn(carrier.getLocation(), BlockDisplay.class, d -> {
                    d.setBlock(part.material().createBlockData());
                    d.setGravity(false);
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                    d.setRotation(0, 0);
                    d.setDisplayWidth(2);
                    d.setDisplayHeight(3);
                    d.setInterpolationDuration(4);
                });
                parts.add(display);
                if (!display.isValid() || !carrier.addPassenger(display)) return false;
            }
            ready = true;
            return true;
        } finally {
            if (!ready) removeParts();
        }
    }

    private void removeParts() {
        parts.forEach(Entity::remove);
        parts.clear();
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        removeParts();
        if (carrier.isValid() && !carrier.isDead()) {
            var actual = new EnumMap<EquipmentSlot, ItemStack>(EquipmentSlot.class);
            for (EquipmentSlot slot : costume.keySet()) actual.put(slot, carrier.getEquipment().getItem(slot));
            for (Player viewer : carrier.getTrackedBy()) viewer.sendEquipmentChange(carrier, actual);
        }
    }

    /** Disposable Paper instance only. Exercise a real zombie and the serialized offline costume. */
    public static String selfTest(DuckCatApocalypse plugin, Location base) {
        UUID owner = UUID.randomUUID();
        ItemStack jacket = plugin.items().create(ItemRegistry.OUTFIT_SCOUT, 1);
        byte[] visual = capture(null, owner, List.of(jacket, ItemStack.of(Material.DIAMOND, 16)));
        Zombie zombie = base.getWorld().spawn(base, Zombie.class, z -> {
            z.setAdult();
            z.setAI(false);
            z.setPersistent(false);
            z.getEquipment().clear();
        });
        try {
            try (var look = attach(plugin, zombie, owner, visual)) {
                ItemStack worn = look.costume.get(EquipmentSlot.CHEST);
                if (worn == null || worn.getType() != jacket.getType() || plugin.items().isScenarioItem(worn)
                        || !worn.getData(DataComponentTypes.DYED_COLOR).equals(jacket.getData(DataComponentTypes.DYED_COLOR))
                        || !look.costume.get(EquipmentSlot.HAND).isEmpty()
                        || SLOTS.stream().anyMatch(slot -> !zombie.getEquipment().getItem(slot).isEmpty()))
                    throw new IllegalStateException("Tenue du porteur mal isolée");
                if (look.parts.size() != PACK.size()) throw new IllegalStateException("Sac à dos absent");
                var original = look.parts.getFirst();
                original.remove();
                look.tick();
                if (look.parts.size() != PACK.size() || look.parts.contains(original)
                        || look.parts.stream().anyMatch(d -> d.isPersistent() || !d.isValid() || d.getVehicle() != zombie))
                    throw new IllegalStateException("Restauration du sac à dos incorrecte");
            }
            if (!zombie.getPassengers().isEmpty()) throw new IllegalStateException("Sac à dos résiduel");
            return "Profil, tenue sans butin, sac 3D restauré puis retiré";
        } finally {
            zombie.remove();
        }
    }
}
