package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.ApartmentStyles.Style;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.junit.jupiter.api.Test;

class ApartmentStylesTest {
    @Test void onlyApartmentPlotsOfTheOriginalSizeAreEligible() {
        for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (var kind : Kind.values()) {
                var p = new Placement(kind, -17, -34, 15, 15, face, -159, 64);
                assertEquals(kind == Kind.APARTMENT, ApartmentStyles.supports(p));
            }
            for (int n : new int[]{14, 16}) {
                assertFalse(ApartmentStyles.supports(new Placement(Kind.APARTMENT, -17, -34, n, 15, face, 81, 64)));
                assertFalse(ApartmentStyles.supports(new Placement(Kind.APARTMENT, -17, -34, 15, n, face, 81, 64)));
            }
        }
    }

    @Test void thePaperSamplesCoverEachStyleWithAnIntactRoofAndWithACamp() {
        var shortTowers = new long[]{-369, -418, -385, -324};
        var tallTowers = new long[]{81, 145, -159, 113};
        for (var style : Style.values()) {
            long low = shortTowers[style.ordinal()], tall = tallTowers[style.ordinal()];
            assertEquals(style, ApartmentStyles.style(low));
            assertEquals(style, ApartmentStyles.style(tall));
            assertEquals(3, Homes.storeys(low));
            assertEquals(0, TowerRuins.plan(low).breachedFloors());
            assertFalse(RoofRoutes.camp(low));
            assertTrue(Homes.storeys(tall) >= 7);
            assertTrue(TowerRuins.plan(tall).breachedFloors() > 0);
            assertTrue(RoofRoutes.camp(tall));
            assertEquals(0, tall & 6, "water tank");
        }
    }

    @Test void stylesAreIndependentOfHeightAndBasementFurniture() {
        for (int floors = 3; floors <= 8; floors++) {
            var choices = EnumSet.noneOf(Style.class);
            for (var theme : ApartmentCellar.Theme.values()) {
                choices.clear();
                for (long seed = -1024; seed <= 1024; seed++) {
                    if (Homes.storeys(seed) != floors) continue;
                    var p = new Placement(Kind.APARTMENT, -17, 15, 15, 15, BlockFace.NORTH, seed, 64);
                    if (ApartmentCellar.theme(p) == theme) choices.add(ApartmentStyles.style(seed));
                }
                assertEquals(Set.of(Style.values()), choices, floors + " storeys " + theme);
            }
        }
    }
}
