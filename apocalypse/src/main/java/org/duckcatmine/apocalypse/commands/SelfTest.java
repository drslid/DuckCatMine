package org.duckcatmine.apocalypse.commands;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Cow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.fauna.FaunaService;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.MetroDispenser;
import org.duckcatmine.apocalypse.mobs.Appearance;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.GroundZeroGenerator;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.PlaceType;
import org.duckcatmine.apocalypse.scenario.city.ResidentialTaps;
import org.duckcatmine.apocalypse.siege.SiegeManager;

/** Exercises the server APIs the scenario relies on, on the real Paper build, without any player. */
final class SelfTest {
    private SelfTest() {
    }

    /** Keep headroom for RCON framing, colours and the DCAPO_ERROR marker, even with multi-byte text. */
    static String remoteSummary(List<String> lines) {
        long ok = lines.stream().filter(line -> line.startsWith("OK ")).count();
        long failures = lines.stream().filter(line -> line.startsWith("ÉCHEC")).count();
        String header = failures == 0 ? "Autotest réussi." : "Autotest en échec.";
        StringBuilder out = new StringBuilder(header).append(" ").append(ok).append(" OK, ")
                .append(failures).append(" en échec. Détail complet dans les journaux de DuckCatApocalypse.");
        for (String line : lines) {
            if (line.startsWith("OK ")) continue;
            // Limit each diagnostic individually so one long exception cannot hide all other failures.
            int length = line.codePointCount(0, line.length());
            String detail = length <= 240 ? line : line.substring(0, line.offsetByCodePoints(0, 240)) + "…";
            if (out.length() + detail.length() > 900) {
                out.append(" …");
                break;
            }
            out.append(" ").append(detail);
        }
        return out.toString();
    }

