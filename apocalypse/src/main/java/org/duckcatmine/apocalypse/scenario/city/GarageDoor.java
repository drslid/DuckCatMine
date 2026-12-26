package org.duckcatmine.apocalypse.scenario.city;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.FaceAttachable.AttachedFace;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.perception.PersonalNoise;
import org.duckcatmine.apocalypse.scenario.city.CityLayout.Placement;
import org.duckcatmine.apocalypse.scenario.city.StructureLibrary.Garage;

/** Retrofit the original three-wide shutter on a loaded pavilion. A hole alone is never an open door. */
record GarageDoor(Placement house, Garage garage, Frame frame) {
    static final Material BUTTON = Material.STONE_BUTTON;
    private static final byte CLOSED = 1, OPEN = 2;

    GarageDoor(Placement p, Garage garage) {
        this(p, garage, new Frame(null, p.minX(), p.minZ(), p.width(), p.depth(), p.front()));
    }

    private Block at(World world, int u, int h, int depth) {
        int x = garage.mirrored() ? 14 - u : u;
        int z = garage.front() + depth;
        return world.getBlockAt(frame.worldX(x, z), house.floorY() + h, frame.worldZ(x, z));
    }

    boolean inside(Location feet) {
        return EclipseRoom.at(house, feet.getBlockX(), feet.getBlockY(), feet.getBlockZ(), garage) == EclipseRoom.INSIDE
                && feet.getY() >= house.floorY() + 1 && feet.getY() < house.floorY() + 4;
    }

    private NamespacedKey key(DuckCatApocalypse plugin) {
        return new NamespacedKey(plugin, "garage_" + house.minX() + "_" + house.minZ());
    }

    private List<Block> shutter(World world) {
        var blocks = new ArrayList<Block>(9);
        for (int h = 1; h <= 3; h++)
            for (int u = 10; u <= 12; u++) blocks.add(at(world, u, h, 0));
        return blocks;
    }

    private boolean ready(DuckCatApocalypse plugin, Player player, List<Block> blocks, boolean open) {
        for (Block b : blocks) {
            Material expected = open ? Material.AIR : b.getY() == house.floorY() + 3 ? Material.GLASS_PANE : Material.IRON_BLOCK;
            if (b.getType() != expected || !HomeRepairs.untouched(plugin, b) || !plugin.teams().mayAlterClaim(player, b)
                    || b.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()) return false;
        }
        return true;
    }

    static void install(DuckCatApocalypse plugin, World world, Placement p) {
        if (!HomeRepairs.porch(p)) return;
        Garage garage = StructureLibrary.garage(p.seed());
        if (garage == null || HomeRepairs.protectedBuilding(plugin, world, p)) return;
        new GarageDoor(p, garage).install(plugin, world);
    }

    private void install(DuckCatApocalypse plugin, World world) {
        Block button = at(world, 12, 2, 1), wall = at(world, 13, 2, 1);
        var data = button.getChunk().getPersistentDataContainer();
        if (data.has(key(plugin)) || !button.isEmpty() || !wall.getType().isOccluding()
                || !HomeRepairs.untouched(plugin, button) || !HomeRepairs.untouched(plugin, wall)
                || !ready(plugin, null, shutter(world), false)) return;
        Switch control = (Switch) BUTTON.createBlockData();
        control.setAttachedFace(AttachedFace.WALL);
        control.setFacing(wall.getFace(button));
        button.setBlockData(control, false);
        data.set(key(plugin), PersistentDataType.BYTE, CLOSED);
    }

