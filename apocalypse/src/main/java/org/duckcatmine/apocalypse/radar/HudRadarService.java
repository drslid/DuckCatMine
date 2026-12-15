package org.duckcatmine.apocalypse.radar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Cow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.Appearance;

/** Private GPS in a transparent boss bar with the pack and a directional text strip without it. */
public final class HudRadarService {
    static final int DIAMETER = 57, RADIUS = DIAMETER / 2, ROWS = DIAMETER;
    static final int RED = 0xFF3B30, WHITE = 0xFFFFFF, RIM = 0x497783;
    static final char ARROW = 0xE500, SELF = 0xE6F0;
    static final int RING_X = -10, RING_ADVANCE = 79;
    static final char STATUS_DIGITS = 0xE420, SECONDS = 0xE42D;
    public static final Key FONT = Key.key("duckcatmine", "radar");
    /** Leave the full dial visible even at the minimum 320 GUI pixels. */
    static final int OFFSET = 90;
    private static final Integer[][] DIAL = background();
    /** One sharp glyph at a horizontal offset from the map's left edge; the vertical place is baked into the glyph. */
    record Mark(int x, char glyph, int advance, int color) {}
    private final DuckCatApocalypse plugin;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Heartbeat pulse = new Heartbeat();

    public HudRadarService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ text layout (font characters)

    public static char row(int r) { return (char) (0xE200 + r); }

    public static String space(int pixels) {
        StringBuilder out = new StringBuilder();
        int left = Math.abs(pixels);
        for (int bit = 7; bit >= 0; bit--) while (left >= (1 << bit)) { out.append((char) ((pixels < 0 ? 0xE300 : 0xE310) + bit)); left -= 1 << bit; }
        return out.toString();
    }

    /**
     * One component: each pixel is a 1 px glyph followed by a 1 px step back, so pixels touch; rows are stacked by the
     * font's per-row ascent and each row returns to the left edge, like every mark and text line. The whole title nets
     * to a constant width.
     */
    static Component compose(Integer[][] pixels, List<Mark> marks, long camouflage) {
        TextComponent.Builder root = Component.text().font(FONT).shadowColor(ShadowColor.none());
        root.append(Component.text(space(2 * OFFSET)));
        for (int r = 0; r < pixels.length; r++) {
            Integer[] line = pixels[r];
            int cursor = 0, c = 0;
            String glyph = row(r) + space(-1);
            while (c < line.length) {
                int start = c;
                Integer color = line[c];
                while (c < line.length && java.util.Objects.equals(line[c], color)) c++;
                if (color == null) continue;
                if (start > cursor) root.append(Component.text(space(start - cursor)));
                root.append(Component.text(glyph.repeat(c - start), TextColor.color(color)));
                cursor = c;
            }
            if (cursor > 0) root.append(Component.text(space(-cursor)));
        }
        for (Mark mark : marks) {
            if (mark.x() != 0) root.append(Component.text(space(mark.x())));
            root.append(Component.text(String.valueOf(mark.glyph()), TextColor.color(mark.color())));
            root.append(Component.text(space(-(mark.x() + mark.advance()))));
        }
        if (camouflage > 0) {
            // The pack's small digits and seconds suffix each advance four pixels.
            String seconds = Long.toString(camouflage);
            StringBuilder timer = new StringBuilder();
            for (char digit : seconds.toCharArray()) timer.append((char) (STATUS_DIGITS + digit - '0'));
            timer.append(SECONDS);
            int width = timer.length() * 4, start = (DIAMETER - width) / 2;
            root.append(Component.text(space(start)));
            root.append(Component.text(timer.toString(), TextColor.color(0x8FD19E)));
            root.append(Component.text(space(-(start + width))));
        }
        return root.build();
    }

    // ------------------------------------------------------------------ private heartbeat

