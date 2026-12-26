package org.duckcatmine.apocalypse.perception;

import org.bukkit.Material;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FootstepsTest {
    @Test void silentBootsDampenWalkingOnlyAndRespectConfiguredRanges() {
        var walk = Footsteps.sound(16, true, false, false, false);
        var sprint = Footsteps.sound(30, true, false, true, false);
        assertEquals(0, walk.reach(true, 7, 18));
        assertEquals(7, walk.reach(false, 7, 18));
        assertEquals(18, sprint.reach(true, 7, 18));
        assertEquals(0, sprint.reach(true, 7, 0));
        assertEquals(0, Footsteps.Sound.NONE.reach(false, 7, 18));
    }

    @Test void grassAndSandHalveBothRangesWithoutRoundingOrStacking() {
        for (var floor : new Material[]{Material.GRASS_BLOCK, Material.SAND, Material.RED_SAND, Material.SUSPICIOUS_SAND}) {
            assertEquals(4, Footsteps.onSurface(8, floor, Material.AIR));
            assertEquals(16, Footsteps.onSurface(32, floor, Material.AIR));
            assertEquals(3.75, Footsteps.onSurface(7.5, floor, Material.SHORT_GRASS));
        }
    }

    @Test void streetGrassAlsoWorksOnBareSoilButStoneAndPathsStayLoud() {
        for (var plant : new Material[]{Material.SHORT_GRASS, Material.TALL_GRASS,
                Material.SHORT_DRY_GRASS, Material.TALL_DRY_GRASS}) {
            assertEquals(4, Footsteps.onSurface(8, Material.ROOTED_DIRT, plant));
            assertEquals(16, Footsteps.onSurface(32, Material.MOSS_BLOCK, plant));
        }
        for (var floor : new Material[]{Material.STONE, Material.DIRT, Material.DIRT_PATH,
                Material.SANDSTONE, Material.GRAVEL, Material.MOSSY_COBBLESTONE})
            assertEquals(8, Footsteps.onSurface(8, floor, Material.AIR));
    }

    @Test void softGroundCannotRevealSilentMovementAndSprintStillCarries() {
        assertEquals(0, Footsteps.onSurface(Footsteps.Sound.WALK.reach(true, 8, 32), Material.SAND, Material.AIR));
        assertEquals(16, Footsteps.onSurface(Footsteps.Sound.SPRINT.reach(true, 8, 32), Material.SAND, Material.AIR));
        var crouch = Footsteps.sound(9, true, true, false, false);
        assertEquals(0, Footsteps.onSurface(crouch.reach(false, 8, 32), Material.GRASS_BLOCK, Material.TALL_GRASS));
    }

    @Test void walkingAndRunningAreDifferentNoises() {
        assertEquals(Footsteps.Sound.WALK,Footsteps.sound(16,true,false,false,false));
        assertEquals(Footsteps.Sound.SPRINT,Footsteps.sound(30,true,false,true,false));
    }
    @Test void holdingSprintWithoutMovingIsSilent() {
        assertEquals(Footsteps.Sound.NONE,Footsteps.sound(0,true,false,true,false));
    }
    @Test void crouchingRidingAndFlyingDoNotMakeFootsteps() {
        assertEquals(Footsteps.Sound.NONE,Footsteps.sound(1,true,true,false,false));
        assertEquals(Footsteps.Sound.NONE,Footsteps.sound(16,true,false,true,true));
        assertEquals(Footsteps.Sound.NONE,Footsteps.sound(16,false,false,true,false));
    }
    @Test void measuredStepsStaySilentEvenWhenCrouchWasReleasedBetweenSamples() {
        assertEquals(Footsteps.Sound.NONE, Footsteps.sound(1.5 * 1.5, true, false, false, false));
        assertEquals(Footsteps.Sound.WALK, Footsteps.sound(1.51 * 1.51, true, false, false, false));
        assertEquals(Footsteps.Sound.SPRINT, Footsteps.sound(1, true, false, true, false));
        assertEquals(Footsteps.Sound.NONE, Footsteps.sound(16, true, true, false, false));
    }

    @Test void aRearBlindSpotStillExistsAtArmsLength() {
        Vector facing = new Vector(0, 0, 1);
        assertFalse(NoiseService.inView(facing, new Vector(0, 0, -.5)));
        assertFalse(NoiseService.inView(facing, new Vector(1, 0, 0)));
        assertTrue(NoiseService.inView(facing, new Vector(0, 0, 1)));
        assertTrue(NoiseService.inView(facing, new Vector(2, 0, 1)));
        assertFalse(NoiseService.inView(facing, new Vector(3, 0, 1)));
    }

    @Test void teleportsAreNotInterpretedAsRunning() {
        assertEquals(Footsteps.Sound.NONE,Footsteps.sound(10000,true,false,true,false));
    }

    @Test void hoofbeatsStayQuietAtAGallopAndRespectReducedWalkingNoise() {
        assertEquals(3, Footsteps.hooves(14 * 14, true, 8));
        assertEquals(3, Footsteps.hooves(.04, true, 8));
        assertEquals(1, Footsteps.hooves(4, true, 1));
        assertEquals(0, Footsteps.hooves(4, true, 0));
    }

    @Test void anIdleAirborneOrTeleportedHorseIsSilent() {
        assertEquals(0, Footsteps.hooves(.02, true, 8));
        assertEquals(0, Footsteps.hooves(25, false, 8));
        assertEquals(0, Footsteps.hooves(21 * 21, true, 8));
    }

    @Test void aTinyCrouchingStepOnlyReachesTheBlindHunter() {
        assertEquals(Footsteps.Sound.NONE, Footsteps.sound(.001, true, true, false, false));
        assertTrue(Footsteps.quietStep(.001, true));
        assertFalse(Footsteps.quietStep(0, true));
        assertFalse(Footsteps.quietStep(1, false));
        assertFalse(Footsteps.quietStep(101, true));
    }
}
