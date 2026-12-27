package org.duckcatmine.apocalypse.mobs;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Shared authored pivots: the pack rebases each mesh to exactly the same joint. Forward is +Z. */
public final class HorrorRig {
    public static final List<String> PARTS=List.of("body","head","arm_left","arm_right","left","right");
    public record Joint(float x,float y,float z) {}
    public record Layout(float height,Map<String,Joint> pivots) {}
    /** Angles in radians in the facing frame. A negative pitch swings a hanging arm forward. */
    public record Pose(float pitch, float roll) {
        private Pose blend(Pose to, double progress) {
            if (progress <= 0) return this;
            if (progress >= 1) return to;
            float t = (float) (progress * progress * (3 - 2 * progress));
            return new Pose(pitch + t * (to.pitch - pitch), roll + t * (to.roll - roll));
        }
    }

    /** Body pitch/roll, head pitch, left/right arm pitch and outward arm roll. Hips keep their stride. */
    private record Stance(float lean, float tilt, float nod, float left, float right, float spread) {
        Pose joint(String part, Pose stride) {
            return switch (part) {
                case "body" -> new Pose(lean, tilt);
                case "head" -> new Pose(nod, -tilt * .5f);
                case "arm_left" -> new Pose(left, -spread);
                case "arm_right" -> new Pose(right, spread);
                default -> stride;
            };
        }
    }

    // The crawler already reaches forward at rest. Rake sideways without lifting its whole forelimb.
    private static final Stance CRAWLER_READY = new Stance(-.10f, 0, -.04f, -.18f, -.18f, .38f);
    private static final Stance CRAWLER_IMPACT = new Stance(.06f, 0, .14f, -.04f, -.04f, 0);

    // The tuning forks turn towards the sound. The arms sweep back to expose the chest bell.
    private static final Stance LISTEN = new Stance(.24f, -.13f, -.08f, -.24f, -.46f, .16f);
    private static final Stance SCREECH = new Stance(-.14f, .04f, -.48f, .32f, .28f, .69f);
    private static final Stance POUNCE = new Stance(.52f, -.15f, -.07f, -1.68f, -1.25f, .25f);
    private static final Stance CLAW_RAISE = new Stance(-.13f, .22f, -.06f, -.51f, -2.52f, .39f);
    private static final Stance CLAW_RAKE = new Stance(.46f, -.19f, .1f, -.36f, -1.16f, .14f);

    public enum Action {
        PATROL(0), ALERT(0), PURSUIT(0), CHARGE(400),
        STRIKE(500, new Stance(.08f, -.10f, -.04f, -.45f, .25f, .25f),
                    new Stance(.34f, .13f, .14f, -.23f, -1.55f, .08f)),
        SPIT(600,   new Stance(-.18f, 0, -.42f, -.24f, -.24f, .26f),
                    new Stance(.44f, 0, .28f, .34f, .34f, .30f)),
        LEAP(800,   new Stance(.58f, 0, .18f, .65f, .65f, .42f),
                    new Stance(.27f, 0, -.16f, -1.91f, -1.74f, .17f)),
        BREAK(700,  new Stance(-.11f, .15f, -.08f, -.53f, -2.40f, .28f),
                    new Stance(.38f, -.15f, .18f, -.30f, -1.12f, .12f)),
        SMASH(900,  new Stance(-.17f, 0, -.27f, -2.56f, -2.56f, .34f),
                    new Stance(.49f, 0, .33f, -.86f, -.86f, .16f)),
        BREACH(1500, SMASH.ready, SMASH.impact),
        ROAR(1200,  new Stance(.32f, 0, .32f, -.40f, -.40f, .16f),
                    new Stance(-.18f, 0, -.65f, .12f, .12f, .95f));

        private final long durationMs;
        private final Stance ready, impact;

        Action(long durationMs) { this(durationMs, null, null); }
        Action(long durationMs, Stance ready, Stance impact) {
            this.durationMs = durationMs;
            this.ready = ready;
            this.impact = impact;
        }

        /** Zero for continuous states. CHARGE holds its last frame until the ability actually fires. */
        public long durationMs() { return durationMs; }
    }

    /** The siege clock and the rig strike the door at the same instant, even without the pack. */
    public static final long BREACH_IMPACT_MS = 1000;

    /** Phase advances with distance. Seconds come from the scenario clock, relative to the start for gestures. */
    public record Motion(Action action, double phase, boolean moving, boolean running, double seconds,
                         float climb, float bank) {
        public Motion(Action action, double phase, boolean moving, boolean running, double seconds) {
            this(action, phase, moving, running, seconds, 0, 0);
        }
    }

