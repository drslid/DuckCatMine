package org.duckcatmine.apocalypse.economy;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.duckcatmine.apocalypse.items.ItemRegistry;

/**
 * Money is physical: stacks of {@code cash} in the inventory. Every purchase checks stock, space and balance first and
 * changes nothing when one of them fails; it runs on the server thread, so two buyers are served one after the other.
 */
public final class Trade {
    public static final String CASH = "cash";

    public enum Result { OK, SOLD_OUT, BROKE, FULL }

    private final ItemRegistry items;

    public Trade(ItemRegistry items) {
        this.items = items;
    }

    public int balance(Inventory inventory) {
        int total = 0;
        for (ItemStack stack : inventory.getStorageContents()) if (stack != null && items.is(stack, CASH)) total += stack.getAmount();
        return total;
    }

    /** Removes exactly {@code amount} bills, or nothing when the balance is short. */
    public boolean charge(Inventory inventory, int amount) {
        if (amount < 0 || balance(inventory) < amount) return false;
        int left = amount;
        ItemStack[] contents = inventory.getStorageContents();
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || !items.is(stack, CASH)) continue;
            int used = Math.min(left, stack.getAmount());
            left -= used;
            if (stack.getAmount() == used) contents[slot] = null;
            else stack.setAmount(stack.getAmount() - used);
        }
        inventory.setStorageContents(contents);
        return true;
    }

    /** Adds bills, returning what did not fit. */
    public int pay(Inventory inventory, int amount) {
        int left = amount;
        while (left > 0) {
            int part = Math.min(64, left);
            ItemStack bills = items.create(CASH, part);
            int overflow = inventory.addItem(bills).values().stream().mapToInt(ItemStack::getAmount).sum();
            left -= part;
            if (overflow > 0) return overflow + left;
        }
        return 0;
    }

    public static boolean fits(Inventory inventory, ItemStack goods) {
        int room = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (stack == null || stack.isEmpty()) room += goods.getMaxStackSize();
            else if (stack.isSimilar(goods)) room += Math.max(0, stack.getMaxStackSize() - stack.getAmount());
        }
        return room >= goods.getAmount();
    }

    /** One purchase of {@code goods} for {@code price} bills out of a stock that the caller reads and writes. */
    public Result buy(Inventory buyer, ItemStack goods, int price, IntSupplier stock, IntConsumer setStock) {
        if (stock.getAsInt() <= 0) return Result.SOLD_OUT;
        if (!fits(buyer, goods)) return Result.FULL;
        if (balance(buyer) < price) return Result.BROKE;
        if (!charge(buyer, price)) return Result.BROKE;
        buyer.addItem(goods);
        setStock.accept(stock.getAsInt() - 1);
        return Result.OK;
    }
}
