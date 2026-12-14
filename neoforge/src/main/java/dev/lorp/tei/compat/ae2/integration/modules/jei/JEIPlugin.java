package dev.lorp.tei.compat.ae2.integration.modules.jei;

import appeng.api.config.CondenserOutput;
import appeng.client.gui.AEBaseScreen;
import appeng.core.AEConfig;
import appeng.core.AppEng;
import appeng.core.FacadeCreativeTab;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.core.localization.GuiText;
import appeng.core.localization.ItemModText;
import appeng.integration.abstraction.ItemListMod;
import appeng.integration.abstraction.ItemListModAdapter;
import appeng.items.parts.FacadeItem;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.me.items.WirelessCraftingTermMenu;
import appeng.recipes.AERecipeTypes;
import dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverters;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.AttunementCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.CertusGrowthCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.ChargerCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.CondenserCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.EntropyManipulatorCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.InscriberRecipeCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.TransformCategory;
import dev.lorp.tei.compat.ae2.integration.modules.jei.converters.FluidIngredientConverter;
import dev.lorp.tei.compat.ae2.integration.modules.jei.converters.ItemIngredientConverter;
import dev.lorp.tei.compat.ae2.integration.modules.jei.recipes.AttunementRecipe;
import dev.lorp.tei.compat.ae2.integration.modules.jei.subtypes.FacadeSubtypeInterpreter;
import dev.lorp.tei.compat.ae2.integration.modules.jei.transfer.EncodePatternTransferHandler;
import dev.lorp.tei.compat.ae2.integration.modules.jei.transfer.UseCraftingRecipeTransfer;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IIngredientVisibility;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

@JeiPlugin
public class JEIPlugin implements IModPlugin {
   public static final ResourceLocation TEXTURE = AppEng.makeId("textures/guis/jei.png");
   private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("ae2", "core");

   public JEIPlugin() {
      IngredientConverters.register(new ItemIngredientConverter());
      IngredientConverters.register(new FluidIngredientConverter());
      ItemListMod.setAdapter(new JeiRuntimeAdapter());
   }

   @Override
   public ResourceLocation getPluginUid() {
      return ID;
   }

   @Override
   public void registerItemSubtypes(ISubtypeRegistration subtypeRegistry) {
      subtypeRegistry.registerSubtypeInterpreter(AEItems.FACADE.asItem(), FacadeSubtypeInterpreter.INSTANCE);
   }

   @Override
   public void registerCategories(IRecipeCategoryRegistration registry) {
      IJeiHelpers jeiHelpers = registry.getJeiHelpers();
      IGuiHelper guiHelper = jeiHelpers.getGuiHelper();
      registry.addRecipeCategories(
         new TransformCategory(guiHelper),
         new CondenserCategory(guiHelper),
         new InscriberRecipeCategory(guiHelper),
         new ChargerCategory(guiHelper),
         new AttunementCategory(guiHelper),
         new CertusGrowthCategory(guiHelper),
         new EntropyManipulatorCategory(guiHelper)
      );
   }

