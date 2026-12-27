package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.block.Biome;
import org.bukkit.entity.EntityType;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

/** Countryside trees, fauna and underground ore veins; the city keeps only its planted trees. */
public final class CityPopulator extends BlockPopulator {
    private static final Material[] ORES = {Material.COAL_ORE, Material.COAL_ORE, Material.IRON_ORE, Material.IRON_ORE,
            Material.COPPER_ORE, Material.REDSTONE_ORE, Material.GOLD_ORE};

    private final boolean modernStreets;
    private final boolean expandedVenues;
    private final boolean estuary;
    private final int revision;
    public int estuaryRevision() { return revision; }

    public boolean estuary() { return estuary; }

    public CityPopulator() {
        this(false);
    }

    public CityPopulator(boolean modernStreets) {
        this(modernStreets, true);
    }

    public CityPopulator(boolean modernStreets, boolean expandedVenues) {
        this(modernStreets, expandedVenues, false);
    }

    public CityPopulator(boolean modernStreets, boolean expandedVenues, boolean estuary) {
        this(modernStreets, expandedVenues, estuary ? 2 : 0);
    }

    public CityPopulator(boolean modernStreets, boolean expandedVenues, int revision) {
        this.revision = revision;
        this.estuary = revision != 0;
        this.modernStreets = modernStreets;
        this.expandedVenues = expandedVenues;
    }

