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
import org.bukkit.util.Vector;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.perception.Awareness;

/** Private GPS in a transparent boss bar with the pack and a directional text strip without it. */
public final class HudRadarService {
    static final int DIAMETER = 57, RADIUS = DIAMETER / 2, ROWS = DetectionGauge.TOP + DetectionGauge.HEIGHT;
    static final int RED = Gps.Icon.INFECTE.color, WHITE = 0xFFFFFF, RIM = 0x497783;
    static final char ARROW = 0xE500, NORTH = 0xE540, DOT = 0xE600;
    static final int RING_X = -10, RING_ADVANCE = 79;
    static final char STATUS_DIGITS = 0xE420, SECONDS = 0xE42D;
    public static final Key FONT = Key.key("duckcatmine", "radar");
    /** Leave the full dial visible even at the minimum 320 GUI pixels. */
    static final int OFFSET = 64;
    private static final int[] OFFSETS = {0, 8, -8, 16, -16, 24, -24};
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
                scan.observe(kind, horde, squared, plugin.sightings().visible(observer, mob, eye, direction));
        }
        return scan.nearest();
    }

    // ------------------------------------------------------------------ rendering

    public Component directions(Player player) {
        if (!plugin.sessions().canAssist(player)) return Component.text("GPS indisponible.", NamedTextColor.GRAY);
        return DetectionGauge.text(plugin.mobs().awareness(player)).append(Component.text("  ")).append(plugin.radar().read(player).text(false));
    }

    /** Four updates per second. Only personally observed contacts enter the dial. */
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
            Gps gps = plugin.radar().read(player);
            boolean beat = heartbeat(player, now);
            long camouflage = Math.ceilDiv(plugin.camouflage().remaining(player), 1000L);
            boolean pack = plugin.horrorModels().ready(player.getUniqueId());
            Awareness detection = plugin.mobs().awareness(player);
            Component title = pack ? dial(gps, beat, camouflage, plugin.radar().chart(player, gps, false), detection)
                    : fallback(gps, beat, camouflage, detection);
            // The pack's pink background is transparent. Its native progress must remain empty.
            BossBar.Color color = pack ? BossBar.Color.PINK : DetectionGauge.bar(detection);
            float progress = pack ? 0f : (float) detection.fraction();
            BossBar bar = bars.get(player.getUniqueId());
            if (bar == null) {
                bar = BossBar.bossBar(title, progress, color, BossBar.Overlay.PROGRESS);
                bars.put(player.getUniqueId(), bar);
                player.showBossBar(bar);
            } else {
                bar.progress(progress);
                bar.color(color);
                bar.name(title);
            }
        }
    }

    static Component fallback(Gps gps, boolean beat, long camouflage, Awareness detection) {
        Component title = DetectionGauge.text(detection).append(Component.text("  ")).append(gps.text(true));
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

    /** Pack glyphs already point along the correct bearing. Slide overlapping glyphs outward, never rotate them. */
    private record RingMark(int x, int y) {}

    private static void bearing(List<Mark> marks, List<RingMark> ring, int step, boolean north, int color) {
        if (step == RadarMath.HERE) return;
        // Match resource-pack/build.py. The font fixes the vertical position but accepts horizontal spacing.
        double angle = 2 * Math.PI * step / RadarMath.STEPS;
        double radius = north ? 33 : 34.5;
        int x = (int) Math.round(radius * Math.sin(angle)), y = (int) Math.round(-radius * Math.cos(angle));
        // The 24 px reserve fits north, guidance, bed and a group even at the right edge of a 320 px GUI.
        for (int offset : OFFSETS) {
            int next = x + offset;
            if (Math.abs(next) < Math.abs(x)) continue;
            if (ring.stream().anyMatch(m -> Math.abs(m.x - next) < 8 && Math.abs(m.y - y) < 8)) continue;
            ring.add(new RingMark(next, y));
            marks.add(new Mark(RING_X + offset, (char) ((north ? NORTH : ARROW) + step), RING_ADVANCE, color));
            return;
        }
        // At saturation the same sector already contains a blue arrow. Keep the bed and guide legible.
    }

    private static Mark dot(int x, int y, int color) {
        return new Mark(x - 1, (char) (DOT + y + 2), 4, color);
    }

    static Component dial(Gps gps, boolean beat, long camouflage, GpsChart chart, Awareness detection) {
        Integer[][] pixels = new Integer[ROWS][];
        for (int y = 0; y < ROWS; y++) {
            pixels[y] = DIAL[y].clone();
            if (chart != null && y < DIAMETER) for (int x = 0; x < DIAMETER; x++)
                if (chart.pixels[y][x] != 0 && Integer.valueOf(0x0C1C24).equals(pixels[y][x]))
                    pixels[y][x] = chart.pixels[y][x];
        }
        List<Mark> marks = new ArrayList<>();
        List<RingMark> ring = new ArrayList<>();
        bearing(marks, ring, RadarMath.bearing(0, -1, gps.yaw()), true, WHITE);
        if (gps.bed() != null) bearing(marks, ring, gps.bed(), false, Gps.ORANGE);
        if (gps.target() != null) {
            if (gps.target().icon() != Gps.Icon.LIT)
                bearing(marks, ring, gps.target().direction(gps.yaw()), false, Gps.GUIDE);
            String distance = Long.toString(gps.target().metres());
            int start = RADIUS - (distance.length() + 1) * 2;
            for (char digit : distance.toCharArray()) {
                marks.add(new Mark(start, (char) (0xE400 + digit - '0'), 4, Gps.GUIDE));
                start += 4;
            }
            marks.add(new Mark(start, (char) 0xE40B, 4, Gps.GUIDE));
        }
        long bearings = 0;
        boolean together = false;
        for (Gps.Contact contact : gps.players()) {
            int step = contact.direction();
            if (step == RadarMath.HERE) {
                together = true;
            } else if ((bearings & (1L << step)) == 0) {
                bearings |= 1L << step;
                bearing(marks, ring, step, false, Gps.BLUE);
            }
        }
        boolean atBed = gps.bed() != null && gps.bed() == RadarMath.HERE;
        marks.add(dot(RADIUS, RADIUS, together ? Gps.BLUE : atBed ? Gps.ORANGE : WHITE));
        // Paint contacts last, even if an infected is standing on the viewer or a landmark.
        if (chart != null) for (Gps.Pin pin : gps.pins()) {
            if (pin.icon() != Gps.Icon.INFECTE) continue;
            int x = chart.column(pin.dx(), pin.dz()), y = chart.row(pin.dx(), pin.dz());
            if (Math.hypot(x - RADIUS, y - RADIUS) <= RADIUS - 2) marks.add(dot(x, y, RED));
        }
        DetectionGauge.paint(pixels, detection);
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
        int top = DetectionGauge.TOP - 6;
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
