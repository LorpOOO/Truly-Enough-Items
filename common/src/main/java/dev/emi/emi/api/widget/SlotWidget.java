package dev.emi.emi.api.widget;

import com.google.common.collect.Lists;
import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.screen.tooltip.EmiTooltip;
import dev.lorp.tei.client.gui.DisplayRenderer;
import dev.lorp.tei.client.gui.RecipeScreen;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

public class SlotWidget extends Widget {
   protected final EmiIngredient stack;
   protected final int x;
   protected final int y;
   protected ResourceLocation textureId;
   protected int u;
   protected int v;
   protected int customWidth;
   protected int customHeight;
   protected boolean drawBack = true;
   protected boolean output = false;
   protected boolean catalyst = false;
   protected boolean custom = false;
   protected List<Supplier<ClientTooltipComponent>> tooltipSuppliers = Lists.newArrayList();
   protected Bounds bounds;
   private EmiRecipe recipe;

   public SlotWidget(EmiIngredient stack, int x, int y) {
      this.stack = stack;
      this.x = x;
      this.y = y;
   }

   public EmiIngredient getStack() {
      return this.stack;
   }

   public EmiRecipe getRecipe() {
      return this.recipe;
   }

   public SlotWidget drawBack(boolean drawBack) {
      this.drawBack = drawBack;
      return this;
   }

   public SlotWidget large(boolean large) {
      this.output = large;
      return this;
   }

   public SlotWidget catalyst(boolean catalyst) {
      this.catalyst = catalyst;
      return this;
   }

   public SlotWidget appendTooltip(Function<EmiIngredient, ClientTooltipComponent> function) {
      return this.appendTooltip((Supplier<ClientTooltipComponent>)(() -> function.apply(this.getStack())));
   }

   public SlotWidget appendTooltip(Supplier<ClientTooltipComponent> supplier) {
      this.tooltipSuppliers.add(supplier);
      return this;
   }

   public SlotWidget appendTooltip(Component text) {
      this.tooltipSuppliers.add(() -> ClientTooltipComponent.create(EmiPort.ordered(text)));
      return this;
   }

   public SlotWidget recipeContext(EmiRecipe recipe) {
      this.recipe = recipe;
      return this;
   }

   public SlotWidget backgroundTexture(ResourceLocation id, int u, int v) {
      this.textureId = id;
      this.u = u;
      this.v = v;
      return this;
   }

   public SlotWidget customBackground(ResourceLocation id, int u, int v, int width, int height) {
      this.backgroundTexture(id, u, v);
      this.custom = true;
      this.customWidth = width;
      this.customHeight = height;
      return this;
   }

   @Override
   public Bounds getBounds() {
      if (this.custom) {
         return new Bounds(this.x, this.y, this.customWidth, this.customHeight);
      } else {
         return this.output ? new Bounds(this.x, this.y, 26, 26) : new Bounds(this.x, this.y, 18, 18);
      }
   }

   @Override
   public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      EmiPort.setPositionTexShader();
      EmiDrawContext context = EmiDrawContext.wrap(draw);
      context.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      this.drawBackground(draw, mouseX, mouseY, delta);
      this.drawStack(draw, mouseX, mouseY, delta);
      context.disableDepthTest();
      this.drawOverlay(draw, mouseX, mouseY, delta);
   }

   public void drawBackground(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      EmiDrawContext context = EmiDrawContext.wrap(draw);
      Bounds bounds = this.getBounds();
      int width = bounds.width();
      int height = bounds.height();
      if (this.drawBack) {
         if (this.textureId != null) {
            context.drawTexture(this.textureId, bounds.x(), bounds.y(), width, height, (float)this.u, (float)this.v, width, height, 256, 256);
         } else {
            int v = this.getStack().getChance() != 1.0F ? bounds.height() : 0;
            if (this.output) {
               context.drawTexture(EmiRenderHelper.WIDGETS, bounds.x(), bounds.y(), 26, 26, 18.0F, (float)v, 26, 26, 256, 256);
            } else {
               context.drawTexture(EmiRenderHelper.WIDGETS, bounds.x(), bounds.y(), 18, 18, 0.0F, (float)v, 18, 18, 256, 256);
            }
         }
      }
   }

   public void drawStack(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      Bounds bounds = this.getBounds();
      int xOff = (bounds.width() - 16) / 2;
      int yOff = (bounds.height() - 16) / 2;
      this.getStack().render(draw, bounds.x() + xOff, bounds.y() + yOff, delta, this.tei$isResult() ? ~EmiIngredient.RENDER_INGREDIENT : -1);
   }

   protected boolean tei$isResult() {
      return this.output || this.recipe != null;
   }

   public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      Bounds bounds = this.getBounds();
      int width = bounds.width();
      int height = bounds.height();
      int xOff = (width - 16) / 2;
      int yOff = (height - 16) / 2;
      if (this.catalyst) {
         EmiRender.renderCatalystIcon(this.getStack(), draw, this.x + xOff, this.y + yOff);
      } else if (this.getStack().getChance() != 1.0F) {
         DisplayRenderer.chanceIcon(draw, bounds.x() + xOff, bounds.y() + yOff);
      }

      if (this.shouldDrawSlotHighlight(mouseX, mouseY)) {
         this.drawSlotHighlight(draw, bounds);
      }
   }

   public boolean shouldDrawSlotHighlight(int mouseX, int mouseY) {
      return this.getBounds().contains(mouseX, mouseY);
   }

   public void drawSlotHighlight(GuiGraphics draw, Bounds bounds) {
      EmiRenderHelper.drawSlotHightlight(EmiDrawContext.wrap(draw), bounds.x() + 1, bounds.y() + 1, bounds.width() - 2, bounds.height() - 2, 200);
   }

   @Override
   public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
      List<ClientTooltipComponent> list = Lists.newArrayList();
      if (this.getStack().isEmpty()) {
         return list;
      } else {
         list.addAll(this.getStack().getTooltip());
         this.addSlotTooltip(list);
         return list;
      }
   }

   protected void addSlotTooltip(List<ClientTooltipComponent> list) {
      for (Supplier<ClientTooltipComponent> supplier : this.tooltipSuppliers) {
         list.add(supplier.get());
      }

      if (this.getStack().getChance() != 1.0F) {
         list.add(EmiTooltip.chance(this.recipe != null ? "produce" : "consume", this.getStack().getChance()));
      }
   }

   public boolean tei$isCatalyst() {
      return this.catalyst;
   }

   public boolean tei$isCustom() {
      return this.custom;
   }

   public List<ClientTooltipComponent> tei$slotTooltip() {
      List<ClientTooltipComponent> list = Lists.newArrayList();
      if (!this.getStack().isEmpty()) {
         this.addSlotTooltip(list);
      }

      return list;
   }

   @Override
   public boolean mouseClicked(int mouseX, int mouseY, int button) {
      if (button != 0 && button != 1) {
         return false;
      } else {
         for (EmiStack s : this.getStack().getEmiStacks()) {
            ItemStack is = s.getItemStack();
            if (is.isEmpty() && s.getKey() instanceof Fluid f) {
               is = dev.lorp.tei.client.FluidIngredients.stack(f);
            }

            if (!is.isEmpty()) {
               RecipeScreen.open(is.copyWithCount(1), button == 1);
               return true;
            }
         }

         return false;
      }
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      return false;
   }
}