    boolean heartbeat(Player player, long now) {
        if (!plugin.threat().exposed(player)) return false;
        double squared = hiddenDistanceSquared(player);
        if (!pulse.beat(player.getUniqueId(), squared, now)) return false;
        float pitch = 1.1f - .25f * (float) Math.sqrt(squared) / Heartbeat.RANGE;
        player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.PLAYERS, .35f, pitch);
        return true;
    }

    /** Only the private heartbeat checks the actual nearby bodies, in a strict 3D radius. */
    double hiddenDistanceSquared(LivingEntity observer) {
        var scan = new Heartbeat.Scan();
        Location at = observer.getLocation(), eye = observer.getEyeLocation();
        Vector direction = eye.getDirection();
        for (Mob mob : at.getWorld().getNearbyEntitiesByType(Mob.class, at, Heartbeat.RANGE)) {
            if (!mob.isValid() || mob.isDead() || !plugin.mobs().tracks(mob)) continue;
            double squared = at.distanceSquared(mob.getLocation());
            if (squared >= Heartbeat.LIMIT || plugin.bags().isCarrier(mob)) continue;
            String horde = plugin.director().hordeOf(mob);
            String kind = plugin.mobs().archetypeOf(mob);
            if (scan.needed(kind, horde))
                scan.observe(kind, horde, squared, visible(observer, mob, eye, direction));
        }
        return scan.nearest();
    }

    private boolean visible(LivingEntity observer, Mob mob, Location eye, Vector direction) {
        // A rig hides its vanilla body, while its display entities remain visible to the player.
        if (observer instanceof Player player && !player.canSee(mob)
                || mob.hasPotionEffect(PotionEffectType.INVISIBILITY)
                || mob.isInvisible() && !plugin.horrorModels().active(mob)
                || plugin.throwables().obscured(observer, mob)) return false;
        return clear(eye, direction, mob.getEyeLocation())
                || clear(eye, direction, mob.getLocation().add(0, mob.getHeight() * .5, 0));
    }

    private static boolean clear(Location eye, Vector direction, Location point) {
        Vector delta = point.toVector().subtract(eye.toVector());
        if (!Heartbeat.inView(direction, delta)) return false;
        if (delta.lengthSquared() < .0001) return true;
        World world = eye.getWorld();
        // Endpoints are loaded. At less than 15 blocks the ray can only cross these two other chunks.
        int x = eye.getBlockX() >> 4, z = eye.getBlockZ() >> 4;
        int tx = point.getBlockX() >> 4, tz = point.getBlockZ() >> 4;
        if (x != tx && z != tz && (!world.isChunkLoaded(x, tz) || !world.isChunkLoaded(tx, z))) return false;
        double distance = delta.length();
        return world.rayTraceBlocks(eye, delta.normalize(), distance, FluidCollisionMode.NEVER, true, block -> {
            String material = block.getType().name();
            return !material.endsWith("GLASS") && !material.endsWith("GLASS_PANE");
        }) == null;
    }

    // ------------------------------------------------------------------ rendering

    public Component directions(Player player) {
        if (!plugin.sessions().canAssist(player)) return Component.text("GPS indisponible.", NamedTextColor.GRAY);
        return Gps.read(plugin, player).text(false);
    }

    /** Four updates per second. No terrain, loot, infected positions or supply-drop snapshots enter the GPS. */
    public void tick() {
        World world = plugin.scenario().world();
        if (world == null || !plugin.scenario().isEnabled() || !plugin.clock().running()) {
            stop();
            return;
        }
        bars.entrySet().removeIf(entry -> {
            Player p = plugin.getServer().getPlayer(entry.getKey());
            if (p != null && plugin.sessions().canAssist(p)) return false;
            if (p != null) p.hideBossBar(entry.getValue());
            return true;
        });
        long now = plugin.clock().now();
        pulse.expire(now);
        for (Player player : world.getPlayers()) {
            if (!plugin.sessions().canAssist(player)) continue;
            Gps gps = Gps.read(plugin, player);
            boolean beat = heartbeat(player, now);
            long camouflage = Math.ceilDiv(plugin.camouflage().remaining(player), 1000L);
            boolean pack = plugin.horrorModels().ready(player.getUniqueId());
            Component title = pack ? dial(gps, beat, camouflage) : fallback(gps, beat, camouflage);
            BossBar.Color color = pack ? BossBar.Color.PINK : BossBar.Color.BLUE;
            BossBar bar = bars.get(player.getUniqueId());
            if (bar == null) {
                bar = BossBar.bossBar(title, 0f, color, BossBar.Overlay.PROGRESS);
                bars.put(player.getUniqueId(), bar);
                player.showBossBar(bar);
            } else {
                bar.color(color);
                bar.name(title);
            }
        }
    }

    static Component fallback(Gps gps, boolean beat, long camouflage) {
        Component title = gps.text(true);
        if (camouflage > 0) title = title.append(Component.text("  " + camouflage + " s", NamedTextColor.AQUA));
        if (beat) title = Component.text("♥  ", NamedTextColor.RED).append(title);
        return title;
    }

    private static Integer[][] background() {
        Integer[][] pixels = new Integer[ROWS][DIAMETER];
        for (int y = 0; y < DIAMETER; y++) for (int x = 0; x < DIAMETER; x++) {
            int dx = x - RADIUS, dy = y - RADIUS;
            int d2 = dx * dx + dy * dy;
            if (d2 > RADIUS * RADIUS + RADIUS) continue;
            boolean rim = d2 > (RADIUS - 1) * (RADIUS - 1);
            boolean tick = (dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy)) && d2 > 24 * 24;
            pixels[y][x] = tick ? 0x92BFCA : rim ? RIM : 0x0C1C24;
        }
        return pixels;
    }

    /** Separate rings ensure a survivor in the direction of the bed never hides its marker. */
    static Component dial(Gps gps, boolean beat, long camouflage) {
        Integer[][] pixels = new Integer[ROWS][];
        for (int y = 0; y < ROWS; y++) pixels[y] = DIAL[y].clone();
        if (gps.bed() != null)
            RadarMath.draw(gps.bed(), RADIUS, 18, (x, y) -> pixels[y][x] = Gps.ORANGE);
        List<Mark> marks = new ArrayList<>();
        long bearings = 0;
        boolean together = false;
        for (Gps.Contact contact : gps.players()) {
            int step = contact.direction();
            if (step == RadarMath.HERE) {
                together = true;
            } else if ((bearings & (1L << step)) == 0) {
                bearings |= 1L << step;
                marks.add(new Mark(RING_X, (char) (ARROW + step), RING_ADVANCE, Gps.BLUE));
            }
        }
        marks.add(new Mark(RADIUS - 4, SELF, 10, together ? Gps.BLUE : WHITE));
        if (beat) paintBeat(pixels);
        return compose(pixels, marks, camouflage);
    }

    /** Pulse the bezel. The heart has no directional meaning. */
    static void paintBeat(Integer[][] pixels) {
        for (int y = RADIUS - 8; y <= RADIUS + 8; y++) {
            for (int x = 0; x < 3; x++) {
                if (Integer.valueOf(RIM).equals(pixels[y][x])) pixels[y][x] = RED;
                if (Integer.valueOf(RIM).equals(pixels[y][DIAMETER - 1 - x])) pixels[y][DIAMETER - 1 - x] = RED;
            }
        }
        int top = DIAMETER - 6;
        pixels[top][2] = pixels[top][4] = RED;
        for (int x = 1; x <= 5; x++) pixels[top + 1][x] = RED;
        for (int x = 2; x <= 4; x++) pixels[top + 2][x] = RED;
        pixels[top + 3][3] = RED;
    }

    /** A disposable observer uses the same eye rays as a survivor, without a real player or client pack. */
    public String heartbeatTest(Location base) {
        World world = base.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test du cœur réservé à une ville vide");
        Location at = base.getBlock().getLocation().add(.5, 0, .5);
        int sign = Math.floorMod(at.getBlockX(), 16) < 8 ? 1 : -1;
        List<Block> wall = new ArrayList<>();
        for (int dy = 0; dy < 3; dy++) {
            Block block = at.getBlock().getRelative(3 * sign, dy, 0);
            if (block.getType() != Material.AIR) throw new IllegalStateException("Zone de test occupée");
            wall.add(block);
        }
        Cow observer = world.spawn(at, Cow.class, cow -> {
            cow.setAdult();
            cow.setAI(false);
            cow.setPersistent(false);
        });
        Mob stalker = null;
        try {
            stalker = plugin.mobs().spawn("stalker", Appearance.CITIZEN, at.clone().add(7 * sign, 0, 0));
            observer.setRotation(90 * sign, 0);
            if (stalker == null || hiddenDistanceSquared(observer) != 49)
                throw new IllegalStateException("Traqueur dans le dos ignoré");
            observer.setRotation(-90 * sign, 0);
            if (hiddenDistanceSquared(observer) != Heartbeat.LIMIT)
                throw new IllegalStateException("Alerte face au Traqueur visible");
            wall.forEach(b -> b.setType(Material.STONE, false));
            if (hiddenDistanceSquared(observer) != 49)
                throw new IllegalStateException("Mur traversé par le regard");
            wall.forEach(b -> b.setType(Material.GLASS, false));
            if (hiddenDistanceSquared(observer) != Heartbeat.LIMIT)
                throw new IllegalStateException("Vitre traitée comme un mur");
            stalker.setInvisible(true);
            if (hiddenDistanceSquared(observer) != 49)
                throw new IllegalStateException("Traqueur invisible ignoré");
            return "Traqueur dans le dos, masqué et invisible détecté, face visible et vitre sans alerte";
        } finally {
            if (stalker != null) {
                plugin.mobs().forget(stalker.getUniqueId());
                stalker.remove();
            }
            observer.remove();
            wall.forEach(b -> b.setType(Material.AIR, false));
        }
    }

    public void stop() {
        pulse.clear();
        for (var entry : bars.entrySet()) {
            Player p = plugin.getServer().getPlayer(entry.getKey());
            if (p != null) p.hideBossBar(entry.getValue());
        }
        bars.clear();
    }
}
