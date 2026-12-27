package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork.Stop;

/** Reuse the teller counter and station masonry. A planned location alone never enables trading. */
public final class ResaleSites {
    private ResaleSites() {}

    @FunctionalInterface
    interface Blocks {
        Material get(int x, int y, int z);
    }

    private static Material loaded(World world, int x, int y, int z) {
        return world.isChunkLoaded(x >> 4, z >> 4) ? world.getBlockAt(x, y, z).getType() : null;
    }

    /** The clicked block is the support. The machine faces the standing area, towards the customer. */
    public record Site(int x, int y, int z, BlockFace facing, boolean metro, String name, int entryX, int entryZ) {
        public Location at(World world) {
            return new Location(world, x + .5 + facing.getModX() * .5, y + .5, z + .5 + facing.getModZ() * .5)
                    .setDirection(facing.getDirection());
        }

        public boolean intact(World world) {
            return intact((bx, by, bz) -> loaded(world, bx, by, bz));
        }

        boolean intact(Blocks blocks) {
            if (blocks.get(x, y, z) != (metro ? Material.WHITE_CONCRETE : Material.POLISHED_BLACKSTONE)
                    || blocks.get(x, y + 1, z) != (metro ? Material.WHITE_CONCRETE : Material.IRON_BARS)) return false;
            if (metro) {
                var band = blocks.get(x, y + 2, z);
                if (!MetroNetwork.isStripe(band)) return false;
            }
            // Room for the shallow cabinet, its sign and a full standing tile behind it.
            for (int d = 1; d <= 2; d++) {
                int bx = x + d * facing.getModX(), bz = z + d * facing.getModZ();
                Material floor = blocks.get(bx, y - 1, bz);
                if (metro ? floor != Material.POLISHED_ANDESITE && floor != Material.QUARTZ_BRICKS
                        : floor != Material.SMOOTH_STONE) return false;
                for (int h = 0; h <= (d == 1 ? 2 : 1); h++) {
                    Material air = blocks.get(bx, y + h, bz);
                    if (air != Material.AIR && air != Material.CAVE_AIR) return false;
                }
            }
            return true;
        }

        /** The optional street sign lies on the copper frieze, above the original bank name. */
        public Location marquee(World world) {
            if (metro) return null;
            int dx = facing.getModX(), dz = facing.getModZ();
            for (int i = -1; i <= 1; i++) {
                int bx = entryX + dx - i * dz, bz = entryZ + dz + i * dx;
                Material copper = i == 0 ? Material.WAXED_CHISELED_COPPER : Material.WAXED_CUT_COPPER;
                if (loaded(world, bx, y + 5, bz) != copper || loaded(world, bx + dx, y + 5, bz + dz) != Material.AIR)
                    return null;
            }
            return new Location(world, entryX + .5 + 1.53 * dx, y + 5.32, entryZ + .5 + 1.53 * dz)
                    .setDirection(facing.getDirection());
        }
    }

    static Site bank(Placement p) {
        Frame frame = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        String name = "Banque " + Venues.sign(PlaceType.BANK, p.seed())[1];
        // The barrel at u=2 and the floor in front of it stay entirely free.
        return new Site(frame.worldX(1, 4), p.floorY() + 1, frame.worldZ(1, 4), p.front(), false, name,
                frame.worldX(p.width() / 2, 0), frame.worldZ(p.width() / 2, 0));
    }

    static Site station(Stop stop) {
        Frame frame = Metro.frame(null, stop);
        // At République M2 the corridor to M1 cuts through u=2..4. Stay beyond the old waiting room too.
        int u = stop.z() == Metro.TRANSFER_Z ? 13 : 2;
        return new Site(frame.worldX(u, -8), Metro.FLOOR + 1, frame.worldZ(u, -8),
                frame.front().getOppositeFace(), true, stop.line() + " · " + stop.name(), stop.entryX(), stop.entryZ());
    }

    public static List<Site> forCity(CityLayout city) {
        var sites = new ArrayList<Site>();
        city.venues().forEach((plot, type) -> {
            if (type == PlaceType.BANK) sites.add(bank(plot));
        });
        sites.addAll(city.services().banks());
        sites.sort(Comparator.comparingInt(Site::x).thenComparingInt(Site::z));
        for (var stop : MetroNetwork.STOPS) sites.add(station(stop));
        return List.copyOf(sites);
    }

    /** Paper self-test against the complete rail plan (including transfers) and actual bank plans. */
    public static String verify(CityLayout city) {
        int banks = 0;
        for (var entry : city.venues().entrySet()) if (entry.getValue() == PlaceType.BANK) {
            var plot = entry.getKey();
            var plan = BuildingUpgrade.reference(plot, city, Structures.CURRENT);
            verify(bank(plot), plan);
            banks++;
        }
        var metro = new BlueprintCanvas();
        Metro.render(metro, city);
        SewerTransfers.render(metro);
        for (var stop : MetroNetwork.STOPS) verify(station(stop), metro);
        return "Le Receleur · " + banks + " banques et " + MetroNetwork.STOPS.size() + " stations accessibles";
    }

    private static void verify(Site site, BlueprintCanvas plan) {
        Blocks blocks = (x, y, z) -> {
            var data = plan.blocks.get(new Pos(x, y, z));
            return data == null ? null : data.getMaterial();
        };
        if (!site.intact(blocks)) throw new IllegalStateException("Guichet inaccessible " + site);
        if (!site.metro && (blocks.get(site.entryX, site.y, site.entryZ) != Material.DARK_OAK_DOOR
                || blocks.get(site.entryX + site.facing.getModX(), site.y + 5,
                site.entryZ + site.facing.getModZ()) != Material.WAXED_CHISELED_COPPER))
            throw new IllegalStateException("Entrée de banque introuvable " + site);
    }
}
