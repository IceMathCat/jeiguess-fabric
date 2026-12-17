package dev.jeiguess.fabric.core;

import java.util.Objects;

/** Full toneless pinyin and first-letter initials, both lower-case and without spaces. */
public record PinyinForms(String full, String initials) {
    public static final PinyinForms EMPTY = new PinyinForms("", "");

    public PinyinForms {
        Objects.requireNonNull(full, "full");
        Objects.requireNonNull(initials, "initials");
    }
}
