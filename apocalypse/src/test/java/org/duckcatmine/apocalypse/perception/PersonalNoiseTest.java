package org.duckcatmine.apocalypse.perception;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.duckcatmine.apocalypse.perception.PersonalNoise.Kind;
import org.junit.jupiter.api.Test;

class PersonalNoiseTest {
    private final PersonalNoise.Meter meter = new PersonalNoise.Meter();
    private final Awareness.Source alice = new Awareness.Source(UUID.randomUUID(), "a", 9);
    private final Awareness.Source bob = new Awareness.Source(UUID.randomUUID(), "b", 9);

    @Test void aDoorRemainsAudibleAfterAStepUntilTheActionExpires() {
        meter.record(alice, Kind.DOOR, 12, 100);
        meter.record(alice, Kind.WALK, 8, 200);
        assertEquals(new PersonalNoise(Kind.DOOR, 12), meter.read(alice, 201));
        assertEquals("PORTE", meter.read(alice, 2099).kind().code);
        assertEquals(PersonalNoise.SILENT, meter.read(alice, 2101));
    }

    @Test void eatingAndDrinkingAreDistinctActionsEvenWhileStandingStill() {
        meter.record(alice, Kind.EAT, 6, 100);
        meter.record(alice, Kind.DRINK, 4, 600);
        assertEquals("REPAS", meter.read(alice, 601).kind().code);
        assertEquals(6, meter.read(alice, 601).metres());
        assertEquals("BOIRE", meter.read(alice, 2200).kind().code);
        assertEquals(4, meter.read(alice, 2200).metres());
        assertEquals(PersonalNoise.SILENT, meter.read(alice, 2601));
    }

    @Test void onlyTheCurrentLifeSeesItsOwnEmissions() {
        meter.record(alice, Kind.COUGH, 24, 500);
        meter.record(bob, Kind.CONTAINER, 5, 550);
        meter.record(null, Kind.ACTION, 99, 560);
        assertEquals(Kind.COUGH, meter.read(alice, 600).kind());
        assertEquals(Kind.CONTAINER, meter.read(bob, 600).kind());
        assertSame(PersonalNoise.SILENT, meter.read(new Awareness.Source(alice.player(), "b", 9), 600));
        assertSame(PersonalNoise.SILENT, meter.read(new Awareness.Source(alice.player(), "a", 10), 600));
        meter.forget(alice.player());
        assertSame(PersonalNoise.SILENT, meter.read(alice, 600));
        assertEquals(5, meter.read(bob, 600).radius());
        meter.clear();
        assertSame(PersonalNoise.SILENT, meter.read(bob, 600));
    }

    @Test void movementFollowsEachSampleAndDoesNotFlickerBetweenSteps() {
        meter.record(alice, Kind.SPRINT, 32, 0);
        assertEquals(32, meter.read(alice, 1050).radius());
        meter.record(alice, Kind.WALK, 8, 1100);
        assertEquals(8, meter.read(alice, 1100).radius());
        assertEquals(8, meter.read(alice, 2349).radius());
        assertSame(PersonalNoise.SILENT, meter.read(alice, 2350));
        meter.record(alice, Kind.ENGINE, 26.1, 2500);
        assertEquals(27, meter.read(alice, 2500).metres());
        meter.record(alice, Kind.ENGINE, 7.5, 3500);
        assertEquals(8, meter.read(alice, 3500).metres());
    }

    @Test void quietStepDoesNotEraseAShotAndIsStillShownAfterThePeakExpires() {
        meter.record(alice, Kind.SHOT, 48, 0);
        meter.record(alice, Kind.WALK, 8, 1100);
        meter.expire(1850);
        assertEquals(new PersonalNoise(Kind.SHOT, 48), meter.read(alice, 1999));
        assertEquals(new PersonalNoise(Kind.WALK, 8), meter.read(alice, 2000));
        meter.expire(2350);
        assertSame(PersonalNoise.SILENT, meter.read(alice, 2350));
    }

    @Test void emptyAndInvalidRadiiStaySilentAndLevelsFollowReach() {
        for (double radius : new double[] {-1, 0, Double.NaN, Double.POSITIVE_INFINITY})
            meter.record(alice, Kind.SHOT, radius, 0);
        assertSame(PersonalNoise.SILENT, meter.read(alice, 0));
        double[] radii = {0, 3, 8, 16, 32, 48};
        for (int i = 0; i < radii.length; i++) assertEquals(i, new PersonalNoise(Kind.ACTION, radii[i]).level());
    }
}
