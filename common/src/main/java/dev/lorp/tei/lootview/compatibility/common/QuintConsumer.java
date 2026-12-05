package dev.lorp.tei.lootview.compatibility.common;

@FunctionalInterface
public interface QuintConsumer<T, U, V, X, Y> {
   void accept(T var1, U var2, V var3, X var4, Y var5);
}
