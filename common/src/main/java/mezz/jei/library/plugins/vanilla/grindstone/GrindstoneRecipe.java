package mezz.jei.library.plugins.vanilla.grindstone;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.List;
import mezz.jei.api.recipe.vanilla.IJeiGrindstoneRecipe;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jetbrains.annotations.Nullable;

public final class GrindstoneRecipe implements IJeiGrindstoneRecipe {
   private final List<ItemStack> topInputs;
   private final List<ItemStack> bottomInputs;
   private final List<ItemStack> outputs;
   private final int minXpReward;
   private final int maxXpReward;
   @Nullable
   private final ResourceLocation uid;

   public GrindstoneRecipe(
      List<ItemStack> topInputs, List<ItemStack> bottomInputs, List<ItemStack> outputs, int minXpReward, int maxXpReward, @Nullable ResourceLocation uid
   ) {
      this.topInputs = topInputs;
      this.bottomInputs = bottomInputs;
      this.outputs = outputs;
      this.minXpReward = minXpReward;
      this.maxXpReward = maxXpReward;
      this.uid = uid;
   }

   @Override
   public List<ItemStack> getTopInputs() {
      return this.topInputs;
   }

   @Override
   public List<ItemStack> getBottomInputs() {
      return this.bottomInputs;
   }

   @Override
   public List<ItemStack> getOutputs() {
      return this.outputs;
   }

   @Override
   public int getMinXpReward() {
      return this.minXpReward >= 0 ? this.minXpReward : (experience(this.topInputs) + experience(this.bottomInputs) + 1) / 2;
   }

   @Override
   public int getMaxXpReward() {
      return this.maxXpReward >= 0 ? this.maxXpReward : this.getMinXpReward() * 2;
   }

   @Nullable
   @Override
   public ResourceLocation getUid() {
      return this.uid;
   }

   @Override
   public boolean isOutputRenderOnly() {
      return true;
   }

   private static int experience(List<ItemStack> stacks) {
      int xp = 0;
      if (!stacks.isEmpty()) {
         for (Object2IntMap.Entry<Holder<Enchantment>> e : EnchantmentHelper.getEnchantmentsForCrafting(stacks.getFirst()).entrySet()) {
            if (!e.getKey().is(EnchantmentTags.CURSE)) {
               xp += e.getKey().value().getMinCost(e.getIntValue());
            }
         }
      }

      return xp;
   }
}
