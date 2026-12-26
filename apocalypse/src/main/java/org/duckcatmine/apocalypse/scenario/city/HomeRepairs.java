package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.BuildingUpgrade.Batch;
import org.duckcatmine.apocalypse.scenario.city.BuildingUpgrade.Edit;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** One-time repairs near survivors. Never replay a building over the live world. */
final class HomeRepairs {
    private final Set<Placement> checked = new HashSet<>();

    void reset() { checked.clear(); }

    static boolean porch(Placement p) {
        return (p.kind() == Kind.HOUSE_SMALL || p.kind() == Kind.HOUSE_LARGE) && p.width() == 15 && p.depth() == 14;
    }

    void visit(DuckCatApocalypse plugin, World world, CityLayout city) {
        int budget = 6;
        long start = System.nanoTime();
        int n = CityLayout.CITY_CELLS;
        for (var player : world.getPlayers()) {
            int cx = CityLayout.cellOf(player.getLocation().getBlockX());
            int cz = CityLayout.cellOf(player.getLocation().getBlockZ());
            // Start with the player's own block, then cover the eight adjacent ones.
            for (int di : new int[]{0, -1, 1}) for (int dj : new int[]{0, -1, 1}) {
                if (Math.abs(cx + di) > n || Math.abs(cz + dj) > n) continue;
                for (var p : city.cell(cx + di, cz + dj).placements()) {
                    if (checked.contains(p) || !(porch(p) ? StructureLibrary.bundledHouses() : HomeInteriors.supports(p))
                            || !loaded(p, world::isChunkLoaded)) continue;
                    boolean done = inspect(plugin, world, city, p);
                    // This migration has its own revision, including in towers with repaired entrances.
                    if (ApartmentCellar.supports(p)) done &= ApartmentCellarUpgrade.inspect(plugin, world, p);
                    if (ApartmentStyles.supports(p)) done &= ApartmentUpgrade.inspect(plugin, world, city, p);
                    if (AtticUpgrade.supports(p)) done &= AtticUpgrade.inspect(plugin, world, city, p);
                    if (done) done = ResidentialUpgrade.inspect(plugin, world, city, p);
                    if (done) GarageDoor.install(plugin, world, p);
                    if (done) checked.add(p);
                    // Finish each roof atomically, then leave the rest of a busy neighbourhood for the next visit.
                    if (--budget == 0 || done && System.nanoTime() - start >= 5_000_000L) return;
                }
            }
        }
    }

    // Beacon claims are only indexed while their own chunk is loaded.
    static boolean loaded(Placement p, BiPredicate<Integer, Integer> loaded) {
        int r = PlacedBlocks.CLAIM_RADIUS + 2;
        for (int x = (p.minX() - r) >> 4; x <= (p.maxX() + r) >> 4; x++)
            for (int z = (p.minZ() - r) >> 4; z <= (p.maxZ() + r) >> 4; z++)
                if (!loaded.test(x, z)) return false;
        return true;
    }

    static boolean protectedBuilding(DuckCatApocalypse plugin, World world, Placement p) {
        return plugin.renovator().protectedBuilding(world, p) || plugin.placed().claims().stream().anyMatch(c ->
                c.world().equals(world.getName()) && GeneratorGrid.intersects(p, c.x(), c.z(), PlacedBlocks.CLAIM_RADIUS));
    }

    private static boolean inspect(DuckCatApocalypse plugin, World world, CityLayout city, Placement p) {
        if (protectedBuilding(plugin, world, p)) return true;
        var marker = new NamespacedKey(plugin, "home_entry_" + (p.minX() & 15) + "_" + (p.minZ() & 15));
        var data = world.getBlockAt(p.minX(), p.floorY(), p.minZ()).getChunk().getPersistentDataContainer();
        if (data.has(marker)) return true;
        boolean done = true;
        if (porch(p)) {
            done = apply(plugin, world, frontage(plugin, world, p));
        } else if (p.kind() == Kind.APARTMENT) {
            for (int level = 0; level < Homes.storeys(p.seed()); level++)
                for (int x : new int[]{1, 10})
                    done &= apply(plugin, world, partition(plugin, world, p, x, level));
        } else {
            done = apply(plugin, world, StreetDetails.blockedLamp(world, city, p));
        }
        // Never patch a subsequent deliberate breach, even after a restart.
        if (done) data.set(marker, PersistentDataType.BYTE, (byte) 1);
        return done;
    }

