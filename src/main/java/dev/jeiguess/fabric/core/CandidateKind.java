package dev.jeiguess.fabric.core;

public enum CandidateKind {
    FAVORITE("favorite"),
    RECENT("recent"),
    FREQUENT("frequent"),
    RECOMMENDED("recommended"),
    MOD("mod"),
    ITEM("item"),
    TAG("tag");

    private final String id;

    CandidateKind(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return "jeiguess.kind." + id;
    }
}
