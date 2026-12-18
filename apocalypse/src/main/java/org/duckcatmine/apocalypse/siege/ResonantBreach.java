package org.duckcatmine.apocalypse.siege;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.HorrorRig;
import org.duckcatmine.apocalypse.siege.SiegeManager.Breach;

/** One audible lead, one obstruction at a time. Never looks up a player or extends a lead. */
public final class ResonantBreach {
    private static final long SAMPLE_MS = 5 * 50L;
    private final DuckCatApocalypse plugin;
    private final ItemStack pick = ItemStack.of(Material.COPPER_PICKAXE);
    private Breach pending;
    private UUID actor;
    private int crackId;
    private long started, duration;
    private Block nextFloor;
    private long followThrough;

    public ResonantBreach(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    /** Vanilla survival mining on solid ground with the unenchanted tool. */
    static long miningMs(float hardness, float speed, boolean correctTool) {
        if (!Float.isFinite(hardness) || hardness < 0 || !Float.isFinite(speed) || speed <= 0) return 0;
        int divisor = correctTool ? 30 : 100;
        return 50L * Math.max(1, (int) Math.ceil(hardness * divisor / speed));
    }

    /** Test the next fraction of a step against the real body, including the third block at head height. */
    public static Block obstacle(Mob mob, Location goal) {
        Location from = mob.getLocation();
        var direction = goal.toVector().subtract(from.toVector()).setY(0);
        double distance = direction.length();
        if (distance < .1) return null;
        BoundingBox body = mob.getBoundingBox().shift(direction.multiply(Math.min(.35, distance) / distance));
        var world = mob.getWorld();
        int bottom = Math.max(world.getMinHeight(), from.getBlockY());
        int top = Math.min(world.getMaxHeight(), (int) Math.ceil(body.getMaxY()));
        for (int x = (int) Math.floor(body.getMinX()); x < body.getMaxX(); x++) {
            for (int z = (int) Math.floor(body.getMinZ()); z < body.getMaxZ(); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;
                for (int y = bottom; y < top; y++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.isPassable() && !block.isLiquid()
                            && block.getCollisionShape().overlaps(body.clone().shift(-x, -y, -z))) return block;
                }
            }
        }
        return null;
    }

    /** Five-tick updates carry the sub-tick remainder to the next block in the same opening only. */
    public boolean tick(Mob mob, Location goal, long now) {
        return tick(mob, goal, now, false);
    }

    public boolean tick(Mob mob, Location goal, long now, boolean down) {
        var siege = plugin.siege();
        Breach contact = siege.resonantAt(mob, goal, now, down);
        if (contact == null) { clear(); return false; }
        if (!mob.getUniqueId().equals(actor) || !contact.equals(pending)) {
            // The swing continues during a one-block fall. Never transfer it to a different column.
            long start = down && contact.block().equals(nextFloor) ? Math.max(followThrough, now - 2 * SAMPLE_MS) : now;
            clear();
            if (!begin(mob, contact, start)) return false;
        }
        mob.getPathfinder().stopPathfinding();
        mob.lookAt(contact.block().getLocation().add(.5, .5, .5));
        if (now < started + duration) {
            cracking((float) (now - started) / duration);
            return true;
        }

        long next = Math.max(now - SAMPLE_MS + 1, started + duration);
        clear();
        if (siege.resonantHit(mob, goal, contact, now, down)) {
            if (down) {
                nextFloor = contact.block().getRelative(0, -1, 0);
                followThrough = next;
                return true;
            }
            Breach above = siege.resonantAt(mob, goal, now, false);
            if (above != null && above.block().getX() == contact.block().getX()
                    && above.block().getZ() == contact.block().getZ()
                    && above.block().getY() > contact.block().getY()) begin(mob, above, next);
        }
        return true;
    }

    private boolean begin(Mob mob, Breach contact, long now) {
        Block block = contact.block();
        duration = miningMs(block.getType().getHardness(), block.getDestroySpeed(pick, false), block.isPreferredTool(pick));
        if (duration == 0) return false;
        started = now;
        actor = mob.getUniqueId();
        crackId = mob.getEntityId();
        pending = contact;
        plugin.horrorModels().play(mob, duration >= HorrorRig.BREACH_IMPACT_MS ? HorrorRig.Action.BREACH : HorrorRig.Action.BREAK);
        return true;
    }

    /** Separate crack id so interrupted mining never erases damage committed by another attacker. */
    private void cracking(float progress) {
        var at = pending.block().getLocation();
        if (!at.isChunkLoaded()) return;
        for (var player : at.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(at) <= 48 * 48)
                player.sendBlockDamage(at, progress, crackId);
        }
    }

    public void clear() {
        nextFloor = null;
        if (pending == null) return;
        cracking(0);
        plugin.horrorModels().cancelBreach(actor);
        actor = null;
        pending = null;
    }
}
