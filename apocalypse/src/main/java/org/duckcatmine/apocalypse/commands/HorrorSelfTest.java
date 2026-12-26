package org.duckcatmine.apocalypse.commands;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.block.Block;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.fauna.DogTrail;
import org.duckcatmine.apocalypse.fauna.FaunaService;
import org.duckcatmine.apocalypse.mobs.*;
import org.duckcatmine.apocalypse.perception.HuntMemory;

/** Native projectile, jump, optional-rig and chunk ownership integration check; never runs around players. */
final class HorrorSelfTest {
    private static boolean running;
    static String start(DuckCatApocalypse plugin){
        World world=plugin.scenario().world();
        if(running||world==null||!plugin.scenario().isEnabled()||!world.getPlayers().isEmpty())throw new IllegalArgumentException("Fais sortir les joueurs de Ground Zero avant le test du bestiaire.");
        Trial t=new Trial(plugin,world);running=true;t.step(t::setup);return t.id;
    }
    private static final class Trial{
        final DuckCatApocalypse p;final World w;final String id=UUID.randomUUID().toString();
        final List<Entity> entities=new ArrayList<>();final List<Block> blocks=new ArrayList<>(),wall=new ArrayList<>();
        final List<Chunk> forced=new ArrayList<>(),tickets=new ArrayList<>();final List<String> details=new ArrayList<>();
        final ApproachChunks leases;ApproachChunks.Lease first,second;
        Mob nemesis; Location nemesisStart, decoy; NemesisService tracker;
        Wolf scout;
        final List<Zombie> reinforcements = new ArrayList<>();
        Location cache;
        final HuntMemory<Location> hunt = new HuntMemory<>();
        Zombie doorRunner;
        Zombie spitter,jumper,crawler,approaching,walker,runner;Location approachStart,packOrigin;Cow target;int y,frames,waits;double peak;boolean ended;Chunk manual;
        Trial(DuckCatApocalypse p,World w){this.p=p;this.w=w;leases=p.director().approachLeases();}
        void step(Runnable r){if(ended)return;try{if(!w.getPlayers().isEmpty())throw new IllegalStateException("Un joueur est entré : test arrêté.");r.run();}catch(Exception e){finish(false,e.toString());}}
        void later(Runnable r,long ticks){p.getServer().getScheduler().runTaskLater(p,()->step(r),ticks);}
        void setup(){
            int x=400,z=400;y=Math.min(w.getMaxHeight()-12,260);
            for(int dx=-12;dx<=12;dx++)for(int dz=-6;dz<=16;dz++)for(int dy=-1;dy<=6;dy++)if(!w.getBlockAt(x+dx,y+dy,z+dz).getType().isAir())throw new IllegalStateException("Arène occupée");
            for(int cx=((x-12)>>4)-1;cx<=((x+12)>>4)+1;cx++)for(int cz=((z-6)>>4)-1;cz<=((z+16)>>4)+1;cz++){
                Chunk c=w.getChunkAt(cx,cz);if(c.addPluginChunkTicket(p))tickets.add(c);if(!c.isForceLoaded()){c.setForceLoaded(true);forced.add(c);}
            }
            for(int dx=-12;dx<=12;dx++)for(int dz=-6;dz<=16;dz++)put(w.getBlockAt(x+dx,y-1,z+dz),Material.SMOOTH_STONE);
            spitter=fixture("spitter",new Location(w,x+.5,y,z+.5));spitter.setAI(false);spitter.setGravity(false);
            jumper=fixture("jumper",new Location(w,x-7.5,y,z+.5));
            // NoAI disables native travel/physics in 26.3. Remove goals while keeping the real motion engine active.
            Bukkit.getMobGoals().removeAllGoals(jumper);
            target=w.spawn(new Location(w,x+.5,y,z+9.5),Cow.class,e->{e.setAI(false);e.setGravity(false);e.setSilent(true);e.setPersistent(false);});entities.add(target);
            for(int dx=-1;dx<=1;dx++)for(int dy=0;dy<=3;dy++){Block b=w.getBlockAt(x+dx,y+dy,z+4);put(b,Material.BRICKS);wall.add(b);}
            later(this::simulation,5);
        }
        Zombie fixture(String kind,Location at){
            Zombie mob=p.mobs().spawn(kind,Appearance.CITIZEN,at);if(mob==null)throw new IllegalStateException("Archétype absent : "+kind);
            p.mobs().forget(mob.getUniqueId());mob.setSilent(true);entities.add(mob);return mob;
        }
        void simulation(){
            if(!spitter.isTicking()||!jumper.isTicking()){if(waits++>60)throw new IllegalStateException("Simulation native inactive");later(this::simulation,5);return;}
            if(p.horror().spit(spitter,target,4))throw new IllegalStateException("Crachat à travers le mur");
            details.add("Acide : ligne de vue obstruée refusée.");wall.forEach(b->b.setType(Material.AIR,false));
            if(!p.horror().spit(spitter,target,4))throw new IllegalStateException("Crachat refusé sans mur");
            if (p.siege().enabled()) {
                // A one-wide passage with a solid lintel. The runner must cross under its own power.
                for (int x = 407; x <= 412; x++) for (int h = 0; h <= 2; h++) {
                    Block block = w.getBlockAt(x, y + h, 403);
                    wall.add(block);
                    if (x == 410 && h < 2) blocks.add(block);
                    else put(block, Material.BRICKS);
                }
                doorRunner = p.mobs().trialPedestrian("runner", new Location(w, 410.5, y, 402.5));
                entities.add(doorRunner);
                Bukkit.getMobGoals().removeAllGoals(doorRunner);
                try { later(p.mobs().trialDoorPassage(doorRunner), 5); }
                finally { p.mobs().forget(doorRunner.getUniqueId()); }
            }
            later(this::acid,30);
        }
        void acid(){
            if (doorRunner != null) {
                if (!doorRunner.isTicking() || doorRunner.getZ() < 404.4 || Math.abs(doorRunner.getX() - 410.5) > .5)
                    throw new IllegalStateException("Sprinteur bloqué au seuil " + doorRunner.getLocation());
                details.add("Le sprinteur ouvre la porte et franchit le seuil de deux blocs sans téléportation.");
                doorRunner.remove();
                wall.forEach(b -> b.setType(Material.AIR, false));
            }
            if(p.horror().poolCount()<1||target.getHealth()!=target.getMaxHealth())throw new IllegalStateException("Projectile natif ou protection de la faune invalide");
            if(blocks.stream().filter(b->b.getY()==y-1).anyMatch(b->b.getType()!=Material.SMOOTH_STONE))throw new IllegalStateException("Acide a altéré le sol");
            details.add("Vrai crachat : impact puis flaque, animal sain et terrain intacts.");
            p.horror().jump(jumper,jumper.getLocation().add(0,0,10));peak=jumper.getY();frames=0;later(this::jump,1);
        }
        void jump(){
            peak=Math.max(peak,jumper.getY());if(++frames<40){later(this::jump,1);return;}
            if(peak-y<3.05||peak-y>5)throw new IllegalStateException("Saut natif trop bas/haut : "+(peak-y));
            details.add("Bondisseur : saut physique de "+String.format(Locale.ROOT,"%.2f",peak-y)+" blocs, sans téléportation.");
            crawler=fixture("crawler",new Location(w,405,y,400));crawler.setAI(false);crawler.setGravity(false);
            // Ground navigation requires a native physics tick before the first path can be computed.
            packOrigin = new Location(w,400.5,y,405.5);
            walker = fixture("walker", packOrigin.clone().add(-3,0,0));
            runner = fixture("runner", packOrigin.clone().add(6,0,0));
            Bukkit.getMobGoals().removeAllGoals(walker);
            Bukkit.getMobGoals().removeAllGoals(runner);
            scout = w.spawn(new Location(w, 410.5, y, 397.5), Wolf.class, dog -> {
                dog.setAdult();
                dog.setPersistent(false);
            });
            entities.add(scout);
            Bukkit.getMobGoals().removeAllGoals(scout);
            for (String kind : List.of("runner", "spitter", "breaker")) {
                Zombie mob = fixture(kind, new Location(w, 391.5 + 6 * reinforcements.size(), y, 395.5));
                Bukkit.getMobGoals().removeAllGoals(mob);
                reinforcements.add(mob);
            }
            later(this::crawlerAndRigs,3);
        }
        void crawlerAndRigs(){
            if(crawler.getHeight()>=1)throw new IllegalStateException("Rampant trop haut : "+crawler.getHeight()+" scale="+crawler.getAttribute(org.bukkit.attribute.Attribute.SCALE).getValue());
            details.add("Rampant : collision native sous un bloc ("+String.format(Locale.ROOT,"%.2f",crawler.getHeight())+").");
            if(p.settings().archetype("breaker").siegePower()!=28)throw new IllegalStateException("Force de siège du briseur incorrecte pour la configuration de test");
            for(String kind:HorrorModels.KINDS){Zombie mob=fixture(kind,new Location(w,408,y,400));mob.setAI(false);mob.setGravity(false);p.horrorModels().verifyRig(mob,kind);}
            details.add(HorrorModels.KINDS.size()+" rigs : six articulations, quatre orientations, apparence native restaurée et équipement conservé.");
            details.add("Bruit : le Cracheur immobile ignore un son lointain puis tourne la tête vers la source à portée.");
            // Test exactly six blocks from the runner after its first physics ticks, even if it settled off-centre.
            Location call = runner.getLocation().subtract(6, 0, 0);
            call.setYaw(0);
            call.setPitch(0);
            if (call.distanceSquared(packOrigin) > .25) throw new IllegalStateException("Sprinteur déplacé avant le test de meute");
            // The synchronous SelfTest checks the initial memory. Native navigation needs a physics tick.
            for (Zombie mob : reinforcements) {
                if (!mob.getPathfinder().moveTo(packOrigin, 1) || !mob.getPathfinder().hasPath())
                    throw new IllegalStateException("Approche de balise impossible pour " + p.mobs().archetypeOf(mob));
                mob.remove();
            }
            details.add("Extraction · trajets du Sprinteur, du Cracheur et du Briseur vers la balise après mise au sol.");
            details.add(p.mobs().verifyPack(call, walker, runner));
            liveTuning();indoorEncounter();
            cache = new Location(w, 404.5, y + .5, 397.5);
            put(cache.getBlock(), Material.BARREL);
            if (!DogTrail.advance(p, scout, cache) || !scout.getPathfinder().hasPath())
                throw new IllegalStateException("Trajet du chien vers le tonneau absent");
            nemesisStart = new Location(w, 391.5, y, 412.5);
            tracker = new NemesisService(p);
            nemesis = tracker.trial(nemesisStart);
            if (nemesis == null) throw new IllegalStateException("Némésis d’essai absent");
            // As for the other fixtures, the empty-world director must not despawn it between frames.
            p.mobs().forget(nemesis.getUniqueId());
            entities.add(nemesis);
            later(this::trail, 4);
        }
        void trail(){
            tracker.verifyTrail(nemesis, hunt, nemesisStart.clone().add(0,0,-12), false);
            later(this::redirect, 25);
        }
        void redirect(){
            if (!scout.isValid() || scout.getLocation().distanceSquared(cache) >= 5 * 5)
                throw new IllegalStateException("Le chien ne progresse pas vers le tonneau");
            scout.remove();
            details.add("Chien éclaireur en mouvement vers le tonneau par navigation native.");
            if (nemesis.getZ() >= nemesisStart.getZ() - 1) throw new IllegalStateException("Némésis ne suit pas le moteur");
            tracker.verifyTrail(nemesis, hunt, nemesis.getLocation().add(10,0,0), true);
            later(this::arrived, 25);
        }
        void arrived(){
            if (nemesis.getX() <= nemesisStart.getX() + 1) throw new IllegalStateException("Némésis ne bifurque pas vers l’alarme");
            details.add("Némésis suit le moteur, bifurque vers une alarme et ignore son propre cri. Aucune cible de siège.");
            decoy = nemesis.getLocation();
            decoy.setZ(415.5);
            tracker.verifyDecoy(nemesis, decoy);
            frames = 0;
            later(this::atDecoy, 5);
        }
        void atDecoy(){
            double distance = nemesis.getLocation().distance(decoy);
            if (distance > 2) {
                if (++frames >= 16) throw new IllegalStateException("Némésis n’atteint pas le leurre, distance restante " + distance);
                later(this::atDecoy, 5);
                return;
            }
            nemesis.remove();
            details.add("Némésis quitte l’alarme et rejoint le leurre par navigation native.");
            blackWolf();
        }

