package dev.jeiguess.fabric.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Local-only favorites and usage statistics. The serialized JSON is part of the
 * mod's own file; Gson reconstructs the two collections directly. Revision is
 * transient and only exists so the UI can notice changes.
 */
public final class SearchStore {
    public static final int MAX_TERMS = 64;
    public static final int MAX_FAVORITES = 32;
    public static final int MAX_TERM_LENGTH = 128;

    private LinkedHashSet<String> favorites = new LinkedHashSet<>();
    private LinkedHashMap<String, TermStats> usage = new LinkedHashMap<>();
    private transient long revision;
    private transient LongSupplier clock = System::currentTimeMillis;

    public SearchStore() {
    }

    public SearchStore(LongSupplier clock) {
        this.clock = clock;
    }

    public long revision() {
        return revision;
    }

    /** Trim, reject empty/oversized values and flatten line breaks. */
    public static String cleanTerm(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replace('\n', ' ').replace('\r', ' ').trim();
        if (cleaned.isEmpty() || cleaned.length() > MAX_TERM_LENGTH) {
            return null;
        }
        return cleaned;
    }

    public void record(String raw) {
        String term = cleanTerm(raw);
        if (term == null) {
            return;
        }
        TermStats stats = usage.get(term);
        if (stats == null) {
            stats = new TermStats();
        }
        stats.uses++;
        stats.lastUsed = clock.getAsLong();
        usage.put(term, stats);
        trimUsage();
        revision++;
    }

    /** @return true when the term is now a favorite. */
    public boolean toggleFavorite(String raw) {
        String term = cleanTerm(raw);
        if (term == null) {
            return false;
        }
        boolean nowFavorite;
        if (favorites.remove(term)) {
            nowFavorite = false;
        } else {
            favorites.add(term);
            while (favorites.size() > MAX_FAVORITES) {
                Iterator<String> iterator = favorites.iterator();
                iterator.next();
                iterator.remove();
            }
            nowFavorite = true;
        }
        revision++;
        return nowFavorite;
    }

    public boolean isFavorite(String term) {
        String cleaned = cleanTerm(term);
        return cleaned != null && favorites.contains(cleaned);
    }

    /** Favorites ordered newest first, optionally omitting terms in excluded. */
    public List<String> favoriteTerms(Set<String> excluded, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<String> ordered = new ArrayList<>(favorites);
        java.util.Collections.reverse(ordered);
        List<String> result = new ArrayList<>();
        for (String term : ordered) {
            if (excluded.contains(term)) {
                continue;
            }
            result.add(term);
            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    /** Usage entries sorted by recency, excluding listed terms. */
    public List<Usage> recentTerms(Set<String> excluded, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        List<Usage> all = allUsage();
        all.sort(Comparator.comparingLong(Usage::lastUsed).reversed()
            .thenComparing(Comparator.comparingInt(Usage::uses).reversed())
            .thenComparing(Usage::term));
        return takeExcluding(all, excluded, limit);
    }

    /** Usage entries sorted by uses, only entries with at least minUses. */
    public List<Usage> frequentTerms(Set<String> excluded, int limit, int minUses) {
        if (limit <= 0) {
            return List.of();
        }
        List<Usage> all = allUsage();
        all.removeIf(usage -> usage.uses < Math.max(1, minUses));
        all.sort(Comparator.comparingInt(Usage::uses).reversed()
            .thenComparing(Comparator.comparingLong(Usage::lastUsed).reversed())
            .thenComparing(Usage::term));
        return takeExcluding(all, excluded, limit);
    }

    private List<Usage> allUsage() {
        List<Usage> result = new ArrayList<>();
        for (Map.Entry<String, TermStats> entry : usage.entrySet()) {
            TermStats stats = entry.getValue();
            if (stats != null && stats.uses > 0) {
                result.add(new Usage(entry.getKey(), stats.uses, stats.lastUsed));
            }
        }
        return result;
    }

    private static List<Usage> takeExcluding(List<Usage> sorted, Set<String> excluded, int limit) {
        List<Usage> result = new ArrayList<>();
        for (Usage candidate : sorted) {
            if (excluded.contains(candidate.term)) {
                continue;
            }
            result.add(candidate);
            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    /** Defensive repair after reading user-editable JSON. */
    public void sanitize() {
        LinkedHashSet<String> cleanFavorites = new LinkedHashSet<>();
        if (favorites != null) {
            for (String favorite : favorites) {
                String cleaned = cleanTerm(favorite);
                if (cleaned != null) {
                    cleanFavorites.add(cleaned);
                }
            }
        }
        while (cleanFavorites.size() > MAX_FAVORITES) {
            Iterator<String> iterator = cleanFavorites.iterator();
            iterator.next();
            iterator.remove();
        }
        favorites = cleanFavorites;

        LinkedHashMap<String, TermStats> cleanUsage = new LinkedHashMap<>();
        if (usage != null) {
            for (Map.Entry<String, TermStats> entry : usage.entrySet()) {
                String term = cleanTerm(entry.getKey());
                TermStats stats = entry.getValue();
                if (term == null || stats == null || stats.uses <= 0) {
                    continue;
                }
                TermStats copy = new TermStats();
                copy.uses = stats.uses;
                copy.lastUsed = Math.max(0L, stats.lastUsed);
                cleanUsage.put(term, copy);
            }
        }
        usage = cleanUsage;
        trimUsage();
        if (clock == null) {
            clock = System::currentTimeMillis;
        }
        revision++;
    }

    private void trimUsage() {
        if (usage.size() <= MAX_TERMS) {
            return;
        }
        List<Map.Entry<String, TermStats>> entries = new ArrayList<>(usage.entrySet());
        entries.sort(Comparator.<Map.Entry<String, TermStats>>comparingLong(entry -> entry.getValue().lastUsed).reversed()
            .thenComparing(entry -> entry.getKey()));
        LinkedHashMap<String, TermStats> kept = new LinkedHashMap<>();
        for (int i = 0; i < MAX_TERMS && i < entries.size(); i++) {
            Map.Entry<String, TermStats> entry = entries.get(i);
            kept.put(entry.getKey(), entry.getValue());
        }
        usage = kept;
    }

    public record Usage(String term, int uses, long lastUsed) {
    }

    public static final class TermStats {
        public int uses;
        public long lastUsed;

        public TermStats() {
        }
    }
}
