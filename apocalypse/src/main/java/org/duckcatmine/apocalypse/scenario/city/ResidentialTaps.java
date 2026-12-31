package org.duckcatmine.apocalypse.scenario.city;

import java.util.EnumSet;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.TripwireHook;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;

/** Match the surviving plumbing to the residential plan. A coat hook or a mechanic's tub is not a tap. */
public final class ResidentialTaps {
    private ResidentialTaps() {}

    /** Both click targets resolve to the same basin. No neighbouring chunks or block writes. */
    public static Block basin(DuckCatApocalypse plugin, Block clicked) {
        var world = clicked.getWorld();
        int x = clicked.getX(), z = clicked.getZ();
        if (!plugin.scenario().generatedCity() || !plugin.scenario().isScenarioWorld(world)
                || !world.isChunkLoaded(x >> 4, z >> 4)) return null;
        Material type = clicked.getType();
        if (!basinMaterial(type) && type != Material.TRIPWIRE_HOOK) return null;
        int y = clicked.getY() - (type == Material.TRIPWIRE_HOOK ? 1 : 0);
        if (y < world.getMinHeight() || y + 1 >= world.getMaxHeight()) return null;
        Block basin = world.getBlockAt(x, y, z), top = basin.getRelative(BlockFace.UP);
        if (!basinMaterial(basin.getType())) return null;
        boolean hook = top.getType() == Material.TRIPWIRE_HOOK;
        if (hook) {
            if (!(top.getBlockData() instanceof TripwireHook tap) || tap.isAttached() || tap.isPowered()) return null;
        } else if (!top.getType().isAir()) return null;
        if (!planned(CityLayout.of(world), x, y, z, hook) || altered(plugin, basin) || altered(plugin, top)) return null;
        return basin;
    }

    private static boolean altered(DuckCatApocalypse plugin, Block block) {
        return plugin.placed().get(block) != null || plugin.placed().unreadable(block) || plugin.siege().hasDamage(block);
    }

    private static boolean basinMaterial(Material type) {
        return type == Material.CAULDRON || type == Material.WATER_CAULDRON;
    }

    static boolean planned(CityLayout city, int x, int y, int z, boolean hook) {
        if (LivingRooms.basin(city, x, y, z, hook)) return true;
        for (var p : city.placementsAt(x, z))
            if (matches(p, x, y, z, hook, false)) return true;
        // V2 and V3 already had bathroom taps, but no kitchen taps or stand-alone washbasins.
        if (hook) for (var p : city.previousUrbanPlots(x, z))
            if (p.contains(x, z) && matches(p, x, y, z, true, true)) return true;
        return false;
    }

    static boolean matches(Placement p, int x, int y, int z, boolean hook, boolean previous) {
        int h = y - p.floorY();
        if (h < 1) return false;
        var frame = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        if (HomeRepairs.porch(p)) {
            var model = StructureLibrary.selected("houses", p.seed());
            if (model != null) return hook && moduleTap(frame, model, x, h, z);
        }
        if (!previous && hook && h == 1) {
            boolean kitchen = switch (p.kind()) {
                case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE -> at(frame, x, z, 1, 3);
                case FARM -> at(frame, x, z, 4, 7);
                case CABIN -> at(frame, x, z, 3, 4) || at(frame, x, z, 7, 5);
                default -> false;
            };
            if (kitchen) return true;
        }
        return switch (p.kind()) {
            case HOUSE_SMALL, FARMHOUSE -> !previous && !hook && h == 1 && at(frame, x, z, p.width() - 2, 1);
            case FARM -> !hook && h == 1 && at(frame, x, z, 10, 5); // Rural.farm: 9×9 house at (3,4)
            case HOUSE_LARGE -> hook && h == 5 && at(frame, x, z, 1, 1);
            case APARTMENT -> {
                if (!hook || h % 4 != 1) yield false;
                int floors = previous ? LegacyHomes.storeys(new Random(p.seed())) : Homes.storeys(p.seed());
                if (h / 4 >= floors) yield false;
                int left = 3, right = p.width() / 2 + 5, back = p.depth() - 3;
                yield at(frame, x, z, left, back) || at(frame, x, z, right, back)
                        || !previous && (at(frame, x, z, left, 1) || at(frame, x, z, right, 1));
            }
            default -> false;
        };
    }

    private static boolean at(Frame frame, int x, int z, int u, int v) {
        return frame.worldX(u, v) == x && frame.worldZ(u, v) == z;
    }

    /** Read the two rows of the actual mirrored or local NBT variant, centred as in StructureTemplate.draw. */
    private static boolean moduleTap(Frame frame, StructureTemplate model, int x, int h, int z) {
        int offset = frame.width() / 2 - model.width() / 2;
        boolean bowl = false;
        for (var row : model.rows()) {
            if (row.y() > h + 1) break;
            if (row.y() < h) continue;
            boolean low = row.y() == h;
            Material material = row.block().getMaterial();
            if (low ? !basinMaterial(material) : material != Material.TRIPWIRE_HOOK) continue;
            for (int u = row.x(); u <= row.end(); u++) if (at(frame, x, z, u + offset, row.z())) {
                if (!low) return bowl;
                bowl = true;
            }
        }
        return false;
    }

    /** Paper audit of the final furnishings, including coat racks, roof tanks and workshop tubs. */
    public static String verify(CityLayout city) {
        var modules = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<StructureTemplate, Boolean>());
        var homes = EnumSet.of(Kind.HOUSE_SMALL, Kind.HOUSE_LARGE, Kind.APARTMENT);
        int count = 0;
        for (int i = -CityLayout.CITY_CELLS; i <= CityLayout.CITY_CELLS; i++) {
            for (int j = -CityLayout.CITY_CELLS; j <= CityLayout.CITY_CELLS; j++) {
                for (var p : city.cell(i, j).placements()) {
                    boolean module = HomeRepairs.porch(p);
                    if (module ? !modules.add(StructureLibrary.house(p.seed())) : !homes.remove(p.kind())) continue;
                    var plan = BuildingUpgrade.reference(p, city, Structures.CURRENT);
                    int found = 0;
                    for (var entry : plan.blocks.entrySet()) {
                        if (!basinMaterial(entry.getValue().getMaterial())) continue;
                        Pos pos = entry.getKey();
                        var top = plan.blocks.get(new Pos(pos.x(), pos.y() + 1, pos.z()));
                        boolean hook = top != null && top.getMaterial() == Material.TRIPWIRE_HOOK;
                        if (planned(city, pos.x(), pos.y(), pos.z(), hook)) found++;
                    }
                    int expected = p.kind() == Kind.APARTMENT ? 4 * Homes.storeys(p.seed()) : 2;
                    if ((!module || StructureLibrary.bundledHouses()) && found != expected)
                        throw new IllegalStateException("Robinets " + found + "/" + expected + " dans " + p);
                    count += found;
                }
            }
        }
        return count + " éviers, " + modules.size() + " variantes NBT";
    }
}
