package org.duckcatmine.apocalypse.commands;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import org.duckcatmine.apocalypse.economy.PowerGrid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Zombie;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.items.ItemRegistry;

/** Native bolts and two simultaneous laser lanes, scheduled across ticks on an empty test server. */
final class TurretSelfTest {
    private static boolean running;
    private TurretSelfTest() {}
    static String start(DuckCatApocalypse plugin) {
        World world = plugin.scenario().world();
        if (running || world == null || !plugin.scenario().isEnabled() || !world.getPlayers().isEmpty())
            throw new IllegalArgumentException("Ouvre Ground Zero et fais sortir ses joueurs avant le test de tourelle.");
        Trial trial = new Trial(plugin, world);
        running = true;
        trial.step(trial::setup);
        return trial.id;
    }
    private static final class Trial {
        final DuckCatApocalypse plugin;
        final World world;
        final String id = UUID.randomUUID().toString();
        final UUID owner = UUID.randomUUID();
        final List<Block> blocks = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        final List<String> details = new ArrayList<>();
        final List<Block> wall = new ArrayList<>();
        final List<org.bukkit.Chunk> tickets = new ArrayList<>();
        final List<org.bukkit.Chunk> forced = new ArrayList<>();
        Block base;
        final List<Lane> lanes = new ArrayList<>();
        int frames;
        Zombie near, far;
        Cow friend;
        double hp, farHp, friendHp, pausedHp;
        int before, waits;
        final java.util.Set<Long> cut = new java.util.HashSet<>();
        boolean ended;
        void cutPower(Block block) {
            var power = plugin.fixtures().power();
            long circuit = PowerGrid.district(block.getX(), block.getZ());
            if (cut.contains(circuit)) return;
            require(!power.isOff(block.getX(), block.getZ(), System.currentTimeMillis()), "Quartier déjà en panne");
            power.cut(circuit, System.currentTimeMillis() + 60_000);
            cut.add(circuit);
        }
        void restorePower() {
            cut.forEach(plugin.fixtures().power()::restore);
            cut.clear();
        }
        void cycle(Zombie target, Runnable resume) {
            if (!plugin.settings().economy().enabled() || !plugin.settings().economy().outages()) {
                resume.run();
                return;
            }
            double initial = target.getHealth();
            cutPower(base);
            later(() -> {
                require(target.getHealth() == initial, "Tir sans courant");
                restorePower();
                resume.run();
            }, 12L);
        }
        Trial(DuckCatApocalypse plugin, World world) { this.plugin = plugin; this.world = world; }
        void step(Runnable run) {
            if (ended) return;
            try {
                if (!world.getPlayers().isEmpty()) throw new IllegalStateException("Test interrompu : un joueur vient d'entrer.");
                run.run();
            } catch (Exception e) { finish(false, e.getMessage()); }
        }
        void later(Runnable run, long ticks) { plugin.getServer().getScheduler().runTaskLater(plugin, () -> step(run), ticks); }
        void setup() {
            int x = plugin.settings().refuge().centerX() + plugin.settings().refuge().radius() + 120;
            int z = plugin.settings().refuge().centerZ() + plugin.settings().refuge().radius() + 120;
            int y = Math.min(world.getMaxHeight() - 12, world.getHighestBlockYAt(x,z) + 180);
            // Verify the complete arena before changing a single block.
            for (int dx=-2;dx<=2;dx++) for (int dz=-1;dz<=21;dz++) for (int dy=-1;dy<=3;dy++)
                if (!world.getBlockAt(x+dx,y+dy,z+dz).getType().isAir()) throw new IllegalStateException("Zone de test occupée.");
            for (int cx=((x-2)>>4)-1;cx<=((x+2)>>4)+1;cx++) for (int cz=((z-1)>>4)-1;cz<=((z+21)>>4)+1;cz++) {
                var chunk=world.getChunkAt(cx,cz); chunk.addPluginChunkTicket(plugin); tickets.add(chunk);
                // Plugin tickets keep data resident; vanilla forced chunks also activate entity simulation with no players.
                if (!chunk.isForceLoaded()) { chunk.setForceLoaded(true); forced.add(chunk); }
            }
            for (int dx=-2;dx<=2;dx++) for (int dz=-1;dz<=21;dz++) put(world.getBlockAt(x+dx,y-1,z+dz),Material.SMOOTH_STONE);
            base=world.getBlockAt(x,y,z); put(base,Material.DISPENSER);
            for (int dx=-1;dx<=1;dx++) for (int dy=0;dy<=2;dy++) { Block b=world.getBlockAt(x+dx,y+dy,z+3); put(b,Material.BRICKS); wall.add(b); }
            near=infected(new Location(world,x+.5,y,z+5.5)); far=infected(new Location(world,x+.5,y,z+10.5));
            friend=world.spawn(new Location(world,x+2.2,y,z+5.5),Cow.class,e -> { e.setAI(false); e.setGravity(false); e.setSilent(true); e.setPersistent(false); }); entities.add(friend);
            hp=near.getHealth(); farHp=far.getHealth(); friendHp=friend.getHealth(); before=plugin.turrets().count();
            plugin.placed().put(base,new PlacedBlocks.Placed(ItemRegistry.AUTO_TURRET,owner,0));
            later(this::awaitSimulation,5L);
        }
        void awaitSimulation() {
            if (!near.isTicking() || !far.isTicking()) {
                if (waits++ >= 80) throw new IllegalStateException("Simulation des entités indisponible : forced="+base.getChunk().isForceLoaded()+" level="+base.getChunk().getLoadLevel()+" tickets="+tickets.size());
                later(this::awaitSimulation,5L); return;
            }
            details.add("Simulation native active : "+base.getChunk().getLoadLevel());
            later(this::blocked,35L);
        }
        Zombie infected(Location at) {
            // The director deliberately despawns registered infected far from players. These isolated fixtures
            // carry the same enemy identity without entering the director's population registry.
            Zombie z=world.spawn(at,Zombie.class,e -> {
                e.getPersistentDataContainer().set(plugin.keys().archetype,org.bukkit.persistence.PersistentDataType.STRING,"walker");
                e.setShouldBurnInDay(false); e.setAI(false); e.setGravity(false); e.setSilent(true); e.setRemoveWhenFarAway(false); e.setPersistent(false);
            });
            entities.add(z); return z;
        }
        void put(Block block, Material material) { block.setType(material,false); blocks.add(block); }
        void blocked() {
            require(near.isValid(),"La cible de test a disparu avant le contrôle du mur.");
            require(near.getHealth()==hp,"La tourelle tire à travers le mur : " + hp + " -> " + near.getHealth());
            require(plugin.turrets().count()==before+1 && plugin.turrets().hasVisual(base),"Tourelle non indexée ou modèle absent.");
            details.add("Mur : aucun dégât derrière l'obstacle.");
            for (Block b:wall) b.setType(Material.AIR,false);
            cycle(near, () -> later(this::fired,40L));
        }
        void fired() {
            require(near.isValid(),"Cible proche disparue avant le contrôle du tir.");
            require(near.getHealth()<hp,"Aucun tir automatique réel : hp="+near.getHealth()+" "+plugin.turrets().diagnostics(base));
            require(far.isValid() && far.getHealth()==farHp,"Un infecté à 10 blocs a été blessé.");
            require(friend.isValid() && friend.getHealth()==friendHp,"Animal non infecté blessé.");
            details.add("Vrais carreaux : infecté proche touché ; cible à 10 blocs et animal sain épargnés.");
            friend.teleport(base.getLocation().add(.5,0,2.5));
            later(() -> { pausedHp=near.getHealth(); later(this::intercepted,45L); },10L);
        }
        void intercepted() {
            require(friend.isValid() && friend.getHealth()==friendHp,"Carreau intercepté : animal sain blessé.");
            require(near.isValid() && near.getHealth()==pausedHp,"Le carreau traverse l'animal qui l'intercepte.");
            details.add("Un animal sain intercepte les carreaux sans subir de dégât.");
            plugin.placed().put(base,new PlacedBlocks.Placed(ItemRegistry.AUTO_TURRET,owner,1));
            friend.teleport(base.getLocation().add(2.2,0,5.5));
            cycle(near, () -> later(() -> { pausedHp=near.getHealth(); later(this::paused,35L); },10L));
        }
        void paused() {
            require(near.isValid() && near.getHealth()==pausedHp,"La pause n'arrête pas les tirs.");
            plugin.turrets().untrack(base);
            require(plugin.turrets().count()==before,"Ancienne représentation non retirée.");
            plugin.placed().resumeLoaded();
            require(plugin.turrets().count()==before+1 && plugin.placed().get(base).data()==1,"Reprise du marqueur persistant incorrecte.");
            later(() -> {
                require(plugin.turrets().hasVisual(base),"Modèle non reconstruit après réindexation.");
                details.add("Pause conservée après réindexation ; retrait et reconstruction sans doublon.");
                plugin.placed().remove(base);
                near.remove();
                far.remove();
                directFire("sentry_bullet", Material.RAW_IRON_BLOCK);
            },5L);
        }

