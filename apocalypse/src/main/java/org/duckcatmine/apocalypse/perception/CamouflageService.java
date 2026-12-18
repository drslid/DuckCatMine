package org.duckcatmine.apocalypse.perception;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;

/** Temporary visual cover only. No potion, armour swap, change of skin or global invisibility. */
public final class CamouflageService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Camouflage> states = new HashMap<>();

    public CamouflageService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    private boolean eligible(Player player) {
        return plugin.scenario().isEnabled() && plugin.clock().running() && player.isOnline() && !player.isDead()
                && player.getGameMode() == GameMode.SURVIVAL && plugin.sessions().isSurvivor(player)
                && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player) && plugin.sessions().runOf(player) != null;
    }

    private Camouflage current(Player player) {
        UUID id = player.getUniqueId();
        Camouflage state = states.get(id);
        if (state != null && (!state.matches(plugin.sessions().runOf(player), plugin.scenario().epoch()) || !eligible(player))) {
            states.remove(id);
            return null;
        }
        return state;
    }

    public long remaining(Player player) {
        Camouflage state = current(player);
        return state == null || player.isSprinting() ? 0 : state.remaining(plugin.clock().now());
    }

    public boolean hides(Player player, Mob mob) {
        if (!states.containsKey(player.getUniqueId()) || player.getWorld() != mob.getWorld()) return false;
        return Camouflage.hidesFrom(plugin.mobs().archetypeOf(mob), player.getLocation().distanceSquared(mob.getLocation()))
                && !plugin.bags().isCarrier(mob) && remaining(player) > 0;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void use(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.getHand() != EquipmentSlot.HAND
                || event.useItemInHand() == Event.Result.DENY
                || !plugin.items().is(event.getItem(), ItemRegistry.MACABRE_VEIL)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!eligible(player)) return;
        if (player.isSprinting() || (player.isInsideVehicle() && !plugin.vehicles().isRiding(player))) {
            Text.warn(player, "Pour appliquer le voile, arrête de courir ou descends de ta monture.");
            return;
        }
        if (remaining(player) > 0) {
            Text.info(player, "Ton camouflage est encore actif. Garde ce voile pour plus tard.");
            return;
        }
        var hand = player.getInventory().getItemInMainHand();
        if (!hand.isSimilar(event.getItem()) || hand.isEmpty()) return;
        player.getInventory().setItemInMainHand(hand.getAmount() == 1 ? null : hand.asQuantity(hand.getAmount() - 1));
        long now = plugin.clock().now();
        Camouflage veil = new Camouflage(plugin.sessions().runOf(player), plugin.scenario().epoch(), now);
        states.put(player.getUniqueId(), veil);
        activate(player, veil, now);
    }

    private void activate(Player player, Camouflage state, long now) {
        if (!state.activate(now)) return;
        plugin.mobs().conceal(player);
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, .35f, .7f);
        Text.good(player, "Camouflage macabre · 60 s. Reste à plus de 3 blocs des Errants et des Rampants. Ils entendent encore tes pas.");
    }

    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            clear();
            return;
        }
        for (Player player : world.getPlayers()) sample(player);
    }

    /** Four checks a second for posture and lighting. Movement and firing also have immediate event hooks. */
    public void sample(Player player) {
        UUID id = player.getUniqueId();
        Camouflage state = current(player);
        if (state == null && !player.isSneaking()) return;
        long now = plugin.clock().now();
        if (player.isSprinting()) {
            breakCover(player, "Course");
            return;
        }
        if (state != null && !state.preparing()) {
            if (state.remaining(now) == 0) {
                states.remove(id);
                hint(player, "Le camouflage s’est dissipé.", NamedTextColor.GRAY);
            }
            return;
        }
        if (!player.isSneaking() || !player.isOnGround() || player.isInsideVehicle() || !eligible(player)
                || !plugin.noise().inShadow(player)) {
            states.remove(id);
            return;
        }
        if (state == null) {
            state = new Camouflage(plugin.sessions().runOf(player), plugin.scenario().epoch(), now);
            states.put(id, state);
        }
        if (state.ready(now)) activate(player, state, now);
        else {
            int left = state.hint(now);
            if (left > 0) hint(player, "Dans l’ombre · Reste immobile " + left + " s", NamedTextColor.DARK_AQUA);
        }
    }

    private static void hint(Player player, String text, NamedTextColor color) {
        player.sendActionBar(Component.text(text, color));
    }

    private void breakCover(Player player, String cause) {
        Camouflage state = states.remove(player.getUniqueId());
        if (state != null && state.remaining(plugin.clock().now()) > 0)
            hint(player, cause + " · Camouflage perdu", NamedTextColor.GOLD);
    }

    public void shot(Player player) { breakCover(player, "Tir"); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void bow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player) shot(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void sprint(PlayerToggleSprintEvent event) {
        if (event.isSprinting()) breakCover(event.getPlayer(), "Course");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void crouch(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) resetPosture(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) { resetPosture(event.getPlayer()); }

    private void resetPosture(Player player) {
        Camouflage state = states.get(player.getUniqueId());
        if (state != null && state.preparing()) states.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (states.isEmpty() || !event.hasChangedPosition()) return;
        Camouflage state = states.get(player.getUniqueId());
        if (state == null) return;
        if (state.preparing()) {
            states.remove(player.getUniqueId());
            return;
        }
        Location from = event.getFrom(), to = event.getTo();
        if (player.isSprinting()) breakCover(player, "Course");
        else if (Footsteps.onFoot(from.getX() - to.getX(), from.getZ() - to.getZ(), player.isInsideVehicle())
                && wet(player, to)) breakCover(player, "Pluie");
    }

    /** Contaminated rain is sent to the client and may be active on a clear server day. */
    private boolean wet(Player player, Location at) {
        return (plugin.threat().raining() || at.getWorld().hasStorm())
                && !plugin.vehicles().isRiding(player)
                && !IndoorSpawns.sheltered(at.clone().add(0, player.getEyeHeight(), 0));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent event) { states.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void world(PlayerChangedWorldEvent event) { states.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(PlayerDeathEvent event) { states.remove(event.getEntity().getUniqueId()); }

    public String selfTest(Location base) {
        var stack = plugin.items().create(ItemRegistry.MACABRE_VEIL, 2);
        var copy = ItemStack.deserializeBytes(stack.serializeAsBytes());
        if (!plugin.items().is(copy, ItemRegistry.MACABRE_VEIL) || copy.getAmount() != 2
                || plugin.items().is(ItemStack.of(copy.getType()), ItemRegistry.MACABRE_VEIL))
            throw new IllegalStateException("Identité du voile perdue");
        var roof = base.getBlock().getRelative(0, 3, 0);
        if (!roof.getType().isAir()) throw new IllegalStateException("Emplacement occupé");
        try {
            if (IndoorSpawns.sheltered(base)) throw new IllegalStateException("Rue couverte");
            roof.setType(Material.GLASS, false);
            if (!IndoorSpawns.sheltered(base)) throw new IllegalStateException("Abri ignoré sous la pluie");
        } finally {
            roof.setType(Material.AIR, false);
        }
        return "Voile authentifié après sauvegarde, abri et pluie à découvert distingués";
    }

    public void clear() { states.clear(); }
}
