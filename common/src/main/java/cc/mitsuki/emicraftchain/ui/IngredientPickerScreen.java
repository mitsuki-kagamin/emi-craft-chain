package cc.mitsuki.emicraftchain.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Consumer;

/**
 * Lets the user pick which item of a tag-ingredient slot to plan around
 * (e.g. {@code #c:chests} → chest vs trapped_chest vs ender_chest). Choice
 * is stored per (recipe id, slot index) by the caller.
 */
public class IngredientPickerScreen extends Screen {
    private static final int ICON_SIZE = 18;
    private static final int CELL = 22;
    private static final int COLS = 9;

    private final Screen parent;
    private final List<ItemStack> options;
    private final Consumer<ItemStack> onChosen;

    public IngredientPickerScreen(Screen parent,
                                  List<ItemStack> options,
                                  Consumer<ItemStack> onChosen) {
        super(Component.translatable("emi_craft_chain.screen.ingredient_picker.title"));
        this.parent = parent;
        this.options = options;
        this.onChosen = onChosen;
    }

    @Override
    protected void init() {
        Button back = Button.builder(Component.translatable("gui.back"),
                        b -> Minecraft.getInstance().gui.setScreen(parent))
                .bounds(8, this.height - 28, 80, 20).build();
        addRenderableWidget(back);
    }

    private int gridLeft() {
        int gridW = Math.min(options.size(), COLS) * CELL;
        return (this.width - gridW) / 2;
    }

    private int gridTop() {
        return 40;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractBackground(g, mouseX, mouseY, partial);
        EmiPanelStyle.drawPanel(g, 6, 6, this.width - 12, this.height - 12);
        g.fill(7, 7, this.width - 7, 30, EmiPanelStyle.HEADER_BAR);
        // Inset behind the whole option grid.
        int gridW0 = Math.min(options.size(), COLS) * CELL;
        int gridH0 = ((options.size() + COLS - 1) / COLS) * CELL;
        EmiPanelStyle.drawInset(g, gridLeft() - 4, gridTop() - 4, gridW0 + 8, gridH0 + 8);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractRenderState(g, mouseX, mouseY, partial);

        g.centeredText(font, this.title, this.width / 2, 16, EmiPanelStyle.HEADER_TEXT);

        int left = gridLeft();
        int top = gridTop();
        ItemStack hovered = null;
        int hoveredMx = 0, hoveredMy = 0;
        for (int i = 0; i < options.size(); i++) {
            int cx = left + (i % COLS) * CELL;
            int cy = top + (i / COLS) * CELL;
            boolean hover = mouseX >= cx && mouseX < cx + ICON_SIZE
                    && mouseY >= cy && mouseY < cy + ICON_SIZE;
            if (hover) g.fill(cx - 2, cy - 2, cx + ICON_SIZE + 2, cy + ICON_SIZE + 2, 0xFFFFFFFF);
            EmiPanelStyle.drawSlot(g, cx - 1, cy - 1);
            ItemStack opt = options.get(i);
            g.item(opt, cx + 1, cy + 1);
            g.itemDecorations(font, opt, cx + 1, cy + 1);
            if (hover) {
                hovered = opt;
                hoveredMx = mouseX;
                hoveredMy = mouseY;
            }
        }
        if (hovered != null) {
            g.setTooltipForNextFrame(font, hovered, hoveredMx, hoveredMy);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mouseX = event.x();
        double mouseY = event.y();
        int left = gridLeft();
        int top = gridTop();
        for (int i = 0; i < options.size(); i++) {
            int cx = left + (i % COLS) * CELL;
            int cy = top + (i / COLS) * CELL;
            if (mouseX >= cx && mouseX < cx + ICON_SIZE
                    && mouseY >= cy && mouseY < cy + ICON_SIZE) {
                onChosen.accept(options.get(i));
                Minecraft.getInstance().gui.setScreen(parent);
                return true;
            }
        }
        return false;
    }
}