        /** The south edge of the existing flat arena is now free. No player or speed modifier is needed. */
        void blackWolf() {
            Location start = new Location(w, 390.5, y, 414.5, -90, 0);
            LivingEntity spawned = p.fauna().spawnInfected(start, FaunaService.BLACK_WOLF);
            if (spawned == null) throw new IllegalStateException("Loup noir infecté absent");
            entities.add(spawned);
            p.mobs().forget(spawned.getUniqueId()); // Exclude the fixture from empty-world despawning.
            if (!(spawned instanceof Wolf wolf) || !Wolf.Variant.BLACK.equals(wolf.getVariant())
                    || !FaunaService.BLACK_WOLF.equals(p.mobs().archetypeOf(wolf))
                    || wolf.isTamed() || p.dogs().isDog(wolf))
                throw new IllegalStateException("Pelage ou statut du loup noir infecté incorrect");
            Cow prey = w.spawn(start.clone().add(21, 0, 0), Cow.class, cow -> {
                cow.setAI(false);
                cow.setSilent(true);
                cow.setPersistent(false);
            });
            entities.add(prey);
            // Do not let a random stroll pick the wolf's first waypoint before the prey is assigned.
            wolf.setAware(false);
            later(() -> {
                wolf.setAware(true);
                wolf.setTarget(prey);
                waitForChase(wolf, prey, start.getX(), 0);
            }, 3);
        }

