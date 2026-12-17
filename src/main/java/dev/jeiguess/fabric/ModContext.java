package dev.jeiguess.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.jeiguess.fabric.config.ModConfig;
import dev.jeiguess.fabric.core.PinyinTable;
import dev.jeiguess.fabric.core.SearchIndex;
import dev.jeiguess.fabric.core.SearchStore;
import dev.jeiguess.fabric.jei.JeiSearchIndexFactory;
import dev.jeiguess.fabric.ui.OverlayController;
import mezz.jei.api.runtime.IJeiRuntime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Owns all client-side state. The overlay, JEI plugin and client initializer all
 * meet here; there is no global mutable state outside this singleton.
 */
public final class ModContext {
    public static final ModContext INSTANCE = new ModContext();
    private static final Logger LOGGER = LoggerFactory.getLogger("JEIGuess");

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final OverlayController overlay = new OverlayController(this);
    private ModConfig config = new ModConfig();
    private SearchStore store = new SearchStore();
    private PinyinTable pinyin = PinyinTable.empty();
    private SearchIndex index = SearchIndex.empty();
    private IJeiRuntime runtime;
    private Path configFile;
    private boolean initialized;
    private boolean overlayFailed;

    private ModContext() {
    }

    public void initialize(Path configDir) {
        if (initialized) {
            return;
        }
        this.configFile = configDir.resolve("jeiguess.json");
        try {
            this.pinyin = PinyinTable.loadBundled();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not load bundled pinyin data; pinyin suggestions are disabled", e);
            this.pinyin = PinyinTable.empty();
        }
        loadData();
        initialized = true;
        LOGGER.info("JEIGuess initialized (config: {}, pinyin readings: {})", configFile, pinyin.size());
    }

    private void loadData() {
        try {
            Files.createDirectories(configFile.getParent());
        } catch (IOException e) {
            LOGGER.warn("Could not create config directory {}", configFile.getParent(), e);
            return;
        }
        if (!Files.isRegularFile(configFile)) {
            saveQuietly();
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
            SavedData loaded = gson.fromJson(reader, SavedData.class);
            if (loaded != null) {
                if (loaded.config != null) {
                    config = loaded.config;
                }
                if (loaded.store != null) {
                    store = loaded.store;
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Could not read {}; starting with empty data and backing up the broken file", configFile, e);
            backupBrokenFile();
            config = new ModConfig();
            store = new SearchStore();
        }
        config.sanitize();
        store.sanitize();
        saveQuietly();
    }

    private void backupBrokenFile() {
        try {
            if (Files.exists(configFile)) {
                Path backup = configFile.resolveSibling(configFile.getFileName() + ".broken-" + System.currentTimeMillis());
                Files.move(configFile, backup, StandardCopyOption.REPLACE_EXISTING);
                LOGGER.warn("Backed up unreadable JEIGuess data to {}", backup);
            }
        } catch (IOException e) {
            LOGGER.warn("Could not back up broken JEIGuess data", e);
        }
    }

    private void saveQuietly() {
        try {
            save();
        } catch (IOException e) {
            LOGGER.error("Could not save JEIGuess data to {}", configFile, e);
        }
    }

    private synchronized void save() throws IOException {
        if (configFile == null) {
            return;
        }
        Files.createDirectories(configFile.getParent());
        Path temp = configFile.resolveSibling(configFile.getFileName() + ".tmp");
        SavedData data = new SavedData();
        data.config = config;
        data.store = store;
        try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            gson.toJson(data, writer);
        }
        try {
            Files.move(temp, configFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, configFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public void recordSearch(String rawTerm) {
        store.record(rawTerm);
        saveQuietly();
    }

    /** @return true when the term is now a favorite. */
    public boolean toggleFavorite(String term) {
        boolean favorite = store.toggleFavorite(term);
        saveQuietly();
        return favorite;
    }

    public boolean isOverlayFailed() {
        return overlayFailed;
    }

    /** Fail soft: one rendering bug disables our overlay, not the game or JEI. */
    public void reportOverlayFailure(Throwable throwable) {
        if (!overlayFailed) {
            LOGGER.error("JEIGuess overlay failed and has been disabled until the next world", throwable);
        }
        overlayFailed = true;
        overlay.reset();
    }

    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        overlayFailed = false;
        if (!initialized) {
            LOGGER.warn("JEI runtime arrived before client initialization");
        }
        this.runtime = jeiRuntime;
        this.overlay.reset();
        try {
            this.index = JeiSearchIndexFactory.build(jeiRuntime, config, pinyin);
            LOGGER.info("JEIGuess index ready: {} mods, {} item names, {} item tags",
                index.mods().size(), index.items().size(), index.tags().size());
        } catch (Throwable throwable) {
            this.index = SearchIndex.empty();
            LOGGER.error("Could not build JEIGuess search index; contextual suggestions are disabled", throwable);
        }
    }

    public void onRuntimeUnavailable() {
        this.runtime = null;
        this.index = SearchIndex.empty();
        this.overlay.reset();
    }

    public ModConfig config() {
        return config;
    }

    public SearchStore store() {
        return store;
    }

    public PinyinTable pinyin() {
        return pinyin;
    }

    public SearchIndex index() {
        return index;
    }

    public IJeiRuntime runtime() {
        return runtime;
    }

    public OverlayController overlay() {
        return overlay;
    }

    private static final class SavedData {
        ModConfig config = new ModConfig();
        SearchStore store = new SearchStore();

        SavedData() {
        }
    }
}
