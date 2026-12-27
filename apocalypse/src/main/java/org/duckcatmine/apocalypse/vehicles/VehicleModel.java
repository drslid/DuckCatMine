package org.duckcatmine.apocalypse.vehicles;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Car bodies built from item and block displays, all placed at the car centre (ground level) and offset by their transformation,
 * so one yaw turns the whole model. Local axes: x towards the left side, y up, z towards the front.
 */
public enum VehicleModel {
    // Stable identifiers are written to vehicle_state. Dimensions use the existing road chassis.
    SEDAN("voiture", Chassis.CAR, 2, 9, 1, 1, .5),
    WRECK("épave", Chassis.CAR, 2, 0, 1, 1, .5),
    MOTORBIKE("moto", Chassis.BIKE, 2, 0, 1.25, .35, .5),
    VAN("camionnette", Chassis.VAN, 4, 27, .85, 1.6, .7),
    JEEP("4x4", Chassis.FIELD, 4, 18, 1, 1.3, .6),
    SUV("SUV Traverse", Chassis.FIELD, 4, 27, 1.04, 1.35, .66),
    PICKUP("pick-up Silex", Chassis.FIELD, 2, 36, .96, 1.45, .72),
    PATROL("blindé Bastion", Chassis.FIELD, 4, 18, .83, 1.8, .91),
    AMBULANCE("ambulance Relève", Chassis.VAN, 4, 27, .94, 1.5, .76),
    TRUCK("camion Fret", Chassis.VAN, 2, 54, .78, 2, .95),
    COUPE("coupé Éclair", Chassis.CAR, 2, 9, 1.18, 1, .72),
    SPEEDBOAT("hors-bord Rafale", Chassis.SKIFF, 2, 9, 1.28, 1.25, .92),
    RIVER_PATROL("patrouilleur Roseau", Chassis.LAUNCH, 4, 27, .88, 1.8, .68),
    HULK("épave nautique", Chassis.LAUNCH, 0, 0, 1, 1, 1);

    private enum Chassis {
        CAR(2.3f,1.75f,.75,1.85,.40,"sedan"),
        BIKE(1.1f,1.3f,.2,.85,.62,"motorbike"),
        VAN(2.6f,2.4f,.85,2.3,.80,"van"),
        FIELD(2.4f,2.2f,.8,2,.95,"jeep"),
        SKIFF(2.2f,1.5f,.77,1.9,.45,"motorbike"),
        LAUNCH(2.3f,2.25f,.82,1.95,.52,"jeep");

        final float width, height;
        final double halfWidth, halfLength, seatY;
        final String sound;
        Chassis(float width,float height,double halfWidth,double halfLength,double seatY,String sound) {
            this.width=width; this.height=height; this.halfWidth=halfWidth;
            this.halfLength=halfLength; this.seatY=seatY; this.sound=sound;
        }
    }

    private final String label;
    private final Chassis chassis;
    private final int seats, slots;
    private final double speed, tank, consumption;

    VehicleModel(String label, Chassis chassis, int seats, int slots, double speed, double tank, double consumption) {
        this.label=label; this.chassis=chassis; this.seats=seats; this.slots=slots;
        this.speed=speed; this.tank=tank; this.consumption=consumption;
    }

    /** Infected heavy enough to reach someone sitting in a car or a van. */
    public static final java.util.Set<String> HEAVY_INFECTED = java.util.Set.of("breaker", "abomination", "nemesis");
    private static final double[][] CAR_SEATS = {{0.42, -0.05}, {-0.42, -0.05}, {0.42, -0.90}, {-0.42, -0.90}};
    private static final double[][] VAN_SEATS = {{0.45, 1.05}, {-0.45, 1.05}, {0.45, -0.40}, {-0.45, -0.40}};
    private static final double[][] BIKE_SEATS = {{0, -0.15}, {0, -0.75}};

