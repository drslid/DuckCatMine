package org.duckcatmine.apocalypse.combat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.junit.jupiter.api.Test;

class LaserCannonTest {
    @Test void existingIdsSelectTheNewCannonsAndLeaveTheBowAlone() {
        assertSame(LaserCannon.AURORE, LaserCannon.of("laser_turret"));
        assertSame(LaserCannon.PULSAR, LaserCannon.of("laser_turret_gold"));
        assertSame(LaserCannon.HELIOS, LaserCannon.of("laser_red"));
        assertSame(LaserCannon.VIGILE, LaserCannon.of("sentry_bullet"));
        assertSame(LaserCannon.ORAGE, LaserCannon.of("sentry_rocket"));
        assertEquals(16, LaserCannon.HELIOS.ticks);
        assertEquals(10, LaserCannon.VIGILE.ticks);
        assertEquals(60, LaserCannon.ORAGE.ticks);
        assertNull(LaserCannon.of(ItemRegistry.AUTO_TURRET));
        assertNull(LaserCannon.of("unknown"));
        assertEquals(20, LaserCannon.RANGE);
        assertEquals(40, LaserCannon.AURORE.ticks);
        assertEquals(20, LaserCannon.PULSAR.ticks);
    }

    @Test void exactShotsEvenWithPaperFloatRoundingAndAScaledBoss() {
        for (var cannon : LaserCannon.values()) {
            int required = switch(cannon) {case AURORE -> 30; case PULSAR -> 20; case HELIOS -> 15; case VIGILE -> 52;case ORAGE -> 12;};
            for (double max : List.of(20d, 139.25, 380d, 625.95, 750.33, 1024d)) {
                float hp = (float) max;
                for (int i = 1; i <= required; i++) {
                    hp -= (float) cannon.damage(max, hp);
                    assertEquals(max * (required - i) / required, hp, .002);
                    if (i < required) assertTrue(hp > 0);
                }
                assertEquals(0f, hp);
                assertEquals(Math.min(.5,max/required), cannon.damage(max, .5));
            }
        }
    }

    @Test void fiveDistinctBarrelsCoverTheirOriginalBaseAndKeepTheirArticulation() {
        var shapes = new java.util.HashSet<List<List<Float>>>();
        for (var cannon : LaserCannon.values()) {
            var model = LaserModel.geometry(cannon);
            var silhouette = model.stream().filter(LaserModel.Part::moving)
                    .map(p -> List.of(p.x(), p.y(), p.z(), p.w(), p.h(), p.d(), p.roll())).toList();
            assertTrue(shapes.add(silhouette), cannon.name);
            assertTrue(model.size() <= 28);
            assertTrue(model.stream().anyMatch(p -> !p.moving() && p.w() > 32 && p.h() > 32 && p.d() > 32));
            assertTrue(model.stream().anyMatch(p -> p.moving() && p.light()));
            if (cannon == LaserCannon.ORAGE) {
                assertEquals(4, model.stream().filter(p -> p.z() == 22).count());
            } else {
                assertTrue(model.stream().anyMatch(p -> p.moving() && p.z() >= 21
                        && p.y() == LaserModel.PIVOT * 32 && p.x() == 0
                        && (p.light() || cannon == LaserCannon.VIGILE)));
            }
            for (var p : model) {
                var transform = p.shape();
                var centre = transform.getLeftRotation().transform(transform.getScale().mul(.5f))
                        .add(transform.getTranslation());
                assertEquals(p.x() / 32, centre.x, 1e-5);
                assertEquals(p.y() / 32 - LaserModel.PIVOT, centre.y, 1e-5);
                assertEquals(p.z() / 32, centre.z, 1e-5);
            }
        }
    }
}
