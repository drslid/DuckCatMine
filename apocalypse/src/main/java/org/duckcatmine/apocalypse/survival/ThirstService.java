package org.duckcatmine.apocalypse.survival;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.economy.StreetMarket;
import org.duckcatmine.apocalypse.infection.InfectionRules;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.MetroMarket;
import org.duckcatmine.apocalypse.radar.RadarService;

/**
 * Thirst of a Ground Zero life, shown in the experience bar (number = %, bar = fill). The bar belongs to the scenario
 * profile, so it is saved and restored with it; vanilla experience is not collected in Ground Zero.
 */
public final class ThirstService implements Listener {
    private static final float FULL_BAR = .9999f;
    static final double EMERGENCY_LIMIT = .35;
    enum Drink {
        SEALED(.50), TAP(SEALED.gain), BEER(SEALED.gain / 2), PURIFIED(.50), REFILL(.35), MILK(.20);

        private final double gain;
        Drink(double gain) { this.gain = gain; }

        boolean limited(boolean vending) {
            return vending && (this == REFILL || this == PURIFIED || this == MILK);
        }

        double after(double current, boolean vending) {
            double limit = limited(vending) ? EMERGENCY_LIMIT : 1;
            return Math.max(current, Math.min(limit, current + gain));
        }
    }

    boolean vending() {
        return plugin.settings().economy().enabled() && plugin.scenario().generatedCity();
    }

    private final DuckCatApocalypse plugin;
    private final ContaminatedRain rain;
    private final NamespacedKey life;
    private final Map<UUID, Long> warned = new HashMap<>();
    private long seconds;

