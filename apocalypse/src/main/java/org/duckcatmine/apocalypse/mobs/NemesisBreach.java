package org.duckcatmine.apocalypse.mobs;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Mob;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.siege.SiegeManager.Breach;

/** One interruptible wind-up at a time, independent of whether the optional model is visible. */
public final class NemesisBreach {
    private final DuckCatApocalypse plugin;
    private Breach pending;
    private UUID actor;
    private long impactAt, stoopUntil;

    public NemesisBreach(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    public boolean charging() {
        return pending != null;
    }

    /** Every five ticks. Only a confirmed last sighting may authorize a hit. */
    public boolean tick(Mob mob, Location confirmedGoal, long lastMovedAt, long now) {
        if (actor != null && !actor.equals(mob.getUniqueId())) clear();
        if (stoopUntil != 0 && (now >= stoopUntil || confirmedGoal == null)) standIfClear(mob);
        Breach contact = confirmedGoal != null && now - lastMovedAt >= plugin.settings().play().siege().blockedSeconds() * 1000
                ? plugin.siege().breachAt(mob, confirmedGoal, now) : null;
        if (contact == null || pending != null && !pending.equals(contact)) {
            cancelCharge();
            return false;
        }

        Location center = contact.block().getLocation().add(.5, .8, .5);
        mob.getPathfinder().stopPathfinding();
        mob.lookAt(center);
        mob.setBodyYaw(HorrorRig.motionYaw(center.getX() - mob.getX(), center.getZ() - mob.getZ(), mob.getBodyYaw()));
        if (pending == null) {
            actor = mob.getUniqueId();
            pending = contact;
            impactAt = now + HorrorRig.BREACH_IMPACT_MS;
            plugin.horrorModels().play(mob, HorrorRig.Action.BREACH);
            InfectedAudio.ACTION.play(center, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1f, .55f);
        }
        if (now < impactAt) {
            mob.getWorld().spawnParticle(Particle.LARGE_SMOKE, center, 4, .18, .35, .18, .01);
        } else {
            pending = null;
            if (plugin.siege().smash(mob, confirmedGoal, contact, now)) stoop(mob, contact.block(), now);
        }
        return true;
    }

    /** A full-size Némésis is almost three blocks high. Leave the lintel and its supports intact. */
    private void stoop(Mob mob, Block opening, long now) {
        if (opening.getY() != mob.getLocation().getBlockY()
                || !opening.getRelative(0, 1, 0).isPassable() || opening.getRelative(0, 2, 0).isPassable()) return;
        stoop(mob, now);
    }

    boolean stoop(Mob mob, long now) {
        var scale = mob.getAttribute(Attribute.SCALE);
        if (scale == null || scale.getValue() <= 1 || scale.getModifier(plugin.keys().nemesisPassage) != null)
            return false;
        actor = mob.getUniqueId();
        scale.addTransientModifier(new AttributeModifier(plugin.keys().nemesisPassage,
                1 / scale.getValue() - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        stoopUntil = now + 2000;
        return true;
    }

    void standIfClear(Mob mob) {
        var scale = mob.getAttribute(Attribute.SCALE);
        var modifier = scale == null ? null : scale.getModifier(plugin.keys().nemesisPassage);
        if (modifier != null) {
            // Adult zombie dimensions at the scale this mob would have now, even after live tuning.
            double fullScale = scale.getValue() / (1 + modifier.getAmount());
            double r = .3 * fullScale;
            BoundingBox standing = new BoundingBox(mob.getX() - r, mob.getY(), mob.getZ() - r,
                    mob.getX() + r, mob.getY() + 1.95 * fullScale, mob.getZ() + r);
            if (mob.wouldCollideUsing(standing)) return;
            scale.removeModifier(plugin.keys().nemesisPassage);
        }
        stoopUntil = 0;
    }

    void cancelCharge() {
        if (pending != null) plugin.horrorModels().cancelBreach(actor);
        pending = null;
    }

    public void clear() {
        cancelCharge();
        if (stoopUntil != 0 && plugin.getServer().getEntity(actor) instanceof Mob mob) {
            var scale = mob.getAttribute(Attribute.SCALE);
            if (scale != null) scale.removeModifier(plugin.keys().nemesisPassage);
        }
        actor = null;
        stoopUntil = 0;
    }
}
