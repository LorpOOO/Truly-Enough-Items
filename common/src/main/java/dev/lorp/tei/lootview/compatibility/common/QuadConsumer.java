package dev.lorp.tei.lootview.compatibility.common;

@FunctionalInterface
public interface QuadConsumer<T, U, V, X> {
   void accept(T var1, U var2, V var3, X var4);
}