    public boolean afloat() { return chassis == Chassis.SKIFF || chassis == Chassis.LAUNCH; }
    public boolean drivable() { return this != WRECK && this != HULK; }
    public boolean shields() { return drivable() && this != MOTORBIKE && this != SPEEDBOAT; }
    public int seatCount() { return seats; }
    public double[] seat(int index) {
        return (chassis == Chassis.BIKE ? BIKE_SEATS : chassis == Chassis.VAN ? VAN_SEATS : CAR_SEATS)[index];
    }
    double seatY() { return chassis.seatY; }
    String soundBank() { return chassis.sound; }
    Material paint(Material requested) {
        return this == PATROL ? Material.GREEN_CONCRETE : this == AMBULANCE ? Material.WHITE_CONCRETE : requested;
    }
    public double speedFactor() { return speed; }
    public double tankFactor() { return tank; }
    public double fuelFactor() { return consumption; }
    double impactDamage(double raw) { return this == PATROL ? raw * .6 : raw; }
    public double climb() { return offroad() ? 1.55 : 1.05; }
    public boolean offroad() { return chassis == Chassis.FIELD && this != SUV; }
    public float hitboxWidth() { return chassis.width; }
    public float hitboxHeight() { return chassis.height; }
    public double halfWidth() { return chassis.halfWidth; }
    public double halfLength() { return chassis.halfLength; }
    public int holdSlots() { return slots; }
    public String label() { return label; }

    public record Part(String role, Material material, Transformation transformation) {}
    /** Short-wheelbase cab-over. The rear box sits behind the driver and leaves the windscreen clear. */
    private List<Part> utility(Material paint) {
        boolean medic = this == AMBULANCE;
        var parts = new ArrayList<Part>();
        Material cab = medic ? Material.WHITE_CONCRETE : paint;
        parts.add(part(BODY, cab, -1,.38,-2.45,2,.72,4.90));
        parts.add(part("glass", Material.GRAY_STAINED_GLASS,-.94,1.10,.35,1.88,.89,1.96));
        parts.add(part("roof",cab,-.98,1.99,.32,1.96,.14,2.03));
        parts.add(part("roof",medic ? cab : Material.LIGHT_GRAY_CONCRETE,-1,1.10,-2.45,2,1.24,2.76));
        parts.add(part("doors",Material.GRAY_CONCRETE,-.86,.76,-2.48,1.72,1.45,.04));
        parts.add(part("rack",Material.BLACK_CONCRETE,-.024,.77,-2.50,.048,1.44,.04));
        parts.add(part("grille",Material.BLACK_CONCRETE,-.55,.62,2.44,1.1,.36,.04));
        parts.add(part("bumper",Material.GRAY_CONCRETE,-1,.34,2.43,2,.19,.09));
        double[] axles = medic ? new double[]{-1.77,1.18} : new double[]{-2.15,-1.34,1.18};
        for (double z : axles)
            parts.add(part("rack",Material.LIGHT_GRAY_CONCRETE,-1.032,.22,z+.22,2.064,.34,.34));
        parts.add(part("rack",Material.BLACK_CONCRETE,-1.04,1.26,.39,2.08,.14,.33));
        parts.add(part("stripe",cab,-.99,1.88,2.21,1.98,.12,.19));
        for (int side : new int[]{-1,1}) {
            double x = side < 0 ? -1.02 : .72;
            for (double z : axles)
                parts.add(part("wheel",Material.BLACK_CONCRETE,x,0,z,.30,.78,.78));
            parts.add(light(HEADLIGHT,side*.77-.14,.75,2.44,.28,.19,.05));
            parts.add(part("rack",Material.GRAY_CONCRETE,side*.98-.035,1.09,2.19,.07,.92,.11));
            double wall = side < 0 ? -1.025 : .995;
            if (medic) {
                parts.add(part("stripe",Material.RED_CONCRETE,wall,.92,-2.42,.03,.15,4.81));
                parts.add(part("stripe",Material.CYAN_CONCRETE,wall,1.58,-1.62,.03,.23,.96));
                parts.add(part("stripe",Material.CYAN_CONCRETE,wall,1.23,-1.25,.03,.93,.22));
                parts.add(part("beacon", Material.BLUE_STAINED_GLASS,side*.53-.25,2.13,1.53,.5,.18,.33));
            } else {
                for (int i=0;i<4;i++) parts.add(part("rack",Material.GRAY_CONCRETE,wall,1.1,-2.39+i*.83,.03,1.25,.07));
                parts.add(part("stripe",Material.ORANGE_CONCRETE,wall,.88,-2.41,.03,.14,2.68));
            }
        }
        parts.add(light(TAILLIGHT,-.94,.55,-2.49,1.88,.13,.05));
        return parts;
    }

