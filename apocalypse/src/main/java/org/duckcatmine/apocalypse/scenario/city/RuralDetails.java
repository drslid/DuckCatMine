package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Additive scenery for new rural chunks. Uses no world access or random draws. */
public final class RuralDetails {
    // The rear middle room of the NEXUS ground floor is empty. Include its corridor wall and existing doorway.
    static final int ROOM_U = Rural.LAB_BUILDING_U + 11, ROOM_V = Rural.LAB_BUILDING_V + 12;
    static final Material BRICKS = available("PACKED_ICE_BRICKS", Material.PACKED_ICE);
    static final Material PILLAR = available("CALCITE_PILLAR", Material.QUARTZ_PILLAR);
    static final Material TILE = available("POLISHED_CALCITE", Material.CALCITE);
    static final Material CRYSTAL = available("ICE_CRYSTAL", Material.AMETHYST_CLUSTER);

    private RuralDetails() {}

    private static Material available(String name, Material fallback) {
        return Objects.requireNonNullElse(Material.getMaterial(name), fallback);
    }

    static void decorate(Placement p, Canvas out) {
        if (p.kind() != Kind.CABIN && p.kind() != Kind.LAB && p.kind() != Kind.CHECKPOINT) return;
        Frame f = new Frame(out, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        if (p.kind() == Kind.CHECKPOINT) {
            if (StructureLibrary.bundledMilitary()) Roadblock.checkpoint(f, p.floorY(), p.seed());
        } else if (p.kind() == Kind.CABIN) {
            camp(f, p.floorY(), p.seed());
        } else {
            // The campus spans dozens of chunks. Only build block data in chunks touched by the cold room.
            if (out instanceof ChunkCanvas chunk && !chunk.touches(f.worldX(ROOM_U, ROOM_V), f.worldZ(ROOM_U, ROOM_V),
                    f.worldX(ROOM_U + 7, ROOM_V + 8), f.worldZ(ROOM_U + 7, ROOM_V + 8))) return;
            coldRoom(f.sub(ROOM_U, ROOM_V, 8, 9), p.floorY(), false);
        }
    }

    /** The cabin begins at (2,2). Keep a full-height passage beside it and leave the fire at (1,1) cold. */
    private static void camp(Frame f, int y, long seed) {
        f.fill(0, y, 0, 2, y, 1, B.of(Material.COARSE_DIRT));
        f.set(1, y, 1, B.of(Material.COBBLESTONE));
        f.set(0, y + 1, 1, B.log(Material.POPLAR_LOG, Axis.Y));
        f.set(0, y + 2, 1, B.lantern(false));

        // Striped lean-to, one abandoned bedroll and a folded blanket. No extra bed or respawn point.
        f.fill(0, y, 3, 1, y, 7, B.of(Material.POPLAR_PLANKS));
        BlockData post = B.log(Material.STRIPPED_POPLAR_LOG, Axis.Y);
        f.fill(0, y + 1, 3, 0, y + 2, 3, post);
        f.fill(0, y + 1, 7, 0, y + 2, 7, post);
        f.fill(1, y + 3, 3, 1, y + 3, 7, B.log(Material.STRIPPED_POPLAR_LOG, Axis.Z));
        boolean amber = (seed & 1) == 0;
        BlockData slope = B.stairs(amber ? Material.ORANGE_WOOL_STAIRS : Material.RED_WOOL_STAIRS, BlockFace.EAST, false);
        BlockData ridge = B.slab(amber ? Material.ORANGE_WOOL_SLAB : Material.RED_WOOL_SLAB, false);
        f.fill(0, y + 3, 3, 0, y + 3, 7, slope);
        f.fill(1, y + 4, 3, 1, y + 4, 7, ridge);
        f.set(0, y + 3, 5, B.stairs(Material.LIGHT_GRAY_WOOL_STAIRS, BlockFace.EAST, false));
        f.set(1, y + 4, 5, B.slab(Material.LIGHT_GRAY_WOOL_SLAB, false));
        f.fill(0, y + 1, 4, 0, y + 1, 5, B.of(Material.CYAN_CARPET));
        f.set(0, y + 1, 6, B.slab(Material.WHITE_WOOL_SLAB, false));
    }

    /** Four lit specimen cases face one another. Only solid, non-slippery tiles in the central aisle. */
    static void coldRoom(Frame room, int y, boolean legacy) {
        BlockData brick = B.of(legacy ? Material.PACKED_ICE : BRICKS);
        BlockData pillar = B.of(legacy ? Material.QUARTZ_PILLAR : PILLAR), glazing = B.of(Material.LIGHT_BLUE_STAINED_GLASS);
        BlockData light = B.of(Material.SEA_LANTERN), trim = B.of(Material.CYAN_CONCRETE);
        BlockData ice = B.of(Material.PACKED_ICE), crystal = B.facing(legacy ? Material.AMETHYST_CLUSTER : CRYSTAL, BlockFace.UP);
        room.fill(0, y, 1, 7, y, 8, B.of(legacy ? Material.CALCITE : TILE));
        // Inspection windows on the corridor. The two blocks of the existing doorway stay untouched.
        room.fill(0, y + 1, 0, 2, y + 4, 0, brick);
        room.fill(4, y + 1, 0, 7, y + 4, 0, brick);
        room.fill(0, y + 2, 0, 1, y + 3, 0, glazing);
        room.fill(5, y + 2, 0, 7, y + 3, 0, glazing);
        room.fill(2, y + 1, 0, 2, y + 3, 0, pillar);
        room.fill(4, y + 1, 0, 4, y + 3, 0, pillar);
        room.set(3, y + 3, 0, light);
        room.set(3, y + 4, 0, brick);
        for (int u : new int[]{0, 7}) {
            int glass = u == 0 ? 1 : 6, stripe = u == 0 ? 2 : 5;
            room.fill(stripe, y, 1, stripe, y, 7, trim);
            room.fill(u, y + 1, 1, u, y + 4, 7, brick);
            for (int v : new int[]{1, 4, 7}) room.fill(u, y + 1, v, u, y + 3, v, pillar);
            for (int v : new int[]{2, 6}) {
                // Both support and crystal land in the same chunk, even where an old chunk borders a new one.
                room.set(u, y + 1, v, ice);
                room.set(u, y + 2, v, crystal);
                room.set(u, y + 3, v, light);
                room.fill(glass, y + 1, v, glass, y + 3, v, glazing);
            }
        }
        // A luminous ice diamond set flush into the floor, framed by the two cyan guide strips.
        room.fill(3, y, 3, 4, y, 5, B.of(Material.LIGHT_BLUE_CONCRETE));
        room.fill(3, y, 4, 4, y, 4, light);
        room.set(2, y, 4, B.of(Material.LIGHT_BLUE_CONCRETE));
        room.set(5, y, 4, B.of(Material.LIGHT_BLUE_CONCRETE));
    }

    /** Live Paper block-data checks on plans in memory, never on a player's world. */
    public static String selfTest(CityLayout layout) {
        Placement lab = layout.placementsAt(CityLayout.LAB_X, CityLayout.LAB_Z).stream()
                .filter(p -> p.kind() == Kind.LAB).findFirst().orElseThrow();
        BlueprintCanvas plan = checkedPlan(layout, lab);
        int crystals = 0;
        for (var entry : plan.blocks.entrySet()) {
            if (entry.getValue().getMaterial() != CRYSTAL) continue;
            Pos pos = entry.getKey();
            if (plan.blocks.get(new Pos(pos.x(), pos.y() - 1, pos.z())).getMaterial() != Material.PACKED_ICE)
                throw new IllegalStateException("Cristal sans socle");
            crystals++;
        }
        if (crystals != 4) throw new IllegalStateException("Vitrines NEXUS incomplètes");
        Frame labFrame = new Frame(plan, lab.minX(), lab.minZ(), lab.width(), lab.depth(), lab.front());
        for (int v = 0; v <= 8; v++) checkPassage(plan, labFrame, ROOM_U + 3, lab.floorY(), ROOM_V + v);
        for (BlockFace front : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            Placement cabin = new Placement(Kind.CABIN, -1040, -1040, 11, 11, front, front.ordinal(), layout.pad(-1040, -1040, 11));
            BlueprintCanvas camp = checkedPlan(layout, cabin);
            Frame frame = new Frame(camp, cabin.minX(), cabin.minZ(), cabin.width(), cabin.depth(), front);
            for (int v = 2; v <= 8; v++) checkPassage(camp, frame, 1, cabin.floorY(), v);
            Pos canopy = new Pos(frame.worldX(0, 5), cabin.floorY() + 3, frame.worldZ(0, 5));
            if (camp.blocks.getOrDefault(canopy, B.AIR).getMaterial() != Material.LIGHT_GRAY_WOOL_STAIRS)
                throw new IllegalStateException("Auvent du camp manquant");
            BlockData fire = camp.blocks.get(new Pos(frame.worldX(1, 1), cabin.floorY() + 1, frame.worldZ(1, 1)));
            if (!(fire instanceof Lightable flame) || flame.isLit()) throw new IllegalStateException("Foyer du camp altéré");
        }
        int checkpoints = 0;
        if (StructureLibrary.bundledMilitary()) {
            for (var marker : layout.landmarks()) {
                if (!marker.kind().equals("checkpoint")) continue;
                var checkpoint = layout.placementsAt(marker.x(), marker.z()).stream()
                        .filter(p -> p.kind() == Kind.CHECKPOINT).findFirst().orElseThrow();
                BlueprintCanvas post = checkedPlan(layout, checkpoint);
                AccessAudit.verifyTemplate("military", checkpoint, post);
                Frame gate = new Frame(post, checkpoint.minX(), checkpoint.minZ(), 21, 21, checkpoint.front());
                for (int u = 8; u <= 12; u++) for (int v = 0; v <= 20; v++) {
                    checkPassage(post, gate, u, checkpoint.floorY(), v, 3);
                }
                for (int u = 4; u <= 16; u++) checkPassage(post, gate, u, checkpoint.floorY(), 4);
                checkpoints++;
            }
            if (checkpoints != 4) throw new IllegalStateException("Barrages de campagne incomplets");
        }
        return "4 orientations de camp, " + checkpoints + " barrages, accès libres, coffres préservés, NEXUS · "
                + BRICKS + " et " + crystals + " " + CRYSTAL;
    }

    private static BlueprintCanvas checkedPlan(CityLayout layout, Placement placement) {
        BlueprintCanvas plan = new BlueprintCanvas();
        Structures.render(placement, plan, layout);
        var loot = Map.copyOf(plan.containers);
        decorate(placement, plan);
        if (!loot.equals(plan.containers)) throw new IllegalStateException("Butin modifié dans " + placement.kind());
        return plan;
    }

    private static void checkPassage(BlueprintCanvas plan, Frame f, int u, int floor, int v) {
        checkPassage(plan, f, u, floor, v, 2);
    }

    private static void checkPassage(BlueprintCanvas plan, Frame f, int u, int floor, int v, int height) {
        for (int h = 1; h <= height; h++) {
            Pos pos = new Pos(f.worldX(u, v), floor + h, f.worldZ(u, v));
            if (!plan.blocks.getOrDefault(pos, B.AIR).getMaterial().isAir())
                throw new IllegalStateException("Passage obstrué en " + pos);
        }
    }
}
