package org.duckcatmine.apocalypse.scenario.city;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Furniture layer for the existing apartment basement. Writes only into the V7 room's air. */
final class ApartmentCellar {
    enum Theme {
        WORKSHOP(PlaceType.MOTORPOOL), CLINIC(PlaceType.TRIAGE), HARDWARE(PlaceType.HARDWARE);

        final PlaceType stock;

        Theme(PlaceType stock) {
            this.stock = stock;
        }
    }

    private ApartmentCellar() {}

    static boolean supports(Placement p) {
        return p.kind() == Kind.APARTMENT && HomeInteriors.supports(p);
    }

    static Theme theme(Placement p) {
        var choices = Theme.values();
        return choices[Math.floorMod(CityLayout.mix(p.seed(), 0x43415645L, 8), choices.length)];
    }

    static boolean extra(Placement p) {
        return Math.floorMod(CityLayout.mix(p.seed(), 0x53544F434BL, 8), 5) == 0;
    }

    static void render(Placement p, Frame f) {
        if (!supports(p)) return;
        int y = p.floorY() - 3;
        // Tenants' storage cage. Keep both stair lanes, the turn at their foot and the
        // financial district's passage to the sewers (u 0..4, v 7..8) completely free.
        var steel = B.of(Material.POLISHED_DEEPSLATE);
        f.fill(5, y, 10, 5, y + 2, 10, steel);
        f.fill(5, y, 11, 5, y + 2, 13, B.pane(Material.IRON_BARS, false));
        f.fill(1, y, 10, 2, y + 1, 10, B.pane(Material.IRON_BARS, true));
        f.fill(1, y + 2, 10, 4, y + 2, 10, steel);
        f.fill(1, y, 12, 1, y + 1, 13, B.of(Material.SPRUCE_PLANKS));
        f.set(3, y, 13, B.of(Material.LOOM));
        Structures.barrel(f, 2, y, 13, PlaceType.STOCKPILE);

        // The near face of the rack hides an occasional stash behind the basalt pillar.
        for (int v : new int[]{4, 6}) f.fill(1, y, v, 1, y + 1, v, B.of(Material.DARK_OAK_PLANKS));
        f.fill(1, y + 2, 4, 1, y + 2, 6, B.slab(Material.SPRUCE_SLAB, false));
        if (extra(p)) Structures.barrel(f, 1, y, 5, PlaceType.STOCKPILE);

        var theme = theme(p);
        switch (theme) {
            case WORKSHOP -> {
                // A pair of stripped motors on a steel workbench, beside the tool trolley.
                f.fill(13, y, 4, 13, y, 6, B.of(Material.IRON_BLOCK));
                for (int v : new int[]{4, 6}) f.set(13, y + 1, v, B.facing(Material.PISTON, BlockFace.WEST));
                f.fill(12, y + 2, 3, 12, y + 2, 11, B.of(Material.WAXED_EXPOSED_CUT_COPPER_SLAB));
                f.set(11, y, 10, B.of(Material.SMITHING_TABLE));
                f.set(12, y, 10, B.of(Material.YELLOW_CONCRETE));
                f.set(12, y + 1, 10, B.of(Material.CHIPPED_ANVIL));
                f.set(11, y + 2, 9, B.lantern(true));
                Structures.barrel(f, 13, y, 7, theme.stock);
            }
            case CLINIC -> {
                // A triage cross and curtained stretcher. The stretcher must never become a spawn bed.
                f.fill(13, y, 4, 13, y + 2, 6, B.of(Material.WHITE_CONCRETE));
                f.fill(13, y, 5, 13, y + 2, 5, B.of(Material.RED_CONCRETE));
                f.fill(13, y + 1, 4, 13, y + 1, 6, B.of(Material.RED_CONCRETE));
                f.set(13, y, 7, B.of(Material.CAULDRON));
                f.fill(11, y, 9, 11, y, 11, B.slab(Material.QUARTZ_SLAB, true));
                f.set(11, y + 1, 11, B.of(Material.RED_CARPET));
                f.fill(10, y, 10, 10, y + 2, 11, B.pane(Material.CYAN_STAINED_GLASS_PANE, false));
                f.set(11, y + 2, 9, B.of(Material.SEA_LANTERN));
                Structures.barrel(f, 13, y, 9, theme.stock);
            }
            case HARDWARE -> {
                // The caretaker's timber stock and cutting station.
                f.fill(13, y, 4, 13, y + 1, 7, B.log(Material.STRIPPED_SPRUCE_LOG, Axis.Z));
                f.fill(12, y, 4, 12, y, 6, B.log(Material.STRIPPED_OAK_LOG, Axis.Z));
                f.fill(10, y, 12, 13, y, 12, B.of(Material.OAK_PLANKS));
                f.set(11, y + 1, 12, B.facing(Material.STONECUTTER, BlockFace.NORTH));
                f.set(10, y + 1, 12, B.lantern(false));
                Structures.barrel(f, 12, y, 11, theme.stock);
            }
        }
    }
}
