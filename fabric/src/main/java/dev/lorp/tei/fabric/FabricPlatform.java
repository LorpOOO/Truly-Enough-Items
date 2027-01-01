package dev.lorp.tei.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.compat.descriptions.VersionRanges;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.Platform;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.fabric.constants.FabricTypes;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.fabric.ingredients.fluids.JeiFluidIngredient;
import mezz.jei.api.ingredients.IIngredientType;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.material.Fluid;

public final class FabricPlatform implements Platform {
   private static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000L;

   @Override
   public String loaderName() {
      return "fabric";
   }

   @Override
   public boolean isModLoaded(String modId) {
      return FabricLoader.getInstance().isModLoaded(modId);
   }

   @Override
   public Optional<String> modName(String modId) {
      return FabricLoader.getInstance().getModContainer(modId).map(c -> c.getMetadata().getName());
   }

   @Override
   public Optional<String> modVersion(String modId) {
      return FabricLoader.getInstance().getModContainer(modId).map(c -> c.getMetadata().getVersion().getFriendlyString());
   }

   @Override
   public List<String> modIds() {
      return FabricLoader.getInstance().getAllMods().stream().map(c -> c.getMetadata().getId()).toList();
   }

   @Override
   public Path configDir() {
      return FabricLoader.getInstance().getConfigDir();
   }

   @Override
   public Path gameDir() {
      return FabricLoader.getInstance().getGameDir();
   }

   @Override
   public net.minecraft.server.packs.repository.PackRepository dataPacks(net.minecraft.world.level.validation.DirectoryValidator validator) {
      return new net.minecraft.server.packs.repository.PackRepository(
         new net.minecraft.server.packs.repository.ServerPacksSource(validator),
         new net.fabricmc.fabric.impl.resource.loader.ModResourcePackCreator(net.minecraft.server.packs.PackType.SERVER_DATA)
      );
   }

   @Override
   public List<net.minecraft.resources.RegistryDataLoader.RegistryData<?>> worldgenRegistries() {
      return net.fabricmc.fabric.impl.registry.sync.DynamicRegistriesImpl.getDynamicRegistries();
   }

   @Override
   public void modifyWorldgen(net.minecraft.core.RegistryAccess registries) {
      net.fabricmc.fabric.impl.biome.modification.BiomeModificationImpl.INSTANCE.finalizeWorldGen(registries);
   }

   @Override
   public boolean isDevelopment() {
      return FabricLoader.getInstance().isDevelopmentEnvironment();
   }

   @Override
   public boolean isClient() {
      return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
   }

   @Override
   public DynamicOps<JsonElement> dataOps(Provider registries) {
      return RegistryOps.create(JsonOps.INSTANCE, registries);
   }

   @Override
   public <T> Codec<Optional<T>> conditionalCodec(Codec<T> codec) {
      return Codec.of(codec.<Optional<T>>comap(o -> o.orElseThrow()), new com.mojang.serialization.Decoder<Optional<T>>() {
         @Override
         public <O> DataResult<Pair<Optional<T>, O>> decode(DynamicOps<O> ops, O input) {
            JsonElement json = ops.convertTo(JsonOps.INSTANCE, input);
            if (json instanceof JsonObject o && !conditionsPass(o)) {
               return DataResult.success(Pair.of(Optional.empty(), input));
            }

            return codec.decode(ops, input).map(p -> p.mapFirst(Optional::of));
         }
      });
   }