    private List<Part> crossover(Material paint) {
        boolean patrol = this == PATROL, sport = this == COUPE, bed = this == PICKUP;
        Material shell = patrol ? Material.GREEN_CONCRETE : paint;
        var parts = new ArrayList<Part>();
        double deck = sport ? .83 : 1.13, top = sport ? 1.53 : 1.95;
        double rear = bed ? -.57 : sport ? -1.08 : -1.86;
        double axle = sport ? .62 : .8;
        parts.add(part(BODY,shell,-.95,.36,-2.09,1.90,deck-.36,4.18));
        parts.add(part("glass",patrol ? Material.BLACK_STAINED_GLASS : Material.GRAY_STAINED_GLASS,
                -.87,deck,rear,1.74,top-deck,.93-rear));
        parts.add(part("roof",shell,-.89,top,rear,1.78,.11,.93-rear));
        parts.add(part("grille",Material.BLACK_CONCRETE,-.54,deck-.35,2.08,1.08,.29,.045));
        parts.add(part("bumper",Material.GRAY_CONCRETE,-.98,.32,2.08,1.96,.17,.12));
        for (double z : new double[]{-1.34,1.30})
            parts.add(part("rack",patrol ? Material.GRAY_CONCRETE : Material.LIGHT_GRAY_CONCRETE,
                    -1.015,axle*.27,z-axle*.23,2.03,axle*.46,axle*.46));
        if (sport) {
            for (double x : new double[]{-.32,.12})
                parts.add(part("stripe", Material.BLACK_CONCRETE,x,deck,.97,.20,.015,1.10));
        } else {
            parts.add(part("bumper",Material.BLACK_CONCRETE,-1.0,.38,-.88,2,.12,1.76));
        }
        for (int side : new int[]{-1,1}) {
            parts.add(part("rack",Material.BLACK_CONCRETE,side*.86-.045,deck,.81,.09,top-deck,.12));
            if (!sport && !bed)
                parts.add(part("rack",Material.BLACK_CONCRETE,side*.86-.045,deck,-.52,.09,top-deck,.12));
            for (double z : new double[]{-1.34,1.30})
                parts.add(part("wheel",Material.BLACK_CONCRETE,side*.86-.14,0,z-axle/2,.28,axle,axle));
            parts.add(light(HEADLIGHT,side*.73-.17,deck-.2,2.08,.34,.14,.05));
            parts.add(part("rack",Material.BLACK_CONCRETE,side*.86-.04,deck,rear,.08,top-deck,.12));
            if (bed) parts.add(part("fender",shell,side*.88-.07,deck,-2.08,.14,.39,1.50));
            if (this == SUV) parts.add(part("rack",Material.BLACK_CONCRETE,side*.68-.05,top+.11,-1.62,.1,.09,2.3));
            if (patrol) {
                parts.add(part("doors",Material.GRAY_CONCRETE,side*.94-.045,.80,-1.76,.09,.69,2.68));
                parts.add(part("rack",Material.BLACK_CONCRETE,side*.47-.06,.49,2.12,.12,.89,.12));
            }
            if (sport) parts.add(part("rack",Material.BLACK_CONCRETE,side*.62-.055,deck,-1.9,.11,.23,.18));
        }
        if (bed) {
            parts.add(part("doors",Material.GRAY_CONCRETE,-.81,deck,-2,1.62,.035,1.41));
            parts.add(part("fender",shell,-.82,deck,-2.09,1.64,.36,.10));
        }
        if (patrol) parts.add(part("hood",Material.GRAY_CONCRETE,-.57,top+.11,-1.16,1.14,.12,.91));
        if (sport) parts.add(part("rack",Material.BLACK_CONCRETE,-.96,deck+.23,-2.03,1.92,.08,.32));
        parts.add(light(TAILLIGHT,-.87,deck-.19,-2.13,1.74,.12,.045));
        return parts;
    }


