package cc.mitsuki.emicraftchain.ui;

import cc.mitsuki.emicraftchain.core.CraftPlanner;
import cc.mitsuki.emicraftchain.core.InventoryAnalyzer;
import cc.mitsuki.emicraftchain.core.ItemId;
import cc.mitsuki.emicraftchain.core.NodeStatus;
import cc.mitsuki.emicraftchain.core.PreferenceManager;
import cc.mitsuki.emicraftchain.core.RecipeLookup;
import cc.mitsuki.emicraftchain.core.RecipeNode;
import cc.mitsuki.emicraftchain.core.RecipeTreeBuilder;
import cc.mitsuki.emicraftchain.executor.CraftExecutor;
import cc.mitsuki.emicraftchain.executor.CraftHandlerRegistry;
import cc.mitsuki.emicraftchain.hud.PinnedFarmList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * Tree screen — owns the target stack and desired quantity, rebuilds on demand.
 *
 * Layout:
 *   ┌───────────────────────────────────────────────────────────┐
 *   │  title                              Qty: [__] [Stack]     │  HEADER
 *   ├──────────────────────────────────────────┬────────────────┤
 *   │  tree (clipped + scrollbar)              │  base resources│
 *   ├──────────────────────────────────────────┴────────────────┤
 *   │  [Execute][Abort]   status   [Dump][Reset] [Done]         │  ACTION
 *   └───────────────────────────────────────────────────────────┘
 */
public class RecipeTreeScreen extends Screen {
    private static final int ROW_HEIGHT = 24;
    private static final int INDENT = 16;
    private static final int HEADER_HEIGHT = 32;
    private static final int ACTION_BAR_HEIGHT = 32;
    private static final int SIDEBAR_WIDTH = 190;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int STRIPE_WIDTH = 3;
    private static final int TRI_WIDTH = 10;
    private static final int ICON_OFFSET = STRIPE_WIDTH + 2 + TRI_WIDTH;
    private static final int ICON_SIZE = 16;
    private static final int TEXT_OFFSET = ICON_OFFSET + ICON_SIZE + 4;
    private static final int ALT_INDICATOR_X_OFFSET = 160;
    private static final int ALT_INDICATOR_WIDTH = 32;
    private static final int TAG_INDICATOR_X_OFFSET = 196;
    private static final int TAG_INDICATOR_WIDTH = 22;
    private static final int TREE_LEFT = 12;

    private final ItemStack targetStack;
    private final InventoryAnalyzer inventory;
    private final PreferenceManager prefs;

    private int quantity;
    private RecipeNode root;
    private final List<Row> rows = new ArrayList<>();
    private int scroll;
    private boolean draggingScrollbar;

    private EditBox quantityBox;
    private Button executeButton;
    private Button abortButton;
    private Component statusLine = Component.empty();
    private CraftExecutor.State lastObservedState;

    public RecipeTreeScreen(ItemStack targetStack, int quantity,
                            InventoryAnalyzer inventory, PreferenceManager prefs) {
        super(Component.translatable("emi_craft_chain.screen.tree.title"));
        this.targetStack = targetStack;
        this.inventory = inventory;
        this.prefs = prefs;
        this.quantity = Math.max(1, quantity);
    }

    private record Row(RecipeNode node, int depth) {}

