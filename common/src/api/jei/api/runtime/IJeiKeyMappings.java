package mezz.jei.api.runtime;

import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IJeiKeyMappings {
   IJeiKeyMapping getShowRecipe();

   IJeiKeyMapping getShowUses();

   IJeiKeyMapping getBookmark();
}