    static final String BODY = "body";
    static final String HEADLIGHT = "headlight";
    static final String TAILLIGHT = "taillight";

    /** Stepped bow, stern drive and rub rails. Only the river launch has a canopy. */
    private List<Part> boat(Material paint) {
        var parts = new ArrayList<Part>();
        boolean patrol = this == RIVER_PATROL;
        Material hull = drivable() ? paint : Material.POLISHED_BLACKSTONE;
        parts.add(part(BODY, hull, -.91,-.27,-1.81,1.82,.59,3.17));
        parts.add(part("hood", hull, -.73,.01,1.36,1.46,.44,.47));
        parts.add(part("hood", hull, -.46,.21,1.83,.92,.28,.33));
        parts.add(part("engine", Material.BLACK_CONCRETE, -.32,-.28,-2.16,.64,.99,.38));
        if (!drivable()) {
            parts.add(part("rust", Material.BROWN_TERRACOTTA, -.85,.32,-1.53,.39,.27,2.5));
            return parts;
        }
        parts.add(part("hood", hull, -.81,.32,.78,1.62,.13,.58));
        parts.add(part("glass", Material.LIGHT_BLUE_STAINED_GLASS, -.78,.45,.73,1.56,patrol ? 1.27 : .39,.08));
        parts.add(part("stripe", patrol ? Material.GRAY_CONCRETE : Material.WHITE_CONCRETE,
                -.34,.45,1.04,.68,.03,.77));
        for (int side : new int[]{-1,1}) {
            parts.add(part("fender", hull, side*.84-.10,.32,-1.81,.20,.27,3.17));
            parts.add(part("bumper", Material.BLACK_CONCRETE, side*.94-.04,.25,-1.80,.08,.14,3.16));
            parts.add(light(HEADLIGHT,side*.56-.11,.28,1.81,.22,.12,.04));
            if (patrol) for (double z : new double[]{-1.42,.71})
                parts.add(part("rack", Material.GRAY_CONCRETE, side*.78-.045,.55,z,.09,1.17,.09));
        }
        if (patrol) {
            parts.add(part("roof", hull, -.91,1.72,-1.48,1.82,.12,2.39));
            parts.add(part("rack", Material.GRAY_CONCRETE, -.49,1.84,-.35,.98,.18,.27));
        }
        parts.add(light(TAILLIGHT,-.26,.49,-2.18,.52,.11,.04));
        return parts;
    }

