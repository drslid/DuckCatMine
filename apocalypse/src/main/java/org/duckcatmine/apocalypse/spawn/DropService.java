package org.duckcatmine.apocalypse.spawn;

import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.duckcatmine.apocalypse.DuckCatApocalypse;

/** Only a fresh life can receive a pocket item. The old starter tables are never consulted. */
public final class DropService {
    enum Pocket { EMPTY, SHOVEL, PICKAXE, AXE, KNIFE }

    private final DuckCatApocalypse plugin;

    public DropService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
    }

    static Pocket pocket(double chance, double roll) {
        if (chance <= 0 || roll >= chance) return Pocket.EMPTY;
        return switch ((int) (4 * roll / chance)) {
            case 0 -> Pocket.SHOVEL;
            case 1 -> Pocket.PICKAXE;
            case 2 -> Pocket.AXE;
            default -> Pocket.KNIFE;
        };
    }

    private ItemStack item(Pocket pocket) {
        return switch (pocket) {
            case EMPTY -> null;
            case SHOVEL -> ItemStack.of(Material.STONE_SHOVEL);
            case PICKAXE -> ItemStack.of(Material.STONE_PICKAXE);
            case AXE -> ItemStack.of(Material.STONE_AXE);
            case KNIFE -> {
                // Use the existing fragile blade so durability, identification and repairs stay consistent.
                ItemStack knife = plugin.items().create("blade", 1);
                knife.editMeta(meta -> meta.displayName(Component.text("Couteau de cuisine", NamedTextColor.WHITE)));
                yield knife;
            }
        };
    }

    /** Called after resetForNewLife, immediately before markApplied persists the inventory and run together. */
    public void start(Player player, String run) {
        var data = player.getPersistentDataContainer();
        if (run.equals(data.get(plugin.keys().starterKitRun, PersistentDataType.STRING))) return;
        var random = ThreadLocalRandom.current();
        ItemStack tool = item(pocket(plugin.settings().play().spawn().toolChance(), random.nextDouble()));
        if (tool != null) player.getInventory().setItem(0, tool);
        data.set(plugin.keys().starterKitRun, PersistentDataType.STRING, run);
    }

    public String trial() {
        var tools = java.util.EnumSet.noneOf(Material.class);
        for (int i = 0; i < 8; i++) {
            ItemStack stack = item(pocket(.5, (i + .5) / 8));
            if (i >= 4) {
                if (stack != null) throw new IllegalStateException("Objet donné malgré un tirage vide");
            } else {
                if (stack == null || stack.getAmount() != 1) throw new IllegalStateException("Objet de départ invalide");
                if (i == 3 && !plugin.items().is(stack, "blade")) throw new IllegalStateException("Couteau non identifié");
                if (i < 3) tools.add(stack.getType());
            }
        }
        if (!tools.equals(java.util.EnumSet.of(Material.STONE_SHOVEL, Material.STONE_PICKAXE, Material.STONE_AXE)))
            throw new IllegalStateException("Outils inattendus");
        return "Mains vides ou un seul outil, pelle, pioche, hache ou couteau";
    }
}
