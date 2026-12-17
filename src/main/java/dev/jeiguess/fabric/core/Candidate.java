package dev.jeiguess.fabric.core;

import java.util.Objects;

/** A single row in the search helper. label is shown, applyText is sent to JEI. */
public record Candidate(CandidateKind kind, String label, String detail, String applyText) {
    public Candidate {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(applyText, "applyText");
        detail = detail == null ? "" : detail;
        if (applyText.isBlank()) {
            throw new IllegalArgumentException("applyText must not be blank");
        }
    }
}
