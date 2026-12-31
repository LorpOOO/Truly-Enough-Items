package dev.lorp.tei.client.gui;

import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import java.util.List;
import java.util.function.UnaryOperator;
import org.jetbrains.annotations.Nullable;

public final class RecipeGroup {
   private final TeiCategory category;
   private List<TeiDisplay> displays;
   @Nullable
   private UnaryOperator<List<TeiDisplay>> pending;

   public RecipeGroup(TeiCategory category, List<TeiDisplay> displays) {
      this(category, displays, null);
   }

   private RecipeGroup(TeiCategory category, List<TeiDisplay> displays, @Nullable UnaryOperator<List<TeiDisplay>> pending) {
      this.category = category;
      this.displays = displays;
      this.pending = pending;
   }

   public TeiCategory category() {
      return this.category;
   }

   public boolean ready() {
      return this.pending == null;
   }

   public TeiDisplay sample() {
      return this.displays.getFirst();
   }

   public int size() {
      return this.displays.size();
   }

   public List<TeiDisplay> displays() {
      UnaryOperator<List<TeiDisplay>> work = this.pending;
      if (work != null) {
         this.displays = List.copyOf(work.apply(this.displays));
         this.pending = null;
      }

      return this.displays;
   }

   public RecipeGroup later(UnaryOperator<List<TeiDisplay>> work) {
      UnaryOperator<List<TeiDisplay>> before = this.pending;
      return new RecipeGroup(this.category, this.displays, before == null ? work : list -> work.apply(before.apply(list)));
   }
}
