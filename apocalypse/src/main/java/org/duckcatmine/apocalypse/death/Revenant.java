package org.duckcatmine.apocalypse.death;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Zombie;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Disposable guard of one locked SQLite bag. The zombie itself never owns inventory. */
final class Revenant {
    private static final int PATROL = 8;
    private static final int LIMIT = 16;
    private static final int[] HEIGHTS = {0, 1, -1, 2, -2};
    private final DuckCatApocalypse plugin;
    private final byte[] visual;
    private UUID entity;
    private CarrierAppearance appearance;
    private boolean announced;

    Revenant(DuckCatApocalypse plugin, byte[] visual) {
        this.plugin = plugin;
        this.visual = visual;
    }

    boolean owns(Entity mob) { return mob.getUniqueId().equals(entity); }

    Zombie current() {
        return entity != null && plugin.getServer().getEntity(entity) instanceof Zombie zombie
                && zombie.isValid() && !zombie.isDead() ? zombie : null;
    }

    Location position(Location anchor) {
        Zombie mob = current();
        return mob != null && mob.getWorld().equals(anchor.getWorld()) ? mob.getLocation() : anchor;
    }

    void animate() {
        if (appearance != null) appearance.tick();
    }

    /** Called once per second. An unloaded chunk defers the fight, it cannot free the bag. */
    void sync(BagService.Bag bag, World world) {
        Location anchor = new Location(world, bag.x, bag.y, bag.z);
        if (!world.isChunkLoaded(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4)) {
            hide();
            return;
        }
        Zombie mob = current();
        if (mob != null) {
            Location here = mob.getLocation();
            if (!world.equals(mob.getWorld()) || plugin.scenario().inRefuge(here)
                    || here.distanceSquared(anchor) > LIMIT * LIMIT) {
                hide();
                return;
            }
            if (here.distanceSquared(anchor) > PATROL * PATROL) {
                mob.setTarget(null);
                mob.getPathfinder().moveTo(anchor, 1.15);
            }
            return;
        }
        hide();
        if (!plugin.director().roomForCarrier()) return;
        Location point = standable(anchor);
        if (point == null) {
            // A building may have changed since the death. Fall back only after checking the loaded site.
            Location fallback = plugin.scenario().bagFallback();
            bag.x = fallback.getX();
            bag.y = fallback.getY();
            bag.z = fallback.getZ();
            return;
        }
        mob = plugin.mobs().spawnWalker(point);
        if (mob == null || !mob.isValid()) return;
        entity = mob.getUniqueId();
        mob.getEquipment().clear();
        mob.getPersistentDataContainer().set(plugin.keys().carrierBag, PersistentDataType.STRING, bag.id);
        mob.customName(Component.text("Revenant · " + bag.ownerName, NamedTextColor.DARK_RED));
        mob.setCustomNameVisible(true);
        appearance = CarrierAppearance.attach(plugin, mob, bag.owner, visual);
        if (!announced) {
            announced = true;
            world.playSound(point, Sound.ENTITY_ZOMBIE_INFECT, .8f, .65f);
        }
    }

    /** Avoid spawning inside a new barricade, a low ceiling or a protected area. Never force a chunk. */
    private Location standable(Location anchor) {
        World world = anchor.getWorld();
        for (int r = 0; r <= 4; r++) {
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
                for (int dy : HEIGHTS) {
                    Location at = anchor.clone().add(x, dy, z);
                    if (at.getBlockY() < world.getMinHeight() + 1 || at.getBlockY() >= world.getMaxHeight() - 1
                            || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                            || plugin.scenario().inRefuge(at) || !plugin.safePositions().usable(at)) continue;
                    if (at.getBlock().isPassable() && at.getBlock().getRelative(0, 1, 0).isPassable()) return at;
                }
            }
        }
        return null;
    }

    void hide() {
        if (appearance != null) appearance.close();
        appearance = null;
        Zombie mob = current();
        if (mob != null) mob.remove();
        if (entity != null) plugin.mobs().forget(entity);
        entity = null;
    }
}