    @Override
    public void populate(WorldInfo info, Random random, int chunkX, int chunkZ, LimitedRegion region) {
        CityLayout layout = CityLayout.of(info.getSeed(), modernStreets, expandedVenues, revision);
        Terrain terrain = layout.terrain();
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        metroSigns(region, x0, z0, layout);
        for(var sign:layout.services().signs(chunkX,chunkZ)) {
            String hint=switch(sign.type()) {
                case BANK -> "Revente";
                case HOSPITAL -> "Escortes";
                case GAS_STATION -> "Carburant";
                case SUPERMARKET -> "Vivres";
                default -> "Fouille";
            };
            label(region,x0,z0,sign.x(),sign.y(),sign.z(),ValleyServices.label(sign.type()),hint);
        }
        if (estuary && (Estuary.inside(x0,z0) || layout.valley())) {
            int i=Math.floorDiv(x0,Estuary.TILE), j=Math.floorDiv(z0,Estuary.TILE);
            for (var s : layout.stations()) if (s.i()==i && s.j()==j)
                label(region,x0,z0,s.x(),terrain.height(s.x(),s.z())+5,s.z()-7,
                        "EXPRESS",s.name(),layout.regionalMetro()?"↓ Métro":"Clic droit",layout.regionalMetro()?"Clic accroupi":"↓ balise ↓");
            if (Estuary.mall(i,j) || Estuary.bunker(i,j)) {
                int x=i*Estuary.TILE+46, z=j*Estuary.TILE+21;
                label(region,x0,z0,x,terrain.height(x,z)+6,z,Estuary.mall(i,j)?"HORIZON":"ZONE MILITAIRE",
                        Estuary.mall(i,j)?"Hypermarché":"Accès interdit");
            }
        }
        if(estuary && x0==(layout.valley()?-2048:-1760) && Math.floorMod(z0,192)==48 && layout.flooded(x0+8,z0+8)
                && (!layout.valley() || !ValleyRoads.PLAN.sites.reserved(x0+8,z0+8) && !nearRoad(layout,x0+8,z0+8))) {
            var boat=switch(Math.floorMod(Math.floorDiv(z0,192),3)) {
                case 0 -> EntityType.SPRUCE_CHEST_BOAT;
                case 1 -> EntityType.BAMBOO_RAFT;
                default -> EntityType.DARK_OAK_BOAT;
            };
            region.spawnEntity(new Location(null,x0+8.5,63,z0+8.5),boat);
        }
        if (CityLayout.urban(x0, z0)) {
            for (var s : SewerTransfers.signs()) label(region, x0, z0, s.x(), s.y(), s.z(), s.lines());
            for (var s : layout.sewers().signs()) label(region, x0, z0, s.x(), s.y(), s.z(), s.lines());
        }
        for (int i = CityLayout.cellOf(x0); i <= CityLayout.cellOf(x0 + 15); i++) {
            for (int j = CityLayout.cellOf(z0); j <= CityLayout.cellOf(z0 + 15); j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) > CityLayout.CITY_CELLS) continue;
                for (var p : layout.cell(i, j).placements()) {
                    if (ApartmentCellar.supports(p)) ApartmentCellarUpgrade.populate(region, x0, z0, p);
                    if (AtticUpgrade.supports(p)) AtticUpgrade.populate(region, x0, z0, p);
                    if (p.kind() != CityLayout.Kind.SHOP) continue;
                    Frame f = new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                    int mid = p.width() / 2;
                    label(region, x0, z0, f.worldX(mid, -1), p.floorY() + 3, f.worldZ(mid, -1),
                            Venues.sign(layout.venues().get(p), p.seed()));
                }
            }
        }
        for (int k = 0; k < 7; k++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16), y = info.getMinHeight() + 8 + random.nextInt(100);
            Material ore = ORES[random.nextInt(ORES.length)];
            if (ore == Material.GOLD_ORE && y > 20) continue;
            vein(region, random, x, y, z, ore, 3 + random.nextInt(6));
        }
        double density = terrain.forestDensity(x0 + 8, z0 + 8);
        int trees = density > 0.22 ? 4 + (int) Math.round(density * 8) : density > 0 ? 1 : random.nextInt(5) == 0 ? 1 : 0;
        for (int k = 0; k < trees; k++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            if ((layout.valley() && ValleySites.outer(x,z) ? ValleyRoads.PLAN.sites.reserved(x,z) : estuary && Estuary.inside(x,z)) || CityLayout.urban(x, z) || nearRoad(layout, x, z) || nearPlacement(layout, x, z)) continue;
            int y = terrain.height(x, z);
            if (y <= Terrain.WATER_Y || !region.isInRegion(x, y + 1, z) || region.getType(x, y, z) != Material.GRASS_BLOCK) continue;
            region.generateTree(new Location(null, x, y + 1, z), random, treeType(terrain.biome(x, z), random));
        }
        animals(random, x0, z0, region, layout, terrain);
    }

    /** Use the same stop order and direction as the moving trains, including both M1 turnarounds. */
    private static void metroSigns(LimitedRegion region, int x0, int z0, CityLayout layout) {
        for (var s : MetroNetwork.stops(layout)) {
            if (s.x() < x0 - 15 || s.x() > x0 + 30 || s.z() < z0 - 15 || s.z() > z0 + 30) continue;
            var frame = Metro.frame(null, s);
            String connection = stairsTransfer(s,layout.regionalMetro());
            for (var bench : MetroFurniture.BENCHES) {
                label(region, x0, z0, frame.worldX(bench.centre(), bench.aisle()), Metro.FLOOR + 4,
                        frame.worldZ(bench.centre(), bench.aisle()), MetroFurniture.benchLabel());
            }
            for (var machine : MetroFurniture.MACHINES)
                label(region, x0, z0, frame.worldX(machine.signU(), machine.signV()), Metro.FLOOR + 2,
                        frame.worldZ(machine.signU(), machine.signV()), MetroFurniture.label(s, machine.market()));
            if (Metro.streetAccess(s))
                label(region, x0, z0, frame.worldX(-12, 4), Terrain.CITY_Y + 4, frame.worldZ(-12, 4),
                        "↓ MÉTRO", s.sharedEntry() ? "M1 / M2" : s.line(), s.name(),
                        s.sharedEntry() || connection.isEmpty() ? "Quais · Y 45" : connection);
            label(region, x0, z0, frame.worldX(0, -6), Metro.FLOOR + 2, frame.worldZ(0, -6),
                    s.line(), s.name(), s.lift()?"↑ Sortie":"Quai indiqué", s.lift()?"Clic balise":"sur l’afficheur");
            for (int v : new int[]{-4, 0, 6})
                label(region, x0, z0, frame.worldX(-5, v), Metro.FLOOR + 4, frame.worldZ(-5, v),
                        s.line(), v == 0 ? "Quais / Sortie" : "Autre quai", "↓ Passage ↓", connection);
            for (var leg : MetroTimetable.platforms(s)) {
                int side = leg.signSide();
                label(region, x0, z0, frame.worldX(5, side), Metro.FLOOR + 4, frame.worldZ(5, side),
                        s.line(), leg.direction(), leg.terminus() ? "Descente" : "Portes · 10 s",
                        leg.terminus() ? "obligatoire" : "Entrée à pied");
            }
        }
        label(region, x0, z0, 3, Metro.FLOOR + 4, Metro.Z + 7, "République", "↓ Vers M2");
        label(region, x0, z0, 3, Metro.FLOOR + 4, Metro.TRANSFER_Z - 7, "République", "↓ Vers M1", "et sortie");
        MetroTransfers.labels(region, x0, z0, layout.regionalMetro());
    }

    /** République connects on the platform level. The other transfers start in the underpass. */
    static String stairsTransfer(MetroNetwork.Stop stop) {
        return stairsTransfer(stop,false);
    }

    private static String stairsTransfer(MetroNetwork.Stop stop,boolean regional) {
        String lines = MetroTransfers.connections(stop,regional);
        if (lines.isEmpty()) return "";
        return stop.sharedEntry() ? lines + " · Y " + (Metro.FLOOR + 1) : "Vers " + lines;
    }

    /** Only replace the exact old generated wording. Leave custom and damaged signs alone. */
    static void updatePlatformSign(org.bukkit.World world, MetroTimetable.Leg leg) {
        var station = leg.platform().stop();
        int side = leg.signSide();
        var frame = Metro.frame(null, station);
        replaceLabel(world, frame, 0, 2, -6,
                List.of(station.line(), station.name(), "Quai central", "par le passage"),
                List.of(station.line(), station.name(), "Quai indiqué", "sur l’afficheur"));
        for (int v : new int[]{-4, 0, 6})
            replaceLabel(world, frame, -5, 4, v,
                    List.of(station.line(), v == 0 ? "Sortie" : "Quai central", "↓ Passage ↓", ""),
                    List.of(station.line(), v == 0 ? "Quais / Sortie" : "Autre quai", "↓ Passage ↓", ""));
        if (!leg.terminus()) replaceLabel(world, frame, 5, 4, side,
                List.of(station.line(), leg.direction(), "Portes · 10 s", "Clic droit"),
                List.of(station.line(), leg.direction(), "Portes · 10 s", "Entrée à pied"));
    }

    private static void replaceLabel(org.bukkit.World world, Frame frame, int u, int height, int v,
                                     List<String> previous, List<String> current) {
        int x = frame.worldX(u, v), z = frame.worldZ(u, v);
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
        var block = world.getBlockAt(x, Metro.FLOOR + height, z);
        if (block.getType() != Material.WARPED_WALL_SIGN
                || !(block.getState() instanceof org.bukkit.block.Sign sign) || !sign.isWaxed()) return;
        var front = sign.getSide(org.bukkit.block.sign.Side.FRONT);
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        if (!front.lines().stream().map(plain::serialize).toList().equals(previous)) return;
        for (int i = 0; i < current.size(); i++)
            if (!previous.get(i).equals(current.get(i)))
                front.line(i, net.kyori.adventure.text.Component.text(current.get(i)));
        sign.update(false, false);
    }

    static void label(LimitedRegion region, int x0, int z0, int x, int y, int z, String... lines) {
        if (x < x0 || z < z0 || x >= x0 + 16 || z >= z0 + 16 || !region.isInRegion(x, y, z)
                || !(region.getBlockState(x, y, z) instanceof org.bukkit.block.Sign sign)) return;
        writeLabel(sign, lines);
        region.setBlockState(x, y, z, sign);
    }

    static void writeLabel(org.bukkit.block.Sign sign, String... lines) {
        var front = sign.getSide(org.bukkit.block.sign.Side.FRONT);
        front.setColor(org.bukkit.DyeColor.WHITE);
        front.setGlowingText(true);
        for (int i = 0; i < lines.length; i++) front.line(i, net.kyori.adventure.text.Component.text(lines[i]));
        sign.setWaxed(true);
    }

    /** Livestock around farms and in meadows, wolf packs in forests: the fauna that infected can contaminate. */
    private static void animals(Random random, int x0, int z0, LimitedRegion region, CityLayout layout, Terrain terrain) {
        int cx = x0 + 8, cz = z0 + 8;
        if (CityLayout.urban(cx, cz) || layout.sectorAt(cx, cz) == Sector.LAB) return;
        boolean farm = false;
        for (CityLayout.Placement placement : layout.placementsAt(cx, cz)) farm |= placement.kind() == CityLayout.Kind.FARM;
        Biome biome = terrain.biome(cx, cz);
        boolean forest = biome == Biome.FOREST || biome == Biome.BIRCH_FOREST || biome == Biome.TAIGA;
        EntityType type;
        int count;
        if (farm && random.nextInt(2) == 0) {
            type = LIVESTOCK[random.nextInt(LIVESTOCK.length)];
            count = 2 + random.nextInt(3);
        } else if (forest && random.nextInt(16) == 0) {
            type = EntityType.WOLF;
            count = 2 + random.nextInt(2);
        } else if ((biome == Biome.PLAINS || biome == Biome.MEADOW) && random.nextInt(9) == 0) {
            type = random.nextBoolean() ? EntityType.COW : EntityType.SHEEP;
            count = 2 + random.nextInt(3);
        } else {
            return;
        }
        for (int k = 0; k < count; k++) {
            int x = x0 + 2 + random.nextInt(12), z = z0 + 2 + random.nextInt(12);
            int y = terrain.height(x, z);
            if (y <= Terrain.WATER_Y || !region.isInRegion(x, y + 2, z) || layout.countryRoad(x, z)) continue;
            Material ground = region.getType(x, y, z);
            if (ground != Material.GRASS_BLOCK && ground != Material.DIRT && ground != Material.DIRT_PATH && ground != Material.FARMLAND) continue;
            if (!region.getType(x, y + 1, z).isAir() || !region.getType(x, y + 2, z).isAir()) continue;
            region.spawnEntity(new Location(null, x + 0.5, y + 1, z + 0.5), type);
        }
    }

    private static final EntityType[] LIVESTOCK = {EntityType.COW, EntityType.COW, EntityType.SHEEP, EntityType.PIG};

    private static boolean nearRoad(CityLayout layout, int x, int z) {
        return layout.countryRoad(x, z) || layout.countryRoad(x + 3, z) || layout.countryRoad(x - 3, z)
                || layout.countryRoad(x, z + 3) || layout.countryRoad(x, z - 3);
    }

    private static boolean nearPlacement(CityLayout layout, int x, int z) {
        for (int dx = -6; dx <= 6; dx += 6) {
            for (int dz = -6; dz <= 6; dz += 6) if (!layout.placementsAt(x + dx, z + dz).isEmpty()) return true;
        }
        return false;
    }

    private static TreeType treeType(Biome biome, Random random) {
        if (biome == Biome.BIRCH_FOREST) return random.nextInt(4) == 0 ? TreeType.TREE : TreeType.BIRCH;
        if (biome == Biome.TAIGA) return random.nextInt(3) == 0 ? TreeType.TALL_REDWOOD : TreeType.REDWOOD;
        if (biome == Biome.SWAMP) return TreeType.SWAMP;
        if (biome == Biome.FOREST) return random.nextInt(5) == 0 ? TreeType.BIRCH : random.nextInt(8) == 0 ? TreeType.BIG_TREE : TreeType.TREE;
        return random.nextInt(6) == 0 ? TreeType.BIG_TREE : TreeType.TREE;
    }

    private static void vein(LimitedRegion region, Random random, int x, int y, int z, Material ore, int size) {
        for (int k = 0; k < size; k++) {
            if (!region.isInRegion(x, y, z)) return;
            Material current = region.getType(x, y, z);
            if (current == Material.STONE) region.setType(x, y, z, ore);
            else if (current == Material.DEEPSLATE) region.setType(x, y, z, deepslate(ore));
            switch (random.nextInt(6)) {
                case 0 -> x++;
                case 1 -> x--;
                case 2 -> y++;
                case 3 -> y--;
                case 4 -> z++;
                default -> z--;
            }
        }
    }

    private static Material deepslate(Material ore) {
        return switch (ore) {
            case COAL_ORE -> Material.DEEPSLATE_COAL_ORE;
            case IRON_ORE -> Material.DEEPSLATE_IRON_ORE;
            case COPPER_ORE -> Material.DEEPSLATE_COPPER_ORE;
            case REDSTONE_ORE -> Material.DEEPSLATE_REDSTONE_ORE;
            case GOLD_ORE -> Material.DEEPSLATE_GOLD_ORE;
            default -> ore;
        };
    }
}
