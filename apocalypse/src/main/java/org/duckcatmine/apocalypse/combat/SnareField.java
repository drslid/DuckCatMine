package org.duckcatmine.apocalypse.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;

/** A temporary line of glowing spores across a passage. It never places blocks or marks a room cleared. */
final class SnareField {
    private static final long LIFETIME = 90_000;
    private static final int OWNER_LIMIT = 3, GLOBAL_LIMIT = 48;
    private record Snare(UUID owner, Location center, boolean acrossX, long until) {}
    private final DuckCatApocalypse plugin;
    private final List<Snare> active = new ArrayList<>();
    private int ticks;

    SnareField(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    void clear() {
        active.clear();
    }

    void place(Player owner, Location impact, Vector velocity, long now) {
        Location center = anchor(impact);
        if (center == null || !free(owner, center)) {
            Text.warn(owner, "Le fil s’est dissipé. Vise le sol ou le haut d’une marche dégagée.");
            return;
        }
        UUID id = owner.getUniqueId();
        var own = active.stream().filter(s -> s.owner.equals(id)).toList();
        if (own.size() >= OWNER_LIMIT) {
            active.remove(own.getFirst());
            Text.info(owner, "Ton fil le plus ancien s’est dissipé.");
        }
        if (active.size() >= GLOBAL_LIMIT) active.removeFirst();
        boolean acrossX = Math.abs(velocity.getZ()) >= Math.abs(velocity.getX());
        active.add(new Snare(id, center, acrossX, now + LIFETIME));
        owner.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .8f, 1.4f);
        Text.good(owner, "Fil-piège actif 90 s " + (IndoorSpawns.sheltered(center) ? "à couvert" : "à découvert")
                + " · " + position(center));
    }

    private static String position(Location center) {
        return Text.position(center.getBlockX(), center.getBlockY(), center.getBlockZ());
    }

    /** Follow the local floor (including slabs and stairs), never search through a solid ceiling. */
    private static Location anchor(Location impact) {
        if (!impact.isWorldLoaded() || !impact.isChunkLoaded()) return null;
        Block floor = impact.getBlock();
        for (int i = 0; i <= 3 && floor.getY() >= floor.getWorld().getMinHeight(); i++) {
            if (floor.isLiquid()) return null;
            if (!floor.isPassable()) {
                BoundingBox box = floor.getBoundingBox();
                if (box.getWidthX() < .9 || box.getWidthZ() < .9 || box.getHeight() > 1) return null;
                return new Location(floor.getWorld(), floor.getX() + .5, box.getMaxY() + .18, floor.getZ() + .5);
            }
            floor = floor.getRelative(0, -1, 0);
        }
        return null;
    }

    private boolean free(Player owner, Location at) {
        if (!at.isWorldLoaded() || !at.isChunkLoaded() || at.getY() >= at.getWorld().getMaxHeight()
                || !at.getWorld().getWorldBorder().isInside(at) || plugin.scenario().inRefuge(at)) return false;
        Block b = at.getBlock();
        return !b.isLiquid() && (b.isPassable() || b.getBoundingBox().getMaxY() < at.getY())
                && plugin.teams().mayAlterClaim(owner, b);
    }

    private static Location offset(Snare s, double distance) {
        return s.center.clone().add(s.acrossX ? distance : 0, 0, s.acrossX ? 0 : distance);
    }

    static BoundingBox line(Location at, boolean acrossX, boolean leftOpen, boolean rightOpen) {
        double left = leftOpen ? 1.45 : .45, right = rightOpen ? 1.45 : .45;
        return new BoundingBox(at.getX() - (acrossX ? left : .25), at.getY() - .22, at.getZ() - (acrossX ? .25 : left),
                at.getX() + (acrossX ? right : .25), at.getY() + .44, at.getZ() + (acrossX ? .25 : right));
    }

    void tick(long now) {
        if (active.isEmpty()) return;
        ticks++;
        active.removeIf(s -> now >= s.until || !s.center.isWorldLoaded() || !s.center.isChunkLoaded()
                || ticks % 2 == 0 && check(s));
    }

