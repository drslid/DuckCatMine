package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.scenario.city.Terrain;
import org.junit.jupiter.api.Test;

class SewerAmbienceTest {
    @Test
    void recogniseRealChannelsWalkwaysAndStoneCeilingsOnStationLinks() {
        assertTrue(SewerAmbience.shell(Material.WATER, Material.DEEPSLATE_BRICKS));
        assertTrue(SewerAmbience.shell(Material.WAXED_WEATHERED_COPPER_GRATE, Material.SEA_LANTERN));
        assertTrue(SewerAmbience.shell(Material.WAXED_CUT_COPPER, Material.MOSSY_STONE_BRICKS));
        assertTrue(SewerAmbience.shell(Material.CYAN_CONCRETE, Material.DEEPSLATE_BRICKS));
        assertTrue(SewerAmbience.shell(Material.ORANGE_CONCRETE, Material.STONE));
        assertTrue(SewerAmbience.shell(Material.YELLOW_TERRACOTTA, Material.DEEPSLATE_BRICKS));
        assertFalse(SewerAmbience.shell(Material.GRAY_CONCRETE, Material.DEEPSLATE_BRICKS));
        assertTrue(SewerAmbience.shell(Material.POLISHED_DEEPSLATE, Material.STONE));
        assertTrue(SewerAmbience.shell(Material.DEEPSLATE_TILES, Material.STONE));
        assertFalse(SewerAmbience.shell(Material.WATER, Material.STONE));
        assertFalse(SewerAmbience.shell(Material.STONE, Material.STONE));
        assertFalse(SewerAmbience.shell(Material.DEEPSLATE_TILES, Material.AIR));
        assertFalse(SewerAmbience.shell(Material.AIR, Material.SEA_LANTERN));
    }

    @Test
    void dropAndEchoAreDiscardedAfterStallOrTeleport() {
        for (boolean echo : new boolean[]{false, true}) {
            var drop = new SewerAmbience.Drop(-144, 23, 1_000, echo);
            assertFalse(drop.expired(1_450, -138, 31)); // exactly ten blocks
            assertTrue(drop.expired(1_000, -137, 31));
            assertTrue(drop.expired(1_451, -144, 23));
        }
    }

    @Test
    void rumbleFollowsMovingTrainsOnlyAndRespectsHearingRange() {
        int x = Metro.STATIONS.getFirst().x(), z = Metro.track(1);
        assertNull(MetroNetwork.passingTrain(x, z, 0, 0)); // boarding at Les Docks
        var moving = MetroNetwork.passingTrain(x, z, 260, 16);
        assertNotNull(moving);
        assertTrue(moving.x() > x);
        assertEquals(z, moving.z());
        assertNull(MetroNetwork.passingTrain(moving.x(), z, 260, -1));
        assertEquals(moving, MetroNetwork.passingTrain(moving.x(), z + 8, 260, 8));
        assertNull(MetroNetwork.passingTrain(moving.x(), z + 9, 260, 8));
    }

    @Test
    void rumbleAlsoReachesTheVerticalBranchOfM2() {
        var stop = MetroNetwork.M2.stream().filter(MetroNetwork.Stop::vertical).findFirst().orElseThrow();
        MetroNetwork.Track train = null;
        for (int tick = 0; tick < 1_200 && train == null; tick += 20)
            train = MetroNetwork.passingTrain(stop.x(), stop.z() - 10, tick, 8);
        assertNotNull(train);
        assertEquals(1, Math.abs(train.dz()));
        assertEquals(2, Math.abs(train.x() - stop.x()));
    }

    @Test
    void onlyTheSewerLevelAboveThePassingTrainIsEligible() {
        // Sample the crossing itself, independently of the current service speed.
        MetroNetwork.Track train = null;
        for (int tick = 0; tick < 1_200 && train == null; tick++)
            train = MetroNetwork.passingTrain(-456, Metro.track(1), tick, 0);
        assertNotNull(train);
        for (boolean modern : new boolean[]{false, true}) {
            var city = CityLayout.of(17, modern);
            assertTrue(city.inSewer(train.x(), CityLayout.SUBLEVEL_Y + 1, train.z()));
            assertFalse(city.inSewer(train.x(), Metro.FLOOR + 1, train.z()));
            assertFalse(city.inSewer(train.x(), Terrain.CITY_Y + 1, train.z()));
        }
    }
}
