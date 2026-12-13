package org.duckcatmine.apocalypse.survival;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;

/**
 * Ambient cries, human and infected, close and muffled or far away, at irregular moments with long silences between. They
 * are only sound played to one survivor: no noise event, no marker, no hunt and no reinforcement ever comes from them.
 */
public final class AmbienceService {
    /** Loaded only when a cry is played: the sound registry needs a running server. */
    private static final class Pool {
        static final Sound[] HUMAN = {Sound.ENTITY_VILLAGER_DEATH, Sound.ENTITY_VILLAGER_HURT, Sound.ENTITY_PILLAGER_HURT, Sound.ENTITY_WANDERING_TRADER_DEATH};
        static final Sound[] INFECTED = {Sound.ENTITY_ZOMBIE_AMBIENT, Sound.ENTITY_ZOMBIE_VILLAGER_AMBIENT, Sound.ENTITY_HUSK_AMBIENT,
                Sound.ENTITY_ZOMBIE_VILLAGER_HURT, Sound.ENTITY_ZOMBIE_HURT};
    }

    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final Map<UUID, Long> due = new HashMap<>();

    public AmbienceService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Delay before the next cry: at least 25 s, usually much longer. */
    public static long interval(Random random) {
        return 25_000 + (long) (random.nextDouble() * random.nextDouble() * 150_000);
    }

    /** Once a second. */
    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled()) return;
        long now = plugin.clock().now();
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().isSurvivor(player) || plugin.scenario().inRefuge(player.getLocation())) continue;
            long at = due.computeIfAbsent(player.getUniqueId(), id -> now + 20_000 + random.nextInt(40_000));
            if (now < at) continue;
            due.put(player.getUniqueId(), now + interval(random));
            // A distant cry in another direction would mask the column's approach.
            if (plugin.threat().migrating() || player.isDead() || plugin.sessions().isTransitioning(player)) continue;
            if (plugin.horrorModels().ready(player.getUniqueId()) && random.nextInt(3) != 0) scene(player);
            else cry(player);
        }
        due.keySet().removeIf(id -> plugin.getServer().getPlayer(id) == null);
    }

    private void scene(Player player) {
        Location at = player.getLocation();
        String id;
        if (plugin.infections().percent(player.getUniqueId()) >= 25 && random.nextBoolean()) {
            id = "fever";
        } else if (CityLayout.of(at.getWorld().getSeed()).interiorAt(at.getBlockX(), at.getBlockY(), at.getBlockZ()) != null) {
            id = "timber";
            at.add(random.nextInt(-3, 4), 2, random.nextInt(-3, 4));
        } else if (random.nextBoolean()) {
            id = "siren";
            double angle = random.nextDouble() * 2 * Math.PI;
            at.add(38 * Math.cos(angle), 6, 38 * Math.sin(angle));
        } else id = "static";
        player.playSound(at, "minecraft:duckcatmine.city." + id, SoundCategory.AMBIENT, .66f, .93f + random.nextFloat() * .14f);
    }

    private void cry(Player player) {
        boolean human = random.nextInt(3) == 0, close = random.nextDouble() < 0.25;
        double distance = close ? 16 + random.nextDouble() * 14 : 70 + random.nextDouble() * 70, angle = random.nextDouble() * Math.PI * 2;
        Location at = player.getLocation().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
        Sound[] pool = human ? Pool.HUMAN : Pool.INFECTED;
        // A close cry is muffled (low and quiet, as if behind walls); a far one is loud at the source and thin on arrival.
        float volume = close ? 0.7f : 6f, pitch = close ? 0.6f + random.nextFloat() * 0.2f : (human ? 0.9f : 0.55f) + random.nextFloat() * 0.3f;
        player.playSound(at, pool[random.nextInt(pool.length)], SoundCategory.AMBIENT, volume, pitch);
    }
}
