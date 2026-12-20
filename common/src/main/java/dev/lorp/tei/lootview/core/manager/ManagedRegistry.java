package dev.lorp.tei.lootview.core.manager;

import com.mojang.logging.LogUtils;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public class ManagedRegistry<K, V> {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final Map<K, V> storage;
   @Nullable
   private final Registry<?> registry;
   private final Function<K, String> keyNameGetter;
   private final String label;
   @Nullable
   private final Set<K> missing;

   public ManagedRegistry(
      String label, boolean reportMissing, Supplier<Map<K, V>> mapSupplier, Function<K, String> keyNameGetter, @Nullable Registry<?> registry
   ) {
      this.label = label;
      this.keyNameGetter = keyNameGetter;
      this.registry = registry;
      this.storage = mapSupplier.get();
      if (reportMissing) {
         this.missing = new HashSet<>();
      } else {
         this.missing = null;
      }
   }

   public void clear() {
      this.storage.clear();
      if (this.missing != null) {
         this.missing.clear();
      }
   }

   public void put(K key, V value) {
      this.storage.put(key, value);
   }

   public Optional<V> get(K key) {
      V value = this.storage.get(key);
      if (value != null) {
         return Optional.of(value);
      } else {
         if (this.missing != null) {
            this.missing.add(key);
         }

         return Optional.empty();
      }
   }

   public void logMissing() {
      if (this.missing != null) {
         this.missing.forEach(t -> LOGGER.debug("Missing {} for {}", this.label, this.keyNameGetter.apply((K)t)));
      }
   }

   public void logStatistics() {
      if (this.registry != null) {
         LOGGER.info("Registered {}/{} {}", new Object[]{this.storage.size(), this.registry.size(), this.label});
      } else {
         LOGGER.info("Registered {} {}", this.storage.size(), this.label);
      }
   }
}