    @Override
    protected void init() {
        rebuildTree();

        // Header: quantity controls on the right
        int qxRight = this.width - 12;
        Button stack = Button.builder(Component.translatable("emi_craft_chain.button.stack"),
                        b -> setQuantity(targetStack.getMaxStackSize()))
                .bounds(qxRight - 50, 8, 50, 18).build();
        quantityBox = new EditBox(this.font, qxRight - 50 - 4 - 50, 8, 50, 18,
                Component.translatable("emi_craft_chain.screen.tree.quantity"));
        quantityBox.setValue(String.valueOf(quantity));
        // EditBox lost setFilter in 26.x: cap the length, non-digits are ignored by onQuantityChanged.
        quantityBox.setMaxLength(5);
        quantityBox.setResponder(this::onQuantityChanged);
        addRenderableWidget(quantityBox);
        addRenderableWidget(stack);

        // Action bar
        int y = this.height - ACTION_BAR_HEIGHT + 6;
        executeButton = Button.builder(Component.translatable("emi_craft_chain.button.execute"),
                        b -> startExecution())
                .bounds(8, y, 88, 20).build();
        abortButton = Button.builder(Component.translatable("emi_craft_chain.button.abort"),
                        b -> CraftExecutor.cancel())
                .bounds(100, y, 60, 20).build();
        Button pin = Button.builder(Component.translatable("emi_craft_chain.button.pin"),
                        b -> PinnedFarmList.set(CraftPlanner.baseResources(root)))
                .bounds(164, y, 70, 20).build();
        Button clearPin = Button.builder(Component.translatable("emi_craft_chain.button.clear_pin"),
                        b -> PinnedFarmList.clear())
                .bounds(238, y, 70, 20).build();
        Button dump = Button.builder(Component.translatable("emi_craft_chain.button.dump"),
                        b -> RecipeLookup.dumpDebug(targetStack))
                .bounds(this.width - 200, y, 50, 20).build();
        Button resetPrefs = Button.builder(Component.translatable("emi_craft_chain.button.reset_prefs"),
                        b -> { prefs.clear(); rebuildTree(); })
                .bounds(this.width - 146, y, 70, 20).build();
        Button close = Button.builder(Component.translatable("gui.done"), b -> this.onClose())
                .bounds(this.width - 72, y, 64, 20).build();
        addRenderableWidget(executeButton);
        addRenderableWidget(abortButton);
        addRenderableWidget(pin);
        addRenderableWidget(clearPin);
        addRenderableWidget(dump);
        addRenderableWidget(resetPrefs);
        addRenderableWidget(close);

        refreshButtons();
    }

    public void setQuantity(int q) {
        quantity = Math.max(1, Math.min(99999, q));
        if (quantityBox != null) quantityBox.setValue(String.valueOf(quantity));
        rebuildTree();
    }

    private void onQuantityChanged(String text) {
        if (text.isEmpty()) return;
        try {
            int q = Integer.parseInt(text);
            if (q < 1) return;
            quantity = q;
            rebuildTree();
        } catch (NumberFormatException ignored) {}
    }

    public void rebuildTree() {
        root = new RecipeTreeBuilder(inventory, prefs).build(targetStack, quantity);
        rebuildRows();
        clampScroll();
    }

    private void rebuildRows() {
        rows.clear();
        appendRow(root, 0);
    }

    private void appendRow(RecipeNode node, int depth) {
        rows.add(new Row(node, depth));
        if (!node.expanded) return;
        for (RecipeNode c : node.children) appendRow(c, depth + 1);
    }

