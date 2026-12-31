package mezz.jei.gui.overlay.bookmarks;

import java.util.Optional;
import mezz.jei.api.gui.buttons.ButtonSnapshot;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IBookmarkOverlay;
import net.minecraft.client.gui.navigation.ScreenRectangle;

public class BookmarkOverlay implements IBookmarkOverlay {
   private final IBookmarkOverlay delegate;

   public BookmarkOverlay(IBookmarkOverlay delegate) {
      this.delegate = delegate;
   }

   @Override
   public Optional<ITypedIngredient<?>> getIngredientUnderMouse() {
      return this.delegate.getIngredientUnderMouse();
   }

   @Override
   public <T> T getIngredientUnderMouse(IIngredientType<T> type) {
      return this.delegate.getIngredientUnderMouse(type);
   }

   @Override
   public boolean isListDisplayed() {
      return this.delegate.isListDisplayed();
   }

   @Override
   public boolean hasRoom() {
      return this.delegate.hasRoom();
   }

   @Override
   public ScreenRectangle getBounds() {
      return this.delegate.getBounds();
   }

   @Override
   public ScreenRectangle getGridBounds() {
      return this.delegate.getGridBounds();
   }

   @Override
   public int getPageIndex() {
      return this.delegate.getPageIndex();
   }

   @Override
   public int getPageCount() {
      return this.delegate.getPageCount();
   }

   @Override
   public ButtonSnapshot getNextButton() {
      return this.delegate.getNextButton();
   }

   @Override
   public ButtonSnapshot getBackButton() {
      return this.delegate.getBackButton();
   }
}
