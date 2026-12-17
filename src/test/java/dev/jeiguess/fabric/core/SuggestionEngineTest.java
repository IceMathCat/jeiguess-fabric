package dev.jeiguess.fabric.core;

import dev.jeiguess.fabric.config.ModConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuggestionEngineTest {
    private final SuggestionEngine engine = new SuggestionEngine();
    private final AtomicLong clock = new AtomicLong(10);
    private final SearchStore store = new SearchStore(clock::incrementAndGet);
    private final ModConfig config = new ModConfig();
    private SearchIndex index;

    @BeforeEach
    void setUp() {
        PinyinTable pinyin = PinyinTable.of(Map.of(
            0x673A, "ji", 0x68B0, "xie", 0x52A8, "dong", 0x529B, "li",
            0x901A, "tong", 0x7528, "yong", 0x94BB, "zuan", 0x77F3, "shi", 0x5251, "jian",
            0x624B, "shou"));
        index = new SearchIndex(
            List.of(
                new SearchIndex.ModEntry("minecraft", List.of("Minecraft"), "Minecraft", 1000, pinyin.forms("Minecraft")),
                new SearchIndex.ModEntry("create", List.of("Create", "机械动力"), "机械动力", 300, pinyin.forms("机械动力")),
                new SearchIndex.ModEntry("mekanism", List.of("Mekanism", "通用机械"), "通用机械", 200, pinyin.forms("通用机械"))
            ),
            List.of(
                new SearchIndex.ItemEntry("钻石剑", "minecraft", pinyin.forms("钻石剑")),
                new SearchIndex.ItemEntry("机械手", "create", pinyin.forms("机械手")),
                new SearchIndex.ItemEntry("Diamond Sword", "minecraft", pinyin.forms("Diamond Sword"))
            ),
            List.of(new SearchIndex.TagEntry("forge:ores", "ores", pinyin.forms("ores")))
        );
    }

    @Test
    void emptyQueryMixesFavoritesRecentsFrequentAndRecommendations() {
        store.toggleFavorite("@create");
        store.record("diamond");
        store.record("iron");
        store.record("diamond");
        // Push the frequently used term out of the three recent slots. A term
        // already shown as recent must not be duplicated as frequent.
        store.record("copper");
        store.record("gold");
        store.record("redstone");
        store.record("emerald");
        List<Candidate> result = engine.suggest("", store, config, index);
        assertEquals(CandidateKind.FAVORITE, result.get(0).kind());
        assertEquals("@create", result.get(0).applyText());
        assertEquals("emerald", result.stream().filter(c -> c.kind() == CandidateKind.RECENT).findFirst().orElseThrow().applyText());
        assertEquals("diamond", result.stream().filter(c -> c.kind() == CandidateKind.FREQUENT).findFirst().orElseThrow().applyText());
        assertEquals(1, result.stream().filter(c -> c.applyText().equals("diamond")).count());
        assertTrue(result.stream().anyMatch(c -> c.kind() == CandidateKind.RECOMMENDED && c.applyText().equals("@minecraft")));
        assertEquals(result.size(), result.stream().map(Candidate::applyText).distinct().count());
    }

    @Test
    void localizedModNameRewritesToNamespace() {
        List<Candidate> result = engine.suggest("机械动力", store, config, index);
        assertFalse(result.isEmpty());
        assertEquals(CandidateKind.MOD, result.get(0).kind());
        assertEquals("@create", result.get(0).applyText());
        assertEquals("机械动力", result.get(0).label());
    }

    @Test
    void pinyinFullAndInitialsFindTheMod() {
        assertEquals("@create", engine.suggest("jixie", store, config, index).get(0).applyText());
        assertEquals("@create", engine.suggest("jixiedongli", store, config, index).get(0).applyText());
        assertEquals("@create", engine.suggest("jxdl", store, config, index).get(0).applyText());
        assertEquals("@create", engine.suggest("jx", store, config, index).get(0).applyText());
    }

    @Test
    void pinyinCanBeDisabled() {
        config.pinyin = false;
        assertTrue(engine.suggest("jixie", store, config, index).stream().noneMatch(c -> c.applyText().equals("@create")));
    }

    @Test
    void pinyinAlsoFindsLocalizedItems() {
        List<Candidate> result = engine.suggest("zuanshi", store, config, index);
        assertTrue(result.stream().anyMatch(c -> c.kind() == CandidateKind.ITEM && c.applyText().equals("钻石剑")));
        assertTrue(engine.suggest("zsj", store, config, index).stream().anyMatch(c -> c.applyText().equals("钻石剑")));
    }

    @Test
    void validLookingItemNameIsNeverReplacedByItself() {
        List<Candidate> result = engine.suggest("钻石剑", store, config, index);
        assertTrue(result.stream().noneMatch(c -> c.kind() == CandidateKind.ITEM && c.applyText().equals("钻石剑")));
    }

    @Test
    void explicitJeiSyntaxIsLeftCompletelyAlone() {
        assertTrue(engine.suggest("@create", store, config, index).isEmpty());
        assertTrue(engine.suggest("#forge:ores", store, config, index).isEmpty());
        assertTrue(SuggestionEngine.isExplicitSyntax("@anything"));
        assertTrue(SuggestionEngine.isExplicitSyntax("#anything"));
    }

    @Test
    void tagsAreSuggestedWithTheirFullId() {
        List<Candidate> result = engine.suggest("ores", store, config, index);
        assertTrue(result.stream().anyMatch(c -> c.kind() == CandidateKind.TAG && c.applyText().equals("#forge:ores")));
    }

    @Test
    void maxResultsCapsEveryList() {
        config.maxResults = 2;
        assertEquals(2, engine.suggest("", store, config, index).size());
        assertTrue(engine.suggest("j", store, config, index).size() <= 2);
        config.maxResults = 1;
        assertEquals(1, engine.suggest("jixie", store, config, index).size());
        assertEquals("@create", engine.suggest("jixie", store, config, index).get(0).applyText());
    }

    @Test
    void customAliasIsIndexedAsAnotherName() {
        PinyinTable empty = PinyinTable.empty();
        SearchIndex custom = new SearchIndex(
            List.of(new SearchIndex.ModEntry("create", List.of("Create", "机械动力", "机械动力模组"), "机械动力", 1, empty.forms("机械动力"))),
            List.of(), List.of());
        assertEquals("@create", engine.suggest("机械动力模组", store, config, custom).get(0).applyText());
    }

    @Test
    void blankAndLongQueriesAreHarmless() {
        assertTrue(engine.suggest("   ", store, config, SearchIndex.empty()).isEmpty());
        assertFalse(engine.suggest(null, store, config, index).isEmpty());
        assertTrue(engine.suggest("x".repeat(200), store, config, index).isEmpty());
    }
}
