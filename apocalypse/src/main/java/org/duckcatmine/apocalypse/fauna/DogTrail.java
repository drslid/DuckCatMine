package org.duckcatmine.apocalypse.fauna;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;

/** A single short-lived search for one owner. No tickets, forced movement or retained entities. */
public final class DogTrail {
    private final UUID dog;
    private final int epoch;
    private final String run;
    private final Location target;
    private final long deadline;
    private long nextStep;
    private boolean waiting;
    private int blocked;

    DogTrail(DuckCatApocalypse plugin, Player owner, Wolf wolf, Location target, long now) {
        this.dog = wolf.getUniqueId();
        this.epoch = plugin.scenario().epoch();
        this.run = plugin.sessions().runOf(owner);
        this.target = target.clone();
        this.deadline = now + 45_000;
    }

    Wolf wolf(DuckCatApocalypse plugin) {
        return plugin.getServer().getEntity(dog) instanceof Wolf wolf && wolf.isValid() && !wolf.isDead() ? wolf : null;
    }

    /** Stay ahead of the owner, but well inside the vanilla follow/teleport threshold. */
    static boolean shouldWait(boolean waiting, double distanceSquared) {
        return distanceSquared >= 7 * 7 || waiting && distanceSquared > 4 * 4;
    }

    static boolean arrived(double distanceSquared) {
        return distanceSquared <= 2.4 * 2.4;
    }

    /** Called every five ticks to let the owner catch up. Read the container and request a route at most once a second. */
    boolean guide(DuckCatApocalypse plugin, Player owner, Wolf wolf, long now) {
        if (wolf.isSitting() || !owner.getUniqueId().equals(wolf.getOwnerUniqueId())
                || !wolf.getWorld().equals(owner.getWorld()) || !wolf.getWorld().equals(target.getWorld())
                || epoch != plugin.scenario().epoch() || run == null || !run.equals(plugin.sessions().runOf(owner))) return false;
        Location here = wolf.getLocation();
        if (now >= deadline || !loaded(target) || plugin.scenario().inRefuge(here)
                || plugin.scenario().inRefuge(owner.getLocation()) || here.distanceSquared(owner.getLocation()) > 16 * 16) {
            Text.warn(owner, "Ton chien a perdu la piste.");
            return false;
        }
        // Never interrupt the native attack goal. The deadline continues to run during combat.
        if (wolf.getTarget() != null) return true;
        boolean pause = shouldWait(waiting, here.distanceSquared(owner.getLocation()));
        if (pause && !waiting) {
            wolf.getPathfinder().stopPathfinding();
            wolf.lookAt(owner);
        }
        waiting = pause;
        if (now < nextStep) return true;
        nextStep = now + 1_000;
        if (!plugin.search().stillUnsearched(owner, target)) {
            Text.warn(owner, "La piste ne mène plus à un contenant disponible.");
            return false;
        }
        if (waiting) {
            owner.sendActionBar(Component.text("Ton chien t’attend.", NamedTextColor.YELLOW));
            return true;
        }
        double distance = here.distanceSquared(target);
        if (arrived(distance) && visible(wolf, target)) {
            halt(wolf);
            wolf.lookAt(target);
            owner.spawnParticle(Particle.HAPPY_VILLAGER, target.clone().add(0, .7, 0), 12, .22, .15, .22, 0);
            if (owner.getLocation().distanceSquared(target) > 5 * 5) {
                owner.sendActionBar(Component.text("Ton chien a trouvé une cache. Rejoins-le.", NamedTextColor.GREEN));
                return true;
            }
            Text.good(owner, "Ton chien a trouvé une cache. Approche-toi pour la fouiller.");
            return false;
        }
        if (!advance(plugin, wolf, target)) {
            if (++blocked >= 6) {
                Text.warn(owner, "Le passage est bloqué. Rappelle ton chien avec l’os après avoir dégagé le chemin.");
                return false;
            }
            owner.sendActionBar(Component.text("Ton chien cherche un passage…", NamedTextColor.YELLOW));
        } else {
            blocked = 0;
            owner.sendActionBar(Component.text("Suis ton chien · " + (int) Math.ceil(Math.sqrt(distance)) + " blocs", NamedTextColor.GREEN));
        }
        return true;
    }

    private static boolean loaded(Location at) {
        return at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    /** A cache behind a wall or on a different floor is not an arrival. */
    static boolean visible(Wolf wolf, Location target) {
        Location eye = wolf.getEyeLocation();
        var delta = target.toVector().subtract(eye.toVector());
        if (delta.lengthSquared() < .01) return true;
        var hit = wolf.getWorld().rayTraceBlocks(eye, delta.clone().normalize(), delta.length(), FluidCollisionMode.NEVER, true);
        return hit == null || target.getBlock().equals(hit.getHitBlock());
    }

    public static boolean advance(DuckCatApocalypse plugin, Wolf wolf, Location target) {
        var navigation = wolf.getPathfinder();
        var path = navigation.findPath(target);
        if (path == null || path.getFinalPoint() == null || path.getFinalPoint().distanceSquared(wolf.getLocation()) < .25) return false;
        for (Location point : path.getPoints()) {
            if (!loaded(point) || plugin.scenario().inRefuge(point) || !wolf.getWorld().getWorldBorder().isInside(point)) return false;
        }
        return navigation.moveTo(path, .95);
    }

    static void halt(Wolf wolf) {
        if (wolf != null && wolf.getTarget() == null) wolf.getPathfinder().stopPathfinding();
    }
}
