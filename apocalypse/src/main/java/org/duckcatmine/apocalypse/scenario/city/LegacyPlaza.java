package org.duckcatmine.apocalypse.scenario.city;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Retire the old instructions on first visit. Keep the signs and their wax as world provenance. */
final class LegacyPlaza {
    private LegacyPlaza() {}

    static boolean check(DuckCatApocalypse plugin, World world) {
        var center = plugin.settings().refuge();
        int x = center.centerX(), z = center.centerZ() + 3;
        if (!world.isChunkLoaded((x - 2) >> 4, z >> 4) || !world.isChunkLoaded((x + 2) >> 4, z >> 4)) return false;
        for (int dx : new int[]{-2, 0, 2}) {
            var block = world.getBlockAt(x + dx, Terrain.CITY_Y + 1, z);
            if (block.getType() != Material.SPRUCE_SIGN || block.getRelative(BlockFace.DOWN).getType() != Material.STONE_BRICKS
                    || !(block.getBlockData() instanceof Rotatable r) || r.getRotation() != BlockFace.NORTH
                    || !(block.getState() instanceof Sign sign) || !sign.isWaxed()
                    || plugin.renovator().protectedArea(world, x + dx, z)
                    || !plugin.placed().claimsAt(block.getLocation()).isEmpty()
                    || plugin.placed().get(block) != null || plugin.placed().unreadable(block)) continue;
            var front = sign.getSide(Side.FRONT);
            var revised = replacement(dx, front.lines());
            if (revised.isEmpty()) continue;
            for (int line = 0; line < revised.size(); line++) front.line(line, revised.get(line));
            sign.update(false, false);
        }
        return true;
    }

    /** Exact front-side match including styles. Never rewrite a modified notice or the reverse. */
    static List<Component> replacement(int dx, List<Component> current) {
        if (dx == -2 && current.equals(lines("REFUGE", "Zone sûre", "Morsure = 60 s", "pour l'antidote")))
            return lines("ÉVACUÉ", "Ils ont franchi", "le mur", "cette nuit.");
        if (dx == 0 && current.equals(lines("MORT", "Ton sac reste", "5 minutes là", "où tu tombes")))
            return lines("SILENCE", "Ils entendent", "nos pas.", "Accroupis-toi.");
        if (dx == 2 && current.equals(lines("SORTIR", "Reviens ici puis", "/apocalypse", "leave")))
            return lines("DANGER", "Les infectés", "sont entrés.", "Ne reste pas.");
        return List.of();
    }

    private static List<Component> lines(String title, String second, String third, String fourth) {
        return List.of(Component.text(title, NamedTextColor.DARK_RED), Component.text(second, NamedTextColor.BLACK),
                Component.text(third, NamedTextColor.BLACK), Component.text(fourth, NamedTextColor.BLACK));
    }
}
