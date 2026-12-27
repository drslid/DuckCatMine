package org.duckcatmine.apocalypse.economy;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.economy.ResalePrices.Price;
import org.duckcatmine.apocalypse.scenario.city.ResaleSites.Site;

/** The player keeps the actual stack until confirmation. Every icon is an inert, untagged preview. */
final class ResaleMenu implements InventoryHolder {
    static final int LESS = 10, ONE = 11, MORE = 12, ALL = 13, CONFIRM = 15, CANCEL = 22;
    final Site site;
    final UUID owner, world;
    final int epoch;
    final String run;
    private final Inventory inventory;
    private Quote quote;

    record Quote(int slot, ItemStack expected, Price rate, int amount, long expires, boolean manual) {
        int maximum() { return rate.saleAmount(expected.getAmount()); }
        int payout() { return rate.payout(amount); }
        Quote adjust(int button) {
            int amount = switch (button) {
                case LESS -> Math.max(rate.lot(), this.amount - rate.lot());
                case MORE -> Math.min(maximum(), this.amount + rate.lot());
                case ALL -> maximum();
                case ONE -> rate.lot();
                default -> this.amount;
            };
            return new Quote(slot, expected, rate, amount, expires, manual);
        }
    }

    ResaleMenu(Site site, UUID owner, UUID world, int epoch, String run, int balance) {
        this.site = site;
        this.owner = owner;
        this.world = world;
        this.epoch = epoch;
        this.run = run;
        inventory = Bukkit.createInventory(this, 27, Component.text("Le Receleur · Revente", NamedTextColor.DARK_GREEN));
        reset(balance, "Choisis un objet dans ton sac");
    }

    @Override public Inventory getInventory() { return inventory; }

    Quote takeQuote() {
        Quote current = quote;
        quote = null;
        return current;
    }

    void reset(int balance, String hint) {
        quote = null;
        background(balance);
        inventory.setItem(11, button(Material.CHEST, "Clic gauche · Un lot", NamedTextColor.YELLOW,
                "Sélectionne un objet de ton inventaire.", "Tu peux ensuite ajuster la quantité."));
        inventory.setItem(13, button(Material.BARREL, "Clic droit · Toute la pile", NamedTextColor.YELLOW,
                "Tu gardes les unités en trop.", "Retire les objets équipés avant de les vendre."));
        inventory.setItem(15, button(Material.GOLD_NUGGET, "Paiement en pièces", NamedTextColor.GREEN,
                "Vérifie le prix avant de confirmer.", "Les pièces doivent tenir dans ton sac."));
        inventory.setItem(18, button(Material.GOLD_INGOT, "Prix des lingots", NamedTextColor.GOLD,
                "Cuivre · " + ResalePrices.COPPER + " $", "Fer · " + ResalePrices.IRON + " $",
                "Or · " + ResalePrices.GOLD + " $", "Netherite · " + ResalePrices.NETHERITE + " $",
                "Une pépite d’or vaut " + ResalePrices.GOLD_NUGGET + " $.",
                "Un bloc vaut neuf lingots."));
        inventory.setItem(22, button(Material.WRITABLE_BOOK, hint, NamedTextColor.AQUA, "Ferme le menu pour quitter le guichet."));
    }

    private void background(int balance) {
        var glass = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, glass);
        inventory.setItem(4, button(Material.PAPER, "Ton argent · " + balance + " $", NamedTextColor.GOLD,
                site.name(), "Le Receleur paie en pièces de Ground Zero."));
    }

    void show(Quote q, int balance) {
        quote = q;
        background(balance);
        int unit = q.rate.lot();
        int remaining = q.expected.getAmount() - q.amount;
        var preview = button(q.expected.getType(), "Objet sélectionné", NamedTextColor.WHITE,
                "Lot de " + unit + " pour " + q.rate.price() + " $", "Après la vente · " + remaining + " dans cette case");
        preview.editMeta(meta -> meta.displayName(q.expected.effectiveName()));
        var model = q.expected.getData(DataComponentTypes.ITEM_MODEL);
        if (model != null) preview.setData(DataComponentTypes.ITEM_MODEL, model);
        inventory.setItem(4, preview);
        if (q.amount > unit) inventory.setItem(LESS, button(Material.RED_DYE, "− " + unit, NamedTextColor.RED));
        inventory.setItem(ONE, button(Material.CHEST, "Un lot · " + unit, NamedTextColor.YELLOW,
                "Prix du lot · " + q.rate.price() + " $"));
        if (q.amount < q.maximum()) inventory.setItem(MORE, button(Material.LIME_DYE, "+ " + unit, NamedTextColor.GREEN));
        inventory.setItem(ALL, button(Material.BARREL, "Maximum · " + q.maximum(), NamedTextColor.YELLOW,
                "Total · " + q.rate.payout(q.maximum()) + " $"));
        inventory.setItem(CONFIRM, button(Material.EMERALD_BLOCK, "Vendre " + q.amount + " pour " + q.payout() + " $",
                NamedTextColor.GREEN, "Solde après vente · " + (balance + q.payout()) + " $",
                q.manual ? "Tu perdras le bonus de ce manuel." : "La vente est définitive.",
                "Clic gauche pour confirmer."));
        inventory.setItem(CANCEL, button(Material.RED_STAINED_GLASS_PANE, "Annuler", NamedTextColor.RED,
                "Tu gardes toute la pile."));
    }

    private static ItemStack button(Material type, String label, NamedTextColor color, String... lines) {
        ItemStack item = ItemStack.of(type);
        item.editMeta(meta -> {
            meta.displayName(Component.text(label, color).decoration(TextDecoration.ITALIC, false));
            var lore = new ArrayList<Component>();
            for (String line : lines)
                lore.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
        });
        return item;
    }
}
