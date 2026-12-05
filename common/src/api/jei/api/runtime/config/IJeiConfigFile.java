package mezz.jei.api.runtime.config;

import java.nio.file.Path;
import java.util.List;
import org.jetbrains.annotations.Unmodifiable;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@Deprecated(
   since = "19.55.0",
   forRemoval = true
)
@NonExtendable
public interface IJeiConfigFile {
   Path getPath();

   @Unmodifiable
   List<? extends IJeiConfigCategory> getCategories();
}