        void directFire(String id, Material metal) {
            var target = infected(base.getLocation().add(.5, 0, 5.5));
            double start = target.getHealth();
            base.setType(metal, false);
            plugin.placed().put(base, new PlacedBlocks.Placed(id, owner, 0));
            cycle(target, () -> later(() -> {
                require(plugin.turrets().hasVisual(base) && target.getHealth() < start,
                        id + " · tir ou modèle absent");
                require(friend.getHealth() == friendHp, id + " · animal sain touché");
                details.add(id + " · modèle, tir et animal sain contrôlés.");
                plugin.placed().remove(base);
                target.remove();
                if (id.equals("sentry_bullet")) directFire("laser_red", Material.WAXED_COPPER_BLOCK);
                else rocket();
            }, 8L));
        }

        void rocket() {
            var impact = infected(base.getLocation().add(.5, 0, 5.5));
            var exposed = infected(base.getLocation().add(-1.2, 0, 5.5));
            var sheltered = infected(base.getLocation().add(.5, 0, 7.5));
            double start = impact.getHealth(), open = exposed.getHealth(), hidden = sheltered.getHealth();
            var cover = base.getRelative(0, 0, 6);
            for (int dy = 0; dy <= 2; dy++) put(cover.getRelative(0, dy, 0), Material.BRICKS);
            base.setType(Material.NETHERITE_BLOCK, false);
            plugin.placed().put(base, new PlacedBlocks.Placed("sentry_rocket", owner, 0));
            cycle(impact, () -> later(() -> {
                require(plugin.turrets().hasVisual(base) && impact.getHealth() < start && exposed.getHealth() < open,
                        "Orage · modèle, impact ou souffle absent");
                require(sheltered.getHealth() == hidden && friend.getHealth() == friendHp,
                        "Orage · mur traversé ou animal sain touché");
                for (int dy = 0; dy <= 2; dy++) {
                    var brick = cover.getRelative(0, dy, 0);
                    require(brick.getType() == Material.BRICKS, "Orage · mur endommagé");
                    brick.setType(Material.AIR, false);
                }
                details.add("Orage · impact et souffle, animal sain, mur et infecté abrité épargnés.");
                plugin.placed().remove(base);
                for (var mob : List.of(impact, exposed, sheltered)) mob.remove();
                laserLanes();
            }, 8L));
        }