        void waitForChase(Wolf wolf, Cow prey, double origin, int ticks) {
            if (!wolf.isValid() || !prey.equals(wolf.getTarget()) || ticks >= 40)
                throw new IllegalStateException("Le loup noir ne poursuit pas sa cible");
            // Discard the pathfinding delay and first block of acceleration. Measure forward travel only.
            if (wolf.getX() - origin < 1) {
                later(() -> waitForChase(wolf, prey, origin, ticks + 1), 1);
                return;
            }
            double x = wolf.getX();
            int sampleTicks = 12;
            later(() -> {
                double speed = (wolf.getX() - x) * 20 / sampleTicks;
                // Six blocks per second leaves a margin above a standard, unboosted flat sprint.
                if (!wolf.isTicking() || !prey.equals(wolf.getTarget()) || speed <= 6)
                    throw new IllegalStateException("Poursuite du loup noir insuffisante : " + speed + " blocs/s");
                details.add(String.format(Locale.ROOT, "Loup noir infecté · poursuite native à %.2f blocs/s sur le plat, plus rapide que le sprint.", speed));
                wolf.remove();
                prey.remove();
                resonantChase(speed);
            }, sampleTicks);
        }

        /** Reuse the wolf's straight lane with no target or speed effects, then jump back across the arena. */
        void resonantChase(double wolfSpeed) {
            Location start = new Location(w, 390.5, y, 414.5, -90, 0);
            Zombie mob = p.mobs().trialPedestrian(ApocalypseConfig.RESONANT, start);
            if (mob == null) throw new IllegalStateException("Résonant absent");
            entities.add(mob);
            p.mobs().forget(mob.getUniqueId());
            Bukkit.getMobGoals().removeAllGoals(mob);
            later(() -> resonantRun(mob, wolfSpeed, start, 0), 3);
        }

