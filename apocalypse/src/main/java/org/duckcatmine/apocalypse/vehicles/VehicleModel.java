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
    SEDAN, WRECK, MOTORBIKE, VAN, JEEP;

    /** Infected heavy enough to reach someone sitting in a car or a van. */
    public static final java.util.Set<String> HEAVY_INFECTED = java.util.Set.of("breaker", "abomination", "nemesis");
    private static final double[][] CAR_SEATS = {{0.42, -0.05}, {-0.42, -0.05}, {0.42, -0.90}, {-0.42, -0.90}};
    private static final double[][] VAN_SEATS = {{0.45, 1.05}, {-0.45, 1.05}, {0.45, -0.40}, {-0.45, -0.40}};
    private static final double[][] BIKE_SEATS = {{0, -0.15}, {0, -0.75}};

    public boolean drivable() { return this != WRECK; }
    public boolean shields() { return this == SEDAN || this == VAN || this == JEEP; }
    /** Cars take a driver and a passenger, vans and 4x4s four people; the first one in drives. */
    public int seatCount() { return this == VAN || this == JEEP ? 4 : 2; }
    public double[] seat(int index) { return (this == MOTORBIKE ? BIKE_SEATS : this == VAN ? VAN_SEATS : CAR_SEATS)[index]; }
    /** Motorbikes: faster and frugal, small tank. Cars burn half the configured rate. Vans: slower, big tank. */
    public double speedFactor() { return this == MOTORBIKE ? 1.25 : this == VAN ? 0.85 : 1; }
    public double tankFactor() { return this == MOTORBIKE ? 0.35 : this == VAN ? 1.6 : this == JEEP ? 1.3 : 1; }
    public double fuelFactor() { return this == MOTORBIKE ? 0.5 : this == VAN ? 0.7 : this == JEEP ? 0.6 : 0.5; }
    /** Highest step the wheels climb, in blocks: a 4x4 climbs like a horse jumps. */
    public double climb() { return this == JEEP ? 1.55 : 1.05; }
    public boolean offroad() { return this == JEEP; }
    public float hitboxWidth() { return this == MOTORBIKE ? 1.1f : this == VAN ? 2.6f : this == JEEP ? 2.4f : 2.3f; }
    public float hitboxHeight() { return this == MOTORBIKE ? 1.3f : this == VAN ? 2.4f : this == JEEP ? 2.2f : 1.75f; }
    public double halfWidth() { return this == MOTORBIKE ? 0.2 : this == VAN ? 0.85 : this == JEEP ? 0.8 : 0.75; }
    public double halfLength() { return this == MOTORBIKE ? 0.85 : this == VAN ? 2.3 : this == JEEP ? 2.0 : 1.85; }
    /** Usable slots. A wreck only permits recovery of whatever cargo survived the fire. */
    public int holdSlots() { return this == SEDAN ? 9 : this == JEEP ? 18 : this == VAN ? 27 : 0; }
    public String label() { return this == MOTORBIKE ? "moto" : this == VAN ? "camionnette" : this == JEEP ? "4x4" : "voiture"; }

    public record Part(String role, Material material, Transformation transformation) {}

    static final String BODY = "body";
    static final String HEADLIGHT = "headlight";
    static final String TAILLIGHT = "taillight";

    public List<Part> parts(Material paint) {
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
        if (this == WRECK || role == null) return null;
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
