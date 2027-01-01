package dev.lorp.tei.neoforge;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.Platform;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.brewing.BrewingRecipe;
import net.neoforged.neoforge.common.brewing.IBrewingRecipe;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition.IContext;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.datamaps.builtin.Compostable;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import net.neoforged.neoforgespi.language.ModFileScanData.AnnotationData;
import org.objectweb.asm.Type;

public final class NeoForgePlatform implements Platform {
   private static final Type TEI_PLUGIN = Type.getType("Ldev/lorp/tei/api/TeiPlugin;");
   private static final Type JEI_PLUGIN = Type.getType("Lmezz/jei/api/JeiPlugin;");
   private static final Type EMI_ENTRYPOINT = Type.getType("Ldev/emi/emi/api/EmiEntrypoint;");

   @Override
   public String loaderName() {
      return "neoforge";
   }

   @Override
   public boolean isModLoaded(String modId) {
      return ModList.get() != null && ModList.get().isLoaded(modId);
   }

   @Override
   public Optional<String> modName(String modId) {
      return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getDisplayName());
   }

   @Override
   public Optional<String> modVersion(String modId) {
      return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getVersion().toString());
   }

   @Override
   public List<String> modIds() {
      return ModList.get().getMods().stream().<String>map(IModInfo::getModId).toList();
   }

   @Override
   public Path configDir() {
      return FMLPaths.CONFIGDIR.get();
   }

   @Override
   public Path gameDir() {
      return FMLPaths.GAMEDIR.get();
   }

   @Override
   public net.minecraft.server.packs.repository.PackRepository dataPacks(net.minecraft.world.level.validation.DirectoryValidator validator) {
      var packs = new net.minecraft.server.packs.repository.PackRepository(new net.minecraft.server.packs.repository.ServerPacksSource(validator));
      net.neoforged.neoforge.resource.ResourcePackLoader.populatePackRepository(packs, net.minecraft.server.packs.PackType.SERVER_DATA, false);
      return packs;
   }

   @Override
   public List<net.minecraft.resources.RegistryDataLoader.RegistryData<?>> worldgenRegistries() {
      return net.neoforged.neoforge.registries.DataPackRegistriesHooks.getDataPackRegistries();
   }

   @Override
   public void modifyWorldgen(net.minecraft.core.RegistryAccess registries) {
      List<net.neoforged.neoforge.common.world.BiomeModifier> biomes = registries.registryOrThrow(
            net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIERS
         )
         .stream()
         .toList();
      registries.registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
         .holders()
         .forEach(h -> h.value().modifiableBiomeInfo().applyBiomeModifiers(h, biomes, registries));
      List<net.neoforged.neoforge.common.world.StructureModifier> structures = registries.registryOrThrow(
            net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS
         )
         .stream()
         .toList();
      registries.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
         .holders()
         .forEach(h -> h.value().modifiableStructureInfo().applyStructureModifiers(h, structures));
   }

   @Override
   public boolean isDevelopment() {
      return !FMLEnvironment.production;
   }

   @Override
   public boolean isClient() {
      return FMLEnvironment.dist.isClient();
   }

   @Override
   public DynamicOps<JsonElement> dataOps(Provider registries) {
      return new ConditionalOps(RegistryOps.create(JsonOps.INSTANCE, registries), IContext.EMPTY);
   }

   @Override
   public <T> Codec<Optional<T>> conditionalCodec(Codec<T> codec) {
      return ConditionalOps.createConditionalCodec(codec);
   }

   static FluidStack toNeo(TeiFluidStack f) {
      return f.isEmpty() ? FluidStack.EMPTY : new FluidStack(f.getFluid().builtInRegistryHolder(), f.getAmount(), f.getComponentsPatch());
   }

   @Override
   public Component fluidName(TeiFluidStack fluid) {
      return toNeo(fluid.isEmpty() ? fluid.copyWithAmount(1000L) : fluid).getHoverName();
   }

   @Override
   public boolean isLighterThanAir(Fluid fluid) {
      return fluid.getFluidType().isLighterThanAir();
   }

   @Override
   public Optional<TeiFluidStack> toTeiFluid(Object platformFluid) {
      if (platformFluid instanceof FluidStack fs) {
         return Optional.of(new TeiFluidStack(fs.getFluid(), (long)fs.getAmount(), fs.getComponentsPatch()));
      } else {
         return platformFluid instanceof TeiFluidStack t ? Optional.of(t) : Optional.empty();
      }
   }

   @Override
   public Object toJeiFluid(TeiFluidStack fluid) {
      return toNeo(fluid);
   }

   @Override
   public IIngredientType<?> jeiFluidType() {
      return NeoForgeTypes.FLUID_STACK;
   }

   @Override
   public ItemStack craftingRemainder(ItemStack stack) {
      return stack.hasCraftingRemainingItem() ? stack.getCraftingRemainingItem() : ItemStack.EMPTY;
   }

   @Override
   public ItemStack drainedContainer(ItemStack stack) {
      try {
         ItemStack copy = stack.copyWithCount(1);
         net.neoforged.neoforge.fluids.capability.IFluidHandlerItem h = copy.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
         if (h == null || h.drain(1000, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty()) {
            return ItemStack.EMPTY;
         } else {
            return h.getContainer().copy();
         }
      } catch (Throwable t) {
         return ItemStack.EMPTY;
      }
   }

   @Override
   public int burnTime(ItemStack stack) {
      return stack.getBurnTime(null);
   }

   @Override
   public boolean anvilAccepts(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment, ItemStack book) {
      return stack.supportsEnchantment(enchantment) && stack.isBookEnchantable(book);
   }

   @Override
   public float compostChance(Item item) {
      Compostable c = (Compostable)item.builtInRegistryHolder().getData(NeoForgeDataMaps.COMPOSTABLES);
      return c == null ? 0.0F : c.chance();
   }

   @Override
   public Block strippedBlock(Block block) {
      try {
         net.minecraft.world.level.block.state.BlockState stripped = net.minecraft.world.item.AxeItem.getAxeStrippingState(block.defaultBlockState());
         return stripped == null ? null : stripped.getBlock();
      } catch (IllegalArgumentException e) {
         return null;
      }
   }

   @Override
   public List<Platform.BrewingMix> extraBrewingRecipes(PotionBrewing brewing) {
      List<Platform.BrewingMix> out = new ArrayList<>();

      for (IBrewingRecipe rec : brewing.getRecipes()) {
         if (rec instanceof BrewingRecipe br) {
            out.add(new Platform.BrewingMix(br.getInput(), br.getIngredient(), br.getOutput()));
         }
      }

      return out;
   }

   @Override
   public Ingredient exactIngredient(ItemStack stack) {
      return DataComponentIngredient.of(false, stack);
   }

   @Override
   public List<Platform.PluginCandidate> plugins(Platform.PluginKind kind) {
      Type annotation = switch (kind) {
         case TEI -> TEI_PLUGIN;
         case JEI -> JEI_PLUGIN;
         case EMI -> EMI_ENTRYPOINT;
      };
      List<Platform.PluginCandidate> out = new ArrayList<>();

      for (ModFileScanData data : ModList.get().getAllScanData()) {
         String modId = "unknown";
         List<String> modIds = new ArrayList<>();

         try {
            for (IModFileInfo file : data.getIModInfoData()) {
               for (IModInfo mod : file.getMods()) {
                  modIds.add(mod.getModId());
               }
            }

            if (!modIds.isEmpty()) {
               modId = modIds.getFirst();
            }
         } catch (Throwable var9) {
         }

         for (AnnotationData a : data.getAnnotations()) {
            if (annotation.equals(a.annotationType())) {
               String className = a.clazz().getClassName();
               out.add(new Platform.PluginCandidate(className, modIds.size() > 1 ? ownerOf(className, modIds, modId) : modId));
            }
         }
      }

      return out;
   }

   private static String ownerOf(String className, List<String> modIds, String fallback) {
      List<String> segments = List.of(className.split("\\."));
      String best = null;

      for (String id : modIds) {
         if (segments.contains(id) && (best == null || id.length() > best.length())) {
            best = id;
         }
      }

      return best != null ? best : fallback;
   }
}
