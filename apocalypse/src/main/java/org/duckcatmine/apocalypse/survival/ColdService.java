package org.duckcatmine.apocalypse.survival;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.perception.PersonalNoise;
import org.duckcatmine.apocalypse.survival.ColdFront.Phase;

/** A personal snow squall. No global weather, potion effects or block changes. */
public final class ColdService implements Listener {
    public record Forecast(String phase, long secondsLeft, boolean automatic, boolean nativeFrostbite,
                           int durationMinutes, boolean paused) {}
    public record Conditions(int exposure, String protection) {}

    private static final class Gauge {
        final ColdFront.Exposure cold = new ColdFront.Exposure();
        final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.BLUE, BossBar.Overlay.NOTCHED_10);
        String shelter = "";
        Phase shown;
        final java.util.Set<Location> snow = new HashSet<>();
    }

    private final DuckCatApocalypse plugin;
    private final ColdFront front = new ColdFront();
    private final Map<UUID, Gauge> gauges = new HashMap<>();
    private int epoch = -1;
    private long last = -1;
    private boolean occupied;

    public ColdService(DuckCatApocalypse plugin) { this.plugin = plugin; }

    private ApocalypseConfig.Survival settings() { return plugin.settings().play().survival(); }

    public boolean busy() { return front.phase() != Phase.IDLE && epoch == plugin.scenario().epoch(); }

    public boolean active() {
        return plugin.scenario().isEnabled() && plugin.clock().running() && front.phase() == Phase.ACTIVE
                && epoch == plugin.scenario().epoch();
    }

    private boolean eligible(Player player) {
        return plugin.sessions().isSurvivor(player) && player.getGameMode() == GameMode.SURVIVAL
                && !player.isDead() && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player);
    }

    public Forecast forecast() {
        var rules = settings();
        return new Forecast(front.phase().name().toLowerCase(Locale.ROOT),
                front.secondsLeft(rules.coldAuto(), rules.coldIntervalMinutes() * 60_000L),
                rules.coldAuto(), plugin.mobs().frostbiteAvailable(), rules.coldDurationMinutes(),
                !plugin.clock().running() || plugin.threat().busy() || front.waiting(rules.coldAuto(), occupied));
    }

    public Conditions conditions(Player player) {
        Gauge gauge = gauges.get(player.getUniqueId());
        return active() && gauge != null ? new Conditions(gauge.cold.percent(), gauge.shelter) : null;
    }

    public String summary() {
        var f = forecast();
        String timer = Durations.clock(f.secondsLeft() * 1000) + (f.paused() ? " (en pause)" : "");
        return switch (front.phase()) {
            case IDLE -> f.automatic() ? "Prochaine alerte au froid dans " + timer : "Alertes au froid en mode manuel";
            case WARNING -> "Vague de froid dans " + timer;
            case ACTIVE -> "Vague de froid · encore " + timer;
        };
    }

    /** Null on success. The server independently checks requests made from an outdated panel. */
    public String control(String action) {
        syncWorld();
        if (action.equals("stop")) {
            if (front.phase() == Phase.IDLE) return "Aucune vague de froid en cours.";
            finish("Fin de l’alerte au froid.");
        } else if (action.equals("start")) {
            if (plugin.threat().busy()) return "Termine d’abord l’événement atmosphérique en cours.";
            if (!plugin.scenario().isEnabled() || !plugin.clock().running() || plugin.scenario().world() == null)
                return "Ouvre Ground Zero avant de lancer une vague de froid.";
            if (!front.start(settings().coldDurationMinutes() * 60_000L, true)) return "Une vague de froid est déjà annoncée.";
            plugin.events().add("cold", summary());
        } else return "Utilise /apoc admin froid start ou stop.";
        last = plugin.clock().now();
        return null;
    }

    private void syncWorld() {
        if (epoch == plugin.scenario().epoch()) return;
        clear();
        front.reset();
        occupied = false;
        last = plugin.clock().now();
        epoch = plugin.scenario().epoch();
    }

    /** Once per second. Samples only players who are actually playing this scenario. */
    public void tick() {
        syncWorld();
        long now = plugin.clock().now(), delta = now - last;
        last = now;
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            clear();
            occupied = false;
            return;
        }
        var crew = world.getPlayers().stream().filter(this::eligible).toList();
        occupied = !crew.isEmpty();
        if (plugin.threat().busy()) return;
        var rules = settings();
        Phase before = front.phase();
        front.advance(delta, occupied, rules.coldAuto(), rules.coldIntervalMinutes() * 60_000L,
                rules.coldDurationMinutes() * 60_000L);
        if (front.phase() == Phase.IDLE) {
            if (before != Phase.IDLE) finish("Le vent retombe. Fin de la vague de froid.");
            return;
        }
        if (before != front.phase()) plugin.events().add("cold", summary());
        var missing = new HashSet<>(gauges.keySet());
        String clock = Durations.clock(forecast().secondsLeft() * 1000);
        for (Player player : crew) {
            missing.remove(player.getUniqueId());
            Gauge gauge = gauges.computeIfAbsent(player.getUniqueId(), id -> new Gauge());
            update(player, gauge, now, clock);
            if (active()) snowfall(player,gauge,now);
        }
        missing.forEach(this::detach);
    }

    /** Cosmetic drifting snow on loaded outdoor terrain only. Never replace loot or player builds. */
    private static void snowfall(Player player, Gauge gauge, long now) {
        Location centre=player.getLocation();
        World w=centre.getWorld();
        gauge.snow.removeIf(pos -> {
            if (pos.getWorld()!=w || !pos.isChunkLoaded()) return true;
            if (pos.distanceSquared(centre)<24*24 && pos.getBlock().getType().isAir()) return false;
            player.sendBlockChange(pos,pos.getBlock().getBlockData());
            return true;
        });
        if (gauge.snow.size()>=900) return;
        var rng=new java.util.Random(now/1000 ^ player.getUniqueId().getLeastSignificantBits());
        var layer=Material.SNOW.createBlockData();
        for (int i=0;i<90;i++) {
            int x=centre.getBlockX()+rng.nextInt(35)-17,z=centre.getBlockZ()+rng.nextInt(35)-17;
            if (!w.isChunkLoaded(x>>4,z>>4)) continue;
            var floor=w.getHighestBlockAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (Math.abs(floor.getY()-centre.getY())>9 || !switch(floor.getType()) {
                case GRASS_BLOCK,DIRT,COARSE_DIRT,STONE,GRAVEL,PODZOL,MOSS_BLOCK,GRAY_CONCRETE,
                     CRACKED_DEEPSLATE_TILES,SMOOTH_STONE,ANDESITE,RED_SAND,SAND -> true;
                default -> false;
            }) continue;
            var pos=floor.getLocation().add(0,1,0);
            if (pos.getBlock().getType().isAir() && gauge.snow.add(pos)) player.sendBlockChange(pos,layer);
        }
    }

    private void update(Player player, Gauge gauge, long now, String clock) {
        boolean warning = front.phase() == Phase.WARNING;
        if (gauge.shown != front.phase()) {
            if (gauge.shown == null) player.showBossBar(gauge.bar);
            gauge.shown = front.phase();
            player.playSound(player.getLocation(), Sound.BLOCK_GLASS_HIT, SoundCategory.AMBIENT, .55f, .55f);
            Text.info(player, warning
                    ? "Radio · Le froid arrive. Cherche un toit, un feu de camp allumé ou une pièce d’armure en cuir."
                    : "Vague de froid · À 100 % de froid, tes dents claquent et les infectés t’entendent.");
        }
        if (warning) {
            gauge.bar.progress(Math.min(1, forecast().secondsLeft() / 30f)).name(Component.text("❄ Vague de froid dans " + clock + " · À couvert !"));
            return;
        }
        Location at = player.getLocation();
        gauge.shelter = shelter(player, at);
        boolean safe = !gauge.shelter.isEmpty();
        if (gauge.cold.sample(now, safe)) {
            player.playSound(at, Sound.BLOCK_POWDER_SNOW_STEP, SoundCategory.PLAYERS, .85f, .6f);
            player.playSound(at, Sound.BLOCK_GLASS_HIT, SoundCategory.PLAYERS, .35f, 1.9f);
            plugin.noise().emit(at, 16, player, PersonalNoise.Kind.COLD);
        }
        int percent = gauge.cold.percent();
        String hint = safe ? gauge.shelter : percent == 100 ? "Dents qui claquent !" : "À découvert";
        gauge.bar.progress(percent / 100f).color(safe ? BossBar.Color.GREEN : percent < 75 ? BossBar.Color.BLUE : BossBar.Color.RED)
                .name(Component.text("❄ " + clock + " · Froid " + percent + " % · " + hint,
                        safe ? NamedTextColor.GREEN : percent < 75 ? NamedTextColor.AQUA : NamedTextColor.RED));
        if (!safe) {
            player.spawnParticle(Particle.SNOWFLAKE, at.clone().add(0, 2.4, 0), 26, 2.6, 1.4, 2.6, .025);
            if (now / 1000 % 6 == 0) player.playSound(at, plugin.mobs().frostbiteAvailable() ? "minecraft:block.ice.ambient" : "minecraft:block.powder_snow.step",
                    SoundCategory.AMBIENT, .45f, .6f);
        }
    }

    private String shelter(Player player, Location at) {
        if (plugin.protection().isProtected(player)) return "Protection de départ";
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor != null && armor.getType().name().startsWith("LEATHER_")) return "Cuir";
        }
        if (player.getFireTicks() > 0) return "Chaleur";
        World world = at.getWorld();
        int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
        if (world.getHighestBlockYAt(x, z, HeightMap.OCEAN_FLOOR) > y + 1) return "Sous un toit";
        return nearFire(world, x, y, z) ? "Feu de camp" : "";
    }

    static boolean nearFire(World world, int x, int y, int z) {
        // Bounded sphere, never ask Paper for blocks in an unloaded neighbouring chunk.
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int horizontal = dx * dx + dz * dz;
            if (horizontal > 9 || !world.isChunkLoaded((x + dx) >> 4, (z + dz) >> 4)) continue;
            for (int dy = -3; dy <= 3; dy++) {
                if (horizontal + dy * dy > 9 || y + dy < world.getMinHeight() || y + dy >= world.getMaxHeight()) continue;
                var block = world.getBlockAt(x + dx, y + dy, z + dz);
                if (block.getType() == Material.CAMPFIRE && block.getBlockData() instanceof Campfire fire && fire.isLit()) return true;
            }
        }
        return false;
    }

    public static String selfTest(Location street) {
        var world = street.getWorld();
        int x = street.getBlockX(), y = world.getMaxHeight() - 10, z = street.getBlockZ();
        var block = world.getBlockAt(x, y, z);
        if (block.getType() != Material.AIR || nearFire(world, x, y, z)) throw new IllegalStateException("Espace occupé");
        try {
            Campfire fire = (Campfire) Material.CAMPFIRE.createBlockData();
            fire.setLit(false);
            block.setBlockData(fire, false);
            if (nearFire(world, x, y, z)) throw new IllegalStateException("Feu éteint");
            fire.setLit(true);
            block.setBlockData(fire, false);
            if (!nearFire(world, x, y + 3, z) || nearFire(world, x, y + 4, z)) throw new IllegalStateException("Portée du feu");
            if (!org.bukkit.Tag.DAMPENS_VIBRATIONS.isTagged(Material.RED_WOOL_STAIRS)
                    || !org.bukkit.Tag.DAMPENS_VIBRATIONS.isTagged(Material.WHITE_WOOL_SLAB))
                throw new IllegalStateException("Escaliers ou dalles de laine absents du registre");
            return "feu allumé à trois blocs, marches et dalles silencieuses";
        } finally {
            block.setType(Material.AIR, false);
        }
    }

    private void finish(String message) {
        front.reset();
        for (UUID id : gauges.keySet()) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null && eligible(player)) Text.info(player, message);
        }
        clear();
        plugin.events().add("cold", message);
    }

    private void detach(UUID id) {
        Gauge removed = gauges.remove(id);
        Player player = plugin.getServer().getPlayer(id);
        if (removed != null && player != null) {
            player.hideBossBar(removed.bar);
            for (var pos:removed.snow)
                if (pos.getWorld()==player.getWorld() && pos.isChunkLoaded())
                    player.sendBlockChange(pos,pos.getBlock().getBlockData());
        }
    }

    public void clear() { new HashSet<>(gauges.keySet()).forEach(this::detach); }
    @EventHandler public void quit(PlayerQuitEvent event) { detach(event.getPlayer().getUniqueId()); }
    @EventHandler public void leave(PlayerChangedWorldEvent event) { detach(event.getPlayer().getUniqueId()); }
    @EventHandler public void death(PlayerDeathEvent event) { detach(event.getEntity().getUniqueId()); }
}
