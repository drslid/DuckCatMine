package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.BlueprintCanvas.Pos;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Kind;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.duckcatmine.apocalypse.siege.SiegeManager;

/** Incremental, non-destructive update of existing city buildings. No terrain regeneration or world reset. */
public final class CityRenovator {
    public record Progress(String state, int buildings, int changed, int preserved, int skipped, String message) {}
    private final DuckCatApocalypse plugin;
    private BukkitTask task;
    private final List<org.bukkit.Chunk> tickets = new ArrayList<>();
    private record Shell(Map<Pos, BlockData> current, Map<Pos, BlockData> previous, Map<Pos, BlockData> apartmentsV9,
                         Map<Pos, BlockData> homesV12) {}
    private final LinkedHashMap<Placement, Shell> facades = new LinkedHashMap<>(16, .75f, true);
    private List<RenovationAreas.Area> excluded = List.of();
    private String protectionProblem;
    private Progress progress = new Progress("idle", 0, 0, 0, 0, "Aucune rénovation en cours.");
    public CityRenovator(DuckCatApocalypse plugin) { this.plugin = plugin; reloadExclusions(); }
    public List<RenovationAreas.Area> exclusions() { return excluded; }
    /** Temporary containers must also respect protected districts, even if the exclusion file cannot be read. */
    public boolean protectedArea(World world, int x, int z) {
        return protectionProblem != null || excluded.stream().anyMatch(a -> a.contains(world.getName(), x, z));
    }

    /** Main thread. Cache only the generated shell, never live blocks or the outcome of a protection check. */
    public boolean facade(Block block) {
        World world = block.getWorld();
        int x = block.getX(), y = block.getY(), z = block.getZ();
        if (!plugin.scenario().isScenarioWorld(world) || !(world.getGenerator() instanceof GroundZeroGenerator)
                || !CityLayout.urban(x, z) || y <= Terrain.CITY_Y || !facadeMaterial(block.getType())) return false;
        CityLayout layout = CityLayout.of(world);
        for (Placement p : layout.placementsAt(x, z)) {
            if (x < p.minX() || x > p.maxX() || z < p.minZ() || z > p.maxZ()) continue;
            var shell = facades.get(p);
            if (shell == null) {
                if (wallHeight(p) == 0) continue;
                BlueprintCanvas plan = new BlueprintCanvas();
                Structures.render(p, plan, layout);
                Map<Pos, BlockData> previous = Map.of();
                if (p.kind() == Kind.SHOP || !facadeOf(p).equals(facadeOf(p, 3)) && layout.unchangedPlot(p)) {
                    previous = facadeBlocks(p, BuildingUpgrade.reference(p, layout, 3), 3);
                }
                // Claimed towers can keep their old cladding indefinitely, including across chunk seams.
                var tower = ApartmentStyles.supports(p)
                        ? facadeBlocks(p, BuildingUpgrade.reference(p, layout, 9)) : Map.<Pos, BlockData>of();
                var oldHome = ResidentialUpgrade.changesStyle(p)
                        ? facadeBlocks(p, BuildingUpgrade.reference(p, layout, 12)) : Map.<Pos, BlockData>of();
                shell = new Shell(facadeBlocks(p, plan), previous, tower, oldHome);
                if (facades.size() >= 24) facades.pollFirstEntry();
                facades.put(p, shell);
            }
            var pos = new Pos(x, y, z);
            var oldHome = shell.homesV12().get(pos);
            if (oldHome != null && matchesFacade(oldHome, block.getBlockData())) return true;
            var oldTower = shell.apartmentsV9().get(pos);
            if (oldTower != null && matchesFacade(oldTower, block.getBlockData())) return true;
            // A stable plot may still have the old storefront. Don't expose an interior wall at
            // the former façade line just because it happens to use the same masonry.
            var current = shell.current().get(pos);
            var older = shell.previous().get(pos);
            if (current == null && older == null) continue;
            var expected = !shell.previous().isEmpty() && BuildingUpgrade.previousFacade(world, p, layout) ? older : current;
            if (expected != null && matchesFacade(expected, block.getBlockData())) return true;
        }
        return false;
    }

    private static boolean facadeMaterial(Material type) {
        return type == Material.GLASS_PANE || type == Material.GLASS || type == Material.IRON_BARS
                || Tag.PLANKS.isTagged(type) || type.isOccluding() && "stone".equals(SiegeManager.category(type));
    }

