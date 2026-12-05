package dev.lorp.tei.lootview.core.manager;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ClassKeyedMap<T> implements Map<Class<?>, T> {
   private static final Class<?> NOT_FOUND_MARKER = Void.class;
   private final Map<Class<?>, T> exactMatchMap = new HashMap<>();
   private final Set<Class<?>> subTypeSupportedKeys = new HashSet<>();
   private final Map<Class<?>, Class<?>> closestKeyCache = new HashMap<>();

   @Override
   public int size() {
      return this.exactMatchMap.size();
   }

   @Override
   public boolean isEmpty() {
      return this.exactMatchMap.isEmpty();
   }

   @Override
   public boolean containsKey(Object key) {
      return this.exactMatchMap.containsKey(key);
   }

   @Override
   public boolean containsValue(Object value) {
      return this.exactMatchMap.containsValue(value);
   }

   @NotNull
   public T put(Class<?> key, T value) {
      this.exactMatchMap.put(key, value);
      this.subTypeSupportedKeys.add(key);
      return value;
   }

   @Contract("_ -> fail")
   @Override
   public T remove(Object key) {
      throw new IllegalStateException();
   }

   @Override
   public void putAll(Map<? extends Class<?>, ? extends T> m) {
      throw new IllegalStateException();
   }

   @Override
   public void clear() {
      this.exactMatchMap.clear();
      this.subTypeSupportedKeys.clear();
      this.closestKeyCache.clear();
   }

   @NotNull
   @Override
   public Set<Class<?>> keySet() {
      return this.exactMatchMap.keySet();
   }

   @NotNull
   @Override
   public Collection<T> values() {
      return this.exactMatchMap.values();
   }

   @NotNull
   @Override
   public Set<Entry<Class<?>, T>> entrySet() {
      return this.exactMatchMap.entrySet();
   }

   @Nullable
   @Override
   public T get(Object object) {
      if (!(object instanceof Class<?> requestedType)) {
         return null;
      } else if (this.exactMatchMap.containsKey(requestedType)) {
         return this.exactMatchMap.get(requestedType);
      } else {
         Class<?> closestKey = this.closestKeyCache.get(requestedType);
         if (closestKey != null) {
            return closestKey == NOT_FOUND_MARKER ? null : this.exactMatchMap.get(closestKey);
         } else {
            closestKey = this.findClosestSupertypeKey(requestedType);
            if (closestKey != null) {
               this.closestKeyCache.put(requestedType, closestKey);
               return this.exactMatchMap.get(closestKey);
            } else {
               this.closestKeyCache.put(requestedType, NOT_FOUND_MARKER);
               return null;
            }
         }
      }
   }

   @Nullable
   private Class<?> findClosestSupertypeKey(Class<?> requestedType) {
      for (Class<?> current = requestedType.getSuperclass(); current != null; current = current.getSuperclass()) {
         if (this.subTypeSupportedKeys.contains(current)) {
            return current;
         }
      }

      return this.findClosestInterfaceKey(requestedType, this.subTypeSupportedKeys);
   }

   @Nullable
   private Class<?> findClosestInterfaceKey(Class<?> clazz, Set<Class<?>> targetKeys) {
      for (Class<?> iface : clazz.getInterfaces()) {
         if (targetKeys.contains(iface)) {
            return iface;
         }

         Class<?> found = this.findClosestInterfaceKey(iface, targetKeys);
         if (found != null) {
            return found;
         }
      }

      return !clazz.isInterface() && clazz.getSuperclass() != null ? this.findClosestInterfaceKey(clazz.getSuperclass(), targetKeys) : null;
   }
}