        void laserLanes() {
            far = infected(base.getLocation().add(.5, 0, 21.5));
            farHp = far.getHealth();
            for (Block b : wall) b.setType(Material.BRICKS, false);
            lanes.add(new Lane(-1, ItemRegistry.LASER_TURRET, Material.IRON_BLOCK, 30, 40));
            lanes.add(new Lane(1, ItemRegistry.LASER_TURRET_GOLD, Material.GOLD_BLOCK, 20, 20));
            checkBlastLists();
            later(() -> {
                for (Lane lane : lanes) require(lane.boss.getHealth() == lane.start && plugin.turrets().hasVisual(lane.block),
                        lane.id + " · mur traversé ou canon absent");
                for (Block b : wall) b.setType(Material.AIR, false);
                if (plugin.settings().economy().enabled() && plugin.settings().economy().outages()) {
                    for (Lane lane : lanes) cutPower(lane.block);
                    later(() -> {
                        for (Lane lane : lanes) require(lane.boss.getHealth() == lane.start, "Tir laser sans courant");
                        restorePower();
                        details.add("Coupure et reprise des cinq tours et de la mini-arbalète, pause manuelle conservée.");
                        later(this::lasers, 1);
                    }, 12L);
                } else later(this::lasers, 1);
            }, 45);
        }

