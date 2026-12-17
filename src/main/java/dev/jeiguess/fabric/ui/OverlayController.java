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
    // Visual language follows Maixr/JEIGuess's SuggestOverlay (MIT): almost-black
    // translucent panel, bright blue outline, cyan title, purple chip, gold hover
    // accents and a blue selected row. Keep these values aligned with upstream;
    // the surrounding engine, persistence and Fabric input lifecycle are ours.
    private static final int PANEL_BACKGROUND = 0xF0101010;
    private static final int PANEL_BORDER = 0xFF4A90D9;
    private static final int ROW_SELECTED = 0xC02B6CB0;
    private static final int HINT = 0xFF888888;
    private static final int HELP_BACKGROUND = 0xF0181818;
    private static final int HELP_TEXT = 0xFFDDDDDD;
    private static final int TITLE_CYAN = 0xFF55FFFF;
    private static final int PAGE_YELLOW = 0xFFFFFF55;
    private static final int CHIP_PURPLE = 0xFFB07CE8;
    private static final int HOVER_GOLD = 0xFFFFD700;
    private static final String TITLE = "JEI Guess";
    private static final String[] HELP_KEYS = {
        "jeiguess.help.left", "jeiguess.help.middle", "jeiguess.help.right",
        "jeiguess.help.move", "jeiguess.help.enter", "jeiguess.help.tab",
        "jeiguess.help.pages", "jeiguess.help.chip", "jeiguess.help.ctrlTab",
        "jeiguess.help.escape"
    };

    private final ModContext context;
    private final SuggestionEngine engine = new SuggestionEngine();
    private GuiTextFieldFilter field;
    private List<Candidate> candidates = List.of();
    private List<Candidate> allCandidates = List.of();
    private CandidateKind filterKind;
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
    private int swallowedReleaseButton = -1;
    private int chipX;
    private int chipWidth;
    private int helpX;
    private boolean helpHovered;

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
        allCandidates = List.of();
        filterKind = null;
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
        swallowedReleaseButton = -1;
        chipX = 0;
        chipWidth = 0;
        helpX = 0;
        helpHovered = false;
        visibleRows = 0;
    }

    private boolean canInteract() {
        return !context.isOverlayFailed() && context.runtime() != null && field != null
            && context.runtime().getIngredientListOverlay().hasKeyboardFocus();
    }

    private void hidePanel() {
        panelVisible = false;
        candidates = List.of();
        allCandidates = List.of();
        selected = -1;
        lastHoverSelected = false;
        visibleRows = 0;
        helpHovered = false;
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
            filterKind = null;
            lastHoverSelected = false;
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
        allCandidates = List.copyOf(fresh);
        applyFilter();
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

    private boolean isOverChip(double mouseX, double mouseY) {
        int headerY = panelY + OverlayLayout.PADDING;
        return panelVisible && mouseX >= chipX - 2 && mouseX <= chipX + chipWidth + 2
            && mouseY >= headerY - 2 && mouseY <= headerY + 10;
    }

    private boolean isOverHelp(double mouseX, double mouseY) {
        int headerY = panelY + OverlayLayout.PADDING;
        int questionWidth = Minecraft.getInstance().font.width("?");
        return panelVisible && mouseX >= helpX - 3 && mouseX <= helpX + questionWidth + 3
            && mouseY >= headerY - 3 && mouseY <= headerY + 11;
    }

    /** Apply the optional source filter without touching the engine's mixed candidate list. */
    private void applyFilter() {
        if (filterKind == null) {
            candidates = allCandidates;
            return;
        }
        List<Candidate> filtered = new ArrayList<>();
        for (Candidate candidate : allCandidates) {
            if (candidate.kind() == filterKind) {
                filtered.add(candidate);
            }
        }
        if (filtered.isEmpty()) {
            filterKind = null;
            candidates = allCandidates;
        } else {
            candidates = List.copyOf(filtered);
        }
    }

    /** Typed queries cycle through the sources they actually contain, then back to all. */
    private void cycleFilter() {
        if (allCandidates.isEmpty()) {
            return;
        }
        List<CandidateKind> present = new ArrayList<>();
        for (Candidate candidate : allCandidates) {
            if (!present.contains(candidate.kind())) {
                present.add(candidate.kind());
            }
        }
        present.sort((left, right) -> Integer.compare(left.ordinal(), right.ordinal()));
        int current = filterKind == null ? -1 : present.indexOf(filterKind);
        filterKind = current + 1 >= present.size() ? null : present.get(current + 1);
        page = 0;
        selected = -1;
        lastHoverSelected = false;
        applyFilter();
    }

    private void activateChip() {
        if (field == null) {
            return;
        }
        if (field.getValue().trim().isEmpty()) {
            changePage(1);
        } else {
            cycleFilter();
        }
    }

    private void setStatus(String translationKey, String argument) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable(translationKey, argument), true);
        }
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
        boolean ctrlOnly = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0
            && (modifiers & (GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER)) == 0;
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
        // Ctrl+Tab has the same meaning as clicking the bracketed chip: next page
        // when the query is blank, otherwise cycle through the present sources.
        if (panelVisible && ctrlOnly && keyCode == GLFW.GLFW_KEY_TAB) {
            activateChip();
            return true;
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
        if (helpHovered || isOverHelp(mouseX, mouseY)) {
            return true;
        }
        if (isOverChip(mouseX, mouseY)) {
            activateChip();
            return true;
        }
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
        boolean blankQuery = field.getValue().trim().isEmpty();
        int pages = pageCount();
        String pageLabel = pages > 1 ? (page + 1) + "/" + pages : "";
        String chipText = "[" + chipLabel(blankQuery) + "]";

        // Size from the real page only. The header budget, bracketed source labels,
        // right-aligned badges and compact height mirror upstream SuggestOverlay.
        int headerWidth = OverlayLayout.PADDING * 4 + font.width(TITLE)
            + (pageLabel.isEmpty() ? 0 : font.width(" ") + font.width(pageLabel))
            + 6 + font.width(chipText) + 6 + font.width("?") + 6;
        int desiredWidth = Math.max(OverlayLayout.PREFERRED_WIDTH, headerWidth);
        for (int index = start; index < end; index++) {
            Candidate candidate = candidates.get(index);
            String tag = kindTag(candidate.kind());
            String badge = badgeFor(candidate);
            int rowWidth = OverlayLayout.PADDING * 2 + font.width(candidate.label()) + 14;
            if (!tag.isEmpty()) {
                rowWidth += font.width(tag) + 3;
            }
            if (!badge.isEmpty()) {
                rowWidth += font.width(badge) + 4;
            }
            desiredWidth = Math.max(desiredWidth, rowWidth);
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

        // Upstream draws a one-pixel blue frame outside the black translucent body.
        graphics.fill(panelX - 1, panelY - 1, panelX + panelWidth + 1, panelY + panelHeight + 1, PANEL_BORDER);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, PANEL_BACKGROUND);

        int headerY = panelY + OverlayLayout.PADDING;
        int cursorX = panelX + OverlayLayout.PADDING;
        graphics.drawString(font, TITLE, cursorX, headerY, TITLE_CYAN, false);
        cursorX += font.width(TITLE);
        if (!pageLabel.isEmpty()) {
            cursorX += font.width(" ");
            graphics.drawString(font, pageLabel, cursorX, headerY, PAGE_YELLOW, false);
            cursorX += font.width(pageLabel);
        }
        cursorX += 6;
        chipX = cursorX;
        chipWidth = font.width(chipText);
        graphics.drawString(font, chipText, chipX, headerY, isOverChip(mouseX, mouseY) ? HOVER_GOLD : CHIP_PURPLE, false);
        helpX = panelX + panelWidth - OverlayLayout.PADDING - font.width("?");
        helpHovered = isOverHelp(mouseX, mouseY);
        graphics.drawString(font, "?", helpX, headerY, helpHovered ? HOVER_GOLD : HINT, false);

        int nameRight = panelX + panelWidth - OverlayLayout.PADDING - 4;
        int rowY = rowsTop;
        for (int index = start; index < end; index++) {
            Candidate candidate = candidates.get(index);
            boolean active = index == selected;
            if (active) {
                graphics.fill(panelX + 1, rowY - 1, panelX + panelWidth - 1, rowY + OverlayLayout.ROW_HEIGHT - 1, ROW_SELECTED);
            }
            int baseColor = kindColor(candidate.kind());
            int textX = panelX + OverlayLayout.PADDING;
            String tag = kindTag(candidate.kind());
            if (!tag.isEmpty()) {
                graphics.drawString(font, tag, textX, rowY + 2, baseColor, false);
                textX += font.width(tag) + 3;
            }
            String badge = badgeFor(candidate);
            int badgeWidth = badge.isEmpty() ? 0 : font.width(badge) + 4;
            String name = fit(font, candidate.label(), nameRight - textX - badgeWidth);
            graphics.drawString(font, name, textX, rowY + 2, active ? 0xFFFFFFFF : baseColor, false);
            if (!badge.isEmpty()) {
                graphics.drawString(font, badge, nameRight - font.width(badge), rowY + 2, HINT, false);
            }
            rowY += OverlayLayout.ROW_HEIGHT;
        }
        if (helpHovered) {
            drawHelp(graphics, minecraft, mouseX, mouseY);
        }
    }

    private String chipLabel(boolean blankQuery) {
        if (blankQuery) {
            return Component.translatable("jeiguess.filter.mixed").getString();
        }
        if (filterKind == null) {
            return Component.translatable("jeiguess.filter.all").getString();
        }
        return Component.translatable(filterKind.translationKey()).getString();
    }

    private static String kindTag(CandidateKind kind) {
        // Upstream leaves plain item-name matches untagged and near-white. Source
        // badges are bracketed and colored; item namespace is not shown as a badge.
        if (kind == CandidateKind.ITEM) {
            return "";
        }
        return "[" + Component.translatable(kind.translationKey()).getString() + "]";
    }

    private static String badgeFor(Candidate candidate) {
        if (candidate.kind() == CandidateKind.FAVORITE) {
            return "★";
        }
        if (candidate.kind() == CandidateKind.FREQUENT) {
            String detail = candidate.detail();
            if (detail.length() > 1 && detail.endsWith("x")) {
                return "x" + detail.substring(0, detail.length() - 1);
            }
            return detail;
        }
        return "";
    }

    private void drawHelp(GuiGraphics graphics, Minecraft minecraft, int mouseX, int mouseY) {
        var font = minecraft.font;
        List<String> lines = new ArrayList<>(HELP_KEYS.length);
        int textWidth = 0;
        for (String key : HELP_KEYS) {
            String line = Component.translatable(key).getString();
            lines.add(line);
            textWidth = Math.max(textWidth, font.width(line));
        }
        int width = textWidth + OverlayLayout.PADDING * 2 + 2;
        int height = lines.size() * (OverlayLayout.ROW_HEIGHT - 2) + OverlayLayout.PADDING * 2 + 2;
        int x = Math.min(mouseX + 8, panelX + panelWidth - width);
        if (x < 2) {
            x = 2;
        }
        int y = Math.min(mouseY + 8, panelY + panelHeight - height);
        if (y < 2) {
            y = 2;
        }
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(0, 0, 500);
            graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, PANEL_BORDER);
            graphics.fill(x, y, x + width, y + height, HELP_BACKGROUND);
            int textY = y + OverlayLayout.PADDING + 1;
            for (String line : lines) {
                graphics.drawString(font, line, x + OverlayLayout.PADDING, textY, HELP_TEXT, false);
                textY += OverlayLayout.ROW_HEIGHT - 2;
            }
        } finally {
            pose.popPose();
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
            case FAVORITE -> 0xFFFFD700; // gold
            case RECENT -> 0xFFC9A9B8;   // muted rose
            case FREQUENT -> 0xFF4DD0E1; // cyan
            case RECOMMENDED -> 0xFF81C784; // green
            case MOD -> 0xFFFFA726;      // orange
            case ITEM -> 0xFFE0E0E0;     // plain light grey, no source tag
            case TAG -> 0xFF9ACD32;      // yellow-green
        };
    }
}
