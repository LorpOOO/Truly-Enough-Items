package dev.lorp.tei.mixin.compat;

import dev.lorp.tei.client.PatchouliBookSpot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

@Pseudo
@Mixin(
   targets = {"vazkii.patchouli.client.handler.TooltipHandler"},
   remap = false
)
public abstract class PatchouliTooltipMixin {
   @Unique
   private static int tei$bookY;

   @ModifyVariable(method = {"onTooltip"}, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0, remap = false)
   private static int tei$bookX(int value, GuiGraphics g, ItemStack stack, int mouseX, int mouseY) {
      int[] at = PatchouliBookSpot.mouseFor(mouseX, mouseY);
      tei$bookY = at[1];
      return at[0];
   }

   @ModifyVariable(method = {"onTooltip"}, at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0, remap = false)
   private static int tei$bookY(int value) {
      return tei$bookY;
   }
}
