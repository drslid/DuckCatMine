package org.duckcatmine.apocalypse.loot;

import java.util.random.RandomGenerator;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import static org.bukkit.Material.*;

/** Pad a normal search with single common supplies. Never reroll the specialist table for padding. */
final class CommonStock {
    private CommonStock() {}

    static int target(int slots, int free) {
        return Math.min(free, (slots + 1) / 2);
    }

    static Material draw(PlaceType place, RandomGenerator rng) {
        int roll = rng.nextInt(10);
        return switch (place) {
            case KITCHEN, SUPERMARKET, MARKET, CAFE, BAR, RESTAURANT, FARM ->
                    roll < 3 ? BOWL : roll < 6 ? WHEAT : roll < 8 ? POTATO : roll == 8 ? APPLE : CARROT;
            case HOSPITAL, BATHROOM, PHARMACY, LAB, QUARANTINE ->
                    roll < 4 ? PAPER : roll < 7 ? STRING : roll < 9 ? GLASS_BOTTLE : WHITE_WOOL;
            case BEDROOM, CLOTHING, SALON, HOUSE ->
                    roll < 4 ? STRING : roll < 7 ? PAPER : roll < 9 ? GRAY_CARPET : LEATHER;
            case SCHOOL, BANK, TOWN_HALL, CHURCH ->
                    roll < 5 ? PAPER : roll < 7 ? FEATHER : roll < 9 ? STICK : BOOK;
            case GARAGE, MOTORPOOL, HARDWARE, GAS_STATION, REPAIR_SHOP, WAREHOUSE ->
                    roll < 3 ? STICK : roll < 6 ? FLINT : roll < 9 ? IRON_NUGGET : CHARCOAL;
            case ARMORY, RESERVE, MILITARY, POLICE, PATROL ->
                    roll < 4 ? STRING : roll < 7 ? FLINT : roll < 9 ? IRON_NUGGET : LEATHER;
            default -> roll < 3 ? STICK : roll < 6 ? STRING : roll < 8 ? FLINT : PAPER;
        };
    }
}