    static float turn(float previous, float current) {
        return (float) Math.clamp(Math.IEEEremainder(current - previous, 360) / 70, -1, 1);
    }
    private static final Map<String,Layout> LAYOUTS=load();
    private HorrorRig() {}
    private static Map<String,Layout> load(){
        try(var reader=new InputStreamReader(Objects.requireNonNull(HorrorRig.class.getResourceAsStream("/horror-rigs.json")),StandardCharsets.UTF_8)){
            var root=JsonParser.parseReader(reader).getAsJsonObject();
            if(root.get("version").getAsInt()!=2)throw new IllegalArgumentException("Version de rig inconnue");
            Map<String,Layout> layouts=new LinkedHashMap<>();
            for(var entry:root.getAsJsonObject("models").entrySet()){
                var model=entry.getValue().getAsJsonObject();Map<String,Joint> joints=new LinkedHashMap<>();
                for(String part:PARTS){var p=model.getAsJsonObject("pivots").getAsJsonArray(part);joints.put(part,new Joint(p.get(0).getAsFloat(),p.get(1).getAsFloat(),p.get(2).getAsFloat()));}
                layouts.put(entry.getKey(),new Layout(model.get("height").getAsFloat()/16,Map.copyOf(joints)));
            }
            return Collections.unmodifiableMap(layouts);
        }catch(Exception e){throw new IllegalStateException("Articulations du bestiaire invalides",e);}
    }
    public static Set<String> kinds(){return LAYOUTS.keySet();}
    public static Layout layout(String kind){return Objects.requireNonNull(LAYOUTS.get(kind),kind);}

    /** All six displays ride the same hidden host. Only its torso owns a vanilla contact shadow. */
    static float shadowRadius(String part, double width) {
        if (!"body".equals(part) || !Double.isFinite(width) || width <= 0) return 0;
        return (float) Math.clamp(width * .65, .25, .95);
    }

    static float shadowStrength(float radius) {
        return radius > 0 ? .20f + .12f * radius : 0;
    }

    public static float motionYaw(double dx,double dz,float stationary){
        return dx*dx+dz*dz<.0001?stationary:(float)Math.toDegrees(Math.atan2(-dx,dz));
    }
    public static Vector3f offset(String kind, String part, float scale, float yaw, Pose body) {
        var pivots = layout(kind).pivots();
        Joint p = pivots.get(part);
        var joint = new Vector3f(p.x, p.y, p.z);
        // The neck and shoulders travel with the torso. Hip sockets stay fixed even when it twists.
        if (part.equals("head") || part.startsWith("arm_")) {
            Joint root = pivots.get("body");
            joint.sub(root.x, root.y, root.z).rotateZ(body.roll).rotateX(body.pitch).add(root.x, root.y, root.z);
        }
        return joint.sub(8, 0, 8).mul(scale / 16).rotateY((float) Math.toRadians(-yaw));
    }
    public static Quaternionf rotation(float yaw,Pose pose){
        return new Quaternionf().rotateY((float)Math.toRadians(-yaw)).rotateX(pose.pitch()).rotateZ(pose.roll());
    }
    /** Vanilla 26.3 ItemDisplayRenderer.submitInner rotates the mesh by PI around Y after our transform. */
    public static Quaternionf itemRendererCorrection(){
        return new Quaternionf(0,1,0,0);
    }
    record Plate(Vector3f offset, Quaternionf rotation, Vector3f size) {}

    /** Two ear shields hinge out from the edges of the Resonant's porcelain face.
     * Coordinates in pixels relative to its head pivot (8,24,10). Forward is +Z. */
    static Plate listeningPlate(int side, long elapsed, float scale, float yaw, Pose head) {
        float t = Math.clamp(elapsed / 700f, 0f, 1f);
        float angle = side * 2.26f * t * t * (3 - 2 * t);
        float pixel = scale / 16;
        var rotation = rotation(yaw, head);
        var centre = new Vector3f(-side * 1.325f, 0, 0).rotateY(angle)
                .add(side * 2.7f, 2, 4.5f).mul(pixel).rotate(rotation);
        return new Plate(centre, rotation.rotateY(angle), new Vector3f(2.65f, 6.2f, .8f).mul(pixel));
    }