    static void use(DuckCatApocalypse plugin, PlayerInteractEvent event, Block button) {
        World world = button.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !plugin.scenario().generatedCity()) return;
        for (Placement p : CityLayout.of(world).placementsAt(button.getX(), button.getZ())) {
            if (!HomeRepairs.porch(p)) continue;
            Garage garage = StructureLibrary.garage(p.seed());
            if (garage == null) continue;
            GarageDoor door = new GarageDoor(p, garage);
            if (!door.at(world, 12, 2, 1).equals(button)
                    || !button.getChunk().getPersistentDataContainer().has(door.key(plugin), PersistentDataType.BYTE)) continue;
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (!plugin.sessions().canAssist(player) || player.hasCooldown(BUTTON)) return;
            if (!door.inside(player.getLocation())) {
                Text.warn(player, "Commande accessible depuis l’intérieur du garage.");
                return;
            }
            if (!HomeRepairs.loaded(p, world::isChunkLoaded) || plugin.renovator().running()
                    || plugin.renovator().protectedBuilding(world, p) || !door.toggle(plugin, player, button)) {
                Text.warn(player, "Garage bloqué · vérifie le passage, la porte et les droits d’accès.");
                return;
            }
            player.setCooldown(BUTTON, 15);
            plugin.noise().emit(button.getLocation(), 18, player, PersonalNoise.Kind.DOOR);
            return;
        }
    }

    private boolean toggle(DuckCatApocalypse plugin, Player player, Block button) {
        World world = button.getWorld();
        var data = button.getChunk().getPersistentDataContainer();
        byte state = data.getOrDefault(key(plugin), PersistentDataType.BYTE, (byte) 0);
        Block wall = at(world, 13, 2, 1);
        if (state != CLOSED && state != OPEN || button.getType() != BUTTON
                || !(button.getBlockData() instanceof Switch control) || control.getAttachedFace() != AttachedFace.WALL
                || control.getFacing() != wall.getFace(button) || !wall.getType().isOccluding()
                || !HomeRepairs.untouched(plugin, button) || !HomeRepairs.untouched(plugin, wall)
                || !plugin.teams().mayAlterClaim(player, button) || !plugin.teams().mayAlterClaim(player, wall)) return false;
        var blocks = shutter(world);
        boolean closing = state == OPEN;
        if (!ready(plugin, player, blocks, closing)) return false;
        if (closing) {
            var box = BoundingBox.of(blocks.getFirst(), blocks.getLast());
            if (!world.getNearbyEntities(box, e -> e instanceof LivingEntity || e instanceof org.bukkit.entity.Vehicle).isEmpty())
                return false;
            for (Block b : blocks.subList(0, 3))
                if (plugin.vehicles().occupiesColumn(b.getLocation().add(.5, 0, .5), 3)) return false;
        }
        var glass = B.pane(Material.GLASS_PANE, house.front().getModZ() != 0);
        for (Block b : blocks) {
            if (!closing) b.setType(Material.AIR, false);
            else if (b.getY() == house.floorY() + 3) b.setBlockData(glass, false);
            else b.setType(Material.IRON_BLOCK, false);
        }
        data.set(key(plugin), PersistentDataType.BYTE, closing ? CLOSED : OPEN);
        world.playSound(button.getLocation(), closing ? Sound.BLOCK_IRON_DOOR_CLOSE : Sound.BLOCK_IRON_DOOR_OPEN, 1, .6f);
        return true;
    }

    static String trial(DuckCatApocalypse plugin, Location at) {
        if (!StructureLibrary.bundledHouses()) return "Modèles personnalisés conservés";
        var seen = new java.util.HashSet<String>();
        for (int seed = 0; seed < 512 && seen.size() < 9; seed++) {
            if (!seen.add(Pavilions.model(seed, Structures.CURRENT))) continue;
            for (var face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                Placement p = new Placement(CityLayout.Kind.HOUSE_LARGE, at.getBlockX() - 7, at.getBlockZ() - 7,
                        15, 14, face, seed, at.getBlockY());
                new GarageDoor(p, StructureLibrary.garage(seed)).exercise(plugin, at.getWorld());
            }
        }
        if (seen.size() != 9) throw new IllegalStateException("Pavillons manquants");
        return "9 pavillons × 4 orientations, bouton intérieur, passage occupé et fermeture";
    }

    private void exercise(DuckCatApocalypse plugin, World world) {
        var plan = BuildingUpgrade.reference(house, CityLayout.of(world), Structures.CURRENT);
        Block button = at(world, 12, 2, 1), wall = at(world, 13, 2, 1);
        var blocks = shutter(world);
        var all = new ArrayList<>(blocks);
        all.add(wall);
        all.add(button);
        var data = button.getChunk().getPersistentDataContainer();
        if (data.has(key(plugin)) || all.stream().anyMatch(b -> !b.isEmpty() || !HomeRepairs.untouched(plugin, b)))
            throw new IllegalStateException("Zone de test de garage occupée");
        try {
            for (Block b : all) {
                var state = plan.blocks.get(new BlueprintCanvas.Pos(b.getX(), b.getY(), b.getZ()));
                if (state != null) b.setBlockData(state, false);
            }
            install(plugin, world);
            if (!toggle(plugin, null, button) || !blocks.stream().allMatch(Block::isEmpty))
                throw new IllegalStateException("Ouverture impossible " + house + " mur " + wall.getType() + " bouton " + button.getType());
            Block center = blocks.get(1);
            var occupant = world.spawn(center.getLocation().add(.5, 0, .5), org.bukkit.entity.ArmorStand.class);
            try {
                if (toggle(plugin, null, button)) throw new IllegalStateException("Seuil occupé refermé");
            } finally { occupant.remove(); }
            center.setType(Material.STONE, false);
            if (toggle(plugin, null, button) || !blocks.getFirst().isEmpty() || center.getType() != Material.STONE)
                throw new IllegalStateException("Obstacle écrasé");
            center.setType(Material.AIR, false);
            if (!toggle(plugin, null, button) || !ready(plugin, null, blocks, false))
                throw new IllegalStateException("Fermeture impossible " + house);
        } finally {
            data.remove(key(plugin));
            all.forEach(b -> b.setType(Material.AIR, false));
        }
    }
}
