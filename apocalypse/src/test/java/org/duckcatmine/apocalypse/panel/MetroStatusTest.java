package org.duckcatmine.apocalypse.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class MetroStatusTest {
    @Test void demoMatchesTheSameStationsBendsAndTransfersAsThePanel() throws Exception {
        var gson = new GsonBuilder().setPrettyPrinting().create();
        var plan = gson.toJsonTree(StatusWriter.metroPlan(true));
        Files.writeString(Path.of("target/metro-plan.json"), gson.toJson(plan) + "\n");
        assertEquals(JsonParser.parseString(Files.readString(Path.of("src/test/resources/metro-plan.json"))),
                plan, "Review target/metro-plan.json and refresh the demo snapshot");
    }
}