        void resonantRun(Zombie mob, double wolfSpeed, Location origin, int ticks) {
            if (!mob.isTicking() || mob.getTarget() != null || !mob.isOnGround())
                throw new IllegalStateException("Course sans cible du Résonant interrompue");
            if (ticks < 12) {
                ResonantHunter.charge(mob, origin.clone().add(21, 0, 0), p.settings().archetype(FaunaService.BLACK_WOLF).speed());
                later(() -> resonantRun(mob, wolfSpeed, origin, ticks + 1), 1);
                return;
            }
            double speed = (mob.getX() - origin.getX()) * 20 / ticks;
            // The native wolf can lose part of its sample turning or accelerating. Check both the
            // calibrated straight-line speed and the actual race, so a slow wolf cannot mask a slow charge.
            double reference = p.settings().archetype(FaunaService.BLACK_WOLF).speed() * 19.2;
            double expectedRatio = 1.5;
            if (Math.abs(speed / reference - expectedRatio) > .01 || speed < .95 * expectedRatio * wolfSpeed)
                throw new IllegalStateException("Résonant à " + speed + " blocs/s contre " + wolfSpeed
                        + " pour le loup, allure de référence " + reference);
            for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy < 3; dy++)
                put(w.getBlockAt(mob.getLocation().getBlockX() + dx, y + dy, 413), Material.BRICKS);
            var memory = new HuntMemory<Location>();
            long now = p.clock().now();
            memory.investigate(mob.getLocation().add(0, 0, -12), now, 10_000, true);
            resonantJump(new ResonantHunter(p, memory, now), mob, speed, 0, 0);
        }

