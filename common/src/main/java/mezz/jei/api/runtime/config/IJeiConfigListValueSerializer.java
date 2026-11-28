package mezz.jei.api.runtime.config;

import java.util.List;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@Deprecated(
   since = "19.55.0",
   forRemoval = true
)
@NonExtendable
public interface IJeiConfigListValueSerializer<T> extends IJeiConfigValueSerializer<List<T>> {
   IJeiConfigValueSerializer<T> getListValueSerializer();
}
