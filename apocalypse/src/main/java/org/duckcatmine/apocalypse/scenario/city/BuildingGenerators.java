package org.duckcatmine.apocalypse.scenario.city;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Claim;
import org.duckcatmine.apocalypse.crafting.PlacedBlocks.Placed;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.mobs.GeneratorNoise;
import org.duckcatmine.apocalypse.mobs.IndoorSpawns;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.InteriorSite;
import org.duckcatmine.apocalypse.scenario.city.GeneratorGrid.Base;
import org.duckcatmine.apocalypse.scenario.city.GeneratorGrid.Position;

/** The barrel is both a control panel and, at tier III, the team's native inventory. */
public final class BuildingGenerators implements Listener {
    private final DuckCatApocalypse plugin;
    private final GeneratorGrid grid;
    private final BuildingPower lights;
    private final GeneratorNoise noise;
    private final Set<Base> loaded = new HashSet<>();

    public BuildingGenerators(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        grid = new GeneratorGrid(plugin);
        lights = new BuildingPower(plugin);
        noise = new GeneratorNoise(plugin);
    }

    public void bind(World world) {
        pause();
        loaded.clear();
        grid.bind(world);
    }

    public List<Claim> claims() { return grid.claims(); }
    public boolean overlapsBeacon(Block beacon) { return grid.overlapsBeacon(beacon); }
    public Claim claimAt(Location at) {
        Base base = grid.at(at);
        return base == null ? null : base.claim;
    }

    private boolean member(UUID owner, UUID id) {
        return owner.equals(id) || plugin.teams().sameTeam(owner, id);
    }

    private boolean playing(Player player, Block block) {
        return plugin.scenario().isEnabled() && plugin.clock().running() && player.isOnline() && !player.isDead()
                && player.getGameMode() == GameMode.SURVIVAL && player.getWorld() == block.getWorld()
                && plugin.sessions().isSurvivor(player) && !plugin.sessions().isTransitioning(player) && !plugin.intro().playing(player)
                && block.getLocation().isChunkLoaded()
                && player.getLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= 64;
    }

    private boolean canUse(Player player, Block core, Base base) {
        return base != null && base.loaded() && playing(player, core) && member(base.claim.owner(), player.getUniqueId())
                && core.getType() == Material.BARREL && plugin.placed().isStation(core, ItemRegistry.GENERATOR);
    }

    public boolean mayCraft(Player player, Block core) {
        Base base = grid.core(core);
        return canUse(player, core, base) && base.state.level() >= 2 && powered(base);
    }

    public boolean mayOpen(Player player, Block core) {
        Base base = grid.core(core);
        return canUse(player, core, base) && base.state.level() == 3;
    }

    private boolean powered(Base base) {
        return base.loaded() && base.state.running() && plugin.scenario().isEnabled() && plugin.clock().running()
                && !plugin.renovator().protectedBuilding(plugin.scenario().world(), base.building);
    }

    /** A claimed building uses its own circuit. Outdoors only a live team generator
     * on the same 48-block grid can bridge a blackout. No neighbouring chunks are loaded. */
    public boolean supplied(Block device, UUID owner) {
        Base base = grid.at(device.getLocation());
        if (base != null) return powered(base) && member(base.claim.owner(),owner);
        boolean outage = plugin.threat().eclipse() || plugin.fixtures().powerOffAt(device.getX(), device.getZ());
        if (!outage) return true;
        for (Base nearby : grid.circuit(device))
            if (powered(nearby) && member(nearby.claim.owner(), owner)) return true;
        return false;
    }

    public boolean shelters(World world, InteriorSite site) {
        if (site == null || !plugin.scenario().isScenarioWorld(world) || site.kind().equals("gallery")) return false;
        int x = (site.minX() + site.maxX()) >> 1, z = (site.minZ() + site.maxZ()) >> 1;
        int floor = site.underground() ? Terrain.CITY_Y : site.floorY();
        Base base = grid.at(new Location(world, x, floor + 1, z));
        if (base == null || !powered(base)) return false;
        return site.equals(base.site) || site.underground() && site.minX() >= base.building.minX()
                && site.maxX() <= base.building.maxX() && site.minZ() >= base.building.minZ() && site.maxZ() <= base.building.maxZ();
    }

