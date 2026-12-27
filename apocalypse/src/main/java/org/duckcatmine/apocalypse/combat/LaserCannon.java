package org.duckcatmine.apocalypse.combat;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.pointer.Pointer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.mobs.NemesisService;

/** Existing placed blocks and inventory items retain their historical IDs. */
enum LaserCannon {
    HELIOS("Hélios", 16, 15, 0xff2828),
    VIGILE("Vigile", 10, 52, 0xffbf55),
    ORAGE("Orage", 60, 12, 0xff7722),
    AURORE("Aurore", 40, 30, 0xf6ffff),
    PULSAR("Pulsar", 20, 20, 0xb249ff);

    static final int RANGE = 20;
    private static final Pointer<Double> PULSE = Pointer.pointer(Double.class, Key.key("duckcatmine:laser_pulse"));
    final String name;
    final int ticks, shots;
    private final int rgb;

    LaserCannon(String name, int ticks, int shots, int rgb) {
        this.name = name;
        this.ticks = ticks;
        this.shots = shots;
        this.rgb = rgb;
    }

    static LaserCannon of(String id) {
        return switch (id) {
            case "laser_red" -> HELIOS;
            case "sentry_bullet" -> VIGILE;
            case "sentry_rocket" -> ORAGE;
            case ItemRegistry.LASER_TURRET -> AURORE;
            case ItemRegistry.LASER_TURRET_GOLD -> PULSAR;
            default -> null;
        };
    }

    /** Round off the remaining fraction on the last hit. Native health is stored as a float. */
    double damage(double reference, double health) {
        double dose = reference / shots;
        return health <= dose + reference * 1e-5 ? health : dose;
    }

    void fire(DuckCatApocalypse plugin, Location pivot, LivingEntity target, Player owner) {
        boolean boss = NemesisService.NEMESIS.equals(plugin.mobs().archetypeOf(target));
        double max = boss ? target.getAttribute(Attribute.MAX_HEALTH).getValue()
                : plugin.threat().health(plugin.settings().archetype(NemesisService.NEMESIS).health());
        double damage = damage(max, target.getHealth());
        var source = owner == null ? DamageSource.builder(DamageType.GENERIC)
                : DamageSource.builder(DamageType.MOB_ATTACK_NO_AGGRO).withCausingEntity(owner).withDirectEntity(owner);
        var pulse = source.withDamageLocation(pivot).withDamageContext(ctx -> ctx.withStatic(PULSE, damage)).build();
        // Another cannon or a survivor may hit during the same tick. Leave their hurt window intact.
        int ticksLeft = target.getNoDamageTicks();
        double previous = target.getLastDamage();
        try {
            target.setNoDamageTicks(0);
            target.damage(damage, pulse);
        } finally {
            if (target.isValid() && !target.isDead()) {
                target.setNoDamageTicks(ticksLeft);
                target.setLastDamage(previous);
            }
        }
    }

    static boolean isPulse(DamageSource source) { return source.getDamageContext().supports(PULSE); }

    /** Final calibration after the owner's strength. Normal damage events, vetoes and loot remain authoritative. */
    @SuppressWarnings("deprecation")
    static void calibrate(EntityDamageEvent event) {
        var dose = event.getDamageSource().getDamageContext().get(PULSE);
        if (dose.isEmpty()) return;
        event.setDamage(EntityDamageEvent.DamageModifier.BASE, dose.get());
        for (var modifier : EntityDamageEvent.DamageModifier.values()) {
            if (modifier != EntityDamageEvent.DamageModifier.BASE && event.isApplicable(modifier)) event.setDamage(modifier, 0);
        }
    }

    void beam(Location pivot, Location end) {
        var world = pivot.getWorld();
        var direction = end.toVector().subtract(pivot.toVector());
        double distance = direction.length();
        if (distance < .01) return;
        direction.normalize();
        if (this == ORAGE || this == VIGILE) {
            boolean rocket = this == ORAGE;
            double spacing = rocket ? .5 : 1.5;
            var trace = new Particle.DustOptions(Color.fromRGB(rgb), rocket ? 1f : .65f);
            var point = pivot.clone().add(direction.clone().multiply(.8));
            var step = direction.multiply(spacing);
            world.spawnParticle(Particle.FLAME, point, rocket ? 5 : 2, .035, .035, .035, .015);
            for (double d = .8; d < distance; d += spacing) {
                if (rocket) world.spawnParticle(Particle.SMOKE, point, 1, .05, .05, .05, .005);
                world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, trace);
                point.add(step);
            }
            if (rocket) {
                world.playSound(pivot, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, .42f, .6f);
                world.spawnParticle(Particle.EXPLOSION, end, 1);
                world.playSound(end, Sound.ENTITY_GENERIC_EXPLODE, .8f, .9f);
            } else {
                world.playSound(pivot, Sound.ENTITY_GENERIC_EXPLODE, .42f, 1.9f);
                world.spawnParticle(Particle.CRIT, end, 5, .08, .08, .08, .08);
            }
            return;
        }
        var dust = new Particle.DustOptions(Color.fromRGB(rgb), this == HELIOS ? 1.35f : this == PULSAR ? 1.16f : .89f);
        var core = new Particle.DustOptions(Color.fromRGB(0xefd5ff), .65f);
        var point = pivot.clone().add(direction.clone().multiply(.67));
        world.spawnParticle(Particle.ELECTRIC_SPARK, point, 4, .04, .04, .04, .02);
        var step = direction.multiply(.32);
        for (int i = 0; .67 + i * .32 < distance; i++, point.add(step)) {
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
            if (this == PULSAR && i % 3 == 0) world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, core);
        }
        world.spawnParticle(Particle.ELECTRIC_SPARK, end, 6, .12, .12, .12, .06);
        world.playSound(pivot, Sound.BLOCK_BEACON_POWER_SELECT, .53f, this == HELIOS ? .82f : this == PULSAR ? 1.48f : 2f);
        if (this == PULSAR) world.playSound(pivot, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .64f, .72f);
    }
}
