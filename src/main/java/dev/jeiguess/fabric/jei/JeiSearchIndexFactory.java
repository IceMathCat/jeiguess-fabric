package dev.jeiguess.fabric.jei;

import dev.jeiguess.fabric.config.ModConfig;
import dev.jeiguess.fabric.core.PinyinForms;
import dev.jeiguess.fabric.core.PinyinTable;
import dev.jeiguess.fabric.core.SearchIndex;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Builds immutable lookup data from JEI's visible item collection and Minecraft registries. */
public final class JeiSearchIndexFactory {
    private static final Logger LOGGER = LoggerFactory.getLogger("JEIGuess");

    private JeiSearchIndexFactory() {
    }

    public static SearchIndex build(IJeiRuntime runtime, ModConfig config, PinyinTable pinyin) {
        Collection<ItemStack> stacks = runtime.getIngredientManager().getAllIngredients(VanillaTypes.ITEM_STACK);
        Map<String, LinkedHashSet<String>> aliasesByMod = new LinkedHashMap<>();
        Map<String, Integer> itemCounts = new HashMap<>();
        Map<String, String> itemNames = new LinkedHashMap<>();
        Set<String> tagIds = new LinkedHashSet<>();

        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (key == null) {
                continue;
            }
            String namespace = key.getNamespace();
            aliasesByMod.computeIfAbsent(namespace, ignored -> new LinkedHashSet<>());
            itemCounts.merge(namespace, 1, Integer::sum);
            String displayName = stack.getHoverName().getString();
            if (!displayName.isBlank() && !itemNames.containsKey(displayName)) {
                itemNames.put(displayName, namespace);
            }
            try {
                stack.getTags().forEach(tag -> tagIds.add(tag.location().toString()));
            } catch (RuntimeException | LinkageError e) {
                LOGGER.debug("Skipping tags for {}", key, e);
            }
        }

        FabricLoader loader = FabricLoader.getInstance();
        for (String namespace : aliasesByMod.keySet()) {
            LinkedHashSet<String> names = aliasesByMod.get(namespace);
            loader.getModContainer(namespace).ifPresent(container -> addName(names, container.getMetadata().getName()));
            addTranslation(names, "modmenu.nameTranslation." + namespace);
            addTranslation(names, "mod." + namespace + ".name");
            addName(names, namespace);
        }

        // Creative tab titles are the most reliable localized mod names for mods without Mod Menu translations.
        try {
            for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
                String tabTitle = tab.getDisplayName().getString();
                if (tabTitle == null || tabTitle.isBlank()) {
                    continue;
                }
                try {
                    for (ItemStack stack : tab.getDisplayItems()) {
                        if (stack == null || stack.isEmpty()) {
                            continue;
                        }
                        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                        if (key == null) {
                            continue;
                        }
                        LinkedHashSet<String> names = aliasesByMod.computeIfAbsent(key.getNamespace(), ignored -> new LinkedHashSet<>());
                        addName(names, tabTitle);
                    }
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.debug("Skipping problematic creative tab {}", tabTitle, e);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("Creative tab names unavailable", e);
        }

        if (config.customModAliases != null) {
            for (Map.Entry<String, String> entry : config.customModAliases.entrySet()) {
                String alias = entry.getKey() == null ? "" : entry.getKey().trim();
                String namespace = entry.getValue() == null ? "" : entry.getValue().trim().toLowerCase(Locale.ROOT);
                if (alias.isEmpty() || namespace.isEmpty()) {
                    continue;
                }
                LinkedHashSet<String> names = aliasesByMod.computeIfAbsent(namespace, ignored -> new LinkedHashSet<>());
                addName(names, alias);
                Integer count = itemCounts.get(namespace);
                if (count == null) {
                    for (ItemStack stack : stacks) {
                        if (stack == null || stack.isEmpty()) {
                            continue;
                        }
                        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                        if (key != null && namespace.equals(key.getNamespace())) {
                            itemCounts.merge(namespace, 1, Integer::sum);
                        }
                    }
                }
            }
        }

        List<SearchIndex.ModEntry> mods = new ArrayList<>();
        for (Map.Entry<String, LinkedHashSet<String>> entry : aliasesByMod.entrySet()) {
            String namespace = entry.getKey();
            LinkedHashSet<String> names = entry.getValue();
            addName(names, namespace);
            String displayName = pickDisplayName(namespace, names);
            List<String> nameList = new ArrayList<>(names);
            nameList.remove(displayName); // keep the canonical name first while retaining every alias
            nameList.add(0, displayName);
            nameList.removeIf(name -> name == null || name.isBlank());
            PinyinForms forms = pinyin.forms(displayName);
            mods.add(new SearchIndex.ModEntry(namespace, nameList, displayName, itemCounts.getOrDefault(namespace, 0), forms));
        }

        List<SearchIndex.ItemEntry> items = new ArrayList<>(itemNames.size());
        for (Map.Entry<String, String> entry : itemNames.entrySet()) {
            items.add(new SearchIndex.ItemEntry(entry.getKey(), entry.getValue(), pinyin.forms(entry.getKey())));
        }

        List<SearchIndex.TagEntry> tags = new ArrayList<>(tagIds.size());
        for (String id : tagIds) {
            int colon = id.indexOf(':');
            String path = colon >= 0 ? id.substring(colon + 1) : id;
            tags.add(new SearchIndex.TagEntry(id, path, pinyin.forms(path.replace('_', ' ').replace('/', ' '))));
        }
        return new SearchIndex(mods, items, tags);
    }

    private static void addName(Set<String> names, String name) {
        if (name != null) {
            String trimmed = name.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 128) {
                names.add(trimmed);
            }
        }
    }

    private static void addTranslation(Set<String> names, String key) {
        try {
            if (I18n.exists(key)) {
                addName(names, I18n.get(key));
            }
        } catch (RuntimeException ignored) {
            // Missing localization is normal for arbitrary mods.
        }
    }

    private static String pickDisplayName(String namespace, Set<String> names) {
        // In a localized client the translated title is usually the first non-ASCII alias.
        for (String name : names) {
            if (!name.equals(namespace) && name.codePoints().anyMatch(cp -> cp > 127)) {
                return name;
            }
        }
        for (String name : names) {
            if (!name.equals(namespace) && !name.isBlank()) {
                return name;
            }
        }
        return namespace;
    }
}
