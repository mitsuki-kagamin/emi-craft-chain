package cc.mitsuki.emicraftchain.core;

import cc.mitsuki.emicraftchain.executor.handlers.compat.RefinedStorageReader;
import cc.mitsuki.emicraftchain.executor.handlers.compat.TomsStorageReader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Counts items the player has access to as a destination for crafted output
 * or a source of ingredients:
 *
 *  1. The player's own inventory ({@code player.getInventory()}).
 *  2. The Tom's Simple Storage / Refined Storage network behind the open
 *     terminal, read reflectively (no hard dependency).
 *  3. The storage slots of an open Sophisticated Backpacks menu (reflective
 *     {@code isStorageInventorySlot} check), so items sitting in the open
 *     backpack count as owned. Crafting-grid and upgrade slots are excluded.
 *
 * We otherwise deliberately do NOT walk {@code menu.slots}. The menu wraps the
 * player inventory anyway (so we would double-count), and it also exposes the
 * crafting grid and the recipe-output slot — both of which hold *in-flight*
 * stacks while a craft is in progress. Counting them produced spurious
 * baselines in the executor: PLACE put an output stack in slot 0, baseline
 * captured it, TAKE moved it into the inventory with no change in total →
 * the step looked like it had crafted zero items and stalled.
 */
public class InventoryAnalyzer {

    public int count(ItemStack target) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null) return 0;
        long total = countAvailable(p, p.containerMenu, target.getItem(), target);
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public static long countAvailable(Player player,
                                      AbstractContainerMenu menu,
                                      net.minecraft.world.item.Item item,
                                      ItemStack matchAgainst) {
        long total = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            boolean ok = matchAgainst != null
                    ? ItemStack.isSameItem(s, matchAgainst)
                    : s.getItem() == item;
            if (ok) total += s.getCount();
        }
        if (menu != null) {
            total += TomsStorageReader.countInNetwork(menu, item);
            total += RefinedStorageReader.countInNetwork(menu, item);
            total += countSophisticatedStorage(menu, player, item, matchAgainst);
        }
        return total;
    }

    // --- Open Sophisticated backpack storage, via reflective slot check ---

    private static volatile Class<?> storageMethodClass;
    private static volatile Method isStorageInventorySlotMethod;

    private static long countSophisticatedStorage(AbstractContainerMenu menu, Player player,
                                                  net.minecraft.world.item.Item item,
                                                  ItemStack matchAgainst) {
        Method method = isStorageSlotMethodFor(menu.getClass());
        if (method == null) return 0;
        Inventory inv = player.getInventory();
        long total = 0;
        for (Slot slot : menu.slots) {
            if (slot.container == inv) continue; // already counted via player inventory
            if (!slot.isActive() || !slot.mayPickup(player)) continue;
            boolean storage;
            try {
                storage = Boolean.TRUE.equals(method.invoke(menu, slot.index));
            } catch (InvocationTargetException | IllegalAccessException | LinkageError e) {
                return total;
            }
            if (!storage) continue;
            ItemStack s = slot.getItem();
            if (s.isEmpty()) continue;
            boolean ok = matchAgainst != null
                    ? ItemStack.isSameItem(s, matchAgainst)
                    : s.getItem() == item;
            if (ok) total += s.getCount();
        }
        return total;
    }

    private static Method isStorageSlotMethodFor(Class<?> menuClass) {
        if (menuClass == storageMethodClass) return isStorageInventorySlotMethod;
        Method found = null;
        try {
            found = menuClass.getMethod("isStorageInventorySlot", int.class);
        } catch (NoSuchMethodException | LinkageError ignored) {
            // Not a Sophisticated storage menu.
        }
        storageMethodClass = menuClass;
        isStorageInventorySlotMethod = found;
        return found;
    }
}
