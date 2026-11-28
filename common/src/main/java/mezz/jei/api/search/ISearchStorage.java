package mezz.jei.api.search;

import java.util.Collection;
import java.util.function.Consumer;

public interface ISearchStorage<T> {
   void getSearchResults(String var1, Consumer<Collection<T>> var2);

   void getAllElements(Consumer<Collection<T>> var1);

   void put(String var1, T var2);

   default boolean supportsDeletion() {
      return false;
   }

   default boolean removeAll(Collection<T> values) {
      throw new UnsupportedOperationException("Search storage does not support deletion");
   }

   String statistics();
}
