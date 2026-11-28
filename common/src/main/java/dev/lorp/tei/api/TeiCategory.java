package dev.lorp.tei.api;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record TeiCategory(ResourceLocation id, Component title, ItemStack icon, int width, int height, List<ItemStack> workstations, int order) {
   public TeiCategory(ResourceLocation id, Component title, ItemStack icon, int width, int height, List<ItemStack> workstations, int order) {
      workstations = List.copyOf(workstations);
      this.id = id;
      this.title = title;
      this.icon = icon;
      this.width = width;
      this.height = height;
      this.workstations = workstations;
      this.order = order;
   }

   public List<ItemStack> workstations() {
      return CategoryWorkstations.merge(this.id, this.workstations);
   }

   public String translationKey() {
      return "tei.category." + this.id.getNamespace() + "." + this.id.getPath().replace('/', '.');
   }
}