   private static boolean conditionsPass(JsonObject o) {
      for (String key : List.of("neoforge:conditions", "fabric:load_conditions")) {
         if (o.has(key)) {
            JsonElement el = o.get(key);
            List<JsonElement> list = el.isJsonArray() ? el.getAsJsonArray().asList() : List.of(el);

            for (JsonElement c : list) {
               if (!condition(c)) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   private static boolean condition(JsonElement el) {
      if (!el.isJsonObject()) {
         return true;
      }

      JsonObject c = el.getAsJsonObject();
      String type = c.has("type") ? c.get("type").getAsString() : (c.has("condition") ? c.get("condition").getAsString() : "");

      try {
         return switch (type) {
            case "neoforge:true", "fabric:true" -> true;
            case "neoforge:false" -> false;
            case "neoforge:mod_loaded" -> FabricLoader.getInstance().isModLoaded(c.get("modid").getAsString());
            case "fabric:all_mods_loaded" -> c.getAsJsonArray("values").asList().stream().allMatch(v -> FabricLoader.getInstance().isModLoaded(v.getAsString()));
            case "fabric:any_mods_loaded" -> c.getAsJsonArray("values").asList().stream().anyMatch(v -> FabricLoader.getInstance().isModLoaded(v.getAsString()));
            case "neoforge:not", "fabric:not" -> !condition(c.get("value"));
            case "neoforge:and", "fabric:and" -> c.getAsJsonArray("values").asList().stream().allMatch(FabricPlatform::condition);
            case "neoforge:or", "fabric:or" -> c.getAsJsonArray("values").asList().stream().anyMatch(FabricPlatform::condition);
            case "neoforge:item_exists" -> BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(c.get("item").getAsString()));
            case "tei:mod_version_range" -> VersionRanges.modInRange(c.get("modid").getAsString(), c.get("versionRange").getAsString());
            default -> {
               TrulyEnoughItems.LOGGER.debug("[TEI] Unknown data condition {}, treated as not met", type);
               yield false;
            }
         };
      } catch (RuntimeException e) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Bad data condition {}: {}", c, e.toString());
         return false;
      }
   }

   private static FluidVariant variant(TeiFluidStack f) {
      return FluidVariant.of(f.getFluid(), f.getComponentsPatch());
   }

   @Override
   public Component fluidName(TeiFluidStack fluid) {
      return FluidVariantAttributes.getName(variant(fluid));
   }

   @Override
   public boolean isLighterThanAir(Fluid fluid) {
      return FluidVariantAttributes.isLighterThanAir(FluidVariant.of(fluid));
   }

   @Override
   public Optional<TeiFluidStack> toTeiFluid(Object platformFluid) {
      if (platformFluid instanceof IJeiFluidIngredient j) {
         return Optional.of(new TeiFluidStack(j.getFluidVariant().getFluid(), this.fromJeiAmount(j.getAmount()), j.getFluidVariant().getComponents()));
      } else if (platformFluid instanceof FluidVariant v) {
         return Optional.of(new TeiFluidStack(v.getFluid(), 1000L, v.getComponents()));
      } else {
         return platformFluid instanceof TeiFluidStack t ? Optional.of(t) : Optional.empty();
      }
   }

   @Override
   public long jeiFluidUnit() {
      return DROPLETS_PER_MB;
   }

   @Override
   public Object toJeiFluid(TeiFluidStack fluid) {
      return new JeiFluidIngredient(variant(fluid), fluid.getAmountLong() * DROPLETS_PER_MB);
   }

   @Override
   public IIngredientType<?> jeiFluidType() {
      return FabricTypes.FLUID_STACK;
   }

   @Override
   public ItemStack craftingRemainder(ItemStack stack) {
      return stack.getRecipeRemainder();
   }

   @Override
   public int burnTime(ItemStack stack) {
      Integer t = FuelRegistry.INSTANCE.get(stack.getItem());
      return t == null ? 0 : t;
   }

   @Override
   public boolean anvilAccepts(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment, ItemStack book) {
      return stack.canBeEnchantedWith(enchantment, net.fabricmc.fabric.api.item.v1.EnchantingContext.ACCEPTABLE);
   }

   @Override
   public float compostChance(Item item) {
      return ComposterBlock.COMPOSTABLES.getFloat(item);
   }

   @Override
   public Block strippedBlock(Block block) {
      return AxeItem.STRIPPABLES.get(block);
   }

   @Override
   public List<Platform.BrewingMix> extraBrewingRecipes(PotionBrewing brewing) {
      return List.of();
   }

   @Override
   public Ingredient exactIngredient(ItemStack stack) {
      return DefaultCustomIngredients.components(Ingredient.of(stack.getItem()), stack.getComponentsPatch());
   }

   @Override
   public List<Platform.PluginCandidate> plugins(Platform.PluginKind kind) {
      String key = switch (kind) {
         case TEI -> "tei";
         case JEI -> "jei_mod_plugin";
         case EMI -> "emi";
      };
      List<Platform.PluginCandidate> out = new ArrayList<>();

      for (EntrypointContainer<Object> c : FabricLoader.getInstance().getEntrypointContainers(key, Object.class)) {
         ModContainer mod = c.getProvider();

         try {
            out.add(new Platform.PluginCandidate(c.getEntrypoint().getClass().getName(), mod.getMetadata().getId()));
         } catch (Throwable e) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not load {} plugin from {}: {}", key, mod.getMetadata().getId(), e.toString());
         }
      }

      return out;
   }
}
