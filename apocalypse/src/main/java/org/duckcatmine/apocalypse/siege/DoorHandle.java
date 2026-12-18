package org.duckcatmine.apocalypse.siege;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Zombie;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.mobs.InfectedAudio;
import org.duckcatmine.apocalypse.perception.HuntMemory;

/** One interruptible gesture per eligible infected. Nothing is scheduled against a stale block. */
public final class DoorHandle {
    static final long TURN_MS = 1_000;
    private SiegeManager.Breach pending;
    private long turnAt;

    public static boolean capable(String archetype, Appearance appearance) {
        // A crawler can wear a citizen's outfit and a jumper a runner's. Check the body first.
        return switch (archetype) {
            case ApocalypseConfig.WALKER, "pursuer", "runner", "howler" -> switch (appearance) {
                case CITIZEN, CITIZEN_TALL, CITIZEN_SHORT, ELDER, NURSE, PARAMEDIC, WORKER, SECURITY, FARMER,
                        VILLAGER, DRIFTER, RUNNER, HOWLER, ENGINEER, SCIENTIST, GUARD, EXPLORER -> true;
                case CHILD, HEAVY_WORKER, HEAVY_SECURITY, ABOMINATION, RESONANT, NEMESIS, SMILER -> false;
            };
            case null, default -> false;
        };
    }

    public void cancel() {
        pending = null;
    }

    public boolean turning() {
        return pending != null;
    }

    /** True consumes this siege step, including the warning and any vetoed interaction. */
    public boolean tick(SiegeManager siege, Mob mob, ApocalypseConfig.Archetype type, HuntMemory<Location> hunt, long now) {
        var door = mob instanceof Zombie zombie && zombie.isAdult() && type.siegePower() > 0 && hunt.confirmed(now)
                ? siege.handleAt(mob, hunt.goal(now), now) : null;
        if (door == null) {
            cancel();
            return false;
        }
        Location handle = door.block().getLocation().add(.5, 1, .5);
        mob.getPathfinder().stopPathfinding();
        mob.lookAt(handle);
        if (!door.equals(pending)) {
            pending = door;
            turnAt = now + TURN_MS;
            mob.swingMainHand();
            InfectedAudio.STEP.play(handle, Sound.BLOCK_LEVER_CLICK, .85f, .65f);
        } else if (now >= turnAt) {
            cancel();
            if (siege.open(mob, hunt, door, now)) {
                mob.swingMainHand();
                InfectedAudio.ACTION.play(handle, Sound.BLOCK_WOODEN_DOOR_OPEN, 1f, .8f);
            }
        }
        return true;
    }
}
