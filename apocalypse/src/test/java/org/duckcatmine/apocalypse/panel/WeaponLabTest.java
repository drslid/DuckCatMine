package org.duckcatmine.apocalypse.panel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.junit.jupiter.api.Test;

class WeaponLabTest {
    private YamlConfiguration defaults() {
        return YamlConfiguration.loadConfiguration(
                new InputStreamReader(getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
    }

    @Test void allBulletWeaponsAcceptTheSameAmmunition() throws Exception {
        var config = ApocalypseConfig.parse(defaults());
        for (String id : java.util.List.of("pistol","shotgun","smg","carbine","marksman")) {
            var gun = org.duckcatmine.apocalypse.combat.Gun.of(id, config);
            assertEquals("ammo", gun.ammo(), id);
            assertEquals(100, gun.capacity(), id);
        }
        assertEquals("rocket", org.duckcatmine.apocalypse.combat.Gun.of("rocket_launcher", config).ammo());
    }

    @Test void matchesPublishedDemo() throws Exception {
        var lab = WeaponLab.snapshot(ApocalypseConfig.parse(defaults()));
        var gson = new GsonBuilder().setPrettyPrinting().create();
        Path generated = Path.of("target/weapon-lab.json");
        Files.writeString(generated, gson.toJson(lab) + "\n");
        assertEquals(JsonParser.parseString(Files.readString(Path.of("src/test/resources/weapon-lab.json"))),
                JsonParser.parseString(Files.readString(generated)), "Review target/weapon-lab.json and refresh the demo snapshot");
    }

    @Test void reflectsRuntimeRulesAndGroupsRecipesByResult() throws Exception {
        var yaml = defaults();
        yaml.set("noise.gunshot", 32);
        yaml.set("noise.explosion", 75);
        yaml.set("noise.melee", 9);
        yaml.set("pistol.damage", 6.5);
        yaml.set("pistol.fire-delay-seconds", .5);
        var lab = WeaponLab.snapshot(ApocalypseConfig.parse(yaml));
        var pistol = lab.weapons().get("pistol");
        assertEquals(6.5, pistol.damage());
        assertEquals(2, pistol.rate());
        assertEquals(32, pistol.noise());
        assertTrue(pistol.crouchRecoil() < pistol.recoil());
        assertEquals(75, lab.weapons().get("rocket_launcher").noise());
        assertEquals(9, lab.weapons().get("club").noise());
        assertNull(lab.weapons().get("bow").damage());
        assertEquals(6, lab.recipes().get("arrow").getFirst().amount());
        assertFalse(lab.recipes().containsKey("workshop"));
    }
}
