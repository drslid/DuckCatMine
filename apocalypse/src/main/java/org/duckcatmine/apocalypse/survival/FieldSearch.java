package org.duckcatmine.apocalypse.survival;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** One radio call belongs to one survivor life. Never follow a player into the classic world on a retry. */
public final class FieldSearch {
    private FieldSearch() {}

    public static CompletableFuture<Location> near(DuckCatApocalypse plugin, Player player, int min, int max,
                                                    Predicate<Location> accept) {
        World world = plugin.scenario().world();
        String life = plugin.sessions().runOf(player);
        return CompletableFuture.completedFuture(null)
                .thenCompose(ignored -> attempt(plugin, player, world, life, min, max, accept, 8));
    }

    private static CompletableFuture<Location> attempt(DuckCatApocalypse plugin, Player player, World world, String life,
                                                       int min, int max, Predicate<Location> accept, int remaining) {
        if (remaining == 0 || !active(plugin, player, world, life)) return CompletableFuture.completedFuture(null);
        var random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2), distance = random.nextDouble(min, max);
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
        if (!world.getWorldBorder().isInside(new Location(world, x, 64, z)) || plugin.scenario().refugeArea().near(x, z, 24))
            return attempt(plugin, player, world, life, min, max, accept, remaining - 1);
        return world.getChunkAtAsync(x >> 4, z >> 4).thenCompose(chunk -> {
            if (!active(plugin, player, world, life)) return CompletableFuture.completedFuture(null);
            Location spot = plugin.director().outdoorSpot(world, x, z);
            if (spot != null && accept.test(spot)) return CompletableFuture.completedFuture(spot);
            return attempt(plugin, player, world, life, min, max, accept, remaining - 1);
        });
    }

    private static boolean active(DuckCatApocalypse plugin, Player player, World world, String life) {
        return plugin.isEnabled() && plugin.scenario().isEnabled() && plugin.scenario().world() == world
                && player.isOnline() && !player.isDead() && player.getWorld() == world
                && plugin.sessions().isSurvivor(player) && !plugin.sessions().isTransitioning(player)
                && life != null && life.equals(plugin.sessions().runOf(player))
                && !plugin.scenario().inRefuge(player.getLocation());
    }
}