    public List<Part> parts(Material paint) {
        if (afloat()) return boat(paint);
        List<Part> parts = new ArrayList<>();
        if (this == WRECK) {
            parts.add(part(BODY, Material.BLACKSTONE, -0.95, 0.10, -2.10, 1.90, 0.60, 4.20));
            parts.add(part("roof", Material.COAL_BLOCK, -0.86, 1.22, -1.15, 1.72, 0.08, 1.80));
            for (double x : new double[]{-0.86, 0.78})
                for (double z : new double[]{-1.15, 0.57}) parts.add(part("pillar", Material.POLISHED_BLACKSTONE, x, 0.70, z, 0.08, 0.52, 0.08));
            parts.add(part("rust", Material.BROWN_TERRACOTTA, -0.80, 0.70, 0.95, 1.60, 0.04, 1.00));
            for (double x : new double[]{-0.97, 0.72})
                for (double z : new double[]{-1.55, 1.00}) parts.add(part("rim", Material.DEEPSLATE, x, 0.0, z, 0.25, 0.32, 0.55));
            return parts;
        }
        if (this == MOTORBIKE) {
            for(double x:new double[]{-.34,.17}) parts.add(part("rack",Material.GRAY_CONCRETE,x,.48,-1.03,.17,.29,.45));
            parts.add(part(BODY, paint, -0.20, 0.55, -0.35, 0.40, 0.30, 0.95));                    // tank and frame
            parts.add(part("seat", Material.BLACK_WOOL, -0.18, 0.80, -0.95, 0.36, 0.10, 0.75));
            parts.add(part("engine", Material.GRAY_CONCRETE, -0.17, 0.25, -0.35, 0.34, 0.30, 0.55));
            parts.add(part("exhaust", Material.LIGHT_GRAY_CONCRETE, 0.17, 0.25, -1.15, 0.10, 0.10, 0.85));
            parts.add(part("fork", Material.LIGHT_GRAY_CONCRETE, -0.07, 0.30, 0.70, 0.14, 0.75, 0.10));
            parts.add(part("handlebar", Material.BLACK_CONCRETE, -0.38, 1.02, 0.62, 0.76, 0.06, 0.08));
            parts.add(part("wheel", Material.BLACK_CONCRETE, -0.08, 0.0, 0.55, 0.16, 0.58, 0.58));
            parts.add(part("wheel", Material.BLACK_CONCRETE, -0.08, 0.0, -1.20, 0.16, 0.58, 0.58));
            parts.add(part("fender", paint, -0.11, 0.56, -1.25, 0.22, 0.06, 0.62));
            parts.add(light(HEADLIGHT, -0.10, 0.86, 0.80, 0.20, 0.16, 0.06));
            parts.add(light(TAILLIGHT, -0.08, 0.80, -1.35, 0.16, 0.08, 0.04));
            return parts;
        }
        if (this == AMBULANCE || this == TRUCK) return utility(paint);
        if (this == SUV || this == PATROL || this == PICKUP || this == COUPE) return crossover(paint);
        if (this == VAN) {
            for(double x:new double[]{-.95,.87}) parts.add(part("rack",Material.BLACK_CONCRETE,x,2.15,-2.16,.08,.14,3.04));
            parts.add(part(BODY, paint, -1.00, 0.35, -2.45, 2.00, 1.75, 4.20));                    // cargo box and cabin
            parts.add(part("hood", paint, -1.00, 0.35, 1.75, 2.00, 0.85, 0.70));
            parts.add(part("glass", Material.BLACK_STAINED_GLASS, -0.92, 1.25, 1.70, 1.84, 0.75, 0.06));  // windscreen
            for (double x : new double[]{-1.01, 0.99}) parts.add(part("glass", Material.BLACK_STAINED_GLASS, x, 1.25, 0.70, 0.02, 0.62, 0.95));
            parts.add(part("roof", Material.WHITE_CONCRETE, -0.98, 2.10, -2.40, 1.96, 0.05, 4.10));
            parts.add(part("stripe", Material.ORANGE_CONCRETE, -1.01, 0.95, -2.40, 2.02, 0.12, 4.05));
            for (double x : new double[]{-1.03, 0.73})
                for (double z : new double[]{-1.85, 1.35}) parts.add(part("wheel", Material.BLACK_CONCRETE, x, 0.0, z, 0.30, 0.66, 0.66));
            parts.add(light(HEADLIGHT, 0.50, 0.75, 2.44, 0.36, 0.18, 0.04));
            parts.add(light(HEADLIGHT, -0.86, 0.75, 2.44, 0.36, 0.18, 0.04));
            parts.add(light(TAILLIGHT, -0.95, 0.80, -2.48, 1.90, 0.12, 0.04));
            parts.add(part("bumper", Material.GRAY_CONCRETE, -1.02, 0.30, 2.42, 2.04, 0.18, 0.10));
            parts.add(part("bumper", Material.GRAY_CONCRETE, -1.02, 0.30, -2.52, 2.04, 0.18, 0.10));
            parts.add(part("doors", Material.GRAY_CONCRETE, -0.55, 0.45, -2.47, 0.02, 1.55, 0.02));
            return parts;
        }
        if (this == JEEP) {
            for(double x:new double[]{-.65,.55}) parts.add(part("grille",Material.GRAY_CONCRETE,x,.58,2.18,.1,.76,.1));
            parts.add(part(BODY, paint, -1.00, 0.55, -2.15, 2.00, 0.80, 4.30));                    // lifted body
            parts.add(part("glass", Material.BLACK_STAINED_GLASS, -0.92, 1.35, -1.55, 1.84, 0.80, 2.55));
            parts.add(part("roof", paint, -0.95, 2.15, -1.60, 1.90, 0.10, 2.65));
            parts.add(part("headliner", Material.GRAY_WOOL, -0.90, 2.145, -1.55, 1.80, -0.02, 2.55));
            parts.add(part("rack", Material.BLACK_CONCRETE, -0.85, 2.25, -1.40, 1.70, 0.08, 2.20));
            for (double x : new double[]{-1.08, 0.70})
                for (double z : new double[]{-1.70, 1.00}) parts.add(part("wheel", Material.BLACK_CONCRETE, x, 0.0, z, 0.38, 0.88, 0.85));
            parts.add(part("spare", Material.BLACK_CONCRETE, -0.40, 0.85, -2.45, 0.80, 0.80, 0.25));
            parts.add(light(HEADLIGHT, 0.50, 0.95, 2.14, 0.36, 0.18, 0.04));
            parts.add(light(HEADLIGHT, -0.86, 0.95, 2.14, 0.36, 0.18, 0.04));
            parts.add(light(TAILLIGHT, -0.95, 1.00, -2.18, 1.90, 0.12, 0.04));
            parts.add(part("bumper", Material.BLACK_CONCRETE, -1.04, 0.45, 2.12, 2.08, 0.25, 0.14));
            parts.add(part("bumper", Material.BLACK_CONCRETE, -1.04, 0.45, -2.25, 2.08, 0.25, 0.12));
            parts.add(part("grille", Material.GRAY_CONCRETE, -0.45, 0.75, 2.15, 0.90, 0.30, 0.03));
            return parts;
        }
        parts.add(part(BODY, paint, -0.95, 0.30, -2.10, 1.90, 0.60, 4.20));
        parts.add(part("glass", Material.BLACK_STAINED_GLASS, -0.86, 0.90, -1.30, 1.72, 0.70, 2.15));
        parts.add(part("roof", paint, -0.88, 1.60, -1.20, 1.76, 0.10, 1.95));
        // Seen from inside only: a negative scale turns its faces inwards.
        parts.add(part("headliner", Material.LIGHT_GRAY_WOOL, -0.84, 1.595, -1.15, 1.68, -0.02, 1.85));
        for (double x : new double[]{-0.97, 0.67})
            for (double z : new double[]{-1.62, 0.98}) parts.add(part("wheel", Material.BLACK_CONCRETE, x, 0.0, z, 0.30, 0.62, 0.64));
        parts.add(light(HEADLIGHT, 0.48, 0.62, 2.08, 0.36, 0.16, 0.04));
        parts.add(light(HEADLIGHT, -0.84, 0.62, 2.08, 0.36, 0.16, 0.04));
        parts.add(light(TAILLIGHT, -0.85, 0.66, -2.12, 1.70, 0.12, 0.04));
        parts.add(part("grille",Material.BLACK_CONCRETE,-.68,.56,2.09,1.36,.22,.07));
        parts.add(part("bumper", Material.LIGHT_GRAY_CONCRETE, -0.97, 0.28, 2.06, 1.94, 0.16, 0.10));
        parts.add(part("bumper", Material.LIGHT_GRAY_CONCRETE, -0.97, 0.28, -2.16, 1.94, 0.16, 0.10));
        parts.add(part("grille", Material.BLACK_CONCRETE, -0.40, 0.46, 2.09, 0.80, 0.12, 0.03));
        parts.add(part("plate", Material.WHITE_CONCRETE, -0.25, 0.40, -2.14, 0.50, 0.11, 0.02));
        return parts;
    }

