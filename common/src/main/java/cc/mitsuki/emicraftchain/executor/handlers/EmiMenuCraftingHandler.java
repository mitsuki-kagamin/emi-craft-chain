package cc.mitsuki.emicraftchain.executor.handlers;

import cc.mitsuki.emicraftchain.EmiCraftChainMod;
import cc.mitsuki.emicraftchain.core.RecipeLookup;
import cc.mitsuki.emicraftchain.executor.CraftHandler;
import cc.mitsuki.emicraftchain.ui.ChainScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Generic executor for any menu EMI can fill a crafting recipe into —
 * e.g. the Sophisticated Backpacks crafting upgrade, whose menu registers
 * its own EMI recipe handler ({@code EmiGridMenuInfo.crafting()}).
 *
 * Everything goes through PF-EMI's public {@code EmiRecipeFiller} handler
 * registry by reflection, so there is no compile-time dependency on EMI and
 * the handler simply never matches when EMI is absent. Handlers registered
 * for vanilla CraftingMenu/InventoryMenu are shadowed by
 * {@link VanillaCraftingHandler}, which is registered first; this handler is
 * the fallback for everything else EMI supports.
 *
 * Placement needs the actual container screen (EMI craft contexts are
 * screen-scoped, and Sophisticated's handler even reopens that screen), so
 * {@link ChainScreens} captures the screen the chain was opened from.
 */
public final class EmiMenuCraftingHandler implements CraftHandler {

    private Object lastHandler;

    // Reflective bindings into PF-EMI, resolved once.
    private static boolean reflectiveTried;
    private static java.lang.reflect.Field fillerHandlersField;
    private static Method emiGetRecipeManager;
    private static Method managerGetRecipe;
    private static Class<?> emiRecipeClass;
    private static Class<?> craftContextClass;
    private static Constructor<?> craftContextCtor;
    private static Object typeFillButton;
    private static Object destinationNone;

    private static boolean initReflective() {
        if (reflectiveTried) {
            return fillerHandlersField != null;
        }
        reflectiveTried = true;
        try {
            Class<?> filler = Class.forName("dev.emi.emi.registry.EmiRecipeFiller");
            fillerHandlersField = filler.getField("handlers");
            Class<?> emiApi = Class.forName("dev.emi.emi.api.EmiApi");
            emiGetRecipeManager = emiApi.getMethod("getRecipeManager");
            Class<?> managerClass = Class.forName("dev.emi.emi.api.recipe.EmiRecipeManager");
            managerGetRecipe = managerClass.getMethod("getRecipe", Identifier.class);
            emiRecipeClass = Class.forName("dev.emi.emi.api.recipe.EmiRecipe");
            craftContextClass = Class.forName("dev.emi.emi.api.recipe.handler.EmiCraftContext");
            Class<?> typeClass = Class.forName("dev.emi.emi.api.recipe.handler.EmiCraftContext$Type");
            Class<?> destinationClass = Class.forName("dev.emi.emi.api.recipe.handler.EmiCraftContext$Destination");
            typeFillButton = typeClass.getField("FILL_BUTTON").get(null);
            destinationNone = destinationClass.getField("NONE").get(null);
            craftContextCtor = craftContextClass.getConstructor(
                    AbstractContainerScreen.class, Class.forName("dev.emi.emi.api.recipe.EmiPlayerInventory"),
                    typeClass, destinationClass, int.class);
            EmiCraftChainMod.LOGGER.info("EMI menu crafting handler bound (EmiRecipeFiller.handlers)");
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            EmiCraftChainMod.LOGGER.info("EMI menu crafting handler unavailable: {}: {}",
                    e.getClass().getSimpleName(), e.getMessage());
            return false;
        }
    }

    private static List<Object> handlersFor(AbstractContainerMenu menu) {
        if (!initReflective()) return List.of();
        try {
            @SuppressWarnings("unchecked")
            Map<Object, List<Object>> map = (Map<Object, List<Object>>) fillerHandlersField.get(null);
            if (map == null) return List.of();
            List<Object> handlers = map.get(menu.getType());
            return handlers == null ? List.of() : new ArrayList<>(handlers);
        } catch (IllegalAccessException | LinkageError e) {
            EmiCraftChainMod.LOGGER.warn("EMI handler registry lookup failed", e);
            return List.of();
        }
    }

    private static Object emiRecipeFor(RecipeHolder<?> holder) {
        if (!initReflective()) return null;
        try {
            Object manager = emiGetRecipeManager.invoke(null);
            if (manager == null) return null;
            return managerGetRecipe.invoke(manager, RecipeLookup.idOf(holder));
        } catch (InvocationTargetException | IllegalAccessException | LinkageError e) {
            EmiCraftChainMod.LOGGER.warn("EMI recipe lookup failed for {}", RecipeLookup.idOf(holder), e);
            return null;
        }
    }

    private static Method findMethod(Object handler, String name, Class<?>... params) {
        try {
            return handler.getClass().getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            // fall through to interface defaults
        }
        for (Class<?> iface : new Class<?>[]{standardHandlerClass(), emiHandlerClass()}) {
            if (iface == null) continue;
            try {
                return iface.getMethod(name, params);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static Class<?> standardHandlerClass() {
        try {
            return Class.forName("dev.emi.emi.api.recipe.handler.StandardRecipeHandler");
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private static Class<?> emiHandlerClass() {
        try {
            return Class.forName("dev.emi.emi.api.recipe.handler.EmiRecipeHandler");
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private Object findHandler(AbstractContainerMenu menu, Object emiRecipe) {
        for (Object handler : handlersFor(menu)) {
            if (emiRecipe == null) return handler;
            try {
                Method supports = findMethod(handler, "supportsRecipe", emiRecipeClass);
                if (supports != null && Boolean.TRUE.equals(supports.invoke(handler, emiRecipe))) {
                    return handler;
                }
            } catch (InvocationTargetException | IllegalAccessException | LinkageError e) {
                EmiCraftChainMod.LOGGER.warn("EMI handler supportsRecipe failed", e);
            }
        }
        return null;
    }

    @Override
    public boolean canHandle(AbstractContainerMenu menu) {
        return !handlersFor(menu).isEmpty();
    }

    @Override
    public void placeIngredients(RecipeHolder<?> recipe, AbstractContainerMenu menu, int crafts) {
        Object emiRecipe = emiRecipeFor(recipe);
        if (emiRecipe == null) {
            EmiCraftChainMod.LOGGER.warn("EMI has no recipe {} to fill via menu {}",
                    RecipeLookup.idOf(recipe), menu.getClass().getName());
            return;
        }
        Object handler = findHandler(menu, emiRecipe);
        if (handler == null) {
            EmiCraftChainMod.LOGGER.warn("No EMI handler for menu {} supports {}",
                    menu.getClass().getName(), RecipeLookup.idOf(recipe));
            return;
        }
        lastHandler = handler;
        AbstractContainerScreen<?> screen = ChainScreens.containerScreenFor(menu);
        if (screen == null) {
            EmiCraftChainMod.LOGGER.warn("No captured container screen for EMI fill of menu {}",
                    menu.getClass().getName());
            return;
        }
        try {
            Method getInventory = findMethod(handler, "getInventory", AbstractContainerScreen.class);
            Object inventory = getInventory == null ? null : getInventory.invoke(handler, screen);
            Object context = craftContextCtor.newInstance(screen, inventory, typeFillButton, destinationNone, crafts);
            Method craft = findMethod(handler, "craft", emiRecipeClass, craftContextClass);
            if (craft == null) {
                EmiCraftChainMod.LOGGER.warn("EMI handler {} has no craft() for menu {}",
                        handler.getClass().getName(), menu.getClass().getName());
                return;
            }
            Object ok = craft.invoke(handler, emiRecipe, context);
            EmiCraftChainMod.LOGGER.info("EMI fill of {} in {} -> {}",
                    RecipeLookup.idOf(recipe), menu.getClass().getSimpleName(), ok);
        } catch (InvocationTargetException e) {
            EmiCraftChainMod.LOGGER.warn("EMI craft failed for {} in {}: {}",
                    RecipeLookup.idOf(recipe), menu.getClass().getName(), e.getCause());
        } catch (ReflectiveOperationException | LinkageError e) {
            EmiCraftChainMod.LOGGER.warn("EMI craft invocation failed for {}", RecipeLookup.idOf(recipe), e);
        }
    }

    @Override
    public int placeToTakeTicks() {
        // Server-backed fills (e.g. Sophisticated's transfer payload) take a
        // few ticks to sync the grid back to the client.
        return 8;
    }

    @Override
    public void takeOutput(AbstractContainerMenu menu, ItemStack expectedOutput, int crafts) {
        Minecraft mc = Minecraft.getInstance();
        MultiPlayerGameMode gm = mc.gameMode;
        Player player = mc.player;
        if (gm == null || player == null) return;
        int slot = outputSlotIndex(menu);
        if (slot < 0) return;
        gm.handleContainerInput(menu.containerId, slot, 0, ContainerInput.QUICK_MOVE, player);
    }

    @Override
    public int outputSlotIndex(AbstractContainerMenu menu) {
        Object handler = lastHandler != null ? lastHandler : findHandler(menu, null);
        if (handler == null) return -1;
        try {
            Method getOutputSlot = findMethod(handler, "getOutputSlot", AbstractContainerMenu.class);
            if (getOutputSlot == null) return -1;
            Object slot = getOutputSlot.invoke(handler, menu);
            return slot instanceof Slot s ? s.index : -1;
        } catch (InvocationTargetException | IllegalAccessException | LinkageError e) {
            EmiCraftChainMod.LOGGER.warn("EMI getOutputSlot failed for {}", menu.getClass().getName(), e);
            return -1;
        }
    }
}