    /** Called by PlacedBlocks when indexing a loaded chunk. Reconcile the directory with its authoritative marker. */
    public void load(Block core, Placed placed) {
        if (core.getType() != Material.BARREL) {
            if (plugin.placed().isStation(core, ItemRegistry.GENERATOR)) plugin.placed().remove(core);
            grid.forget(core);
            return;
        }
        Base base = grid.register(core, placed.owner());
        if (base == null || base.loaded()) return;
        try {
            base.state = GeneratorState.decode(placed.data());
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Générateur suspendu, données invalides à " + core.getLocation());
            return;
        }
        base.checked = plugin.clock().now();
        loaded.add(base);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLoad(ChunkLoadEvent event) { reconcile(event.getChunk()); }

    public void reconcile(Chunk chunk) {
        for (Base base : grid.in(chunk)) {
            Block core = chunk.getWorld().getBlockAt(base.claim.x(), base.claim.y(), base.claim.z());
            if (core.getType() != Material.BARREL) grid.forget(core);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUnload(ChunkUnloadEvent event) {
        for (Base base : grid.in(event.getChunk())) {
            if (!base.loaded()) continue;
            Block core = event.getWorld().getBlockAt(base.claim.x(), base.claim.y(), base.claim.z());
            settle(core, base, plugin.clock().now());
            disconnect(core, base);
        }
    }

    private void disconnect(Block core, Base base) {
        noise.stop(core);
        lights.power(core, base.building, base.state.level(), false);
        hide(base);
        loaded.remove(base);
        base.state = null;
    }

    private static void hide(Base base) {
        if (base.label != null) base.label.remove();
        if (base.sign != null) base.sign.remove();
        base.label = null;
        base.sign = null;
    }

    private void save(Block core, Base base, GeneratorState next) {
        plugin.placed().put(core, new Placed(ItemRegistry.GENERATOR, base.claim.owner(), next.encode()));
        base.state = next;
    }

    private void settle(Block core, Base base, long now) {
        if (powered(base)) {
            GeneratorState next = base.state.burn(now - base.checked);
            if (!next.equals(base.state)) {
                save(core, base, next);
                if (next.remainingMs() == 0) plugin.events().radio("generator", "generator",
                        "Générateur à court d’essence · X " + core.getX() + " Z " + core.getZ());
            }
        }
        base.checked = now;
    }

    public void tick() {
        if (!plugin.scenario().isEnabled() || !plugin.clock().running()) return;
        World world = plugin.scenario().world();
        long now = plugin.clock().now();
        for (Base base : List.copyOf(loaded)) {
            Claim c = base.claim;
            if (!world.isChunkLoaded(c.x() >> 4, c.z() >> 4)) continue;
            Block core = world.getBlockAt(c.x(), c.y(), c.z());
            if (core.getType() != Material.BARREL || !plugin.placed().isStation(core, ItemRegistry.GENERATOR)) {
                disconnect(core, base);
                if (core.getType() != Material.BARREL) {
                    if (plugin.placed().isStation(core, ItemRegistry.GENERATOR)) plugin.placed().remove(core);
                    grid.forget(core);
                }
                continue;
            }
            settle(core, base, now);
            render(core, base);
            if (powered(base)) noise.tick(core, c.building(), c.owner(), now);
            if (base.state.level() == 3 && core.getState(false) instanceof Barrel barrel)
                for (var viewer : List.copyOf(barrel.getInventory().getViewers()))
                    if (viewer instanceof Player player && !mayOpen(player, core)) player.closeInventory();
        }
    }

    public void pause() {
        lights.clear();
        noise.clear();
        loaded.forEach(BuildingGenerators::hide);
    }

    private void render(Block core, Base base) {
        boolean on = powered(base);
        if (!on) noise.stop(core);
        var tank = base.state;
        lights.power(core, base.building, tank.level(), on);
        if (base.label == null || !base.label.isValid()) {
            base.label = core.getWorld().spawn(core.getLocation().add(.5, 1.18, .5), TextDisplay.class, display -> {
                display.setPersistent(false);
                display.setBillboard(Display.Billboard.CENTER);
                display.setViewRange(.26f);
                display.setShadowed(true);
            });
        }
        String title = switch (tank.level()) {
            case 1 -> "I · Barricades";
            case 2 -> "II · Atelier";
            case 3 -> "III · Coffre fortifié";
            default -> "Générateur";
        };
        int seconds = (tank.remainingMs() + 999) / 1000;
        var line = Component.text(title, NamedTextColor.GOLD).appendNewline().append(Component.text(
                (on ? "Marche" : "Arrêt") + " · " + seconds / 60 + " min " + seconds % 60 + " s", on ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        if (!line.equals(base.label.text())) base.label.text(line);
        if (tank.level() > 0) showTier(core.getWorld(), base, title, on);
    }

    /** Show the upgrade at the entrance. Fuel and time remaining stay on the indoor display. */
    private void showTier(World world, Base base, String title, boolean on) {
        if (base.sign == null || !base.sign.isValid()) {
            var p = base.building;
            var face = BuildingPower.envelope(p);
            var frame = new Frame(new BlueprintCanvas(), p.minX(), p.minZ(), p.width(), p.depth(), p.front());
            int x = frame.worldX(face.entry(), face.front() - 1), z = frame.worldZ(face.entry(), face.front() - 1);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
            base.sign = world.spawn(new Location(world, x + .5, p.floorY() + 3.15, z + .5), TextDisplay.class, sign -> {
                sign.setPersistent(false);
                sign.setBillboard(Display.Billboard.VERTICAL);
                sign.setShadowed(true);
                sign.setViewRange(.45f);
            });
        }
        var text = Component.text((on ? "◆ " : "◇ ") + title, on ? NamedTextColor.GOLD : NamedTextColor.GRAY);
        if (!text.equals(base.sign.text())) base.sign.text(text);
    }

    private String problem(Player player, Block core) {
        if (!playing(player, core) || core.getType() != Material.BARREL || !core.getRelative(BlockFace.DOWN).isSolid()
                || !core.getWorld().getWorldBorder().isInside(core.getLocation())) return "Choisis un sol solide dans Ground Zero.";
        var p = GeneratorGrid.building(core.getWorld(), Position.of(core));
        if (p == null || !IndoorSpawns.sheltered(core.getLocation())) return "Pose le générateur à l’intérieur d’un bâtiment de la ville.";
        if (plugin.renovator().running() || plugin.renovator().protectedBuilding(core.getWorld(), p))
            return "Bâtiment protégé ou en rénovation.";
        if (grid.at(core.getLocation()) != null || plugin.placed().get(core) != null)
            return "Un générateur revendique déjà ce bâtiment.";
        for (Claim claim : plugin.placed().beacons()) {
            if (claim.world().equals(core.getWorld().getName()) && GeneratorGrid.intersects(p, claim.x(), claim.z(), PlacedBlocks.CLAIM_RADIUS)
                    && !claim.owner().equals(player.getUniqueId())) return "Une balise d’un autre propriétaire couvre ce bâtiment.";
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!plugin.items().is(event.getItemInHand(), ItemRegistry.GENERATOR)) return;
        String reason = problem(event.getPlayer(), event.getBlockPlaced());
        if (reason != null) {
            event.setCancelled(true);
            Text.warn(event.getPlayer(), reason);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void installed(BlockPlaceEvent event) {
        if (!event.canBuild() || !plugin.items().is(event.getItemInHand(), ItemRegistry.GENERATOR)) return;
        Block core = event.getBlockPlaced();
        var placed = new Placed(ItemRegistry.GENERATOR, event.getPlayer().getUniqueId(), GeneratorState.EMPTY.encode());
        plugin.placed().put(core, placed);
        load(core, placed);
        Base base = grid.core(core);
        if (base == null) return;
        render(core, base);
        Text.good(event.getPlayer(), "Bâtiment revendiqué pour ton équipe. Clic droit avec un jerrican pour démarrer. Maj + jerrican pour couper ou relancer.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        Block core = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || core == null || !isGenerator(core)) return;
        Player player = event.getPlayer();
        Base base = grid.core(core);
        if (event.getHand() != EquipmentSlot.HAND || !canUse(player, core, base)) {
            event.setCancelled(true);
            return;
        }
        settle(core, base, plugin.clock().now());
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.isEmpty() && !player.isSneaking() && mayOpen(player, core)) return;
        event.setCancelled(true);
        if (hand.isEmpty() && player.isSneaking() && base.state.level() >= 2) {
            if (mayCraft(player, core)) plugin.crafting().openWorkshop(player, core);
            else Text.warn(player, "L’atelier a besoin de courant. Maj + jerrican pour redémarrer.");
            return;
        }
        if (plugin.renovator().protectedBuilding(core.getWorld(), base.building) || plugin.renovator().running()) {
            Text.warn(player, "Bâtiment protégé ou en rénovation.");
            return;
        }
        var previous = base.state;
        GeneratorState next;
        if (hand.isEmpty() || player.isSneaking() && plugin.items().singleCan(hand)) {
            if (previous.remainingMs() == 0) { Text.warn(player, "Réservoir vide. Apporte un jerrican."); return; }
            next = previous.toggle();
        } else if (plugin.items().singleCan(hand)) {
            double fuel = plugin.items().fuel(hand);
            next = previous.fill(fuel);
            if (next.equals(previous)) {
                Text.warn(player, "Jerrican vide ou réservoir plein.");
                return;
            }
            plugin.items().setFuel(hand, fuel - (next.remainingMs() - previous.remainingMs()) / (double) GeneratorState.PER_LITRE);
        } else {
            int tier = nextTier(plugin.items().idOf(hand));
            if (tier == 0 || tier != previous.level() + 1 || hand.getAmount() != 1) {
                Text.info(player, "Utilise le kit du palier suivant, un jerrican ou ta main vide.");
                return;
            }
            if (tier == 1) {
                String error = lights.fortify(core, base.building);
                if (error != null) { Text.warn(player, error); return; }
            }
            next = previous.upgrade(tier);
            hand.setAmount(0);
        }
        save(core, base, next);
        if (!previous.running() && next.running()) plugin.protection().endByPower(player);
        render(core, base);
        player.playSound(core.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_OPEN, .6f, next.running() ? 1.3f : .7f);
        Text.info(player, "Niveau " + next.level() + " · " + (next.running() ? "en marche" : "à l’arrêt")
                + " · " + String.format(java.util.Locale.FRANCE, "%.2f L", next.remainingMs() / (double) GeneratorState.PER_LITRE));
    }

    static int nextTier(String id) {
        if (ItemRegistry.FORTIFY_KIT.equals(id)) return 1;
        if (ItemRegistry.POWER_KIT.equals(id)) return 2;
        if (ItemRegistry.VAULT_KIT.equals(id)) return 3;
        return 0;
    }

    public boolean isGenerator(Block block) {
        return block != null && block.getType() == Material.BARREL && (grid.core(block) != null
                || plugin.placed().isStation(block, ItemRegistry.GENERATOR) || plugin.placed().unreadable(block));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block core = event.getBlock();
        if (!isGenerator(core)) return;
        Base base = grid.core(core);
        Player player = event.getPlayer();
        if (!canUse(player, core, base) || !base.claim.owner().equals(player.getUniqueId()) || !player.isSneaking()
                || base.state.running() || !(core.getState(false) instanceof Barrel barrel)
                || !barrel.getInventory().isEmpty() || !barrel.getInventory().getViewers().isEmpty()) {
            event.setCancelled(true);
            Text.warn(player, "Seul le propriétaire accroupi peut retirer le générateur arrêté, coffre vide et fermé. Carburant et kits seront perdus.");
            return;
        }
        event.setDropItems(false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void removed(BlockBreakEvent event) {
        Block core = event.getBlock();
        if (!isGenerator(core)) return;
        Base base = grid.core(core);
        disconnect(core, base);
        plugin.placed().remove(core);
        grid.forget(core);
        core.getWorld().dropItemNaturally(core.getLocation().add(.5, .5, .5), plugin.items().create(ItemRegistry.GENERATOR, 1));
    }

    public String lightTest(Location base) { return lights.selfTest(base); }
    public String noiseTest(Location base) { return noise.selfTest(base); }
}
