package org.duckcatmine.apocalypse.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.duckcatmine.apocalypse.combat.Gun;
import org.duckcatmine.apocalypse.combat.Recoil;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;

/** Public game stats. Derive values from the same rules as the player's items, including after reload. */
record WeaponLab(Map<String, Stats> weapons, Map<String, List<Craft>> recipes) {
    record Stats(String kind, Double damage, Double rate, int pellets, float recoil, float crouchRecoil,
                 double noise, String ammo, int capacity, long reloadMs) {}
    record Craft(String station, int amount, Map<String, Integer> ingredients) {}

    static WeaponLab snapshot(ApocalypseConfig config) {
        var weapons = new TreeMap<String, Stats>();
        var play = config.play();
        var noise = play.noise();
        for (String id : List.of("pistol", "shotgun", "smg", "rocket_launcher")) {
            Gun gun = Gun.of(id, config);
            boolean rocket = Gun.ROCKETS.equals(gun.ammo());
            weapons.put(id, new Stats(rocket ? "EXPLOSION" : "BULLET", gun.damage(), 1000d / gun.delayMs(),
                    gun.pellets(), Math.abs(Recoil.shot(id, 0, false, 0).pitch()),
                    Math.abs(Recoil.shot(id, 0, true, 0).pitch()), rocket ? noise.explosion() : noise.gunshot(),
                    gun.ammo(), gun.capacity(), gun.reloadMs()));
        }
        for (var melee : play.weapons().values()) {
            weapons.put(melee.id(), new Stats("MELEE", melee.damage(), melee.attacksPerSecond(), 1,
                    0, 0, noise.melee(), null, 0, 0));
        }
        // Vanilla bow damage and draw time vary. Do not invent fixed values for the simulation.
        weapons.put("bow", new Stats("ARROW", null, null, 1, 0, 0, 0, "arrow", 0, 0));

        var recipes = new TreeMap<String, List<Craft>>();
        for (var craft : new TreeMap<>(play.recipes()).values()) {
            String result = craft.result().item();
            if (!result.startsWith("apocalypse:")) continue;
            String id = result.substring("apocalypse:".length());
            if (!weapons.containsKey(id) && weapons.values().stream().noneMatch(w -> id.equals(w.ammo()))) continue;
            recipes.computeIfAbsent(id, key -> new ArrayList<>()).add(
                    new Craft(craft.station(), craft.result().amount(), new TreeMap<>(craft.ingredients())));
        }
        return new WeaponLab(weapons, recipes);
    }
}