    private static boolean matchesFacade(BlockData expected, BlockData live) {
        // Breaking a neighbouring pane changes its connections without changing what was built.
        Material type = expected.getMaterial();
        return expected.equals(live) || (type == Material.GLASS_PANE || type == Material.IRON_BARS)
                && live.getMaterial() == type && live instanceof Waterlogged water && !water.isWaterlogged();
    }

    /** Last wall course below the roof in LegacyHomes, Shops and Civic. */
    private static int wallHeight(Placement p) {
        return switch (p.kind()) {
            case HOUSE_SMALL -> 3;
            case HOUSE_LARGE, WAREHOUSE -> 7;
            case APARTMENT -> Homes.storeys(p.seed()) * 4 - 1;
            case HOSPITAL -> 14;
            case FIRE_STATION -> 9;
            case SHOP, POLICE, GARAGE, GAS_STATION -> 4;
            case SUPERMARKET, PHARMACY -> 5;
            default -> 0;
        };
    }

    /** Bounds in the building's local frame. Never expose a floor, corner pillar or entry route. */
    record Facade(int left, int right, int front, int back, int entry, int height, int storey) {
        boolean column(int u, int v) {
            if (u < left || u > right || v < front || v > back) return false;
            if (v == front && Math.abs(u - entry) <= 1) return false;
            return (u == left || u == right) != (v == front || v == back);
        }

        boolean course(int dy) {
            return dy > 0 && dy <= height && dy % storey != 0;
        }
    }

    static Facade facadeOf(Placement p) {
        return facadeOf(p, 4);
    }

    /** Keep the original courtyard and station shop on the v3 reference and on older plot sizes. */
    static Facade facadeOf(Placement p, int revision) {
        int entry = AccessKit.entry(p);
        if (revision >= 4) {
            if ((p.kind() == Kind.HOUSE_SMALL || p.kind() == Kind.HOUSE_LARGE)
                    && p.width() == 15 && p.depth() == 14)
                return new Facade(1, 13, 2, 12, entry, 9, 5);
            if (p.kind() == Kind.POLICE && p.width() == 21 && p.depth() == 17)
                return new Facade(0, 20, 0, 13, entry, 4, 5);
            if (p.kind() == Kind.SUPERMARKET && p.width() == 31 && p.depth() == 25)
                return new Facade(0, 30, 6, 24, entry, 5, 6);
            if (p.kind() == Kind.GAS_STATION && p.width() == 35 && p.depth() == 35)
                return new Facade(0, 34, 21, 34, 27, 5, 6);
            if (p.kind() == Kind.FIRE_STATION)
                return new Facade(0, 28, 4, 24, entry, 11, 7);
        }
        if (p.kind() == Kind.GAS_STATION)
            return new Facade(p.width() - 13, p.width() - 3, p.depth() - 12, p.depth() - 3, p.width() - 8, 4, 5);
        int front = p.kind() == Kind.POLICE ? 3 : 0;
        int height = wallHeight(p);
        if (revision < 4 && p.kind() == Kind.APARTMENT)
            height = LegacyHomes.storeys(new java.util.Random(p.seed())) * 4 - 1;
        int storey = switch (p.kind()) {
            case APARTMENT, HOUSE_LARGE -> 4;
            case HOSPITAL, FIRE_STATION -> 5;
            default -> height + 1;
        };
        return new Facade(0, p.width() - 1, front, p.depth() - 1, entry, height, storey);
    }

    private static Map<Pos, BlockData> facadeBlocks(Placement p, BlueprintCanvas plan) {
        return facadeBlocks(p, plan, 4);
    }

