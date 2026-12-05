package dev.lorp.tei.lootview.core.api;

import com.mojang.datafixers.util.Either;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public interface ICoreWidgetUtils<TDataNode extends ICoreDataNode<?>> {
   void addSlotWidget(Either<ItemStack, TagKey<? extends ItemLike>> var1, TDataNode var2, RelativeRect var3);
}
