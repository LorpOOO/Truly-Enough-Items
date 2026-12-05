package dev.lorp.tei.lootview.plugin.glm;

import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.Optional;

public interface IGlobalLootModifierAccessor {
   Optional<ILootModifier<?>> getLootModifier(IServerUtils var1, ILootTableIdConditionPredicate var2);
}