        void resonantJump(ResonantHunter hunter, Zombie mob, double speed, int ticks, double height) {
            double top = Math.max(height, mob.getY() - y);
            if (!mob.isTicking() || mob.getTarget() != null || ticks > 30 || top >= 4)
                throw new IllegalStateException("Franchissement du Résonant interrompu à " + top + " blocs, Z " + mob.getZ());
            if (top >= 3 && mob.isOnGround() && mob.getZ() < 412.5) {
                details.add(String.format(Locale.ROOT, "Résonant · %.2f blocs/s sans cible, mur franchi par un bond de %.2f blocs.", speed, top));
                for (int i = 0; i < 4; i++) {
                    Block step = w.getBlockAt(392 + i, y + i, 410);
                    put(step, Material.STONE_BRICK_STAIRS);
                    var stairs = (org.bukkit.block.data.type.Stairs) step.getBlockData();
                    stairs.setFacing(org.bukkit.block.BlockFace.EAST);
                    step.setBlockData(stairs, false);
                }
                for (int x = 396; x <= 398; x++) put(w.getBlockAt(x, y + 3, 410), Material.SMOOTH_STONE);
                mob.teleport(new Location(w, 389.5, y, 406.5));
                mob.setVelocity(new org.bukkit.util.Vector());
                var trail = new HuntMemory<Location>();
                long start = p.clock().now();
                trail.investigate(new Location(w, 398.5, y + 4, 410.5), start, 10_000, true);
                var listener = new ResonantHunter(p, trail, start);
                later(() -> stairs(listener, mob, 0), 3);
                return;
            }
            long now = p.clock().now();
            if (ticks % 5 == 0) hunter.tick(mob, now);
            hunter.motion(mob, now);
            later(() -> resonantJump(hunter, mob, speed, ticks + 1, top), 1);
        }

        void stairs(ResonantHunter hunter, Zombie mob, int ticks) {
            if (ticks > 120 || mob.getTarget() != null || !mob.isTicking())
                throw new IllegalStateException("Escalier du Résonant inaccessible " + mob.getLocation());
            if (mob.getY() >= y + 4 && mob.getX() >= 396 && mob.isOnGround()) {
                details.add("Résonant · quatre marches et palier franchis sans cible.");
                mob.getPathfinder().stopPathfinding();
                for (int x = 396; x <= 399; x++) for (int z = 400; z <= 406; z++)
                    for (int h = 0; h < 5; h++) put(w.getBlockAt(x, y + h, z), Material.BRICKS);
                mob.teleport(new Location(w, 393.5, y, 403.5));
                mob.setVelocity(new org.bukkit.util.Vector());
                var trail = new HuntMemory<Location>();
                long start = p.clock().now();
                trail.investigate(new Location(w, 403.5, y, 403.5), start, 10_000, true);
                var listener = new ResonantHunter(p, trail, start);
                later(() -> detour(listener, mob, 0, false), 3);
                return;
            }
            long now = p.clock().now();
            if (ticks % 5 == 0) hunter.tick(mob, now);
            hunter.motion(mob, now);
            later(() -> stairs(hunter, mob, ticks + 1), 1);
        }

