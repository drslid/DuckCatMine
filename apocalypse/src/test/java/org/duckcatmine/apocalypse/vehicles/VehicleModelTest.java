package org.duckcatmine.apocalypse.vehicles;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class VehicleModelTest {
    @Test void onlyRunningLampsOverrideLightAndNoPartInventsDaylight() {
        var tunnel = new Display.Brightness(0, 0);
        for (VehicleModel model : VehicleModel.values()) {
            int shadows = 0, lamps = 0;
            for (var part : model.parts(Material.RED_CONCRETE)) {
                String role = part.role();
                assertNull(VehicleModel.brightness(role, null));
                if (model.shadowRadius(role) > 0) {
                    assertEquals(VehicleModel.BODY, role);
                    assertTrue(model.shadowRadius(role) < model.hitboxWidth() / 2);
                    shadows++;
                }
                var brightness = VehicleModel.brightness(role, tunnel);
                if (brightness == null) continue;
                assertEquals(0, brightness.getSkyLight());
                assertTrue(brightness.getBlockLight() > 0 && brightness.getBlockLight() < 15);
                assertEquals(VehicleModel.lamp(role, false), part.material());
                assertNotEquals(part.material(), VehicleModel.lamp(role, true));
                lamps++;
            }
            assertEquals(1, shadows);
            assertEquals(model == VehicleModel.WRECK ? 0 : model == VehicleModel.MOTORBIKE ? 2 : 3, lamps);
        }
        assertTrue(VehicleModel.brightness(VehicleModel.HEADLIGHT, tunnel).getBlockLight()
                > VehicleModel.brightness(VehicleModel.TAILLIGHT, tunnel).getBlockLight());
    }

    @Test void lampsOnlyRaiseBlockLightToTheirFloorAndFollowTheRealSkyChannel() {
        for (int sky = 0; sky <= 15; sky++) for (int block = 0; block <= 15; block++) {
            var measured = new Display.Brightness(block, sky);
            assertNull(VehicleModel.brightness(VehicleModel.BODY, measured));
            assertNull(VehicleModel.brightness(null, measured));
            for (String lamp : new String[]{VehicleModel.HEADLIGHT, VehicleModel.TAILLIGHT}) {
                int floor = lamp.equals(VehicleModel.HEADLIGHT) ? 12 : 8;
                var override = VehicleModel.brightness(lamp, measured);
                if (block >= floor) assertNull(override);
                else {
                    assertEquals(sky, override.getSkyLight());
                    assertEquals(floor, override.getBlockLight());
                }
            }
        }
    }

    @Test void eachFinishUsesOnlyItsOwnConcreteAndNeverChangesWrecksGlassOrLights() {
        for (VehicleModel model : VehicleModel.values()) {
            for (var part : model.parts(Material.BLACK_CONCRETE)) {
                String role = part.role();
                String surface = model.surface(role);
                if (model == VehicleModel.WRECK || !part.material().name().endsWith("_CONCRETE") || role.equals("plate")) {
                    assertNull(surface, role);
                    continue;
                }
                String expected = switch (role) {
                    case "wheel", "spare" -> "rubber";
                    case "body", "roof", "stripe", "hood", "fender" -> "paint";
                    default -> "metal";
                };
                assertEquals("duckcatmine:vehicle_" + expected, surface, role);
            }
        }
    }

    @Test void itemCubesRetainAllEightBlockCornersAndAxesWithOrWithoutThePack() {
        for (VehicleModel model : VehicleModel.values()) {
            for (var part : model.parts(Material.CYAN_CONCRETE)) {
                if (model.surface(part.role()) == null) continue;
                var block = part.transformation();
                var item = VehicleModel.itemTransform(block);
                for (int mask = 0; mask < 8; mask++) {
                    var point = new Vector3f(mask & 1, (mask >> 1) & 1, (mask >> 2) & 1);
                    var old = new Vector3f(point).mul(block.getScale()).add(block.getTranslation());
                    var rendered = point.sub(.5f, .5f, .5f).rotateY((float) Math.PI).rotate(item.getRightRotation())
                            .mul(item.getScale()).rotate(item.getLeftRotation()).add(item.getTranslation());
                    assertEquals(0, old.distance(rendered), 1e-5, model + "/" + part.role());
                }
            }
        }
    }
}
