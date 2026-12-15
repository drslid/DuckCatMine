package org.duckcatmine.apocalypse.scenario.city;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.duckcatmine.apocalypse.scenario.RefugeArea;
import org.junit.jupiter.api.Test;

class LegacyPlazaTest {
    @Test void noProtectionOrInvisibleBufferAtAnyConfiguredCentre() {
        var plaza = new RefugeArea(-12, 72, 0);
        assertFalse(plaza.contains(-12, 72));
        assertFalse(plaza.near(-12, 72, 24));
        assertFalse(plaza.near(-14, 71, 3));
    }

    @Test void retireOnlyTheOriginalNoticeAtItsOriginalPositionOnce() {
        var notice = new ArrayList<Component>(List.of(
                Component.text("REFUGE", NamedTextColor.DARK_RED), Component.text("Zone sûre", NamedTextColor.BLACK),
                Component.text("Morsure = 60 s", NamedTextColor.BLACK), Component.text("pour l'antidote", NamedTextColor.BLACK)));
        var revised = LegacyPlaza.replacement(-2, notice);
        assertEquals(4, revised.size());
        assertTrue(LegacyPlaza.replacement(-2, revised).isEmpty());
        assertTrue(LegacyPlaza.replacement(0, notice).isEmpty());
        notice.set(1, Component.text("Zone sûre", NamedTextColor.RED));
        assertTrue(LegacyPlaza.replacement(-2, notice).isEmpty());
        notice.set(1, Component.text("Chez nous", NamedTextColor.BLACK));
        assertTrue(LegacyPlaza.replacement(-2, notice).isEmpty());
    }
}
