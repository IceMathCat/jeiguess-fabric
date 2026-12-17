package dev.jeiguess.fabric.ui;

import dev.jeiguess.fabric.ModContext;
import dev.jeiguess.fabric.config.ModConfig;
import dev.jeiguess.fabric.core.Candidate;
import dev.jeiguess.fabric.core.CandidateKind;
import dev.jeiguess.fabric.core.SuggestionEngine;
import mezz.jei.gui.input.GuiTextFieldFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The only class that touches JEI's search widget. Geometry and the rendered
 * candidate slice are refreshed on every frame; input uses those last bounds.
 */
public final class OverlayController {
    private static final int PANEL_BACKGROUND = 0xF0121720;
    private static final int PANEL_BORDER = 0xFF6F8BA8;
    private static final int HEADER_BACKGROUND = 0xFF1D2735;
    private static final int ROW_SELECTED = 0xFF2B5B88;
    private static final int ROW_HOVER = 0xFF20394F;
    private static final int TEXT_MAIN = 0xFFF2F6FA;
    private static final int TEXT_MUTED = 0xFFA5B7CC;
    private static final int TEXT_STATUS = 0xFFFFD27F;
    private static final long STATUS_MILLIS = 2200L;

    private final ModContext context;
    private final SuggestionEngine engine = new SuggestionEngine();
    private GuiTextFieldFilter field;
    private List<Candidate> candidates = List.of();
    private int selected = -1;
    private int page;
    private boolean panelVisible;
    private String lastQuery;
    private boolean lastNativeVisible;
    private long lastRevision = Long.MIN_VALUE;
    private boolean suppressed;
    private String suppressedQuery = "";
    private boolean lastHoverSelected;
    private int lastMouseX = Integer.MIN_VALUE;
    private int lastMouseY = Integer.MIN_VALUE;
    private String statusText = "";
    private long statusUntil;
    private int swallowedReleaseButton = -1;

    // Geometry from the most recent render, in scaled screen pixels.
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int rowsTop;
    private int pageSize = 6;
    private int visibleRows;

    public OverlayController(ModContext context) {
        this.context = context;
    }

    public void reset() {
        field = null;
        candidates = List.of();
        selected = -1;
        page = 0;
        panelVisible = false;
        lastQuery = null;
        lastNativeVisible = false;
        lastRevision = Long.MIN_VALUE;
        suppressed = false;
        suppressedQuery = "";
        lastHoverSelected = false;
        lastMouseX = Integer.MIN_VALUE;
        lastMouseY = Integer.MIN_VALUE;
        statusText = "";
        statusUntil = 0L;
        swallowedReleaseButton = -1;
        visibleRows = 0;
    }

    private boolean canInteract() {
        return !context.isOverlayFailed() && context.runtime() != null && field != null
            && context.runtime().getIngredientListOverlay().hasKeyboardFocus();
    }

    private void hidePanel() {
        panelVisible = false;
        candidates = List.of();
        selected = -1;
        lastHoverSelected = false;
        visibleRows = 0;
    }

    private void deactivate() {
        hidePanel();
        lastQuery = null;
        lastNativeVisible = false;
        lastRevision = Long.MIN_VALUE;
    }

    /** Recompute only when focus, text, completion state or stored favorites changed. */
    private void syncState() {
        if (!canInteract()) {
            deactivate();
            return;
        }
        String query = field.getValue();
        boolean nativeVisible = field.isCompletionVisible();
        ModConfig config = context.config();
        // JEI opens its prefix-completion list on an empty focused field. The
        // empty-field quick picks are our primary surface, so dismiss that
        // native list once; it stays dismissed for the same empty text/cursor.
        // For real typed queries native completion always wins (see below).
        if (nativeVisible && query.isEmpty() && config.enabled && config.showOnFocus) {
            field.closeCompletion();
            nativeVisible = field.isCompletionVisible();
        }
        long revision = context.store().revision();
        boolean queryChanged = !query.equals(lastQuery);
        if (!queryChanged && nativeVisible == lastNativeVisible && revision == lastRevision) {
            return;
        }
        if (queryChanged) {
            selected = -1;
            page = 0;
            lastHoverSelected = false;
            statusUntil = 0L;
            lastMouseX = Integer.MIN_VALUE;
            lastMouseY = Integer.MIN_VALUE;
            if (!query.equals(suppressedQuery)) {
                suppressed = false;
            }
        }
        lastQuery = query;
        lastNativeVisible = nativeVisible;
        lastRevision = revision;

        if (!config.enabled || !config.showOnFocus || nativeVisible || (suppressed && query.equals(suppressedQuery))) {
            hidePanel();
            return;
        }
        List<Candidate> fresh = engine.suggest(query, context.store(), config, context.index());
        if (fresh.isEmpty()) {
            hidePanel();
            return;
        }
        candidates = List.copyOf(fresh);
        panelVisible = true;
        pageSize = Math.max(1, Math.min(10, config.pageSize));
        if (selected >= candidates.size()) {
            selected = candidates.size() - 1;
        }
        int pages = pageCount();
        if (page >= pages) {
            page = pages - 1;
        }
        if (page < 0) {
            page = 0;
        }
        if (selected >= 0) {
            page = selected / pageSize;
        }
    }

