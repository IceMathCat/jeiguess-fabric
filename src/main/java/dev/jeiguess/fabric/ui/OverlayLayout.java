package dev.jeiguess.fabric.ui;

/**
 * Pure geometry for the compact candidate popup. It is deliberately kept free
 * of Minecraft types so sizing and placement can be regression-tested.
 *
 * <p>The popup is sized to the rows that are actually present on this page,
 * not to the configured page capacity. Its default width and compact row
 * metrics follow the upstream JEIGuess popup; wider text expands it instead
 * of reserving an arbitrary fixed-size block over the inventory.</p>
 */
public final class OverlayLayout {
    public static final int PREFERRED_WIDTH = 160;
    public static final int PADDING = 3;
    public static final int HEADER_HEIGHT = 10;
    public static final int ROW_HEIGHT = 12;
    public static final int FIELD_GAP = 2;
    public static final int SIDE_GAP = 6;
    public static final int SCREEN_MARGIN = 2;

    public final int x;
    public final int y;
    public final int width;
    public final int height;
    public final int rowsTop;
    public final int visibleRows;

    private OverlayLayout(int x, int y, int width, int height, int visibleRows) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.rowsTop = y + PADDING + HEADER_HEIGHT;
        this.visibleRows = visibleRows;
    }

    /**
     * @param desiredWidth width the header and visible row text prefer, in scaled screen pixels
     * @param visibleRows number of candidates actually present on this page (at least one)
     */
    public static OverlayLayout place(int screenWidth, int screenHeight, int fieldX, int fieldY,
                                      int fieldWidth, int fieldHeight, int desiredWidth, int visibleRows) {
        if (visibleRows < 1) {
            throw new IllegalArgumentException("a visible popup needs at least one row");
        }
        int maxWidth = Math.max(1, screenWidth - SCREEN_MARGIN * 2);
        int width = Math.max(1, Math.min(maxWidth, Math.max(PREFERRED_WIDTH, desiredWidth)));
        int height = HEADER_HEIGHT + PADDING * 2 + visibleRows * ROW_HEIGHT;

        // Prefer the empty strip immediately LEFT of JEI's search field, as the
        // upstream popup does. Only fall back toward the field when it will not fit.
        int x = fieldX - width - SIDE_GAP;
        if (x < SCREEN_MARGIN) {
            x = Math.max(SCREEN_MARGIN, Math.min(fieldX, fieldX + fieldWidth - width));
            x = Math.min(x, Math.max(SCREEN_MARGIN, screenWidth - SCREEN_MARGIN - width));
        }
        int y = fieldY - height - FIELD_GAP;
        if (y < SCREEN_MARGIN) {
            y = fieldY + fieldHeight + FIELD_GAP;
        }
        int maxY = Math.max(SCREEN_MARGIN, screenHeight - SCREEN_MARGIN - height);
        y = Math.max(SCREEN_MARGIN, Math.min(y, maxY));
        return new OverlayLayout(x, y, width, height, visibleRows);
    }
}