   @Override
   public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
      IJeiHelpers jeiHelpers = registration.getJeiHelpers();
      IIngredientVisibility ingredientVisibility = jeiHelpers.getIngredientVisibility();
      IRecipeTransferHandlerHelper transferHelper = registration.getTransferHelper();
      registration.addRecipeTransferHandler(
         new UseCraftingRecipeTransfer<>(CraftingTermMenu.class, CraftingTermMenu.TYPE, transferHelper), RecipeTypes.CRAFTING
      );
      registration.addRecipeTransferHandler(
         new UseCraftingRecipeTransfer(WirelessCraftingTermMenu.class, WirelessCraftingTermMenu.TYPE, transferHelper), RecipeTypes.CRAFTING
      );
      registration.addUniversalRecipeTransferHandler(
         new EncodePatternTransferHandler<>(PatternEncodingTermMenu.TYPE, PatternEncodingTermMenu.class, transferHelper, ingredientVisibility)
      );
   }

   @Override
   public void registerRecipes(IRecipeRegistration registration) {
      ClientLevel level = Objects.requireNonNull(Minecraft.getInstance().level);
      RecipeManager recipeManager = level.getRecipeManager();
      registration.addRecipes(InscriberRecipeCategory.RECIPE_TYPE, recipeManager.getAllRecipesFor(AERecipeTypes.INSCRIBER));
      registration.addRecipes(ChargerCategory.RECIPE_TYPE, recipeManager.getAllRecipesFor(AERecipeTypes.CHARGER));
      registration.addRecipes(CondenserCategory.RECIPE_TYPE, List.of(CondenserOutput.MATTER_BALLS, CondenserOutput.SINGULARITY));
      registration.addRecipes(EntropyManipulatorCategory.RECIPE_TYPE, recipeManager.getAllRecipesFor(AERecipeTypes.ENTROPY));
      registration.addRecipes(TransformCategory.RECIPE_TYPE, recipeManager.getAllRecipesFor(AERecipeTypes.TRANSFORM));
      registration.addRecipes(AttunementCategory.RECIPE_TYPE, AttunementRecipe.createAllRecipes());
      registration.addRecipes(CertusGrowthCategory.TYPE, List.of(CertusGrowthCategory.Page.values()));
      List<ItemStack> presses = List.of(
         AEItems.LOGIC_PROCESSOR_PRESS.stack(),
         AEItems.CALCULATION_PROCESSOR_PRESS.stack(),
         AEItems.ENGINEERING_PROCESSOR_PRESS.stack(),
         AEItems.SILICON_PRESS.stack()
      );
      registration.addItemStackInfo(presses, GuiText.inWorldCraftingPresses.text());
      registration.addIngredientInfo(AEBlocks.CRANK, ItemModText.CRANK_DESCRIPTION.text());
   }

   @Override
   public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
      registration.addRecipeCatalyst(AEBlocks.CONDENSER, CondenserCategory.RECIPE_TYPE);
      registration.addRecipeCatalyst(AEBlocks.INSCRIBER, InscriberRecipeCategory.RECIPE_TYPE);
      registration.addRecipeCatalysts(RecipeTypes.CRAFTING, AEParts.CRAFTING_TERMINAL, AEItems.WIRELESS_CRAFTING_TERMINAL);
      registration.addRecipeCatalysts(ChargerCategory.RECIPE_TYPE, AEBlocks.CHARGER, AEBlocks.CRANK);
      registration.addRecipeCatalyst(AEItems.ENTROPY_MANIPULATOR, EntropyManipulatorCategory.RECIPE_TYPE);
   }

   @Override
   public void registerAdvanced(IAdvancedRegistration registration) {
      if (AEConfig.instance().isEnableFacadeRecipesInRecipeViewer()) {
         IVanillaRecipeFactory vanillaRecipeFactory = registration.getJeiHelpers().getVanillaRecipeFactory();
         FacadeItem itemFacade = (FacadeItem)AEItems.FACADE.asItem();
         ItemStack cableAnchor = AEParts.CABLE_ANCHOR.stack();
         FacadeRegistryPlugin facadeRegistryPlugin = new FacadeRegistryPlugin(vanillaRecipeFactory, itemFacade, cableAnchor);
         registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, facadeRegistryPlugin);
      }
   }

   @Override
   public void registerGuiHandlers(IGuiHandlerRegistration registration) {
      IIngredientManager ingredientManager = registration.getJeiHelpers().getIngredientManager();
      registration.addGenericGuiContainerHandler(AEBaseScreen.class, new AEGuiContainerHandler(ingredientManager));
      Class<AEBaseScreen<?>> aeBaseScreenClass = (Class<AEBaseScreen<?>>)(Object)AEBaseScreen.class;
      registration.addGhostIngredientHandler(aeBaseScreenClass, new GhostIngredientHandler());
   }

   @Override
   public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
      // onRuntimeUnavailable swaps in a no-op adapter on every index rebuild, and this plugin is not constructed again.
      ItemListMod.setAdapter(new JeiRuntimeAdapter());
      IIngredientManager ingredientManager = jeiRuntime.getIngredientManager();
      AEConfig config = AEConfig.instance();
      if (!config.isDebugToolsEnabled()) {
         ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, getDebugTools());
      }

      if (!config.isEnableFacadesInRecipeViewer()) {
         ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, FacadeCreativeTab.getDisplayItems());
      }
   }

   @Override
   public void onRuntimeUnavailable() {
      ItemListMod.setAdapter(ItemListModAdapter.none());
   }

   private static Collection<ItemStack> getDebugTools() {
      return List.of(
         AEBlocks.DEBUG_CUBE_GEN.stack(),
         AEBlocks.DEBUG_ENERGY_GEN.stack(),
         AEBlocks.DEBUG_ITEM_GEN.stack(),
         AEBlocks.DEBUG_PHANTOM_NODE.stack(),
         AEItems.DEBUG_CARD.stack(),
         AEItems.DEBUG_ERASER.stack(),
         AEItems.DEBUG_METEORITE_PLACER.stack(),
         AEItems.DEBUG_REPLICATOR_CARD.stack()
      );
   }
}