    private int pageCount() {
        return Math.max(1, (candidates.size() + pageSize - 1) / pageSize);
    }

    private int rowAt(int mouseX, int mouseY) {
        if (!panelVisible || mouseX < panelX || mouseX >= panelX + panelWidth || mouseY < rowsTop || mouseY >= rowsTop + visibleRows * OverlayLayout.ROW_HEIGHT) {
            return -1;
        }
        int row = (mouseY - rowsTop) / OverlayLayout.ROW_HEIGHT;
        int index = page * pageSize + row;
        return index >= 0 && index < candidates.size() ? index : -1;
    }

    private boolean isOverPanel(double mouseX, double mouseY) {
        return panelVisible && mouseX >= panelX && mouseX < panelX + panelWidth
            && mouseY >= panelY && mouseY < panelY + panelHeight;
    }

    private void setStatus(String translationKey, String argument) {
        this.statusText = Component.translatable(translationKey, argument).getString();
        this.statusUntil = System.currentTimeMillis() + STATUS_MILLIS;
    }

    private boolean applyActive(boolean record) {
        if (!panelVisible || selected < 0 || selected >= candidates.size()) {
            return false;
        }
        Candidate candidate = candidates.get(selected);
        String applyText = candidate.applyText();
        suppressed = true;
        suppressedQuery = applyText;
        hidePanel();
        lastQuery = null;
        lastRevision = Long.MIN_VALUE;
        try {
            field.setValue(applyText);
        } catch (RuntimeException e) {
            context.reportOverlayFailure(e);
            return true;
        }
        if (record) {
            context.recordSearch(applyText);
        }
        return true;
    }

    private void moveSelection(int delta) {
        if (candidates.isEmpty()) {
            return;
        }
        if (selected < 0) {
            selected = delta >= 0 ? 0 : candidates.size() - 1;
        } else {
            selected = Math.floorMod(selected + delta, candidates.size());
        }
        page = selected / pageSize;
        lastHoverSelected = false;
    }

    private void changePage(int delta) {
        int pages = pageCount();
        if (pages <= 1) {
            return;
        }
        page = Math.floorMod(page + delta, pages);
        selected = -1;
        lastHoverSelected = false;
    }

