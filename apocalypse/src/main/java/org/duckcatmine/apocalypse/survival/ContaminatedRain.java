package org.duckcatmine.apocalypse.survival;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.PotionContents;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.scenario.city.ResidentialTaps;
import org.duckcatmine.apocalypse.scenario.city.SewerTaps;
import org.duckcatmine.apocalypse.scenario.city.Sewers;

/** Personal weather and source sampling. No world-wide storm or scan of all water blocks. */
final class ContaminatedRain {
    static final class Exposure {
        private static final long LIMIT = 15_000;
        private long wet, sampledAt, nextDamage;

        Exposure(long now) { sampledAt = now; }
        int percent() { return (int) (wet * 100 / LIMIT); }

        boolean sample(long now, boolean sheltered) {
            long delta = Math.clamp(now - sampledAt, 0, 5000);
            sampledAt = now;
            wet = Math.clamp(wet + (sheltered ? -2 * delta : delta), 0, LIMIT);
            if (sheltered || wet < LIMIT || now < nextDamage) return false;
            nextDamage = now + 5000;
            return true;
        }
    }

    static final class State {
        final WeatherType previous;
        final Exposure exposure;
        private WeatherType applied;

        State(WeatherType previous, long now) {
            this.previous = previous;
            exposure = new Exposure(now);
        }

        // Display entities do not stop the client's rain. Change only this rider's
        // weather on boarding and exit, leaving any later override from another plugin alone.
        WeatherType change(WeatherType current, boolean aboard) {
            WeatherType next = aboard ? WeatherType.CLEAR : WeatherType.DOWNFALL;
            if (next == applied || (applied != null && current != applied)) return null;
            applied = next;
            return current == next ? null : next;
        }
    }
    private final Map<UUID, State> weather = new HashMap<>();
    private final Map<UUID, Integer> lastTap = new HashMap<>();
    private final DuckCatApocalypse plugin;
    private final ItemStack legacyTap = legacyTapWater();

    ContaminatedRain(DuckCatApocalypse plugin) { this.plugin = plugin; }

    int exposure(Player player) {
        State state = weather.get(player.getUniqueId());
        return state == null ? 0 : state.exposure.percent();
    }

    void tick(World world, long seconds) {
        if (world == null || !plugin.scenario().isEnabled() || !plugin.threat().raining() || !plugin.clock().running()) {
            clear();
            return;
        }
        long now = plugin.clock().now();
        for (Player player : world.getPlayers()) {
            if (!plugin.threat().exposed(player)) {
                leave(player);
                continue;
            }
            boolean aboard = plugin.vehicles().isRiding(player) || plugin.metro().sheltered(player);
            boolean sheltered = aboard || IndoorSpawns.sheltered(player.getEyeLocation());
            State state = weather.computeIfAbsent(player.getUniqueId(), id -> {
                Text.warn(player, sheltered
                        ? "Pluie contaminée · Tu es à couvert. Purifie l’eau prélevée dehors."
                        : "Pluie contaminée · Cherche un toit ou monte dans un véhicule. Purifie l’eau prélevée dehors.");
                return new State(player.getPlayerWeather(), now);
            });
            WeatherType change = state.change(player.getPlayerWeather(), aboard);
            if (change != null) player.setPlayerWeather(change);
            Exposure gauge = state.exposure;
            int before = gauge.percent();
            boolean damage = gauge.sample(now, sheltered);
            if (sheltered) {
                if (before > 0 && gauge.percent() == 0)
                    player.sendActionBar(Component.text("À couvert · Tu es au sec.", NamedTextColor.GREEN));
                continue;
            }
            Location at = player.getLocation();
            player.spawnParticle(Particle.FALLING_SPORE_BLOSSOM, at.clone().add(0, 2.7, 0), 15, 2.5, 1, 2.5, .01);
            if (seconds % 5 == 0 || damage) {
                player.playSound(at, Sound.WEATHER_RAIN, SoundCategory.WEATHER, .5f, .65f);
                player.sendActionBar(Component.text("Pluie contaminée · " + gauge.percent() + " % · Abri ou véhicule !",
                        gauge.percent() < 65 ? NamedTextColor.YELLOW : NamedTextColor.RED));
            }
            if (damage) player.damage(1, DamageSource.builder(DamageType.MAGIC).build());
        }
    }