    private static Frame frame(Placement p, Canvas out) {
        return new Frame(out, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
    }

    private static Block at(World world, Frame f, int u, int y, int v) {
        return world.getBlockAt(f.worldX(u, v), y, f.worldZ(u, v));
    }

    static boolean untouched(DuckCatApocalypse plugin, Block block) {
        return !plugin.placed().unreadable(block) && plugin.placed().get(block) == null && !plugin.siege().hasDamage(block);
    }

    // Vanilla recalculates connections and stair corners as neighbouring chunks finish.
    static boolean matches(BlockData expected, BlockData live) {
        if (expected.equals(live)) return true;
        if (expected.getMaterial() != live.getMaterial() || live instanceof Waterlogged w && w.isWaterlogged()) return false;
        if (expected instanceof Stairs a && live instanceof Stairs b)
            return a.getFacing() == b.getFacing() && a.getHalf() == b.getHalf();
        return live instanceof MultipleFacing || live instanceof org.bukkit.block.data.type.Wall;
    }

    /** Main thread. Write the preflighted changes together, including the completion marker. */
    static boolean commit(World world, Placement p, NamespacedKey marker, List<Edit> edits, BiConsumer<Edit, Block> finish) {
        if (!edits.isEmpty()) {
            int top = edits.stream().mapToInt(e -> e.pos().y()).max().orElseThrow();
            var bounds = new BoundingBox(p.minX() - 1, p.floorY(), p.minZ() - 1, p.maxX() + 2, top + 1.1, p.maxZ() + 2);
            for (var entity : world.getNearbyEntities(bounds)) {
                var box = entity.getBoundingBox().expand(0, .1, 0);
                for (var edit : edits) {
                    var q = edit.pos();
                    if (box.overlaps(new BoundingBox(q.x(), q.y(), q.z(), q.x() + 1, q.y() + 1, q.z() + 1))) return false;
                }
            }
        }
        int written = 0;
        try {
            for (var edit : edits) {
                var q = edit.pos();
                var block = world.getBlockAt(q.x(), q.y(), q.z());
                block.setBlockData(edit.after(), false);
                written++;
                finish.accept(edit, block);
            }
            var data = world.getChunkAt(p.minX() >> 4, p.minZ() >> 4).getPersistentDataContainer();
            data.set(marker, PersistentDataType.BYTE, (byte) 1);
        } catch (RuntimeException failure) {
            while (written > 0) {
                var edit = edits.get(--written);
                var q = edit.pos();
                world.getBlockAt(q.x(), q.y(), q.z()).setBlockData(edit.before(), false);
            }
            throw failure;
        }
        return true;
    }

    private static boolean door(DuckCatApocalypse plugin, Block bottom, BlockFace face, Material wood) {
        Block top = bottom.getRelative(BlockFace.UP);
        return bottom.getType() == wood && top.getType() == wood
                && bottom.getBlockData() instanceof Door a && top.getBlockData() instanceof Door b
                && a.getHalf() == Bisected.Half.BOTTOM && b.getHalf() == Bisected.Half.TOP
                && a.getFacing() == face && b.getFacing() == face && a.getHinge() == b.getHinge()
                && a.isOpen() == b.isOpen() && untouched(plugin, bottom) && untouched(plugin, top);
    }

    static List<Pos> masonry(Placement p) {
        Frame f = frame(p, null);
        var positions = new ArrayList<Pos>(7);
        for (int u = 6; u <= 8; u++) for (int h = u == 7 ? 3 : 1; h <= 3; h++)
            positions.add(new Pos(f.worldX(u, 2), p.floorY() + h, f.worldZ(u, 2)));
        return positions;
    }

    private static Batch frontage(DuckCatApocalypse plugin, World world, Placement p) {
        Frame f = frame(p, null);
        int y = p.floorY();
        if (at(world, f, 7, y + 3, 2).getType() != Material.AIR
                || !door(plugin, at(world, f, 7, y + 1, 2), p.front(), Material.DARK_OAK_DOOR)
                || at(world, f, 7, y, 2).getType() != Material.STONE_BRICKS
                || at(world, f, 7, y, 1).getType() != Material.POLISHED_ANDESITE) return null;
        // The mirrored houses carry the lantern on the opposite side. Read the actual selected template.
        var model = StructureLibrary.originalHouse(p.seed());
        BlockData wall = null;
        int lamp = -1;
        for (var row : model.rows()) {
            if (row.y() != 3) continue;
            if (row.z() == 2 && row.x() <= 7 && row.end() >= 7) wall = row.block();
            if (row.z() == 1 && row.block().getMaterial() == Material.LANTERN) lamp = row.x();
        }
        if (wall == null || !wall.getMaterial().isOccluding() || (lamp != 6 && lamp != 8)
                || at(world, f, lamp, y + 3, 1).getType() != Material.LANTERN) return null;
        for (int u = 6; u <= 8; u++)
            if (!at(world, f, u, y + 4, 2).getBlockData().equals(wall)) return null;
        var edits = new ArrayList<Edit>(7);
        for (var pos : masonry(p)) edits.add(new Edit(pos, B.AIR, wall, null));
        return new Batch(edits);
    }

    private static Batch partition(DuckCatApocalypse plugin, World world, Placement p, int x, int level) {
        Frame f = frame(p, null);
        int y = p.floorY() + 1 + level * 4;
        if (at(world, f, x + 1, y, 10).getType() != Material.AIR
                || !door(plugin, at(world, f, x + 2, y, 10), p.front(), Material.OAK_DOOR)
                || at(world, f, x + 2, y + 2, 10).getType() != Material.WHITE_TERRACOTTA) return null;
        // The old post and cabinet become the only path around the new jamb.
        for (int[] uv : new int[][]{{x, 9}, {x, 10}, {x+3, 9}, {x+1, 10}})
            if (!at(world, f, uv[0], y - 1, uv[1]).getType().isSolid()) return null;
        // Keep the walk around the new jamb clear all the way to the bedside.
        for (int[] uv : new int[][]{{x+1, 9}, {x+2, 9}, {x, 11}, {x+1, 11}, {x+1, 12}, {x+2, 11}}) {
            if (!at(world, f, uv[0], y - 1, uv[1]).getType().isSolid()) return null;
            for (int h = 0; h <= 1; h++) if (!at(world, f, uv[0], y + h, uv[1]).isEmpty()) return null;
        }
        var room = HomeInteriors.room(p.seed(), level, x == 10);
        var old = new BlueprintCanvas();
        var next = new BlueprintCanvas();
        HomeInteriors.wardrobe(frame(p, old), x, y, room, true);
        HomeInteriors.wardrobe(frame(p, next), x, y, room, false);
        var edits = new ArrayList<Edit>(10);
        // Take the flowerpot off its support first.
        for (var entry : List.copyOf(old.blocks.entrySet()).reversed())
            edits.add(new Edit(entry.getKey(), entry.getValue(), B.AIR, null));
        next.blocks.forEach((pos, after) -> edits.add(new Edit(pos, B.AIR, after, null)));
        return new Batch(edits);
    }

    /** A changed pattern is left alone. Only an occupant warrants trying again on the next visit. */
    private static boolean apply(DuckCatApocalypse plugin, World world, Batch batch) {
        if (batch == null || batch.edits().isEmpty()) return true;
        BoundingBox bounds = null;
        for (var edit : batch.edits()) {
            var pos = edit.pos();
            Block b = world.getBlockAt(pos.x(), pos.y(), pos.z());
            if (!b.getBlockData().equals(edit.before()) || !world.getWorldBorder().isInside(b.getLocation())
                    || !plugin.placed().claimsAt(b.getLocation()).isEmpty() || !untouched(plugin, b)) return true;
            if (bounds == null) bounds = BoundingBox.of(b);
            else bounds.union(BoundingBox.of(b));
        }
        if (!world.getNearbyEntities(bounds).isEmpty()) return false;
        BuildingUpgrade.apply(plugin, world, batch, plugin.renovator().exclusions());
        return true;
    }

    /** Paper self-test, using only the empty sky above the disposable scenario. */
    static String trial(DuckCatApocalypse plugin, Location at) {
        World world = at.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || StructureLibrary.originalHouse(1) == null)
            throw new IllegalStateException("Ville de test et pavillons intégrés requis");
        int y = at.getBlockY();
        var house = new Placement(Kind.HOUSE_LARGE, at.getBlockX() - 7, at.getBlockZ() - 2,
                15, 14, BlockFace.NORTH, 1, y);
        var flat = new Placement(Kind.APARTMENT, at.getBlockX() - 10, at.getBlockZ() - 12,
                15, 15, BlockFace.EAST, 42, y + 6);
        var sample = new BlueprintCanvas();
        var f = frame(house, sample);
        StructureLibrary.originalHouse(house.seed()).draw(f, y, PlaceType.HOUSE);
        sample.blocks.keySet().removeIf(p -> p.y() < y || p.y() > y + 4
                || Math.abs(p.x() - at.getBlockX()) > 1 || p.z() < at.getBlockZ() - 1 || p.z() > at.getBlockZ());
        var jambs = masonry(house);
        var lower = at(world, f, 7, y + 1, 2);
        var first = at(world, f, 6, y + 1, 2);
        var last = at(world, f, 8, y + 3, 2);
        var g = frame(flat, sample);
        int floor = flat.floorY();
        g.fill(1, floor, 9, 4, floor, 12, B.STONE);
        g.fill(3, floor + 1, 10, 4, floor + 3, 10, B.of(Material.WHITE_TERRACOTTA));
        g.set(3, floor + 1, 10, B.door(Material.OAK_DOOR, BlockFace.NORTH, false, false));
        g.set(3, floor + 2, 10, B.door(Material.OAK_DOOR, BlockFace.NORTH, true, false));
        HomeInteriors.wardrobe(g, 1, floor + 1, HomeInteriors.room(flat.seed(), 0, false), true);
        g.fill(2, floor + 1, 10, 2, floor + 3, 10, B.AIR);
        g.fill(4, floor + 1, 9, 4, floor + 2, 9, B.AIR);
        for (var pos : sample.blocks.keySet()) {
            var b = world.getBlockAt(pos.x(), pos.y(), pos.z());
            if (b.getType() != Material.AIR || !untouched(plugin, b) || !plugin.placed().claimsAt(b.getLocation()).isEmpty()
                    || plugin.renovator().protectedArea(world, pos.x(), pos.z()))
                throw new IllegalStateException("Zone de test des logements indisponible");
        }
        try {
            sample.blocks.forEach((pos, data) -> {
                if (!jambs.contains(pos)) world.getBlockAt(pos.x(), pos.y(), pos.z()).setBlockData(data, false);
            });
            for (Block b : List.of(lower, lower.getRelative(BlockFace.UP))) {
                Door d = (Door) b.getBlockData();
                d.setOpen(true);
                b.setBlockData(d, false);
            }
            Batch batch = frontage(plugin, world, house);
            if (batch == null || batch.edits().size() != 7) throw new IllegalStateException("Ancien porche non reconnu");
            last.setType(Material.STONE, false);
            apply(plugin, world, batch);
            if (!first.isEmpty() || last.getType() != Material.STONE) throw new IllegalStateException("Travaux partiels");
            last.setType(Material.AIR, false);
            plugin.placed().put(last, new PlacedBlocks.Placed("test", UUID.randomUUID(), 0));
            apply(plugin, world, batch);
            if (!first.isEmpty()) throw new IllegalStateException("Marqueur joueur ignoré");
            plugin.placed().remove(last);
            var occupant = world.spawn(first.getLocation().add(.5, 0, .5), org.bukkit.entity.ArmorStand.class);
            try {
                if (apply(plugin, world, batch) || !first.isEmpty()) throw new IllegalStateException("Porche occupé modifié");
            } finally { occupant.remove(); }
            if (!apply(plugin, world, batch)) throw new IllegalStateException("Porche de test encore occupé");
            for (Pos pos : jambs)
                if (!world.getBlockAt(pos.x(), pos.y(), pos.z()).getBlockData().equals(sample.blocks.get(pos)))
                    throw new IllegalStateException("Encadrement incomplet " + pos);
            if (!((Door) lower.getBlockData()).isOpen() || frontage(plugin, world, house) != null)
                throw new IllegalStateException("Porte refermée ou réparation répétée");
            Block support = at(world, g, 1, floor, 9);
            support.setType(Material.AIR, false);
            if (partition(plugin, world, flat, 1, 0) != null) throw new IllegalStateException("Sol creusé ignoré");
            support.setType(Material.STONE, false);
            apply(plugin, world, partition(plugin, world, flat, 1, 0));
            if (at(world, g, 2, floor + 1, 10).getType() != Material.STRIPPED_SPRUCE_LOG
                    || !at(world, g, 1, floor + 1, 9).isEmpty() || !at(world, g, 1, floor + 1, 10).isEmpty()
                    || at(world, g, 4, floor + 1, 9).getType() != Material.DARK_OAK_PLANKS)
                throw new IllegalStateException("Cloison ou accès à la chambre incorrect");
            return "7 blocs de façade, porte ouverte et ajouts conservés, accès à la chambre dégagé";
        } finally {
            plugin.placed().remove(last);
            for (var pos : sample.blocks.keySet()) world.getBlockAt(pos.x(), pos.y(), pos.z()).setType(Material.AIR, false);
        }
    }
}
