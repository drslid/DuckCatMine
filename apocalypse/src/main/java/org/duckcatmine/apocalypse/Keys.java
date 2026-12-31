package org.duckcatmine.apocalypse;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class Keys {
    /** World marker shared with DuckCatWelcome and the panel bridge, without a compile dependency. */
    public static final NamespacedKey SCENARIO = new NamespacedKey("duckcatmine", "scenario");
    /** A generated apartment storeroom. LimitedRegion has no plugin instance during generation. */
    public static final NamespacedKey APARTMENT_CELLAR = new NamespacedKey("duckcatmine", "apartment_cellar");
    public static final NamespacedKey ATTIC = new NamespacedKey("duckcatmine", "attic");
    /** One pump room per chunk. Keep its completion marker even if the tagged barrel is destroyed. */
    public static final NamespacedKey SEWER_CHANNEL = new NamespacedKey("duckcatmine", "sewer_channel");
    public static final NamespacedKey SEWER_CACHE = new NamespacedKey("duckcatmine", "sewer_cache");

    public final NamespacedKey worldId;
    public final NamespacedKey item;
    /** Stable physical copy. Legacy redeemed IDs in read_manuals must never grant a second rank. */
    public final NamespacedKey manualId;
    public final NamespacedKey heatedMeal;
    public final NamespacedKey archetype;
    /** A horde keeps its origin after the director releases its approach chunks. */
    public final NamespacedKey horde;
    public final NamespacedKey bag;
    public final NamespacedKey carrierBag;
    public final NamespacedKey profile;
    /** Player comfort preference, independent of the current run. Absent means enabled. */
    public final NamespacedKey postEffectsOff;
    public final NamespacedKey appliedSeq;
    public final NamespacedKey run;
    /** Life which acquired the current nausea by drinking a bar bottle. */
    public final NamespacedKey drunkRun;
    public final NamespacedKey appearance;
    /** Place type of a generated searchable container, set the first time it is identified. */
    public final NamespacedKey searchPlace;
    /** Scenario clock (ms) of the last loot roll of a searchable container; absent = to roll at next opening. */
    public final NamespacedKey searchRolled;
    /** Containers placed by a player never become searchable, even on a generated spot. */
    public final NamespacedKey playerPlaced;
    public final NamespacedKey burst;
    public final NamespacedKey slowed;
    /** Temporary scale modifier while Némésis stoops through a low doorway. */
    public final NamespacedKey nemesisPassage;
    /** Generation of Ground Zero in which the player's survivor position is valid. */
    public final NamespacedKey worldEpoch;
    public final NamespacedKey wakePending;
    public final NamespacedKey starterKitRun;
    public final NamespacedKey magazine;
    public final NamespacedKey ammoReady;
    public final NamespacedKey gunId;
    public final NamespacedKey charges;
    public final NamespacedKey weaponDamage;
    public final NamespacedKey weaponSpeed;
    public final NamespacedKey weaponKnockback;
    public final NamespacedKey decoy;
    /** Scenario clock deadline of an animal's contamination. */
    public final NamespacedKey incubation;
    /** Nine physical slots saved on the companion, independent of a horse's saddle and armor. */
    public final NamespacedKey saddlebags;
    /** Infected animal created by the spawn director (despawns like the infected). */
    public final NamespacedKey spawned;
    /** Car id on every entity of a vehicle; part role; saved state on the body. */
    public final NamespacedKey vehicle;
    public final NamespacedKey vehiclePart;
    public final NamespacedKey vehicleState;
    /** Serialized stacks on the body, carried over even when a vehicle becomes a wreck. */
    public final NamespacedKey vehicleHold;
    /** Generation revision applied to a loaded chunk (cars as entities, street trees). */
    public final NamespacedKey chunkRevision;
    /** Litres in a jerrycan. */
    public final NamespacedKey fuel;
    /** Ground Zero water drawn from an exposed source during contaminated rain. */
    public final NamespacedKey contaminatedWater;
    /** Drawn from a fixture, independent of rain or purification. */
    public final NamespacedKey tapWater;
    /** A purified refill is safe but still distinct from a sealed bottle. */
    public final NamespacedKey purifiedWater;
    /** Registered projectile kind in flight, also used by resting pipe bombs. */
    public final NamespacedKey thrown;

    public Keys(Plugin plugin) {
        worldId = new NamespacedKey(plugin, "world_id");
        item = new NamespacedKey(plugin, "item");
        manualId = new NamespacedKey(plugin, "manual_id");
        heatedMeal = new NamespacedKey(plugin, "heated_meal");
        archetype = new NamespacedKey(plugin, "archetype");
        horde = new NamespacedKey(plugin, "horde");
        bag = new NamespacedKey(plugin, "bag");
        carrierBag = new NamespacedKey(plugin, "carrier_bag");
        profile = new NamespacedKey(plugin, "profile");
        postEffectsOff = new NamespacedKey(plugin, "post_effects_off");
        appliedSeq = new NamespacedKey(plugin, "applied_seq");
        run = new NamespacedKey(plugin, "run");
        drunkRun = new NamespacedKey(plugin, "drunk_run");
        appearance = new NamespacedKey(plugin, "appearance");
        searchPlace = new NamespacedKey(plugin, "search_place");
        searchRolled = new NamespacedKey(plugin, "search_rolled");
        playerPlaced = new NamespacedKey(plugin, "player_placed");
        burst = new NamespacedKey(plugin, "burst");
        slowed = new NamespacedKey(plugin, "slowed");
        nemesisPassage = new NamespacedKey(plugin, "nemesis_passage");
        worldEpoch = new NamespacedKey(plugin, "world_epoch");
        wakePending = new NamespacedKey(plugin, "wake_pending");
        starterKitRun = new NamespacedKey(plugin, "starter_kit_run_v2");
        magazine = new NamespacedKey(plugin, "magazine");
        ammoReady = new NamespacedKey(plugin, "ammo_ready");
        gunId = new NamespacedKey(plugin, "gun_id");
        charges = new NamespacedKey(plugin, "charges");
        weaponDamage = new NamespacedKey(plugin, "weapon_damage");
        weaponSpeed = new NamespacedKey(plugin, "weapon_speed");
        weaponKnockback = new NamespacedKey(plugin, "weapon_knockback");
        decoy = new NamespacedKey(plugin, "decoy");
        incubation = new NamespacedKey(plugin, "incubation");
        saddlebags = new NamespacedKey(plugin, "saddlebags");
        spawned = new NamespacedKey(plugin, "director_spawned");
        vehicle = new NamespacedKey(plugin, "vehicle");
        vehiclePart = new NamespacedKey(plugin, "vehicle_part");
        vehicleState = new NamespacedKey(plugin, "vehicle_state");
        vehicleHold = new NamespacedKey(plugin, "vehicle_hold");
        chunkRevision = new NamespacedKey(plugin, "chunk_revision");
        fuel = new NamespacedKey(plugin, "fuel");
        contaminatedWater = new NamespacedKey(plugin, "contaminated_water");
        tapWater = new NamespacedKey(plugin, "tap_water");
        purifiedWater = new NamespacedKey(plugin, "purified_water");
        thrown = new NamespacedKey(plugin, "thrown");
    }
}