    /** The same concrete serves as asphalt outside a car. Only tagged vehicle items use the PBR variants. */
    String surface(String role) {
        if (!drivable() || role == null) return null;
        return switch (role) {
            case BODY, "hood", "roof", "fender", "stripe" -> "duckcatmine:vehicle_paint";
            case "bumper", "grille", "engine", "exhaust", "fork", "rack", "handlebar", "doors" -> "duckcatmine:vehicle_metal";
            case "wheel", "spare" -> "duckcatmine:vehicle_rubber";
            default -> null;
        };
    }

    /** Block corners start at zero. Item cubes rotate a half turn in the client and pivot at their centre. */
    static Transformation itemTransform(Transformation block) {
        var centre = new Vector3f(.5f).rotate(block.getRightRotation()).mul(block.getScale())
                .rotate(block.getLeftRotation()).add(block.getTranslation());
        return new Transformation(centre, new Quaternionf(block.getLeftRotation()), new Vector3f(block.getScale()),
                new Quaternionf(block.getRightRotation()).mul(new Quaternionf(0, 1, 0, 0)));
    }

    float shadowRadius(String role) {
        return BODY.equals(role) ? hitboxWidth() * .42f : 0;
    }

    private static Part light(String role, double tx, double ty, double tz, double sx, double sy, double sz) {
        return part(role, lamp(role, false), tx, ty, tz, sx, sy, sz);
    }

