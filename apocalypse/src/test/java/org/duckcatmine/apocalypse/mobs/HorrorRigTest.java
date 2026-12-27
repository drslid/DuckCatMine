package org.duckcatmine.apocalypse.mobs;

import org.duckcatmine.apocalypse.mobs.HorrorRig.Action;
import org.duckcatmine.apocalypse.mobs.HorrorRig.Motion;
import org.duckcatmine.apocalypse.mobs.HorrorRig.Pose;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HorrorRigTest {
    private static final Pose REST = new Pose(0, 0);

    private static Motion still(Action action, double seconds) {
        return new Motion(action, Math.PI / 2, false, false, seconds);
    }

    @Test void listeningPlatesOpenSymmetricallyAboutFixedHingesDuringTheTenSecondPause() {
        for (int side : new int[]{-1, 1}) {
            float previous = 0;
            for (long ms : new long[]{0, 100, 350, 600, 700, 9_999}) {
                var plate = HorrorRig.listeningPlate(side, ms, 1, 0, REST);
                assertTrue(side * plate.offset().x >= previous);
                previous = side * plate.offset().x;
                if (ms > 0) assertTrue(plate.offset().z > 4.5f / 16);
                if (ms >= 700) assertTrue(previous > 3.5f / 16);
                var edge = new Vector3f(side * plate.size().x / 2, 0, 0)
                        .rotate(plate.rotation()).add(plate.offset());
                assertEquals(side * 2.7f / 16, edge.x, .00001);
                assertEquals(4.5f / 16, edge.z, .00001);
            }
        }
        assertEquals(6, HorrorRig.PARTS.size());
    }

    @Test void listeningPlatesTurnAndScaleAboutTheHeadNotTheBody() {
        var head = new Pose(-.64f, .18f);
        var base = HorrorRig.listeningPlate(1, 400, 1, 0, REST);
        for (float yaw : new float[]{0, 90, 180, -90}) {
            var plate = HorrorRig.listeningPlate(1, 400, 1.4f, yaw, head);
            var expected = new Vector3f(base.offset()).mul(1.4f).rotate(HorrorRig.rotation(yaw, head));
            assertEquals(0, expected.distance(plate.offset()), .00001);
            assertEquals(1.4f * base.size().y, plate.size().y, .00001);
        }
    }

    @Test void resonantClimbsAndBanksWithoutTwistingAcrossNorth() {
        assertEquals(2f / 70, HorrorRig.turn(179, -179), .001);
        assertEquals(-1f, HorrorRig.turn(90, -10));
        var flat = new Motion(Action.PURSUIT, Math.PI / 2, true, true, 0);
        var up = new Motion(Action.PURSUIT, flat.phase(), true, true, 0, 1, 1);
        for (String part : HorrorRig.PARTS) {
            assertEquals(HorrorRig.pose("walker", part, flat), HorrorRig.pose("walker", part, up));
        }
        assertTrue(HorrorRig.pose("resonant", "right", up).pitch() < HorrorRig.pose("resonant", "right", flat).pitch());
        assertTrue(HorrorRig.pose("resonant", "head", up).pitch() < HorrorRig.pose("resonant", "head", flat).pitch());
        assertTrue(HorrorRig.pose("resonant", "body", up).roll() > HorrorRig.pose("resonant", "body", flat).roll());
    }

    @Test void onlyOneSoftShadowScalesWithTheHostFootprint() {
        for (double width : new double[] { .2, .6, 1.1, 2.5 }) {
            for (String part : HorrorRig.PARTS) {
                float radius = HorrorRig.shadowRadius(part, width);
                float strength = HorrorRig.shadowStrength(radius);
                if (part.equals("body")) {
                    assertTrue(radius >= .25f && radius <= .95f);
                    assertTrue(strength > 0 && strength < .35f);
                } else {
                    assertEquals(0f, radius);
                    assertEquals(0f, strength);
                }
            }
        }
        assertTrue(HorrorRig.shadowRadius("body", 1.1) > HorrorRig.shadowRadius("body", .6));
        for (double width : new double[] { 0, -1, Double.NaN, Double.POSITIVE_INFINITY })
            assertEquals(0, HorrorRig.shadowStrength(HorrorRig.shadowRadius("body", width)));
    }

    @Test void clientRenderedFacingMatchesAllFourTravelDirectionsWithoutInitialEntityYaw(){
        for(double[] move:new double[][]{{0,1},{1,0},{0,-1},{-1,0},{1,1}}){
            float yaw=HorrorRig.motionYaw(move[0],move[1],37);
            // Measured in Minecraft 26.3 DisplayRenderer$ItemDisplayRenderer.submitInner:
            // PoseStack.rotate(Axis.YP, 3.1415927f) is applied AFTER the entity transform.
            var rotation=HorrorRig.rotation(yaw,new HorrorRig.Pose(0,0));
            Vector3f uncorrected=new Vector3f(0,0,1).rotateY((float)Math.PI).rotate(rotation);
            Vector3f face=new Vector3f(0,0,1).rotateY((float)Math.PI).rotate(HorrorRig.itemRendererCorrection()).rotate(rotation);
            double length=Math.hypot(move[0],move[1]);
            assertEquals(-move[0]/length,uncorrected.x,1e-5);assertEquals(-move[1]/length,uncorrected.z,1e-5);
            assertEquals(move[0]/length,face.x,1e-5);assertEquals(move[1]/length,face.z,1e-5);
        }
        assertEquals(37,HorrorRig.motionYaw(0,0,37));
    }
    @Test void rendererCorrectionKeepsJointPositionsAndArticulationInTheAuthoredFrame(){
        Motion motion = new Motion(Action.PURSUIT, Math.PI / 2, true, true, 0);
        for(String kind:HorrorRig.kinds())for(String part:HorrorRig.PARTS)for(float yaw:new float[]{0,90,180,-90}){
            var pose = HorrorRig.pose(kind, part, motion);
            var rotation = HorrorRig.rotation(yaw, pose);
            var offset = HorrorRig.offset(kind, part, .8f, yaw, HorrorRig.pose(kind, "body", motion));
            var expected=new Vector3f(.25f,.1f,.4f).mul(.8f).rotate(rotation).add(offset);
            var rendered=new Vector3f(.25f,.1f,.4f).rotateY((float)Math.PI).rotate(HorrorRig.itemRendererCorrection()).mul(.8f).rotate(rotation).add(offset);
            assertTrue(expected.distance(rendered)<1e-5,kind+"/"+part+" at "+yaw);
        }
    }
    @Test void shouldersAndNeckFollowTheAuthoredSpineButHipsStayAnchored() {
        Pose body = new Pose(.37f, -.19f);
        for (String kind : HorrorRig.kinds()) {
            var layout = HorrorRig.layout(kind);
            assertEquals(6, layout.pivots().size());
            assertTrue(layout.height() > 0);
            var pivot = layout.pivots().get("body");
            assertNotEquals(layout.pivots().get("head"), pivot);
            for (float yaw : new float[]{0, 90, 137, -90}) {
                var root = HorrorRig.offset(kind, "body", .8f, yaw, REST);
                for (String part : HorrorRig.PARTS) {
                    var point = layout.pivots().get(part);
                    var delta = new Vector3f(point.x() - pivot.x(), point.y() - pivot.y(), point.z() - pivot.z());
                    boolean follows = part.equals("head") || part.startsWith("arm_");
                    var expected = delta.mul(.8f / 16).rotate(HorrorRig.rotation(yaw, follows ? body : REST)).add(root);
                    var actual = HorrorRig.offset(kind, part, .8f, yaw, body);
                    assertEquals(0, expected.distance(actual), 1e-5, kind + "/" + part);
                }
            }
        }
    }

    @Test void patrolBreathesAlertTremblesAndPursuitReachesForwardEvenAtRest() {
        for (String kind : HorrorRig.kinds()) {
            var patrol = HorrorRig.pose(kind, "body", still(Action.PATROL, 0));
            assertTrue(patrol.pitch() > 0);
            assertNotEquals(patrol, HorrorRig.pose(kind, "body", still(Action.PATROL, .6)));
            var alert = HorrorRig.pose(kind, "head", still(Action.ALERT, 0));
            var twitch = HorrorRig.pose(kind, "head", still(Action.ALERT, .1));
            assertTrue(alert.pitch() < 0 && alert.roll() > .1);
            assertTrue(Math.abs(twitch.roll() - alert.roll()) > .05);
            assertEquals(twitch, HorrorRig.pose(kind, "head", still(Action.ALERT, .1)));
            assertTrue(HorrorRig.pose(kind, "body", still(Action.PURSUIT, 0)).pitch() > patrol.pitch());
            for (Action action : Action.values()) {
                if (action == Action.LEAP) continue;
                for (String leg : new String[]{"left", "right"}) {
                    assertEquals(0, HorrorRig.pose(kind, leg, still(action, .3)).pitch(), 1e-6);
                }
            }
        }
    }

    @Test void limbsCounterSwingAndStrideLengthIncreasesWithSpeed() {
        var walk = new Motion(Action.PATROL, Math.PI / 2, true, false, 0);
        var run = new Motion(Action.PURSUIT, Math.PI / 2, true, true, 0);
        for (String kind : HorrorRig.kinds()) {
            float left = HorrorRig.pose(kind, "left", run).pitch();
            assertTrue(left > HorrorRig.pose(kind, "left", walk).pitch());
            assertEquals(-left, HorrorRig.pose(kind, "right", run).pitch(), 1e-6);
            float arm = HorrorRig.pose(kind, "arm_left", run).pitch();
            assertTrue(arm < HorrorRig.pose(kind, "arm_right", run).pitch());
            assertTrue(arm < HorrorRig.pose(kind, "arm_left", still(Action.PURSUIT, 0)).pitch());
        }
        assertTrue(Math.abs(HorrorRig.pose("crawler", "arm_left", run).pitch()) < .2);
        assertTrue(Math.abs(HorrorRig.pose("crawler", "arm_left", run).roll()) > .2);
    }

    @Test void slowStepsRemainVisibleAndTheTallestRigKeepsOneBootOnTheGround() {
        // Same short displacement as the Paper probe. Even the crawler must move noticeably.
        var patrol = new Motion(Action.PATROL, .12 / 1.45 * Math.TAU, true, false, 0);
        for (String kind : HorrorRig.kinds()) {
            var left = HorrorRig.rotation(90, HorrorRig.pose(kind, "left", patrol));
            var right = HorrorRig.rotation(90, HorrorRig.pose(kind, "right", patrol));
            assertTrue(Math.abs(left.dot(right)) < .999, kind);
        }
        // Nemesis has 16-pixel legs and the boot extends 4.5 pixels forward in creatures.py.
        for (int step = 0; step < 32; step++) {
            var run = new Motion(Action.PURSUIT, Math.TAU * step / 32, true, true, 0);
            float support = Float.POSITIVE_INFINITY;
            for (String leg : new String[]{"left", "right"}) {
                var toe = new Vector3f(0, -16, 4.5f).rotate(HorrorRig.rotation(0, HorrorRig.pose("nemesis", leg, run)));
                support = Math.min(support, 16 + toe.y);
            }
            assertTrue(support <= 1e-5 && support >= -1);
        }
    }

    @Test void windupHoldsAndReleasesWithoutSnappingBetweenAiAndAttack() {
        for (String kind : new String[]{"spitter", "jumper"}) {
            Action attack = kind.equals("spitter") ? Action.SPIT : Action.LEAP;
            for (String part : HorrorRig.PARTS) {
                var ready = HorrorRig.pose(kind, part, still(Action.CHARGE, Action.CHARGE.durationMs() / 1000.0));
                assertEquals(ready, HorrorRig.pose(kind, part, still(Action.CHARGE, 2)));
                assertEquals(ready, HorrorRig.pose(kind, part, still(attack, 0)));
            }
        }
        assertTrue(HorrorRig.pose("spitter", "head", still(Action.CHARGE, .5)).pitch() < -.3);
        assertTrue(HorrorRig.pose("spitter", "head", still(Action.SPIT, .15)).pitch() > .2);
        assertTrue(HorrorRig.pose("jumper", "body", still(Action.CHARGE, .5)).pitch() > .5);
        assertTrue(HorrorRig.pose("jumper", "arm_left", still(Action.LEAP, .35)).pitch() < -1.5);
        assertTrue(HorrorRig.pose("jumper", "left", still(Action.LEAP, .35)).pitch() < -.5);
        assertTrue(HorrorRig.pose("jumper", "right", still(Action.LEAP, .35)).pitch() > .5);
    }

    @Test void breakerUsesItsHeavyArmAndNemesisRaisesBothBeforeTheSlam() {
        var windup = still(Action.BREAK, .2);
        assertTrue(HorrorRig.pose("breaker", "arm_right", windup).pitch() < -2);
        assertTrue(HorrorRig.pose("breaker", "arm_left", windup).pitch() > -1);
        assertTrue(HorrorRig.pose("breaker", "body", still(Action.BREAK, .36)).pitch() > .3);
        for (String arm : new String[]{"arm_left", "arm_right"}) {
            assertTrue(HorrorRig.pose("nemesis", arm, still(Action.SMASH, .25)).pitch() < -2);
            assertTrue(HorrorRig.pose("nemesis", arm, still(Action.SMASH, .48)).pitch() > -1);
            assertTrue(Math.abs(HorrorRig.pose("nemesis", arm, still(Action.ROAR, .6)).roll()) > .8);
        }
        assertTrue(HorrorRig.pose("nemesis", "head", still(Action.ROAR, .6)).pitch() < -.5);
        assertTrue(HorrorRig.pose("stalker", "arm_right", still(Action.STRIKE, .25)).pitch() < -1);
    }

    @Test void resonantTiltsItsForksOpensItsArmsAndRakesWithOneClaw() {
        String kind = "resonant";
        assertEquals(2, HorrorRig.layout(kind).height());
        assertTrue(HorrorRig.pose(kind, "head", still(Action.PATROL, .9)).roll() > .2);
        assertTrue(HorrorRig.pose(kind, "head", still(Action.PATROL, 2.8)).roll() < -.2);
        var cry = still(Action.ROAR, .6);
        assertTrue(HorrorRig.pose(kind, "head", cry).pitch() < -.4);
        assertTrue(HorrorRig.pose(kind, "arm_left", cry).roll() < -.6);
        assertTrue(HorrorRig.pose(kind, "arm_right", cry).roll() > .6);
        assertTrue(HorrorRig.pose(kind, "body", still(Action.LEAP, .35)).pitch() > .5);
        double contact = HorrorRig.BREACH_IMPACT_MS / 1000.0;
        var raised = still(Action.BREACH, contact - .25);
        assertTrue(HorrorRig.pose(kind, "arm_right", raised).pitch() < -2);
        assertTrue(HorrorRig.pose(kind, "arm_left", raised).pitch() > -1);
        for (String part : HorrorRig.PARTS)
            assertEquals(HorrorRig.pose(kind, part, still(Action.BREAK, .35)),
                    HorrorRig.pose(kind, part, still(Action.BREACH, contact)));
        for (int step = 0; step < 32; step++) {
            var run = new Motion(Action.PURSUIT, Math.TAU * step / 32, true, true, 0);
            float support = Float.POSITIVE_INFINITY;
            for (String leg : new String[]{"left", "right"}) {
                var toe = new Vector3f(0, -12, 4).rotate(HorrorRig.rotation(0, HorrorRig.pose(kind, leg, run)));
                support = Math.min(support, 12 + toe.y);
            }
            assertTrue(support <= 1e-5 && support >= -1);
        }
    }

    @Test void nemesisSignalsTheBreachBeforeTheContactAndRecoversAfterIt() {
        double impact = HorrorRig.BREACH_IMPACT_MS / 1000.0;
        assertEquals(1, impact);
        for (String part : HorrorRig.PARTS) {
            var ready = HorrorRig.pose("nemesis", part, still(Action.CHARGE, .4));
            var contact = HorrorRig.pose("nemesis", part, still(Action.SMASH, .45));
            assertEquals(ready, HorrorRig.pose("nemesis", part, still(Action.BREACH, .4)));
            assertEquals(ready, HorrorRig.pose("nemesis", part, still(Action.BREACH, .75)));
            assertEquals(contact, HorrorRig.pose("nemesis", part, still(Action.BREACH, impact)));
            assertEquals(contact, HorrorRig.pose("nemesis", part, still(Action.BREACH, impact + .1)));
        }
        float falling = HorrorRig.pose("nemesis", "arm_right", still(Action.BREACH, impact - .125)).pitch();
        assertTrue(falling > -2.56 && falling < -.86);
        assertTrue(HorrorRig.pose("nemesis", "body", still(Action.BREACH, impact + .3)).pitch() < .49);
    }

    @Test void everyGestureReturnsToTheCurrentStrideAndKeepsAnglesBounded() {
        for (Action action : Action.values()) {
            if (action == Action.PATROL || action == Action.ALERT || action == Action.PURSUIT) {
                assertEquals(0, action.durationMs());
                continue;
            }
            assertTrue(action.durationMs() > 0);
            double duration = action.durationMs() / 1000.0;
            for (String kind : HorrorRig.kinds()) for (String part : HorrorRig.PARTS) {
                for (int step = 0; step <= 20; step++) {
                    var p = HorrorRig.pose(kind, part, new Motion(action, .8, true, true, duration * step / 20));
                    assertTrue(Math.abs(p.pitch()) < Math.PI && Math.abs(p.roll()) < Math.PI / 2);
                }
                if (action == Action.CHARGE) continue;
                assertEquals(HorrorRig.pose(kind, part, new Motion(Action.PURSUIT, .8, true, true, 8000)),
                        HorrorRig.pose(kind, part, new Motion(action, .8, true, true, duration)));
            }
        }
    }
}