    private static Map<Pos, BlockData> facadeBlocks(Placement p, BlueprintCanvas plan, int revision) {
        Frame frame = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
        Facade face = facadeOf(p, revision);
        Map<Pos, BlockData> shell = new HashMap<>();
        for (int u = face.left(); u <= face.right(); u++) for (int v = face.front(); v <= face.back(); v++) {
            if (!face.column(u, v)) continue;
            int innerU = Math.clamp(u, face.left() + 1, face.right() - 1);
            int innerV = Math.clamp(v, face.front() + 1, face.back() - 1);
            for (int dy = 1; dy <= face.height(); dy++) {
                if (!face.course(dy)) continue;
                int y = p.floorY() + dy;
                Pos at = new Pos(frame.worldX(u, v), y, frame.worldZ(u, v));
                BlockData data = plan.blocks.get(at);
                if (data == null || !facadeMaterial(data.getMaterial())) continue;
                Pos inner = new Pos(frame.worldX(innerU, innerV), y, frame.worldZ(innerU, innerV));
                if (plan.blocks.getOrDefault(inner, B.AIR).getMaterial() != Material.LADDER) shell.put(at, data);
            }
        }
        return shell;
    }
    private void reloadExclusions() {
        try { excluded=RenovationAreas.read(plugin.getDataFolder().toPath().resolve("renovation-exclusions.json"));protectionProblem=null; }
        catch(java.io.IOException e) { protectionProblem=e.getMessage(); }
    }
    boolean protectedBuilding(World world,CityLayout.Placement p) {
        return protectionProblem != null || excluded.stream().anyMatch(a->a.intersects(world.getName(),p.minX()-AccessKit.MARGIN,p.minZ()-AccessKit.MARGIN,p.maxX()+AccessKit.MARGIN,p.maxZ()+AccessKit.MARGIN));
    }
    public Progress snapshot() { return progress; }
    public boolean running() { return task != null; }
    public String coldRoom(boolean apply) {
        return NexusUpgrade.run(plugin, maintenanceWorld(), apply);
    }

    public String metroEntrance(int x, int z, boolean apply) {
        return MetroUpgrade.run(plugin, maintenanceWorld(), MetroUpgrade.entrance(x, z), apply);
    }

    public String metroFurniture(int x, int z, boolean apply) {
        var stop = MetroNetwork.STOPS.stream().filter(s -> s.x() == x && s.z() == z).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Centre de station inconnu."));
        return MetroFurnitureUpgrade.run(plugin, maintenanceWorld(), stop, apply);
    }

    private World maintenanceWorld() {
        World world = plugin.scenario().world();
        if (world == null || !(world.getGenerator() instanceof GroundZeroGenerator))
            throw new IllegalStateException("Générateur Ground Zero requis.");
        if (running() || !plugin.getServer().getOnlinePlayers().isEmpty())
            throw new IllegalStateException("Attendre la fin des rénovations et la déconnexion de tous les joueurs.");
        reloadExclusions();
        if (protectionProblem != null) throw new IllegalStateException(protectionProblem);
        return world;
    }
    /** Work may continue while every player stays inside an entirely excluded district. */
    public boolean blockedByPlayers() {
        World world=plugin.scenario().world();if(world==null)return false;
        return world.getPlayers().stream().anyMatch(player->{var at=player.getLocation();return excluded.stream().noneMatch(a->a.contains(world.getName(),at.getBlockX(),at.getBlockZ()));});
    }

