package dev.jeiguess.fabric.core;

import dev.jeiguess.fabric.config.ModConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pure candidate generation. No Minecraft, JEI or rendering classes belong here. */
public final class SuggestionEngine {
    private static final int NO_MATCH = Integer.MIN_VALUE;
    private static final String EXPLICIT_SYNTAX = "@#$%^&*()|!~";

    public List<Candidate> suggest(String rawQuery, SearchStore store, ModConfig config, SearchIndex index) {
        int limit = Math.max(1, Math.min(30, config.maxResults));
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            return suggestionsForEmptyQuery(store, index, limit);
        }
        if (isExplicitSyntax(query) || query.length() > SearchStore.MAX_TERM_LENGTH) {
            return List.of();
        }
        String textQuery = normalizeText(query);
        String pinyinQuery = normalizePinyinQuery(query);
        boolean usePinyin = config.pinyin && pinyinQuery != null;

        List<Scored> scored = new ArrayList<>();
        for (SearchIndex.ModEntry mod : index.mods()) {
            String applyText = "@" + mod.namespace();
            if (applyText.equalsIgnoreCase(query)) {
                continue;
            }
            int score = scoreMod(mod, textQuery, pinyinQuery, usePinyin);
            if (score != NO_MATCH) {
                scored.add(new Scored(new Candidate(CandidateKind.MOD, mod.displayName(), applyText, applyText), score));
            }
        }
        for (SearchIndex.TagEntry tag : index.tags()) {
            String applyText = "#" + tag.id();
            if (applyText.equalsIgnoreCase(query)) {
                continue;
            }
            int score = scoreTag(tag, textQuery, pinyinQuery, usePinyin);
            if (score != NO_MATCH) {
                scored.add(new Scored(new Candidate(CandidateKind.TAG, applyText, "", applyText), score));
            }
        }
        for (SearchIndex.ItemEntry item : index.items()) {
            String applyText = item.displayName();
            if (applyText.equalsIgnoreCase(query)) {
                continue;
            }
            int score = scoreItem(item, textQuery, pinyinQuery, usePinyin);
            if (score != NO_MATCH) {
                scored.add(new Scored(new Candidate(CandidateKind.ITEM, item.displayName(), item.namespace(), applyText), score));
            }
        }

