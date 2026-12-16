package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class HorrorPackTest {
    @Test
    void vehicleAudioRequiresItsOwnCapabilityIndependentOfVisualEffects() {
        for (String legacy : List.of("{}", "{\"postEffects\":true,\"dusk\":true}", "{\"vehicleSounds\":false}",
                "{\"vehicleSounds\":null}", "{\"vehicleSounds\":\"true\"}", "{\"vehicleSounds\":1}"))
            assertFalse(HorrorModels.supportsVehicleSounds(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsVehicleSounds(JsonParser.parseString("{\"vehicleSounds\":true}").getAsJsonObject()));
    }

    @Test
    void duskRequiresBothCapabilitiesInTheLoadedPack() {
        for (String legacy : List.of("{}", "{\"postEffects\":true}", "{\"dusk\":true}",
                "{\"postEffects\":true,\"dusk\":\"true\"}", "{\"postEffects\":true,\"dusk\":false}"))
            assertFalse(HorrorModels.supportsDusk(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsDusk(JsonParser.parseString(
                "{\"postEffects\":true,\"dusk\":true}").getAsJsonObject()));
    }

    @Test
    void onlyAnExplicitBooleanAdvertisesTheNewPostEffects() {
        for (String legacy : List.of("{}", "{\"postEffects\":false}", "{\"postEffects\":null}",
                "{\"postEffects\":\"true\"}", "{\"postEffects\":1}", "{\"postEffects\":[true]}"))
            assertFalse(HorrorModels.supportsPostEffects(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsPostEffects(JsonParser.parseString("{\"postEffects\":true}").getAsJsonObject()));
    }
}
