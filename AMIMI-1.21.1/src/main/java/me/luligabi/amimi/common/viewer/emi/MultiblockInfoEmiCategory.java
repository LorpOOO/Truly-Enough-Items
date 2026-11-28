package me.luligabi.amimi.common.viewer.emi;

import aztech.modern_industrialization.MIItem;
import aztech.modern_industrialization.compat.rei.machines.ReiMachineRecipes;
import brachy.modularui.integration.emi.recipe.ModularUIEmiRecipe;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import me.luligabi.amimi.common.AMIMI;
import me.luligabi.amimi.common.util.Lang;
import me.luligabi.amimi.common.util.MultiblockSet;
import me.luligabi.amimi.common.viewer.MultiblockPreviewWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

public class MultiblockInfoEmiCategory extends EmiRecipeCategory {

    public static final MultiblockInfoEmiCategory INSTANCE = new MultiblockInfoEmiCategory();

    private MultiblockInfoEmiCategory() {
        super(AMIMI.id("multiblock_info"), EmiStack.of(MIItem.WRENCH.asItem()));
    }

    public static void registerDisplays(EmiRegistry registry) {
        // Filter out hidden through tags and EmiRegistry#isStackDisabled
        final List<MultiblockSet> visible = MultiblockSet.fromShapes(ReiMachineRecipes.multiblockShapes, Minecraft.getInstance().level.registryAccess()).stream()
                .filter(ms -> !isHidden(registry, ms))
                .toList();

        // Entries removed through EmiRegistry#removeEmiStacks (e.g. KubeJS RecipeViewerEvents.removeEntries/removeEntriesCompletely)
        // are not visible to EmiRegistry#isStackDisabled, so they must be checked after every plugin has registered.
        // Tested in Statech Industry 2
        registry.addDeferredRecipes(consumer -> visible.stream()
                .filter(ms -> !isRemovedByPlugin(ms))
                .map(MultiblockInfoEmiWrapper::new)
                .forEach(consumer));
    }

    @Override
    public Component getName() {
        return Lang.CATEGORY_NAME.text();
    }

    public static class MultiblockInfoEmiWrapper extends ModularUIEmiRecipe {

        private final MultiblockSet multiblockSet;
        private final EmiStack controllerStack;
        private final List<EmiIngredient> inputs;

        public MultiblockInfoEmiWrapper(final MultiblockSet multiblockSet) {
            super(multiblockSet.machine(), () -> new MultiblockPreviewWidget(multiblockSet, null, 150, 135));
            this.multiblockSet = multiblockSet;
            this.controllerStack = EmiStack.of(BuiltInRegistries.ITEM.get(multiblockSet.machine()).getDefaultInstance());
            this.inputs = Stream.concat(
                    Stream.of(controllerStack),
                    multiblockSet.materials().stream().map(EmiIngredient::of))
                .toList();
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return INSTANCE;
        }

        @Override
        public @Nullable ResourceLocation getId() {
            return this.multiblockSet.getCategoryId();
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(controllerStack);
        }
    }

    @SuppressWarnings({"UnstableApiUsage", "deprecation"})
    private static boolean isHidden(EmiRegistry registry, MultiblockSet ms) {
        final Block block = BuiltInRegistries.BLOCK.get(ms.machine());
        final Item item = BuiltInRegistries.ITEM.get(ms.machine());
        return registry.isStackDisabled(EmiStack.of(item)) ||
               block.builtInRegistryHolder().is(Tags.Blocks.HIDDEN_FROM_RECIPE_VIEWERS) ||
               item.builtInRegistryHolder().is(Tags.Items.HIDDEN_FROM_RECIPE_VIEWERS);
    }

    @SuppressWarnings("unchecked")
    private static boolean isRemovedByPlugin(MultiblockSet ms) {
        try {
            final Field field = Class.forName("dev.emi.emi.registry.EmiStackList").getField("invalidators");
            final List<Predicate<EmiStack>> invalidators = (List<Predicate<EmiStack>>) field.get(null);
            final EmiStack stack = EmiStack.of(BuiltInRegistries.ITEM.get(ms.machine()));
            return invalidators.stream().anyMatch(p -> p.test(stack));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}