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

    /** Returns the unpaid remainder, including on an inventory full of legacy cash. */
    public int pay(Inventory inventory, int amount) {
        if (amount <= 0) return 0;
        var next = inventory.getStorageContents();
        int left = credit(next, inventory.getMaxStackSize(), amount);
        if (left != amount) inventory.setStorageContents(next);
        return left;
    }

    public static boolean fits(Inventory inventory, ItemStack goods) {
        int room = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (stack == null || stack.isEmpty()) room += goods.getMaxStackSize();
            else if (stack.isSimilar(goods)) room += Math.max(0, stack.getMaxStackSize() - stack.getAmount());
        }
        return room >= goods.getAmount();
    }

    /** Prepare both sides on copies. Storage entries can be live mirrors of the player's items. */
    Result resell(Inventory seller, int slot, ItemStack expected, int amount, int credit) {
        ItemStack[] next = seller.getStorageContents();
        if (slot < 0 || slot >= next.length || expected == null || expected.isEmpty()
                || !expected.equals(next[slot]) || items.is(expected, CASH)
                || amount <= 0 || amount > expected.getAmount() || credit <= 0) return Result.SOLD_OUT;
        if (expected.getAmount() == amount) next[slot] = null;
        else {
            next[slot] = expected.clone();
            next[slot].setAmount(expected.getAmount() - amount);
        }
        if (credit(next, seller.getMaxStackSize(), credit) != 0) return Result.FULL;
        seller.setStorageContents(next);
        return Result.OK;
    }

    private int credit(ItemStack[] next, int maximum, int credit) {
        ItemStack bill = items.create(CASH, 1);
        int limit = Math.min(maximum, bill.getMaxStackSize());
        int left = credit;
        // Labels and lore changed. Only the authenticated currency ID establishes value.
        // Keep the old item's appearance when filling a stack.
        for (int i = 0; i < next.length && left > 0; i++) {
            ItemStack stack = next[i];
            if (stack == null || !items.is(stack, CASH) || stack.getAmount() >= Math.min(limit, stack.getMaxStackSize())) continue;
            int count = Math.min(left, Math.min(limit, stack.getMaxStackSize()) - stack.getAmount());
            next[i] = stack.clone();
            next[i].setAmount(stack.getAmount() + count);
            left -= count;
        }
        for (int i = 0; i < next.length && left > 0; i++) {
            if (next[i] != null && !next[i].isEmpty()) continue;
            next[i] = bill.clone();
            next[i].setAmount(Math.min(left, limit));
            left -= next[i].getAmount();
        }
        return left;
    }

    /** One purchase of {@code goods} for {@code price} bills out of a stock that the caller reads and writes. */
    public Result buy(Inventory buyer, ItemStack goods, int price, IntSupplier stock, IntConsumer setStock) {
        if (stock.getAsInt() <= 0) return Result.SOLD_OUT;
        Result result = buy(buyer, goods, price);
        if (result == Result.OK) setStock.accept(stock.getAsInt() - 1);
        return result;
    }

    /** Made-to-order equipment has no shared stock. Validate delivery before taking any bills. */
    Result buy(Inventory buyer, ItemStack goods, int price) {
        if (!fits(buyer, goods)) return Result.FULL;
        if (!charge(buyer, price)) return Result.BROKE;
        buyer.addItem(goods);
        return Result.OK;
    }
}