    static List<String> run(DuckCatApocalypse plugin) {
        List<String> lines = new ArrayList<>();
        check(lines, "objets du scénario", () -> {
            for (String id : plugin.items().ids()) {
                if (!id.equals(plugin.items().idOf(plugin.items().create(id, 2)))) throw new IllegalStateException("identité perdue : " + id);
            }
            for (String id : List.of(ItemRegistry.SONIC_DECOY, ItemRegistry.SMOKE_FLARE, ItemRegistry.SNARE)) {
                ItemStack stack = ItemStack.deserializeBytes(plugin.items().create(id, 5).serializeAsBytes());
                if (!plugin.items().is(stack, id) || stack.getType() != Material.SNOWBALL || stack.getAmount() != 4
                        || stack.getMaxStackSize() != 4 || plugin.items().maxStack(id) != 4)
                    throw new IllegalStateException("Objet lançable ou limite de pile incorrecte pour " + id);
            }
            ItemStack antidote = plugin.items().create(ItemRegistry.ANTIDOTE, 1);
            if (!antidote.hasData(DataComponentTypes.CONSUMABLE) || !antidote.hasData(DataComponentTypes.USE_EFFECTS))
                throw new IllegalStateException("composants de l'antidote absents");
            return plugin.items().ids().size() + " objets authentifiés, antidote de "
                    + antidote.getData(DataComponentTypes.CONSUMABLE).consumeSeconds() + " s";
        });
        check(lines, "poches au réveil", () -> plugin.drops().trial());
        check(lines, "bâtiments praticables v6", () -> {
            org.duckcatmine.apocalypse.scenario.city.CityRenovator.writePreview(plugin.getDataFolder().toPath().resolve("building-preview.json"));
            return org.duckcatmine.apocalypse.scenario.city.CityRenovator.verifyBlueprints();
        });
        check(lines, "sérialisation d'inventaire", () -> {
            ItemStack[] items = {plugin.items().create("scrap", 3), ItemStack.empty(),
                    plugin.items().create(ItemRegistry.ANTIDOTE, 1), ItemStack.of(Material.BREAD, 5)};
            ItemStack[] back = ItemStack.deserializeItemsFromBytes(ItemStack.serializeItemsAsBytes(items));
            if (back.length != items.length) throw new IllegalStateException(back.length + " emplacements relus au lieu de " + items.length);
            for (int i = 0; i < items.length; i++) {
                boolean same = items[i].isEmpty() ? back[i] == null || back[i].isEmpty() : items[i].equals(back[i]);
                if (!same) throw new IllegalStateException("emplacement " + i + " modifié");
            }
            if (!items[2].equals(ItemStack.deserializeBytes(items[2].serializeAsBytes()))) throw new IllegalStateException("objet seul modifié");
            return items.length + " emplacements relus à l'identique, vide compris";
        });
        check(lines, "outils de chantier", () -> org.duckcatmine.apocalypse.crafting.BuildingTools.selfTest(plugin.items()));
        check(lines, "armes et fabrication", () -> {
            for (String id : ApocalypseConfig.WEAPONS) {
                ItemStack weapon = plugin.items().create(id, 1);
                if (!weapon.hasData(DataComponentTypes.ATTRIBUTE_MODIFIERS) || !weapon.hasData(DataComponentTypes.WEAPON)
                        || !weapon.hasData(DataComponentTypes.MAX_DAMAGE)) throw new IllegalStateException(id + " : composants d'arme absents");
            }
            if (!plugin.items().create("spear", 1).hasData(DataComponentTypes.ATTACK_RANGE)) throw new IllegalStateException("portée de la lance absente");
            ItemStack pistol = plugin.items().create(ItemRegistry.PISTOL, 1);
            if (pistol.getPersistentDataContainer().get(plugin.keys().gunId, org.bukkit.persistence.PersistentDataType.STRING) == null)
                throw new IllegalStateException("pistolet sans identité");
            for (String id : ItemRegistry.GUNS) {
                var gun = plugin.items().create(id, 1);
                if (!gun.hasData(DataComponentTypes.MAX_DAMAGE) || gun.getData(DataComponentTypes.DAMAGE) != 0) throw new IllegalStateException("usure incorrecte : " + id);
                gun.setData(DataComponentTypes.DAMAGE, 5);
                var original = gun.clone();
                var instruction = id.equals(ItemRegistry.SMG) ? "Maintiens le clic droit : tir automatique." : "Clic droit : tirer.";
                gun.setData(DataComponentTypes.LORE, io.papermc.paper.datacomponent.item.ItemLore.lore(
                        List.of(net.kyori.adventure.text.Component.text(instruction))));
                gun = ItemStack.deserializeBytes(gun.serializeAsBytes());
                if (!plugin.items().refreshPlayerLore(gun) || !original.equals(gun) || plugin.items().refreshPlayerLore(gun))
                    throw new IllegalStateException("Mise à jour des commandes de tir incorrecte pour " + id);
            }
            if (!plugin.items().create(ItemRegistry.SMG,1).hasData(DataComponentTypes.CONSUMABLE)) throw new IllegalStateException("gâchette automatique absente");
            int recipes = 0;
            for (ApocalypseConfig.Recipe recipe : plugin.settings().play().recipes().values()) {
                if (plugin.items().resolve(recipe.result().item(), recipe.result().amount()) == null)
                    throw new IllegalStateException("recette " + recipe.id() + " sans résultat");
                recipes++;
            }
            return ApocalypseConfig.WEAPONS.size() + " armes de mêlée (dégâts, cadence, usure), lance à portée longue, pistolet, "
                    + recipes + " recettes";
        });
        check(lines,"modèles des armes et limite de roquettes",()->{
            var pistol=plugin.items().create(ItemRegistry.PISTOL,1);
            var identity=pistol.getPersistentDataContainer().get(plugin.keys().gunId,org.bukkit.persistence.PersistentDataType.STRING);
            pistol.setData(DataComponentTypes.DAMAGE,17);pistol.unsetData(DataComponentTypes.CUSTOM_MODEL_DATA);pistol.setData(DataComponentTypes.ITEM_MODEL,net.kyori.adventure.key.Key.key("minecraft:crossbow"));
            if(!org.duckcatmine.apocalypse.items.GunModels.apply(pistol,ItemRegistry.PISTOL)||pistol.getData(DataComponentTypes.DAMAGE)!=17
                ||!identity.equals(pistol.getPersistentDataContainer().get(plugin.keys().gunId,org.bukkit.persistence.PersistentDataType.STRING)))throw new IllegalStateException("Ancien pistolet altéré");
            if(org.duckcatmine.apocalypse.items.GunModels.apply(pistol,ItemRegistry.PISTOL))throw new IllegalStateException("Migration visuelle non idempotente");
            var rocket=plugin.items().create(ItemRegistry.ROCKET_LAUNCHER,1);
            int rockets=plugin.firearms().loaded(rocket);
            if(rockets<5||rockets>20)throw new IllegalStateException("Lance-roquettes trouvé sans 5 à 20 roquettes");
            int bullets=plugin.firearms().loaded(plugin.items().create(ItemRegistry.SMG,1));
            if(bullets<30||bullets>100)throw new IllegalStateException("Arme trouvée sans 30 à 100 balles");
            rocket=ItemStack.deserializeBytes(rocket.serializeAsBytes());
            if(plugin.firearms().loaded(rocket)!=rockets)throw new IllegalStateException("Munitions perdues à la sérialisation");
            return "Anciennes armes mises à jour sans réparation ; "+bullets+" balles et "+rockets+" roquettes conservées après sérialisation";
        });
        check(lines, "base de données", () -> {
            plugin.database().call(c -> {
                Store.putMeta(c, "selftest", Long.toString(System.currentTimeMillis()));
                return null;
            });
            return "écriture validée";
        });
        World world = plugin.scenario().world();
        if (world == null) {
            lines.add("--  monde : ignoré, aucun monde associé");
            return lines;
        }
        check(lines, "règles du monde", () -> {
            if (Boolean.TRUE.equals(world.getGameRuleValue(GameRules.KEEP_INVENTORY))
                    || Boolean.TRUE.equals(world.getGameRuleValue(GameRules.LOCATOR_BAR))
                    || Boolean.TRUE.equals(world.getGameRuleValue(GameRules.SPAWN_MOBS)))
                throw new IllegalStateException("une règle du monde a été modifiée");
            return "inventaire non conservé, barre de localisation et apparitions vanilla coupées";
        });
        check(lines, "infecté errant", () -> {
            ApocalypseConfig.Refuge refuge = plugin.settings().refuge();
            int x = refuge.centerX(), z = refuge.centerZ() + refuge.radius() + 12;
            Location at = new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5);
            Zombie walker = plugin.mobs().spawnWalker(at);
            try {
                if (!ApocalypseConfig.WALKER.equals(plugin.mobs().archetypeOf(walker))) throw new IllegalStateException("archétype absent");
                if (walker.getCanPickupItems() || walker.canBreakDoors()) throw new IllegalStateException("comportement vanilla resté actif");
                if (new EntityCombustEvent(walker, 8f).callEvent()) throw new IllegalStateException("brûle encore au soleil");
                if (walker.getAttribute(Attribute.SPAWN_REINFORCEMENTS).getBaseValue() != 0) throw new IllegalStateException("renforts actifs");
                org.duckcatmine.apocalypse.items.Expedition.verifyWeight(walker);
                org.duckcatmine.apocalypse.items.Expedition.verifyPack(walker);
                return "apparu, protégé du soleil, puis retiré, vitesse " + walker.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();
            } finally {
                walker.remove();
                plugin.mobs().forget(walker.getUniqueId());
            }
        });
        check(lines, "positions des infectés pour la carte", () -> {
            Location at = street(plugin, world);
            Zombie first = plugin.mobs().spawnWalker(at), second = plugin.mobs().spawnWalker(at.clone().add(2, 0, 0));
            try {
                var points = plugin.mobs().mapPositions(world, 512);
                var position = points.stream().filter(p -> p.id().equals(first.getUniqueId().toString())).findFirst().orElseThrow();
                if (!position.type().equals(ApocalypseConfig.WALKER) || position.x() != at.getBlockX() || position.z() != at.getBlockZ())
                    throw new IllegalStateException("coordonnées ou type perdus");
                if (plugin.mobs().mapPositions(world, 1).size() != 1 || !plugin.mobs().mapPositions(world, 0).isEmpty())
                    throw new IllegalStateException("limite de publication ignorée");
                World classic = Bukkit.getWorlds().getFirst();
                if (!classic.equals(world) && plugin.mobs().mapPositions(classic, 512).stream().anyMatch(p -> p.id().equals(first.getUniqueId().toString())))
                    throw new IllegalStateException("infecté publié dans un autre monde");
                first.remove();
                if (plugin.mobs().mapPositions(world, 512).stream().anyMatch(p -> p.id().equals(first.getUniqueId().toString())))
                    throw new IllegalStateException("infecté retiré encore publié");
                return "positions et types conservés, limite respectée, autres mondes et entités retirées exclus";
            } finally {
                first.remove(); second.remove();
                plugin.mobs().forget(first.getUniqueId()); plugin.mobs().forget(second.getUniqueId());
            }
        });
        check(lines, "bottes de rapidité", plugin.items()::selfTestSpeedBoots);
        check(lines, "bottes silencieuses", plugin.noise()::verifySilentBoots);
        check(lines, "manuels de compétence", plugin.items()::selfTestManuals);
        check(lines, "parachute", () -> org.duckcatmine.apocalypse.items.ParachuteService.selfTest(plugin.items()));
        check(lines, "casques et jambières", plugin.items()::selfTestFieldGear);
        check(lines, "discrétion et décrochage", () -> plugin.mobs().verifyStealth(street(plugin, world).getBlock().getLocation().add(.5, 200, .5)));
        check(lines, "poignée de porte", () -> plugin.mobs().verifyDoor(street(plugin, world).getBlock().getLocation().add(.5, 200, .5)));
        check(lines, "puissance des vagues", () -> plugin.mobs().verifyThreat(street(plugin, world)));
        check(lines, "archétypes", () -> {
            Location at = street(plugin, world);
            List<String> done = new ArrayList<>();
            for (ApocalypseConfig.Archetype archetype : plugin.settings().archetypes().values()) {
                LivingEntity mob = FaunaService.isAnimalKind(archetype.id())
                        ? plugin.fauna().spawnInfected(at, archetype.id())
                        : plugin.mobs().spawn(archetype.id(), Appearance.byId(archetype.appearances().getFirst()), at);
                if (mob == null) throw new IllegalStateException(archetype.id() + " : apparition refusée");
                try {
                    if (!archetype.id().equals(plugin.mobs().archetypeOf(mob))) throw new IllegalStateException(archetype.id() + " : archétype absent");
                    if (Math.abs(mob.getAttribute(Attribute.ARMOR).getValue() - archetype.armor()) > 1e-6)
                        throw new IllegalStateException(archetype.id() + " : l'équipement cosmétique donne de l'armure");
                    var health = mob.getAttribute(Attribute.MAX_HEALTH);
                    if (Math.abs(mob.getHealth() - health.getValue()) > .001
                            || health.getBaseValue() != plugin.threat().health(archetype.health())) throw new IllegalStateException(archetype.id() + " : santé");
                    double speed = mob.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
                    if (Math.abs(speed - archetype.speed()) > archetype.speedVariation() + 1e-6)
                        throw new IllegalStateException(archetype.id() + " : vitesse " + speed);
                    done.add(archetype.id() + " " + String.format(java.util.Locale.ROOT, "%.3f", speed));
                } finally {
                    mob.remove();
                    plugin.mobs().forget(mob.getUniqueId());
                }
            }
            return String.join(", ", done);
        });
        check(lines, "apparences", () -> {
            Location at = street(plugin, world);
            for (Appearance appearance : Appearance.values()) {
                Zombie mob = plugin.mobs().spawn(ApocalypseConfig.WALKER, appearance, at);
                try {
                    if (!appearance.id().equals(plugin.mobs().appearanceOf(mob))) throw new IllegalStateException(appearance.id() + " absente");
                    if (appearance == Appearance.CHILD && (mob.isAdult()
                            || mob.getAttribute(Attribute.MOVEMENT_SPEED).getValue() > plugin.settings().archetype(ApocalypseConfig.WALKER).speed() + 0.02))
                        throw new IllegalStateException("un enfant ne doit pas être plus rapide");
                } finally {
                    mob.remove();
                    plugin.mobs().forget(mob.getUniqueId());
                }
            }
            return Appearance.values().length + " apparences appliquées sans effet de jeu";
        });
        check(lines, "siège et menace", () -> {
            java.util.Map<Material, String> expected = java.util.Map.of(Material.OAK_DOOR, "wood", Material.GLASS_PANE, "glass",
                    Material.IRON_BARS, "metal", Material.BRICKS, "stone", Material.WHITE_CONCRETE, "stone", Material.COBBLESTONE_WALL, "stone",
                    Material.HAY_BLOCK, "soft", Material.SPRUCE_LOG, "wood");
            for (java.util.Map.Entry<Material, String> entry : expected.entrySet()) {
                if (!entry.getValue().equals(SiegeManager.category(entry.getKey())))
                    throw new IllegalStateException(entry.getKey() + " classé " + SiegeManager.category(entry.getKey()));
            }
            for (Material natural : List.of(Material.STONE, Material.DIRT, Material.GRASS_BLOCK, Material.DEEPSLATE, Material.IRON_ORE,
                    Material.BEDROCK, Material.OBSIDIAN, Material.SAND, Material.GRAVEL, Material.ANDESITE)) {
                if (SiegeManager.category(natural) != null) throw new IllegalStateException("terrain naturel attaquable : " + natural);
            }
            var threat = plugin.threat();
            if (threat.level() < 1) throw new IllegalStateException("menace " + threat.level());
            return String.format(java.util.Locale.ROOT, "portes, vitres, métal, maçonnerie attaquables, terrain naturel jamais ; menace %.2f (%s), plafond local 4 -> %d",
                    threat.level(), threat.phase().label(), threat.localCap(4));
        });
        check(lines, "recherche au bruit", () -> {
            Location here = street(plugin, world).clone().add(0, 100, 0);
            Zombie mob = plugin.mobs().spawnWalker(here);
            try {
                Location noise = here.clone().add(4, 0, 0);
                plugin.noise().verifyConsumption(here, mob);
                plugin.noise().verifyDoorNoise(here.clone().add(9, 0, 0), mob);
                plugin.mobs().hear(noise, 8, true);
                Location remembered = plugin.mobs().searchGoal(mob);
                if (remembered == null || remembered.distanceSquared(noise) > .001) throw new IllegalStateException("bruit non mémorisé");
                remembered.add(100,0,0);
                if (plugin.mobs().searchGoal(mob).distanceSquared(noise) > .001) throw new IllegalStateException("position interne modifiable");
                Location pounding = here.clone().add(-4, 0, 0);
                plugin.noise().emitInfected(pounding, 8);
                if (plugin.mobs().searchGoal(mob).distanceSquared(noise) > .001) throw new IllegalStateException("les coups d'un infecté remplacent sa piste");
                if (plugin.noise().zones(world).stream().anyMatch(zone -> zone.x() == pounding.getBlockX()
                        && zone.y() == pounding.getBlockY() && zone.z() == pounding.getBlockZ()))
                    throw new IllegalStateException("un bruit d’infecté est publié comme activité de joueur");
                plugin.mobs().hear(here.clone().add(100,0,0),2,true);
                if (plugin.mobs().searchGoal(mob).distanceSquared(noise) > .001) throw new IllegalStateException("bruit hors portée entendu");
                return "point sonore exact, copie isolée, bruit lointain ignoré, coups d’infectés exclus de la carte et de la relance de recherche";
            } finally { mob.remove(); plugin.mobs().forget(mob.getUniqueId()); }
        });
        check(lines, "siège en situation", () -> {
            if (!plugin.siege().enabled()) return "ignoré : destruction coupée par un administrateur";
            Location base = street(plugin, world).getBlock().getLocation().add(0, 200, 0);
            List<Block> built = new ArrayList<>();
            Zombie mob = null;
            org.bukkit.entity.Pig target = null;
            try {
                for (int dz = -1; dz <= 4; dz++) {
                    Block floor = base.clone().add(0, -1, dz).getBlock();
                    if (!floor.getType().isAir()) throw new IllegalStateException("emplacement de test occupé");
                    floor.setType(Material.SMOOTH_STONE, false);
                    built.add(floor);
                }
                Block lower = base.clone().add(0, 0, 1).getBlock(), upper = lower.getRelative(0, 1, 0);
                org.bukkit.block.data.type.Door door = (org.bukkit.block.data.type.Door) Material.OAK_DOOR.createBlockData();
                door.setHalf(org.bukkit.block.data.Bisected.Half.BOTTOM);
                lower.setBlockData(door, false);
                door.setHalf(org.bukkit.block.data.Bisected.Half.TOP);
                upper.setBlockData(door, false);
                built.add(lower);
                built.add(upper);
                mob = plugin.mobs().spawnWalker(base.clone().add(0.5, 0, 0.5));
                mob.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(0);
                target = world.spawn(base.clone().add(0.5, 0, 4.5), org.bukkit.entity.Pig.class, pig -> {
                    pig.setAI(false);
                    pig.setSilent(true);
                });
                Location lastKnown = target.getLocation();
                mob.setTarget(null); // After losing sight, pursue the remembered point without a live target.
                target.teleport(lastKnown.clone().add(20,0,0));
                ApocalypseConfig.Archetype walker = plugin.settings().archetype(ApocalypseConfig.WALKER);
                long now = plugin.clock().now() + 60_000;
                int hits = 0;
                String refused = null;
                while (lower.getType() == Material.OAK_DOOR && hits < 100) {
                    refused = plugin.siege().attemptAt(mob, walker, lastKnown, 0, now);
                    if (refused != null) break;
                    now += 1100;
                    hits++;
                }
                if (refused != null) throw new IllegalStateException("coup refusé après " + hits + " coups : " + refused);
                if (lower.getType() != Material.AIR || upper.getType() != Material.AIR) throw new IllegalStateException("porte encore là après " + hits + " coups");
                int expected = (int) Math.ceil(plugin.settings().play().siege().resistance().get("wood") / walker.siegePower());
                if (hits != expected) throw new IllegalStateException(hits + " coups au lieu de " + expected);
                lower.setType(Material.STONE, false);
                for (int k = 0; k < 10; k++, now += 1100) plugin.siege().consider(mob, walker, lastKnown, 0, now);
                if (lower.getType() != Material.STONE) throw new IllegalStateException("roche naturelle détruite");
                return "dernière position connue : porte en bois enfoncée par un errant en " + hits + " coups (deux moitiés, sans objet lâché), roche intacte";
            } finally {
                if (mob != null) {
                    mob.remove();
                    plugin.mobs().forget(mob.getUniqueId());
                }
                if (target != null) target.remove();
                for (Block block : built) block.setType(Material.AIR, false);
                plugin.siege().load();
            }
        });
        check(lines, "brèche du Résonant", () -> plugin.siege().trialResonant(street(plugin, world).add(4, 205, 0).getBlock()));
        check(lines, "traque du Résonant", () -> plugin.resonant().trial(street(plugin, world)));
        check(lines, "siège persistant", () -> plugin.siege().trial(street(plugin, world).add(0, 205, 0).getBlock()));
        check(lines, "faune contaminée", () -> {
            Cow cow = world.spawn(street(plugin, world), Cow.class);
            try {
                plugin.fauna().transform(cow);
                if (!FaunaService.LIVESTOCK.equals(plugin.mobs().archetypeOf(cow)) || !plugin.mobs().tracks(cow))
                    throw new IllegalStateException("vache non convertie");
                var health = cow.getAttribute(Attribute.MAX_HEALTH);
                if (Math.abs(cow.getHealth() - health.getValue()) > .001
                        || health.getBaseValue() != plugin.threat().health(plugin.settings().archetype(FaunaService.LIVESTOCK).health()))
                    throw new IllegalStateException("santé " + cow.getHealth());
                if (cow.canBreed()) throw new IllegalStateException("reproduction encore possible");
                if (!org.bukkit.Bukkit.getMobGoals().getAllGoals(cow).isEmpty()) throw new IllegalStateException("comportement vanilla resté actif");
                return "vache convertie en bétail infecté (IA vanilla retirée, reproduction bloquée), puis retirée";
            } finally {
                cow.remove();
                plugin.mobs().forget(cow.getUniqueId());
            }
        });
        check(lines, "loup infecté du bestiaire", () -> {
            Wolf wolf = world.spawn(street(plugin, world), Wolf.class);
            try {
                wolf.setTamed(true);
                plugin.fauna().transform(wolf);
                checkWolfDamage(plugin, wolf, FaunaService.WOLF);
                double health = plugin.threat().health(plugin.settings().archetype(FaunaService.WOLF).health());
                var max = wolf.getAttribute(Attribute.MAX_HEALTH);
                if (wolf.isTamed() || !FaunaService.WOLF.equals(plugin.mobs().archetypeOf(wolf))
                        || Math.abs(wolf.getHealth() - max.getValue()) > .001 || max.getBaseValue() != health)
                    throw new IllegalStateException("loup converti à " + wolf.getHealth() + " PV au lieu de " + health);
                // Simulate loading an injured wolf saved with the old vanilla maximum.
                max.setBaseValue(8);
                wolf.setHealth(4);
                wolf.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(4);
                plugin.mobs().forget(wolf.getUniqueId());
                plugin.fauna().onLoad(new EntitiesLoadEvent(wolf.getChunk(), List.of(wolf)));
                checkWolfDamage(plugin, wolf, FaunaService.WOLF);
                if (!plugin.mobs().tracks(wolf) || max.getBaseValue() != health || Math.abs(wolf.getHealth() - max.getValue() / 2) > .001)
                    throw new IllegalStateException("vie du loup blessé incorrecte à la reprise");
                return "maximum configuré après conversion et blessure conservée après reprise";
            } finally {
                wolf.remove();
                plugin.mobs().forget(wolf.getUniqueId());
            }
        });
        check(lines, "reprise du loup noir infecté", () -> {
            LivingEntity spawned = plugin.fauna().spawnInfected(street(plugin, world), FaunaService.BLACK_WOLF);
            if (spawned == null) throw new IllegalStateException("Apparition du loup noir refusée");
            try {
                if (!(spawned instanceof Wolf wolf) || !Wolf.Variant.BLACK.equals(wolf.getVariant()))
                    throw new IllegalStateException("Pelage noir absent à l’apparition");
                checkWolfDamage(plugin, wolf, FaunaService.BLACK_WOLF);
                var speed = wolf.getAttribute(Attribute.MOVEMENT_SPEED);
                double configured = plugin.settings().archetype(FaunaService.BLACK_WOLF).speed();
                wolf.setHealth(wolf.getHealth() / 2);
                double injured = wolf.getHealth();
                plugin.mobs().forget(wolf.getUniqueId());
                wolf.setVariant(Wolf.Variant.PALE);
                speed.setBaseValue(0.1);
                wolf.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(4);
                plugin.fauna().onLoad(new EntitiesLoadEvent(wolf.getChunk(), List.of(wolf)));
                checkWolfDamage(plugin, wolf, FaunaService.BLACK_WOLF);
                if (!plugin.mobs().tracks(wolf) || !plugin.fauna().isInfectedAnimal(wolf)
                        || !FaunaService.BLACK_WOLF.equals(plugin.mobs().archetypeOf(wolf))
                        || !Wolf.Variant.BLACK.equals(wolf.getVariant()) || Math.abs(speed.getBaseValue() - configured) > 1e-6
                        || Math.abs(wolf.getHealth() - injured) > .001)
                    throw new IllegalStateException("Reprise incorrecte du loup noir blessé");
                return "pelage noir et vitesse restaurés, blessure conservée";
            } finally {
                spawned.remove();
                plugin.mobs().forget(spawned.getUniqueId());
            }
        });
        check(lines, "arrivée groupée et téléportation sûre", () -> {
            Location center = street(plugin, world).getBlock().getLocation().add(0, 200, 0);
            List<org.bukkit.block.BlockState> before = new ArrayList<>();
            try {
                for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                    Block block = center.clone().add(dx,-1,dz).getBlock();
                    if (!block.getType().isAir()) throw new IllegalStateException("Zone de test occupée");
                    before.add(block.getState()); block.setType(Material.STONE,false);
                }
                center.clone().add(-2,-1,-2).getBlock().setType(Material.MAGMA_BLOCK,false);
                var reserved = new java.util.HashSet<String>();
                Location first = org.duckcatmine.apocalypse.spawn.SafeArrival.near(center,reserved);
                Location second = org.duckcatmine.apocalypse.spawn.SafeArrival.near(center,reserved);
                if (first == null || second == null || first.distanceSquared(second) < 1
                        || first.getBlock().getRelative(0,-1,0).getType() != Material.STONE)
                    throw new IllegalStateException("Arrivées superposées ou sol dangereux accepté");
                for (var block : before) block.getBlock().setType(Material.MAGMA_BLOCK,false);
                if (org.duckcatmine.apocalypse.spawn.SafeArrival.near(center,new java.util.HashSet<>()) != null)
                    throw new IllegalStateException("Destination dangereuse acceptée");
                return "positions distinctes, magma refusé, aucun repli forcé, terrain restauré";
            } finally { for (var block : before) block.update(true,false); }
        });
        check(lines, "tirs et sécurité de la carte", () -> {
            Location base = street(plugin, world).getBlock().getLocation().add(20, 200, 0);
            List<Block> touched = new ArrayList<>();
            org.bukkit.entity.Pig target = null;
            try {
                for (int z = 0; z <= 8; z++) {
                    Block b = base.clone().add(0, -1, z).getBlock();
                    if (!b.getType().isAir()) throw new IllegalStateException("terrain de test occupé");
                    b.setType(Material.SMOOTH_STONE, false); touched.add(b);
                }
                Location eye = base.clone().add(.5, .6, .5);
                target = world.spawn(base.clone().add(.5, 0, 6.5), org.bukkit.entity.Pig.class, e -> { e.setAI(false); e.setGravity(false); e.setSilent(true); });
                var hit = org.duckcatmine.apocalypse.combat.FirearmService.trace(eye,new org.bukkit.util.Vector(0,0,1),12,null);
                if (hit == null || !target.equals(hit.getHitEntity())) throw new IllegalStateException("cible non touchée");
                Block wall = base.clone().add(0,0,3).getBlock(); wall.setType(Material.BRICKS,false); touched.add(wall);
                hit = org.duckcatmine.apocalypse.combat.FirearmService.trace(eye,new org.bukkit.util.Vector(0,0,1),12,null);
                if (hit == null || hit.getHitBlock() == null || hit.getHitEntity() != null) throw new IllegalStateException("tir à travers le mur");
                if (org.duckcatmine.apocalypse.spawn.MapTeleportService.safeColumn(world,base.getBlockX(),base.getBlockY(),base.getBlockZ()) == null) throw new IllegalStateException("sol sûr refusé");
                Block floor = base.clone().add(0,-1,0).getBlock(); floor.setType(Material.MAGMA_BLOCK,false);
                if (org.duckcatmine.apocalypse.spawn.MapTeleportService.safeColumn(world,base.getBlockX(),base.getBlockY(),base.getBlockZ()) != null) throw new IllegalStateException("arrivée sur magma acceptée");
                return "rayon bloqué par un mur ; arrivée dégagée acceptée, magma refusé";
            } finally { if (target != null) target.remove(); for (Block b : touched) b.setType(Material.AIR,false); }
        });
        check(lines, "rénovation sans perte", () -> plugin.renovator().testPreservation(street(plugin,world).getBlock().getLocation().add(30,200,20)));
        check(lines, "voiture", () -> plugin.vehicles().selfTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "moto", () -> plugin.vehicles().selfTest(street(plugin, world).getBlock().getLocation().add(0, 206, 0),
                org.duckcatmine.apocalypse.vehicles.VehicleModel.MOTORBIKE));
        check(lines, "camionnette", () -> plugin.vehicles().selfTest(street(plugin, world).getBlock().getLocation().add(0, 212, 0),
                org.duckcatmine.apocalypse.vehicles.VehicleModel.VAN));
        check(lines, "4x4", () -> plugin.vehicles().selfTest(street(plugin, world).getBlock().getLocation().add(0, 218, 0),
                org.duckcatmine.apocalypse.vehicles.VehicleModel.JEEP));
        check(lines, "soutes", () -> plugin.vehicles().holdTest(street(plugin, world).getBlock().getLocation().add(0, 230, 0)));
        check(lines, "flair et fouille", () -> plugin.search().scentTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "chien éclaireur", () -> plugin.dogs().selfTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "cheval tout-terrain", () -> plugin.horses().selfTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "sacoches", () -> plugin.saddlebags().selfTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "leurre sonore", () -> plugin.mobs().verifyDecoy(street(plugin, world).add(0, 100, 0)));
        check(lines, "fumigène lumineux", () -> plugin.throwables().verifySmoke(street(plugin, world).add(0, 200, 0)));
        check(lines, "fil-piège", () -> plugin.throwables().verifySnare(street(plugin, world).add(0, 200, 0)));
        check(lines, "fortifications et courant", () -> plugin.generators().lightTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "ronronnement du générateur", () -> plugin.generators().noiseTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "camouflage macabre", () -> plugin.camouflage().selfTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "pouls du radar", () -> plugin.hudRadar().heartbeatTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "repérage visuel", () -> plugin.sightings().selfTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "relief GPS", () -> plugin.radar().selfTest(street(plugin, world)));
        check(lines, "plan de ville", () -> plugin.radar().verifyCityMap(world));
        check(lines, "anciens feux tricolores", () -> plugin.sites().trialSignals(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        // Keep the vertical column clear of falling entities from the vehicle and fauna fixtures.
        check(lines, "entrées des habitations", () -> plugin.sites().trialHomes(street(plugin, world).getBlock().getLocation().add(0, 200, -32)));
        check(lines, "portes de garage", () -> plugin.sites().trialGarages(street(plugin, world).getBlock().getLocation().add(0, 200, -32)));
        check(lines, "caves des immeubles", () -> plugin.sites().trialApartmentCellar(street(plugin, world).getBlock().getLocation().add(0, 166, -32)));
        check(lines, "styles des immeubles", () -> plugin.sites().trialApartments(street(plugin, world).getBlock().getLocation().add(0, 140, -32)));
        check(lines, "habitations V13 et V14", () -> plugin.sites().trialResidences(street(plugin, world).getBlock().getLocation().add(0, 140, -32)));
        check(lines, "greniers des maisons", () -> plugin.sites().trialAttic(street(plugin, world).getBlock().getLocation().add(0, 140, -32)));
        check(lines, "sites d’extraction", () -> plugin.extraction().siteTest(world));
        check(lines, "balise d’extraction", () -> plugin.extraction().signalTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "pression d’extraction", () -> plugin.threat().extractionTest(street(plugin, world).add(0, 200, 0)));
        check(lines, "stades de l’infection", () -> plugin.infections().symptomsTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "tenue du Revenant", () -> org.duckcatmine.apocalypse.death.CarrierAppearance.selfTest(
                plugin, street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "sacs à dos récupérables", plugin.deaths()::verifyBackpacks);
        check(lines, "sac du Revenant", () -> plugin.bags().carrierTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "éclipse et faisceau", () -> plugin.handLight().eclipseTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "pluie et purification", () -> plugin.thirst().rainTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "boissons de bar", plugin.thirst()::verifyBarDrinks);
        check(lines, "robinets des logements", () -> ResidentialTaps.verify(CityLayout.of(world)));
        check(lines, "migration", () -> plugin.threat().migrationTest(street(plugin, world).getBlock().getLocation().add(0, 200, 0)));
        check(lines, "infectés sur les véhicules", () -> {
            // Keep both mounts inside the loaded street chunk even when the street itself runs along the chunk edge.
            Location arena = street(plugin, world).getBlock().getLocation().add(0, 200, 0);
            arena.setX((arena.getBlockX() & ~15) + 8);
            arena.setZ((arena.getBlockZ() & ~15) + 8);
            return plugin.vehicles().clingersTest(arena);
        });
        check(lines, "\u00e9conomie", () -> plugin.fixtures().selfTest(street(plugin, world).getBlock().getLocation().add(0, 224, 0)));
        check(lines, "boutique de vêtements", () -> plugin.clothing().selfTest(CityLayout.of(world)));
        check(lines, "revente de butin", () -> plugin.resale().selfTest(CityLayout.of(world)));
        check(lines, "némésis", () -> {
            Location at = street(plugin, world).getBlock().getLocation().add(-6.5, 200, 0.5);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) at.clone().add(dx, -1, dz).getBlock().setType(Material.STONE, false);
            org.bukkit.entity.Mob boss = plugin.nemesis().trial(at);
            if (boss == null) throw new IllegalStateException("non apparu");
            try {
                var jump = boss.getAttribute(org.bukkit.attribute.Attribute.JUMP_STRENGTH);
                var scale = boss.getAttribute(org.bukkit.attribute.Attribute.SCALE);
                double health = boss.getHealth();
                double baseHealth = plugin.settings().archetype("nemesis").health();
                if (Math.abs(health - plugin.threat().health(baseHealth)) > .001 || jump == null || jump.getValue() > 0.001 || scale == null || scale.getValue() < 1.4)
                    throw new IllegalStateException("vie " + boss.getHealth() + ", saut " + (jump == null ? "?" : jump.getValue()) + ", échelle " + (scale == null ? "?" : scale.getValue()));
                // The adaptation check also deals damage. Use the historical fixture only after checking spawn health.
                final int referenceHealth = 380;
                var maxHealth = boss.getAttribute(Attribute.MAX_HEALTH);
                if (maxHealth == null) throw new IllegalStateException("attribut de vie maximale absent");
                maxHealth.setBaseValue(referenceHealth);
                boss.setHealth(referenceHealth);
                String breach = plugin.siege().trial(boss);
                String resistance = plugin.nemesis().adaptation().selfTest(boss);
                int rockets = 0;
                while (!boss.isDead() && rockets < 8) {
                    plugin.throwables().explode(boss.getLocation().add(0, 1, 0), org.duckcatmine.apocalypse.combat.RocketService.RADIUS,
                            org.duckcatmine.apocalypse.combat.RocketService.DAMAGE, null);
                    boss.setNoDamageTicks(0);
                    rockets++;
                }
                if (!boss.isDead()) throw new IllegalStateException("encore en vie après " + rockets + " roquettes");
                if (rockets < 4 || rockets > 6) throw new IllegalStateException("abattu en " + rockets + " roquettes");
                return String.format(java.util.Locale.ROOT, "%.0f", health) + " PV, ne saute pas, " + String.format(java.util.Locale.ROOT, "%.1f", 1.95 * scale.getValue()) + " blocs de haut, essai à " + referenceHealth + " PV en " + rockets + " roquettes, " + breach + ", " + resistance;
            } finally {
                if (boss.isValid()) boss.remove();
                plugin.mobs().forget(boss.getUniqueId());
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) at.clone().add(dx, -1, dz).getBlock().setType(Material.AIR, false);
            }
        });
        check(lines, "carnet", () -> {
            var sample = io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                    net.kyori.adventure.text.Component.text("Dernier lit"));
            org.duckcatmine.apocalypse.survival.SurvivalJournal.dialog(java.util.List.of(sample));
            return "Dialogue du carnet et raccourcis construits sur Paper";
        });
        check(lines, "largage", () -> {
            Block block = street(plugin, world).getBlock().getLocation().add(-12, 200, 0).getBlock();
            int stacks = plugin.supplyDrops().trialFill(block);
            if (stacks < 8 || !block.getType().isAir()) throw new IllegalStateException(stacks + " piles");
            return stacks + " piles, caisse retirée, coffre de remplacement préservé";
        });
        check(lines, "survivants", () -> {
            Location at = street(plugin, world).getBlock().getLocation().add(-18.5, 200, 0.5);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) at.clone().add(dx, -1, dz).getBlock().setType(Material.STONE, false);
            try { return plugin.survivors().trial(at); }
            finally { for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) at.clone().add(dx, -1, dz).getBlock().setType(Material.AIR, false); }
        });
        check(lines, "escorte intérieure", () -> plugin.survivors().trialRoute(
                street(plugin,world).getBlock().getLocation().add(-29.5, 200, 8.5)));
        check(lines, "mutation civile", () -> {
            Location at = street(plugin, world).getBlock().getLocation().add(-24.5, 200, 0.5);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) at.clone().add(dx, -1, dz).getBlock().setType(Material.STONE, false);
            try { return plugin.survivors().trialTurn(at); }
            finally { for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) at.clone().add(dx, -1, dz).getBlock().setType(Material.AIR, false); }
        });
        check(lines, "bombe artisanale", () -> {
            Location center = street(plugin, world).getBlock().getLocation().add(8.5, 205, 0.5);
            Block glass = center.clone().add(1, -1, 0).getBlock();
            if (!glass.getType().isAir()) throw new IllegalStateException("emplacement de test occupé");
            glass.setType(Material.GLASS, false);
            org.bukkit.entity.Pig pig = world.spawn(center.clone().add(2, 0, 0), org.bukkit.entity.Pig.class, p -> {
                p.setAI(false);
                p.setSilent(true);
            });
            try {
                double before = pig.getHealth();
                plugin.throwables().explode(center, plugin.settings().play().explosives().bombRadius(),
                        plugin.settings().play().explosives().bombDamage(), null);
                double after = pig.isDead() ? 0 : pig.getHealth();
                if (after >= before) throw new IllegalStateException("cochon indemne à 2 blocs");
                if (glass.getType() != Material.GLASS) throw new IllegalStateException("bloc détruit par l'explosion");
                return String.format(java.util.Locale.ROOT, "cochon à 2 blocs : %.0f -> %.0f PV, aucun bloc détruit", before, after);
            } finally {
                pig.remove();
                glass.setType(Material.AIR, false);
            }
        });
        if (!(world.getGenerator() instanceof GroundZeroGenerator)) {
            lines.add("--  ville : ignorée, monde non généré par Ground Zero");
            return lines;
        }
        check(lines, "radio", () -> plugin.radio().selfTest(world));
        CityLayout layout = CityLayout.of(world);
        check(lines, "bibliothèque de structures", () -> layout.verifyStructures(world));
        check(lines, "Estuaire", () -> org.duckcatmine.apocalypse.scenario.city.Estuary.verify(world));
        check(lines, "Vallée", () -> org.duckcatmine.apocalypse.scenario.city.Valley.verify(world));
        check(lines, "Accès et port", () -> org.duckcatmine.apocalypse.scenario.city.BuildingAudit.verify(world));
        check(lines, "commerces, édifices et caves", () ->
                org.duckcatmine.apocalypse.scenario.city.VenueAudit.verify(world));
        check(lines, "plaques de rue et horaires de surface", () -> plugin.streetGuide().selfTest(street(plugin, world).add(0, 150, 0)));
        check(lines, "sous-sols et galeries techniques", () -> layout.verifyUnderground(world));
        check(lines, "métro régional", () -> org.duckcatmine.apocalypse.scenario.city.RegionalMetroAudit.verify(world));
        check(lines, "réserves des égouts", () -> plugin.sewerCaches().trial(world));
        check(lines, "distributeur du métro", () -> withTestContainer(plugin, world, Material.DISPENSER, PlaceType.SUBLEVEL,
                tile -> new MetroDispenser(plugin).selfTest(tile.getBlock())));
        check(lines, "réserve souterraine", () -> {
            var sample = layout.containers(3, -3).stream().filter(s -> s.place() == PlaceType.SUBLEVEL).findFirst().orElseThrow();
            return withTestBarrel(plugin, world, sample, barrel -> {
                if (!plugin.search().roll(barrel.getBlock()) || plugin.search().roll(barrel.getBlock()))
                    throw new IllegalStateException("tirage absent ou répété");
                int stacks = 0;
                for (ItemStack item : barrel.getInventory().getContents()) {
                    if (item == null || item.isEmpty()) continue;
                    if (!ApocalypseConfig.RARE_ITEMS.contains("apocalypse:" + plugin.items().idOf(item)))
                        throw new IllegalStateException("objet ordinaire dans la réserve");
                    stacks++;
                }
                var table = plugin.settings().place(sample.place().id());
                if (stacks < table.rollsMin() || stacks > table.rollsMax()) throw new IllegalStateException("nombre de piles incorrect");
                return stacks + " piles rares, aucun second tirage";
            });
        });
        check(lines, "rues et façades", () -> org.duckcatmine.apocalypse.scenario.city.UrbanDetails.selfTest(layout));
        check(lines, "campement et chambre froide", () -> org.duckcatmine.apocalypse.scenario.city.RuralDetails.selfTest(layout));
        check(lines, "sons des infectés", () -> plugin.mobs().selfTestVoice(street(plugin, world)));
        check(lines, "marcheur givré", () -> plugin.mobs().selfTestFrostbite(street(plugin, world)));
        check(lines, "abri et laine", () -> org.duckcatmine.apocalypse.survival.ColdService.selfTest(street(plugin, world)));
        check(lines, "réveil dans un logement", () -> plugin.beds().trial(world));
        check(lines, "place centrale exposée", () -> {
            var centre = plugin.scenario().refugeArea();
            var point = new Location(world, centre.centerX(), 65, centre.centerZ());
            var sector = layout.sectorAt(0, 0);
            if (plugin.scenario().inRefuge(point) || centre.near(centre.centerX(), centre.centerZ(), 24)
                    || sector == org.duckcatmine.apocalypse.scenario.city.Sector.REFUGE
                    || sector == org.duckcatmine.apocalypse.scenario.city.Sector.STARTER)
                throw new IllegalStateException("Protection centrale encore active");
            return "centre-ville sans immunité permanente";
        });
        List<CityLayout.ContainerSpot> spots = new ArrayList<>();
        check(lines, "ville et conteneurs", () -> {
            int[][] cells = {{0, 1}, {1, 0}, {-1, -1}, {1, 1}, {3, -3}, {-3, 2}, {2, 1}, {-2, -3}};
            for (int[] cell : cells) {
                var candidates=new java.util.LinkedHashMap<String,CityLayout.ContainerSpot>();
                for(int revision=8;revision>=1;revision--) for(var spot:layout.containers(cell[0],cell[1],revision)) candidates.putIfAbsent(spot.x()+":"+spot.y()+":"+spot.z(),spot);
                for(var spot:candidates.values()) {
                    var block=world.getBlockAt(spot.x(),spot.y(),spot.z());Material type=block.getType();
                    if(type!=Material.CHEST && type!=Material.BARREL && type!=Material.DISPENSER) continue; // Destroyed loot containers are a supported player action.
                    if(((org.bukkit.block.TileState)block.getState(false)).getPersistentDataContainer().has(plugin.keys().playerPlaced)) continue;
                    if(layout.placeAt(spot.x(),spot.y(),spot.z())!=spot.place()) throw new IllegalStateException("identification incohérente en "+spot);
                    spots.add(spot);
                }
            }
            if (spots.isEmpty()) throw new IllegalStateException("aucun conteneur dans les îlots testés");
            return spots.size() + " conteneurs générés retrouvés et identifiés (" + cells.length + " îlots, hôpital compris)";
        });
        check(lines, "fouille", () -> {
            if (spots.isEmpty()) throw new IllegalStateException("aucun conteneur à tester");
            var spot = spots.getLast();
            return withTestBarrel(plugin, world, spot, container -> {
                Block block = container.getBlock();
                if (!plugin.search().roll(block)) throw new IllegalStateException("premier tirage refusé");
                int stacks = 0;
                for (ItemStack stack : container.getInventory().getContents()) if (stack != null && !stack.isEmpty()) stacks++;
                boolean again = plugin.search().roll(block);
                // Simulate a pre-upgrade generated chest: existing items survive a single stock top-up.
                container.getInventory().setItem(0, ItemStack.of(Material.DIAMOND, 3));
                var tile = (org.bukkit.block.TileState) block.getState();
                tile.getPersistentDataContainer().remove(new org.bukkit.NamespacedKey(plugin, "stock_v2")); tile.update(true,false);
                if (!plugin.search().roll(block) || plugin.search().roll(block)) throw new IllegalStateException("réassort v2 répété ou absent");
                if (container.getInventory().getItem(0) == null || container.getInventory().getItem(0).getType() != Material.DIAMOND || container.getInventory().getItem(0).getAmount() != 3) throw new IllegalStateException("ancien stock écrasé");
                if (again) throw new IllegalStateException("second tirage accepté sans renouvellement");
                if (stacks == 0 && plugin.settings().place(spot.place().id()).rollsMin() > 0) throw new IllegalStateException("rien tiré");
                return spot.place().label() + " : " + stacks + " pile(s) tirée(s), pas de second tirage, tonneau de test retiré";
            });
        });
        check(lines, "tenues", () -> {
            var expected = java.util.Map.of(org.duckcatmine.apocalypse.items.ItemRegistry.OUTFIT_PATROL, org.bukkit.attribute.Attribute.MAX_HEALTH,
                    org.duckcatmine.apocalypse.items.ItemRegistry.OUTFIT_HANDLER, org.bukkit.attribute.Attribute.ATTACK_DAMAGE,
                    org.duckcatmine.apocalypse.items.ItemRegistry.OUTFIT_SCOUT, org.bukkit.attribute.Attribute.MOVEMENT_SPEED,
                    org.duckcatmine.apocalypse.items.ItemRegistry.OUTFIT_RESCUER, org.bukkit.attribute.Attribute.WATER_MOVEMENT_EFFICIENCY);
            StringBuilder summary = new StringBuilder();
            for (var outfit : expected.entrySet()) {
                ItemStack stack = plugin.items().create(outfit.getKey(), 1);
                var modifiers = stack.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
                if (modifiers == null || modifiers.modifiers().isEmpty()) throw new IllegalStateException(outfit.getKey() + " sans bonus");
                boolean found = false;
                for (var entry : modifiers.modifiers()) {
                    if (entry.getGroup() != org.bukkit.inventory.EquipmentSlotGroup.CHEST) throw new IllegalStateException(outfit.getKey() + " : bonus hors du torse");
                    if (entry.attribute() == outfit.getValue() && entry.modifier().getAmount() > 0) found = true;
                }
                if (!found) throw new IllegalStateException(outfit.getKey() + " : bonus " + outfit.getValue() + " absent");
                if (stack.getData(io.papermc.paper.datacomponent.DataComponentTypes.DYED_COLOR) == null) throw new IllegalStateException(outfit.getKey() + " sans couleur");
                summary.append(outfit.getKey().substring(7)).append(' ');
            }
            return "4 tenues portées au torse avec un bonus chiffré unique : " + summary.toString().trim();
        });
        check(lines, "armes des logements", () -> withTestContainer(plugin, world, Material.CHEST, PlaceType.BEDROOM,
                plugin.search()::verifyWeaponRestock));
        check(lines, "butin des caves", plugin.loot()::verifyCellarSupplies);
        check(lines, "butin des appartements", plugin.loot()::verifyApartmentSupplies);
        check(lines, "réassort des fouilles", () -> {
            if (spots.isEmpty()) throw new IllegalStateException("aucun conteneur à tester");
            var spot = spots.getFirst();
            return withTestBarrel(plugin, world, spot, container -> {
                Block block = container.getBlock();
                long interval = plugin.settings().search().refillMs();
                plugin.search().roll(block);
                List<String> first = new ArrayList<>();
                for (ItemStack stack : container.getInventory().getContents()) if (stack != null) first.add(plugin.items().idOf(stack) + "/" + stack.getType() + "x" + stack.getAmount());
                if (first.isEmpty()) throw new IllegalStateException("aucun lot initial");
                int free = -1;
                for (int slot = 0; slot < container.getInventory().getSize() && free < 0; slot++) if (container.getInventory().getItem(slot) == null) free = slot;
                if (free < 0) throw new IllegalStateException("conteneur plein : dépôt impossible à tester");
                container.getInventory().setItem(free, ItemStack.of(Material.DIAMOND, 2));
                plugin.search().age(block, interval - 1_000L);
                if (plugin.search().roll(block)) throw new IllegalStateException("réassort avant échéance");
                List<String> beforeDeadline = new ArrayList<>();
                for (ItemStack stack : container.getInventory().getContents()) if (stack != null && stack.getType() != Material.DIAMOND) beforeDeadline.add(plugin.items().idOf(stack) + "/" + stack.getType() + "x" + stack.getAmount());
                if (!beforeDeadline.equals(first)) throw new IllegalStateException("lot modifié avant l'échéance");
                plugin.search().age(block, interval);
                if (!plugin.search().roll(block)) throw new IllegalStateException("pas de réassort à échéance");
                if (plugin.search().roll(block)) throw new IllegalStateException("réassort répété dans la même période");
                ItemStack kept = container.getInventory().getItem(free);
                if (kept == null || kept.getType() != Material.DIAMOND || kept.getAmount() != 2) throw new IllegalStateException("dépôt écrasé par le réassort");
                List<String> second = new ArrayList<>();
                for (ItemStack stack : container.getInventory().getContents()) if (stack != null && stack.getType() != Material.DIAMOND) second.add(plugin.items().idOf(stack) + "/" + stack.getType() + "x" + stack.getAmount());
                if (second.isEmpty()) throw new IllegalStateException("aucun nouveau lot");
                // A renamed stack in its original slot is now a player deposit, even at the same quantity.
                var inventory = container.getInventory();
                int changed = 0;
                while (changed == free || inventory.getItem(changed) == null) changed++;
                var renamed = inventory.getItem(changed).clone();
                renamed.editMeta(meta -> meta.displayName(net.kyori.adventure.text.Component.text("Dépôt personnel")));
                inventory.setItem(changed, renamed.clone());
                plugin.search().age(block, interval);
                plugin.search().roll(block);
                if (!renamed.equals(inventory.getItem(changed))) throw new IllegalStateException("objet personnalisé écrasé");
                return first.size() + " pile(s) inchangées avant échéance, " + second.size() + " nouvelle(s) à " + interval / 60_000 + " min, dépôt conservé, un seul réassort par période";
            });
        });
        check(lines, "apparitions à l'extérieur", () -> {
            Location street=street(plugin,world);
            int x=street.getBlockX(),z=street.getBlockZ();
            Location open=plugin.director().outdoorSpot(world,x,z);
            if(open==null) throw new IllegalStateException("rue dégagée refusée");
            Block roof=open.clone().add(0,4,0).getBlock();
            if(!roof.getType().isAir()) throw new IllegalStateException("zone de test du toit occupée");
            try {
                for(Material material:List.of(Material.STONE_BRICKS,Material.GLASS,Material.OAK_LEAVES)) {
                    roof.setType(material,false);
                    if(plugin.director().outdoorSpot(world,x,z)!=null) throw new IllegalStateException("apparition acceptée sous le toit "+material);
                }
            } finally { roof.setType(Material.AIR,false); }
            if(plugin.director().outdoorSpot(world,x,z)==null) throw new IllegalStateException("rue non rétablie après retrait du toit");
            // A station cache below a street must not turn the street into an indoor room.
            for (var spot : spots) {
                Location outside = plugin.director().outdoorSpot(world, spot.x(), spot.z());
                if (outside != null && (spot.place() != PlaceType.SUBLEVEL || outside.getBlockY() <= CityLayout.SUBLEVEL_Y + 4))
                    throw new IllegalStateException("intérieur du bâtiment accepté en " + spot);
            }
            return "rue acceptée, toits en pierre, verre et feuilles refusés, intérieur des bâtiments exclu ; même filtre pour hordes et renforts";
        });
        check(lines, "stockage et casse du loot", () -> {
            Location at = street(plugin, world).getBlock().getLocation().add(12,180,0);
            Block first = at.getBlock(), second = first.getRelative(1,0,0);
            if (!first.getType().isAir() || !second.getType().isAir()) throw new IllegalStateException("zone de test occupée");
            var previousItems = world.getNearbyEntities(at.clone().add(.5,.5,.5),2,2,2).stream()
                    .filter(e -> e instanceof org.bukkit.entity.Item).map(org.bukkit.entity.Entity::getUniqueId).collect(java.util.stream.Collectors.toSet());
            try {
                var left = (org.bukkit.block.data.type.Chest) Material.CHEST.createBlockData();
                left.setFacing(org.bukkit.block.BlockFace.NORTH); left.setType(org.bukkit.block.data.type.Chest.Type.LEFT);
                var right = (org.bukkit.block.data.type.Chest) left.clone(); right.setType(org.bukkit.block.data.type.Chest.Type.RIGHT);
                first.setBlockData(left,false); second.setBlockData(right,false);
                var generated = (org.bukkit.block.Chest) first.getState();
                generated.getPersistentDataContainer().set(plugin.keys().searchPlace, org.bukkit.persistence.PersistentDataType.STRING, "house"); generated.update(true,false);
                var placed = (org.bukkit.block.Chest) second.getState();
                placed.getPersistentDataContainer().set(plugin.keys().playerPlaced, org.bukkit.persistence.PersistentDataType.BOOLEAN,true); placed.update(true,false);
                var chest = (org.bukkit.block.Chest) first.getState(false);
                if (chest.getInventory().getSize()!=54) throw new IllegalStateException("coffre double non formé");
                SearchServiceDeposit(second,Material.DIAMOND,3);
                if (!plugin.search().rollInventory(chest.getInventory()) || plugin.search().rollInventory(chest.getInventory())) throw new IllegalStateException("tirage double répété ou absent");
                if (plugin.search().identify(second)!=null) throw new IllegalStateException("extension posée devenue du loot");
                if (((Container)second.getState(false)).getInventory().all(Material.DIAMOND).values().stream().mapToInt(ItemStack::getAmount).sum()!=3) throw new IllegalStateException("dépôt du coffre double modifié");
                org.duckcatmine.apocalypse.loot.SearchService.localInventory((Container)first.getState(false)).clear();
                SearchServiceDeposit(first,Material.DIAMOND,5);
                // The due half of a double chest converted to storage must preserve player deposits.
                var snapshot = (org.bukkit.block.TileState)first.getState();
                snapshot.getPersistentDataContainer().set(plugin.keys().searchRolled,org.bukkit.persistence.PersistentDataType.LONG,plugin.clock().now()-plugin.settings().search().refillMs()-1);snapshot.update(true,false);
                if (plugin.search().roll(first)) throw new IllegalStateException("coffre de stockage réassorti");
                if (org.duckcatmine.apocalypse.loot.SearchService.localInventory((Container)first.getState(false)).getItem(0).getAmount()!=5) throw new IllegalStateException("stockage écrasé");
                if (!first.breakNaturally(ItemStack.of(Material.IRON_AXE))) throw new IllegalStateException("casse refusée");
                int diamonds=0;
                for (var entity:world.getNearbyEntities(at.clone().add(.5,.5,.5),2,2,2)) if (entity instanceof org.bukkit.entity.Item item && !previousItems.contains(item.getUniqueId())) {
                    if(item.getItemStack().getType()==Material.DIAMOND) diamonds+=item.getItemStack().getAmount();
                }
                if (diamonds!=5) throw new IllegalStateException("contenu tombé "+diamonds+" / 5 diamants");
                if (org.duckcatmine.apocalypse.loot.SearchService.localInventory((Container)second.getState(false)).getItem(0).getAmount()!=3) throw new IllegalStateException("autre moitié du coffre affectée");
                // Unopened loot is prepared once before native destruction, without replacing a deposit.
                first.setType(Material.BARREL,false);
                var barrel=(Container)first.getState();barrel.getPersistentDataContainer().set(plugin.keys().searchPlace,org.bukkit.persistence.PersistentDataType.STRING,"house");barrel.update(true,false);
                SearchServiceDeposit(first,Material.EMERALD,2);
                if(!plugin.search().roll(first) || plugin.search().roll(first)) throw new IllegalStateException("loot avant casse non unique");
                if(org.duckcatmine.apocalypse.loot.SearchService.localInventory((Container)first.getState(false)).getItem(0).getAmount()!=2) throw new IllegalStateException("dépôt avant ouverture perdu");
                return "coffre double, dépôts conservés au rechargement, 5 diamants tombés une fois, autre moitié intacte, loot avant casse unique";
            } finally {
                for(Block testBlock:List.of(first,second)) {
                    if(testBlock.getState(false) instanceof Container box) org.duckcatmine.apocalypse.loot.SearchService.localInventory(box).clear();
                    testBlock.setType(Material.AIR,false);
                }
                for(var entity:world.getNearbyEntities(at.clone().add(.5,.5,.5),2,2,2))
                    if(entity instanceof org.bukkit.entity.Item && !previousItems.contains(entity.getUniqueId())) entity.remove();
            }
        });
        return lines;
    }

    /** Reproduce the generated place type without ever resetting a real loot chest or a player's deposits. */
    private static String withTestBarrel(DuckCatApocalypse plugin, World world, CityLayout.ContainerSpot spot,
                                         java.util.function.Function<Container, String> test) {
        return withTestContainer(plugin, world, Material.BARREL, spot.place(), test);
    }

    private static String withTestContainer(DuckCatApocalypse plugin, World world, Material type, PlaceType place,
                                            java.util.function.Function<Container, String> test) {
        Block block = street(plugin, world).add(12, 180, 0).getBlock();
        if (!block.getType().isAir()) throw new IllegalStateException("emplacement de test occupé");
        block.setType(type, false);
        try {
            Container tile = (Container) block.getState();
            tile.getPersistentDataContainer().set(plugin.keys().searchPlace, org.bukkit.persistence.PersistentDataType.STRING, place.id());
            if (!tile.update(false, false)) throw new IllegalStateException("marquage du conteneur refusé");
            return test.apply((Container) block.getState(false));
        } finally {
            if (block.getType() == type) {
                ((Container) block.getState(false)).getInventory().clear();
                block.setType(Material.AIR, false);
            }
        }
    }

    private static void SearchServiceDeposit(Block block, Material material, int count) {
        org.duckcatmine.apocalypse.loot.SearchService.localInventory((Container)block.getState(false)).setItem(0,ItemStack.of(material,count));
    }

    private static void checkWolfDamage(DuckCatApocalypse plugin, Wolf wolf, String id) {
        double expected = plugin.settings().archetype(id).damage() * plugin.threat().damageMultiplier();
        double actual = wolf.getAttribute(Attribute.ATTACK_DAMAGE).getValue();
        if (Math.abs(actual - expected) > 1e-6)
            throw new IllegalStateException(id + " inflige " + actual + " dégâts au lieu de " + expected);
    }

    private static Location street(DuckCatApocalypse plugin, World world) {
        ApocalypseConfig.Refuge refuge = plugin.settings().refuge();
        int x = refuge.centerX(), z = refuge.centerZ() + refuge.radius() + 12;
        return new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5);
    }

    private static void check(List<String> lines, String name, Callable<String> test) {
        try {
            lines.add("OK  " + name + " : " + test.call());
        } catch (Exception | LinkageError e) {
            lines.add("ÉCHEC " + name + " : " + e);
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "[DuckCatApocalypse] Autotest : ÉCHEC " + name, e);
        }
    }
}
