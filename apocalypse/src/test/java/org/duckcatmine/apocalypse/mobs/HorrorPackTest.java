package org.duckcatmine.apocalypse.mobs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class HorrorPackTest {
    @Test void oldPacksGetTheNativeLivingRoom() {
        for (String legacy : List.of("{}", "{\"furniture\":true}", "{\"lounge\":true}",
                "{\"furniture\":true,\"lounge\":\"true\"}"))
            assertFalse(HorrorModels.supportsLounge(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsLounge(JsonParser.parseString(
                "{\"furniture\":true,\"lounge\":true}").getAsJsonObject()));
    }

    @Test void furnitureRequiresExplicitSupport() {
        for (String legacy : List.of("{}", "{\"resonant\":true}", "{\"furniture\":false}", "{\"furniture\":\"true\"}"))
            assertFalse(HorrorModels.supportsFurniture(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsFurniture(JsonParser.parseString("{\"furniture\":true}").getAsJsonObject()));
    }

    @Test
    void resonantRigAndScreechRequireAnExplicitCapability() {
        for (String legacy : List.of("{}", "{\"recordedEngines\":true}", "{\"resonant\":false}",
                "{\"resonant\":null}", "{\"resonant\":\"true\"}", "{\"resonant\":1}", "{\"resonant\":[true]}"))
            assertFalse(HorrorModels.supportsResonant(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsResonant(JsonParser.parseString("{\"resonant\":true}").getAsJsonObject()));
    }

    @Test
    void longRoadSamplesRequireBothAudioCapabilities() {
        for (String legacy : List.of("{}", "{\"recordedEngines\":true}", "{\"vehicleSounds\":true}",
                "{\"vehicleSounds\":false,\"recordedEngines\":true}",
                "{\"vehicleSounds\":true,\"recordedEngines\":false}",
                "{\"vehicleSounds\":true,\"recordedEngines\":\"true\"}",
                "{\"vehicleSounds\":true,\"recordedEngines\":1}",
                "{\"vehicleSounds\":true,\"recordedEngines\":null}"))
            assertFalse(HorrorModels.supportsRecordedEngines(JsonParser.parseString(legacy).getAsJsonObject()));
        assertTrue(HorrorModels.supportsRecordedEngines(JsonParser.parseString(
                "{\"vehicleSounds\":true,\"recordedEngines\":true}").getAsJsonObject()));
    }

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