    void leave(Player player) {
        lastTap.remove(player.getUniqueId());
        State state = weather.remove(player.getUniqueId());
        if (state == null || player.getPlayerWeather() != state.applied) return;
        if (state.previous == null) player.resetPlayerWeather();
        else player.setPlayerWeather(state.previous);
    }

    void clear() {
        if (weather.isEmpty()) return;
        for (UUID id : List.copyOf(weather.keySet())) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) leave(player);
        }
        weather.clear();
    }

    boolean contaminated(ItemStack item) {
        return item != null && (item.getType() == Material.WATER_BUCKET || plugin.items().is(item, ItemRegistry.WATER))
                && item.getPersistentDataContainer().has(plugin.keys().contaminatedWater, PersistentDataType.BYTE);
    }

    private ItemStack water(boolean bucket) {
        return bucket ? ItemStack.of(Material.WATER_BUCKET) : plugin.items().create(ItemRegistry.WATER, 1);
    }

    /** Through alpha.120 clean taps used this exact potion, with no origin key. */
    private static ItemStack legacyTapWater() {
        ItemStack bottle = ItemStack.of(Material.POTION);
        bottle.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().potion(PotionType.WATER).build());
        bottle.setData(DataComponentTypes.ITEM_NAME, Component.text("Eau du robinet", NamedTextColor.AQUA));
        return bottle;
    }

    boolean fromTap(ItemStack water) {
        return water.getPersistentDataContainer().has(plugin.keys().tapWater, PersistentDataType.BYTE)
                || legacyTap.isSimilar(water);
    }

    private ItemStack markTap(ItemStack water) {
        water.editPersistentDataContainer(data -> data.set(plugin.keys().tapWater, PersistentDataType.BYTE, (byte) 1));
        return water;
    }

    private ItemStack tapWater(boolean dirty) {
        if (dirty) return markTap(dirtyWater(false));
        var bottle = legacyTap.clone();
        bottle.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Component.text("+50 points d’hydratation.", NamedTextColor.AQUA))));
        return markTap(bottle);
    }

    private ItemStack dirtyWater(boolean bucket) {
        ItemStack item = water(bucket);
        item.editPersistentDataContainer(data -> data.set(plugin.keys().contaminatedWater, PersistentDataType.BYTE, (byte) 1));
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        item.setData(DataComponentTypes.ITEM_NAME, Component.text(bucket ? "Seau d’eau contaminée" : "Eau contaminée", NamedTextColor.RED));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Component.text(bucket ? "Purifie l’eau avant de la verser." : "Risque d’infection NEXUS-13.", NamedTextColor.GOLD),
                Component.text("Clic droit sur un feu de camp allumé pour purifier.", NamedTextColor.AQUA))));
        return item;
    }

    private ItemStack purify(ItemStack item, Block block) {
        if (!contaminated(item) || item.getAmount() != 1 || !(block.getBlockData() instanceof Campfire fire) || !fire.isLit())
            return null;
        if (item.getType() == Material.WATER_BUCKET) return water(true);
        ItemStack clean = water(false);
        clean.editPersistentDataContainer(data -> data.set(plugin.keys().purifiedWater, PersistentDataType.BYTE, (byte) 1));
        clean.setData(DataComponentTypes.ITEM_NAME, Component.text("Eau purifiée", NamedTextColor.AQUA));
        boolean tap = fromTap(item);
        clean.setData(DataComponentTypes.LORE, ItemLore.lore(List.of(
                Component.text(tap ? "Robinet · +50 points d’hydratation · eau saine"
                        : "Réserve de secours · sans risque d’infection", NamedTextColor.GRAY))));
        return tap ? markTap(clean) : clean;
    }

    /** Test the water column, independently of whether the person holding the bottle stands indoors. */
    private boolean exposedColumn(Block block) {
        return plugin.scenario().isScenarioWorld(block.getWorld()) && !IndoorSpawns.sheltered(block.getLocation());
    }

    private boolean contaminatedSource(Block block, boolean rain) {
        if (block == null || !(plugin.scenario().generatedCity() && Sewers.contaminated(block)
                || rain && exposedColumn(block))) return false;
        return switch (block.getType()) {
            case WATER_CAULDRON, BUBBLE_COLUMN, KELP, KELP_PLANT, SEAGRASS, TALL_SEAGRASS -> true;
            case WATER -> block.getBlockData() instanceof Levelled level && level.getLevel() == 0;
            default -> block.getBlockData() instanceof Waterlogged water && water.isWaterlogged();
        };
    }

    void fillBucket(PlayerBucketFillEvent event) {
        if (!canDraw(event.getPlayer()) || event.getItemStack() == null
                || event.getItemStack().getType() != Material.WATER_BUCKET
                || !contaminatedSource(event.getBlock(), plugin.threat().raining())) return;
        event.setItemStack(dirtyWater(true));
        Text.warn(event.getPlayer(), "Seau contaminé · Purifie l’eau au feu de camp avant de la verser.");
    }

    /** A dispenser has no survivor inventory in which to exchange a marked container. */
    void dispense(BlockDispenseEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.DISPENSER || !plugin.scenario().isScenarioWorld(block.getWorld())) return;
        ItemStack item = event.getItem();
        if (item.getType() == Material.WATER_BUCKET && contaminated(item)) {
            event.setCancelled(true);
            return;
        }
        if (item.getType() != Material.BUCKET && item.getType() != Material.GLASS_BOTTLE) return;
        boolean rain = plugin.threat().raining();
        if (!rain && !plugin.scenario().generatedCity()) return;
        var face = ((Directional) block.getBlockData()).getFacing();
        if (!block.getWorld().isChunkLoaded((block.getX() + face.getModX()) >> 4, (block.getZ() + face.getModZ()) >> 4)
                || contaminatedSource(block.getRelative(face), rain)) event.setCancelled(true);
    }

    /** Match vanilla cauldron consumption and let other plugins veto it. */
    private boolean drawCauldron(Player player, Block block, boolean bucket) {
        if (!plugin.teams().mayAlterClaim(player, block)) return false;
        var state = block.getState();
        var initial = state.getBlockData();
        var level = (Levelled) state.getBlockData();
        if (bucket && level.getLevel() < level.getMaximumLevel()) return false;
        if (bucket || level.getLevel() == 1) state.setType(Material.CAULDRON);
        else {
            level.setLevel(level.getLevel() - 1);
            state.setBlockData(level);
        }
        var reason = bucket ? CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL : CauldronLevelChangeEvent.ChangeReason.BOTTLE_FILL;
        var change = new CauldronLevelChangeEvent(block, player, reason, state);
        var expected = state.getBlockData();
        return change.callEvent() && block.getBlockData().equals(initial)
                && state.getBlockData().equals(expected) && state.update(true);
    }

    private boolean canDraw(Player player) {
        return plugin.scenario().isEnabled() && plugin.clock().running() && plugin.sessions().isSurvivor(player)
                && !plugin.sessions().isTransitioning(player) && !player.isDead() && !plugin.intro().playing(player)
                && player.getGameMode() == org.bukkit.GameMode.SURVIVAL;
    }

    static boolean directSip(EquipmentSlot slot, Material hand, Material offhand) {
        return slot == EquipmentSlot.HAND && hand == Material.AIR && offhand != Material.GLASS_BOTTLE;
    }

    void interact(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.getHand() == null
                || event.getItem() != null && event.useItemInHand() == Event.Result.DENY
                || event.hasBlock() && event.useInteractedBlock() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        if (!canDraw(player)) return;
        var inventory = player.getInventory();
        ItemStack hand = inventory.getItem(event.getHand());
        Block clicked = event.getClickedBlock();
        boolean sip = clicked != null && directSip(event.getHand(), hand.getType(), inventory.getItemInOffHand().getType());
        if (!sip && event.getItem() == null) return;
        if (clicked != null && contaminated(hand) && clicked.getBlockData() instanceof Campfire) {
            event.setCancelled(true);
            ItemStack clean = purify(hand, clicked);
            if (clean == null) {
                Text.warn(player, "Il faut un feu de camp allumé pour purifier l’eau.");
                return;
            }
            inventory.setItem(event.getHand(), clean);
            player.playSound(clicked.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, .6f, 1.5f);
            Text.good(player, "Eau purifiée.");
            return;
        }
        if (hand.getType() == Material.WATER_BUCKET && contaminated(hand)) {
            event.setCancelled(true);
            Text.warn(player, "Purifie l’eau au feu de camp avant de la verser.");
            return;
        }
        boolean bucket = hand.getType() == Material.BUCKET && clicked != null && clicked.getType() == Material.WATER_CAULDRON;
        if (!sip && (!bucket && hand.getType() != Material.GLASS_BOTTLE || plugin.items().isScenarioItem(hand))) return;
        boolean rain = plugin.threat().raining();
        if (!rain && !plugin.scenario().generatedCity()) return;
        Block basin = null;
        boolean sewerTap = false;
        if (!bucket && clicked != null && plugin.scenario().generatedCity()) {
            basin = SewerTaps.basin(plugin, clicked);
            sewerTap = basin != null;
            if (!sewerTap) basin = ResidentialTaps.basin(plugin, clicked);
        }
        Block source;
        if (basin != null) {
            // Draw from the plumbing, never from the cauldron's stored levels. Block vanilla's second use.
            event.setCancelled(true);
            // Both hands can send the same click. A material cooldown can let Paper drain a full cauldron.
            Integer last = lastTap.get(player.getUniqueId());
            if (last != null && Bukkit.getCurrentTick() - last < (sip ? 20 : 3)) return;
            if (!plugin.sessions().canAssist(player)) return;
            Block hook = basin.getRelative(BlockFace.UP);
            if (!plugin.teams().mayAlterClaim(player, basin)
                    || hook.getType() == Material.TRIPWIRE_HOOK && !plugin.teams().mayAlterClaim(player, hook)) {
                Text.warn(player, "Ce robinet se trouve dans une base protégée.");
                return;
            }
            if (sip) {
                if (plugin.thirst().sipTap(player, sewerTap || rain && exposedColumn(basin))) {
                    tapFlow(player, basin);
                    plugin.noise().sipTap(basin, player);
                    player.playSound(basin.getLocation(), Sound.ENTITY_GENERIC_DRINK, .8f, 1.1f);
                }
                return;
            }
            source = basin;
        } else {
            if (sip) return;
            // Water is usually RIGHT_CLICK_AIR. The clicked solid block may be several blocks behind the source.
            var reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
            var trace = player.rayTraceBlocks(reach == null ? 4.5 : Math.min(6, reach.getValue()), FluidCollisionMode.SOURCE_ONLY);
            source = clicked != null && clicked.getType() == Material.WATER_CAULDRON
                    ? clicked : trace == null ? null : trace.getHitBlock();
            if (!contaminatedSource(source, rain)) return;
            event.setCancelled(true);
        }
        int slot = hand.getAmount() == 1 ? -1 : inventory.firstEmpty();
        if (slot < 0 && hand.getAmount() > 1) {
            Text.warn(player, "Libère une case pour le récipient rempli.");
            return;
        }
        boolean dirty = basin == null || sewerTap || rain && exposedColumn(basin);
        ItemStack filled = basin == null ? dirtyWater(bucket) : tapWater(dirty);
        if (basin == null && source.getType() == Material.WATER_CAULDRON && !drawCauldron(player, source, bucket)) return;
        if (slot < 0) inventory.setItem(event.getHand(), filled);
        else {
            inventory.setItem(event.getHand(), hand.asQuantity(hand.getAmount() - 1));
            inventory.setItem(slot, filled);
        }
        if (basin != null) tapFlow(player, basin);
        player.playSound(source.getLocation(), bucket ? Sound.ITEM_BUCKET_FILL : Sound.ITEM_BOTTLE_FILL, 1, .7f);
        if (dirty) Text.warn(player, "Eau contaminée · Purifie cette eau sur un feu de camp allumé.");
        else player.sendActionBar(Component.text("Eau du robinet · +50 points d’hydratation", NamedTextColor.AQUA));
    }

    private void tapFlow(Player player, Block basin) {
        lastTap.put(player.getUniqueId(), Bukkit.getCurrentTick());
        var stream = basin.getLocation().add(.5, 1.15, .5);
        player.spawnParticle(Particle.FALLING_WATER, stream, 6, .035, .12, .035, 0);
        player.spawnParticle(Particle.SPLASH, stream.subtract(0, .35, 0), 5, .12, .02, .12, .01);
    }

    String selfTest(Location base) {
        Block source = base.getBlock(), roof = source.getRelative(0, 3, 0);
        if (!source.getType().isAir() || !roof.getType().isAir()) throw new IllegalStateException("Zone de test occupée");
        try {
            source.setType(Material.WATER, false);
            if (!contaminatedSource(source, true) || contaminatedSource(source, false))
                throw new IllegalStateException("Eau extérieure non reconnue");
            ItemStack dirty = ItemStack.deserializeBytes(dirtyWater(false).serializeAsBytes());
            ItemStack bucket = ItemStack.deserializeBytes(dirtyWater(true).serializeAsBytes());
            if (!contaminated(dirty) || !contaminated(bucket) || contaminated(water(false)) || contaminated(water(true)))
                throw new IllegalStateException("Marquage d’eau contaminée incorrect");
            roof.setType(Material.GLASS, false);
            if (contaminatedSource(source, true) || !IndoorSpawns.sheltered(base.clone().add(0, 1, 0)))
                throw new IllegalStateException("Toit inefficace");
            roof.setType(Material.AIR, false);
            if (!contaminatedSource(source, true)) throw new IllegalStateException("Brèche dans le toit ignorée");
            Campfire fire = (Campfire) Material.CAMPFIRE.createBlockData();
            fire.setLit(false);
            source.setBlockData(fire, false);
            if (purify(dirty, source) != null) throw new IllegalStateException("Purification sans flamme");
            fire.setLit(true);
            source.setBlockData(fire, false);
            ItemStack clean = ItemStack.deserializeBytes(purify(dirty, source).serializeAsBytes());
            ItemStack cleanBucket = purify(bucket, source);
            if (!plugin.items().is(clean, ItemRegistry.WATER) || contaminated(clean) || purify(clean, source) != null
                    || !water(true).equals(cleanBucket) || contaminated(cleanBucket))
                throw new IllegalStateException("Purification incorrecte");
            var thirst = plugin.thirst();
            var tap = ItemStack.deserializeBytes(tapWater(false).serializeAsBytes());
            var legacy = ItemStack.deserializeBytes(legacyTapWater().serializeAsBytes());
            var sewer = ItemStack.deserializeBytes(tapWater(true).serializeAsBytes());
            var treated = ItemStack.deserializeBytes(purify(sewer, source).serializeAsBytes());
            if (!contaminated(sewer) || contaminated(treated)
                    || !treated.getPersistentDataContainer().has(plugin.keys().purifiedWater, PersistentDataType.BYTE))
                throw new IllegalStateException("Risque sanitaire du robinet incorrect");
            for (var bottle : List.of(tap, legacy, sewer, treated)) {
                if (thirst.drink(bottle) != ThirstService.Drink.TAP || thirst.drink(bottle).after(.4, true) != .9)
                    throw new IllegalStateException("Hydratation du robinet incorrecte " + bottle);
            }
            var ordinary = ItemStack.of(Material.POTION);
            ordinary.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().potion(PotionType.WATER).build());
            ordinary.setData(DataComponentTypes.CUSTOM_NAME, Component.text("Eau du robinet", NamedTextColor.AQUA));
            var brewed = tap.clone();
            brewed.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().potion(PotionType.SWIFTNESS).build());
            if (thirst.drink(ordinary) != ThirstService.Drink.REFILL || thirst.drink(brewed) != null)
                throw new IllegalStateException("Fiole renommée ou potion confondue avec un robinet");
            var glass = tap.getData(DataComponentTypes.USE_REMAINDER);
            if (contaminated(tap) || plugin.items().isScenarioItem(tap)
                    || tap.getType() != Material.POTION || tap.getAmount() != 1
                    || glass == null || glass.transformInto().getType() != Material.GLASS_BOTTLE)
                throw new IllegalStateException("Fiole du robinet ou restitution du verre incorrecte");
            if (thirst.drink(clean) != ThirstService.Drink.PURIFIED || thirst.drink(dirty) != ThirstService.Drink.REFILL
                    || thirst.drink(water(false)) != ThirstService.Drink.SEALED
                    || thirst.drink(ItemStack.of(Material.MILK_BUCKET)) != ThirstService.Drink.MILK)
                throw new IllegalStateException("Origine de la boisson perdue après purification");
            return "robinets +50, anciennes fioles, égouts, source, pluie, seau et purification au feu vérifiés";
        } finally {
            source.setType(Material.AIR, false);
            roof.setType(Material.AIR, false);
        }
    }
}
