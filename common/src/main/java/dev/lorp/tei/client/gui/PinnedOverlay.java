package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.PinnedRecipes;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.ClientServices;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class PinnedOverlay {
   public static final PinnedOverlay INSTANCE = new PinnedOverlay();
   @Nullable
   private PinnedRecipes.Pin dragging;
   private double dragOffX;
   private double dragOffY;
   @Nullable
   private ItemStack hovered;
   private int screenW = Integer.MAX_VALUE;
   private int screenH = Integer.MAX_VALUE;
   private static final int STALE_W = 120;
   private static final int STALE_H = 12;

   private PinnedOverlay() {
   }

   public void reset() {
      this.dragging = null;
      this.hovered = null;
   }

   @Nullable
   private static TeiDisplay display(PinnedRecipes.Pin p) {
      return IndexManager.get().byRecipeId(p.recipe);
   }

   private static int w(@Nullable TeiDisplay d) {
      return d != null ? d.width() : STALE_W;
   }

   private static int h(@Nullable TeiDisplay d) {
      return d != null ? d.height() : STALE_H;
   }

   private static boolean indexReady() {
      return !IndexManager.isItemsOnly() && !IndexManager.get().displays().isEmpty();
   }

   private int drawX(PinnedRecipes.Pin p, @Nullable TeiDisplay d) {
      return Mth.clamp(p.x, 4, Math.max(4, this.screenW - w(d) - 4));
   }

   private int drawY(PinnedRecipes.Pin p, @Nullable TeiDisplay d) {
      return Mth.clamp(p.y, 4, Math.max(4, this.screenH - h(d) - 4));
   }

   private boolean onFrame(PinnedRecipes.Pin p, @Nullable TeiDisplay d, double mx, double my) {
      int x = this.drawX(p, d);
      int y = this.drawY(p, d);
      return mx >= (double)(x - 4) && mx < (double)(x + w(d) + 4) && my >= (double)(y - 4) && my < (double)(y + h(d) + 4);
   }

   public void render(Screen screen, GuiGraphics g, int mx, int my) {
      this.hovered = null;
      this.screenW = screen.width;
      this.screenH = screen.height;
      List<PinnedRecipes.Pin> pins = PinnedRecipes.pins();
      if (!pins.isEmpty()) {
         long tick = dev.lorp.tei.client.CycleClock.tick();
         List<Component> tooltip = null;
         DisplayRenderer.Hover tipHover = null;
         g.flush();
         RenderSystem.clear(256, Minecraft.ON_OSX);
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 300.0F);

         for (PinnedRecipes.Pin p : new ArrayList<>(pins)) {
            TeiDisplay d = display(p);
            if (d != null) {
               if (p == this.dragging) {
                  p.x = this.drawX(p, d);
                  p.y = this.drawY(p, d);
               }

               DisplayRenderer.Hover h = DisplayRenderer.render(g, d, this.drawX(p, d), this.drawY(p, d), mx, my, tick);
               if (h != null) {
                  tooltip = h.tooltip();
                  tipHover = h;
                  this.hovered = h.stack();
                  TeiSlot fluid = h.stack() == null ? d.fluidSlotAt(mx - this.drawX(p, d), my - this.drawY(p, d)) : null;
                  if (fluid != null && !fluid.stacks().isEmpty()) {
                     this.hovered = fluid.displayed(tick);
                  }
               }
            } else if (indexReady()) {
               int x = this.drawX(p, null);
               int y = this.drawY(p, null);
               g.fill(x - 2, y - 2, x + STALE_W + 2, y + STALE_H + 2, -1069547520);
               TeiDraw.fit(g, Minecraft.getInstance().font, Component.literal(p.recipe.toString()), x + 2, y + 2, STALE_W - 4);
               if (this.onFrame(p, null, (double)mx, (double)my)) {
                  tooltip = List.of(
                     Component.translatableWithFallback("tei.pinned.missing", "Pinned recipe no longer exists: %s", p.recipe.toString()),
                     Component.translatableWithFallback("tei.pinned.missing_hint", "Right click: unpin").withStyle(net.minecraft.ChatFormatting.GRAY)
                  );
                  tipHover = null;
               }
            }
         }

         if (tooltip != null && this.dragging == null) {
            ClientServices.CLIENT
               .renderTooltip(
                  g,
                  Minecraft.getInstance().font,
                  tooltip,
                  DisplayRenderer.image(tipHover),
                  tipHover != null && tipHover.stack() != null ? tipHover.stack() : ItemStack.EMPTY,
                  mx,
                  my
               );
         }

         g.pose().popPose();
      }
   }

   public boolean removeAt(double mx, double my) {
      PinnedRecipes.Pin p = this.at(mx, my);
      if (p == null) {
         return false;
      } else {
         PinnedRecipes.remove(p);
         return true;
      }
   }

   @Nullable
   public ItemStack hoveredStack() {
      return this.hovered;
   }

   @Nullable
   private PinnedRecipes.Pin at(double mx, double my) {
      List<PinnedRecipes.Pin> pins = PinnedRecipes.pins();

      for (int i = pins.size() - 1; i >= 0; i--) {
         PinnedRecipes.Pin p = pins.get(i);
         TeiDisplay d = display(p);
         if ((d != null || indexReady()) && this.onFrame(p, d, mx, my)) {
            return p;
         }
      }

      return null;
   }

   public boolean mouseClicked(double mx, double my, int button) {
      PinnedRecipes.Pin p = this.at(mx, my);
      if (p == null) {
         return false;
      } else if (this.hovered != null && !this.hovered.isEmpty()) {
         if (button == 0) {
            RecipeScreen.open(this.hovered, false);
         } else if (button == 1) {
            RecipeScreen.open(this.hovered, true);
         }

         return true;
      } else if (button == 1) {
         PinnedRecipes.remove(p);
         return true;
      } else if (button == 0) {
         PinnedRecipes.raise(p);
         TeiDisplay d = display(p);
         p.x = this.drawX(p, d);
         p.y = this.drawY(p, d);
         this.dragging = p;
         this.dragOffX = mx - (double)p.x;
         this.dragOffY = my - (double)p.y;
         return true;
      } else {
         return true;
      }
   }

   public boolean mouseDragged(double mx, double my) {
      if (this.dragging == null) {
         return false;
      } else {
         this.dragging.x = (int)(mx - this.dragOffX);
         this.dragging.y = (int)(my - this.dragOffY);
         return true;
      }
   }

   public boolean mouseReleased() {
      if (this.dragging == null) {
         return false;
      } else {
         this.dragging = null;
         PinnedRecipes.save();
         return true;
      }
   }

   public boolean mouseScrolled(double mx, double my, double delta) {
      PinnedRecipes.Pin p = this.at(mx, my);
      if (p == null) {
         return false;
      } else {
         TeiDisplay d = display(p);
         return d != null && d.mouseScrolled(mx - (double)this.drawX(p, d), my - (double)this.drawY(p, d), delta);
      }
   }
}
