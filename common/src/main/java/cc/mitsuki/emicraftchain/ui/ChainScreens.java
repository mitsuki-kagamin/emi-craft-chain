package cc.mitsuki.emicraftchain.ui;

import cc.mitsuki.emicraftchain.core.InventoryAnalyzer;
import cc.mitsuki.emicraftchain.core.PreferenceManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Single entry point for opening the chain tree screen. The analyzer and the
 * preference manager are kept as process-wide singletons so the user's recipe
 * choices survive across openings (still in-memory only — disk persistence
 * is a follow-up).
 */
public final class ChainScreens {
    private static final InventoryAnalyzer INVENTORY = new InventoryAnalyzer();
    private static final PreferenceManager PREFS = new PreferenceManager();

    /**
     * Container screen the chain was last opened from. EMI craft contexts are
     * screen-scoped (and Sophisticated's handler reopens that screen to fill
     * its grid), so the generic EMI executor needs the real screen instance,
     * not the tree screen that replaces it.
     */
    private static AbstractContainerScreen<?> lastContainerScreen;

    private ChainScreens() {}

    /** Shared preferences, also read by executors that pick tag ingredients. */
    public static PreferenceManager prefs() {
        return PREFS;
    }

    public static void openTreeFor(ItemStack output) {
        int qty = Math.max(1, output.getCount());
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> containerScreen
                && mc.player != null && containerScreen.getMenu() == mc.player.containerMenu) {
            lastContainerScreen = containerScreen;
        }
        mc.gui.setScreen(new RecipeTreeScreen(output, qty, INVENTORY, PREFS));
    }

    /** The captured container screen for {@code menu}, or the current one if it matches. */
    public static AbstractContainerScreen<?> containerScreenFor(AbstractContainerMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> current
                && current.getMenu() == menu) {
            return current;
        }
        if (lastContainerScreen != null && lastContainerScreen.getMenu() == menu) {
            return lastContainerScreen;
        }
        return null;
    }
}
