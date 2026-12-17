package org.duckcatmine.apocalypse.scenario.city;

import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Classify the player's feet, independently of the wider plots and the narrower ambush areas. */
public enum EclipseRoom {
    INSIDE, OUTSIDE, UNMAPPED;

    public static EclipseRoom at(CityLayout city, int x, int y, int z) {
        EclipseRoom result = UNMAPPED;
        for (var p : city.placementsAt(x, z)) {
            var room = at(p, x, y, z, HomeRepairs.porch(p) ? StructureLibrary.garage(p.seed()) : null);
            if (room == INSIDE) return room;
            if (room == OUTSIDE) result = OUTSIDE;
        }
        return result;
    }

    static EclipseRoom at(Placement p, int x, int y, int z, StructureLibrary.Garage garage) {
        int h = y - p.floorY();
        if (h < -4) return UNMAPPED;
        var face = BuildingPower.envelope(p);
        if (face.height() == 0) return UNMAPPED;
        // The entire wall course, including open doorways, still faces the street.
        int u = switch (p.front()) {
            case EAST -> z - p.minZ();
            case SOUTH -> p.maxX() - x;
            case WEST -> p.maxZ() - z;
            default -> x - p.minX();
        };
        int v = switch (p.front()) {
            case EAST -> p.maxX() - x;
            case SOUTH -> p.maxZ() - z;
            case WEST -> x - p.minX();
            default -> z - p.minZ();
        };
        if (u <= face.left() || u >= face.right() || v >= face.back()) return OUTSIDE;
        if (HomeRepairs.porch(p)) {
            if (garage == null) return UNMAPPED;
            if (garage.mirrored()) u = p.width() - 1 - u;
            // The ladder ends in a recessed landing, one block past the main wall.
            if (h >= 10) {
                if (h > 12) return OUTSIDE;
                if (u == 9 && v == 10) return INSIDE;
                if (u >= 9) return OUTSIDE;
                // The two dormers of the mansard project one block. The glazed villa is set back two.
                if (!garage.mirrored() && garage.front() == 1 && (u == 3 || u == 7) && v == 2 && h >= 11) return INSIDE;
                int front = garage.mirrored() && garage.front() == 4 ? 4 : 2;
                return v > front ? INSIDE : OUTSIDE;
            }
            if (h <= 0 || u < 9) return v > face.front() ? INSIDE : OUTSIDE;
            // The garage projects towards the pavement on the L houses. The T houses have
            // a set-back upper room and a balcony behind it. The internal door is at u=9.
            if (u == 9) return v >= 5 && (h <= 5 || v < 10) ? INSIDE : OUTSIDE;
            if (h > 5) return garage.front() == 4 && v > 5 && v < 10 ? INSIDE : OUTSIDE;
            return v > garage.front() ? INSIDE : OUTSIDE;
        }
        int height = RowAttics.supports(p) ? RowAttics.floorY(p) + 2 - p.floorY() : face.height();
        if (v <= face.front() || h > height) return OUTSIDE;
        if (p.kind() == CityLayout.Kind.GAS_STATION && p.width() == 35 && u >= 14 && u <= 21) return OUTSIDE;
        if (p.kind() == CityLayout.Kind.FIRE_STATION && h > 7 && (u <= 11 || v <= 5)) return OUTSIDE;
        return INSIDE;
    }
}