        void checkBlastLists() {
            var metals = List.of(wall.get(0), wall.get(1));
            metals.get(0).setType(Material.IRON_BLOCK, false);
            metals.get(1).setType(Material.GOLD_BLOCK, false);
            var targets = List.of(lanes.get(0).block, metals.get(0), lanes.get(1).block, metals.get(1));
            var entity = new EntityExplodeEvent(far, far.getLocation(), new ArrayList<>(targets), 1f, ExplosionResult.DESTROY);
            var block = new BlockExplodeEvent(base, base.getState(), new ArrayList<>(targets), 1f, ExplosionResult.DESTROY);
            plugin.placed().protectLaserBases(entity);
            plugin.placed().protectLaserBases(block);
            require(entity.blockList().equals(metals) && block.blockList().equals(metals),
                    "Protection des socles laser ou des blocs de métal ordinaires incorrecte.");
            details.add("Explosions de bloc et d’entité · seuls les deux socles laser sont protégés.");
        }

        /** Each boss is exactly 20 blocks from its cannon and just beyond the other cannon's range. */
        final class Lane {
            final String id;
            final int expected, ticks;
            final Block block;
            final Mob boss;
            final double start;
            double previous;
            int hits, last;

            Lane(int side, String id, Material material, int expected, int ticks) {
                this.id = id;
                this.expected = expected;
                this.ticks = ticks;
                block = base.getRelative(side, 0, 0);
                put(block, material);
                require(plugin.turrets().placementProblem(block, id) == null, "Socle plat refusé");
                boss = plugin.nemesis().trial(block.getLocation().add(.5, 0, 20.5));
                require(boss != null, "Némésis indisponible");
                entities.add(boss);
                plugin.mobs().forget(boss.getUniqueId());
                boss.setAI(false);
                boss.setGravity(false);
                boss.setSilent(true);
                previous = start = boss.getHealth();
                plugin.placed().put(block, new PlacedBlocks.Placed(id, owner, 0));
            }

            boolean done() {
                if (previous == 0) return true;
                double health = boss.getHealth();
                if (health == previous) return false;
                require(hits == 0 || frames - last == ticks, id + " · cadence " + (frames - last));
                last = frames;
                hits++;
                require(Math.abs(health - start * (expected - hits) / expected) < .02, id + " · PV après tir " + hits + " = " + health);
                previous = health;
                if (health > 0) return false;
                require(boss.isDead() && hits == expected, id + " · défaite en " + hits + " tirs");
                details.add(id + " · Némésis à 20 blocs, " + hits + " tirs espacés de " + ticks + " ticks.");
                return true;
            }
        }

        void lasers() {
            require(++frames < 1250, "Les canons n’ont pas terminé leur séquence");
            require(far.isValid() && far.getHealth() == farHp && friend.isValid() && friend.getHealth() == friendHp,
                    "Animal sain ou infecté hors portée touché");
            boolean complete = true;
            for (Lane lane : lanes) complete &= lane.done();
            if (complete) finish(true, "Mini-arbalète et cinq tourelles vérifiées.");
            else later(this::lasers, 1);
        }
        static void require(boolean value,String message) { if(!value) throw new IllegalStateException(message); }
        void finish(boolean ok,String message) {
            if (ended) return;
            ended=true;
            restorePower();
            if (base!=null) plugin.placed().remove(base);
            for (Lane lane : lanes) plugin.placed().remove(lane.block);
            for (Entity e:entities) { e.remove(); plugin.mobs().forget(e.getUniqueId()); }
            for (Block b:blocks) b.setType(Material.AIR,false);
            for (var chunk:forced) chunk.setForceLoaded(false);
            for (var chunk:tickets) chunk.removePluginChunkTicket(plugin);
            running=false;
            details.add(message == null ? "Erreur sans détail" : message);
            try {
                var file=plugin.getDataFolder().toPath().resolve("turret-selftest.json");
                var temp=file.resolveSibling("turret-selftest.json.tmp");
                Files.writeString(temp,new Gson().toJson(Map.of("id",id,"ok",ok,"details",details,"at",System.currentTimeMillis())));
                Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);
            } catch(Exception e) { plugin.getLogger().severe("Résultat du test de tourelle non écrit : "+e.getMessage()); }
            plugin.getLogger().info((ok?"OK":"ÉCHEC")+" tourelles : "+details);
        }
    }
}