    static Material lamp(String role, boolean on) {
        if (HEADLIGHT.equals(role)) return on ? Material.SEA_LANTERN : Material.WHITE_STAINED_GLASS;
        if (TAILLIGHT.equals(role)) return on ? Material.RED_CONCRETE : Material.RED_STAINED_GLASS;
        return null;
    }

    /** A lamp is a floor for block light. Never turn down a nearby light or replace the local sky with daylight. */
    static Display.Brightness brightness(String role, Display.Brightness ambient) {
        if (ambient == null) return null; // Engine off.
        int level = HEADLIGHT.equals(role) ? 12 : TAILLIGHT.equals(role) ? 8 : 0;
        if (level <= ambient.getBlockLight()) return null;
        return new Display.Brightness(level, ambient.getSkyLight());
    }

    void applyLighting(Display display, String role, Display.Brightness ambient) {
        Display.Brightness override = display instanceof BlockDisplay ? brightness(role, ambient) : null;
        if (!java.util.Objects.equals(display.getBrightness(), override)) display.setBrightness(override);
        if (display.isGlowing()) display.setGlowing(false);
        float radius = shadowRadius(role);
        float strength = radius > 0 ? .2f + .1f * radius : 0;
        if (display.getShadowRadius() != radius) display.setShadowRadius(radius);
        if (display.getShadowStrength() != strength) display.setShadowStrength(strength);
        Material lamp = lamp(role, ambient != null);
        if (lamp != null && display instanceof BlockDisplay block && block.getBlock().getMaterial() != lamp)
            block.setBlock(lamp.createBlockData());
    }

    Display spawn(Location at, Part part, Consumer<Display> tag) {
        String surface = surface(part.role());
        Consumer<Display> setup = display -> {
            display.setTeleportDuration(2);
            display.setViewRange(.9f);
            applyLighting(display, part.role(), null);
            tag.accept(display);
        };
        if (surface == null) return at.getWorld().spawn(at, BlockDisplay.class, display -> {
            display.setBlock(part.material().createBlockData());
            display.setTransformation(part.transformation());
            setup.accept(display);
        });
        return at.getWorld().spawn(at, ItemDisplay.class, display -> {
            // Keep the concrete item model as fallback when the optional resource pack is declined.
            ItemStack item = ItemStack.of(part.material());
            item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addString(surface).build());
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setItemStack(item);
            display.setTransformation(itemTransform(part.transformation()));
            setup.accept(display);
        });
    }

    private static Part part(String role, Material material, double tx, double ty, double tz, double sx, double sy, double sz) {
        Transformation transformation = new Transformation(new Vector3f((float) tx, (float) ty, (float) tz), new Quaternionf(),
                new Vector3f((float) sx, (float) sy, (float) sz), new Quaternionf());
        return new Part(role, material, transformation);
    }
}
