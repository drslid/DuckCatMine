package org.duckcatmine.apocalypse.loot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.items.SpeedBoots;
import org.duckcatmine.apocalypse.loot.LootRules.Reserve;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.ProtectionListener;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;

/**
 * Every eligible kill drops at least one item: a registered infected, really dead, with at least one living
 * survivor who hit it within the contribution window. Rewards are dropped once, never per participant.
 */
public final class LootService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Map<UUID, Map<UUID, Long>> contributions = new HashMap<>();
    private final Random random = new Random();

    public LootService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** The place, including a sublevel cache, decides the table. SearchService owns slots and refill markers. */
    List<ItemStack> containerLoot(PlaceType place, int fixedRolls, int freeSlots, String find, Reserve reserve) {
        ApocalypseConfig.Place table = plugin.settings().place(place.id());
        if (table == null || freeSlots == 0) return List.of();
        List<ItemStack> stacks = new ArrayList<>();
        var lot = LootRules.search(table, fixedRolls, freeSlots, random, find);
        addEntries(stacks, lot);
        double bonus = plugin.settings().loot().bonusRollChance();
        addBoots(stacks, LootRules.bootsFromSearch(place, bonus, fixedRolls, stacks.size(), table.rollsMax(), freeSlots));
        if (LootRules.silentBootsFromSearch(table, lot, fixedRolls, stacks.size(), freeSlots, bonus, random))
            stacks.add(plugin.items().create(ItemRegistry.SILENT_BOOTS, 1));
        if (fixedRolls < 0 && reserve != Reserve.NONE)
            addEntries(stacks, LootRules.supplies(table, lot, freeSlots - stacks.size(), reserve, random));
        if(fixedRolls<0 && stacks.size()<freeSlots && plugin.scenario().world()!=null
                && org.duckcatmine.apocalypse.scenario.city.CityLayout.of(plugin.scenario().world()).estuary()) {
            var extra=org.duckcatmine.apocalypse.items.Expedition.find(place,random);
            if(extra!=null) stacks.add(plugin.items().create(extra,1));
        }
        return stacks;
    }

    List<ItemStack> sewerLoot(int freeSlots, boolean bonus) {
        List<ItemStack> stacks = new ArrayList<>();
        addEntries(stacks, SewerLoot.draw(freeSlots, bonus, random));
        return stacks;
    }

    private void addEntries(List<ItemStack> stacks, List<LootTable.Entry> entries) {
        for (var entry : entries) {
            ItemStack stack = plugin.items().loot(entry.item(), entry.amount());
            if (stack != null) stacks.add(stack);
        }
    }

    /** Paper self-test with the active configuration and real ItemRegistry, without touching any live cache. */
    public String verifyCellarSupplies() {
        int checked = 0;
        for (var place : List.of(PlaceType.CELLAR, PlaceType.SURVIVOR, PlaceType.STOCKPILE, PlaceType.TRIAGE,
                PlaceType.MOTORPOOL, PlaceType.HARDWARE, PlaceType.HOUSE, PlaceType.GARAGE)) {
            verifySupplies(place, Reserve.CELLAR);
            checked++;
        }
        return checked + " tables, réserve de cave limitée aux cases libres, lot historique inchangé";
    }

    public String verifyApartmentSupplies() {
        int checked = 0;
        for (String style : List.of("mansard", "garden", "loft", "modern")) {
            for (var place : List.of(PlaceType.BEDROOM, PlaceType.KITCHEN, PlaceType.BATHROOM, PlaceType.HOUSE)) {
                verifySupplies(place, Reserve.apartment(place, style));
                checked++;
            }
        }
        return checked + " combinaisons de pièces et de styles, réserves limitées aux cases libres";
    }

    private void verifySupplies(PlaceType place, Reserve reserve) {
        var table = plugin.settings().place(place.id());
        int extra = reserve == Reserve.CELLAR ? table.cellarExtra() : table.apartmentExtra();
        var pool = reserve == Reserve.CELLAR ? table.cellarSupplies() : table.apartmentSupplies();
        if (reserve == Reserve.NONE || extra == 0 || pool.entries().size() < extra)
            throw new IllegalStateException("Complément manquant pour " + place + " · " + reserve);
        for (int slots : new int[]{0, 1, 4, 27}) {
            var lot = containerLoot(place, -1, slots, null, reserve);
            if (lot.size() < Math.min(slots, table.rollsMin() + extra)
                    || lot.size() > Math.min(slots, table.rollsMax() + extra))
                throw new IllegalStateException("Lot incorrect pour " + place + " · " + reserve + " · " + lot.size());
        }
        if (containerLoot(place, 3, 27, null, reserve).size() != 3
                || containerLoot(place, -1, 27, null, Reserve.NONE).size() > table.rollsMax())
            throw new IllegalStateException("Complément hors contexte " + place + " · " + reserve);
    }

    /** One extra roll per lot or eligible kill, also with pre-existing loot tables. */
    private void addBoots(List<ItemStack> drops, double chance) {
        if (chance <= 0 || random.nextDouble() >= chance) return;
        for (ItemStack drop : drops) if (SpeedBoots.byId(plugin.items().idOf(drop)) != null) return;
        SpeedBoots boots = SpeedBoots.forRank(plugin.threat().rank());
        drops.add(plugin.items().create(boots.id(), 1));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!plugin.mobs().isScenarioMob(event.getEntity())) return;
        Player attacker = ProtectionListener.attacker(event.getDamager());
        if (attacker == null || !plugin.sessions().isSurvivor(attacker)) return;
        contributions.computeIfAbsent(event.getEntity().getUniqueId(), id -> new HashMap<>())
                .put(attacker.getUniqueId(), plugin.clock().now());
    }

    public void forget(UUID mob) {
        contributions.remove(mob);
    }

    public void reward(EntityDeathEvent event) {
        LivingEntity mob = event.getEntity();
        Map<UUID, Long> hits = contributions.remove(mob.getUniqueId());
        ApocalypseConfig.Archetype archetype = plugin.settings().archetype(plugin.mobs().archetypeOf(mob));
        if (archetype == null || hits == null || !plugin.scenario().isScenarioWorld(mob.getWorld())) return;
        Player credited = contributor(hits);
        if (credited == null) return;
        for (LootTable.Entry entry : LootRules.killLoot(archetype, plugin.settings().loot().bonusRollChance(), random)) {
            ItemStack stack = plugin.items().loot(entry.item(), entry.amount());
            if (stack != null) event.getDrops().add(stack);
        }
        if (LootRules.veil(archetype.id(), plugin.settings().loot().bonusRollChance(), random.nextDouble())
                && event.getDrops().stream().noneMatch(drop -> plugin.items().is(drop, ItemRegistry.MACABRE_VEIL))) {
            event.getDrops().add(plugin.items().create(ItemRegistry.MACABRE_VEIL, 1));
        }
        addBoots(event.getDrops(), LootRules.bootsFromKill(archetype.id(), plugin.settings().loot().bonusRollChance()));
        String training = LootRules.trainingDrop(archetype.id(), plugin.settings().loot().bonusRollChance(), random);
        if (training != null && event.getDrops().stream().noneMatch(drop -> plugin.items().is(drop, training)))
            event.getDrops().add(plugin.items().create(training, 1));
        String run = plugin.sessions().runOf(credited);
        if (run != null) plugin.database().submit(c -> {
            Store.addKill(c, run);
            return null;
        });
    }

    private Player contributor(Map<UUID, Long> hits) {
        long now = plugin.clock().now();
        long window = plugin.settings().loot().contributionWindowMs();
        Player best = null;
        long latest = Long.MIN_VALUE;
        for (Map.Entry<UUID, Long> hit : hits.entrySet()) {
            Player player = plugin.getServer().getPlayer(hit.getKey());
            if (player == null || player.isDead() || !plugin.sessions().isSurvivor(player) || now - hit.getValue() > window) continue;
            if (hit.getValue() > latest) {
                latest = hit.getValue();
                best = player;
            }
        }
        return best;
    }
}
