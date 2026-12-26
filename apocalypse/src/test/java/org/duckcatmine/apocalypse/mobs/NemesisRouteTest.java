package org.duckcatmine.apocalypse.mobs;

import java.util.Random;
import org.bukkit.Location;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NemesisRouteTest {
    private static Location at(double x, double z) { return new Location(null, x, 64, z); }

    @Test void stairsRequireALocalLeadAndAPathEndingOnTheRightFloor() {
        Location here = at(-4, 2), landing = at(-4, 2).add(0, 4, 0);
        assertTrue(NemesisRoute.upstairs(here, landing));
        assertFalse(NemesisRoute.upstairs(here, at(-4, 4)));
        assertFalse(NemesisRoute.upstairs(here, landing.clone().add(24, 0, 0)));
        assertFalse(NemesisRoute.reachesLanding(here, landing));
        assertFalse(NemesisRoute.reachesLanding(landing.clone().subtract(0, 1, 0), landing));
        assertTrue(NemesisRoute.reachesLanding(landing.clone().add(1, -.5, 0), landing));
    }

    @Test void ringChecksTheFinalSpawnPointEvenIfTheRequesterHasMoved() {
        Location center = at(-28, 12);
        assertTrue(NemesisRoute.inRing(at(52,12), center));
        assertTrue(NemesisRoute.inRing(at(-100,-84), center));
        assertFalse(NemesisRoute.inRing(at(51.99,12), center));
        assertFalse(NemesisRoute.inRing(at(92.01,12), center));
        assertFalse(NemesisRoute.inRing(at(-28,12).add(0,100,0), center));
        Location chosen = at(-118,12);
        assertTrue(NemesisRoute.inRing(chosen, center));
        assertFalse(NemesisRoute.inRing(chosen, center.add(-20,0,0)));
    }

    @Test void roundedCandidatesStayInsideTheRingInEveryQuadrant() {
        Random random = new Random(810);
        for (int i=0; i<2000; i++) {
            Location center = at(random.nextDouble(-2000,2000), random.nextDouble(-2000,2000));
            Location point = NemesisRoute.candidate(center, random);
            assertTrue(NemesisRoute.inRing(point, center));
            assertEquals(.5, point.getX()-point.getBlockX());
            assertEquals(.5, point.getZ()-point.getBlockZ());
        }
    }

    @Test void districtLeadUsesTheRoundaboutRoadAndStaysIndependentOfPlayerMovement() {
        var city = CityLayout.of(4242, true);
        Location wave = at(-213, -165);
        Location legacy = NemesisRoute.district(wave, CityLayout.of(4242));
        assertEquals(at(-215.5, -167.5), legacy);
        assertFalse(city.roadway(legacy.getBlockX(), legacy.getBlockZ()));
        Location lead = NemesisRoute.district(wave, city);
        assertTrue(city.roadway(lead.getBlockX(), lead.getBlockZ()));
        assertEquals(lead, NemesisRoute.district(at(-211, -171), city));
        assertTrue(Math.hypot(lead.getX() - legacy.getX(), lead.getZ() - legacy.getZ()) < 6);
    }

    @Test void initialLeadIsAFixedStreetCornerAndShortStepsStayInsideTheLease() {
        Location wave = at(-1, 49);
        Location district = NemesisRoute.district(wave, null);
        wave.add(90, 0, -180);
        assertEquals(at(-23.5,72.5), district);
        Location here = at(55, -29);
        for (double turn : new double[]{0, .85, -.85}) {
            Location step = NemesisRoute.step(here,district,turn);
            assertTrue(Math.abs((step.getBlockX()>>4) - (here.getBlockX()>>4)) <= 1);
            assertTrue(Math.abs((step.getBlockZ()>>4) - (here.getBlockZ()>>4)) <= 1);
            assertTrue(Math.hypot(step.getX()-district.getX(), step.getZ()-district.getZ())
                    < Math.hypot(here.getX()-district.getX(), here.getZ()-district.getZ()));
        }
        Location sound = at(52,-30).add(0,-6,0);
        Location close = NemesisRoute.step(here,sound,0);
        assertEquals(sound,close);
        assertNotSame(sound,close);
    }
}
