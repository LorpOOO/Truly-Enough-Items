package dev.lorp.tei.lootview.plugin.mods;

public abstract class BaseAccessor<T> {
   protected final T parent;

   public BaseAccessor(T parent) {
      this.parent = parent;
   }
}
