package org.duckcatmine.apocalypse.survival;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.perception.PersonalNoise;

/** Chest-mounted jetpack. Fuel stays in the inventory's jerrycans, including between short bursts. */
public final class JetpackService implements Listener {
    public static final String ID = "jetpack";
    private static final double LITRES_PER_TICK = 0.02 / 3;
    private static final double EPSILON = 1e-9; // Double drift after thousands of debits on a full can.
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Display> displays = new HashMap<>();
    private long ticks;

    public JetpackService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public record Gauge(boolean equipped, boolean active, double fuelLitres) {}

    static boolean usable(double litres) {
        return litres + EPSILON >= LITRES_PER_TICK;
    }

    static double afterThrust(double litres) {
        if (!usable(litres)) return litres;
        double left = litres - LITRES_PER_TICK;
        return left < EPSILON ? 0 : left;
    }

    /** Count whole ticks per can so unusable residues never combine into extra flight time. */
    static final class Reserve {
        private int cans;
        private double litres;
        private long flightTicks;

        void add(double amount) {
            cans++;
            if (!usable(amount)) return;
            litres += amount;
            flightTicks += (long) ((amount + EPSILON) / LITRES_PER_TICK);
        }

        Gauge gauge(boolean requesting) {
            return new Gauge(true, requesting && flightTicks > 0, Math.round(litres * 100) / 100d);
        }

        Reading reading(double canSize) {
            double capacity = cans * canSize;
            float fraction = capacity > 0 ? (float) Math.clamp(litres / capacity, 0, 1) : 0;
            return new Reading(Math.round(litres * 10), Math.round(capacity * 10), Math.ceilDiv(flightTicks, 20L), fraction);
        }
    }

    record Reading(long tenths, long capacityTenths, long seconds, float fraction) {
        private static String label(long tenths) {
            return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "," + tenths % 10;
        }

        String title() {
            if (capacityTenths == 0) return "Jetpack · 0 L · Aucun jerrican";
            String fuel = tenths == 0 && seconds > 0 ? "<0,1" : label(tenths);
            return "Jetpack · " + fuel + " / " + label(capacityTenths) + " L · "
                    + (seconds == 0 ? "À sec" : Durations.clock(seconds * 1000));
        }

        BossBar.Color color() {
            return seconds <= 10 ? BossBar.Color.RED : seconds <= 30 ? BossBar.Color.YELLOW : BossBar.Color.GREEN;
        }
    }

    private static final class Display {
        final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_10);
        Reading last;
        long nextWarning;

        void update(Player player, Reading reading) {
            if (reading.equals(last)) return;
            bar.name(Component.text(reading.title()));
            bar.progress(reading.fraction());
            bar.color(reading.color());
            if (last == null) player.showBossBar(bar);
            last = reading;
        }
    }

    /** Same usable cans and controls as flight, without consuming fuel or reporting the rest of the inventory. */
    public static Gauge gauge(Player player, DuckCatApocalypse plugin) {
        var items = plugin.items();
        var inventory = player.getInventory();
        if (!items.is(inventory.getChestplate(), ID)) return new Gauge(false, false, 0);
        Reserve reserve = new Reserve();
        for (ItemStack stack : inventory.getContents()) if (items.singleCan(stack)) reserve.add(items.fuel(stack));
        return reserve.gauge(requestingThrust(player, plugin));
    }

    private static boolean requestingThrust(Player player, DuckCatApocalypse plugin) {
        return !player.isDead() && !player.isInsideVehicle() && !plugin.metro().aboard(player)
                && player.getCurrentInput().isJump();
    }

    /** Detect equipment changes every tick. Refresh idle reserves at 4 Hz, independently of thrust. */
    public void tick() {
        ticks++;
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            if (!displays.isEmpty()) stop();
            return;
        }
        for (Player player : world.getPlayers()) {
            if (!plugin.items().is(player.getInventory().getChestplate(), ID) || player.isDead()
                    || !plugin.sessions().isSurvivor(player) || plugin.sessions().isTransitioning(player)) {
                hide(player);
                continue;
            }
            Display display = displays.computeIfAbsent(player.getUniqueId(), id -> new Display());
            boolean refresh = display.last == null || ticks % 5 == 0;
            boolean requested = requestingThrust(player, plugin);
            if (!requested && !refresh) continue;

            boolean fired = false;
            Reserve reserve = new Reserve();
            for (ItemStack stack : player.getInventory().getContents()) {
                if (!plugin.items().singleCan(stack)) continue;
                double amount = plugin.items().fuel(stack);
                if (requested && !fired && usable(amount)) {
                    amount = afterThrust(amount);
                    plugin.items().setFuel(stack, amount);
                    fired = true;
                    if (!usable(amount)) refresh = true;
                }
                reserve.add(amount);
                if (!refresh && fired) break;
            }
            if (refresh) display.update(player, reserve.reading(plugin.settings().play().vehicles().jerrycanLitres()));
            if (fired) thrust(player, world);
            else if (requested && ticks >= display.nextWarning) {
                display.nextWarning = ticks + 100;
                Text.warn(player, "Jetpack à sec. Garde un jerrican plein dans ton inventaire.");
            }
        }
    }

    private void thrust(Player player, World world) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 4, 6, false, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 50, 0, false, false, false));
        var at = player.getLocation();
        world.spawnParticle(Particle.FLAME, at, 3, 0.15, 0.05, 0.15, 0.01);
        world.spawnParticle(Particle.LARGE_SMOKE, at, 1, 0.1, 0.05, 0.1, 0.01);
        if (ticks % 6 == 0) world.playSound(at, Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.6f);
        if (ticks % 20 == 0) plugin.noise().emit(at, 48, player, PersonalNoise.Kind.JETPACK);
    }

    private void hide(Player player) {
        Display display = displays.remove(player.getUniqueId());
        if (display != null) player.hideBossBar(display.bar);
    }

    @EventHandler public void quit(PlayerQuitEvent event) { hide(event.getPlayer()); }
    @EventHandler public void changeWorld(PlayerChangedWorldEvent event) { hide(event.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent event) { hide(event.getEntity()); }

    public void stop() {
        displays.forEach((id, display) -> {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) player.hideBossBar(display.bar);
        });
        displays.clear();
    }
}
