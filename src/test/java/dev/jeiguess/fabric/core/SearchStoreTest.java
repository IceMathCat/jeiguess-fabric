package dev.jeiguess.fabric.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchStoreTest {
    private long now = 100L;
    private final SearchStore store = new SearchStore(() -> ++now);

    @Test
    void countsRepeatedSearchesAndSortsRecency() {
        store.record("diamond");
        store.record("iron");
        store.record("diamond");
        assertEquals(List.of("diamond", "iron"), store.recentTerms(Set.of(), 10).stream().map(SearchStore.Usage::term).toList());
        SearchStore.Usage top = store.frequentTerms(Set.of(), 10, 2).get(0);
        assertEquals("diamond", top.term());
        assertEquals(2, top.uses());
        assertTrue(store.frequentTerms(Set.of(), 10, 2).stream().noneMatch(u -> u.term().equals("iron")));
    }

    @Test
    void favoritesAreNewestFirstAndToggleCleanly() {
        assertTrue(store.toggleFavorite("@create"));
        assertTrue(store.toggleFavorite("#forge:ores"));
        assertTrue(store.isFavorite(" @create "));
        assertEquals(List.of("#forge:ores", "@create"), store.favoriteTerms(Set.of(), 10));
        assertFalse(store.toggleFavorite("@create"), "second toggle removes the favorite");
        assertFalse(store.isFavorite("@create"));
    }

    @Test
    void rejectsInvalidTermsAndFlattensNewlines() {
        store.record("   ");
        store.record("a".repeat(SearchStore.MAX_TERM_LENGTH + 1));
        store.record("iron\nchest");
        assertEquals(List.of("iron chest"), store.recentTerms(Set.of(), 10).stream().map(SearchStore.Usage::term).toList());
        assertNull(SearchStore.cleanTerm(null));
    }

    @Test
    void storageIsBoundedWithoutDroppingRecentHeavyHitters() {
        for (int i = 0; i < 80; i++) {
            store.record("term" + i);
        }
        assertEquals(SearchStore.MAX_TERMS, store.frequentTerms(Set.of(), 200, 1).size());
        assertEquals("term79", store.recentTerms(Set.of(), 1).get(0).term());
        for (int i = 0; i < 50; i++) {
            store.toggleFavorite("fav" + i);
        }
        assertEquals(SearchStore.MAX_FAVORITES, store.favoriteTerms(Set.of(), 100).size());
        assertTrue(store.isFavorite("fav49"));
        assertFalse(store.isFavorite("fav0"));
    }

    @Test
    void exclusionsMakeCombiningGroupsEasy() {
        store.toggleFavorite("a");
        store.toggleFavorite("b");
        store.record("a");
        store.record("b");
        assertEquals(List.of("b"), store.recentTerms(Set.of("a"), 10).stream().map(SearchStore.Usage::term).toList());
        assertEquals(List.of("b"), store.favoriteTerms(Set.of("a"), 10));
    }
}