    private void startExecution() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (CraftHandlerRegistry.find(player.containerMenu).isEmpty()) {
            statusLine = Component.translatable("emi_craft_chain.executor.error.no_handler");
            return;
        }
        var steps = CraftPlanner.steps(root);
        if (steps.isEmpty()) {
            statusLine = Component.translatable("emi_craft_chain.executor.error.nothing_to_craft");
            return;
        }
        CraftExecutor.start(steps);
        statusLine = Component.empty();
        lastObservedState = CraftExecutor.State.PLACING;
    }

    private void refreshButtons() {
        CraftExecutor active = CraftExecutor.active();
        boolean running = active != null && active.isRunning();
        executeButton.active = !running;
        abortButton.active = running;
    }

    /** Detects running→terminal transition and refreshes tree once. */
    private void observeExecutor() {
        CraftExecutor active = CraftExecutor.active();
        if (active == null) return;

        CraftExecutor.State now = active.state();
        boolean wasRunning = lastObservedState != null
                && lastObservedState != CraftExecutor.State.DONE
                && lastObservedState != CraftExecutor.State.ABORTED;
        boolean isTerminal = now == CraftExecutor.State.DONE
                || now == CraftExecutor.State.ABORTED;

        if (wasRunning && isTerminal) {
            if (now == CraftExecutor.State.DONE) {
                statusLine = Component.translatable("emi_craft_chain.executor.done");
            } else if (active.error() != null) {
                statusLine = active.error();
            } else {
                statusLine = Component.translatable("emi_craft_chain.executor.aborted");
            }
            rebuildTree();
        }
        lastObservedState = now;
    }

    // ─────────────────────────────────────────────────────────────── rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        observeExecutor();
        if (root != null) root.refreshCounts(inventory);

        super.extractRenderState(g, mouseX, mouseY, partial);

        drawHeader(g);
        Row hovered = drawTree(g, mouseX, mouseY);
        drawSidebar(g);
        drawActionBar(g);
        refreshButtons();

        if (hovered != null && hovered.node.recipeId != null) {
            drawRecipeTooltip(g, hovered.node, mouseX, mouseY);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        super.extractBackground(g, mouseX, mouseY, partial);
        // EMI-style window + dark header bar. Extracted before widgets,
        // so buttons and the quantity box stay on top and visible.
        EmiPanelStyle.drawPanel(g, 6, 6, this.width - 12, this.height - 12);
        g.fill(7, 7, this.width - 7, 30, EmiPanelStyle.HEADER_BAR);
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        g.centeredText(font, this.title, this.width / 2, 13, EmiPanelStyle.HEADER_TEXT);
        // Qty label to the left of the EditBox
        if (quantityBox != null) {
            g.text(font, Component.translatable("emi_craft_chain.screen.tree.quantity"),
                    quantityBox.getX() - 26, 13, EmiPanelStyle.HEADER_TEXT, false);
        }
    }

    private int treeRightEdge() {
        return this.width - SIDEBAR_WIDTH - 12;
    }

    private int treeAreaTop() {
        return HEADER_HEIGHT;
    }

    private int treeAreaBottom() {
        return this.height - ACTION_BAR_HEIGHT;
    }

    private int treeAreaHeight() {
        return treeAreaBottom() - treeAreaTop();
    }

    private int contentHeight() {
        return rows.size() * ROW_HEIGHT;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight() - treeAreaHeight());
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private Row drawTree(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int top = treeAreaTop();
        int bottom = treeAreaBottom();
        int right = treeRightEdge();

        // Recessed EMI-style inset behind the rows.
        EmiPanelStyle.drawInset(g, 8, top - 2, right - 4, bottom - top + 4);

        // Clip everything in the tree area so rows do not bleed into header or action bar.
        g.enableScissor(0, top, right, bottom);

        Row hovered = null;
        int y = top - scroll;
        for (Row r : rows) {
            if (y + ROW_HEIGHT > top && y < bottom) {
                int xOff = TREE_LEFT + r.depth * INDENT;
                boolean isHover = mouseX >= xOff && mouseX <= right - SCROLLBAR_WIDTH - 4
                        && mouseY >= y && mouseY <= y + ROW_HEIGHT;
                drawNodeRow(g, r, TREE_LEFT, y, right - SCROLLBAR_WIDTH - 4, isHover);
                if (isHover) hovered = r;
            }
            y += ROW_HEIGHT;
        }

        g.disableScissor();

        drawScrollbar(g, right - SCROLLBAR_WIDTH - 2, top, bottom);
        return hovered;
    }

    private void drawScrollbar(GuiGraphicsExtractor g, int x, int top, int bottom) {
        int trackH = bottom - top;
        int contentH = contentHeight();
        if (contentH <= trackH) return; // nothing to scroll

        g.fill(x, top, x + SCROLLBAR_WIDTH, bottom, 0xFF9A9A9A);
        int handleH = Math.max(20, trackH * trackH / contentH);
        int handleY = top + (maxScroll() == 0 ? 0 : scroll * (trackH - handleH) / maxScroll());
        g.fill(x, handleY, x + SCROLLBAR_WIDTH, handleY + handleH, 0xFF555555);
        g.fill(x, handleY, x + 1, handleY + handleH, 0xFFC6C6C6);
    }

    private void drawNodeRow(GuiGraphicsExtractor g, Row row, int x, int y, int rightEdge, boolean hover) {
        int xOff = x + row.depth * INDENT;
        int color = statusColor(row.node.status);

        // Full-row hover highlight (before any content); dark wash on the light inset
        if (hover) g.fill(xOff, y, rightEdge, y + ROW_HEIGHT, 0x26000000);

        // Left status stripe — 3px wide, full row height
        g.fill(xOff, y + 2, xOff + STRIPE_WIDTH, y + ROW_HEIGHT - 2, color);

        // Expand/collapse triangle for non-leaves
        if (!row.node.isLeaf()) {
            String tri = row.node.expanded ? "v" : ">";
            g.text(font, tri, xOff + STRIPE_WIDTH + 4, y + 8, EmiPanelStyle.TEXT_MUTED, false);
        }

        // Item icon on a vanilla-style slot bevel
        int iconX = xOff + ICON_OFFSET;
        int iconY = y + (ROW_HEIGHT - ICON_SIZE) / 2;
        EmiPanelStyle.drawSlot(g, iconX - 1, iconY - 1);
        g.item(row.node.target, iconX, iconY);
        g.itemDecorations(font, row.node.target, iconX, iconY);

        // Label + count (root count is localized; sub-rows are plain numbers)
        String label = row.node.target.getHoverName().getString();
        g.text(font, label, xOff + TEXT_OFFSET, y + 4, EmiPanelStyle.TEXT, false);
        if (row.node.isRoot) {
            Component rootCount = row.node.have > 0
                    ? Component.translatable("emi_craft_chain.screen.tree.status.root",
                            row.node.needed, row.node.have)
                    : Component.translatable("emi_craft_chain.screen.tree.count", row.node.needed);
            g.text(font, rootCount, xOff + TEXT_OFFSET, y + 14, color, false);
        } else {
            g.text(font, row.node.have + " / " + row.node.needed,
                    xOff + TEXT_OFFSET, y + 14, color, false);
        }

        if (row.node.alternatives > 0) {
            String alt = "+" + row.node.alternatives;
            int altX = xOff + ALT_INDICATOR_X_OFFSET;
            g.fill(altX, y + 4, altX + ALT_INDICATOR_WIDTH, y + ROW_HEIGHT - 4, 0xFF1A3A60);
            g.text(font, alt, altX + 4, y + 8, 0xFF80C0FF, false);
        }

        if (row.node.hasIngredientChoice()) {
            int tagX = xOff + TAG_INDICATOR_X_OFFSET;
            g.fill(tagX, y + 4, tagX + TAG_INDICATOR_WIDTH, y + ROW_HEIGHT - 4, 0xFF603A1A);
            g.text(font, "#" + row.node.ingredientOptions.size(),
                    tagX + 4, y + 8, 0xFFFFC080, false);
        }
    }

    private void drawSidebar(GuiGraphicsExtractor g) {
        int x = this.width - SIDEBAR_WIDTH;
        int y = HEADER_HEIGHT;
        EmiPanelStyle.drawInset(g, x - 4, y - 2, SIDEBAR_WIDTH - 4, this.height - ACTION_BAR_HEIGHT - y + 4);
        g.text(font, Component.translatable("emi_craft_chain.screen.tree.base_resources"),
                x, y, EmiPanelStyle.TEXT, false);

        List<CraftPlanner.BaseResource> resources = CraftPlanner.baseResources(root);
        if (resources.isEmpty()) {
            g.text(font, Component.translatable("emi_craft_chain.screen.tree.no_base_resources"),
                    x, y + 14, EmiPanelStyle.TEXT_MUTED, false);
            return;
        }

        int row = y + 14;
        for (CraftPlanner.BaseResource res : resources) {
            EmiPanelStyle.drawSlot(g, x - 1, row - 1);
            g.item(res.stack(), x, row);
            g.itemDecorations(font, res.stack(), x, row);
            int color = res.missing() == 0 ? 0xFF2E8B2E : 0xFFC02020;
            g.text(font, res.have() + "/" + res.needed(), x + 22, row + 4, color, false);
            row += 20;
            if (row > this.height - ACTION_BAR_HEIGHT - 4) break;
        }
    }

    private void drawActionBar(GuiGraphicsExtractor g) {
        int barY = this.height - ACTION_BAR_HEIGHT;
        // Separator line over the light panel (no dark bar in EMI style).
        g.fill(8, barY, this.width - 8, barY + 1, EmiPanelStyle.PANEL_BORDER_DARK);
        g.fill(8, barY + 1, this.width - 8, barY + 2, EmiPanelStyle.PANEL_BORDER_LIGHT);

        CraftExecutor active = CraftExecutor.active();
        // Between the left button group (ends with Clear pin at x=308) and
        // the right group (starts with Dump at width-200).
        int statusX = 312;
        int statusRight = this.width - 204;
        int statusY = barY + 12;

        if (active != null && active.isRunning()) {
            int total = Math.max(1, active.total());
            int prog = active.progress();
            String counter = prog + " / " + total;
            int barW = Math.max(20, Math.min(160, statusRight - statusX - font.width(counter) - 6));
            int barH = 6;
            int barTop = barY + 13;
            g.fill(statusX, barTop, statusX + barW, barTop + barH, EmiPanelStyle.SLOT_BG);
            int fill = (int) (barW * (prog / (float) total));
            g.fill(statusX, barTop, statusX + fill, barTop + barH, 0xFF3FA33F);
            g.text(font, counter, statusX + barW + 6, barTop - 1, EmiPanelStyle.TEXT, false);
        } else if (!statusLine.getString().isEmpty()) {
            int color = active != null && active.state() == CraftExecutor.State.ABORTED
                    ? 0xFFC02020
                    : 0xFF9A6A00;
            int maxW = Math.max(0, statusRight - statusX);
            String text = statusLine.getString();
            if (font.width(text) > maxW) {
                text = font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("..."))) + "...";
            }
            g.text(font, text, statusX, statusY, color, false);
        }
    }

    private int statusColor(NodeStatus s) {
        // Darker variants so the stripe/counts stay readable on the light panel.
        return switch (s) {
            case HAVE      -> 0xFF2E8B2E;
            case CRAFTABLE -> 0xFFD98E00;
            case MISSING   -> 0xFFC02020;
            case CYCLE     -> 0xFF8E44AD;
            case AMBIGUOUS -> 0xFF2471A3;
        };
    }

    private void drawRecipeTooltip(GuiGraphicsExtractor g, RecipeNode node, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(node.recipeId).withStyle(s -> s.withColor(0xFFFFAA40)));
        if (!node.children.isEmpty()) {
            lines.add(Component.translatable("emi_craft_chain.tooltip.ingredients"));
            for (RecipeNode child : node.children) {
                lines.add(Component.literal("  - " + child.needed + " x " + ItemId.of(child.target)));
            }
        }
        g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    // ───────────────────────────────────────────────────────────────── input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mouseX = event.x();
        double mouseY = event.y();

        // Scrollbar click: jump-to or start drag
        int top = treeAreaTop();
        int bottom = treeAreaBottom();
        int sbX = treeRightEdge() - SCROLLBAR_WIDTH - 2;
        if (contentHeight() > treeAreaHeight()
                && mouseX >= sbX && mouseX <= sbX + SCROLLBAR_WIDTH
                && mouseY >= top && mouseY <= bottom) {
            draggingScrollbar = true;
            jumpScrollTo(mouseY);
            return true;
        }

        // Tree row clicks
        int treeY = top - scroll;
        for (Row r : rows) {
            int xOff = TREE_LEFT + r.depth * INDENT;
            if (mouseY < treeY || mouseY > treeY + ROW_HEIGHT) {
                treeY += ROW_HEIGHT;
                continue;
            }

            if (r.node.alternatives > 0
                    && mouseX >= xOff + ALT_INDICATOR_X_OFFSET
                    && mouseX <= xOff + ALT_INDICATOR_X_OFFSET + ALT_INDICATOR_WIDTH) {
                openPicker(r.node);
                return true;
            }

            if (r.node.hasIngredientChoice()
                    && mouseX >= xOff + TAG_INDICATOR_X_OFFSET
                    && mouseX <= xOff + TAG_INDICATOR_X_OFFSET + TAG_INDICATOR_WIDTH) {
                openIngredientPicker(r.node);
                return true;
            }

            int rowRightEdge = treeRightEdge() - SCROLLBAR_WIDTH - 4;
            if (mouseX >= xOff && mouseX <= rowRightEdge) {
                if (!r.node.isLeaf()) {
                    r.node.expanded = !r.node.expanded;
                    rebuildRows();
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingScrollbar) {
            jumpScrollTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void jumpScrollTo(double mouseY) {
        int top = treeAreaTop();
        int trackH = treeAreaHeight();
        double frac = (mouseY - top) / trackH;
        scroll = (int) Math.max(0, Math.min(maxScroll(), frac * maxScroll()));
    }

    private void openPicker(RecipeNode node) {
        Identifier itemId = ItemId.of(node.target);
        List<RecipeHolder<?>> candidates = RecipeLookup.recipesProducing(node.target);
        if (candidates.size() <= 1) return;
        Minecraft.getInstance().gui.setScreen(new RecipePickerScreen(
                this, node.target, candidates, chosen -> {
            prefs.remember(itemId, RecipeLookup.idOf(chosen));
            rebuildTree();
        }));
    }

    private void openIngredientPicker(RecipeNode node) {
        if (!node.hasIngredientChoice() || node.parentRecipeId == null) return;
        Identifier recipeId = node.parentRecipeId;
        List<Integer> slots = node.parentSlotIndices;
        Minecraft.getInstance().gui.setScreen(new IngredientPickerScreen(
                this, node.ingredientOptions, chosen -> {
            Identifier pick = ItemId.of(chosen);
            // Aggregated children carry every slot they fill. Writing the
            // preference to all of them keeps the swap consistent — picking
            // "chest" once on a recipe with four chest slots replaces every
            // chest, not just one.
            for (int slotIdx : slots) {
                prefs.rememberIngredient(recipeId, slotIdx, pick);
            }
            rebuildTree();
        }));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        scroll = Math.max(0, scroll - (int) (dy * ROW_HEIGHT));
        clampScroll();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
