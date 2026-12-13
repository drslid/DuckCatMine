package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.papermc.paper.entity.PlayerPostEffects;
import java.util.ArrayList;
import java.util.List;
import java.util.SequencedCollection;
import net.kyori.adventure.key.Key;
import org.duckcatmine.apocalypse.infection.InfectionRules;
import org.duckcatmine.apocalypse.infection.InfectionRules.Stage;
import org.junit.jupiter.api.Test;

class GroundZeroLensTest {
    private static Key id(String value) { return Key.key("duckcatmine", value); }

    @Test
    void onePackChainMatchesEachStageAndLightCondition() {
        assertEquals(id("dusk"), GroundZeroLens.select(InfectionRules.stage(24), false, true, true));
        assertEquals(id("eclipse"), GroundZeroLens.select(Stage.INCUBATION, true, false, true));
        assertEquals(id("eclipse_lit"), GroundZeroLens.select(Stage.INCUBATION, true, true, true));
        for (int percent : new int[]{25, 49, 50, 79, 80, 99}) {
            Stage stage = InfectionRules.stage(percent);
            String name = percent < 50 ? "fever" : percent < 80 ? "cough" : "hallucinations";
            assertEquals(id(name), GroundZeroLens.select(stage, false, false, true));
            assertEquals(id(name), GroundZeroLens.select(stage, false, true, true));
            assertEquals(id("eclipse_" + name), GroundZeroLens.select(stage, true, false, true));
            assertEquals(id("eclipse_lit_" + name), GroundZeroLens.select(stage, true, true, true));
        }
        assertNull(GroundZeroLens.select(InfectionRules.stage(100), true, true, true));
    }

    @Test
    void healthyWeatherRestoresDuskOnlyWhenThePackAdvertisesIt() {
        var effects = new Effects(id("eclipse"), id("dusk"), id("fever"));
        GroundZeroLens.apply(effects, GroundZeroLens.select(Stage.INCUBATION, false, false, true));
        assertEquals(List.of(id("dusk")), effects.values());
        GroundZeroLens.apply(effects, GroundZeroLens.select(Stage.INCUBATION, false, true, false));
        assertEquals(List.of(), effects.values());
        assertEquals(id("fever"), GroundZeroLens.select(Stage.FEVER, false, false, false));
        assertEquals(id("eclipse"), GroundZeroLens.select(Stage.INCUBATION, true, false, false));
        assertNull(GroundZeroLens.select(Stage.TERMINAL, false, false, true));
    }

    @Test
    void cureAndEndOfEclipseEachPreserveTheOtherConditionAndThirdPartyOrder() {
        Key before = Key.key("minecraft", "blur"), after = Key.key("another", "contrast");
        Effects effects = new Effects(before);
        Key both = GroundZeroLens.select(Stage.COUGH, true, false, true);
        GroundZeroLens.apply(effects, both);
        effects.add(after);
        var untouched = effects.values();
        GroundZeroLens.apply(effects, both);
        assertSame(untouched, effects.values());
        GroundZeroLens.apply(effects, GroundZeroLens.select(Stage.COUGH, true, true, true));
        assertEquals(List.of(before, id("eclipse_lit_cough"), after), effects.values());
        GroundZeroLens.apply(effects, GroundZeroLens.select(Stage.INCUBATION, true, true, true));
        assertEquals(List.of(before, id("eclipse_lit"), after), effects.values());
        GroundZeroLens.apply(effects, both);
        GroundZeroLens.apply(effects, GroundZeroLens.select(Stage.COUGH, false, false, true));
        assertEquals(List.of(before, id("cough"), after), effects.values());
        GroundZeroLens.apply(effects, null);
        assertEquals(List.of(before, after), effects.values());
    }

    @Test
    void staleSavedChainsAreRemovedEvenWithoutAnInMemorySession() {
        Key sibling = id("another_effect"), external = Key.key("other", "fever");
        var effects = new Effects(id("fever"), sibling, id("eclipse_hallucinations"), external);
        GroundZeroLens.apply(effects, null);
        assertEquals(List.of(sibling, external), effects.values());
        var untouched = effects.values();
        GroundZeroLens.apply(effects, null);
        assertSame(untouched, effects.values());
    }

    private static final class Effects implements PlayerPostEffects {
        private List<Key> values;
        Effects(Key... values) { this.values = List.of(values); }
        @Override public List<Key> values() { return values; }
        @Override public boolean set(SequencedCollection<Key> keys) {
            values = List.copyOf(keys);
            return true;
        }
        @Override public boolean add(Key key) {
            var next = new ArrayList<>(values);
            next.add(key);
            return set(next);
        }
        @Override public boolean remove(Key key) { throw new AssertionError("Unexpected individual removal"); }
        @Override public boolean clear() { throw new AssertionError("Removed third-party effects"); }
        @Override public void update() { throw new AssertionError("Unnecessary immediate synchronization"); }
    }
}
