package org.duckcatmine.apocalypse.radar;

import org.duckcatmine.apocalypse.radar.Gps.Icon;
import org.duckcatmine.apocalypse.radar.Gps.Pin;

/** A rotating, two-block dial and a north-up chart share the same world-to-pixel transform. */
final class GpsChart {
    interface Surface { int color(int x, int z); }
    private static final int INK = 0x09161E, WHITE = 0xF5FCFF;
    private final int centre;
    private final double cos, sin, units;
    private final boolean handheld;
    final int[][] pixels;

    GpsChart(int size, double units, float yaw) {
        this.units = units;
        centre = size / 2;
        handheld = size == 128;
        cos = Math.cos(Math.toRadians(yaw));
        sin = Math.sin(Math.toRadians(yaw));
        pixels = new int[size][size];
    }

    int column(double dx, double dz) { return centre + (int) Math.round((-dx * cos - dz * sin) / units); }
    int row(double dx, double dz) { return centre + (int) Math.round((dx * sin - dz * cos) / units); }

    void draw(Gps gps, double x, double z, Surface terrain) {
        for (int v = 0; v < pixels.length; v++) for (int u = 0; u < pixels.length; u++) {
            double right = u - centre, down = v - centre;
            if (!handheld && right * right + down * down > (centre - 1) * (centre - 1)) continue;
            double sx = x + units * (-right * cos + down * sin);
            double sz = z + units * (-right * sin - down * cos);
            int wx = (int) Math.floor(sx), wz = (int) Math.floor(sz);
            int color = terrain.color(wx, wz);
            // At two blocks per pixel an entire one-block stripe can fall between samples.
            // Only widen markings onto a known walkway, never into walls or uncharted chunks.
            if (units == 2 && (color == GpsTerrain.FLOOR || color == GpsTerrain.GRATE)) {
                int nx = wx + (sx - wx < .5 ? -1 : 1), nz = wz + (sz - wz < .5 ? -1 : 1);
                int beside = terrain.color(nx, wz), ahead = terrain.color(wx, nz);
                if (GpsTerrain.stripe(beside)) color = beside;
                else if (GpsTerrain.stripe(ahead)) color = ahead;
                else if (terrain.color(nx, nz) == GpsTerrain.LADDER) color = GpsTerrain.LADDER;
            }
            if (handheld && GpsTerrain.roof(color)) {
                // Bevel silhouettes at the chart resolution, using the cached tile only.
                int step = (int) Math.ceil(units);
                if (!GpsTerrain.roof(terrain.color(wx - step, wz)) || !GpsTerrain.roof(terrain.color(wx, wz - step)))
                    color = 0xAFBBC4;
                else if (!GpsTerrain.roof(terrain.color(wx + step, wz)) || !GpsTerrain.roof(terrain.color(wx, wz + step)))
                    color = INK;
            }
            pixels[v][u] = color;
        }
        if (gps.road() != null) {
            road(gps.road(), x, z);
        } else if (handheld && gps.target() != null) {
            Pin p = gps.target();
            int dx = column(p.dx(), p.dz()) - centre, dy = row(p.dx(), p.dz()) - centre;
            double length = Math.hypot(dx, dy);
            for (double d = 6; d < Math.min(centre - 2, length - 3); d += 4)
                dot(centre + (int) Math.round(dx * d / length), centre + (int) Math.round(dy * d / length), Gps.GUIDE);
        }
        for (Pin pin : gps.pins()) {
            int u = column(pin.dx(), pin.dz()), v = row(pin.dx(), pin.dz());
            boolean personal = pin.icon() == Icon.LIT || pin.icon() == Icon.ALLIE;
            if (handheld && (personal || pin == gps.target()) && (u < 4 || u > 123 || v < 15 || v > 112)) {
                // Place off-map bearings at the actual edge of the usable rectangle, clear of the two text strips.
                boolean guide = pin == gps.target() && !(gps.road() != null && pin.icon() == Icon.LIT);
                int step = guide ? gps.direction(180) : pin.direction(180);
                double angle = step * 2 * Math.PI / RadarMath.STEPS;
                double edge = Math.min(58 / Math.abs(Math.sin(angle)), 47 / Math.abs(Math.cos(angle)));
                RadarMath.draw(step, centre, (int) edge - (pin.icon() == Icon.LIT ? 7 : 0),
                        (a, b) -> dot(a, b, guide ? Gps.GUIDE : pin.icon().color));
                continue;
            }
            if (!handheld && personal) continue; // exterior bearings on the dial
            if (handheld ? u < 3 || u > 124 || v < 14 || v > 113 : Math.hypot(u - centre, v - centre) > centre - 4)
                continue;
            if (pin.icon() == Icon.INFECTE) continue;
            if (handheld || pin == gps.target()) icon(u, v, pin.icon());
            else {
                dot(u - 1, v, INK); dot(u + 1, v, INK); dot(u, v - 1, INK); dot(u, v + 1, INK);
                dot(u, v, pin.icon().color);
            }
        }
        if (handheld) {
            RadarMath.draw(Math.floorMod((int) Math.round((gps.yaw() + 180) * 64 / 360.0), 64), centre, 2,
                    (u, v) -> dot(u, v, WHITE));
            dot(centre, centre, WHITE);
        }
        // Both views use opaque map cells. Paint every outline before filling the 3×3 centres
        // so a nearby contact cannot erase its neighbour with the dark rim.
        for (int radius = 2; radius >= 1; radius--) for (Pin pin : gps.pins()) {
            if (pin.icon() != Icon.INFECTE) continue;
            int u = column(pin.dx(), pin.dz()), v = row(pin.dx(), pin.dz());
            if (handheld ? u < 2 || u > 125 || v < 13 || v > 114
                    : Math.hypot(u - centre, v - centre) > centre - 2) continue;
            for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++)
                if (Math.abs(dx) + Math.abs(dy) <= 3)
                    dot(u + dx, v + dy, radius == 2 ? INK : Icon.INFECTE.color);
        }
    }

    /** A single thin line behind every icon. Uncharted terrain and the outside of the dial stay blank. */
    private void road(RoadGuide.Leg leg, double x, double z) {
        var points = leg.points();
        int u = 0, v = 0;
        // Even the widest map shows less than 185 m from its centre to a corner.
        for (int i = leg.first(); i < points.size() && i <= leg.first() + 96; i++) {
            var point = points.get(i);
            double dx = point.x() + .5 - x, dz = point.z() + .5 - z;
            int a = column(dx, dz), b = row(dx, dz);
            if (i > leg.first() && (u != a || v != b)) {
                int span = Math.max(Math.abs(a - u), Math.abs(b - v));
                for (int k = 0; k <= span; k++) {
                    int px = u + (int) Math.round((a - u) * (double) k / span);
                    int py = v + (int) Math.round((b - v) * (double) k / span);
                    if (px < 0 || px >= pixels.length || py < 0 || py >= pixels.length) continue;
                    if (pixels[py][px] == GpsTerrain.UNKNOWN || pixels[py][px] == 0) continue;
                    if (!handheld && Math.hypot(px - centre, py - centre) > centre - 2) continue;
                    dot(px, py, Gps.GUIDE);
                }
            }
            u = a;
            v = b;
        }
    }

    void icon(int u, int v, Icon icon) {
        for (int y = -3; y <= 3; y++) for (int x = -3; x <= 3; x++)
            if (Math.abs(x) + Math.abs(y) < 6) dot(u + x, v + y, INK);
        for (int y = 0; y < 5; y++) for (int x = 0; x < 5; x++)
            if ((icon.rows[y] & (16 >> x)) != 0) dot(u + x - 2, v + y - 2, icon.color);
    }

    private void dot(int x, int y, int color) {
        if (x >= 0 && x < pixels.length && y >= 0 && y < pixels.length) pixels[y][x] = color;
    }
}
