package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;

/** First choose the historical floor plan, then a workshop sharing its beds, plumbing and reserves. */
final class Pavilions {
    private Pavilions() {}

    // The first entry in each family is the original V8–V12 filename, in historical load order.
    static final List<List<String>> FAMILIES = List.of(
            List.of("heath", "mariner", "potter"),
            List.of("hill", "painter"),
            List.of("lockdown", "clockmaker"),
            List.of("orchard", "baker"));

    static String model(long seed, int revision) {
        var family = FAMILIES.get(Math.floorMod(seed, FAMILIES.size()));
        int index = revision < 13 ? 0 : Math.floorMod(CityLayout.mix(seed, 0x484f555345L, 13), family.size());
        return family.get(index);
    }
}
