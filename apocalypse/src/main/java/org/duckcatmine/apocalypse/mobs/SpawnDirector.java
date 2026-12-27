package org.duckcatmine.apocalypse.mobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.fauna.FaunaService;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.Metro;
import org.duckcatmine.apocalypse.scenario.city.Sector;
import org.duckcatmine.apocalypse.scenario.city.SewerRoutes;
import org.duckcatmine.apocalypse.scenario.city.Terrain;
import org.duckcatmine.apocalypse.perception.Awareness;
import org.duckcatmine.apocalypse.spawn.MapTeleportService;

/**
 * Keeps a bounded population around each active survivor: local cap and archetype mix by sector, a little more at
 * night, outdoors or in selected abandoned interiors, out of reach, never in unloaded chunks.
 * Hordes and tension cycles come with the threat director.
 */
public final class SpawnDirector {
    enum Encounter { ORDINARY, HORDE, REINFORCEMENT }

    private static final int LOCAL_RADIUS = 240;
    private static final int ATTEMPTS = 8;

    private final DuckCatApocalypse plugin;
    private final Random random = new Random();
    private final ApproachChunks chunks;
    private final IndoorSpawns indoor;
    private final SewerPatrols patrols;
    private static final class Group {
        final java.util.Set<UUID> members=new java.util.HashSet<>();
        final Location goal;
        final long until;
        ApproachChunks.Lease lease;
        int cx,cz,cursor;boolean moving;
        CityLayout.InteriorSite interior;
        boolean patrol;
        Group(Location goal,long until,ApproachChunks.Lease lease,int x,int z){this.goal=goal;this.until=until;this.lease=lease;cx=x;cz=z;}
    }
    private final java.util.List<Group> groups=new java.util.ArrayList<>();
    private int reserved;
    private boolean closed;

    public SpawnDirector(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        chunks=new ApproachChunks(plugin);
        indoor=new IndoorSpawns(plugin);
        patrols = new SewerPatrols(plugin, indoor);
    }
    public void restore(){chunks.recover();}
    public void close(){closed=true;for(Group g:groups)g.lease.close();groups.clear();chunks.close();}
    /** Membership survives the handoff from distant approach to local AI. */
    public String hordeOf(Entity entity) {
        if (plugin.threat().marching(entity)) return "migration";
        return entity.getPersistentDataContainer().get(plugin.keys().horde, PersistentDataType.STRING);
    }

    public int approachChunks(){return chunks.count();}
    public IndoorSpawns indoor(){return indoor;}
    public ApproachChunks approachLeases(){return chunks;}
    // At most four 3 × 3 leases. Leave one for an overlapping handoff as a group crosses a chunk boundary.
    static int groupLimit(boolean boss, boolean column) {
        return ApproachChunks.BUDGET / 9 - 1 - (boss ? 1 : 0) - (column ? 1 : 0);
    }

    static int groupLimit(boolean boss, boolean column, int resonantApproaches) {
        return groupLimit(boss, column) - resonantApproaches;
    }

    private int groupLimit() {
        return groupLimit(plugin.nemesis().presentOrIncoming(), plugin.threat().migrating(), plugin.resonant().approaches());
    }

    public boolean columnLeaseAvailable() { return groups.size() <= groupLimit(); }

    /** A reservation is spent by its owner only. Count each real mob once, even during a moving handoff. */
    record Slots(int cap, int alive, int pending, int column, boolean incomingBoss) {
        int forColumn() { return Math.max(0, cap - alive - pending - (incomingBoss ? 1 : 0)); }
        int forBoss() { return Math.max(0, cap - alive - pending - column); }
        int free() { return Math.max(0, forColumn() - column); }

        boolean walkersFit(int limit, int loaded, int amount) {
            return limit == 0 || loaded + amount <= limit;
        }
        boolean extraWalkerFits(int limit, int loaded) { return walkersFit(limit, loaded, column + 1); }
    }

    private Slots slots() {
        return new Slots(plugin.settings().spawning().globalCap(), plugin.mobs().count(),
                reserved + (plugin.resonant().incoming() ? 1 : 0), plugin.threat().reservedWalkers(), plugin.nemesis().incoming());
    }

    boolean roomForResonant() {
        return !closed && groups.size() < groupLimit() && availableSlots() > 0;
    }

    boolean roomForNemesis() {
        return groups.size() <= groupLimit() && !chunks.busy() && slots().forBoss() > 0;
    }

    public boolean roomForColumn(int count) {
        Slots budget = slots();
        return budget.forColumn() >= count && budget.walkersFit(plugin.settings().archetype(ApocalypseConfig.WALKER).maxAlive(),
                plugin.mobs().countByArchetype().getOrDefault(ApocalypseConfig.WALKER, 0), count);
    }

    public int availableSlots() { return slots().free(); }

    public boolean roomForCarrier() {
        var walker = plugin.settings().archetype(ApocalypseConfig.WALKER);
        return walker != null && availableSlots() > 0 && (walker.maxAlive() == 0
                || slots().extraWalkerFits(walker.maxAlive(), plugin.mobs().countByArchetype().getOrDefault(ApocalypseConfig.WALKER, 0)));
    }

    /** Offline-only integration fixture, using the same leases, navigation and cleanup as real distant spawns. */
    public boolean trialApproach(Mob mob,Location goal){
        if(!mob.getWorld().getPlayers().isEmpty())throw new IllegalStateException("Test réservé au monde vide");
        var at=mob.getLocation();
        return chunks.acquire(mob.getWorld(),at.getBlockX()>>4,at.getBlockZ()>>4,lease->{
            if(lease==null)return;Group group=new Group(goal.clone(),System.currentTimeMillis()+30_000,lease,at.getBlockX()>>4,at.getBlockZ()>>4);
            group.members.add(mob.getUniqueId());groups.add(group);
        });
    }
    public boolean approaching(Entity e){return groups.stream().anyMatch(g->!g.patrol && g.members.contains(e.getUniqueId()));}
    public int approachingCount(){return groups.stream().mapToInt(g->g.members.size()).sum();}

    private CityLayout layout(World world) {
        return world.getGenerator() instanceof GroundZeroGenerator ? CityLayout.of(world) : null;
    }

    public Sector sectorAt(Location location) {
        CityLayout layout = layout(location.getWorld());
        return layout == null ? Sector.RESIDENTIAL : layout.sectorAt(location.getBlockX(), location.getBlockZ());
    }

