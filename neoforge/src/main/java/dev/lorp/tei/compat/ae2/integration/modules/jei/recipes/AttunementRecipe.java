package dev.lorp.tei.compat.ae2.integration.modules.jei.recipes;

import appeng.api.features.P2PTunnelAttunementInternal;
import appeng.api.features.P2PTunnelAttunementInternal.Resultant;
import appeng.core.localization.ItemModText;
import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

public record AttunementRecipe(Ingredient inputs, Item tunnel, @Nullable ResourceLocation uid, Component... description) {
   public static List<AttunementRecipe> createAllRecipes() {
      List<AttunementRecipe> results = new ArrayList<>();

      for (Resultant entry : P2PTunnelAttunementInternal.getApiTunnels()) {
         AttunementRecipe attunementRecipe = createAttunementDisplay(entry);
         if (!attunementRecipe.inputs().isEmpty()) {
            results.add(attunementRecipe);
         }
      }

      for (Entry<TagKey<Item>, Item> entryx : P2PTunnelAttunementInternal.getTagTunnels().entrySet()) {
         TagKey<Item> tagKey = entryx.getKey();
         Item tunnelType = entryx.getValue();
         AttunementRecipe attunementRecipe = createAttunementDisplay(tunnelType, tagKey);
         if (!attunementRecipe.inputs().isEmpty()) {
            results.add(attunementRecipe);
         }
      }

      return results;
   }

   private static AttunementRecipe createAttunementDisplay(Resultant entry) {
      Item tunnelType = entry.tunnelType();
      Stream<ItemStack> inputs = BuiltInRegistries.ITEM.stream().<ItemStack>map(ItemStack::new).filter(entry.stackPredicate());
      return new AttunementRecipe(Ingredient.of(inputs), tunnelType, getUid(tunnelType), ItemModText.P2P_API_ATTUNEMENT.text(), entry.description());
   }

   private static AttunementRecipe createAttunementDisplay(Item tunnelType, TagKey<Item> tagKey) {
      return new AttunementRecipe(Ingredient.of(tagKey), tunnelType, getUid(tunnelType), ItemModText.P2P_TAG_ATTUNEMENT.text());
   }

   @Nullable
   private static ResourceLocation getUid(Item tunnelType) {
      ResourceKey<Item> attunementKey = tunnelType.builtInRegistryHolder().getKey();
      return attunementKey == null ? null : attunementKey.location();
   }
}
