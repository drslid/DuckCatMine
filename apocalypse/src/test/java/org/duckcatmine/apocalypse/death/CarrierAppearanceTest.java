package org.duckcatmine.apocalypse.death;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class CarrierAppearanceTest {
    @Test void packStaysBehindTheChestAsTheZombieTurns() {
        var anchor = new Vector3f(0, -1.5f, 0);
        for (int yaw : new int[]{0, 90, 180, 270, -45}) {
            float angle = (float) Math.toRadians(yaw);
            Vector3f forward = new Vector3f(-(float) Math.sin(angle), 0, (float) Math.cos(angle));
            for (var part : CarrierAppearance.PACK) {
                var pose = part.pose(yaw, 1, anchor);
                Vector3f center = new Vector3f(pose.getScale()).mul(.5f).rotate(pose.getLeftRotation())
                        .add(pose.getTranslation()).sub(anchor);
                assertTrue(center.dot(forward) < -.15);
                assertTrue(center.y() > .8 && center.y() < 1.65);
                assertEquals(0, center.cross(forward).y(), .0001f);
            }
        }
        assertEquals(new Vector3f(0, -1.5f, 0), anchor);
    }

    @Test void scalesBothStrapsAndOffsetsWithTheHost() {
        var part = CarrierAppearance.PACK.getFirst();
        var normal = part.pose(0, 1, new Vector3f());
        var large = part.pose(0, 1.5f, new Vector3f(1, 2, 3));
        assertEquals(new Vector3f(normal.getTranslation()).mul(1.5f).add(1, 2, 3), large.getTranslation());
        assertEquals(new Vector3f(normal.getScale()).mul(1.5f), large.getScale());
    }
}
