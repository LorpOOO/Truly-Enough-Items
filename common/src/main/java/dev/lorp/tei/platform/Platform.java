package dev.lorp.tei.platform;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import dev.lorp.tei.fluid.TeiFluidStack;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.ingredients.IIngredientType;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.jetbrains.annotations.Nullable;

public interface Platform {
   String loaderName();

   boolean isModLoaded(String var1);

   Optional<String> modName(String var1);

   Optional<String> modVersion(String var1);

   List<String> modIds();

   Path configDir();

   Path gameDir();

   PackRepository dataPacks(DirectoryValidator validator);

   default List<RegistryDataLoader.RegistryData<?>> worldgenRegistries() {
      return RegistryDataLoader.WORLDGEN_REGISTRIES;
   }

   default void modifyWorldgen(RegistryAccess registries) {
   }

   boolean isDevelopment();

   boolean isClient();

   List<Platform.PluginCandidate> plugins(Platform.PluginKind var1);

   DynamicOps<JsonElement> dataOps(Provider var1);

   <T> Codec<Optional<T>> conditionalCodec(Codec<T> var1);

   Component fluidName(TeiFluidStack var1);

   boolean isLighterThanAir(Fluid var1);

   Optional<TeiFluidStack> toTeiFluid(Object var1);

   Object toJeiFluid(TeiFluidStack var1);

   default long jeiFluidUnit() {
      return 1L;
   }

   default long fromJeiAmount(long amount) {
      return amount <= 0L ? 0L : Math.max(1L, amount / this.jeiFluidUnit());
   }

   IIngredientType<?> jeiFluidType();

   ItemStack craftingRemainder(ItemStack var1);

   int burnTime(ItemStack var1);

   default ItemStack drainedContainer(ItemStack stack) {
      return ItemStack.EMPTY;
   }

   default boolean anvilAccepts(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment, ItemStack book) {
      return enchantment.value().canEnchant(stack);
   }

   float compostChance(Item var1);

   @Nullable
   Block strippedBlock(Block var1);

   List<Platform.BrewingMix> extraBrewingRecipes(PotionBrewing var1);

   Ingredient exactIngredient(ItemStack var1);

   public static record BrewingMix(Ingredient input, Ingredient ingredient, ItemStack output) {
   }

   public static record PluginCandidate(String className, String modId) {
   }

   public static enum PluginKind {
      TEI,
      JEI,
      EMI;
   }
}