    public void tick() {
        ApocalypseConfig settings = plugin.settings();
        ApocalypseConfig.Spawning spawning = settings.spawning();
        World world = plugin.scenario().world();
        if(world==null)return;
        despawnFar(world, Math.min(SpawnDistance.MAXIMUM,spawning.despawnDistance()));
        if (!plugin.scenario().isEnabled() || !spawning.enabled()) return;
        int available = availableSlots();
        if (available == 0) return;
        boolean night = !world.isDayTime();
        if (plugin.scenario().generatedCity() && !closed && !chunks.busy() && groups.size() < groupLimit()) {
            CityLayout city = layout(world);
            if (city != null) for (Player player : world.getPlayers()) {
                int budget = Math.min(available, patrols.budget(player, city));
                if (budget > 0 && enqueuePatrol(player, city, budget)) return;
            }
        }
        for (Player player : world.getPlayers()) {
            if (player.isDead() || !plugin.sessions().isSurvivor(player)) continue;
            Sector sector = sectorAt(player.getLocation());
            ApocalypseConfig.SectorRule rule = settings.sector(sector.id());
            if (rule == null || rule.mix().isEmpty()) continue;
            int base = localCap(rule, spawning);
            int near = plugin.mobs().countNear(player.getLocation(), LOCAL_RADIUS) + reserved;
            int regular = plugin.threat().localCap(base + (night ? spawning.nightBonus() : 0)) - near;
            int limit = Math.min(spawning.perTick(), available);
            int capacity = regular < limit && !night && spawning.nightBonus() > 0 && plugin.threat().eclipseFor(player)
                    ? plugin.threat().localCap(base + spawning.nightBonus()) - near : regular;
            int count = Math.min(limit, capacity);
            if (count > 0 && enqueue(player, count, Encounter.ORDINARY, Math.max(0, regular)) > 0) return;
        }
    }

    /** Same reservations and minimum distance as street groups, but no idle indoor slot or live player target. */
    private boolean enqueuePatrol(Player player, CityLayout city, int budget) {
        var owner = Awareness.Source.of(plugin, player);
        if (owner == null) return false;
        World world = player.getWorld();
        var at = player.getLocation();
        var rules = plugin.settings().spawning();
        int min = Math.max(SpawnDistance.MINIMUM, rules.minDistance());
        int max = Math.min(rules.maxDistance(), rules.despawnDistance());
        var lanes = SewerRoutes.lanes(city, at.getBlockX(), at.getBlockY(), at.getBlockZ(), min, max);
        java.util.Collections.shuffle(lanes, random);
        lanes.sort(java.util.Comparator.comparingInt(r -> Math.max(Math.abs(at.getBlockX() - r.x()),
                Math.abs(at.getBlockZ() - r.z())) / 24));
        for (var lane : lanes) {
            var start = new Location(world, lane.x() + .5, CityLayout.SUBLEVEL_Y + 1, lane.z() + .5);
            if (!world.getWorldBorder().isInside(start) || nearAnySurvivor(world, start, min)
                    || patrolKind(city.sectorAt(lane.x(), lane.z()), false) == null) continue;
            int cx = lane.x() >> 4, cz = lane.z() >> 4;
            reserved += budget;
            if (chunks.acquire(world, cx, cz, lease -> {
                reserved -= budget;
                if (lease == null) return;
                var goal = new Location(world, lane.endX() + .5, CityLayout.SUBLEVEL_Y + 1, lane.endZ() + .5);
                Group group = new Group(goal, System.currentTimeMillis() + 50_000, lease, cx, cz);
                group.patrol = true;
                try {
                    var current = plugin.getServer().getPlayer(owner.player());
                    var live = plugin.settings().spawning();
                    if (closed || groups.size() >= groupLimit() || !live.enabled() || !plugin.scenario().isScenarioWorld(world)
                            || current == null || !world.equals(current.getWorld())
                            || !owner.equals(Awareness.Source.of(plugin, current))) return;
                    int count = Math.min(budget, patrols.budget(current, city));
                    for (int step = 0; step <= 4 && group.members.size() < count && availableSlots() > 0; step += 2) {
                        Location spot = patrols.spot(world, city, lane, step);
                        if (spot == null || nearAnySurvivor(world, spot, Math.max(SpawnDistance.MINIMUM, live.minDistance()))
                                || SpawnDistance.outside(spot.getX(), spot.getZ(), current.getX(), current.getZ(),
                                        Math.min(live.maxDistance(), live.despawnDistance()))) continue;
                        var sector = sectorAt(spot);
                        String kind = patrolKind(sector, group.members.size() == 2);
                        if (kind == null) continue;
                        Mob mob = city.estuary() && random.nextInt(7)==0 ? EstuarySpecies.RAT.spawn(plugin,kind,spot)
                                : plugin.mobs().spawn(kind, pickAppearance(plugin.settings().archetype(kind), sector), spot);
                        if (mob == null) continue;
                        if (!mob.isValid()) { plugin.mobs().forget(mob.getUniqueId()); continue; }
                        plugin.mobs().sewerRunner(mob);
                        group.members.add(mob.getUniqueId());
                    }
                    if (!group.members.isEmpty()) {
                        groups.add(group);
                        patrols.departed(current);
                    }
                } finally {
                    if (!groups.contains(group)) lease.close();
                }
            })) return true;
            reserved -= budget;
        }
        return false;
    }

    private String patrolKind(Sector sector, boolean escort) {
        var rule = plugin.settings().sector(sector.id());
        if (rule == null || rule.localCap() == 0) return null;
        var alive = plugin.mobs().countByArchetype();
        for (String id : escort ? List.of("pursuer", "runner") : List.of("runner", "pursuer"))
            if (rule.mix().getOrDefault(id, 0d) > 0 && allowed(id, alive)) return id;
        return null;
    }

    /** Sector cap scaled by the density setting (at least one where a sector has any). */
    static int localCap(ApocalypseConfig.SectorRule rule, ApocalypseConfig.Spawning spawning) {
        if (rule.localCap() == 0) return 0;
        return Math.max(1, (int) Math.round(rule.localCap() * spawning.density()));
    }

