package dev.lorp.tei.lootview.core.manager;

import com.google.common.collect.HashBiMap;
import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.ICoreCommonRegistry;
import dev.lorp.tei.lootview.core.api.ICoreCommonUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public abstract class CoreCommonRegistry<TConfig> extends BaseRegistry implements ICoreCommonRegistry, ICoreCommonUtils<TConfig> {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final TConfig configuration;
   private final Set<String> translationKeys = new HashSet<>();
   private HashBiMap<String, Integer> dictionary = null;

   public CoreCommonRegistry() {
      this.configuration = this.loadConfiguration();
   }

   @NotNull
   protected abstract TConfig loadConfiguration();

   @NotNull
   @Override
   public final TConfig getConfiguration() {
      return this.configuration;
   }

   @Override
   public void registerTranslationKey(String key) {
      if (this.dictionary == null) {
         this.translationKeys.add(key);
      } else {
         LOGGER.warn("Trying to register key {} after registry freeze!", key);
      }
   }

   @NotNull
   public HashBiMap<String, Integer> getDictionary() {
      if (this.dictionary == null) {
         List<String> sorted = new ArrayList<>(this.translationKeys);
         Collections.sort(sorted);
         this.dictionary = HashBiMap.create(sorted.size());
         this.translationKeys.clear();

         for (int i = 0; i < sorted.size(); i++) {
            this.dictionary.put(sorted.get(i), i);
         }
      }

      return this.dictionary;
   }
}