    public static Pose pose(String kind, String part, Motion motion) {
        Action action = motion.action;
        boolean low = kind.equals("crawler");
        boolean resonant = kind.equals("resonant");
        Pose stride = gait(part, motion, low, resonant);
        if (resonant) stride = scramble(part, motion, stride);
        if (action.durationMs == 0) return stride;
        double t = Math.max(0, motion.seconds * 1000 / action.durationMs);
        boolean charging = action == Action.CHARGE;
        if (charging) {
            action = switch (kind) {
                case "spitter" -> Action.SPIT;
                case "jumper" -> Action.LEAP;
                case "breaker", "abomination" -> Action.BREAK;
                case "nemesis" -> Action.SMASH;
                default -> Action.STRIKE;
            };
        } else if (t >= 1) return stride;

        Stance prep = low ? CRAWLER_READY : action.ready;
        Stance strike = low ? CRAWLER_IMPACT : action.impact;
        if (resonant) {
            switch (action) {
                case ROAR -> { prep = LISTEN; strike = SCREECH; }
                case LEAP -> strike = POUNCE;
                case BREACH, BREAK -> { prep = CLAW_RAISE; strike = CLAW_RAKE; }
            }
        }
        Pose ready = prep.joint(part, stride);
        if (charging) return stride.blend(ready, t);
        if (action == Action.BREACH) {
            double ms = motion.seconds * 1000;
            if (ms < BREACH_IMPACT_MS - 250) return stride.blend(ready, ms / Action.CHARGE.durationMs);
            Pose hit = strike.joint(part, stride);
            if (ms < BREACH_IMPACT_MS) return ready.blend(hit, 1 + (ms - BREACH_IMPACT_MS) / 250);
            return hit.blend(stride, (ms - BREACH_IMPACT_MS - 100) / 400);
        }
        // Spit and leap have already wound up in the AI. Other events include their own anticipation.
        double windup = action == Action.SPIT || action == Action.LEAP ? 0 : .28;
        if (t < windup) return stride.blend(ready, t / windup);
        Pose impact = strike.joint(part, stride);
        if (action == Action.LEAP && (part.equals("left") || part.equals("right"))) {
            // Fold one leg under the body, trail the other, then extend for landing.
            impact = new Pose(part.equals("left") ? -.68f : .91f, 0);
        }
        if (action == Action.ROAR && part.equals("head")) {
            impact = new Pose(impact.pitch, .09f * (float) Math.sin(22 * motion.seconds));
        }
        if (t < windup + .22) return ready.blend(impact, (t - windup) / .22);
        double release = switch (action) {
            case LEAP, ROAR -> .70;
            case SPIT -> .30;
            default -> .54;
        };
        return impact.blend(stride, (t - release) / (1 - release));
    }

    /** Lift the leading foot on stairs, counterbalance the torso with the outside claw in turns. */
    private static Pose scramble(String part, Motion motion, Pose stride) {
        float up = motion.climb, turn = motion.bank;
        if (up == 0 && turn == 0) return stride;
        float side = part.endsWith("left") ? -1 : 1;
        float lift = Math.max(0, side * (float) Math.sin(motion.phase)) * up;
        return switch (part) {
            case "body" -> new Pose(stride.pitch + .22f * up, stride.roll + .29f * turn);
            case "head" -> new Pose(stride.pitch - .30f * up, stride.roll - .17f * turn);
            case "left", "right" -> new Pose(stride.pitch - .44f * lift, stride.roll);
            case "arm_left", "arm_right" -> new Pose(stride.pitch - .37f * up + .2f * lift,
                    stride.roll + side * (.14f * up + .54f * Math.max(0, side * turn)));
            default -> stride;
        };
    }

    private static Pose gait(String part, Motion motion, boolean low, boolean resonant) {
        float wave = motion.moving ? (float) Math.sin(motion.phase) : 0;
        boolean patrol = motion.action == Action.PATROL, alert = motion.action == Action.ALERT;
        float breath = patrol ? (float) Math.sin(2.2 * motion.seconds) : 0;
        // Below the 5 Hz Nyquist limit of the two-tick display update. Visible even when footsteps stop.
        float tremor = alert ? (float) (.7 * Math.sin(19 * motion.seconds) + .3 * Math.sin(27 * motion.seconds)) : 0;
        float effort = motion.running ? 1 : patrol ? .55f : .76f;
        return switch (part) {
            // Twelve-pixel shins and long toes allow a longer stride without losing contact.
            case "left", "right" -> new Pose((part.equals("left") ? 1 : -1) * wave * effort *
                    (low ? .22f : resonant ? .62f : .54f), 0);
            case "arm_left", "arm_right" -> {
                float side = part.equals("arm_left") ? -1 : 1;
                float swing = side * wave * effort;
                if (low) yield new Pose(-.07f + .07f * swing, side * .14f + .17f * swing);
                if (resonant) {
                    float reach = patrol ? -.04f : alert ? -.15f - .07f * tremor : -.39f;
                    yield new Pose(reach + .89f * swing, side * (.18f + .09f * Math.abs(swing)));
                }
                float reach = patrol ? -.14f : alert ? -.38f - .06f * tremor : -.56f;
                yield new Pose(reach + .68f * swing, side * (alert ? .24f : .13f));
            }
            case "body" -> {
                if (resonant) yield new Pose(patrol ? .12f + .034f * breath : alert ? .04f : .42f,
                        .104f * wave + .046f * tremor);
                float lean = patrol ? .17f + .02f * breath : alert ? .03f + .04f * tremor : .27f;
                yield new Pose(low ? .09f * lean : lean, (low ? .025f : .054f) * wave + .018f * tremor);
            }
            case "head" -> {
                if (resonant) {
                    if (alert) yield new Pose(-.12f + .04f * tremor, .24f + .12f * tremor);
                    // The head sweeps from side to side when listening, then locks on during the charge.
                    if (patrol) yield new Pose(.06f + .026f * breath, .22f * (float) Math.sin(1.7 * motion.seconds));
                    yield new Pose(-.06f, -.055f * wave);
                }
                if (alert) yield new Pose(-.11f + .055f * tremor, .19f + .10f * tremor);
                yield new Pose(patrol ? .095f + .018f * breath : .02f, .035f * breath - .026f * wave);
            }
            default -> throw new IllegalArgumentException("Articulation inconnue : " + part);
        };
    }
}