    public void start(int x, int z, int radius) {
        World world = plugin.scenario().world();
        if (running()) throw new IllegalArgumentException("Une rénovation est déjà en cours.");
        reloadExclusions();
        if(protectionProblem!=null) throw new IllegalArgumentException(protectionProblem);
        if (world == null || !(world.getGenerator() instanceof GroundZeroGenerator)) throw new IllegalArgumentException("Ce monde n'utilise pas la ville Ground Zero.");
        if (blockedByPlayers()) throw new IllegalArgumentException("Les joueurs doivent rejoindre un quartier préservé ou quitter Ground Zero avant la rénovation.");
        if (radius < 16 || radius > 768) throw new IllegalArgumentException("Rayon attendu : 16 à 768 blocs.");
        CityLayout layout = CityLayout.of(world);
        ArrayDeque<CityLayout.Placement> buildings = new ArrayDeque<>();
        int moved = 0;
        for (int i = -CityLayout.CITY_CELLS; i <= CityLayout.CITY_CELLS; i++) for (int j = -CityLayout.CITY_CELLS; j <= CityLayout.CITY_CELLS; j++) {
            for (var p : layout.cell(i, j).placements()) {
                if (!eligible(p) || Math.abs(p.minX() - x) > radius || Math.abs(p.minZ() - z) > radius) continue;
                // A former house or shop may have occupied a different part of this cell.
                // Only a terrain rebuild can change the parcel itself.
                if (layout.unchangedPlot(p)) buildings.add(p);
                else moved++;
            }
        }
        ArrayDeque<BuildingUpgrade.Batch> changes = new ArrayDeque<>();
        boolean[] preparing = {false};
        progress = new Progress("running", 0, 0, 0, moved, "Rénovation de " + buildings.size()
                + " bâtiments existants. " + moved + " parcelles déplacées conservées.");
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            // Pause automatically if anyone enters; no surprise construction around a player.
            if (blockedByPlayers()) { progress = new Progress("paused", progress.buildings(), progress.changed(), progress.preserved(), progress.skipped(), "En pause : un joueur est hors des quartiers préservés."); return; }
            if (preparing[0]) return;
            if (changes.isEmpty()) {
                for (var chunk : tickets) chunk.removePluginChunkTicket(plugin);
                tickets.clear();
                if (buildings.isEmpty()) {
                    task.cancel(); task = null;
                    progress = new Progress("done", progress.buildings(), progress.changed(), progress.preserved(), progress.skipped(), "Rénovation terminée. Ajouts et conteneurs conservés.");
                    plugin.events().add("maintenance", progress.message() + " " + progress.changed() + " blocs améliorés."); plugin.status().tick(); return;
                }
                var p = buildings.removeFirst();
                if(protectedBuilding(world,p)) {
                    progress=new Progress("running",progress.buildings(),progress.changed(),progress.preserved(),progress.skipped()+1,"Quartier préservé : aucun travail.");return;
                }
                if (plugin.placed().claims().stream().anyMatch(c -> c.world().equals(world.getName()) && c.x() >= p.minX() - 12 && c.x() <= p.maxX() + 12 && c.z() >= p.minZ() - 12 && c.z() <= p.maxZ() + 12)) {
                    progress = new Progress("running", progress.buildings(), progress.changed(), progress.preserved(), progress.skipped() + 1, "Base revendiquée conservée."); return;
                }
                preparing[0] = true;
                List<java.util.concurrent.CompletableFuture<org.bukkit.Chunk>> loads = new ArrayList<>();
                BlueprintCanvas next = new BlueprintCanvas();Structures.render(p,next,layout);
                var needed=new java.util.HashSet<Long>();
                for(var at:next.blocks.keySet()) needed.add(((long)(at.x()>>4)<<32)|((at.z()>>4)&0xffffffffL));
                for(long chunk:needed) loads.add(world.getChunkAtAsync((int)(chunk>>32),(int)chunk,false));
                java.util.concurrent.CompletableFuture.allOf(loads.toArray(java.util.concurrent.CompletableFuture[]::new))
                    .orTimeout(15, java.util.concurrent.TimeUnit.SECONDS).whenComplete((ignored, error) -> {
                        if (!plugin.isEnabled()) return;
                        plugin.getServer().getScheduler().runTask(plugin, () -> {
                            preparing[0] = false;
                            if (error != null || loads.stream().anyMatch(f -> f.getNow(null) == null)) {
                                progress = new Progress("running", progress.buildings(), progress.changed(), progress.preserved(), progress.skipped() + 1, "Zone encore inexplorée ignorée."); return;
                            }
                            for (var future : loads) { var chunk = future.getNow(null); chunk.addPluginChunkTicket(plugin); tickets.add(chunk); }
                            // Chunk-load listeners have now indexed claims which were not resident before loading.
                            if (plugin.placed().claims().stream().anyMatch(c -> c.world().equals(world.getName()) && c.x() >= p.minX() - 12 && c.x() <= p.maxX() + 12 && c.z() >= p.minZ() - 12 && c.z() <= p.maxZ() + 12)) {
                                progress = new Progress("running", progress.buildings(), progress.changed(), progress.preserved(), progress.skipped() + 1, "Base revendiquée conservée."); return;
                            }
                            try {
                                var plan=BuildingUpgrade.prepare(plugin,world,p,layout);
                                changes.addAll(plan.batches());
                                progress = new Progress("running", progress.buildings() + 1, progress.changed(), progress.preserved()+plan.preserved(), progress.skipped(), "Entrées, circulation et pièces — référence v"+plan.revision()+".");
                            } catch(IllegalStateException e) {
                                progress=new Progress("running",progress.buildings(),progress.changed(),progress.preserved(),progress.skipped()+1,"Bâtiment conservé : accès à vérifier.");
                                plugin.getLogger().info("Rénovation ignorée en "+p.minX()+","+p.minZ()+" : "+e.getMessage());
                            }
                        });
                    });
                return;
            }
            int changed = 0, preserved = 0;
            long deadline = System.nanoTime() + 2_000_000;
            for (int n = 0; n < 128 && !changes.isEmpty() && System.nanoTime() < deadline; n++) {
                var batch=changes.removeFirst();
                int done=BuildingUpgrade.apply(plugin,world,batch,excluded);
                changed+=done;preserved+=batch.edits().size()-done;
            }
            progress = new Progress("running", progress.buildings(), progress.changed() + changed, progress.preserved() + preserved, progress.skipped(), progress.message());
        }, 1L, 1L);
        plugin.status().tick();
    }
    public void close() {
        if(task!=null) task.cancel();task=null;
        facades.clear();
        for(var chunk:tickets) chunk.removePluginChunkTicket(plugin);
        tickets.clear();
    }

    public String testPreservation(Location origin) {
        World world = origin.getWorld();
        var layout = CityLayout.of(world);
        var p = new CityLayout.Placement(CityLayout.Kind.HOUSE_LARGE, origin.getBlockX(), origin.getBlockZ(), 9, 10, org.bukkit.block.BlockFace.NORTH, 81, origin.getBlockY());
        BlueprintCanvas old = new BlueprintCanvas(), next = new BlueprintCanvas();
        Structures.renderRevision(p, old, layout, 2); Structures.render(p, next, layout);
        var positions = new java.util.HashSet<>(old.blocks.keySet()); positions.addAll(next.blocks.keySet());
        for (var pos : positions) if (!world.getBlockAt(pos.x(),pos.y(),pos.z()).getType().isAir()) throw new IllegalStateException("Zone de test occupée");
        try {
            old.blocks.forEach((pos,data) -> world.getBlockAt(pos.x(),pos.y(),pos.z()).setBlockData(data,false));
            Frame frame=new Frame(next,p.minX(),p.minZ(),p.width(),p.depth(),p.front());
            var sentinel = new BlueprintCanvas.Pos(frame.worldX(1,3),origin.getBlockY()+1,frame.worldZ(1,3));
            var block = world.getBlockAt(sentinel.x(),sentinel.y(),sentinel.z()); block.setType(org.bukkit.Material.NETHERITE_BLOCK,false);
            var chest = old.containers.keySet().stream().findFirst().orElseThrow();
            var container = (org.bukkit.block.Container) world.getBlockAt(chest.x(),chest.y(),chest.z()).getState(false);
            container.getInventory().setItem(0,org.bukkit.inventory.ItemStack.of(org.bukkit.Material.DIAMOND,3));
            int changed=0;var plan=BuildingUpgrade.prepare(plugin,world,p,layout);
            var guard=List.of(new RenovationAreas.Area(world.getName(),"Zone test protégée",p.minX()-12,p.minZ()-12,p.maxX()+12,p.maxZ()+12));
            for(var batch:plan.batches()) if(BuildingUpgrade.apply(plugin,world,batch,guard)!=0) throw new IllegalStateException("zone exclue modifiée");
            for(var batch:plan.batches()) changed+=BuildingUpgrade.apply(plugin,world,batch,List.of());
            if (changed < 2 || block.getType() != org.bukkit.Material.NETHERITE_BLOCK) throw new IllegalStateException("ajout joueur écrasé ou rénovation vide");
            var kept=world.getBlockAt(chest.x(),chest.y(),chest.z()).getState(false);
            if (!(kept instanceof org.bukkit.block.Container c) || c.getInventory().getItem(0) == null || c.getInventory().getItem(0).getAmount() != 3) throw new IllegalStateException("coffre altéré");
            return changed + " blocs rénovés, zone exclue respectée, ajout en netherite et diamants du coffre conservés";
        } finally { for (var pos : positions) {
            var block=world.getBlockAt(pos.x(),pos.y(),pos.z());
            if(block.getState(false) instanceof org.bukkit.block.Container box) org.duckcatmine.apocalypse.loot.SearchService.localInventory(box).clear();
            block.setType(org.bukkit.Material.AIR,false);
        } }
    }

    /** Private preview exported from the exact generator models, for before/after review. */
    public static void writePreview(java.nio.file.Path file) throws java.io.IOException {
        List<Object> models=new ArrayList<>();var layout=CityLayout.of(4242);
        for(var spec:List.of(new Object[]{CityLayout.Kind.HOUSE_SMALL,7,8},new Object[]{CityLayout.Kind.HOUSE_LARGE,9,10},new Object[]{CityLayout.Kind.APARTMENT,15,15},new Object[]{CityLayout.Kind.SHOP,12,15})) {
            var kind=(CityLayout.Kind)spec[0];int w=(int)spec[1],d=(int)spec[2];
            var p=new CityLayout.Placement(kind,0,0,w,d,org.bukkit.block.BlockFace.NORTH,81,70);
            java.util.Map<String,Object> versions=new java.util.LinkedHashMap<>();
            for(int revision:new int[]{2,3}) {
                var canvas=new BlueprintCanvas();Structures.renderRevision(p,canvas,layout,revision);
                List<Object> blocks=new ArrayList<>();
                for(var e:canvas.blocks.entrySet()) if(!e.getValue().getMaterial().isAir()) {
                    var pos=e.getKey();blocks.add(java.util.Map.of("x",pos.x(),"y",pos.y(),"z",pos.z(),"state",e.getValue().getAsString(),"solid",e.getValue().getMaterial().isSolid()));
                }
                versions.put(revision==2?"before":"after",blocks);
            }
            models.add(java.util.Map.of("kind",kind.name(),"width",w,"depth",d,"floorY",70,"versions",versions));
        }
        java.nio.file.Files.writeString(file,new com.google.gson.Gson().toJson(java.util.Map.of("models",models)));
    }

    /** Paper integration test: all orientations, furnished rooms, reachable stair ends, shelf inventory markers. */
    public static String verifyBlueprints() {
        int checked = 0;
        CityLayout layout = CityLayout.of(4242);
        for (var kind : List.of(CityLayout.Kind.HOUSE_SMALL, CityLayout.Kind.HOUSE_LARGE, CityLayout.Kind.APARTMENT, CityLayout.Kind.SHOP, CityLayout.Kind.SUPERMARKET)) {
            for (var front : List.of(org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.WEST)) {
                int w = kind == CityLayout.Kind.SUPERMARKET ? 33 : kind == CityLayout.Kind.APARTMENT ? 15 : kind == CityLayout.Kind.SHOP ? 12 : 9;
                int d = kind == CityLayout.Kind.SUPERMARKET ? 29 : kind == CityLayout.Kind.APARTMENT ? 15 : 10;
                var p = new CityLayout.Placement(kind, 0, 0, w, d, front, 81, 70);
                BlueprintCanvas next = new BlueprintCanvas(); Structures.render(p, next, layout);
                if (next.containers.isEmpty()) throw new IllegalStateException(kind + " sans butin");
                for (var point : next.blocks.keySet()) if (point.x() < p.minX()-AccessKit.MARGIN || point.x() > p.maxX()+AccessKit.MARGIN || point.z() < p.minZ()-AccessKit.MARGIN || point.z() > p.maxZ()+AccessKit.MARGIN)
                    throw new IllegalStateException(kind + " sort de sa parcelle");
                AccessAudit.verify(p,next);
                if (kind == CityLayout.Kind.APARTMENT || kind == CityLayout.Kind.HOUSE_LARGE) {
                    Frame frame = new Frame(next, p.minX(), p.minZ(), w,d,front);
                    int levels = kind == CityLayout.Kind.APARTMENT ? Homes.storeys(p.seed()) : 1; // Includes roof access.
                    int u = kind == CityLayout.Kind.APARTMENT ? w / 2 : w - 2, v = kind == CityLayout.Kind.APARTMENT ? d - 6 : 2;
                    for (int level=0; level<levels; level++) for (int step=0; step<4; step++) {
                        int y = 71 + level*4 + step, x = frame.worldX(u,v+step), z = frame.worldZ(u,v+step);
                        var stair=next.blocks.get(new BlueprintCanvas.Pos(x,y,z));
                        if (stair == null || stair.getMaterial() != org.bukkit.Material.STONE_BRICK_STAIRS) throw new IllegalStateException("marche absente : " + kind);
                        for (int dy=1;dy<=2;dy++) {
                            var above=next.blocks.get(new BlueprintCanvas.Pos(x,y+dy,z));
                            if (above != null && !above.getMaterial().isAir()) throw new IllegalStateException("escalier obstrué : " + kind);
                        }
                    }
                }
                for (var entry : next.containers.entrySet()) {
                    var pos = entry.getKey();
                    ProbeCanvas probe = new ProbeCanvas(pos.x(), pos.y(), pos.z()); Structures.render(p, probe, layout);
                    if (probe.found() != entry.getValue()) throw new IllegalStateException("rayon non identifiable");
                }
                // Simulate the worst breach after checking the intact plan. Never edit the generated world.
                var shell = facadeBlocks(p, next);
                verifyWindows(p, shell, Material.GLASS_PANE);
                if (shell.values().stream().noneMatch(data -> "stone".equals(SiegeManager.category(data.getMaterial()))))
                    throw new IllegalStateException("Aucune maçonnerie en façade : " + kind);
                for (Pos pos : shell.keySet()) next.blocks.put(pos, B.AIR);
                AccessAudit.verify(p, next);
                checked++;
            }
        }
        // Exercise both the former ladder supports and the new civic staircases after a breach.
        for (var p : List.of(layout.cell(3, -3).placements().getFirst(), layout.cell(-3, 2).placements().getFirst(),
                layout.cell(2, 1).placements().getFirst(), layout.cell(0, -11).placements().getFirst())) {
            BlueprintCanvas plan = new BlueprintCanvas();
            Structures.render(p, plan, layout);
            var shell = facadeBlocks(p, plan);
            verifyWindows(p, shell, p.kind() == Kind.POLICE ? Material.IRON_BARS : Material.GLASS_PANE);
            if (p.kind() == Kind.HOSPITAL) {
                Frame f = new Frame(plan, p.minX(), p.minZ(), p.width(), p.depth(), p.front());
                int v = p.depth() / 2 - 1;
                BlueprintCanvas legacy = BuildingUpgrade.reference(p, layout, 3);
                if (facadeBlocks(p, legacy).containsKey(new Pos(f.worldX(0, v), p.floorY() + 1, f.worldZ(0, v))))
                    throw new IllegalStateException("Support d’échelle de l’ancien hôpital exposé");
                for (Pos pos : shell.keySet()) plan.blocks.put(pos, B.AIR);
                var helipad = Civic.extractionSite(p);
                if (!AccessAudit.verify(p, plan).contains(new Pos(helipad.x(), helipad.y(), helipad.z())))
                    throw new IllegalStateException("Héliport isolé après une brèche");
            }
            checked++;
        }
        for(var front:List.of(org.bukkit.block.BlockFace.NORTH,org.bukkit.block.BlockFace.EAST,org.bukkit.block.BlockFace.SOUTH,org.bukkit.block.BlockFace.WEST)) {
            for (int seed = 0; seed < 4; seed++) {
                var p = new Placement(seed % 2 == 0 ? Kind.HOUSE_SMALL : Kind.HOUSE_LARGE, -10, -12, 15, 14,
                        front, seed, Terrain.CITY_Y);
                var plan = BuildingUpgrade.reference(p, layout, 4);
                if (StructureLibrary.bundledHouses())
                    AccessAudit.verifyHomeDoors(p, plan, at -> plan.blocks.getOrDefault(at, B.AIR));
                var shell = facadeBlocks(p, plan);
                verifyWindows(p, shell, Material.GLASS_PANE);
                for (int floor : new int[]{0, 5}) {
                    if (shell.entrySet().stream().noneMatch(entry -> entry.getValue().getMaterial() == Material.GLASS_PANE
                            && entry.getKey().y() == p.floorY() + floor + 2))
                        throw new IllegalStateException("Fenêtres de maison sans protection à l’étage " + floor);
                }
                for (Pos pos : shell.keySet()) plan.blocks.put(pos, B.AIR);
                AccessAudit.verify(p, plan);
                checked++;
            }
            for (var kind : List.of(Kind.APARTMENT, Kind.HOUSE_SMALL, Kind.HOUSE_LARGE)) {
                for (int seed : new int[]{-7, 42}) {
                    int width = kind == Kind.APARTMENT ? 15 : seed < 0 ? 12 : 13;
                    int depth = kind == Kind.APARTMENT || seed < 0 ? 15 : 16;
                    var p = new Placement(kind, -17, -19, width, depth, front, seed, Terrain.CITY_Y);
                    verifyFurniture(layout, p);
                    checked++;
                }
            }
            for(int width:new int[]{7,8,9}) for(int depth:new int[]{8,9,10}) for(int seed:new int[]{7,81}) {
                var p=new CityLayout.Placement(CityLayout.Kind.HOUSE_SMALL,0,0,width,depth,front,seed,70);
                BlueprintCanvas canvas=new BlueprintCanvas();Structures.render(p,canvas,layout);AccessAudit.verify(p,canvas);checked++;
            }
        }
        for (var p : List.of(layout.cell(-4, -1).placements().getFirst(), layout.cell(-2, -3).placements().getFirst(),
                layout.cell(-3, 2).placements().getFirst())) {
            var plan = BuildingUpgrade.reference(p, layout, 4);
            var shell = facadeBlocks(p, plan);
            verifyWindows(p, shell, Material.GLASS_PANE);
            for (Pos pos : shell.keySet()) plan.blocks.put(pos, B.AIR);
            AccessAudit.verify(p, plan);
            checked++;
        }
        InteriorAudit.verify(layout);
        return checked + " plans et 40 intérieurs · accès, pièces, lits, coffres, escaliers et portes préservés après brèches en façade";
    }

    private static void verifyFurniture(CityLayout layout, Placement p) {
        var old = BuildingUpgrade.reference(p, layout, 4);
        var next = BuildingUpgrade.reference(p, layout, 5);
        if (!old.containers.equals(next.containers) || next.blocks.equals(old.blocks))
            throw new IllegalStateException("Rénovation sans mobilier ou fouilles déplacées " + p);
        if (BuildingUpgrade.closestRevision(List.of(old, next), old.blocks::get) != 1
                || BuildingUpgrade.closestRevision(List.of(old, next), next.blocks::get) != 2)
            throw new IllegalStateException("Génération du mobilier ambiguë " + p);
        AccessAudit.verify(p, next);
        AccessAudit.verifyHomeDoors(p, next, at -> next.blocks.getOrDefault(at, B.AIR));
        var current = BuildingUpgrade.reference(p, layout, Structures.CURRENT);
        AccessAudit.verify(p, current);
        AccessAudit.verifyHomeDoors(p, current, at -> current.blocks.getOrDefault(at, B.AIR));
        for (int x = p.minX(); x <= p.maxX(); x++) for (int z = p.minZ(); z <= p.maxZ(); z++) {
            if (x != p.minX() && x != p.maxX() && z != p.minZ() && z != p.maxZ()) continue;
            Pos at = new Pos(x, p.floorY() + 1, z);
            if (current.blocks.getOrDefault(at, B.AIR).getMaterial().isAir())
                throw new IllegalStateException("Mur extérieur ouvert au niveau du sol " + at);
        }
        for (var entry : old.blocks.entrySet()) {
            var at = entry.getKey();
            var data = entry.getValue();
            boolean bed = data instanceof org.bukkit.block.data.type.Bed;
            if (bed || data.getMaterial() == Material.STONE_BRICK_STAIRS || at.y() < p.floorY()) {
                if (!data.equals(next.blocks.get(at))) throw new IllegalStateException("Lit, escalier ou cave modifié " + at);
            }
            if (bed) for (int dy = 1; dy <= 2; dy++) {
                if (!next.blocks.getOrDefault(new Pos(at.x(), at.y() + dy, at.z()), B.AIR).getMaterial().isAir())
                    throw new IllegalStateException("Réveil obstrué " + at);
            }
        }
    }

    private static void verifyWindows(Placement p, Map<Pos, BlockData> shell, Material type) {
        if (shell.values().stream().noneMatch(data -> data.getMaterial() == type))
            throw new IllegalStateException("Aucune fenêtre de façade : " + p.kind() + " " + p.front());
        BlockData replacement = B.of(Material.NETHERITE_BLOCK);
        for (var e : shell.entrySet()) {
            if (p.floorY() >= e.getKey().y() || matchesFacade(e.getValue(), replacement))
                throw new IllegalStateException("Sol ou ajout accepté en façade : " + p.kind());
        }
    }

    private static boolean eligible(CityLayout.Placement p) { return switch (p.kind()) {
        case HOUSE_SMALL, HOUSE_LARGE, FARMHOUSE, APARTMENT, SHOP, SUPERMARKET -> true;
        default -> false;
    }; }
    private static boolean loaded(World w, CityLayout.Placement p) {
        for (int x = p.minX() >> 4; x <= p.maxX() >> 4; x++) for (int z = p.minZ() >> 4; z <= p.maxZ() >> 4; z++) if (!w.isChunkLoaded(x,z)) return false;
        return true;
    }
}