        void detour(ResonantHunter hunter, Zombie mob, int ticks, boolean rounded) {
            if (ticks > 165 || mob.getTarget() != null || !mob.isTicking())
                throw new IllegalStateException("Détour interrompu " + mob.getLocation());
            boolean outside = rounded || mob.getZ() < 400 || mob.getZ() > 407;
            if (outside && mob.getX() >= 402 && Math.abs(mob.getZ() - 403.5) < 1.5) {
                for (int x = 396; x <= 399; x++) for (int z = 400; z <= 406; z++)
                    for (int h = 0; h < 5; h++)
                        if (w.getType(x, y + h, z) != Material.BRICKS)
                            throw new IllegalStateException("Façade endommagée pendant le détour");
                details.add("Résonant · bâtiment contourné sans casser la façade ni cibler de joueur.");
                mob.remove();
                // Reuse the four stairs with a two-block clearance at the top.
                put(w.getBlockAt(399, y + 3, 410), Material.SMOOTH_STONE);
                put(w.getBlockAt(396, y + 6, 410), Material.BRICKS);
                tracker = new NemesisService(p);
                nemesis = tracker.trial(new Location(w, 389.5, y, 406.5));
                if (nemesis == null) throw new IllegalStateException("Némésis absent au pied des marches");
                entities.add(nemesis);
                p.mobs().forget(nemesis.getUniqueId());
                var follow = tracker.trialStairs(nemesis, new Location(w, 399.5, y + 4, 410.5));
                later(() -> nemesisStairs(follow, 0), 3);
                return;
            }
            long now = p.clock().now();
            if (ticks % 5 == 0) hunter.tick(mob, now);
            hunter.motion(mob, now);
            later(() -> detour(hunter, mob, ticks + 1, outside), 1);
        }

        void nemesisStairs(Runnable follow, int ticks) {
            if (ticks > 160 || nemesis.getTarget() != null || !nemesis.isTicking())
                throw new IllegalStateException("Némésis bloqué dans l’escalier " + nemesis.getLocation());
            follow.run();
            if (nemesis.getY() >= y + 4 && nemesis.getX() >= 397.5 && nemesis.isOnGround()
                    && nemesis.getHeight() > 2.5 && w.getType(396, y + 6, 410) == Material.BRICKS) {
                details.add("Némésis · escalier franchi sous linteau bas, taille rétablie au palier.");
                nemesis.remove();
                firstLease();
                return;
            }
            later(() -> nemesisStairs(follow, ticks + 5), 5);
        }

