package org.duckcatmine.apocalypse.mobs;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.perception.HuntMemory;
import org.duckcatmine.apocalypse.siege.MetroBreach;
import org.duckcatmine.apocalypse.siege.ResonantBreach;

/** Follows one acoustic snapshot. No target, visual acquisition, retaliation or player navigation. */
public final class ResonantHunter {
    static final int RANGE = 160;
    public static final int CLOSE_STEP = 10;
    private Location routeGoal;
    private long nextRoute;
    static final long RETREAT_MS = 8_000;
    private static final long MEMORY_MS = 10_000;
    private final DuckCatApocalypse plugin;
    private final HuntMemory<Location> hunt;
    private final ResonantBreach breach;
    private final MetroBreach metro;
    private Location opening;
    private long listeningUntil;
    boolean listening(long now) { return now < listeningUntil; }
    private long nextCry, nextJump, nextPath, leaveAt, nextStrike;
    private Location lastSound;
    private Player striking;
    private boolean mining, routeChecked;
    private double ledgeY;
    private int vaultUntil;

    public ResonantHunter(DuckCatApocalypse plugin, HuntMemory<Location> hunt, long now) {
        this.plugin = plugin;
        this.hunt = hunt;
        breach = new ResonantBreach(plugin);
        metro = new MetroBreach(plugin);
        leaveAt = now + MEMORY_MS + RETREAT_MS;
    }

    public static double reach(double radius) {
        return Double.isFinite(radius) && radius > 0 ? Math.min(RANGE, radius * 8) : 0;
    }

    /** Even muffled steps are audible strictly inside ten blocks. */
    public static double stepReach(double radius) {
        return Math.max(Math.nextDown((double) CLOSE_STEP), reach(radius));
    }

    public static double speed(double wolfSpeed) { return wolfSpeed * 1.5; }

    static void configure(Mob mob) {
        Bukkit.getMobGoals().removeAllGoals(mob);
        mob.setTarget(null);
        mob.setSilent(true);
        mob.getAttribute(Attribute.SAFE_FALL_DISTANCE).setBaseValue(6);
    }

    boolean hear(Mob mob, Location at, double radius, Awareness.Source source, long emitted, long now) {
        return hearWithin(mob, at, reach(radius), source, emitted, now);
    }

    boolean hearWithin(Mob mob, Location at, double range, Awareness.Source source, long emitted, long now) {
        if (range == 0 || !mob.getWorld().equals(at.getWorld()) || mob.getLocation().distanceSquared(at) > range * range
                || plugin.throwables().stunned(mob)) return false;
        long lifetime = Math.min(MEMORY_MS, (long)(plugin.settings().archetype(ApocalypseConfig.RESONANT).memorySeconds() * 1000));
        long remaining = emitted + lifetime - now;
        if (remaining <= 0) return false;
        boolean fresh = hunt.goal(now) == null;
        if (fresh || lastSound == null || lastSound.distanceSquared(at) > 4) routeChecked = false;
        lastSound = at.clone();
        hunt.investigate(lastSound, now, remaining, true, source);
        leaveAt = 0;

        if (routeGoal == null || routeGoal.distanceSquared(lastSound) > 4) {
            routeGoal = null;
            nextPath = 0;
            mob.getPathfinder().stopPathfinding();
        }
        if (fresh || now >= nextCry) {
            nextCry = now + 3_000;
            Location mouth = mob.getEyeLocation();
            if (plugin.horrorModels().hasResonant())
                InfectedAudio.ROAR.cue(plugin, mouth, "resonant_screech", Sound.ENTITY_GHAST_SCREAM, 1, 1.65f);
            else InfectedAudio.ROAR.play(mouth, Sound.ENTITY_GHAST_SCREAM, 1, 1.65f);
            plugin.horrorModels().play(mob, HorrorRig.Action.ROAR);
        }
        return true;
    }

    boolean striking(Player player) { return striking == player; }

    public void motion(Mob mob, long now) {
        if (listening(now)) return;
        Location goal = hunt.goal(now);
        if (goal == null || mining || mob.getPathfinder().hasPath()) return;
        // The wall cancels horizontal velocity at take-off. Resume it only once the feet clear the lip.
        if (!mob.isOnGround() && (mob.getTicksLived() > vaultUntil || mob.getY() < ledgeY)) return;
        var wolf = plugin.settings().archetype(ApocalypseConfig.INFECTED_BLACK_WOLF);
        charge(mob, opening != null ? opening : goal, wolf == null ? .44 : wolf.speed());
    }