    public ThirstService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        rain = new ContaminatedRain(plugin);
        life = new NamespacedKey(plugin, "thirst_life");
    }

    /** Fraction drunk per second of play: empty after {@code minutes}, faster while sprinting. */
    public static double drain(double minutes, boolean sprinting) {
        return (sprinting ? 1.10 : 1) / (Math.max(1, minutes) * 60);
    }

    /** Fever persists through the two later stages and compounds the cost of sprinting. */
    public static double drain(double minutes, boolean sprinting, int infectionPercent) {
        return drain(minutes, sprinting) * switch (InfectionRules.stage(infectionPercent)) {
            case FEVER, COUGH, HALLUCINATIONS -> 2;
            default -> 1;
        };
    }

    public double level(Player player) {
        return Math.max(0, Math.min(1, player.getExp()));
    }

    public void set(Player player, double value) {
        double clamped = Math.max(0, Math.min(1, value));
        player.setExp((float) Math.min(FULL_BAR, clamped));
        // No level number: vanilla always draws it in green over the (blue, with the pack) water bar.
        player.setLevel(0);
    }

    /** Every second. */
    public void tick() {
        seconds++;
        World world = plugin.scenario().world();
        rain.tick(world, seconds);
        var rules = plugin.settings().play().survival();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) return;
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().isSurvivor(player) || player.isDead()
                    || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) continue;
            String run = plugin.sessions().runOf(player);
            if (run != null && !run.equals(player.getPersistentDataContainer().get(life, PersistentDataType.STRING))) {
                player.getPersistentDataContainer().set(life, PersistentDataType.STRING, run);
                set(player, 1);
                continue;
            }
            if (!rules.thirst()) continue;
            int infection = plugin.infections().percent(player.getUniqueId());
            double level = Math.max(0, level(player) - drain(rules.thirstMinutes(), player.isSprinting(), infection));
            set(player, level);
            effects(player, level);
        }
    }

    private void effects(Player player, double level) {
        long now = plugin.clock().now();
        if (level < 0.25) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 0, true, false, true));
            if (now - warned.getOrDefault(player.getUniqueId(), 0L) > 30_000) {
                warned.put(player.getUniqueId(), now);
                String warning = level <= 0 ? "Déshydraté ! Bois vite." : "Tu as soif.";
                if (vending()) warning += " Eau · " + (RadarService.metroLevel(player.getLocation())
                        ? MetroMarket.WATER.priceLabel() : StreetMarket.range(plugin.settings().economy().waterPrice())) + " · /apoc gps eau";
                player.sendActionBar(Component.text(warning, NamedTextColor.AQUA));
            }
        }
        if (level < 0.10) player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 50, 0, true, false, true));
        if (level <= 0 && seconds % 4 == 0)
            player.damage(1.0, DamageSource.builder(DamageType.DRY_OUT).build());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExperience(PlayerExpChangeEvent event) {
        if (plugin.sessions().isSurvivor(event.getPlayer())) event.setAmount(0);
    }

    /** Paper consumes the stack, applies the effect and returns the glass only after this check. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void checkAlcohol(PlayerItemConsumeEvent event) {
        if (plugin.items().isAlcoholicDrink(event.getItem()) && !plugin.sessions().canAssist(event.getPlayer()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrink(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (!plugin.scenario().isEnabled() || !plugin.sessions().isSurvivor(player)
                || plugin.sessions().isTransitioning(player) || player.isDead() || plugin.intro().playing(player)) return;
        ItemStack item = event.getItem();
        Drink drink = drink(item);
        if (drink != null) consume(player, drink, contaminated(item));
    }

    boolean sipTap(Player player, boolean dirty) {
        if (!plugin.settings().play().survival().thirst()) return false;
        if (level(player) >= FULL_BAR) {
            player.sendActionBar(Component.text("Hydratation · 100 %", NamedTextColor.AQUA));
            return false;
        }
        consume(player, Drink.TAP, dirty);
        return true;
    }

    private void consume(Player player, Drink drink, boolean dirty) {
        if (plugin.settings().play().survival().thirst()) {
            boolean vending = vending();
            double level = drink.after(level(player), vending);
            set(player, level);
            // The confirmed alcohol effect reports both the new level and the damage reduction.
            if (drink == Drink.BEER) return;
            String message = "Hydratation · " + Math.round(level * 100) + " %";
            if (drink.limited(vending)) message += " · Secours limité à 35 % · /apoc gps eau";
            if (dirty) message += " · Eau contaminée";
            player.sendActionBar(Component.text(message, dirty ? NamedTextColor.GOLD : NamedTextColor.AQUA));
        }
        if (dirty) plugin.infections().drinkContaminated(player);
    }

    Drink drink(ItemStack item) {
        if (plugin.items().is(item, ItemRegistry.BEER)) return Drink.BEER;
        if (plugin.items().isAlcoholicDrink(item)) return null;
        if (plugin.items().is(item, ItemRegistry.WATER)) {
            // The source determines hydration. onDrink checks the infection risk separately.
            if (rain.fromTap(item)) return Drink.TAP;
            if (contaminated(item)) return Drink.REFILL;
            return item.getPersistentDataContainer().has(plugin.keys().purifiedWater, PersistentDataType.BYTE)
                    ? Drink.PURIFIED : Drink.SEALED;
        }
        if (item.getType() == Material.MILK_BUCKET) return Drink.MILK;
        if (item.getType() == Material.POTION) {
            var contents = item.getData(DataComponentTypes.POTION_CONTENTS);
            if (contents != null && contents.potion() == PotionType.WATER)
                return rain.fromTap(item) ? Drink.TAP : Drink.REFILL;
        }
        return null;
    }

    public void forget(UUID id) {
        warned.remove(id);
    }

    public void endRain() { rain.clear(); }
    public int rainExposure(Player player) { return rain.exposure(player); }
    public boolean contaminated(ItemStack item) { return rain.contaminated(item); }
    public String rainTest(Location base) { return rain.selfTest(base); }

    /** Exercise the actual inventory codec and the same hydration classifier used after consumption. */
    public String verifyBarDrinks() {
        var items = plugin.items();
        var colors = new HashSet<Integer>();
        for (String id : List.of(ItemRegistry.BEER, ItemRegistry.VODKA, ItemRegistry.WHISKY)) {
            ItemStack bottle = ItemStack.deserializeBytes(items.loot("apocalypse:" + id, 5).serializeAsBytes());
            var use = bottle.getData(DataComponentTypes.CONSUMABLE);
            var tint = bottle.getData(DataComponentTypes.POTION_CONTENTS);
            var empty = bottle.getData(DataComponentTypes.USE_REMAINDER);
            if (!items.is(bottle, id) || !items.isAlcoholicDrink(bottle) || bottle.getAmount() != 4
                    || drink(bottle) != (id.equals(ItemRegistry.BEER) ? Drink.BEER : null)
                    || contaminated(bottle) || tint == null || tint.customColor() == null
                    || !colors.add(tint.customColor().asRGB()) || !tint.allEffects().isEmpty()
                    || empty == null || empty.transformInto().getType() != Material.GLASS_BOTTLE
                    || use == null || use.animation() != ItemUseAnimation.DRINK || use.consumeSeconds() != 1.6f
                    || use.consumeEffects().size() != 1
                    || !(use.consumeEffects().getFirst() instanceof ConsumeEffect.ApplyStatusEffects apply)
                    || apply.probability() != 1f || apply.effects().size() != 1)
                throw new IllegalStateException("Bouteille de bar invalide · " + id);
            var effect = apply.effects().getFirst();
            if (!effect.getType().equals(PotionEffectType.NAUSEA) || effect.getDuration() != 1200
                    || effect.getAmplifier() != 0 || !effect.hasIcon())
                throw new IllegalStateException("Ivresse invalide · " + id);
            var legacy = bottle.clone();
            legacy.setData(DataComponentTypes.LORE, io.papermc.paper.datacomponent.item.ItemLore.lore(List.of(
                    Component.text("Maintiens le clic droit pour boire."), Component.text("Ivresse pendant 60 s · Ne désaltère pas."),
                    Component.text("Une autre bouteille relance la minute."))));
            if (!items.refreshPlayerLore(legacy) || !bottle.equals(legacy) || items.refreshPlayerLore(legacy))
                throw new IllegalStateException("Étiquette de bar incorrecte · " + id);
        }
        ItemStack alcohol = items.create("alcohol", 1), water = items.create(ItemRegistry.WATER, 1);
        if (items.isAlcoholicDrink(alcohol) || alcohol.hasData(DataComponentTypes.CONSUMABLE)
                || items.isAlcoholicDrink(water) || drink(water) != Drink.SEALED
                || !water.getData(DataComponentTypes.CONSUMABLE).consumeEffects().isEmpty())
            throw new IllegalStateException("Confusion avec l’eau ou l’alcool médical");
        ItemStack beer = items.create(ItemRegistry.BEER, 2);
        if (drink(beer).after(.5, true) != .75
                || drink(beer).after(0, true) * 2 != drink(water).after(0, true))
            throw new IllegalStateException("Hydratation ou étiquette de la bière incorrecte");
        return "Bière +25, eau +50, vodka et whisky +0, ivresse de 60 s et fiole rendue";
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onWater(PlayerInteractEvent event) { rain.interact(event); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFill(PlayerBucketFillEvent event) { rain.fillBucket(event); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPour(PlayerBucketEmptyEvent event) {
        Player player = event.getPlayer();
        if (plugin.sessions().isSurvivor(player) && contaminated(player.getInventory().getItem(event.getHand())))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) { rain.dispense(event); }

    private void leave(Player player) {
        rain.leave(player);
        forget(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLeave(PlayerQuitEvent event) { leave(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMove(PlayerChangedWorldEvent event) { leave(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) { leave(event.getEntity()); }
}