    /** Outdoors only. Wolves patrol the whole city, including the square and its surrounding streets. */
    static String animalKind(Sector sector, double spawnShare, double roll) {
        double share = sector == Sector.COUNTRYSIDE || sector == Sector.OUTSKIRTS ? spawnShare * 2 : spawnShare;
        share = Math.min(0.9, share);
        if (roll >= share) return null;
        double wolves = share * switch (sector) {
            case COUNTRYSIDE -> 0.35;
            case OUTSKIRTS -> 0.60;
            default -> 1.0;
        };
        if (roll >= wolves) return FaunaService.LIVESTOCK;
        // A quarter of existing wolf slots, without increasing the number of animals.
        return roll < wolves / 4 ? FaunaService.BLACK_WOLF : FaunaService.WOLF;
    }

    private LivingEntity outdoorAnimal(Location spot, String selected) {
        var fauna = plugin.settings().play().fauna();
        if (!fauna.enabled()) return null;
        Sector sector = sectorAt(spot);
        boolean explicit = FaunaService.isAnimalKind(selected);
        String kind = explicit ? selected : animalKind(sector, fauna.spawnShare(), random.nextDouble());
        if (kind == null) return null;
        var alive = plugin.mobs().countByArchetype();
        if (allowed(kind, alive)) return plugin.fauna().spawnInfected(spot, kind);
        // At the black wolf cap, preserve the normal population mix.
        if (!explicit && FaunaService.BLACK_WOLF.equals(kind) && allowed(FaunaService.WOLF, alive))
            return plugin.fauna().spawnInfected(spot, FaunaService.WOLF);
        return null;
    }

    /** Small capped reinforcement (howler call): walkers only, inside the global budget, never next to the survivor. */
    public void reinforce(Player player, int count) {
        enqueue(player,count,Encounter.REINFORCEMENT);
    }

    /** A generator may fill a missing place in its group only on already simulated, distant streets. */
    Mob generatorWalker(Player player) {
        var rules = plugin.settings().spawning();
        if (player == null || closed || !rules.enabled() || !plugin.threat().exposed(player) || availableSlots() == 0
                || !allowed(ApocalypseConfig.WALKER, plugin.mobs().countByArchetype())) return null;
        World world = player.getWorld();
        Sector sector = sectorAt(player.getLocation());
        var rule = plugin.settings().sector(sector.id());
        if (rule == null || rule.localCap() == 0 || rule.mix().getOrDefault(ApocalypseConfig.WALKER, 0d) <= 0) return null;
        boolean night = !world.isDayTime() || plugin.threat().eclipseFor(player);
        int cap = plugin.threat().localCap(localCap(rule, rules) + (night ? rules.nightBonus() : 0));
        if (plugin.mobs().countNear(player.getLocation(), LOCAL_RADIUS) + reserved >= cap) return null;
        int min = Math.max(SpawnDistance.MINIMUM, rules.minDistance());
        int max = Math.min(SpawnDistance.MAXIMUM, Math.min(rules.maxDistance(), rules.despawnDistance()));
        if (max <= min) return null;
        Location spot = findSpot(world, player, min, max);
        if (spot == null || SpawnDistance.outside(spot.getX(), spot.getZ(), player.getX(), player.getZ(), max)
                || !spot.isChunkLoaded() || spot.getChunk().getLoadLevel() != org.bukkit.Chunk.LoadLevel.ENTITY_TICKING
                || !plugin.placed().claimsAt(spot).isEmpty()
                || plugin.renovator().protectedArea(world, spot.getBlockX(), spot.getBlockZ())) return null;
        var street = plugin.settings().sector(sectorAt(spot).id());
        if (street == null || street.localCap() == 0 || street.mix().getOrDefault(ApocalypseConfig.WALKER, 0d) <= 0) return null;
        return plugin.mobs().spawnWalker(spot);
    }

    /**
     * A horde: a group gathered out of sight, further than usual, that walks to where the survivor is now. Inside the
     * global budget; the mix follows the sector where the group appears. Returns how many infected came.
     */
    public int horde(Player player, int size) {
        return enqueue(player,size,Encounter.HORDE);
    }

    /** A manual test chooses the species regardless of district mix or progression. All population limits still apply. */
    public String spawnForBestiary(Player player, String kind) {
        var type = plugin.settings().archetype(kind);
        if (type == null) throw new IllegalArgumentException("Cette créature ne figure pas dans le bestiaire actif.");
        if (closed || !plugin.sessions().canAssist(player) || !plugin.threat().exposed(player))
            throw new IllegalArgumentException("Choisis un survivant actif sans protection temporaire.");
        if (!plugin.settings().spawning().enabled()) throw new IllegalArgumentException("Apparitions désactivées.");
        if (availableSlots() == 0) throw new IllegalArgumentException("Le plafond des infectés est atteint ou réservé.");
        if (NemesisService.NEMESIS.equals(kind)) {
            // Its natural spawn weight is zero. Only the normal, asynchronous hunt may introduce this boss.
            if (!plugin.settings().play().survival().boss()) throw new IllegalArgumentException("Némésis est désactivé.");
            if (!plugin.nemesis().summon(player))
                throw new IllegalArgumentException("Némésis est déjà en chasse ou ce survivant ne peut pas être traqué.");
            return "Némésis cherche un point d’arrivée entre 80 et 120 blocs de " + player.getName() + ".";
        }
        Location center = player.getLocation();
        if (encounterBudget(center, sectorAt(center)) <= 0)
            throw new IllegalArgumentException("Le plafond local des infectés est atteint.");
        if (!ApocalypseConfig.RESONANT.equals(kind) && !allowed(kind, plugin.mobs().countByArchetype(), type.minThreat()))
            throw new IllegalArgumentException("Apparition de cette espèce désactivée ou plafond atteint.");
        Location spot = bestiarySpot(center);
        if (spot == null) throw new IllegalArgumentException("Aucun espace libre à 12–28 blocs. Rejoins une rue dégagée.");
        if (ApocalypseConfig.RESONANT.equals(kind)) return plugin.resonant().summon(spot);
        LivingEntity mob = FaunaService.isAnimalKind(kind) ? plugin.fauna().spawnInfected(spot, kind)
                : plugin.mobs().spawn(kind, pickAppearance(type, sectorAt(spot)), spot);
        if (mob == null) throw new IllegalArgumentException("Faune indisponible ou plafond des animaux infectés atteint.");
        if (!mob.isValid() || !plugin.mobs().tracks(mob) || !kind.equals(plugin.mobs().archetypeOf(mob))) {
            plugin.mobs().forget(mob.getUniqueId());
            mob.remove();
            throw new IllegalArgumentException("Apparition refusée par le serveur.");
        }
        return type.name() + " près de " + player.getName() + " · X " + spot.getBlockX() + ", Y " + spot.getBlockY()
                + ", Z " + spot.getBlockZ() + ".";
    }

