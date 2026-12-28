package cc.mitsuki.emicraftchain.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Flat-colour approximation of EMI's default (vanilla-style) window look:
 * light-grey panel with a bevelled border, inset areas and vanilla slot
 * bevels, dark text. Used by the chain tree and picker screens so they sit
 * comfortably next to EMI's recipe screen instead of looking like a debug UI.
 */
public final class EmiPanelStyle {
    public static final int PANEL = 0xFFC6C6C6;
    public static final int PANEL_BORDER_LIGHT = 0xFFFFFFFF;
    public static final int PANEL_BORDER_DARK = 0xFF555555;
    public static final int INSET_BG = 0xFFE4E4E4;
    public static final int SLOT_BG = 0xFF8B8B8B;
    public static final int SLOT_SHADOW = 0xFF373737;
    public static final int TEXT = 0xFF222222;
    public static final int TEXT_MUTED = 0xFF555555;
    /** Dark header strip like EMI's recipe-screen category bar. */
    public static final int HEADER_BAR = 0xFF3B3B3B;
    public static final int HEADER_TEXT = 0xFFFFFFFF;

    private EmiPanelStyle() {}

    /** Full window panel with vanilla-style bevelled border. */
    public static void drawPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        // Top/left highlight, bottom/right shadow.
        g.fill(x, y, x + w, y + 1, PANEL_BORDER_LIGHT);
        g.fill(x, y, x + 1, y + h, PANEL_BORDER_LIGHT);
        g.fill(x, y + h - 1, x + w, y + h, PANEL_BORDER_DARK);
        g.fill(x + w - 1, y, x + w, y + h, PANEL_BORDER_DARK);
    }

    /** Recessed inner area (tree list, sidebar). */
    public static void drawInset(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, INSET_BG);
        g.fill(x, y, x + w, y + 1, SLOT_SHADOW);
        g.fill(x, y, x + 1, y + h, SLOT_SHADOW);
        g.fill(x, y + h - 1, x + w, y + h, PANEL_BORDER_LIGHT);
        g.fill(x + w - 1, y, x + w, y + h, PANEL_BORDER_LIGHT);
    }

    /** One 18x18 vanilla-style item slot, bevelled like container slots. */
    public static void drawSlot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BG);
        g.fill(x, y, x + 18, y + 1, SLOT_SHADOW);
        g.fill(x, y, x + 1, y + 18, SLOT_SHADOW);
        g.fill(x, y + 17, x + 18, y + 18, PANEL_BORDER_LIGHT);
        g.fill(x + 17, y, x + 18, y + 18, PANEL_BORDER_LIGHT);
    }
}