    /** Aim at the last sound, clamping the final step to avoid overshooting. Keep native gravity and collisions. */
    public static void charge(Mob mob, Location goal, double wolfSpeed) {
        Location here = mob.getLocation();
        Vector delta = goal.toVector().subtract(here.toVector()).setY(0);
        // Flat-ground reference measured on the same lane as the infected black wolf (8.45 b/s at .44).
        double pace = speed(wolfSpeed) * .96;
        if (delta.lengthSquared() > pace * pace) delta.normalize().multiply(pace);
        if (!here.clone().add(delta).isChunkLoaded()) return;
        mob.setVelocity(delta.setY(mob.getVelocity().getY()));
    }

    /** False releases the approach lease after retreat. The hunter keeps listening in its district. */
    public boolean tick(Mob mob, long now) {
        if (mob.getTarget() != null) mob.setTarget(null);
        if (listening(now)) {
            mob.getPathfinder().stopPathfinding();
            mob.setVelocity(new Vector(0,mob.getVelocity().getY(),0));
            mob.setBodyYaw((float)(90*Math.sin((listeningUntil-now)*.0015)));
            return true;
        }
        Location here = mob.getLocation();
        Location goal = hunt.goal(now);
        mining = false;
        if (goal == null) {
            routeGoal = null;
            opening = null;
            metro.clear();
            if (leaveAt == 0) {
                breach.clear();
                leaveAt = now + RETREAT_MS;
                mob.getPathfinder().stopPathfinding();
                speed(mob, plugin.settings().archetype(ApocalypseConfig.RESONANT).speed());
                nextPath = 0;
            }
            if (now >= leaveAt) return false;
            if (now >= nextPath && !mob.getPathfinder().hasPath()) {
                retreat(mob, here);
                nextPath = now + 1_000;
            }
            return true;
        }
        Vector delta = goal.toVector().subtract(here.toVector());
        if (delta.getX() != 0 || delta.getZ() != 0)
            mob.setBodyYaw(HorrorRig.motionYaw(delta.getX(), delta.getZ(), mob.getBodyYaw()));
        if (arrived(delta) && clearContact(here, goal)) {
            breach.clear();
            mob.getPathfinder().stopPathfinding();
            hunt.searched(now);
            listeningUntil=now+10_000;
            if (now >= nextStrike) {
                strike(mob, goal);
                nextStrike = now + 1_000;
            }
            return true;
        }
        boolean upstairs = delta.getY() >= .5;
        if (routeGoal != null && mob.getPathfinder().hasPath()) return true;
        routeGoal = null;
        if (upstairs && delta.lengthSquared() <= 24 * 24 && route(mob, goal, delta, now)) return true;
        opening = metro.route(mob, goal, now);
        if (opening != null) {
            mob.getPathfinder().stopPathfinding();
            if (mob.isOnGround() && MetroBreach.aligned(mob, opening)) {
                mob.setVelocity(new Vector(0, mob.getVelocity().getY(), 0));
                mining = breach.tick(mob, goal, now, true);
                if (!mining) { metro.clear(); opening = null; }
                return true;
            }
            if (!mob.isOnGround()) return true;
            breach.clear();
            if (ResonantBreach.obstacle(mob, opening) == null) return true;
            // Do not get stuck against a wall while approaching the entry point.
            opening = null;
            metro.clear();
        }
        if (mob.isOnGround() && now >= nextJump && vault(mob, here, delta)) {
            breach.clear();
            nextJump = now + 1250;
            return true;
        }
        if (!mob.isOnGround()) return true;
        boolean blocked = ResonantBreach.obstacle(mob, goal) != null;
        if (blocked || (delta.getY() < -1.5 && delta.lengthSquared() <= 24 * 24)) {
            if (route(mob, goal, delta, now)) return true;
        }
        // Never start tearing down a facade while waiting for the first route probe.
        if (blocked && !routeChecked && now < nextRoute) return true;
        mining = breach.tick(mob, goal, now);
        return true;
    }

    /** Follow stairs or round a building. For distant sounds only probe a local stretch of street. */
    private boolean route(Mob mob, Location goal, Vector delta, long now) {
        if (!mob.isOnGround() || now < nextRoute) return false;
        nextRoute = now + 750;
        routeChecked = true;
        var nav = mob.getPathfinder();
        Location here = mob.getLocation();
        boolean distant = delta.lengthSquared() > 24 * 24;
        Location to = distant ? here.clone().add(delta.clone().normalize().multiply(22)) : goal;
        var border = mob.getWorld().getWorldBorder();
        if (!to.isChunkLoaded() || !border.isInside(to)) return false;
        var path = nav.findPath(to);
        if (path == null || path.getFinalPoint() == null) return false;
        Location end = path.getFinalPoint();
        // A partial path up to the near face of a sealed wall is not a detour.
        if (end.distanceSquared(to) > 2.25 && (!distant || here.distance(goal) - end.distance(goal) < 3)) return false;
        if (!distant && !clearContact(end, goal)) return false;
        if (end.distanceSquared(here) < .25 || path.getPoints().stream().anyMatch(at ->
                !at.isChunkLoaded() || !border.isInside(at)) || !nav.moveTo(path, 1.3)) return false;
        routeGoal = goal.clone();
        routeChecked = false;
        breach.clear();
        metro.clear();
        opening = null;
        return true;
    }