        scored.sort(Comparator.comparingInt(Scored::score).reversed()
            .thenComparing(entry -> entry.candidate().label().length())
            .thenComparing(entry -> entry.candidate().label(), String.CASE_INSENSITIVE_ORDER));
        LinkedHashMap<String, Candidate> unique = new LinkedHashMap<>();
        for (Scored entry : scored) {
            unique.putIfAbsent(entry.candidate().applyText(), entry.candidate());
            if (unique.size() >= limit) {
                break;
            }
        }
        return List.copyOf(unique.values());
    }

    private static List<Candidate> suggestionsForEmptyQuery(SearchStore store, SearchIndex index, int limit) {
        List<Candidate> result = new ArrayList<>(limit);
        Set<String> used = new LinkedHashSet<>();

        addFavoriteCandidates(result, used, store, limit, 3);
        addRecentCandidates(result, used, store, limit, 3);
        addFrequentCandidates(result, used, store, limit, 2);

        List<SearchIndex.ModEntry> mods = new ArrayList<>(index.mods());
        mods.sort(Comparator.comparingInt(SearchIndex.ModEntry::itemCount).reversed()
            .thenComparing(SearchIndex.ModEntry::namespace));
        for (SearchIndex.ModEntry mod : mods) {
            if (result.size() >= limit) {
                break;
            }
            String applyText = "@" + mod.namespace();
            if (used.add(applyText)) {
                result.add(new Candidate(CandidateKind.RECOMMENDED, mod.displayName(), applyText, applyText));
            }
        }

        // Sparse stores (for example a fresh install) should still fill the panel.
        if (result.size() < limit) {
            addFavoriteCandidates(result, used, store, limit, limit);
            addRecentCandidates(result, used, store, limit, limit);
            addFrequentCandidates(result, used, store, limit, limit, 1);
        }
        return List.copyOf(result);
    }

    private static void addFavoriteCandidates(List<Candidate> result, Set<String> used, SearchStore store, int limit, int quota) {
        int added = 0;
        for (String term : store.favoriteTerms(Set.of(), limit)) {
            if (result.size() >= limit || added >= quota) {
                break;
            }
            if (used.add(term)) {
                result.add(new Candidate(CandidateKind.FAVORITE, term, "", term));
                added++;
            }
        }
    }

    private static void addRecentCandidates(List<Candidate> result, Set<String> used, SearchStore store, int limit, int quota) {
        int added = 0;
        for (SearchStore.Usage usage : store.recentTerms(Set.of(), limit)) {
            if (result.size() >= limit || added >= quota) {
                break;
            }
            if (used.add(usage.term())) {
                result.add(new Candidate(CandidateKind.RECENT, usage.term(), "", usage.term()));
                added++;
            }
        }
    }

    private static void addFrequentCandidates(List<Candidate> result, Set<String> used, SearchStore store, int limit, int quota) {
        addFrequentCandidates(result, used, store, limit, quota, 2);
    }

    private static void addFrequentCandidates(List<Candidate> result, Set<String> used, SearchStore store, int limit, int quota, int minUses) {
        int added = 0;
        for (SearchStore.Usage usage : store.frequentTerms(Set.of(), limit, minUses)) {
            if (result.size() >= limit || added >= quota) {
                break;
            }
            if (used.add(usage.term())) {
                result.add(new Candidate(CandidateKind.FREQUENT, usage.term(), usage.uses() + "x", usage.term()));
                added++;
            }
        }
    }

    private static int scoreMod(SearchIndex.ModEntry mod, String textQuery, String pinyinQuery, boolean usePinyin) {
        int best = directTextScore(mod.namespace(), textQuery, 1850, 1500, 1200);
        for (String name : mod.names()) {
            best = Math.max(best, directTextScore(name, textQuery, 2300, 1950, 1500));
        }
        best = Math.max(best, directTextScore(mod.displayName(), textQuery, 2300, 1950, 1500));
        if (usePinyin) {
            best = Math.max(best, pinyinScore(mod.forms(), pinyinQuery, 1350, 1180, 900, 1040, 900, 680));
        }
        return best;
    }

    private static int scoreItem(SearchIndex.ItemEntry item, String textQuery, String pinyinQuery, boolean usePinyin) {
        int best = directTextScore(item.displayName(), textQuery, NO_MATCH, 1050, 820);
        if (usePinyin) {
            best = Math.max(best, pinyinScore(item.forms(), pinyinQuery, 790, 720, 560, 700, 640, 470));
        }
        return best;
    }

    private static int scoreTag(SearchIndex.TagEntry tag, String textQuery, String pinyinQuery, boolean usePinyin) {
        int best = directTextScore(tag.path(), textQuery, 420, 360, 300);
        best = Math.max(best, directTextScore(tag.id(), textQuery, 440, 370, 300));
        if (usePinyin) {
            best = Math.max(best, pinyinScore(tag.forms(), pinyinQuery, 310, 280, 200, 270, 240, 160));
        }
        return best;
    }

    /** Equal gets exact, prefix gets a small length penalty, substring gets position penalties. */
    private static int directTextScore(String value, String query, int exact, int starts, int contains) {
        String normalized = normalizeText(value);
        if (normalized.isEmpty()) {
            return NO_MATCH;
        }
        if (normalized.equals(query)) {
            return exact;
        }
        if (normalized.startsWith(query)) {
            return starts - Math.min(200, normalized.length() - query.length());
        }
        int position = normalized.indexOf(query);
        if (position > 0) {
            return contains - Math.min(200, position * 3 + normalized.length() - query.length());
        }
        return NO_MATCH;
    }

    private static int pinyinScore(PinyinForms forms, String query, int fullExact, int fullStarts, int fullContains,
                                   int initialsExact, int initialsStarts, int initialsContains) {
        int best = NO_MATCH;
        String full = forms.full();
        if (!full.isEmpty()) {
            if (full.equals(query)) {
                best = fullExact;
            } else if (full.startsWith(query)) {
                best = fullStarts - Math.min(200, full.length() - query.length());
            } else if (query.length() >= 3) {
                int position = full.indexOf(query);
                if (position > 0) {
                    best = fullContains - Math.min(180, position * 3 + full.length() - query.length());
                }
            }
        }
        if (query.length() >= 2) {
            String initials = forms.initials();
            if (!initials.isEmpty()) {
                if (initials.equals(query)) {
                    best = Math.max(best, initialsExact);
                } else if (initials.startsWith(query)) {
                    best = Math.max(best, initialsStarts - Math.min(200, initials.length() - query.length()));
                } else if (query.length() >= 3) {
                    int position = initials.indexOf(query);
                    if (position > 0) {
                        best = Math.max(best, initialsContains - Math.min(150, position * 4 + initials.length() - query.length()));
                    }
                }
            }
        }
        return best;
    }

    public static boolean isExplicitSyntax(String query) {
        return !query.isEmpty() && EXPLICIT_SYNTAX.indexOf(query.charAt(0)) >= 0;
    }

    private static String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        String lower = value.trim().toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        boolean lastSpace = false;
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if (Character.isWhitespace(ch)) {
                if (!lastSpace && out.length() > 0) {
                    out.append(' ');
                    lastSpace = true;
                }
            } else {
                out.append(ch);
                lastSpace = false;
            }
        }
        int end = out.length();
        while (end > 0 && out.charAt(end - 1) == ' ') {
            end--;
        }
        out.setLength(end);
        return out.toString();
    }

    /** Lower-case ASCII pinyin input, dropping common syllable separators. Returns null for non-pinyin text. */
    private static String normalizePinyinQuery(String query) {
        StringBuilder out = new StringBuilder(query.length());
        for (int i = 0; i < query.length(); i++) {
            char ch = Character.toLowerCase(query.charAt(i));
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                out.append(ch);
            } else if (Character.isWhitespace(ch) || ch == '\'' || ch == '-' || ch == '_') {
                continue;
            } else {
                return null;
            }
        }
        return out.length() >= 2 ? out.toString() : null;
    }

    private record Scored(Candidate candidate, int score) {
    }
}