        void firstLease() {
            // A pre-existing manual force flag must survive two overlapping leases.
            manual=w.getChunkAt(50,50);if(!manual.isForceLoaded()){manual.setForceLoaded(true);forced.add(manual);}
            waits=0;
            if(!leases.acquire(w,50,50,l->{first=l;if(l==null){finish(false,"Première location indisponible");return;}later(this::secondLease,5);}))throw new IllegalStateException("Budget de chunks indisponible");
        }
        void liveTuning(){
            var before=p.settings().archetype("walker");Zombie mob=p.mobs().spawnWalker(new Location(w,409,y,400));entities.add(mob);mob.setAI(false);mob.setGravity(false);mob.setHealth(mob.getHealth()/2);
            try{
                if(!p.tuning().set("mob-walker-health","40","autotest").isEmpty())throw new IllegalStateException("Réglage de vie refusé");
                if(Math.abs(mob.getHealth()-p.threat().health(40)/2)>.01)throw new IllegalStateException("La vie restante a été réinitialisée");
                if(!p.tuning().set("mob-walker-damage","7","autotest").isEmpty()||mob.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE).getBaseValue()!=7*p.threat().damageMultiplier())throw new IllegalStateException("Force non appliquée au zombie vivant");
                if(!p.tuning().set("mob-walker-speed","0.3","autotest").isEmpty()||Math.abs(mob.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getBaseValue()-.3)>.001)throw new IllegalStateException("Vitesse non appliquée au zombie vivant");
                details.add("Bestiaire à chaud : vie conservée à 50 %, force et vitesse appliquées à un vrai zombie déjà présent.");
            }finally{
                p.tuning().set("mob-walker-health",Double.toString(before.health()),"autotest");p.tuning().set("mob-walker-damage",Double.toString(before.damage()),"autotest");p.tuning().set("mob-walker-speed",Double.toString(before.speed()),"autotest");mob.remove();p.mobs().forget(mob.getUniqueId());
            }
        }
        void indoorEncounter(){
            org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite site=null;
            // Probe the whole platform. On some city seeds none of the first five houses is infested.
            for(int x=388;x<=404&&site==null;x++) for(int z=394;z<=408&&site==null;z++){
                var candidate=new org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite("house_small",x,z,x+8,z+8,y-1);
                if(candidate.infested(w.getSeed()))site=candidate;
            }
            if(site==null)throw new IllegalStateException("Fixture intérieure non trouvée");
            var indoor=p.director().indoor();int x=site.minX()+4,z=site.minZ()+4;
            if(indoor.spot(w,x,z,site)!=null)throw new IllegalStateException("Intérieur accepté sans plafond");
            put(w.getBlockAt(x,y+3,z),Material.BRICKS);
            if(indoor.spot(w,x,z,site)==null||!indoor.allowed(w,site))throw new IllegalStateException("Pièce abandonnée admissible refusée");
            Chunk chunk=w.getChunkAt(x>>4,z>>4);NamespacedKey key=new NamespacedKey(p,"interior_clear_"+site.key());
            try{indoor.mark(w,site,chunk);if(indoor.allowed(w,site))throw new IllegalStateException("Réapparition dans une pièce sécurisée");}
            finally{chunk.getPersistentDataContainer().remove(key);}
            details.add("Pièce abandonnée : plafond et espace libres vérifiés, marque persistante interdisant les réapparitions.");
        }
        void secondLease(){
            if(leases.count()!=9)throw new IllegalStateException("Nombre de chunks incorrect : "+leases.count());
            if(w.getChunkAt(50,50).getLoadLevel()!=Chunk.LoadLevel.ENTITY_TICKING){
                if(waits++>60)throw new IllegalStateException("Chunks lointains non simulés : "+w.getChunkAt(50,50).getLoadLevel());
                later(this::secondLease,5);return;
            }
            if(!leases.acquire(w,50,50,l->{second=l;if(l==null){finish(false,"Deuxième location indisponible");return;}later(this::release,2);}))throw new IllegalStateException("Location partagée refusée");
        }
        void release(){
            first.close();if(leases.count()!=9||!w.isChunkForceLoaded(49,49))throw new IllegalStateException("Location partagée relâchée trop tôt");
            second.close();if(leases.count()!=0||w.isChunkForceLoaded(49,49)||!manual.isForceLoaded())throw new IllegalStateException("Force flags non restaurés");
            details.add("Approches : neuf chunks ENTITY_TICKING, références partagées et nettoyage vérifiés ; forçage manuel préservé.");
            // Actual native walking from outside player simulation; no teleport used by the director.
            Location spot=null;
            // Outside the sky arena's footprint: its floor correctly counts as a roof for outdoor spawns.
            for(int x=404;x<413&&spot==null;x++)for(int z=420;z<432&&spot==null;z++){
                Location a=p.director().outdoorSpot(w,x,z),b=p.director().outdoorSpot(w,x,z+14);
                if(a!=null&&b!=null&&Math.abs(a.getY()-b.getY())<=1)spot=a;
            }
            if(spot==null)throw new IllegalStateException("Pas de terrain pour l’approche native");
            approaching=fixture("walker",spot);Bukkit.getMobGoals().removeAllGoals(approaching);approachStart=spot.clone();
            if(!p.director().trialApproach(approaching,spot.clone().add(0,0,150)))throw new IllegalStateException("Approche native refusée");
            later(this::walked,70);
        }
        void walked(){
            double distance=approaching.getLocation().distance(approachStart);
            if(distance<1||!approaching.isTicking())throw new IllegalStateException("Approche immobile : "+distance+" ticking="+approaching.isTicking());
            approaching.remove();p.director().approachTick();
            if(p.director().approachChunks()!=0)throw new IllegalStateException("Chunks d’approche encore détenus");
            details.add("Déplacement natif hors simulation des joueurs : "+String.format(Locale.ROOT,"%.2f",distance)+" blocs parcourus ; location libérée sans téléportation.");
            finish(true,"Autotest du bestiaire réussi.");
        }
        void put(Block b,Material type){blocks.add(b);b.setType(type,false);}
        void finish(boolean ok,String message){
            if(ended)return;ended=true;
            try{if(first!=null)first.close();if(second!=null)second.close();p.horror().close();p.horrorModels().fallbackAll();entities.forEach(Entity::remove);p.director().approachTick();blocks.forEach(b->b.setType(Material.AIR,false));
                for(Chunk c:forced)c.setForceLoaded(false);
                for(Chunk c:tickets)c.removePluginChunkTicket(p);
            }catch(Exception e){ok=false;message+=" Nettoyage : "+e.getMessage();}
            details.add(message);running=false;
            try{Path file=p.getDataFolder().toPath().resolve("horror-selftest.json"),temp=file.resolveSibling("horror-selftest.tmp");Files.writeString(temp,new Gson().toJson(Map.of("id",id,"ok",ok,"at",System.currentTimeMillis(),"details",details)));Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(Exception e){p.getLogger().severe(e.toString());}
        }
    }
}
