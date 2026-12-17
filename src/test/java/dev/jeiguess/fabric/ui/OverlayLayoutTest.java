package dev.jeiguess.fabric.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OverlayLayoutTest {
    @Test
    void oneCandidateUsesOneRowInsteadOfTheWholePageCapacity() {
        OverlayLayout layout = OverlayLayout.place(435, 245, 313, 214, 88, 20, 160, 1);
        assertEquals(160, layout.width);
        assertEquals(28, layout.height);
        assertEquals(1, layout.visibleRows);
        assertEquals(147, layout.x);
        assertEquals(184, layout.y);
    }

    @Test
    void sixCandidatesUseSixTwelvePixelRowsAndStayLeftOfTheField() {
        OverlayLayout layout = OverlayLayout.place(435, 245, 313, 214, 88, 20, 160, 6);
        assertEquals(88, layout.height);
        assertEquals(13, layout.rowsTop - layout.y);
        assertEquals(72, layout.rowsTop + layout.visibleRows * OverlayLayout.ROW_HEIGHT - layout.rowsTop);
        assertEquals(OverlayLayout.PADDING, layout.y + layout.height - (layout.rowsTop + layout.visibleRows * OverlayLayout.ROW_HEIGHT));
        assertEquals(124, layout.y);
        assertEquals(147, layout.x);
        assertEquals(layout.x + layout.width + OverlayLayout.SIDE_GAP, 313);
    }

    @Test
    void wideContentMayExpandThePopupButNeverBeyondTheScreen() {
        OverlayLayout wide = OverlayLayout.place(435, 245, 313, 214, 88, 20, 214, 2);
        assertEquals(214, wide.width);
        assertEquals(40, wide.height);
        assertEquals(93, wide.x);
        OverlayLayout clamped = OverlayLayout.place(435, 245, 313, 214, 88, 20, 900, 2);
        assertEquals(431, clamped.width);
        assertEquals(2, clamped.x);
    }

    @Test
    void belowTheFieldIsUsedOnlyWhenThereIsNoRoomAbove() {
        OverlayLayout layout = OverlayLayout.place(320, 180, 40, 20, 88, 20, 160, 6);
        assertEquals(2, layout.x);
        assertEquals(42, layout.y);
    }

    @Test
    void emptyPagesCannotCreateAnInvisiblePanel() {
        assertThrows(IllegalArgumentException.class,
            () -> OverlayLayout.place(435, 245, 313, 214, 88, 20, 160, 0));
    }
}
