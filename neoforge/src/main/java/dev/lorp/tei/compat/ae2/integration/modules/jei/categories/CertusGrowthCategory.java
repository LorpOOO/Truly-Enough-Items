package dev.lorp.tei.compat.ae2.integration.modules.jei.categories;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.localization.ItemModText;
import dev.lorp.tei.compat.ae2.integration.modules.jei.drawables.CyclingDrawable;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class CertusGrowthCategory extends ViewBasedCategory<CertusGrowthCategory.Page> {
   public static final RecipeType<CertusGrowthCategory.Page> TYPE = RecipeType.create("ae2", "certus_growth", CertusGrowthCategory.Page.class);
   private final List<ItemStack> BUDDING_QUARTZ_VARIANTS = List.of(
      AEBlocks.DAMAGED_BUDDING_QUARTZ.stack(),
      AEBlocks.CHIPPED_BUDDING_QUARTZ.stack(),
      AEBlocks.FLAWED_BUDDING_QUARTZ.stack(),
      AEBlocks.FLAWLESS_BUDDING_QUARTZ.stack()
   );
   private final List<ItemStack> BUDDING_QUARTZ_DECAY_ORDER = List.of(
      AEBlocks.QUARTZ_BLOCK.stack(), AEBlocks.DAMAGED_BUDDING_QUARTZ.stack(), AEBlocks.CHIPPED_BUDDING_QUARTZ.stack(), AEBlocks.FLAWED_BUDDING_QUARTZ.stack()
   );
   private final List<ItemStack> BUD_GROWTH_STAGES = List.of(
      AEBlocks.SMALL_QUARTZ_BUD.stack(), AEBlocks.MEDIUM_QUARTZ_BUD.stack(), AEBlocks.LARGE_QUARTZ_BUD.stack(), AEBlocks.QUARTZ_CLUSTER.stack()
   );
   private final int centerX = 75;

   public CertusGrowthCategory(IGuiHelper guiHelper) {
      super(
         TYPE,
         ItemModText.CERTUS_QUARTZ_GROWTH.text(),
         CyclingDrawable.forItems(guiHelper, AEBlocks.SMALL_QUARTZ_BUD, AEBlocks.MEDIUM_QUARTZ_BUD, AEBlocks.LARGE_QUARTZ_BUD, AEBlocks.QUARTZ_CLUSTER),
         150,
         60
      );
   }

   protected ViewBasedCategory.View getView(CertusGrowthCategory.Page page) {
      return (ViewBasedCategory.View)(switch (page) {
         case BUD_GROWTH -> new CertusGrowthCategory.BudGrowthView();
         case BUD_LOOT, CLUSTER_LOOT -> new CertusGrowthCategory.LootView(page);
         case BUDDING_QUARTZ_DECAY -> new CertusGrowthCategory.BuddingQuartzDecayView();
         case BUDDING_QUARTZ_MOVING -> new CertusGrowthCategory.BuddingQuartzMovingView();
         case GETTING_BUDDING_QUARTZ -> new CertusGrowthCategory.GettingBuddingQuartzView();
         case FLAWLESS_BUDDING_QUARTZ -> new CertusGrowthCategory.FlawlessBuddingQuartzView();
         case BUDDING_QUARTZ_ACCELERATION -> new CertusGrowthCategory.BuddingQuartzAccelerationView();
      });
   }

   private class BudGrowthView implements ViewBasedCategory.View {
      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         Component text = ItemModText.QUARTZ_BUDS_GROW_ON_BUDDING_QUARTZ.text();
         builder.addText(text, CertusGrowthCategory.this.getWidth(), 20).setTextAlignment(HorizontalAlignment.CENTER).setColor(8289918);
         builder.addRecipeArrow().setPosition(CertusGrowthCategory.this.centerX - 12, 25);
      }

      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         builder.addSlot(RecipeIngredientRole.CATALYST, CertusGrowthCategory.this.centerX - 40, 25)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_VARIANTS);
         builder.addOutputSlot(CertusGrowthCategory.this.centerX + 40 - 18, 25)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUD_GROWTH_STAGES);
      }
   }

   private class BuddingQuartzAccelerationView implements ViewBasedCategory.View {
      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         Component text = ItemModText.CRYSTAL_GROWTH_ACCELERATORS_EFFECT.text();
         builder.addText(text, CertusGrowthCategory.this.getWidth(), 38).setTextAlignment(HorizontalAlignment.CENTER).setLineSpacing(0).setColor(8289918);
         builder.addText(Component.literal("+"), 16, 16)
            .setPosition(CertusGrowthCategory.this.centerX - 8, 40)
            .setTextAlignment(HorizontalAlignment.CENTER)
            .setTextAlignment(VerticalAlignment.CENTER)
            .setColor(-1)
            .setShadow(true);
      }

      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         builder.addInputSlot(CertusGrowthCategory.this.centerX - 8 - 16, 40)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_VARIANTS);
         builder.addSlot(RecipeIngredientRole.CATALYST, CertusGrowthCategory.this.centerX + 8, 40)
            .setStandardSlotBackground()
            .addItemLike(AEBlocks.GROWTH_ACCELERATOR);
      }
   }

   private class BuddingQuartzDecayView implements ViewBasedCategory.View {
      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         builder.addText(ItemModText.IMPERFECT_BUDDING_QUARTZ_DECAYS.text(), CertusGrowthCategory.this.getWidth(), 20)
            .setColor(8289918)
            .setTextAlignment(HorizontalAlignment.CENTER);
         builder.addRecipeArrow().setPosition(CertusGrowthCategory.this.centerX - 12, 30);
         int decayChancePct = 8;
         Component text = ItemModText.DECAY_CHANCE.text(new Object[]{decayChancePct});
         builder.addText(text, CertusGrowthCategory.this.getWidth(), 10).setPosition(0, 50).setColor(8289918).setTextAlignment(HorizontalAlignment.CENTER);
      }

      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         IRecipeSlotBuilder input = builder.addInputSlot(CertusGrowthCategory.this.centerX - 40, 30)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_VARIANTS);
         IRecipeSlotBuilder output = builder.addOutputSlot(CertusGrowthCategory.this.centerX + 40 - 18, 30)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_DECAY_ORDER);
         builder.createFocusLink(input, output);
      }
   }

   private class BuddingQuartzMovingView implements ViewBasedCategory.View {
      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         IRecipeSlotBuilder input = builder.addInputSlot(CertusGrowthCategory.this.centerX - 40, 0)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_VARIANTS);
         IRecipeSlotBuilder output = builder.addOutputSlot(CertusGrowthCategory.this.centerX + 40 - 18, 0)
            .setStandardSlotBackground()
            .addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_DECAY_ORDER);
         builder.createFocusLink(input, output);
      }

      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         builder.addRecipeArrow().setPosition(CertusGrowthCategory.this.centerX - 12, 0);
         builder.addScrollBoxWidget(CertusGrowthCategory.this.getWidth(), CertusGrowthCategory.this.getHeight() - 20, 0, 20)
            .setContents(
               List.of(
                  ItemModText.BUDDING_QUARTZ_DECAYS_WHEN_BROKEN.text().withColor(8289918),
                  ItemModText.SILK_TOUCH_PREVENTS_DECAY_FOR_IMPERFECT.text().withColor(8289918),
                  ItemModText.SPATIAL_IO_NEVER_CAUSES_ANY_DECAY.text().withColor(8289918)
               )
            );
      }
   }

   private class FlawlessBuddingQuartzView implements ViewBasedCategory.View {
      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         Component text = ItemModText.FLAWLESS_BUDDING_QUARTZ_DESCRIPTION.text();
         builder.addText(text, CertusGrowthCategory.this.getWidth() - 22, CertusGrowthCategory.this.getHeight())
            .setPosition(22, 0)
            .setTextAlignment(VerticalAlignment.CENTER)
            .setColor(8289918);
      }

      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         builder.addSlot(RecipeIngredientRole.CATALYST, 1, 15).setStandardSlotBackground().addItemLike(AEBlocks.FLAWLESS_BUDDING_QUARTZ);
         builder.addInputSlot(1, 35).setStandardSlotBackground().addItemLike(AEItems.METEORITE_COMPASS);
      }
   }

   private class GettingBuddingQuartzView implements ViewBasedCategory.View {
      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         Component text = ItemModText.BUDDING_QUARTZ_CREATION_AND_WORLDGEN.text();
         builder.addText(text, CertusGrowthCategory.this.getWidth() - 22, CertusGrowthCategory.this.getHeight())
            .setPosition(22, 0)
            .setTextAlignment(VerticalAlignment.CENTER)
            .setColor(8289918);
      }

      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         builder.addInputSlot(1, 1).setStandardSlotBackground().addItemStacks(CertusGrowthCategory.this.BUDDING_QUARTZ_DECAY_ORDER);
         builder.addInputSlot(1, 22).setStandardSlotBackground().addItemLike(AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED);
         builder.addSlot(RecipeIngredientRole.CATALYST, 1, 43).setStandardSlotBackground().addItemLike(AEItems.METEORITE_COMPASS);
      }
   }

   private class LootView implements ViewBasedCategory.View {
      private final CertusGrowthCategory.Page page;

      public LootView(CertusGrowthCategory.Page page) {
         this.page = page;
      }

      @Override
      public void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
         Component text;
         if (this.page == CertusGrowthCategory.Page.BUD_LOOT) {
            text = ItemModText.BUDS_DROP_DUST_WHEN_NOT_FULLY_GROWN.text();
         } else {
            text = ItemModText.FULLY_GROWN_BUDS_DROP_CRYSTALS.text();
         }

         builder.addText(text, CertusGrowthCategory.this.getWidth(), 20).setTextAlignment(HorizontalAlignment.CENTER).setColor(8289918);
         builder.addRecipeArrow().setPosition(CertusGrowthCategory.this.centerX - 12, 25);
         if (this.page == CertusGrowthCategory.Page.CLUSTER_LOOT) {
            builder.addText(ItemModText.FORTUNE_APPLIES.text(), CertusGrowthCategory.this.getWidth(), 10)
               .setPosition(0, 50)
               .setTextAlignment(HorizontalAlignment.CENTER)
               .setColor(8289918);
         }
      }

      @Override
      public void buildSlots(IRecipeLayoutBuilder builder) {
         List<ItemStack> input;
         if (this.page == CertusGrowthCategory.Page.BUD_LOOT) {
            input = List.of(AEBlocks.SMALL_QUARTZ_BUD.stack(), AEBlocks.MEDIUM_QUARTZ_BUD.stack(), AEBlocks.LARGE_QUARTZ_BUD.stack());
         } else {
            input = List.of(AEBlocks.QUARTZ_CLUSTER.stack());
         }

         builder.addInputSlot(CertusGrowthCategory.this.centerX - 40, 25).setStandardSlotBackground().addItemStacks(input);
         ItemStack finalResult;
         if (this.page == CertusGrowthCategory.Page.BUD_LOOT) {
            finalResult = AEItems.CERTUS_QUARTZ_DUST.stack();
         } else {
            finalResult = AEItems.CERTUS_QUARTZ_CRYSTAL.stack(4);
         }

         builder.addOutputSlot(CertusGrowthCategory.this.centerX + 40 - 18, 25).setStandardSlotBackground().addItemStack(finalResult);
      }
   }

   public static enum Page {
      BUD_GROWTH,
      BUD_LOOT,
      CLUSTER_LOOT,
      BUDDING_QUARTZ_DECAY,
      BUDDING_QUARTZ_MOVING,
      GETTING_BUDDING_QUARTZ,
      FLAWLESS_BUDDING_QUARTZ,
      BUDDING_QUARTZ_ACCELERATION;
   }
}
