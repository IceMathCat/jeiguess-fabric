package dev.jeiguess.fabric.config;

import java.util.LinkedHashMap;
import java.util.Map;

/** JSON-backed user settings. Field defaults are used when a key is absent. */
public final class ModConfig {
    public boolean enabled = true;
    public boolean showOnFocus = true;
    public boolean pinyin = true;
    public int maxResults = 10;
    public int pageSize = 6;
    /** Extra aliases: localized or custom display name -> mod namespace. */
    public Map<String, String> customModAliases = new LinkedHashMap<>();

    public void sanitize() {
        maxResults = Math.max(1, Math.min(30, maxResults));
        pageSize = Math.max(1, Math.min(10, pageSize));
        if (customModAliases == null) {
            customModAliases = new LinkedHashMap<>();
            return;
        }
        customModAliases.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null
            || entry.getKey().isBlank() || entry.getValue().isBlank());
    }
}
