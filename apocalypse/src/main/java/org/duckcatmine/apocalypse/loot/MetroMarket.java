package org.duckcatmine.apocalypse.loot;

import java.util.List;
import org.bukkit.Material;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.items.ItemRegistry;

/** A station carries essential supplies at fixed prices. Only the original rare cabinet draws random lots. */
public enum MetroMarket {
    RARE("Butin rare", Material.MAGENTA_CONCRETE, 0xFF00FF),
    WATER("Eau", Material.LIGHT_BLUE_CONCRETE, 0x48C8FF, new Product(ItemRegistry.WATER, 4, 5)),
    FOOD("Rations", Material.LIME_CONCRETE, 0xA6E64A, new Product(ItemRegistry.RATION, 7, 5)),
    AID("Dépannage", Material.PINK_CONCRETE, 0xFF83AA, new Product(ItemRegistry.BANDAGE, 7, 3),
            new Product(ItemRegistry.SMOKE_FLARE, 10, 2), new Product(ItemRegistry.STIMULANT, 12, 2));

    record Product(String item, int price, int capacity) {}

    private final String title;
    private final Material color;
    private final int rgb;
    private final List<Product> products;

    MetroMarket(String title, Material color, int rgb, Product... products) {
        this.title = title;
        this.color = color;
        this.rgb = rgb;
        this.products = List.of(products);
    }

    public String title() { return title; }
    public Material color() { return color; }
    public int rgb() { return rgb; }
    List<Product> products() { return products; }

    /** Zero means that this item does not belong to this particular dispenser. */
    public int price(String id) {
        if (id == null) return 0;
        if (this == RARE) return ApocalypseConfig.RARE_ITEMS.contains("apocalypse:" + id) ? MetroDispenser.PRICE : 0;
        for (var product : products) if (product.item().equals(id)) return product.price();
        return 0;
    }

    public String priceLabel() {
        if (this == RARE) return MetroDispenser.PRICE + " $ / lot";
        int low = products.getFirst().price(), high = products.getLast().price();
        return (low == high ? Integer.toString(low) : low + "–" + high) + " $";
    }
}
