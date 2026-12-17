package dev.jeiguess.fabric.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Compact Han-to-syllable lookup generated from pinyin-data. A character without a
 * reading is left untouched; non-Han letters are copied so mixed mod names also match.
 */
public final class PinyinTable {
    private final Map<Integer, String> readings;

    private PinyinTable(Map<Integer, String> readings) {
        this.readings = Map.copyOf(readings);
    }

    public static PinyinTable empty() {
        return new PinyinTable(Map.of());
    }

    public static PinyinTable of(Map<Integer, String> readings) {
        Map<Integer, String> copy = new HashMap<>();
        for (Map.Entry<Integer, String> entry : readings.entrySet()) {
            String syllable = entry.getValue() == null ? "" : entry.getValue().toLowerCase(Locale.ROOT);
            if (!syllable.isEmpty() && syllable.chars().allMatch(ch -> ch >= 'a' && ch <= 'z')) {
                copy.put(entry.getKey(), syllable);
            }
        }
        return new PinyinTable(copy);
    }

    public static PinyinTable loadBundled() throws IOException {
        try (InputStream in = PinyinTable.class.getResourceAsStream("/assets/jeiguess/pinyin.tsv")) {
            if (in == null) {
                throw new IOException("Missing bundled pinyin.tsv");
            }
            Map<Integer, String> loaded = new HashMap<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank() || line.charAt(0) == '#') {
                        continue;
                    }
                    String[] parts = line.split("\t", 2);
                    if (parts.length != 2) {
                        continue;
                    }
                    try {
                        loaded.put(Integer.parseInt(parts[0], 16), parts[1]);
                    } catch (NumberFormatException ignored) {
                        // A single malformed line must not disable the whole table.
                    }
                }
            }
            return of(loaded);
        }
    }

    public int size() {
        return readings.size();
    }

    public String reading(int codePoint) {
        return readings.get(codePoint);
    }

    /**
     * Builds searchable forms. ASCII words are kept verbatim (word initials use the
     * first letter of each word); Han characters contribute pinyin and initials.
     */
    public PinyinForms forms(String text) {
        if (text == null || text.isEmpty()) {
            return PinyinForms.EMPTY;
        }
        StringBuilder full = new StringBuilder(text.length() * 3);
        StringBuilder initials = new StringBuilder(text.length());
        boolean insideAsciiWord = false;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 128 && Character.isLetterOrDigit(cp)) {
                char ch = Character.toLowerCase((char) cp);
                full.append(ch);
                if (Character.isLetter(cp)) {
                    if (!insideAsciiWord) {
                        initials.append(ch);
                    }
                    insideAsciiWord = true;
                } else {
                    insideAsciiWord = false;
                }
                continue;
            }
            insideAsciiWord = false;
            String reading = readings.get(cp);
            if (reading != null) {
                full.append(reading);
                initials.append(reading.charAt(0));
            }
        }
        return new PinyinForms(full.toString(), initials.toString());
    }
}
