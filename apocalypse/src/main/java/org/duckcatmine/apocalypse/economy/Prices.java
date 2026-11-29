package org.duckcatmine.apocalypse.economy;

/** Fuel quantities and costs: whole litres only, and never more than the tank or the jerrycan can take. */
public final class Prices {
    private Prices() {}

    /** Whole litres a container with {@code current} litres can still take: 42 of 45 gives 3. */
    public static int room(double capacity, double current) {
        return (int) Math.floor(Math.max(0, capacity - current) + 1e-6);
    }

    public static int fuelCost(int litres, int perLitre) {
        return Math.max(0, litres) * Math.max(0, perLitre);
    }

    /** Litres a player can ask for: the wish, bounded by the room left. */
    public static int litres(int wish, int room) {
        return Math.max(0, Math.min(wish, room));
    }

    /** Litres the balance pays for, bounded by the room left. */
    public static int affordable(int balance, int perLitre, int room) {
        return perLitre <= 0 ? room : Math.max(0, Math.min(room, balance / perLitre));
    }
}
