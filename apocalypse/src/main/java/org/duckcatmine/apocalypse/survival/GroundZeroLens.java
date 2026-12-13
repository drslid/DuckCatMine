package org.duckcatmine.apocalypse.survival;

import io.papermc.paper.entity.PlayerPostEffects;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import org.duckcatmine.apocalypse.infection.InfectionRules.Stage;

/** The pack has one combined chain per condition. Never stack two full-screen passes. */
enum GroundZeroLens {
    NORMAL(""), ECLIPSE("eclipse"), LIT("eclipse_lit");

    private final EnumMap<Stage, Key> chains = new EnumMap<>(Stage.class);
    private static final Set<Key> OWNED = Arrays.stream(values())
            .flatMap(mode -> mode.chains.values().stream()).collect(Collectors.toUnmodifiableSet());

    GroundZeroLens(String sky) {
        chains.put(Stage.INCUBATION, Key.key("duckcatmine", sky.isEmpty() ? "dusk" : sky));
        String prefix = sky.isEmpty() ? "" : sky + "_";
        chains.put(Stage.FEVER, Key.key("duckcatmine", prefix + "fever"));
        chains.put(Stage.COUGH, Key.key("duckcatmine", prefix + "cough"));
        chains.put(Stage.HALLUCINATIONS, Key.key("duckcatmine", prefix + "hallucinations"));
    }

    /** Legacy packs lack only the healthy, clear-weather chain. TERMINAL clears the lens on death. */
    static Key select(Stage stage, boolean exposed, boolean holding, boolean dusk) {
        if (stage == Stage.INCUBATION && !exposed && !dusk) return null;
        return (!exposed ? NORMAL : holding ? LIT : ECLIPSE).chains.get(stage);
    }

    /** Read actual player data, including effects saved before a crash. Paper syncs changes at tick end. */
    static void apply(PlayerPostEffects effects, Key desired) {
        var current = effects.values();
        int first = -1, count = 0;
        for (int i = 0; i < current.size(); i++) {
            if (!OWNED.contains(current.get(i))) continue;
            if (first < 0) first = i;
            count++;
        }
        if (first < 0) {
            if (desired != null) effects.add(desired);
            return;
        }
        if (count == 1 && current.get(first).equals(desired)) return;
        var next = new ArrayList<>(current);
        next.removeIf(OWNED::contains);
        if (desired != null) next.add(first, desired);
        effects.set(next);
    }
}
