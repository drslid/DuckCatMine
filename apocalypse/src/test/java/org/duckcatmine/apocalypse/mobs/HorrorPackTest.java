package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class HorrorPackTest {
    @Test
    void onlyAnExplicitBooleanAdvertisesTheNewPostEffects() {
        for (String legacy : List.of("{}", "{\"postEffects\":false}", "{\"postEffects\":null}",
                "{\"postEffects\":\"true\"}", "{\"postEffects\":1}", "{\"postEffects\":[true]}"))
            assertFalse(HorrorModels.supportsPostEffects(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsPostEffects(JsonParser.parseString("{\"postEffects\":true}").getAsJsonObject()));
    }
}