    private static void speed(Mob mob, double amount) {
        var attr = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attr.getBaseValue() != amount) attr.setBaseValue(amount);
    }

    static boolean arrived(Vector delta) {
        return Math.abs(delta.getY()) <= 1.5 && delta.getX()*delta.getX() + delta.getZ()*delta.getZ() <= 1.45*1.45;
    }

    /** Short physical sweep at the impact point. A silent bystander outside that point is never sought. */
    private void strike(Mob mob, Location goal) {
        mob.swingMainHand();
        plugin.horrorModels().play(mob, HorrorRig.Action.STRIKE);
        for (Player p : mob.getWorld().getNearbyPlayers(goal, 2)) {
            if (!plugin.threat().exposed(p) || plugin.metro().sheltered(p) || plugin.vehicles().isRiding(p)
                    || !arrived(p.getLocation().toVector().subtract(goal.toVector()))
                    || mob.getLocation().distanceSquared(p.getLocation()) > 2.5 * 2.5
                    || !clearContact(mob.getLocation(), p.getLocation())) continue;
            striking = p;
            try { mob.attack(p); } finally { striking = null; }
        }
    }

    /** Test for a solid barrier at chest height only, never for a view cone or a visible target. */
    private static boolean clearContact(Location from, Location to) {
        Vector direction = to.toVector().subtract(from.toVector());
        double distance = direction.length();
        return distance < .001 || from.getWorld().rayTraceBlocks(from.clone().add(0, .9, 0), direction, distance,
                FluidCollisionMode.NEVER, true) == null;
    }

    private boolean vault(Mob mob, Location here, Vector delta) {
        Vector forward = delta.clone().setY(0);
        if (forward.lengthSquared() < .01) return false;
        forward.normalize();
        // Take off for a climbable ledge, never into a ceiling or a fourth solid block.
        Location edge = here.clone().add(forward.clone().multiply(1.35));
        if (!edge.isChunkLoaded()) return false;
        var block = edge.getBlock();
        int rise = 0;
        for (int dy = 0; dy <= 3; dy++) if (!block.getRelative(0, dy, 0).isPassable()) rise = dy + 1;
        if (rise == 1) {
            ledgeY = block.getY() + 1;
            vaultUntil = mob.getTicksLived() + 10;
            mob.getPathfinder().stopPathfinding();
            mob.setVelocity(forward.multiply(.31).setY(.42));
            return true;
        }
        if (rise < 2 || rise > 3 || !block.getRelative(0, rise-1, 0).isSolid()) return false;
        for (int dy = 1; dy <= 4; dy++)
            if (mob.wouldCollideUsing(mob.getBoundingBox().shift(0, dy, 0))) return false;
        if (mob.wouldCollideUsing(mob.getBoundingBox().shift(forward.getX()*1.35, 3, forward.getZ()*1.35))) return false;
        ledgeY = block.getY() + rise;
        vaultUntil = mob.getTicksLived() + 16;
        mob.getPathfinder().stopPathfinding();
        mob.setVelocity(forward.multiply(.34).setY(.72));
        plugin.horrorModels().play(mob, HorrorRig.Action.LEAP);
        return true;
    }

    private void retreat(Mob mob, Location here) {
        Vector away = lastSound == null ? new Vector() : here.toVector().subtract(lastSound.toVector()).setY(0);
        if (away.lengthSquared() < .1) away = here.getDirection().setY(0).multiply(-1);
        if (away.lengthSquared() < .01) away = new Vector(1, 0, 0);
        away.normalize().multiply(12);
        for (double turn : new double[]{0, 1.1, -1.1}) {
            Location exit = here.clone().add(away.clone().rotateAroundY(turn));
            if (exit.isChunkLoaded() && mob.getWorld().getWorldBorder().isInside(exit)
                    && mob.getPathfinder().moveTo(exit, 1.3)) break;
        }
    }

    void clear() { listeningUntil=0; opening = null; metro.clear(); breach.clear(); hunt.clear(); }
}