    /** Called from Fabric's early allowKeyPress phase. Returning true cancels vanilla/JEI handling. */
    public boolean handleKeyPressed(int keyCode, int modifiers) {
        if (ModContext.INSTANCE != context) {
            return false;
        }
        syncState();
        if (!canInteract()) {
            return false;
        }
        boolean noCommandModifiers = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER)) == 0;
        boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
        if (enter && noCommandModifiers) {
            if (panelVisible && selected >= 0) {
                return applyActive(true);
            }
            // Enter is about to be handled by JEI as a normal search submission. Record it without consuming the key.
            if (!field.isCompletionVisible()) {
                context.recordSearch(field.getValue());
            }
            return false;
        }
        if (!noCommandModifiers) {
            return false;
        }
        if (panelVisible && selected >= 0 && keyCode == GLFW.GLFW_KEY_TAB) {
            return applyActive(false);
        }
        if (!panelVisible) {
            return false;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP -> {
                moveSelection(-1);
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                moveSelection(1);
                return true;
            }
            case GLFW.GLFW_KEY_PAGE_UP -> {
                changePage(-1);
                return true;
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                changePage(1);
                return true;
            }
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (selected >= 0) {
                    selected = -1;
                    lastHoverSelected = false;
                    return true;
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    /** Called from Fabric's early allowMouseClick phase. */
    public boolean handleMouseClicked(double mouseX, double mouseY, int button) {
        syncState();
        if (!panelVisible || !isOverPanel(mouseX, mouseY)) {
            return false;
        }
        // Fabric's allowMouseClick cancels only the press. Own its matching release too,
        // otherwise vanilla handles the release after a middle-click favorite and the
        // inventory steals text-field focus, hiding the refreshed quick picks.
        swallowedReleaseButton = button;
        int index = rowAt((int) mouseX, (int) mouseY);
        if (index < 0) {
            return true;
        }
        Candidate candidate = candidates.get(index);
        switch (button) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> {
                selected = index;
                lastHoverSelected = false;
                applyActive(true);
            }
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null && minecraft.keyboardHandler != null) {
                    minecraft.keyboardHandler.setClipboard(candidate.applyText());
                    setStatus("jeiguess.copied", candidate.applyText());
                }
                lastMouseX = (int) mouseX;
                lastMouseY = (int) mouseY;
                lastHoverSelected = false;
                selected = index;
            }
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> {
                boolean favorite = context.toggleFavorite(candidate.applyText());
                setStatus(favorite ? "jeiguess.favorited" : "jeiguess.unfavorited", candidate.applyText());
                lastMouseX = (int) mouseX;
                lastMouseY = (int) mouseY;
                lastHoverSelected = false;
                selected = index;
                syncState();
                if (selected >= candidates.size()) {
                    selected = -1;
                }
            }
            default -> {
                return true;
            }
        }
        return true;
    }

    /** Called from Fabric's early allowMouseRelease phase. @return true if this release belongs to our panel click. */
    public boolean handleMouseReleased(int button) {
        if (swallowedReleaseButton == button) {
            swallowedReleaseButton = -1;
            return true;
        }
        return false;
    }

    /** Called from Fabric's early allowMouseScroll phase. */
    public boolean handleMouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        syncState();
        if (!panelVisible || !isOverPanel(mouseX, mouseY)) {
            return false;
        }
        if (verticalAmount != 0.0 && pageCount() > 1) {
            changePage(verticalAmount < 0.0 ? 1 : -1);
        }
        return true;
    }

    /** Called from the JEI overlay mixin to remember the widget used for geometry and input. */
    public void observe(GuiTextFieldFilter searchField) {
        this.field = searchField;
    }

    /** Called from Fabric's ScreenEvents.afterRender, on top of inventory widgets and JEI. */
    public void render(Minecraft minecraft, GuiGraphics graphics, int mouseX, int mouseY) {
        if (field == null) {
            return;
        }
        render(minecraft, graphics, field, mouseX, mouseY);
    }

    private void render(Minecraft minecraft, GuiGraphics graphics, GuiTextFieldFilter searchField, int mouseX, int mouseY) {
        if (context.isOverlayFailed()) {
            return;
        }
        this.field = searchField;
        syncState();
        if (!panelVisible || candidates.isEmpty()) {
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return;
        }
        ModConfig config = context.config();
        pageSize = Math.max(1, Math.min(10, config.pageSize));
        int start = page * pageSize;
        int end = Math.min(candidates.size(), start + pageSize);
        if (end <= start) {
            hidePanel();
            return;
        }

        var font = minecraft.font;
        String titleKey = field.getValue().trim().isEmpty() ? "jeiguess.title.empty" : "jeiguess.title.query";
        String title = Component.translatable(titleKey).getString();
        int pages = pageCount();
        String pageLabel = pages > 1 ? Component.translatable("jeiguess.page", page + 1 + "/" + pages).getString() : "";
        int textInset = OverlayLayout.PADDING + 5;

        // Size the popup from its actual contents. In particular, a one-row
        // quick-pick page must be one compact row high, not six empty slots.
        int desiredWidth = Math.max(OverlayLayout.PREFERRED_WIDTH, OverlayLayout.PADDING * 2 + font.width(title));
        if (!pageLabel.isEmpty()) {
            desiredWidth = Math.max(desiredWidth, OverlayLayout.PADDING * 2 + font.width(title) + 6 + font.width(pageLabel));
        }
        for (int index = start; index < end; index++) {
            Candidate candidate = candidates.get(index);
            String kindTag = Component.translatable(candidate.kind().translationKey()).getString();
            String detail = candidate.detail() == null ? "" : candidate.detail();
            int rowWidth = textInset + font.width(kindTag) + 4 + font.width(candidate.label());
            if (!detail.isEmpty()) {
                rowWidth += 6 + font.width(detail);
            }
            desiredWidth = Math.max(desiredWidth, rowWidth + OverlayLayout.PADDING);
        }

        OverlayLayout layout = OverlayLayout.place(
            minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight(),
            searchField.getArea().getX(), searchField.getArea().getY(),
            searchField.getArea().getWidth(), searchField.getArea().getHeight(),
            desiredWidth, end - start);
        panelX = layout.x;
        panelY = layout.y;
        panelWidth = layout.width;
        panelHeight = layout.height;
        rowsTop = layout.rowsTop;
        visibleRows = layout.visibleRows;

        boolean moved = mouseX != lastMouseX || mouseY != lastMouseY;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (moved) {
            int hover = rowAt(mouseX, mouseY);
            if (hover >= 0) {
                selected = hover;
                page = selected / pageSize;
                lastHoverSelected = true;
            } else if (lastHoverSelected) {
                selected = -1;
                lastHoverSelected = false;
            }
        }

        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, PANEL_BACKGROUND);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 1, PANEL_BORDER);
        graphics.fill(panelX, panelY + panelHeight - 1, panelX + panelWidth, panelY + panelHeight, PANEL_BORDER);
        graphics.fill(panelX, panelY, panelX + 1, panelY + panelHeight, PANEL_BORDER);
        graphics.fill(panelX + panelWidth - 1, panelY, panelX + panelWidth, panelY + panelHeight, PANEL_BORDER);
        graphics.fill(panelX + 1, panelY + 1, panelX + panelWidth - 1, rowsTop, HEADER_BACKGROUND);

        String header = title;
        int headerColor = TEXT_MAIN;
        if (System.currentTimeMillis() < statusUntil && !statusText.isEmpty()) {
            header = statusText;
            headerColor = TEXT_STATUS;
        }
        int pageWidth = pageLabel.isEmpty() ? 0 : font.width(pageLabel) + 6;
        int headerMax = panelWidth - OverlayLayout.PADDING * 2 - pageWidth;
        graphics.drawString(font, fit(font, header, headerMax), panelX + OverlayLayout.PADDING, panelY + OverlayLayout.PADDING, headerColor, false);
        if (!pageLabel.isEmpty()) {
            graphics.drawString(font, pageLabel, panelX + panelWidth - OverlayLayout.PADDING - font.width(pageLabel), panelY + OverlayLayout.PADDING, TEXT_MUTED, false);
        }

        for (int index = start; index < end; index++) {
            Candidate candidate = candidates.get(index);
            int rowY = rowsTop + (index - start) * OverlayLayout.ROW_HEIGHT;
            if (index == selected) {
                graphics.fill(panelX + 1, rowY, panelX + panelWidth - 1, rowY + OverlayLayout.ROW_HEIGHT - 1, ROW_SELECTED);
            } else if (index == rowAt(mouseX, mouseY)) {
                graphics.fill(panelX + 1, rowY, panelX + panelWidth - 1, rowY + OverlayLayout.ROW_HEIGHT - 1, ROW_HOVER);
            }
            int accent = kindColor(candidate.kind());
            graphics.fill(panelX + OverlayLayout.PADDING, rowY + 2, panelX + OverlayLayout.PADDING + 2, rowY + OverlayLayout.ROW_HEIGHT - 2, accent);
            int textY = rowY + 2;
            String kindTag = Component.translatable(candidate.kind().translationKey()).getString();
            graphics.drawString(font, kindTag, panelX + textInset, textY, accent, false);
            int labelX = panelX + textInset + font.width(kindTag) + 4;
            String detail = candidate.detail() == null ? "" : candidate.detail();
            int detailWidth = detail.isEmpty() ? 0 : font.width(detail);
            int detailX = panelX + panelWidth - OverlayLayout.PADDING - detailWidth;
            int labelMax = detailX - 4 - labelX;
            if (labelMax < 24 && !detail.isEmpty()) {
                detail = "";
                detailWidth = 0;
                labelMax = panelX + panelWidth - OverlayLayout.PADDING - labelX;
            }
            if (labelMax > 0) {
                graphics.drawString(font, fit(font, candidate.label(), labelMax), labelX, textY, TEXT_MAIN, false);
            }
            if (!detail.isEmpty()) {
                graphics.drawString(font, fit(font, detail, Math.max(0, panelX + panelWidth - OverlayLayout.PADDING - labelX - 24)), detailX, textY, TEXT_MUTED, false);
            }
        }
    }

    private static String fit(net.minecraft.client.gui.Font font, String text, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int contentWidth = maxWidth - font.width(ellipsis);
        if (contentWidth <= 0) {
            return font.plainSubstrByWidth(text, maxWidth);
        }
        return font.plainSubstrByWidth(text, contentWidth) + ellipsis;
    }

    private static int kindColor(CandidateKind kind) {
        return switch (kind) {
            case FAVORITE -> 0xFFFFD166;
            case RECENT -> 0xFF7BDFF2;
            case FREQUENT -> 0xFFB8F2A8;
            case RECOMMENDED -> 0xFFFFB86B;
            case MOD -> 0xFFC7A0FF;
            case ITEM -> 0xFF8FD3FF;
            case TAG -> 0xFFFF9EB5;
        };
    }
}