    /** Immediate encounters share a local limit, independently of mobs still approaching from distant streets. */
    private int encounterBudget(Location center, Sector sector) {
        var rule = plugin.settings().sector(sector.id());
        if (rule == null || rule.localCap() == 0) return 0;
        var rules = plugin.settings().spawning();
        boolean night = !center.getWorld().isDayTime() || plugin.threat().eclipseAt(center);
        int cap = plugin.threat().localCap(localCap(rule, rules) + (night ? rules.nightBonus() : 0));
        return Math.min(rules.perTick(), cap - plugin.mobs().countNear(center, 32));
    }

    /**
     * A voluntary, announced encounter on the same roof or square. Like a horde it shares the global
     * reservations. In addition, cap the immediate fight by sector, independently of distant approaches.
     * No asynchronous preparations, chunk tickets, player targets or deferred spawns after cancellation.
     */
    public List<Mob> extraction(Location center, List<String> kinds) {
        var rules = plugin.settings().spawning();
        if (closed || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(center.getWorld())
                || !rules.enabled() || plugin.threat().migrating() || !center.isChunkLoaded() || !unclaimed(center))
            return List.of();
        Sector sector = sectorAt(center);
        int budget = encounterBudget(center, sector);
        if (budget <= 0) return List.of();
        var rule = plugin.settings().sector(sector.id());
        List<Mob> result = new ArrayList<>();
        for (String id : kinds) {
            if (result.size() >= budget || availableSlots() <= 0) break;
            if (!("runner".equals(id) || "spitter".equals(id) || "breaker".equals(id))
                    || rule.mix().getOrDefault(id, 0d) <= 0) continue;
            // The late assault can unlock the default level-two Breaker without changing world progression.
            double threat = "breaker".equals(id) ? Math.max(2, plugin.threat().level()) : plugin.threat().level();
            if (!allowed(id, plugin.mobs().countByArchetype(), threat)) continue;
            Location spot = extractionSpot(center);
            if (spot == null) break;
            Appearance look = pickAppearance(plugin.settings().archetype(id), sector);
            Zombie mob = plugin.mobs().spawn(id, look, spot);
            if (mob == null) continue;
            if (!mob.isValid()) {
                plugin.mobs().forget(mob.getUniqueId());
                continue;
            }
            plugin.mobs().send(mob, center, 30_000);
            result.add(mob);
        }
        return result;
    }

    private boolean unclaimed(Location at) {
        int x = at.getBlockX(), z = at.getBlockZ();
        return !plugin.renovator().protectedArea(at.getWorld(), x, z) && plugin.placed().claimsAt(at).isEmpty();
    }