    private boolean check(Snare s) {
        Location center = s.center;
        Player owner = plugin.getServer().getPlayer(s.owner);
        if (!free(owner, center) || !center.equals(anchor(center))) return true;
        boolean left = free(owner, offset(s, -1)), right = free(owner, offset(s, 1));
        if (ticks % 10 == 0) {
            for (int i = left ? -4 : -1; i <= (right ? 4 : 1); i++)
                center.getWorld().spawnParticle(Particle.GLOW, offset(s, i / 3.0), 1, 0, 0, 0, 0);
        }
        BoundingBox bounds = line(center, s.acrossX, left, right);
        for (var entity : center.getWorld().getNearbyEntities(bounds)) {
            if (!(entity instanceof Mob mob) || !mob.isValid() || mob.isDead() || !plugin.mobs().isScenarioMob(mob)
                    || plugin.scenario().inRefuge(mob.getLocation()) || !plugin.teams().mayAlterClaim(owner, mob.getLocation().getBlock())) continue;
            mob.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 4, false, true));
            center.getWorld().spawnParticle(Particle.GLOW, center, 24, .45, .35, .45, .05);
            for (Player player : center.getWorld().getPlayers()) {
                if (!plugin.sessions().isSurvivor(player) || plugin.sessions().isTransitioning(player)) continue;
                if (s.owner.equals(player.getUniqueId()) || plugin.teams().sameTeam(s.owner, player.getUniqueId())) {
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, .9f, .8f);
                    Text.warn(player, "Fil-piège déclenché · " + position(center) + " · infecté ralenti !");
                }
            }
            return true;
        }
        return false;
    }

    /** Paper checks real stair collision, a second floor, an ordinary mob and single-use consumption. */
    String selfTest(Location base) {
        Block block = base.getBlock();
        if (!block.getType().isAir()) throw new IllegalStateException("Zone de test du fil occupée");
        var field = new SnareField(plugin);
        Mob walker = null, animal = null;
        try {
            block.setType(org.bukkit.Material.STONE_STAIRS, false);
            Location center = anchor(block.getLocation().add(.5, 1.01, .5));
            if (center == null || center.getBlockY() != block.getY() + 1) throw new IllegalStateException("Marche ignorée");
            Snare test = new Snare(UUID.randomUUID(), center, true, LIFETIME);
            field.active.add(test);
            animal = center.getWorld().spawn(center, org.bukkit.entity.Cow.class);
            walker = plugin.mobs().spawnWalker(center.clone().add(0, 3, 0));
            field.tick(1);
            field.tick(2);
            if (field.active.isEmpty() || animal.hasPotionEffect(PotionEffectType.SLOWNESS))
                throw new IllegalStateException("Déclenchement animal ou à un autre étage");
            double hp = walker.getHealth();
            walker.teleport(center);
            field.tick(3);
            field.tick(4);
            var slow = walker.getPotionEffect(PotionEffectType.SLOWNESS);
            if (!field.active.isEmpty() || slow == null || slow.getDuration() != 100 || walker.getHealth() != hp)
                throw new IllegalStateException("Fil non consommé ou effet incorrect");
            field.active.add(test);
            field.tick(LIFETIME);
            if (!field.active.isEmpty()) throw new IllegalStateException("Fil expiré encore actif");
            field.active.add(test);
            block.setType(org.bukkit.Material.AIR, false);
            field.tick(6);
            if (!field.active.isEmpty()) throw new IllegalStateException("Fil suspendu après disparition de la marche");
            return "marche reconnue, étage et animal ignorés, infecté ralenti 5 s sans perte de PV, usage unique et expiration";
        } finally {
            if (walker != null) {
                plugin.mobs().forget(walker.getUniqueId());
                walker.remove();
            }
            if (animal != null) animal.remove();
            block.setType(org.bukkit.Material.AIR, false);
        }
    }
}
