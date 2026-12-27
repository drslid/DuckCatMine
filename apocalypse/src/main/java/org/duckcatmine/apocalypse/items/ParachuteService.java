package org.duckcatmine.apocalypse.items;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Personal emergency canopy. Never cancel FALL damage events: vehicles also use that damage type. */
public final class ParachuteService implements Listener {
    static final int LIFE = 250;
    private static final double STEP = 10;
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Flight> flights = new HashMap<>();

    public ParachuteService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    static boolean deploy(double fall) { return fall >= 2.5; }

    static final class Flight {
        private double next;
        private int left;
        private final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);

        Flight(double y, int left) {
            next = y - STEP;
            update(left);
        }

        boolean due(double y) { return left > 0 && y <= next; }

        void update(int remaining) {
            left = remaining;
            bar.name(Component.text(remaining == 0 ? "Parachute · dernier vol" : "Parachute · " + left + " / " + LIFE));
            bar.progress((float) left / LIFE);
            bar.color(left <= 25 ? BossBar.Color.RED : BossBar.Color.BLUE);
        }
    }

    public void tick() {
        var world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            stop();
            return;
        }
        for (Player p : world.getPlayers()) {
            UUID id = p.getUniqueId();
            if (p.isOnGround() || p.isInsideVehicle() || p.isFlying() || p.isGliding() || p.isInWater()
                    || p.isClimbing() || p.hasPotionEffect(PotionEffectType.LEVITATION)
                    || !plugin.sessions().canAssist(p)) {
                hide(p);
                continue;
            }
            Flight flight = flights.get(id);
            if (flight == null) {
                // A null entry means the carried bags have already been checked on this fall.
                if (flights.containsKey(id) || !deploy(p.getFallDistance()) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)) continue;
                int left = wear(p);
                if (left < 0) {
                    flights.put(id, null);
                    continue;
                }
                flight = new Flight(p.getY(), left);
                flights.put(id, flight);
                p.showBossBar(flight.bar);
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 0.7f);
                var velocity = p.getVelocity();
                if (velocity.getY() < -.15) p.setVelocity(velocity.setY(-.15));
            } else if (flight.due(p.getY())) {
                // One canopy per flight. Its last point still pays for a safe landing.
                flight.update(Math.max(0, wear(p)));
                flight.next -= STEP;
            }
            p.setFallDistance(0);
            var effect = p.getPotionEffect(PotionEffectType.SLOW_FALLING);
            if (effect == null || effect.getDuration() <= 2 && !effect.isInfinite())
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 6, 0, false, false, false));
        }
    }

    private int wear(Player p) {
        // Commit the live pocket before editing its serialized copy.
        Expedition.closePocket(p);
        var inv = p.getInventory();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i <= 36; i++) {
                int slot = i == 36 ? 40 : i; // offhand, never armour or cursor
                ItemStack stack = inv.getItem(slot);
                if (!plugin.items().is(stack, pass == 0 ? "parachute" : "backpack")) continue;
                int left = pass == 0 ? damage(stack) : wearPocket(plugin.items(), stack);
                if (left < 0) continue;
                inv.setItem(slot, pass == 0 && left == 0 ? null : stack);
                return left;
            }
        }
        return -1;
    }

    private static int damage(ItemStack stack) {
        int damage = Objects.requireNonNullElse(stack.getData(DataComponentTypes.DAMAGE), 0);
        if (damage >= LIFE) return -1;
        if (++damage < LIFE) stack.setData(DataComponentTypes.DAMAGE, damage);
        return LIFE - damage;
    }

    private static int wearPocket(ItemRegistry items, ItemStack bag) {
        for (int page = 0; page < 2; page++) {
            var key = Expedition.pocketKey(page);
            byte[] data = bag.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY);
            if (data == null) continue;
            var stacks = ItemStack.deserializeItemsFromBytes(data);
            for (int i = 0; i < stacks.length; i++) {
                if (!items.is(stacks[i], "parachute")) continue;
                int left = damage(stacks[i]);
                if (left < 0) continue;
                if (left == 0) stacks[i] = null;
                byte[] saved = ItemStack.serializeItemsAsBytes(stacks);
                bag.editPersistentDataContainer(pdc -> pdc.set(key, PersistentDataType.BYTE_ARRAY, saved));
                return left;
            }
        }
        return -1;
    }

    private void hide(Player p) {
        Flight flight = flights.remove(p.getUniqueId());
        if (flight != null) p.hideBossBar(flight.bar);
    }

    @EventHandler public void quit(PlayerQuitEvent e) { hide(e.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent e) { hide(e.getEntity()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent e) { hide(e.getPlayer()); }

    public void stop() {
        flights.forEach((id, flight) -> {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null && flight != null) p.hideBossBar(flight.bar);
        });
        flights.clear();
    }

    public static String selfTest(ItemRegistry items) {
        var bag = items.create("backpack", 1);
        var chute = items.create("parachute", 1);
        if (chute.getData(DataComponentTypes.MAX_DAMAGE) != LIFE || LIFE != Material.IRON_SHOVEL.getMaxDurability())
            throw new IllegalStateException("Durabilité du parachute incorrecte");
        chute.setData(DataComponentTypes.DAMAGE, LIFE - 2);
        var stacks = new ItemStack[36];
        stacks[1] = items.create("cloth", 3);
        stacks[35] = chute;
        var key = Expedition.pocketKey(1);
        bag.editPersistentDataContainer(data -> data.set(key, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(stacks)));
        if (wearPocket(items, bag) != 1 || wearPocket(items, bag) != 0 || wearPocket(items, bag) != -1)
            throw new IllegalStateException("Usure dans la seconde poche incorrecte");
        var restored = ItemStack.deserializeItemsFromBytes(bag.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY));
        if (!stacks[1].equals(restored[1]) || !items.is(bag, "backpack"))
            throw new IllegalStateException("Contenu du sac modifié");
        return "Parachute · seconde poche, usure et rupture sans perte du sac";
    }
}