    private boolean marineColumn(World world, int x, int z, int depth) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        for (int i = 0; i < depth; i++)
            if (world.getBlockAt(x, Terrain.WATER_Y - i, z).getType() != Material.WATER) return false;
        Location at = new Location(world, x + .5, MarineHabitat.SPAWN_Y, z + .5);
        return world.getWorldBorder().isInside(at) && unclaimed(at);
    }

    /** Three rings stay within 12–28 blocks even after centering on a block. */
    static Location bestiaryCandidate(Location center, double start, int attempt) {
        return ring(center, start + attempt * Math.TAU / 16, 13 + 7 * (attempt / 16));
    }

    /** Choose before the lease. Geometry only, no world reads in unloaded chunks. */
    Location resonantCandidate(Location center, double reach) {
        var rules = plugin.settings().spawning();
        int min = Math.max(SpawnDistance.MINIMUM, rules.minDistance());
        int max = Math.min(Math.min(min + 22, (int) reach - 1), Math.min(rules.maxDistance(), rules.despawnDistance()));
        if (max <= min) return null;
        World world = center.getWorld();
        CityLayout city = layout(world);
        for (int i = 0; i < 32; i++) {
            Location edge = ring(center, random.nextDouble() * 2 * Math.PI, min + 1 + random.nextInt(max - min));
            if (world.getWorldBorder().isInside(edge) && !nearAnySurvivor(world, edge, min)
                    && (city == null || city.openGround(edge.getBlockX(), edge.getBlockZ()))) return edge;
        }
        return null;
    }

    Location resonantSpot(Location edge) {
        World world = edge.getWorld();
        Location spot = outdoorSpot(world, edge.getBlockX(), edge.getBlockZ());
        if (spot == null || nearAnySurvivor(world, spot, Math.max(SpawnDistance.MINIMUM, plugin.settings().spawning().minDistance()))
                || !roomForLargeMob(spot.getBlock()) || !clearEncounter(spot)
                || encounterBudget(spot, sectorAt(spot)) <= 0) return null;
        return spot;
    }

    /** Return a survivor of an earlier hunt to its own floor. No new chunks or ticket for a local return. */
    Location resonantReturn(Location last) {
        World world = last.getWorld();
        if (last.getY() <= world.getMinHeight() || last.getY() + 4 >= world.getMaxHeight()) return null;
        // A wall, another hunter or a barricade may now occupy the saved position.
        Location spot = returnColumn(last, last.getBlockX(), last.getBlockZ());
        if (spot != null) return spot;
        for (int d = 1; d <= 3; d++) for (BlockFace face : RETURN_DIRECTIONS) {
            spot = returnColumn(last, last.getBlockX() + d * face.getModX(), last.getBlockZ() + d * face.getModZ());
            if (spot != null) return spot;
        }
        return null;
    }

    private static final List<BlockFace> RETURN_DIRECTIONS = List.of(
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

    private Location returnColumn(Location last, int x, int z) {
        World world = last.getWorld();
        Location spot = new Location(world, x + .5, last.getBlockY(), z + .5);
        if (!world.getWorldBorder().isInside(spot) || nearAnySurvivor(world, spot, 8)) return null;
        for (int cx = (x - 1) >> 4; cx <= (x + 1) >> 4; cx++)
            for (int cz = (z - 1) >> 4; cz <= (z + 1) >> 4; cz++)
                if (!world.isChunkLoaded(cx, cz)) return null;
        if (spot.getChunk().getLoadLevel() != org.bukkit.Chunk.LoadLevel.ENTITY_TICKING) return null;
        // A snapshot can catch the hunter mid-jump. Stop at the first floor, never cross it.
        for (int dy = 0; dy <= 3 && spot.getBlockY() > world.getMinHeight(); dy++) {
            if (!spot.getBlock().getRelative(BlockFace.DOWN).isPassable()) {
                return roomForLargeMob(spot.getBlock()) && clearEncounter(spot)
                        && encounterBudget(spot, sectorAt(spot)) > 0 ? spot : null;
            }
            spot.subtract(0, 1, 0);
        }
        return null;
    }

    private Location bestiarySpot(Location center) {
        World world = center.getWorld();
        double start = random.nextDouble() * Math.TAU;
        for (int i = 0; i < 48; i++) {
            Location edge = bestiaryCandidate(center, start, i);
            int x = edge.getBlockX(), z = edge.getBlockZ();
            // Keep the entire 3 × 4 × 3 volume, including oversized creatures, in one simulated chunk.
            if ((x & 15) == 0 || (x & 15) == 15 || (z & 15) == 0 || (z & 15) == 15 || !edge.isChunkLoaded()
                    || edge.getChunk().getLoadLevel() != org.bukkit.Chunk.LoadLevel.ENTITY_TICKING
                    || nearAnySurvivor(world, edge, 8)) continue;
            Location spot = outdoorSpot(world, x, z);
            if (spot == null || spot.distanceSquared(center) > 28 * 28 || !clearEncounter(spot)) continue;
            var rule = plugin.settings().sector(sectorAt(spot).id());
            if (rule == null || rule.localCap() == 0) continue;
            Location safe = MapTeleportService.safeColumn(world, x, spot.getBlockY(), z);
            if (safe == null || safe.getBlockY() != spot.getBlockY()) continue;
            if (roomForLargeMob(spot.getBlock())) return spot;
        }
        return null;
    }

    private static boolean roomForLargeMob(Block feet) {
        if (feet.getY() + 3 >= feet.getWorld().getMaxHeight()) return false;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < 4; y++) {
            if (!feet.getRelative(x, y, z).isEmpty()) return false;
        }
        return true;
    }

    /** A twelve-block ring clears the seven-block circle and stays on the narrow side of the helipad. */
    static Location extractionCandidate(Location center, double angle) {
        return ring(center, angle, 12);
    }

    private static Location ring(Location center, double angle, int radius) {
        return new Location(center.getWorld(), Math.floor(center.getX() + radius * Math.cos(angle)) + .5,
                center.getBlockY(), Math.floor(center.getZ() + radius * Math.sin(angle)) + .5);
    }

    private boolean clearEncounter(Location spot) {
        Block floor = spot.getBlock().getRelative(BlockFace.DOWN);
        return unclaimed(spot) && floor.getType().isOccluding() && !plugin.siege().hasDamage(floor)
                && plugin.placed().get(floor) == null && !plugin.placed().unreadable(floor)
                && spot.getWorld().getNearbyLivingEntities(spot, 1.5).isEmpty();
    }

    private Location extractionSpot(Location center) {
        World world = center.getWorld();
        double start = random.nextDouble() * Math.TAU;
        for (int i = 0; i < 16; i++) {
            Location edge = extractionCandidate(center, start + i * Math.TAU / 16);
            if (!edge.isChunkLoaded() || nearAnySurvivor(world, edge, 7)) continue;
            int x = edge.getBlockX(), z = edge.getBlockZ();
            int top = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
            if (top < center.getBlockY() - 2 || top > center.getBlockY() - 1) continue;
            Location spot = MapTeleportService.safeColumn(world, x, top + 1, z);
            if (spot != null && spot.getBlockY() == top + 1 && clearEncounter(spot)) return spot;
        }
        return null;
    }

    /** A cold snap changes an existing walker slot only, never the population or the sector mix. */
    static boolean frostbiteCandidate(Encounter encounter, boolean outdoors, String id, boolean cold) {
        return cold && encounter == Encounter.ORDINARY && outdoors && ApocalypseConfig.WALKER.equals(id);
    }

    private int enqueue(Player player, int requested, Encounter encounter) {
        return enqueue(player, requested, encounter, requested);
    }

    /** Eclipse-only slots require an outdoor patrol. Natural night and explicit calls keep their usual budget. */
    static int encounterSlots(int requested, int regular, boolean allowsBonus) {
        return allowsBonus ? requested : Math.min(requested, regular);
    }

    /** Returns reserved capacity, not an invented synchronous spawn count. Each individual is rechecked after loading. */
    private int enqueue(Player player, int requested, Encounter encounter, int regular) {
        boolean walkersOnly = encounter == Encounter.REINFORCEMENT;
        var rules=plugin.settings().spawning();World world=player.getWorld();
        if(closed||chunks.busy()||groups.size()>=groupLimit()||!plugin.scenario().isEnabled()||!rules.enabled()
                ||!plugin.sessions().isSurvivor(player)||!plugin.scenario().isScenarioWorld(world))return 0;
        if (walkersOnly && !allowed(ApocalypseConfig.WALKER, plugin.mobs().countByArchetype())) return 0;
        int limit = Math.min(20, Math.min(requested, availableSlots()));
        if (limit <= 0) return 0;
        Location goal=player.getLocation().clone();
        int min=Math.max(SpawnDistance.MINIMUM,rules.minDistance()),max=Math.min(199,Math.max(min+1,rules.maxDistance()));
        int[] candidate=null;
        CityLayout.InteriorSite interior=null;
        CityLayout layout = layout(world);
        boolean metro = plugin.scenario().generatedCity() && goal.getY() >= Metro.FLOOR + 1 && goal.getY() < Metro.FLOOR + 4
                && Math.abs(goal.getZ() - Metro.Z) <= 9 && Math.abs(goal.getX()) <= Metro.END + 1;
        boolean below = metro || goal.getY() > CityLayout.SUBLEVEL_Y && goal.getY() < CityLayout.SUBLEVEL_Y + 4;
        double chance = below && encounter == Encounter.ORDINARY ? Math.min(1, rules.indoorChance() * 2) : rules.indoorChance();
        boolean preferIndoor = regular > 0 && !walkersOnly && groups.stream().noneMatch(g -> g.interior != null) && random.nextDouble() < chance;
        // Use an ordinary interior slot, not a second spawn budget. A gallery is too narrow for random radial probes.
        if (preferIndoor && encounter == Encounter.ORDINARY && layout != null && (below || random.nextBoolean())) {
            double heading = player.getVehicle() instanceof org.bukkit.entity.Minecart train
                    ? train.getVelocity().getX() : plugin.metro().headingX(player);
            var ambush = metro ? IndoorSpawns.metroAmbush(goal.getX(), goal.getZ(), min, max, heading, random)
                    : IndoorSpawns.ambush(layout, goal.getX(), goal.getZ(), min, max, random);
            if (ambush != null) {
                Location at = new Location(world, ambush.x() + .5, ambush.site().floorY() + 1, ambush.z() + .5);
                var rule = plugin.settings().sector(sectorAt(at).id());
                if (rule != null && rule.localCap() > 0 && !IndoorSpawns.mix(ambush.site(), rule.mix()).isEmpty()
                        && world.getWorldBorder().isInside(at) && !nearAnySurvivor(world, at, min)) {
                    candidate = new int[]{ambush.x(), ambush.z()};
                    interior = ambush.site();
                }
            }
        }
        for(int attempt=0;candidate==null&&attempt<16;attempt++){
            double angle=random.nextDouble()*Math.PI*2,distance=min+random.nextDouble()*(max-min);
            int x=(int)Math.floor(goal.getX()+Math.cos(angle)*distance),z=(int)Math.floor(goal.getZ()+Math.sin(angle)*distance);
            Location at=new Location(world,x+.5,goal.getY(),z+.5);
            boolean inside=preferIndoor&&!below&&attempt<12;
            var site=inside&&layout!=null?layout.interiorAt(x,z):null;
            if(!world.getWorldBorder().isInside(at)||nearAnySurvivor(world,at,min))continue;
            if(inside?(site==null||!site.infested(world.getSeed())):(layout!=null&&!layout.openGround(x,z)))continue;
            candidate=new int[]{x,z};interior=site;break;
        }
        if(candidate==null)return 0;
        int count = encounterSlots(limit, regular, interior == null);
        int x=candidate[0],z=candidate[1];var site=interior;UUID requester=player.getUniqueId();reserved+=count;
        boolean accepted=chunks.acquire(world,x>>4,z>>4,lease->{
            reserved-=count;if(lease==null)return;
            Player current=plugin.getServer().getPlayer(requester);
            // An announcement or a new boss can have claimed a group during the asynchronous load.
            if(closed||groups.size()>=groupLimit()||!plugin.scenario().isEnabled()||!plugin.settings().spawning().enabled()||current==null||current.isDead()
                    ||!current.getWorld().equals(world)||!plugin.sessions().isSurvivor(current)){lease.close();return;}
            // Ambient patrols approach the neighbourhood. Only explicit calls and hordes know the exact rally point.
            Location rally = goal;
            if (site == null && encounter == Encounter.ORDINARY) {
                double dx = x + .5 - goal.getX(), dz = z + .5 - goal.getZ();
                double scale = (24 + random.nextDouble() * 12) / Math.max(1, Math.hypot(dx, dz));
                rally = goal.clone().add(dx * scale, 0, dz * scale);
                if (!world.getWorldBorder().isInside(rally)) rally = new Location(world, x + .5, goal.getY(), z + .5);
                if (layout != null) rally.setY(layout.groundY(rally.getBlockX(), rally.getBlockZ()) + 1);
            }
            Group group=new Group(rally,System.currentTimeMillis()+120_000,lease,x>>4,z>>4);
            group.interior=site;
            if(site!=null&&!indoor.allowed(world,site)){lease.close();return;}
            var sector=sectorAt(new Location(world,x,goal.getY(),z));var rule=plugin.settings().sector(sector.id());
            Map<String,Double> mix=rule==null?Map.of(ApocalypseConfig.WALKER,1.0):rule.mix();
            if (site != null) mix = IndoorSpawns.mix(site, mix);
            boolean underground = site != null && site.underground();
            if (underground && (rule == null || rule.localCap() == 0 || mix.isEmpty())) { lease.close(); return; }
            String horde = encounter == Encounter.HORDE ? UUID.randomUUID().toString() : null;
            var occupied = new java.util.HashSet<Integer>();
            // The survivor may have reached cover or the eclipse ended while the chunks were loading.
            boolean eclipse = site == null && !walkersOnly && plugin.threat().eclipseFor(current);
            for(int n=0;n<(underground ? Math.min(count, 3) : count)&&availableSlots()>0;n++){
                int sx, sz;
                if (underground) {
                    sx = n == 0 ? x : random.nextInt(Math.max(site.minX(), x - 3), Math.min(site.maxX(), x + 3) + 1);
                    sz = n == 0 ? z : random.nextInt(Math.max(site.minZ(), z - 3), Math.min(site.maxZ(), z + 3) + 1);
                    if (!occupied.add((sx - x) * 7 + sz - z)) continue;
                } else {
                    sx = x + random.nextInt(7) - 3;
                    sz = z + random.nextInt(7) - 3;
                }
                Location spot=site==null?outdoorSpot(world,sx,sz):indoor.spot(world,sx,sz,site);
                boolean marine=spot==null && site==null && !walkersOnly && layout!=null && layout.estuary()
                        && layout.flooded(sx,sz)
                        && world.isChunkLoaded(sx>>4,sz>>4) && world.getBlockAt(sx,MarineHabitat.SPAWN_Y,sz).getType()==Material.WATER;
                if(marine) {
                    spot=new Location(world,sx+.5,MarineHabitat.SPAWN_Y,sz+.5);
                    if(!unclaimed(spot) || !world.getWorldBorder().isInside(spot)) continue;
                }
                if(spot==null||nearAnySurvivor(world,spot,Math.max(SpawnDistance.MINIMUM,plugin.settings().spawning().minDistance())))continue;
                if (underground && SpawnDistance.outside(spot.getX(), spot.getZ(), current.getX(), current.getZ(),
                        plugin.settings().spawning().maxDistance())) continue;
                var chosen=spot;
                if(world.getPlayers().stream().noneMatch(p->!SpawnDistance.outside(chosen.getX(),chosen.getZ(),p.getX(),p.getZ(),SpawnDistance.MAXIMUM)))continue;
                boolean boosted = eclipse && plugin.threat().eclipseAt(spot);
                if (group.members.size() >= encounterSlots(count, regular, boosted)) continue;
                String id=walkersOnly?ApocalypseConfig.WALKER:pickArchetype(mix, boosted);if(id==null)continue;
                if(walkersOnly&&!allowed(id,plugin.mobs().countByArchetype()))continue;
                LivingEntity entity=null;
                if(marine) {
                    if(!"walker".equals(id) || random.nextInt(4)!=0) continue;
                    MarineHabitat habitat = MarineHabitat.pick(sx, sz, random.nextInt(12) == 0,
                            (bx, bz, depth) -> marineColumn(world, bx, bz, depth));
                    if (habitat == null) continue;
                    entity = (habitat == MarineHabitat.DEEP ? EstuarySpecies.ABYSS : EstuarySpecies.SILT).spawn(plugin, id, spot);
                    if(entity==null) continue;
                } else if(site==null && !walkersOnly) {
                    var species=layout!=null && layout.estuary() && "walker".equals(id)
                            ? EstuarySpecies.land(spot,random.nextInt(100)):null;
                    entity=species==null?outdoorAnimal(spot,id):species.spawn(plugin,id,spot);
                }
                if (entity == null && !FaunaService.isAnimalKind(id)) {
                    Appearance look = pickAppearance(plugin.settings().archetype(id), sector);
                    boolean frostbite = plugin.mobs().frostbiteAvailable()
                            && frostbiteCandidate(encounter, site == null, id, plugin.cold().active())
                            && random.nextInt(8) == 0;
                    entity = frostbite ? plugin.mobs().spawnFrostbite(look, spot) : plugin.mobs().spawn(id, look, spot);
                }
                if (entity != null) {
                    if (horde != null) {
                        entity.getPersistentDataContainer().set(plugin.keys().horde, PersistentDataType.STRING, horde);
                        if (group.members.isEmpty())
                            InfectedAudio.ROAR.play(current, entity.getEyeLocation(), Sound.ENTITY_ZOMBIE_AMBIENT, .9f, .5f);
                    }
                    entity.setRemoveWhenFarAway(false);
                    group.members.add(entity.getUniqueId());
                }
            }
            if(group.members.isEmpty())lease.close();else {groups.add(group);if(site!=null)indoor.prepared(site);}
        });
        if(!accepted){reserved-=count;return 0;}return count;
    }

    /** Every second. Distant mobs walk towards the original encounter, never a hidden player's live position. */
    public void approachTick(){
        for(Group g:new java.util.ArrayList<>(groups)){
            boolean expired=closed||!plugin.scenario().isEnabled()||System.currentTimeMillis()>g.until;
            g.members.removeIf(id->{
                Entity e=plugin.getServer().getEntity(id);
                if(!(e instanceof Mob mob)||!mob.isValid()||mob.isDead())return true;
                // Hand control to ordinary sight, hearing, or a decoy immediately. Never steer a chase.
                if (g.patrol && (mob.getTarget() != null || plugin.mobs().searchGoal(mob) != null
                        || plugin.throwables().stunned(mob) || mob.getWorld() != g.goal.getWorld()
                        || mob.getLocation().distanceSquared(g.goal) < 9)) return true;
                if(expired){mob.remove();plugin.mobs().forget(id);return true;}
                if (g.patrol) return false;
                for(Player p:mob.getWorld().getPlayers())if(!p.isDead()&&plugin.sessions().isSurvivor(p)
                        && (g.interior == null || !g.interior.underground() || g.interior.atLevel(p.getLocation().getBlockY()))
                        &&!SpawnDistance.outside(mob.getX(),mob.getZ(),p.getX(),p.getZ(),80)){
                    if(g.interior==null)plugin.mobs().send(mob,g.goal,30_000);
                    else indoor.mark(mob.getWorld(),g.interior,mob.getChunk());
                    return true;
                }
                return false;
            });
            if(g.members.isEmpty()){g.lease.close();groups.remove(g);continue;}
            if(g.interior!=null)continue; // Occupants wait inside; they never track a hidden survivor outside.
            Mob leader=(Mob)plugin.getServer().getEntity(g.members.iterator().next());
            // A slower escort must not hold the leased chunks behind runners at the front.
            if (g.patrol) {
                for (UUID id : g.members) {
                    if (plugin.getServer().getEntity(id) instanceof Mob next
                            && next.getLocation().distanceSquared(g.goal) < leader.getLocation().distanceSquared(g.goal))
                        leader = next;
                }
            }
            Location at=leader.getLocation();int cx=at.getBlockX()>>4,cz=at.getBlockZ()>>4;
            if((cx!=g.cx||cz!=g.cz)&&!g.moving&&!chunks.busy()){
                g.moving=true;
                if(!chunks.acquire(leader.getWorld(),cx,cz,next->{g.moving=false;if(next==null)return;if(!groups.contains(g)){next.close();return;}g.lease.close();g.lease=next;g.cx=cx;g.cz=cz;}))g.moving=false;
            }
            List<UUID> members=new java.util.ArrayList<>(g.members);
            for(int n=0;n<Math.min(6,members.size());n++){
                UUID id=members.get(Math.floorMod(g.cursor++,members.size()));
                if(!(plugin.getServer().getEntity(id) instanceof Mob mob))continue;
                if (g.patrol) {
                    SewerPatrols.advance(mob, g.goal, g.lease);
                    continue;
                }
                // Keep the group's existing chunk lease and route budget, even during a diversion.
                boolean distracted=plugin.mobs().distracted(mob);
                if(distracted&&mob.getPathfinder().hasPath())continue;
                Location goal=distracted?plugin.mobs().searchGoal(mob):g.goal;
                if(goal==null)continue;
                Location here=mob.getLocation();double dx=goal.getX()-here.getX(),dz=goal.getZ()-here.getZ(),d=Math.hypot(dx,dz);
                if(d<4)continue;
                double base=Math.atan2(dz,dx);
                for(int attempt=0;attempt<3;attempt++){
                    double angle=base+(attempt==0?0:(attempt==1?.7:-.7));
                    int wx=(int)Math.floor(here.getX()+Math.cos(angle)*Math.min(14,d)),wz=(int)Math.floor(here.getZ()+Math.sin(angle)*Math.min(14,d));
                    if(!g.lease.contains(wx>>4,wz>>4))continue;
                    Location waypoint=outdoorSpot(mob.getWorld(),wx,wz);
                    if(waypoint!=null&&mob.getPathfinder().moveTo(waypoint,1.0))break;
                }
            }
        }
    }

    private Location nearby(World world, Location center) {
        for (int attempt = 0; attempt < 4; attempt++) {
            int x = center.getBlockX() + random.nextInt(7) - 3, z = center.getBlockZ() + random.nextInt(7) - 3;
            Location spot = outdoorSpot(world,x,z);
            if (spot != null) return spot;
        }
        return null;
    }

    /** Common gate for ordinary spawns, animals, howler reinforcements and every member of a horde. */
    public Location outdoorSpot(World world, int x, int z) {
        if (!world.isChunkLoaded(x >> 4,z >> 4)) return null;
        CityLayout layout = layout(world);
        if (layout != null && !layout.openGround(x,z)) return null;
        int top = world.getHighestBlockYAt(x,z,HeightMap.WORLD_SURFACE);
        // Use the planned terrain, not the roof height, also for player-built homes in the countryside.
        int ground = layout == null ? top : layout.floorAt(x,z,layout.groundY(x,z));
        if (top > ground + 1) return null;
        Location spot = new Location(world,x+.5,ground+1,z+.5);
        if (!world.getWorldBorder().isInside(spot)) return null;
        Block feet = spot.getBlock();
        if (!feet.isPassable() || feet.isLiquid() || !feet.getRelative(BlockFace.UP).isPassable()
                || !feet.getRelative(BlockFace.DOWN).isSolid()) return null;
        return spot;
    }

    private String pickArchetype(Map<String, Double> mix, boolean eclipse) {
        Map<String, Integer> alive = plugin.mobs().countByArchetype();
        double boost = plugin.threat().specialBoost();
        double total = 0;
        for (Map.Entry<String, Double> entry : mix.entrySet()) if (allowed(entry.getKey(), alive)) total += weight(entry, boost, eclipse);
        if (total <= 0) return null;
        double roll = random.nextDouble() * total;
        for (Map.Entry<String, Double> entry : mix.entrySet()) {
            if (!allowed(entry.getKey(), alive)) continue;
            roll -= weight(entry, boost, eclipse);
            if (roll < 0) return entry.getKey();
        }
        return null;
    }

    /** Special infected become more common as the threat rises. */
    private double weight(Map.Entry<String, Double> entry, double boost, boolean eclipse) {
        String kind = entry.getKey();
        double weight = entry.getValue() * (ApocalypseConfig.WALKER.equals(kind) ? 1 : boost);
        return eclipseWeight(kind, weight, eclipse) * plugin.settings().archetype(kind).ability("spawn-weight", 1);
    }

    static double eclipseWeight(String kind, double weight, boolean eclipse) {
        return eclipse && ("stalker".equals(kind) || "smiler".equals(kind)) ? weight * 5 : weight;
    }

    private boolean allowed(String archetypeId, Map<String, Integer> alive) {
        return allowed(archetypeId, alive, plugin.threat().level());
    }

    private boolean allowed(String archetypeId, Map<String, Integer> alive, double threat) {
        if (ApocalypseConfig.RESONANT.equals(archetypeId) || NemesisService.NEMESIS.equals(archetypeId)) return false; // only the wave director can start a hunt
        ApocalypseConfig.Archetype archetype = plugin.settings().archetype(archetypeId);
        if (archetype == null || archetype.ability("spawn-weight",1) <= 0 || archetype.minThreat() > threat) return false;
        if (archetype.maxAlive() == 0) return true;
        int loaded = alive.getOrDefault(archetypeId, 0);
        return ApocalypseConfig.WALKER.equals(archetypeId)
                ? slots().extraWalkerFits(archetype.maxAlive(), loaded) : loaded < archetype.maxAlive();
    }

    private Appearance pickAppearance(ApocalypseConfig.Archetype archetype, Sector sector) {
        List<String> ids = archetype.appearances();
        double total = 0;
        for (String id : ids) total += Wardrobe.affinity(Appearance.byId(id), sector);
        double roll = random.nextDouble() * total;
        for (String id : ids) {
            Appearance appearance = Appearance.byId(id);
            roll -= Wardrobe.affinity(appearance, sector);
            if (roll < 0) return appearance;
        }
        return Appearance.byId(ids.getFirst());
    }

    private Location findSpot(World world, Player player, double minDistance, double maxDistance) {
        Location origin = player.getLocation();
        double facing = Math.toRadians(origin.getYaw() + 90);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            double angle = attempt < ATTEMPTS / 2 ? facing + Math.PI + (random.nextDouble() - 0.5) * Math.PI / 1.5
                    : random.nextDouble() * Math.PI * 2;
            double distance = minDistance + random.nextDouble() * (maxDistance - minDistance);
            int x = (int) Math.floor(origin.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(origin.getZ() + Math.sin(angle) * distance);
            Location spot = outdoorSpot(world,x,z);
            if (spot == null) continue;
            if (nearAnySurvivor(world, spot, minDistance)) continue;
            return spot;
        }
        return null;
    }

    private boolean nearAnySurvivor(World world, Location spot, double distance) {
        double squared = distance * distance;
        for (Player player : world.getPlayers()) {
            if (!SpawnDistance.outside(spot.getX(),spot.getZ(),player.getX(),player.getZ(),distance)) return true;
        }
        return false;
    }

    private void despawnFar(World world, int distance) {
        double squared = (double) distance * distance;
        for (UUID id : plugin.mobs().trackedIds()) {
            Entity entity = plugin.getServer().getEntity(id);
            if (!(entity instanceof Mob mob) || !(mob instanceof Zombie || plugin.fauna().spawnedByDirector(mob))
                    || !mob.getWorld().equals(world) || plugin.nemesis().isBoss(mob) || plugin.resonant().isHunter(mob) || plugin.threat().marching(mob)
                    || plugin.bags().isCarrier(mob)) continue;
            boolean near = false;
            for (Player player : world.getPlayers()) {
                double dx=mob.getX()-player.getX(),dz=mob.getZ()-player.getZ();
                if (dx*dx+dz*dz<=squared) {
                    near = true;
                    break;
                }
            }
            if (!near) {
                mob.remove();
                plugin.mobs().forget(id);
            }
        }
    }
}
