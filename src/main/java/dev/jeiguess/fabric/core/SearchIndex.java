package dev.jeiguess.fabric.core;

import java.util.List;
import java.util.Objects;

/** Immutable local lookup tables rebuilt when JEI reports a new runtime. */
public record SearchIndex(List<ModEntry> mods, List<ItemEntry> items, List<TagEntry> tags) {
    public SearchIndex {
        mods = List.copyOf(Objects.requireNonNull(mods, "mods"));
        items = List.copyOf(Objects.requireNonNull(items, "items"));
        tags = List.copyOf(Objects.requireNonNull(tags, "tags"));
    }

    public static SearchIndex empty() {
        return new SearchIndex(List.of(), List.of(), List.of());
    }

    public record ModEntry(String namespace, List<String> names, String displayName, int itemCount, PinyinForms forms) {
        public ModEntry {
            Objects.requireNonNull(namespace, "namespace");
            names = List.copyOf(Objects.requireNonNull(names, "names"));
            Objects.requireNonNull(displayName, "displayName");
            forms = Objects.requireNonNull(forms, "forms");
        }
    }

    public record ItemEntry(String displayName, String namespace, PinyinForms forms) {
        public ItemEntry {
            Objects.requireNonNull(displayName, "displayName");
            Objects.requireNonNull(namespace, "namespace");
            Objects.requireNonNull(forms, "forms");
        }
    }

    public record TagEntry(String id, String path, PinyinForms forms) {
        public TagEntry {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(forms, "forms");
        }
    }
}
